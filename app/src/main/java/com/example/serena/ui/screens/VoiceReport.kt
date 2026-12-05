package com.example.serena.ui.screens

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.voice.VoiceEvent
import com.example.serena.data.voice.VoiceMetrics
import com.example.serena.ui.theme.*

private val Rojo = Color(0xFFE0704F)

fun clock(sec: Float): String {
    val s = sec.toInt()
    return "%d:%02d".format(s / 60, s % 60)
}

fun eventText(e: VoiceEvent): String = when (e.type) {
    VoiceEvent.Type.POSIBLE_BLOQUEO -> "Pausa de %.1f s (posible bloqueo)".format(e.lengthSec)
    VoiceEvent.Type.PAUSA_LARGA -> "Pausa de %.1f s".format(e.lengthSec)
    VoiceEvent.Type.REPETICION -> "Sonidos repetidos (posible repetición)"
    VoiceEvent.Type.ALARGAMIENTO -> "Sonido alargado %.1f s".format(e.lengthSec)
}

/** Lo que se midió en la voz de un video: números, línea de tiempo y los momentos marcados. */
@Composable
fun VoiceReportBlock(
    m: VoiceMetrics,
    gestures: com.example.serena.data.voice.GestureSummary? = null,
    text: com.example.serena.data.voice.VoiceStore.ReportText? = null,
    videoPath: String? = null
) {
    var watching by remember { mutableStateOf<VoiceEvent?>(null) }
    if (!m.usable) {
        Text(m.note ?: "No pude medir tu voz.", color = OrangeStreak, fontSize = 13.sp)
        return
    }
    // El detalle de un momento se muestra aquí mismo (sin abrir otra ventana encima)
    val open = watching
    if (open != null && videoPath != null) {
        val tags = gestures?.perEvent?.firstOrNull { g -> g.startSec == open.startSec }?.tags.orEmpty()
        MomentDetail(videoPath, open, tags) { watching = null }
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Stat("%.0f".format(m.blocksPerMin), "posibles bloqueos por minuto", Rojo, Modifier.weight(1f))
        Stat("%.1f s".format(m.longestPauseSec), "pausa más larga", TextPrimary, Modifier.weight(1f))
        Stat("${m.wordsPerMin}", "palabras por minuto", TextPrimary, Modifier.weight(1f))
    }
    Spacer(Modifier.height(10.dp))
    Column(Modifier.fillMaxWidth().background(BgCard, RoundedCornerShape(18.dp)).padding(12.dp)) {
        Text("Tu video, momento a momento", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Timeline(m)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("0:00", color = TextSecondary, fontSize = 10.sp)
            Text("● marcado", color = Rojo, fontSize = 10.sp)
            Text(clock(m.durationSec), color = TextSecondary, fontSize = 10.sp)
        }
    }
    val marked = m.events.filter { it.type != VoiceEvent.Type.PAUSA_LARGA }.take(8)
    if (marked.isEmpty()) {
        Spacer(Modifier.height(8.dp))
        Text(
            "No marqué bloqueos en este video. A solas es común que casi no aparezcan: no significa que no tengas tartamudez. " +
                "Tu plan sigue tus respuestas y Seri te irá poniendo retos con presión (llamadas, preguntas sorpresa) para que se note.",
            color = TextPrimary, fontSize = 13.sp
        )
    }
    if (marked.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        marked.forEach {
            val tags = gestures?.perEvent?.firstOrNull { g -> g.startSec == it.startSec }?.tags.orEmpty()
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).then(if (videoPath != null) Modifier.clickable { watching = it } else Modifier)
            ) {
                Text(clock(it.startSec), color = Rojo, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(46.dp))
                Column {
                    Text(eventText(it), color = TextPrimary, fontSize = 13.sp)
                    if (tags.isNotEmpty()) Text(tags.joinToString(" · "), color = TextSecondary, fontSize = 12.sp)
                }
            }
        }
    }
    if (videoPath != null && marked.isNotEmpty()) {
        Text("Toca un momento para verlo en tu video y comprobar si está bien marcado.", color = BlueAccent, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    }
    if (gestures != null && !gestures.usable && gestures.note != null) {
        Spacer(Modifier.height(6.dp))
        Text(gestures.note, color = OrangeStreak, fontSize = 12.sp)
    }
    if (text != null) {
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().background(BgCard, RoundedCornerShape(16.dp)).padding(12.dp)) {
            Text("Seri notó", color = BlueAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(text.resumen, color = TextPrimary, fontSize = 14.sp)
            text.consejos.forEach { Text("• $it", color = TextPrimary, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)) }
        }
    }
    Spacer(Modifier.height(6.dp))
    Text(
        "Se mide solo con el sonido: una pausa larga puede ser un bloqueo o solo pensar. Los gestos son lo que se ve en tu cara en esos momentos. Sirve para comparar tus videos entre sí, no es un diagnóstico.",
        color = TextSecondary, fontSize = 11.sp
    )
}

@Composable
private fun Stat(value: String, label: String, color: Color, modifier: Modifier) {
    Column(
        modifier.background(BgCard, RoundedCornerShape(16.dp)).padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = color, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = TextSecondary, fontSize = 10.sp, textAlign = TextAlign.Center, lineHeight = 12.sp)
    }
}

@Composable
private fun Timeline(m: VoiceMetrics) {
    Canvas(Modifier.fillMaxWidth().height(64.dp)) {
        val bins = m.envelope.size.coerceAtLeast(1)
        val step = size.width / bins
        val mid = size.height * 0.42f
        m.envelope.forEachIndexed { i, v ->
            val h = (4f + v * (size.height * 0.7f))
            drawRoundRect(
                color = BlueAccent.copy(alpha = if (v < 0.05f) 0.25f else 0.8f),
                topLeft = Offset(i * step + step * 0.15f, mid - h / 2f),
                size = Size(step * 0.7f, h),
                cornerRadius = CornerRadius(step / 2f)
            )
        }
        val total = m.durationSec.coerceAtLeast(1f)
        m.events.filter { it.type != VoiceEvent.Type.PAUSA_LARGA }.forEach {
            val x = (it.startSec + it.endSec) / 2f / total * size.width
            drawCircle(Rojo, 5f, Offset(x, size.height - 8f))
        }
    }
}

/** Un momento marcado: la cara con sus zonas, los gestos que se vieron y el video desde un poco antes. */
@Composable
private fun MomentDetail(path: String, ev: VoiceEvent, tags: List<String>, onBack: () -> Unit) {
    val start = (ev.startSec - 1.5f).coerceAtLeast(0f)
    var snap by remember { mutableStateOf<com.example.serena.data.voice.FaceFrames.Snapshot?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(path, ev.startSec) {
        val t = ev.startSec + minOf(ev.lengthSec, 2f) / 2f
        snap = withContext(Dispatchers.Default) { com.example.serena.data.voice.FaceFrames.snapshot(path, t) }
        loaded = true
    }
    fun marked(vararg words: String) = tags.any { t -> words.any { t.contains(it) } }
    val gold = Color(0xFFE9C46A)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("← Volver al informe", color = BlueAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onBack() }.padding(vertical = 4.dp))
        Text("${clock(ev.startSec)} · ${eventText(ev)}", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        val sn = snap
        if (sn != null) {
            val img = remember(sn) { sn.bitmap.asImageBitmap() }
            Canvas(Modifier.fillMaxWidth().aspectRatio(sn.bitmap.width / sn.bitmap.height.toFloat()).clip(RoundedCornerShape(14.dp))) {
                drawImage(img, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
                val k = size.width / sn.bitmap.width
                // Cada zona se dibuja con trazo fino, puntos y puntos intermedios (más densa y fácil de ver)
                fun zone(name: String, color: Color, r: Float, closed: Boolean) {
                    sn.groups[name].orEmpty().forEach { line ->
                        val pts = line.map { Offset(it.x * k, it.y * k) }
                        for (i in 0 until pts.size - 1) {
                            drawLine(color.copy(alpha = 0.55f), pts[i], pts[i + 1], strokeWidth = 2f)
                            drawCircle(color, r * 0.6f, Offset((pts[i].x + pts[i + 1].x) / 2f, (pts[i].y + pts[i + 1].y) / 2f))
                        }
                        if (closed && pts.size > 2) drawLine(color.copy(alpha = 0.55f), pts.last(), pts.first(), strokeWidth = 2f)
                        pts.forEach { drawCircle(color, r, it) }
                    }
                }
                zone("cara", if (marked("cabeza")) gold else BlueAccent.copy(alpha = 0.7f), 4f, true)
                zone("nariz", BlueAccent.copy(alpha = 0.8f), 3.5f, false)
                zone("cejas", if (marked("cejas")) gold else BlueAccent, 5f, false)
                zone("ojos", if (marked("ojos", "Parpadea")) gold else BlueAccent, 5f, true)
                zone("labios", if (marked("boca", "labios")) Rojo else BlueAccent, 5f, true)
            }
            Text("Dorado o rojo: la zona donde se vio el gesto.", color = TextSecondary, fontSize = 11.sp)
        } else if (!loaded) {
            Text("Buscando tu cara en ese momento…", color = BlueAccent, fontSize = 12.sp)
        } else {
            Text("No pude ver tu cara en ese momento.", color = TextSecondary, fontSize = 12.sp)
        }
        if (tags.isEmpty()) Text("Gestos: ninguno claro en este momento.", color = TextSecondary, fontSize = 13.sp)
        else tags.forEach { Text("• $it", color = TextPrimary, fontSize = 14.sp) }
        var replay by remember { mutableStateOf(0) }
        key(replay) { MomentVideo(path, start) }
        Text("▶ Ver otra vez", color = BlueAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable { replay++ }.padding(vertical = 4.dp))
    }
}

/** Reproduce el video desde [startSec]. Usa TextureView (no SurfaceView) para que no se quede trabado dentro de una lista que se mueve. */
@Composable
private fun MomentVideo(path: String, startSec: Float) {
    AndroidView(
        modifier = Modifier.fillMaxWidth().height(300.dp),
        factory = { ctx ->
            val tv = TextureView(ctx)
            var player: MediaPlayer? = null
            fun fit(vw: Int, vh: Int) {
                if (vw <= 0 || vh <= 0 || tv.width == 0 || tv.height == 0) return
                val videoAspect = vw / vh.toFloat()
                val viewAspect = tv.width / tv.height.toFloat()
                val m = Matrix()
                if (videoAspect > viewAspect) m.setScale(1f, viewAspect / videoAspect, tv.width / 2f, tv.height / 2f)
                else m.setScale(videoAspect / viewAspect, 1f, tv.width / 2f, tv.height / 2f)
                tv.setTransform(m)
            }
            tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                    val p = MediaPlayer()
                    player = p
                    try {
                        p.setDataSource(path)
                        p.setSurface(Surface(st))
                        p.setOnVideoSizeChangedListener { _, vw, vh -> fit(vw, vh) }
                        p.setOnSeekCompleteListener { it.start() }
                        p.setOnPreparedListener { mp ->
                            fit(mp.videoWidth, mp.videoHeight)
                            val ms = (startSec * 1000).toInt()
                            if (Build.VERSION.SDK_INT >= 26) mp.seekTo(ms.toLong(), MediaPlayer.SEEK_PREVIOUS_SYNC) else mp.seekTo(ms)
                        }
                        p.prepareAsync()
                    } catch (e: Exception) {
                        p.release(); player = null
                    }
                }
                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                    player?.release(); player = null
                    return true
                }
                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
            }
            tv
        }
    )
}
