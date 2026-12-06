package com.example.serena.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.SeriPose
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import com.example.serena.ui.components.hapticTick
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.ExerciseEntity
import com.example.serena.ui.theme.*
import com.example.serena.ui.components.friendlyName
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class Phase(val name: String, val seconds: Int, val instruction: String, val targetSize: Float)

// Respiracion suave de barriga, como antes de hablar (sin aguantar el aire). 7 ciclos, casi 1 minuto.
private val phases = listOf(
    Phase("Inhala", 3, "Toma aire por la nariz: la barriga se infla", 1f),
    Phase("Exhala", 5, "Suelta el aire suave, como un suspiro", 0.55f)
)
private const val CYCLES = 7

@Composable
fun BreathingScreen(
    exercise: ExerciseEntity,
    onFinish: (ExerciseEntity?) -> Unit
) {
    var cycle by remember { mutableStateOf(0) }
    var phaseIndex by remember { mutableStateOf(0) }
    var secondsLeft by remember { mutableStateOf(phases[0].seconds) }
    var paused by remember { mutableStateOf(false) }
    val sizeAnim = remember { Animatable(0.55f) }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val voice = remember { com.example.serena.audio.SeriVoice(context) }
    var soundOn by remember { mutableStateOf(true) }

    // Sonido de respiración + un toque suave al empezar cada fase
    fun playPhase(index: Int) {
        view.hapticTick()
        if (soundOn) com.example.serena.audio.BreathSound.play(phases[index].seconds.toFloat(), index == 0)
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
        secondsLeft = phases[newPhaseIndex].seconds
        playPhase(newPhaseIndex)
        scope.launch {
            sizeAnim.animateTo(
                phases[newPhaseIndex].targetSize,
                animationSpec = tween(durationMillis = phases[newPhaseIndex].seconds * 1000)
            )
        }
    }

    fun advance(): Boolean {
        val nextPhase = phaseIndex + 1
        if (nextPhase < phases.size) {
            goToPhase(cycle, nextPhase)
            return true
        }
        val nextCycle = cycle + 1
        if (nextCycle < CYCLES) {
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
        playPhase(0)
        scope.launch {
            sizeAnim.animateTo(phases[0].targetSize, animationSpec = tween(durationMillis = phases[0].seconds * 1000))
        }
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
            repeat(CYCLES) { index ->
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
        Text(currentPhase.name, color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(20.dp))

        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center
        ) {
            // Seri respira contigo: su barriga crece al inhalar y baja al exhalar
            Box(
                modifier = Modifier
                    .size(280.dp)
                    .background(
                        Brush.radialGradient(listOf(BlueAccent.copy(alpha = 0.10f + 0.10f * sizeAnim.value), Color.Transparent)),
                        CircleShape
                    )
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Seri(SeriPose.RESPIRA, size = 240.dp, bellyScale = 0.6f + 0.8f * sizeAnim.value)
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