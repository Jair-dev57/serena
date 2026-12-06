package com.example.serena.ui.screens

import androidx.compose.runtime.*
import com.example.serena.data.ExerciseEntity
import com.example.serena.data.SOFT_SEPARATOR

/**
 * Hablar suave: tres partes seguidas en un solo ejercicio.
 * 1) Inicio suave (empezar cada palabra con aire), 2) Alargar, 3) Contacto suave.
 * Al terminar la tercera cuenta como un solo ejercicio hecho.
 */
@Composable
fun SoftSpeechScreen(
    exercise: ExerciseEntity,
    onFinish: (ExerciseEntity?) -> Unit,
    content: List<String> = emptyList()
) {
    var part by remember { mutableStateOf(0) }
    // content = frases de alargar + SOFT_SEPARATOR + frases de inicio suave (cualquiera puede venir vacia)
    val stretch = remember(content) { content.takeWhile { it != SOFT_SEPARATOR } }
    val starts = remember(content) { content.dropWhile { it != SOFT_SEPARATOR }.drop(1) }

    fun next(done: ExerciseEntity?) {
        if (done == null) onFinish(null)
        else if (part < 2) part += 1
        else onFinish(exercise)
    }

    key(part) {
        when (part) {
            0 -> TalkScreen(exercise = exercise.copy(shortName = "Inicio"), onFinish = ::next, content = starts)
            1 -> PacerScreen(exercise = exercise.copy(shortName = "Alargar"), mode = PacerMode.ALARGAR, onFinish = ::next, content = stretch)
            else -> PacerScreen(exercise = exercise.copy(shortName = "Contacto"), mode = PacerMode.CONTACTO, onFinish = ::next)
        }
    }
}
