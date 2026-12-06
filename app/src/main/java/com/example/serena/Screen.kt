package com.example.serena

import com.example.serena.data.ExerciseEntity

/**
 * Pantallas que se abren encima de las pestanas (Inicio, Ejercicios, Diario, Progreso, Perfil).
 *
 * MainActivity guarda una pila de estas pantallas: abrir una la pone arriba y el boton
 * Atras del telefono quita la de arriba. Con la pila vacia se ven las pestanas.
 */
sealed interface Screen {
    data object EditProfile : Screen
    data object ChangePassword : Screen
    data object Journal : Screen
    data object Situations : Screen
    data object Warmup : Screen
    data object Profile : Screen

    /** Fiesta de Seri al terminar la sesión del día. */
    data object Celebration : Screen

    /** Un ejercicio en curso. */
    data class Exercise(
        val exercise: ExerciseEntity,
        /** Frases o temas de la sesion del dia (vacio = los de siempre). */
        val content: List<String> = emptyList(),
        /** true = las frases son un guion de una situacion (se leen, no se conversa con Seri). */
        val script: Boolean = false
    ) : Screen

    /** Autoevaluacion de un ejercicio recien terminado. */
    data class Assessment(val exercise: ExerciseEntity) : Screen
}
