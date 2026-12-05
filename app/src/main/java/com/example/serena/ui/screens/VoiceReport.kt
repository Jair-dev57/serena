package com.example.serena.ui.screens

import androidx.compose.foundation.Canvas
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
fun VoiceReportBlock(m: VoiceMetrics, gestures: com.example.serena.data.voice.GestureSummary? = null, text: com.example.serena.data.voice.VoiceStore.ReportText? = null) {
    if (!m.usable) {
        Text(m.note ?: "No pude medir tu voz.", color = OrangeStreak, fontSize = 13.sp)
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
    if (marked.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        marked.forEach {
            val tags = gestures?.perEvent?.firstOrNull { g -> g.startSec == it.startSec }?.tags.orEmpty()
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(clock(it.startSec), color = Rojo, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(46.dp))
                Column {
                    Text(eventText(it), color = TextPrimary, fontSize = 13.sp)
                    if (tags.isNotEmpty()) Text(tags.joinToString(" · "), color = TextSecondary, fontSize = 12.sp)
                }
            }
        }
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
