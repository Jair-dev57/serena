package com.example.serena.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.audio.SeriVoice
import com.example.serena.data.ExerciseEntity
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.friendlyName
import com.example.serena.ui.components.seriPoseFor
import com.example.serena.ui.theme.*

/** Cómo se hace cada ejercicio: tres pasos cortos que Seri también dice en voz alta. */
private fun stepsFor(shortName: String): List<String> = when (shortName) {
    "Sosten" -> listOf(
        "Inhala por la nariz y llena la barriga.",
        "Suelta el aire despacio, como un suspiro.",
        "Sigue el sonido y a Seri: son 7 respiraciones."
    )
    "Suave" -> listOf(
        "Inicio suave: empieza cada palabra con un poquito de aire, sin golpe.",
        "Alargar: estira cada palabra siguiendo la luz.",
        "Contacto suave: toca la primera letra como una pluma."
    )
    "Lectura", "Metronomo" -> listOf(
        "Primero lees a la vez con Seri, en coro, despacio.",
        "Luego Seri dice una palabra y tú la repites; al final lees tú solo.",
        "Si te trabas, no pares: respira y sigue."
    )
    "Charla" -> listOf(
        "Seri te hace una pregunta.",
        "Respóndele hablando despacio, como en una charla de verdad.",
        "Se graba para que luego te escuches."
    )
    "PullOut" -> listOf(
        "Si te trabas, no empujes más fuerte.",
        "Suelta la tensión y desliza el sonido hacia afuera.",
        "Sigue con la palabra, sin repetir."
    )
    "Voluntario" -> listOf(
        "Verás cada palabra con su primera sílaba repetida, como ma-mañana.",
        "Repítela tú a propósito, suave y sin tensión, y sigue la palabra.",
        "Así le pierdes el miedo a trabarte: si lo haces tú, tú tienes el control."
    )
    "Pensar" -> listOf(
        "Escribe lo que te dice el miedo antes de hablar.",
        "Mira qué tan cierto es.",
        "Cámbialo por un pensamiento más justo."
    )
    "Escaneo" -> listOf(
        "Ponte frente a la cámara con buena luz.",
        "Lee el texto en voz alta, a tu ritmo.",
        "Lo comparamos con el del mes anterior."
    )
    else -> emptyList()
}

fun hasIntro(shortName: String) = stepsFor(shortName).isNotEmpty()

@Composable
fun ExerciseIntro(exercise: ExerciseEntity, onStart: () -> Unit, onClose: () -> Unit) {
    val steps = remember(exercise.shortName) { stepsFor(exercise.shortName) }
    val context = LocalContext.current
    val voice = remember { SeriVoice(context, "Explicaciones") }
    val title = friendlyName(exercise)
    val spoken = remember(steps) { title + ". " + steps.joinToString(" ") }

    // La explicación ya está escrita: Seri la dice solo si está encendido en Configuración (o si tocas el parlante)
    LaunchedEffect(Unit) { voice.speakInstruction(spoken, showText = false) }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .padding(20.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = TextSecondary, modifier = Modifier.clickable { voice.stop(); onClose() })
            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Escuchar de nuevo", tint = TextSecondary, modifier = Modifier.clickable { voice.speak(spoken) })
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Seri(seriPoseFor(exercise), size = 170.dp, speech = voice)
            Spacer(modifier = Modifier.height(8.dp))
            Text(title, color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(18.dp))
            steps.forEachIndexed { i, step ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .background(BgCard, shape = RoundedCornerShape(20.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${i + 1}", color = BlueAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(step, color = TextPrimary, fontSize = 15.sp)
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(BlueAccent, shape = RoundedCornerShape(24.dp))
                .clickable { voice.stop(); onStart() }
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Empezar", color = BgPage, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}
