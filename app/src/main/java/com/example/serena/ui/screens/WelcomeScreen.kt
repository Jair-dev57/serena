package com.example.serena.ui.screens

import android.content.Context
import com.example.serena.data.voice.VoiceMetrics

/** Lo que el usuario contó en el primer uso, y el plan que sale de eso. Todo queda en el teléfono. */
data class OnboardingAnswers(
    val goal: String? = null,
    val hardWhen: Set<String> = emptySet(),
    val easyWhen: Set<String> = emptySet(),
    val blocks: Set<String> = emptySet(),
    val impact: Int = 5,
    val anxiety: Int = 5,
    val aiPlan: Boolean = true,
    val minutes: Int = 15,
    val days: Int = 6
)

data class PlanRow(val day: String, val text: String)

object Welcome {
    private const val PREFS = "serena_bienvenida"

    /** Para qué entrena: sirve para cualquiera, tartamudee o no. */
    const val GOAL_STUTTER = "Tartamudez"
    val GOALS = listOf(
        "Hablar con más calma",
        "Presentaciones y hablar en público",
        "Llamadas por teléfono",
        "Entrevistas de trabajo",
        "Sentirme seguro al hablar",
        GOAL_STUTTER
    )
    /** Una frase corta de Seri bajo cada meta. */
    val GOAL_HINTS = mapOf(
        "Hablar con más calma" to "Ritmo y aire",
        "Presentaciones y hablar en público" to "Voz firme frente a otros",
        "Llamadas por teléfono" to "Sin nervios al contestar",
        "Entrevistas de trabajo" to "Responder con claridad",
        "Sentirme seguro al hablar" to "Menos miedo, más tú",
        GOAL_STUTTER to "Fluidez paso a paso"
    )

    /** Las preguntas de tartamudez solo salen si eligió esa meta (o una vieja que ya la implicaba). */
    fun isStutterGoal(goal: String?) = goal == GOAL_STUTTER || goal == "Hablar con más fluidez"

    /** Lo que Seri te dice en Inicio según tu meta. */
    fun homeLine(goal: String?): String? = when (goal) {
        null -> null
        "Hablar con más calma", "Hablar más claro y con calma" -> "Hoy, despacio y con aire."
        "Presentaciones y hablar en público", "Hablar en público" -> "Cada práctica es un ensayo."
        "Llamadas por teléfono" -> "Un paso más cerca de esa llamada."
        "Entrevistas de trabajo" -> "Practica hoy lo que dirás mañana."
        "Sentirme seguro al hablar", "Perder el miedo a hablar" -> "Tu voz ya vale. Vamos a usarla."
        else -> "Sin prisa: cada día cuenta."
    }
    val HARD = listOf(
        "Llamadas por teléfono", "Pedir comida o pagar", "Presentarme", "Hablar con mi jefe",
        "Entrevistas", "Con desconocidos", "En grupo", "Leer en voz alta"
    )
    val EASY = listOf("A solas", "Con mi familia", "Cantando", "Con mi mascota")
    val BLOCKS = listOf(
        "Repito sonidos: pa-pa-papá", "Alargo: mmmmamá", "Me quedo trabado sin sonido",
        "Cambio palabras", "Evito hablar"
    )
    const val VIDEO_TEXT = "Cuéntame de ti: di tu nombre y a qué te dedicas, qué hiciste ayer y qué te gustaría poder decir sin miedo. Habla normal, sin esforzarte."

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun seen(c: Context) = prefs(c).getBoolean("vista", false)
    fun goal(c: Context): String? = prefs(c).getString("meta", null)

    fun answers(c: Context): OnboardingAnswers {
        val p = prefs(c)
        return OnboardingAnswers(
            goal = p.getString("meta", null),
            hardWhen = p.getStringSet("dificil", emptySet()) ?: emptySet(),
            easyWhen = p.getStringSet("facil", emptySet()) ?: emptySet(),
            blocks = p.getStringSet("bloqueos", emptySet()) ?: emptySet(),
            impact = p.getInt("impacto", 5),
            anxiety = p.getInt("ansiedad", 5),
            aiPlan = p.getBoolean("plan_ia", true),
            minutes = p.getInt("minutos", 15),
            days = p.getInt("dias", 6)
        )
    }

    fun saveAnswers(c: Context, a: OnboardingAnswers) {
        prefs(c).edit()
            .putString("meta", a.goal)
            .putStringSet("dificil", a.hardWhen)
            .putStringSet("facil", a.easyWhen)
            .putStringSet("bloqueos", a.blocks)
            .putInt("impacto", a.impact)
            .putInt("ansiedad", a.anxiety)
            .putBoolean("plan_ia", a.aiPlan)
            .putInt("minutos", a.minutes)
            .putInt("dias", a.days)
            .apply()
    }

    /** Para verla otra vez desde Configuración. Las respuestas anteriores se quedan como punto de partida. */
    fun reset(c: Context) {
        prefs(c).edit().putBoolean("vista", false).apply()
    }

    fun finish(c: Context, signedAt: Long) {
        prefs(c).edit().putBoolean("vista", true).putLong("acuerdo_firmado", signedAt).apply()
    }

    // --- El plan ---

    /** Estimación con tus respuestas (no es un diagnóstico). */
    fun level(a: OnboardingAnswers, voice: VoiceMetrics? = null): String {
        val score = score(a, voice)
        return when {
            score < 8 -> "Leve"
            score < 15 -> "Moderado"
            else -> "Severo"
        }
    }

    private fun score(a: OnboardingAnswers, voice: VoiceMetrics?): Int {
        var score = a.impact + a.anxiety
        if ("Me quedo trabado sin sonido" in a.blocks) score += 1
        if ("Evito hablar" in a.blocks) score += 1
        // Lo medido en el video suma un poco: más pausas largas por minuto, más peso
        if (voice != null && voice.usable) {
            score += when {
                voice.blocksPerMin >= 10f -> 3
                voice.blocksPerMin >= 5f -> 2
                voice.blocksPerMin >= 2f -> 1
                else -> 0
            }
        }
        return score
    }

    /** 0f (leve) a 1f (severo), para la barra de colores. */
    fun levelPosition(a: OnboardingAnswers, voice: VoiceMetrics? = null) = (score(a, voice) / 25f).coerceIn(0.03f, 0.97f)

    fun observations(a: OnboardingAnswers, voice: VoiceMetrics? = null): List<String> = buildList {
        if (voice != null && voice.usable) {
            add("En tu video marqué ${voice.blocks} posibles bloqueos y ${voice.repetitions} tramos con sonidos repetidos.")
            if (voice.longestPauseSec >= 1f) add("Tu pausa más larga duró %.1f segundos.".format(voice.longestPauseSec))
        }
        if (a.hardWhen.isNotEmpty()) add("Te cuesta más en: ${a.hardWhen.take(3).joinToString(", ").lowercase()}.")
        if (a.easyWhen.isNotEmpty()) add("Fluyes mejor ${a.easyWhen.take(2).joinToString(" y ").lowercase()}: ahí está tu base.")
        if (a.blocks.isNotEmpty()) add("Tu bloqueo suele ser: ${a.blocks.first().substringBefore(":").lowercase()}.")
        if (a.anxiety >= 7) add("La ansiedad pesa: vamos a trabajarla con calma desde la primera semana.")
    }

    fun minutesFor(a: OnboardingAnswers) = if (!a.aiPlan) a.minutes else if (!isStutterGoal(a.goal)) 10 else when (level(a)) { "Leve" -> 10; "Moderado" -> 15; else -> 20 }
    fun daysFor(a: OnboardingAnswers) = if (!a.aiPlan) a.days else if (!isStutterGoal(a.goal) || level(a) == "Leve") 5 else 6

    fun weekRows(a: OnboardingAnswers): List<PlanRow> {
        val situation = when {
            "Llamadas por teléfono" in a.hardWhen || a.goal == "Llamadas por teléfono" -> "Práctica de llamadas"
            "Entrevistas" in a.hardWhen || a.goal == "Entrevistas de trabajo" -> "Práctica de entrevista"
            a.goal == "Presentaciones y hablar en público" -> "Leer en voz alta · Conversar"
            else -> "Conversar"
        }
        val all = listOf(
            PlanRow("L", "Respirar · Alargar · Inicio suave"),
            PlanRow("M", "Contacto suave · Leer"),
            PlanRow("X", "Pensar distinto · Conversar"),
            PlanRow("J", "Soltar bloqueo · Leer"),
            PlanRow("V", situation),
            PlanRow("S", "Conversar libre")
        )
        return all.take(daysFor(a).coerceIn(3, 6))
    }
}
