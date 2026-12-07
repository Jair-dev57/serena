package com.example.serena.data

/**
 * La lista de ejercicios de Serena (diciembre 2026).
 * Los ejercicios viejos no se borran de la base de datos (tu historial los usa):
 * los repetidos solo se esconden, y los nuevos se agregan si faltan.
 */
object ExerciseCatalog {
    /** Repetidos (ahora dentro de "Leer") y Escaneo, que ahora es la evaluacion del mes en Progreso. */
    val hidden = setOf("Ritmo", "Metronomo", "Escaneo", "Alargar", "Contacto", "Inicio")

    /** Orden en Practicar. */
    val order = listOf("Sosten", "Suave", "Lectura", "Charla", "PullOut", "Voluntario", "Pensar")

    /** Ejercicios que se hacen una vez por semana (cuentan como hechos 7 dias). */
    val weekly = emptySet<String>()

    /** La evaluacion del mes (video + autoevaluacion), se abre desde Progreso. */
    const val MONTHLY = "Escaneo"

    private data class Info(val shortName: String, val name: String, val description: String, val minutes: Int)

    private val updates = listOf(
        Info("Sosten", "Respirar", "Respiracion suave de barriga antes de hablar", 1),
        Info("Lectura", "Leer", "Lee con calma; el ritmo es opcional", 6),
        Info("Inicio", "Inicio suave", "Empieza cada palabra con aire, sin golpe", 5),
        Info("Charla", "Conversar", "Responde preguntas hablando con calma", 6),
        Info("PullOut", "Soltar bloqueo", "Si te trabas, suelta la tension y desliza el sonido", 5),
        Info("Escaneo", "Evaluacion del mes", "Lee el mismo texto cada mes y compara", 2)
    )

    private val added = listOf(
        ExerciseEntity(
            name = "Hablar suave", shortName = "Suave",
            description = "Inicio suave, alargar y contacto suave, uno tras otro",
            durationMinutes = 6, difficulty = Difficulty.MEDIO, category = ExerciseCategory.MOLDEAMIENTO, icon = "graphic_eq"
        ),
        ExerciseEntity(
            name = "Alargar", shortName = "Alargar",
            description = "Habla prolongada: alarga cada palabra y sube la velocidad poco a poco",
            durationMinutes = 5, difficulty = Difficulty.MEDIO, category = ExerciseCategory.MOLDEAMIENTO, icon = "graphic_eq"
        ),
        ExerciseEntity(
            name = "Contacto suave", shortName = "Contacto",
            description = "Toca suave labios y lengua en p, t, k, b, d, g",
            durationMinutes = 4, difficulty = Difficulty.MEDIO, category = ExerciseCategory.MOLDEAMIENTO, icon = "mic"
        ),
        ExerciseEntity(
            name = "Tartamudeo suave", shortName = "Voluntario",
            description = "Repite a proposito la primera silaba, suave y sin tension, para perderle el miedo",
            durationMinutes = 4, difficulty = Difficulty.SUAVE, category = ExerciseCategory.DESENSIBILIZACION, icon = "mic"
        ),
        ExerciseEntity(
            name = "Pensar distinto", shortName = "Pensar",
            description = "Cambia el miedo de antes de hablar por un pensamiento mas justo",
            durationMinutes = 4, difficulty = Difficulty.SUAVE, category = ExerciseCategory.DESENSIBILIZACION, icon = "chat_bubble"
        )
    )

    /** Pone al dia los ejercicios guardados en el telefono. Se puede llamar siempre. */
    suspend fun sync(dao: ExerciseDao) {
        updates.forEach { dao.updateInfo(it.shortName, it.name, it.description, it.minutes) }
        added.forEach { if (dao.countByShortName(it.shortName) == 0) dao.insertAll(listOf(it)) }
    }

    /** Lo que se muestra: sin los repetidos y en el orden de [order]. */
    fun visible(all: List<ExerciseEntity>): List<ExerciseEntity> =
        all.filter { it.shortName !in hidden }
            .sortedBy { order.indexOf(it.shortName).let { i -> if (i < 0) order.size else i } }
}
