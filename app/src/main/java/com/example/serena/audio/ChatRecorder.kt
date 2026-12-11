package com.example.serena.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.File
import java.io.RandomAccessFile

/**
 * Graba tu voz (WAV 16 kHz mono) mientras conversas, para poder oír después los momentos marcados.
 * Todo queda en el teléfono. Si el micrófono lo está usando el reconocedor de voz y no entrega sonido,
 * [heardSomething] queda en falso y la app avisa.
 */
class ChatRecorder(private val context: Context) {
    companion object {
        const val RATE = 16000
        /** Interruptor: si Seri deja de escucharte con esto encendido, ponlo en false. */
        const val SHARE_WITH_RECOGNIZER = false
        val canShare: Boolean get() = SHARE_WITH_RECOGNIZER && android.os.Build.VERSION.SDK_INT >= 33
    }

    // Lo que graba el micrófono también se le pasa al reconocimiento (así no se pelean por el micrófono)
    private val queue = java.util.concurrent.LinkedBlockingQueue<ByteArray>(300)
    @Volatile private var sink: java.io.OutputStream? = null
    private var readEnd: android.os.ParcelFileDescriptor? = null
    private var feeder: Thread? = null

    /** Un tubo nuevo para una escucha: devuelve el extremo que lee el reconocimiento. */
    fun newFeed(): android.os.ParcelFileDescriptor? = try {
        endFeed()
        val pipe = android.os.ParcelFileDescriptor.createPipe()
        queue.clear()
        readEnd = pipe[0]
        sink = android.os.ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])
        pipe[0]
    } catch (e: Exception) { null }

    fun endFeed() {
        val old = sink; sink = null
        runCatching { old?.close() }
        runCatching { readEnd?.close() }; readEnd = null
    }

    private var rec: AudioRecord? = null
    private var thread: Thread? = null
    @Volatile var running = false
        private set
    val canShareNow: Boolean get() = canShare && running
    @Volatile var peak = 0
        private set
    private var startedAt = 0L
    val file: File = File(context.cacheDir, "charla_${System.currentTimeMillis()}.wav")

    val heardSomething: Boolean get() = peak > 600
    fun elapsedMs(): Long = if (startedAt == 0L) 0L else System.currentTimeMillis() - startedAt

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running) return true
        return try {
            val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val r = AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 8192))
            if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return false }
            rec = r
            running = true
            r.startRecording()
            startedAt = System.currentTimeMillis()
            feeder = Thread {
                while (running) {
                    val b = queue.poll(200, java.util.concurrent.TimeUnit.MILLISECONDS) ?: continue
                    val o = sink ?: continue
                    try { o.write(b); o.flush() } catch (e: Exception) { if (sink === o) sink = null; runCatching { o.close() } }
                }
            }.also { it.start() }
            thread = Thread {
                val raf = RandomAccessFile(file, "rw")
                raf.setLength(0)
                raf.write(ByteArray(44))
                val buf = ByteArray(4096)
                var total = 0L
                while (running) {
                    val n = r.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    raf.write(buf, 0, n)
                    total += n
                    if (sink != null) queue.offer(buf.copyOf(n))
                    var i = 0
                    while (i + 1 < n) {
                        val s = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xFF)).toShort().toInt()
                        val a = if (s < 0) -s else s
                        if (a > peak) peak = a
                        i += 2
                    }
                }
                raf.seek(0); raf.write(header(total)); raf.close()
            }.also { it.start() }
            true
        } catch (e: Exception) { running = false; false }
    }

    fun stop() {
        if (!running && rec == null) return
        running = false
        endFeed()
        runCatching { thread?.join(1500) }
        runCatching { feeder?.join(500) }
        runCatching { rec?.stop() }
        runCatching { rec?.release() }
        rec = null
    }

    /** Corta [fromMs, toMs] de la grabación y lo guarda como un WAV pequeño. */
    fun clip(fromMs: Long, toMs: Long, out: File): Boolean = try {
        val from = (maxOf(0L, fromMs) * RATE / 1000 * 2).let { it - it % 2 }
        val to = (toMs * RATE / 1000 * 2).let { it - it % 2 }
        RandomAccessFile(file, "r").use { raf ->
            val dataLen = maxOf(0L, raf.length() - 44)
            val end = minOf(to, dataLen)
            if (end - from < 4000) false else {
                val bytes = ByteArray((end - from).toInt())
                raf.seek(44 + from); raf.readFully(bytes)
                out.parentFile?.mkdirs()
                out.outputStream().use { it.write(header(bytes.size.toLong())); it.write(bytes) }
                true
            }
        }
    } catch (e: Exception) { false }

    private fun header(dataLen: Long): ByteArray {
        val total = dataLen + 36
        val byteRate = RATE * 2
        fun i(v: Long) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())
        fun s(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte())
        return "RIFF".toByteArray() + i(total) + "WAVE".toByteArray() + "fmt ".toByteArray() + i(16) + s(1) + s(1) +
            i(RATE.toLong()) + i(byteRate.toLong()) + s(2) + s(16) + "data".toByteArray() + i(dataLen)
    }

    /** Un momento que el analizador de audio marcó en la charla (tiempos en ms desde que empezó la grabación). */
    data class Moment(val type: com.example.serena.data.voice.VoiceEvent.Type, val startMs: Long, val endMs: Long)

    /** Revisa solo tus turnos (lo que dijiste, no lo que dijo Seri) y marca bloqueos, repeticiones y alargamientos. */
    fun analyzeTurns(turns: List<LongRange>): List<Moment> {
        val all = try {
            RandomAccessFile(file, "r").use { raf ->
                val len = (raf.length() - 44).coerceAtLeast(0).toInt()
                val b = ByteArray(len); raf.seek(44); raf.readFully(b)
                ShortArray(len / 2) { ((b[2 * it + 1].toInt() shl 8) or (b[2 * it].toInt() and 0xFF)).toShort() }
            }
        } catch (e: Exception) { return emptyList() }
        val out = mutableListOf<Moment>()
        for (t in turns) {
            val a = (t.first * RATE / 1000).toInt().coerceIn(0, all.size)
            val z = (t.last * RATE / 1000).toInt().coerceIn(a, all.size)
            if (z - a < RATE) continue
            val m = com.example.serena.data.voice.SpeechAnalyzer.analyze(all.copyOfRange(a, z), RATE, minSpanSec = 1.2f)
            if (!m.usable) continue
            m.events.filter { it.type != com.example.serena.data.voice.VoiceEvent.Type.PAUSA_LARGA }.forEach {
                out += Moment(it.type, t.first + (it.startSec * 1000).toLong(), t.first + (it.endSec * 1000).toLong())
            }
        }
        return out
    }

    fun delete() { stop(); runCatching { file.delete() } }
}
