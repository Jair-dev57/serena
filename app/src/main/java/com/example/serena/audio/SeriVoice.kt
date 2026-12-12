package com.example.serena.audio

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * La voz de Seri: SOLO la voz de ElevenLabs elegida en Configuración > Voz de Seri ([ElevenLabsVoice]).
 * Ya no usa la voz del teléfono (Google): Jair pidió quitarla porque suena mal.
 * Si la voz no se puede traer (servidor apagado, sin internet o sin cuota), Seri no habla con otra voz:
 * lo que iba a decir sale escrito en pantalla ([caption], lo muestra SeriCaption) el tiempo que tardaría
 * en decirlo, con un aviso corto una vez. Así el ejercicio sigue igual, con texto.
 * Las pantallas no notan la diferencia: siguen llamando speak / say / stop.
 *
 * También calcula cómo debe moverse la boca de Seri según lo que dice:
 * cada sílaba abre la boca según su vocal (a muy abierta, i y u poco), entre sílabas y entre
 * palabras se cierra, y en las comas y puntos descansa. Si el teléfono avisa en qué palabra va
 * (onRangeStart), la boca se sincroniza con ella; si no, sigue un ritmo calculado del texto.
 */
class SeriVoice(context: Context, screen: String = "Otro") {
    /** Qué pantalla habla: el servidor cuenta cuánta voz de ElevenLabs gasta cada una (Configuración > Voz de Seri). */
    var screen: String = screen
    private val appContext = context.applicationContext
    private fun warnOnce(kind: String, text: String) { if (warned.add(kind)) warn(text) }
    private fun warn(text: String) = main.post { android.widget.Toast.makeText(appContext, text, android.widget.Toast.LENGTH_LONG).show() }

    private var rate = 0.9f
    private var onDone: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())

    /** true mientras Seri está hablando. */
    var speaking by mutableStateOf(false)
        private set
    /** 0..1: qué tan abierta está la boca ahora (sigue las sílabas). */
    var mouth by mutableStateOf(0f)
        private set
    /** 0..1: forma de la boca: 0 = redonda (o, u), 1 = ancha (i, e). */
    var wide by mutableStateOf(0.5f)
        private set

    private class Word(val start: Int, val text: String, val sylls: List<Float>, val wides: List<Float>, val pauseMs: Long, val ms: Long)
    private var words: List<Word> = emptyList()
    private var wordIdx = 0
    private var wordT0 = 0L
    private var rangeSeen = false
    private var targetMouth = 0f
    private var targetWide = 0.5f
    private var loopOn = false

    // ---- ElevenLabs (audio del servidor) ----
    @Volatile private var gen = 0                 // cambia con cada frase nueva o stop(): descarta audio viejo
    private var player: android.media.MediaPlayer? = null
    private var env: FloatArray? = null           // fuerza de la voz cada 20 ms: abre la boca
    private var audioBase = 0L
    private var timeScale = 1f                    // ajusta el ritmo de sílabas calculado al audio real
    private var parts: List<String> = emptyList()
    private var clips = arrayOfNulls<ElevenLabsVoice.Clip>(0)
    private var failedFrom = -1
    private var textOnly = BooleanArray(0)         // frases que hoy van solo escritas (presupuesto del día de Conversar)
    private var nextPart = 0
    private var playingPart = false

    private fun fire() {
        main.post { endMouth() }
        val cb = onDone
        onDone = null
        if (cb != null) main.post { cb() }
    }

    // ---- Boca ----

    private fun buildWords(text: String): List<Word> {
        val out = ArrayList<Word>()
        val msPerSyll = 175f / rate.coerceAtLeast(0.4f)
        var i = 0
        while (i < text.length) {
            while (i < text.length && !text[i].isLetterOrDigit()) i++
            if (i >= text.length) break
            val s = i
            while (i < text.length && (text[i].isLetterOrDigit())) i++
            val w = text.substring(s, i)
            // puntuación que sigue: coma = pausa corta, punto = pausa larga
            var j = i
            var pause = 0L
            while (j < text.length && !text[j].isLetterOrDigit()) {
                pause = maxOf(pause, when (text[j]) {
                    ',', ';', ':' -> 260L
                    '.', '?', '!', '…' -> 420L
                    else -> 0L
                })
                j++
            }
            val (op, wd) = syllables(w)
            out.add(Word(s, w, op, wd, (pause / rate).toLong(), (op.size * msPerSyll).toLong().coerceAtLeast(120L)))
        }
        return out
    }

    private fun startLoop() {
        if (loopOn) return
        loopOn = true
        main.post(object : Runnable {
            override fun run() {
                if (!speaking) { loopOn = false; mouth = 0f; return }
                tickMouth()
                main.postDelayed(this, 16)
            }
        })
    }

    private fun beginMouth() {
        speaking = true
        wordIdx = 0
        wordT0 = SystemClock.uptimeMillis()
        rangeSeen = false
        startLoop()
    }

    private fun endMouth() {
        speaking = false
        targetMouth = 0f
        mouth = 0f
    }

    private fun tickMouth() {
        val p = player
        val pos = if (p != null) runCatching { p.currentPosition.toLong() }.getOrDefault(0L) else 0L
        // Con ElevenLabs el reloj es el audio: así la boca no se adelanta ni se atrasa
        val now = if (p != null) audioBase + (pos * timeScale).toLong() else SystemClock.uptimeMillis()
        var target = 0f
        var wd = targetWide
        if (words.isNotEmpty() && wordIdx < words.size) {
            var w = words[wordIdx]
            var el = now - wordT0
            // Sin avisos del motor: se avanza sola, palabra tras palabra
            while (!rangeSeen && el >= w.ms + w.pauseMs && wordIdx < words.lastIndex) {
                wordT0 += w.ms + w.pauseMs
                wordIdx++
                w = words[wordIdx]
                el = now - wordT0
            }
            if (el in 0 until w.ms) {
                val per = w.ms.toFloat() / w.sylls.size
                val si = (el / per).toInt().coerceIn(0, w.sylls.size - 1)
                val p = (el - si * per) / per
                // sube rápido al empezar la sílaba y se cierra casi del todo antes de la siguiente
                val env = kotlin.math.sin(Math.PI * p.coerceIn(0f, 1f)).toFloat()
                target = w.sylls[si] * (0.25f + 0.75f * env)
                wd = w.wides[si]
            }
        }
        val e = env
        if (p != null && e != null) {
            // la boca abre según lo fuerte que suena la voz real en este momento
            target = e.getOrElse((pos / ElevenLabsVoice.FRAME_MS).toInt()) { 0f }
        }
        targetMouth = target
        targetWide = wd
        // Suaviza: la boca no salta, se mueve como un labio de verdad (abre más rápido de lo que cierra)
        val k = if (target > mouth) 0.45f else 0.28f
        mouth += (targetMouth - mouth) * k
        wide += (targetWide - wide) * 0.3f
    }

    /** Si no es null, Seri habla con esta voz en vez de la elegida (para escuchar una voz sin elegirla). */
    var voiceOverride: String? = null

    /** Dice el texto; [done] se llama (en el hilo principal) cuando Seri termina de hablar. */
    fun speak(raw: String, done: (() -> Unit)? = null) {
        val text = forSpeech(raw)
        gen++
        stopPlayer()
        speakEleven(gen, text, done)
    }

    /**
     * Cuando no hay voz: lo que Seri iba a decir sale escrito en pantalla el tiempo que tardaría en
     * decirlo (así el ejercicio mantiene su ritmo) y luego sigue.
     */
    private fun showText(my: Int, text: String, done: (() -> Unit)?) {
        endMouth()
        caption = text
        val ms = buildWords(text).sumOf { it.ms + it.pauseMs }.coerceAtLeast(900L) + 400L
        main.postDelayed({
            if (caption == text) caption = null
            if (gen == my) done?.invoke()
        }, ms)
    }

    /**
     * Con ElevenLabs: pide las frases al servidor una tras otra y las va diciendo.
     * Si alguna no llega (servidor apagado, sin internet o sin cuota), lo que falta sale escrito en pantalla.
     */
    private fun speakEleven(my: Int, text: String, done: (() -> Unit)?) {
        caption = null
        onDone = done
        parts = ElevenLabsVoice.chunks(text)
        clips = arrayOfNulls(parts.size)
        textOnly = BooleanArray(parts.size)
        failedFrom = -1
        nextPart = 0
        playingPart = false
        val override = voiceOverride
        val speed = rate
        val list = parts
        val tag = screen
        Thread {
            for (i in list.indices) {
                if (gen != my) return@Thread
                var clip = ElevenLabsVoice.fetch(appContext, list[i], speed, override, tag)
                // un corte suelto del wifi: se intenta una vez más antes de rendirse
                if (clip == null && !ElevenLabsVoice.savedSkip && !ElevenLabsVoice.quotaOut && gen == my) {
                    clip = ElevenLabsVoice.fetch(appContext, list[i], speed, override, tag)
                }
                val saving = clip == null && ElevenLabsVoice.savedSkip
                main.post {
                    if (gen != my) return@post
                    if (saving) textOnly[i] = true
                    else if (clip == null) failedFrom = i else clips[i] = clip
                    advance(my)
                }
                // Solo esta frase va escrita: las siguientes se siguen pidiendo (las guardadas no gastan)
                if (saving) { warnOnce("ahorro", "Seri no puede hablar ahora: ya se usó la voz que toca hoy en la charla. Te lo muestra escrito."); continue }
                if (clip == null) {
                    if (ElevenLabsVoice.quotaOut) {
                        val reset = ElevenLabsVoice.quotaResetSec
                        val until = if (reset > 0) " hasta el " + java.text.SimpleDateFormat("d 'de' MMMM", Locale("es", "CO")).format(java.util.Date(reset * 1000)) else " hasta que se reinicie"
                        warnOnce("cuota", "Seri no puede hablar ahora: se acabó la voz de ElevenLabs de este mes$until. Te lo muestra escrito.")
                    } else when (ElevenLabsVoice.lastProblem) {
                        "sin-clave" -> warnOnce("sin-clave", "Seri no puede hablar ahora: falta la clave de ElevenLabs en el servidor. Te lo muestra escrito.")
                        "red" -> warnOnce("red", "Seri no puede hablar ahora: no encuentra el servidor de tu PC (¿está encendido y en el mismo wifi?). Te lo muestra escrito.")
                        else -> warnOnce("error", "Seri no puede hablar ahora: ElevenLabs no respondió. Te lo muestra escrito.")
                    }
                    return@Thread
                }
            }
        }.start()
    }

    /** Dice la siguiente frase si ya llegó; si no se pudo traer, la muestra escrita. */
    private fun advance(my: Int) {
        if (gen != my || playingPart) return
        if (nextPart >= parts.size) { fire(); return }
        val clip = clips[nextPart]
        if (clip != null) { playClip(my, clip, parts[nextPart]); return }
        if (textOnly.getOrElse(nextPart) { false }) {
            playingPart = true
            showText(my, parts[nextPart]) {
                if (gen == my) { caption = null; playingPart = false; nextPart++; advance(my) }
            }
            return
        }
        if (failedFrom == nextPart) {
            val rest = parts.drop(nextPart).joinToString(" ")
            val cb = onDone
            onDone = null
            playingPart = true
            showText(my, rest, cb)
        }
        // si no, todavía está llegando: se espera
    }

    private fun playClip(my: Int, clip: ElevenLabsVoice.Clip, part: String) {
        val mp = android.media.MediaPlayer()
        val ok = runCatching {
            mp.setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            mp.setDataSource(clip.file.absolutePath)
            mp.prepare()
        }.isSuccess
        if (!ok) {
            mp.release()
            clip.file.delete()
            failedFrom = nextPart
            clips[nextPart] = null
            advance(my)
            return
        }
        val onEnd = {
            if (gen == my && player === mp) {
                stopPlayer()
                playingPart = false
                nextPart++
                advance(my)
            }
        }
        mp.setOnCompletionListener { onEnd() }
        mp.setOnErrorListener { _, _, _ -> onEnd(); true }
        words = buildWords(part)
        val estimated = words.sumOf { it.ms + it.pauseMs }.coerceAtLeast(1L)
        timeScale = estimated.toFloat() / clip.durationMs.coerceAtLeast(1L)
        env = clip.envelope
        player = mp
        playingPart = true
        wordIdx = 0
        rangeSeen = false
        audioBase = SystemClock.uptimeMillis()
        wordT0 = audioBase
        mp.start()
        speaking = true
        startLoop()
    }

    private fun stopPlayer() {
        val mp = player ?: return
        player = null
        env = null
        playingPart = false
        runCatching { mp.stop() }
        mp.release()
    }

    /**
     * Dice el texto y espera a que Seri termine (para que la pantalla siga después).
     * Si el teléfono no responde, no se queda esperando para siempre.
     */
    suspend fun say(text: String) {
        if (text.isBlank()) return
        withTimeoutOrNull(4000L + text.length * 200L) {
            suspendCancellableCoroutine<Unit> { cont ->
                speak(text) { if (cont.isActive) cont.resume(Unit) }
                cont.invokeOnCancellation { stop() }
            }
        }
        endMouth()
    }

    /**
     * Trae de antemano (en segundo plano) el audio de estas frases o palabras con la voz elegida, a la
     * velocidad actual, para que después suenen al instante. Cada una se paga una sola vez: las que ya
     * están guardadas en el teléfono no gastan nada. 
     */
    fun preload(texts: List<String>, speed: Float = rate) {
        if (!ElevenLabsVoice.enabled(appContext)) return
        val tag = screen
        val list = texts.flatMap { ElevenLabsVoice.chunks(forSpeech(it)) }.distinct()
            .filter { !ElevenLabsVoice.isCached(appContext, it, speed) }
        if (list.isEmpty()) return
        Thread { for (t in list) ElevenLabsVoice.fetch(appContext, t, speed, null, tag) }.start()
    }

    /** Como [preload], pero espera a que lleguen (máximo [timeoutMs]). true si quedaron todas listas. */
    suspend fun preloadAndWait(texts: List<String>, timeoutMs: Long = 8000L): Boolean {
        if (!ElevenLabsVoice.enabled(appContext)) return true
        val speed = rate
        val tag = screen
        val list = texts.flatMap { ElevenLabsVoice.chunks(forSpeech(it)) }.distinct()
        val pending = list.filter { !ElevenLabsVoice.isCached(appContext, it, speed) }
        if (pending.isEmpty()) return true
        // Se piden en hilos aparte (de a 3 a la vez, sin saturar el servidor); si tarda mucho, la pantalla
        // sigue igual y lo que llegue después queda guardado para la próxima.
        val doneAll = kotlinx.coroutines.CompletableDeferred<Unit>()
        Thread {
            pending.chunked(3).forEach { group ->
                group.map { t -> Thread { ElevenLabsVoice.fetch(appContext, t, speed, null, tag) }.also { it.start() } }
                    .forEach { it.join() }
            }
            doneAll.complete(Unit)
        }.start()
        withTimeoutOrNull(timeoutMs) { doneAll.await() }
        return pending.all { ElevenLabsVoice.isCached(appContext, it, speed) }
    }

    /**
     * Para presentaciones, explicaciones e instrucciones (lo que NO es el ejercicio en sí).
     * Con voz solo si está encendido "Seri habla las instrucciones" (Configuración > Voz de Seri,
     * apagado por defecto para no gastar ElevenLabs). Si no, no gasta nada: si [showText], sale escrito
     * abajo el tiempo que tardaría en decirlo; si la pantalla ya lo muestra, no hace nada.
     */
    fun speakInstruction(text: String, showText: Boolean = true) {
        if (ElevenLabsVoice.speakInstructions(appContext)) { speak(text); return }
        gen++
        stopPlayer()
        if (showText) showText(gen, forSpeech(text), null)
    }

    /** Como [speakInstruction], pero espera a que termine (o a que se lea, si sale escrito). */
    suspend fun sayInstruction(text: String, showText: Boolean = true) {
        if (ElevenLabsVoice.speakInstructions(appContext)) { say(text); return }
        gen++
        stopPlayer()
        if (!showText || text.isBlank()) return
        val my = gen
        suspendCancellableCoroutine<Unit> { cont ->
            showText(my, forSpeech(text)) { if (cont.isActive) cont.resume(Unit) }
            cont.invokeOnCancellation { stop() }
        }
    }

    /** Velocidad de la voz: 1.0 normal, 0.5 muy lenta. */
    fun setRate(rate: Float) {
        this.rate = rate
    }

    fun stop() {
        gen++
        onDone = null
        onMain { stopPlayer(); endMouth(); caption = null }
    }

    /** En el hilo principal: ya mismo si estamos en él (para no apagar una frase que empiece justo después). */
    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    fun shutdown() {
        gen++
        onMain { stopPlayer() }
        onMain { caption = null }
        endMouth()
    }

    companion object {
        /** Cada aviso de "Seri no puede hablar" sale una sola vez cada vez que abres la app. */
        private val warned = java.util.Collections.synchronizedSet(HashSet<String>())

        /**
         * Lo que Seri está diciendo cuando no hay voz (sale escrito en pantalla con SeriCaption).
         * null = nada que mostrar. Es uno solo para toda la app: siempre habla una sola Seri a la vez.
         */
        var caption by mutableStateOf<String?>(null)
            private set

        /**
         * Deja el texto listo para la voz: quita titubeos que la voz lee horrible
         * ("Mmm", "Eh...", "Hmm"), emojis, asteriscos y comillas, y cambia los puntos suspensivos por una coma.
         */
        fun forSpeech(text: String): String {
            var t = text
            t = t.replace(Regex("[\\p{So}\\p{Cs}\\u200D\\uFE0F]"), "")
            t = t.replace(Regex("[*_#\"“”«»()\\[\\]]"), "")
            t = t.replace(Regex("(?i)(^|[\\s,¡¿.])(m{2,}|h?m{2,}|e+h+|ah+m+|uff+|ejem)[.…,!?]*(?=\\s|$)"), "$1")
            t = t.replace(Regex("[¿¡](?=\\s|$)"), "")
            t = t.replace(Regex("\\.{2,}|…"), ",")
            t = t.replace(Regex("\\s*,\\s*([,.?!])"), "$1")
            t = t.replace(Regex("\\s+"), " ").trim().trimStart(',', ' ', '.')
            return t.ifBlank { text.trim() }
        }

        private const val STRONG = "aeoáéóàèò"
        private fun openness(c: Char): Float = when (c.lowercaseChar()) {
            'a', 'á' -> 1f
            'e', 'é' -> 0.7f
            'o', 'ó' -> 0.75f
            'i', 'í', 'ï' -> 0.4f
            'u', 'ú', 'ü' -> 0.45f
            else -> 0.5f
        }
        private fun wideness(c: Char): Float = when (c.lowercaseChar()) {
            'a', 'á' -> 0.6f
            'e', 'é' -> 0.8f
            'i', 'í', 'ï' -> 1f
            'o', 'ó' -> 0.15f
            'u', 'ú', 'ü' -> 0f
            else -> 0.5f
        }
        private fun isVowel(c: Char) = c.lowercaseChar() in "aeiouáéíóúüï"

        /**
         * Sílabas aproximadas del español: cada grupo de vocales es una sílaba
         * (a, e, o seguidas se separan; i y u se pegan a la vocal vecina).
         * Devuelve la apertura y el ancho de la boca de cada sílaba. La vocal con tilde abre más (énfasis).
         */
        fun syllables(word: String): Pair<List<Float>, List<Float>> {
            val opens = ArrayList<Float>()
            val wides = ArrayList<Float>()
            var i = 0
            while (i < word.length) {
                if (!isVowel(word[i])) { i++; continue }
                var main = word[i]
                var j = i + 1
                while (j < word.length && isVowel(word[j])) {
                    val prev = word[j - 1]
                    val strongBoth = prev.lowercaseChar() in STRONG && word[j].lowercaseChar() in STRONG
                    val accentedWeak = word[j] in "íú"
                    if (strongBoth || accentedWeak) break
                    if (word[j].lowercaseChar() in STRONG) main = word[j]
                    j++
                }
                var o = openness(main)
                if (main in "áéíóú") o = (o + 0.25f).coerceAtMost(1f)
                opens.add(o)
                wides.add(wideness(main))
                i = j
            }
            if (opens.isEmpty()) { opens.add(0.5f); wides.add(0.5f) }
            // una "m", "b" o "p" al empezar cierra los labios: la primera sílaba abre un poco menos
            if (word.first().lowercaseChar() in "mbp" && opens.size > 1) opens[0] = opens[0] * 0.85f
            return opens to wides
        }
    }
}
