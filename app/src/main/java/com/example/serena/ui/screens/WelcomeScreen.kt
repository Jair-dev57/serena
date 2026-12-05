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

    val GOALS = listOf(
        "Hablar con más fluidez",
        "Perder el miedo a hablar",
        "Entrevistas de trabajo",
        "Hablar en público",
        "Llamadas por teléfono",
        "Hablar más claro y con calma"
    )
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

    fun minutesFor(a: OnboardingAnswers) = if (!a.aiPlan) a.minutes else when (level(a)) { "Leve" -> 10; "Moderado" -> 15; else -> 20 }
    fun daysFor(a: OnboardingAnswers) = if (!a.aiPlan) a.days else if (level(a) == "Leve") 5 else 6

    fun weekRows(a: OnboardingAnswers): List<PlanRow> {
        val situation = when {
            "Llamadas por teléfono" in a.hardWhen || a.goal == "Llamadas por teléfono" -> "Práctica de llamadas"
            "Entrevistas" in a.hardWhen || a.goal == "Entrevistas de trabajo" -> "Práctica de entrevista"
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
