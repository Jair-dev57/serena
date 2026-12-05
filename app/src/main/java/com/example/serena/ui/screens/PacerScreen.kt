package com.example.serena.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.ExerciseEntity
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.SeriDorado
import com.example.serena.ui.components.SeriPose
import com.example.serena.ui.components.friendlyName
import com.example.serena.ui.theme.*
import kotlinx.coroutines.delay

/** Alargar = habla prolongada. Contacto = contacto suave en p, t, k, b, d, g. */
enum class PacerMode { ALARGAR, CONTACTO }

private val defaultProlonged = listOf(
    "Me llamo Jair",
    "Hoy amanece lento y en calma",
    "Me gusta el olor del café en la mañana",
    "Mañana voy a llamar a mi amigo para salir",
    "Siempre hablo con calma, sin afán, y me tomo mi tiempo"
)

private val defaultContact = listOf(
    "pan", "taza", "casa", "boca", "dedo", "gato",
    "Por favor", "Tengo una cita", "Quiero un café",
    "Buenos días", "Dame dos panes", "Gracias por todo",
    "Para mí es un placer", "Tomo el bus temprano", "Busco trabajo de diseño"
)

/** Velocidades: milisegundos que se ilumina cada palabra. */
private val speeds = listOf("Muy lento" to 1800L, "Lento" to 1100L, "Casi normal" to 650L)

/**
 * Las palabras se iluminan una por una a la velocidad elegida y tú las dices al mismo ritmo,
 * alargando la voz (Alargar) o tocando suave la primera letra (Contacto suave).
 */
@Composable
fun PacerScreen(
    exercise: ExerciseEntity,
    mode: PacerMode,
    onFinish: (ExerciseEntity?) -> Unit,
    content: List<String> = emptyList()
) {
    val phrases = remember(content, mode) {
        content.ifEmpty {
            if (mode == PacerMode.ALARGAR) defaultProlonged else defaultContact.shuffled().take(8)
        }
    }
    var phraseIndex by remember { mutableStateOf(0) }
    var wordIndex by remember { mutableStateOf(-1) }
    var running by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf(0) }

    val words = remember(phraseIndex) { phrases[phraseIndex].split(" ").filter { it.isNotBlank() } }

    // Ilumina una palabra a la vez
    LaunchedEffect(running, phraseIndex) {
        if (!running) return@LaunchedEffect
        for (i in words.indices) {
            wordIndex = i
            delay(speeds[speed].second)
        }
        wordIndex = words.size
        running = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Cerrar",
                tint = TextSecondary,
                modifier = Modifier.clickable { onFinish(null) }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                phrases.indices.forEach { index ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .background(if (index <= phraseIndex) GreenSuccess else BgCardIcon, RoundedCornerShape(2.dp))
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(friendlyName(exercise).uppercase(), color = BlueAccent, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())

        Seri(
            if (mode == PacerMode.ALARGAR) SeriPose.ALARGA else SeriPose.SUAVE,
            size = 170.dp,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Text(
            if (mode == PacerMode.ALARGAR) "Alarga cada palabra mientras se ilumina, sin cortar la voz"
            else "Toca suave labios y lengua en la primera letra, como una pluma",
            color = TextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        // La frase: la palabra de ahora en dorado, las ya dichas en verde
        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center
        ) {
            Text(
                buildAnnotatedString {
                    words.forEachIndexed { i, word ->
                        val color = when {
                            i == wordIndex -> SeriDorado
                            i < wordIndex -> BlueAccent
                            else -> TextPrimary
                        }
                        withStyle(SpanStyle(color = color, fontWeight = if (i == wordIndex) FontWeight.ExtraBold else FontWeight.Normal)) {
                            if (mode == PacerMode.CONTACTO && word.isNotEmpty()) {
                                // La primera letra subrayada: ahí va el toque suave
                                withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { append(word.first()) }
                                append(word.drop(1))
                            } else {
                                append(word)
                            }
                        }
                        if (i < words.size - 1) append(" ")
                    }
                },
                fontSize = 30.sp,
                lineHeight = 40.sp,
                textAlign = TextAlign.Center
            )
        }

        // Velocidad: empieza muy lento y sube cuando te salga fluido
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            speeds.forEachIndexed { i, (label, _) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(if (speed == i) BlueAccent else BgCard, RoundedCornerShape(14.dp))
                        .clickable(enabled = !running) { speed = i }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (speed == i) BgPage else TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val started = wordIndex >= 0
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(if (running) BgCardIcon else BgCard, RoundedCornerShape(18.dp))
                    .clickable(enabled = !running) {
                        wordIndex = -1
                        running = true
                    }
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    when {
                        running -> "Dilo ahora..."
                        started -> "Otra vez"
                        else -> "Empezar"
                    },
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(BlueAccent, RoundedCornerShape(18.dp))
                    .clickable(enabled = !running) {
                        if (phraseIndex < phrases.size - 1) {
                            phraseIndex += 1
                            wordIndex = -1
                        } else {
                            onFinish(exercise)
                        }
                    }
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (phraseIndex < phrases.size - 1) "Siguiente" else "Terminar",
                    color = BgPage,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
