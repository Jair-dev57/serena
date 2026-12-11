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
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Box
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
        val gs = gestures?.perEvent?.firstOrNull { g -> g.startSec == open.startSec }?.gestures.orEmpty()
        MomentDetail(videoPath, open, gs) { watching = null }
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

private val Verde = Color(0xFF7FD1AE)
private val Naranja = Color(0xFFF0A040)

/** Un momento marcado: UN solo video con los puntos de la cara moviéndose encima, y los gestos que se vieron. */
@Composable
private fun MomentDetail(path: String, ev: VoiceEvent, gestures: List<com.example.serena.data.voice.GestureTag>, onBack: () -> Unit) {
    val start = (ev.startSec - 1.5f).coerceAtLeast(0f)
    val end = minOf(ev.endSec + 1f, start + 6f)
    var track by remember { mutableStateOf<com.example.serena.data.voice.FaceFrames.Track?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var replay by remember { mutableStateOf(0) }
    LaunchedEffect(path, ev.startSec) {
        track = withContext(Dispatchers.Default) { com.example.serena.data.voice.FaceFrames.track(path, start, end) }
        loaded = true
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("← Volver al informe", color = BlueAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onBack() }.padding(vertical = 4.dp))
        Text("${clock(ev.startSec)} · ${eventText(ev)}", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        if (!loaded) {
            Text("Preparando tu video con los puntos de la cara…", color = BlueAccent, fontSize = 13.sp)
        } else {
            key(replay) { MomentPlayback(path, start, end, ev, track, gestures) }
            if (track == null || track!!.frames.isEmpty()) {
                Text("No pude ver tu cara en este tramo, por eso no hay puntos.", color = TextSecondary, fontSize = 12.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("● Normal", color = Verde, fontSize = 12.sp)
                Text("● Medio", color = Naranja, fontSize = 12.sp)
                Text("● Alto", color = Rojo, fontSize = 12.sp)
            }
            Text("▶ Ver otra vez", color = BlueAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { replay++ }.padding(vertical = 4.dp))
        }
        if (gestures.isEmpty()) Text("Gestos: ninguno claro en este momento (todo normal).", color = TextSecondary, fontSize = 13.sp)
        else gestures.forEach {
            Text("● ${it.text} · ${if (it.level >= 2) "alto" else "medio"}", color = if (it.level >= 2) Rojo else Naranja, fontSize = 14.sp)
        }
        val ctx = androidx.compose.ui.platform.LocalContext.current
        var answer by remember(path, ev.startSec) { mutableStateOf(com.example.serena.data.voice.LabelStore.get(ctx, path, ev)) }
        Column(Modifier.fillMaxWidth().background(BgCard, RoundedCornerShape(16.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("¿Fue un bloqueo de verdad?", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(true to "Sí, fue un bloqueo", false to "No, hablé bien").forEach { (v, label) ->
                    val sel = answer == v
                    Text(
                        label, color = if (sel) BgCard else TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(if (sel) BlueAccent else Color(0x22FFFFFF), RoundedCornerShape(50))
                            .clickable {
                                com.example.serena.data.voice.LabelStore.save(ctx, path, ev, v, gestures.map { it.text })
                                answer = v
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
            Text(
                if (answer == null) "Tu respuesta se guarda en tu teléfono y sirve para enseñarle a Seri a detectar mejor tus bloqueos."
                else "Guardado. Llevas ${com.example.serena.data.voice.LabelStore.count(ctx)} momentos etiquetados.",
                color = TextSecondary, fontSize = 11.sp
            )
        }
    }
}

private class PlayerHolder { var player: MediaPlayer? = null }

/** El video y, encima, los puntos de la cara. Verde = normal, naranja = medio, rojo = alto, mientras dura el bloqueo. */
@Composable
private fun MomentPlayback(
    path: String, startSec: Float, endSec: Float, ev: VoiceEvent,
    track: com.example.serena.data.voice.FaceFrames.Track?,
    gestures: List<com.example.serena.data.voice.GestureTag>
) {
    val holder = remember { PlayerHolder() }
    var posSec by remember { mutableStateOf(startSec) }
    val aspect = if (track != null) track.width / track.height.toFloat() else 0f
    val loopEnd = (track?.frames?.lastOrNull()?.t ?: endSec) + 0.1f

    LaunchedEffect(Unit) {
        while (true) {
            val p = holder.player
            if (p != null) {
                try {
                    val ps = p.currentPosition / 1000f
                    posSec = ps
                    // Al terminar el tramo con puntos, vuelve a empezar (así los puntos nunca se quedan sin cara)
                    if (ps > loopEnd) {
                        if (Build.VERSION.SDK_INT >= 26) p.seekTo((startSec * 1000).toLong(), MediaPlayer.SEEK_CLOSEST) else p.seekTo((startSec * 1000).toInt())
                    }
                } catch (e: Exception) {}
            }
            delay(30)
        }
    }

    // Solo mientras dura el momento marcado se pintan los gestos; fuera de él todo es normal (verde)
    val inEvent = posSec >= ev.startSec - 0.2f && posSec <= ev.endSec + 0.3f
    fun colorOf(zone: String): Color {
        val level = if (inEvent) gestures.filter { it.zone == zone }.maxOfOrNull { it.level } ?: 0 else 0
        return when (level) { 2 -> Rojo; 1 -> Naranja; else -> Verde }
    }
    val worst = if (inEvent) gestures.maxOfOrNull { it.level } ?: 0 else 0

    Box(Modifier.fillMaxWidth().height(380.dp).clip(RoundedCornerShape(14.dp))) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val tv = TextureView(ctx)
                fun fit(vw: Int, vh: Int) {
                    if (vw <= 0 || vh <= 0 || tv.width == 0 || tv.height == 0) return
                    val videoAspect = if (aspect > 0f) aspect else vw / vh.toFloat()
                    val viewAspect = tv.width / tv.height.toFloat()
                    val m = Matrix()
                    if (videoAspect > viewAspect) m.setScale(1f, viewAspect / videoAspect, tv.width / 2f, tv.height / 2f)
                    else m.setScale(videoAspect / viewAspect, 1f, tv.width / 2f, tv.height / 2f)
                    tv.setTransform(m)
                }
                tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                        val p = MediaPlayer()
                        holder.player = p
                        try {
                            p.setDataSource(path)
                            p.setSurface(Surface(st))
                            p.setOnVideoSizeChangedListener { _, vw, vh -> fit(vw, vh) }
                            p.setOnSeekCompleteListener { it.start() }
                            p.setOnPreparedListener { mp ->
                                fit(mp.videoWidth, mp.videoHeight)
                                val ms = (startSec * 1000).toInt()
                                if (Build.VERSION.SDK_INT >= 26) mp.seekTo(ms.toLong(), MediaPlayer.SEEK_CLOSEST) else mp.seekTo(ms)
                            }
                            p.prepareAsync()
                        } catch (e: Exception) {
                            p.release(); holder.player = null
                        }
                    }
                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                        holder.player?.release(); holder.player = null
                        return true
                    }
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                }
                tv
            }
        )
        if (track != null && track.frames.isNotEmpty()) {
            Canvas(Modifier.fillMaxSize()) {
                // Mismo recuadro que usa el video (centrado, sin deformar)
                val viewAspect = size.width / size.height
                val rw = if (aspect > viewAspect) size.width else size.height * aspect
                val rh = if (aspect > viewAspect) size.width / aspect else size.height
                val left = (size.width - rw) / 2f
                val top = (size.height - rh) / 2f
                val frames = track.frames
                val i = frames.indexOfLast { it.t <= posSec }.coerceAtLeast(0)
                val a = frames[i]
                val b = frames.getOrNull(i + 1)
                // Si en ese instante no se vio la cara, se sigue mostrando el punto más cercano (hasta 0.8 s)
                if (kotlin.math.abs(a.t - posSec) > 0.8f) return@Canvas
                val f = if (b != null && b.t > a.t && b.t - a.t < 0.3f) ((posSec - a.t) / (b.t - a.t)).coerceIn(0f, 1f) else 0f
                fun zone(name: String, color: Color, r: Float, closed: Boolean) {
                    val la = a.groups[name].orEmpty()
                    val lb = b?.groups?.get(name).orEmpty()
                    la.forEachIndexed { li, line ->
                        val other = lb.getOrNull(li)
                        val pts = line.mapIndexed { pi, pt ->
                            val q = if (f > 0f && other != null && other.size == line.size) other[pi] else pt
                            val x = pt.x + (q.x - pt.x) * f
                            val y = pt.y + (q.y - pt.y) * f
                            Offset(left + x / track.width * rw, top + y / track.height * rh)
                        }
                        for (k in 0 until pts.size - 1) {
                            drawLine(color.copy(alpha = 0.65f), pts[k], pts[k + 1], strokeWidth = 2.5f)
                            drawCircle(color, r * 0.6f, Offset((pts[k].x + pts[k + 1].x) / 2f, (pts[k].y + pts[k + 1].y) / 2f))
                        }
                        if (closed && pts.size > 2) drawLine(color.copy(alpha = 0.65f), pts.last(), pts.first(), strokeWidth = 2.5f)
                        pts.forEach { drawCircle(color, r, it) }
                    }
                }
                zone("cara", colorOf("cara").let { if (it == Verde) Verde.copy(alpha = 0.7f) else it }, 3.5f, true)
                zone("nariz", Verde.copy(alpha = 0.8f), 3f, false)
                zone("cejas", colorOf("cejas"), 4.5f, false)
                zone("ojos", colorOf("ojos"), 4.5f, true)
                zone("labios", colorOf("labios"), 4.5f, true)
            }
        }
        // Etiqueta arriba: dice cuándo está el bloqueo y qué tan fuerte fue
        val badgeColor = if (!inEvent) Verde else if (worst >= 2) Rojo else Naranja
        val badge = if (!inEvent) "Normal" else when (ev.type) {
            VoiceEvent.Type.POSIBLE_BLOQUEO -> "BLOQUEO"
            VoiceEvent.Type.REPETICION -> "REPETICIÓN"
            VoiceEvent.Type.ALARGAMIENTO -> "ALARGAMIENTO"
            else -> "PAUSA"
        }
        Text(
            "● $badge",
            color = Color.Black,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp).background(badgeColor, RoundedCornerShape(999.dp)).padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
