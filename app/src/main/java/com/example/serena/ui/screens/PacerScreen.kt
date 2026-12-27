package com.example.serena.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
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
import com.example.serena.audio.SeriVoice
import com.example.serena.data.ExerciseEntity
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.SeriDorado
import com.example.serena.ui.components.SeriPose
import com.example.serena.ui.components.friendlyName
import com.example.serena.ui.components.SeriMotion
import com.example.serena.ui.theme.*
import kotlinx.coroutines.delay

/** Alargar = habla prolongada. Contacto = contacto suave en p, t, k, b, d, g. */
enum class PacerMode { ALARGAR, CONTACTO, VOLUNTARIO }

/** Primera silaba aproximada: hasta la primera vocal (y la que sigue si es otra vocal no, solo una). */
private fun firstSyllable(word: String): String {
    val vowels = "aeiouáéíóúüAEIOUÁÉÍÓÚ"
    val i = word.indexOfFirst { it in vowels }
    return if (i < 0) word.take(2) else word.take(i + 1)
}

private val defaultProlonged = listOf(
    "Me llamo Jair",
    "Hoy amanece lento y en calma",
    "Me gusta el olor del café en la mañana",
    "Mañana voy a llamar a mi amigo para salir",
    "Siempre hablo con calma, sin afán, y me tomo mi tiempo"
)

internal val defaultContact = listOf(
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
            when (mode) {
                PacerMode.ALARGAR -> defaultProlonged
                PacerMode.CONTACTO -> defaultContact.shuffled().take(8)
                PacerMode.VOLUNTARIO -> defaultProlonged
            }
        }
    }
    var phraseIndex by remember { mutableStateOf(0) }
    var wordIndex by remember { mutableStateOf(-1) }
    var paused by remember { mutableStateOf(false) }

    val words = remember(phraseIndex) { phrases[phraseIndex].split(" ").filter { it.isNotBlank() } }

    // Empieza muy lento y sube la velocidad poco a poco a lo largo de las frases
    // Si Hablar suave sono "muy robot" la ultima vez, se empieza un nivel mas rapido (menos exagerado)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val bonus = remember {
        if (mode == PacerMode.ALARGAR &&
            ctx.getSharedPreferences("serena_suave", android.content.Context.MODE_PRIVATE).getInt("naturalidad", 0) == 1) 1 else 0
    }
    val speed = (phraseIndex * speeds.size / phrases.size + bonus).coerceIn(0, speeds.lastIndex)

    // Seri habla: explica el ejercicio al empezar y dice cada frase como ejemplo antes de tu turno
    val voice = remember { SeriVoice(ctx, "Hablar a ritmo") }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }
    val instruction = when (mode) {
        PacerMode.ALARGAR -> "Escucha cómo la digo yo, estirando cada palabra. Luego tú."
        PacerMode.CONTACTO -> "Toca suave la primera letra, como una pluma. Escucha y luego tú."
        PacerMode.VOLUNTARIO -> "Repite la primera sílaba a propósito, suave y sin tensión. Escucha y luego tú."
    }
    fun example(phrase: String): String = when (mode) {
        // En voluntario Seri dice "ma... mañana" para mostrar la repetición suave
        PacerMode.VOLUNTARIO -> phrase.split(" ").filter { it.isNotBlank() }
            .joinToString(" ") { if (it.length > 2) firstSyllable(it) + "... " + it else it }
        else -> phrase
    }

    // Gestos de Seri en tu turno (cuando una palabra se ilumina)
    //  Alargar: se inclina hacia adelante, como estirando el sonido
    //  Contacto: los labios se acercan, se tocan suave (sale un anillo) y se abren
    //  Voluntario: dos saltitos blandos, uno por cada repetición de la primera sílaba
    val gesture = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(wordIndex) {
        if (wordIndex !in words.indices) { gesture.animateTo(0f, androidx.compose.animation.core.tween(500)); return@LaunchedEffect }
        when (mode) {
            PacerMode.ALARGAR -> gesture.animateTo(1f, androidx.compose.animation.core.tween(500, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            PacerMode.CONTACTO -> {
                gesture.snapTo(0f)
                gesture.animateTo(1f, androidx.compose.animation.core.tween(speeds[speed].second.toInt() / 2, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                gesture.animateTo(0f, androidx.compose.animation.core.tween(speeds[speed].second.toInt() / 2, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            }
            PacerMode.VOLUNTARIO -> {
                repeat(2) {
                    gesture.snapTo(0f)
                    gesture.animateTo(1f, androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                    gesture.animateTo(0f, androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                }
            }
        }
    }
    val g = gesture.value
    val myTurn = !voice.speaking && wordIndex in words.indices
    val motionNow = when {
        !myTurn -> SeriMotion(gazeX = 0f)
        mode == PacerMode.ALARGAR -> SeriMotion(lean = 3.5f * g, happy = false)
        // lips: 1 = abiertos, 0 = se tocan
        mode == PacerMode.CONTACTO -> SeriMotion(lips = 1f - g, ring = if (g > 0.85f) (g - 0.85f) / 0.15f else 0f, tongue = if (words[wordIndex].firstOrNull()?.lowercaseChar() in listOf('t', 'd')) g else 0f)
        else -> SeriMotion(lift = g, squash = if (g < 0.15f) 0.6f * (1f - g / 0.15f) else 0f)
    }

    // Todo corre solo: Seri dice la frase, ilumina una palabra a la vez, descansa y pasa a la siguiente
    LaunchedEffect(phraseIndex) {
        wordIndex = -1
        delay(400)
        // Instrucción: sin voz salvo que esté encendido en Configuración (sale escrita abajo). La frase de ejemplo sí la dice Seri.
        if (phraseIndex == 0) voice.sayInstruction(instruction)
        while (paused) delay(100)
        // Alargar: Seri habla más despacio según la velocidad del momento
        voice.setRate(if (mode == PacerMode.ALARGAR) listOf(0.55f, 0.7f, 0.85f)[speed] else 0.85f)
        voice.say(example(phrases[phraseIndex]))
        voice.setRate(0.9f)
        delay(700)
        for (i in words.indices) {
            while (paused) delay(100)
            wordIndex = i
            delay(speeds[speed].second)
        }
        wordIndex = words.size
        delay(2200)
        while (paused) delay(100)
        if (phraseIndex < phrases.size - 1) phraseIndex += 1 else onFinish(exercise)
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
                modifier = Modifier.clickable { voice.stop(); onFinish(null) }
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
        Text(friendlyName(exercise), color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())

        Seri(
            if (mode == PacerMode.ALARGAR) SeriPose.ALARGA else SeriPose.SUAVE,
            size = 170.dp,
            speech = voice,
            motion = motionNow,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Text(
            if (voice.speaking) "Escucha a Seri…"
            else if (mode == PacerMode.ALARGAR) "Alarga cada palabra mientras se ilumina, sin cortar la voz"
            else if (mode == PacerMode.VOLUNTARIO) "Repite la primera sílaba a propósito, suave y sin tensión"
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
                            } else if (mode == PacerMode.VOLUNTARIO && word.length > 2) {
                                append(firstSyllable(word)); append("-"); append(word)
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

        // Velocidad actual (sube sola) y pausa
        Text(
            speeds[speed].first,
            color = TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(56.dp)
                .background(BgCard, RoundedCornerShape(20.dp))
                .clickable { paused = !paused },
            contentAlignment = Alignment.Center
        ) {
            Icon(if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, contentDescription = if (paused) "Seguir" else "Pausar", tint = TextSecondary)
        }
    }
}
