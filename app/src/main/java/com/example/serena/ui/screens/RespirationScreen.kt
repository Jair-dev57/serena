package com.example.serena.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.ExerciseEntity
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.SeriPose
import com.example.serena.ui.components.friendlyName
import com.example.serena.ui.components.hapticTick
import com.example.serena.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class Kind { INHALE, HOLD, EXHALE }

private data class Phase(val kind: Kind, val name: String, val seconds: Int, val instruction: String, val targetSize: Float)

/** Un patron de respiracion: segundos de inhalar, sostener y exhalar, y cuantos ciclos. */
private data class Pattern(val inhale: Int, val hold: Int, val exhale: Int, val cycles: Int) {
    fun phases(): List<Phase> = buildList {
        add(Phase(Kind.INHALE, "Inhala", inhale, "Toma aire por la nariz: la barriga se infla", 1f))
        if (hold > 0) add(Phase(Kind.HOLD, "Sostén", hold, "Guarda el aire un momento, sin tensión", 1f))
        add(Phase(Kind.EXHALE, "Exhala", exhale, "Suelta el aire suave, como un suspiro", 0.55f))
    }

    companion object {
        val DEFAULT = Pattern(3, 0, 5, 7)

        /** Lee "3-0-5-7" (inhala-sostén-exhala-ciclos). Si viene raro, usa el de siempre. */
        fun parse(content: List<String>): Pattern {
            val n = content.firstOrNull()?.split("-")?.mapNotNull { it.trim().toIntOrNull() }
            if (n == null || n.size != 4) return DEFAULT
            val (i, h, e, c) = n
            return if (i in 2..8 && h in 0..6 && e in 2..12 && c in 3..12) Pattern(i, h, e, c) else DEFAULT
        }
    }
}

@Composable
fun BreathingScreen(
    exercise: ExerciseEntity,
    onFinish: (ExerciseEntity?) -> Unit,
    content: List<String> = emptyList()
) {
    val pattern = remember(content) { Pattern.parse(content) }
    val phases = remember(pattern) { pattern.phases() }
    val cycles = pattern.cycles

    var cycle by remember { mutableStateOf(0) }
    var phaseIndex by remember { mutableStateOf(0) }
    var secondsLeft by remember { mutableStateOf(phases[0].seconds) }
    var paused by remember { mutableStateOf(false) }
    val sizeAnim = remember { Animatable(0.55f) }
    // 0..1 dentro de la fase actual: mueve el aire que entra y sale
    val phaseAnim = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val voice = remember { com.example.serena.audio.SeriVoice(context) }
    var soundOn by remember { mutableStateOf(true) }

    // Sonido de respiración + un toque suave al empezar cada fase (sostener es en silencio)
    fun playPhase(index: Int) {
        view.hapticTick()
        val p = phases[index]
        if (soundOn && p.kind != Kind.HOLD) {
            com.example.serena.audio.BreathSound.play(p.seconds.toFloat(), p.kind == Kind.INHALE)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            com.example.serena.audio.BreathSound.stop()
            voice.shutdown()
        }
    }

    fun goToPhase(newCycle: Int, newPhaseIndex: Int) {
        cycle = newCycle
        phaseIndex = newPhaseIndex
        val p = phases[newPhaseIndex]
        secondsLeft = p.seconds
        playPhase(newPhaseIndex)
        scope.launch {
            sizeAnim.animateTo(p.targetSize, animationSpec = tween(durationMillis = p.seconds * 1000, easing = LinearEasing))
        }
        scope.launch {
            phaseAnim.snapTo(0f)
            phaseAnim.animateTo(1f, animationSpec = tween(durationMillis = p.seconds * 1000, easing = LinearEasing))
        }
    }

    fun advance(): Boolean {
        val nextPhase = phaseIndex + 1
        if (nextPhase < phases.size) {
            goToPhase(cycle, nextPhase)
            return true
        }
        val nextCycle = cycle + 1
        if (nextCycle < cycles) {
            goToPhase(nextCycle, 0)
            return true
        }
        onFinish(exercise)
        return false
    }

    LaunchedEffect(Unit) {
        // Seri te guía con su voz y luego empieza el sonido
        voice.speak("Respira conmigo. Inhala por la nariz, suelta suave.")
        delay(3500)
        goToPhase(0, 0)
        while (true) {
            delay(1000)
            if (paused) continue
            secondsLeft -= 1
            if (secondsLeft <= 0) {
                advance()
            }
        }
    }

    val currentPhase = phases[phaseIndex]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Cerrar",
                tint = TextSecondary,
                modifier = Modifier.clickable { onFinish(null) }
            )
            Icon(
                if (soundOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                contentDescription = "Sonido",
                tint = TextSecondary,
                modifier = Modifier.clickable {
                    soundOn = !soundOn
                    if (!soundOn) com.example.serena.audio.BreathSound.stop()
                }
            )
        }
        Spacer(modifier = Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            repeat(cycles) { index ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .background(if (index < cycle) GreenSuccess else BgCardIcon, shape = RoundedCornerShape(2.dp))
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))

        Text(friendlyName(exercise).uppercase(), color = BlueAccent, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(6.dp))
        Text(currentPhase.name, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center
        ) {
            val airColor = BlueAccent
            // Aire: puntos que entran hacia Seri al inhalar y salen al exhalar; un anillo que acompaña
            Canvas(modifier = Modifier.size(320.dp)) {
                val c = Offset(size.width / 2f, size.height * 0.46f)
                val t = phaseAnim.value
                val maxR = size.minDimension / 2f
                val minR = maxR * 0.38f
                // anillo suave que crece al inhalar y se encoge al exhalar
                drawCircle(
                    airColor.copy(alpha = 0.10f + 0.10f * sizeAnim.value),
                    radius = minR + (maxR - minR) * 0.5f * (0.4f + sizeAnim.value),
                    center = c
                )
                val dots = 14
                for (i in 0 until dots) {
                    val angle = (2 * PI * i / dots) + (if (currentPhase.kind == Kind.HOLD) 0.0 else 0.35 * t)
                    // inhalar: de afuera hacia adentro; exhalar: de adentro hacia afuera; sostener: quietos
                    val r = when (currentPhase.kind) {
                        Kind.INHALE -> maxR - (maxR - minR) * t
                        Kind.EXHALE -> minR + (maxR - minR) * t
                        Kind.HOLD -> minR
                    }
                    val fade = when (currentPhase.kind) {
                        Kind.INHALE -> 0.15f + 0.6f * t
                        Kind.EXHALE -> 0.75f * (1f - t)
                        Kind.HOLD -> 0.6f
                    }
                    drawCircle(
                        airColor.copy(alpha = fade.coerceIn(0f, 1f)),
                        radius = 5f + 3f * (i % 3),
                        center = Offset(c.x + (r * cos(angle)).toFloat(), c.y + (r * sin(angle)).toFloat())
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Todo el cuerpo de Seri sube y baja con el aire, y la barriga se infla más
                Seri(
                    SeriPose.RESPIRA, size = 240.dp, bellyScale = 0.6f + 0.8f * sizeAnim.value,
                    modifier = Modifier.scale(0.94f + 0.10f * sizeAnim.value)
                )
                Text(secondsLeft.toString(), color = TextPrimary, fontSize = 40.sp, fontWeight = FontWeight.Light)
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        Text(currentPhase.instruction, color = TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(20.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(BgCard, shape = RoundedCornerShape(18.dp))
                    .clickable {
                        paused = !paused
                        if (paused) com.example.serena.audio.BreathSound.stop()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, contentDescription = null, tint = TextSecondary)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(BlueAccent, shape = RoundedCornerShape(18.dp))
                    .clickable { advance() }
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Siguiente paso", color = BgPage, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
