package com.example.serena.data

import java.util.concurrent.TimeUnit

data class DailyTip(val category: String, val text: String)

/** Consejos locales (sin internet). Cambian una vez al dia, todos los usuarios ven el mismo ese dia. */
object DailyTips {

    private val tips = listOf(
        // Respiracion
        DailyTip("Respiración", "Antes de una conversación importante, haz tres respiraciones lentas desde el abdomen. Tu cuerpo entiende que no hay prisa."),
        DailyTip("Respiración", "No necesitas llenar los pulmones al máximo para hablar. Una inhalación cómoda es suficiente."),
        DailyTip("Respiración", "Si sientes tensión en el pecho, suelta el aire despacio antes de empezar la frase."),
        DailyTip("Respiración", "Practica 4-7-8 antes de dormir: además de relajarte, entrenas el control de tu respiración."),
        DailyTip("Respiración", "Hablar mientras exhalas suavemente hace que las palabras fluyan con menos esfuerzo."),
        DailyTip("Respiración", "Cuando te apures, vuelve a la respiración. Es tu ancla en cualquier momento."),
        // Concienciacion
        DailyTip("Concienciación", "Observa sin juzgar: notar dónde aparece la tensión (labios, mandíbula, garganta) ya es un avance."),
        DailyTip("Concienciación", "Grábate una vez por semana. Escucharte con calma te ayuda a ver tu progreso real."),
        DailyTip("Concienciación", "Identifica tus palabras o situaciones difíciles. Conocerlas les quita parte de su poder."),
        DailyTip("Concienciación", "Tu tartamudez no define tu valor ni lo que tienes para decir."),
        DailyTip("Concienciación", "Nota qué haces para evitar un bloqueo (cambiar palabras, mirar a otro lado). Reconocerlo es el primer paso para soltarlo."),
        DailyTip("Concienciación", "Después de hablar, pregúntate: ¿qué salió bien? Entrena tu atención en lo positivo también."),
        // Moldeamiento
        DailyTip("Moldeamiento", "Empieza las palabras con un contacto suave de los labios y la lengua, como si las acariciaras."),
        DailyTip("Moldeamiento", "Hablar un poco más despacio no es hablar mal: es darte espacio para decirlo bien."),
        DailyTip("Moldeamiento", "Alarga suavemente la primera sílaba cuando sientas que viene un bloqueo."),
        DailyTip("Moldeamiento", "Leer en voz alta cinco minutos al día es un entrenamiento excelente para tu ritmo."),
        DailyTip("Moldeamiento", "Une las palabras de una frase como si fueran una sola ola de sonido."),
        DailyTip("Moldeamiento", "Las pausas son parte del habla natural. Úsalas a tu favor."),
        // Modificacion
        DailyTip("Modificación", "Si te bloqueas, no empujes. Suelta la tensión y desliza el sonido poco a poco."),
        DailyTip("Modificación", "Un bloqueo que manejas con calma es una victoria, aunque la palabra tarde en salir."),
        DailyTip("Modificación", "Practica el pull-out en momentos tranquilos para que te salga natural cuando lo necesites."),
        DailyTip("Modificación", "Terminar la palabra con suavidad después de un bloqueo le enseña a tu cuerpo otro camino."),
        DailyTip("Modificación", "No cambies la palabra que querías decir. Decirla, aunque cueste, te da más confianza."),
        // Desensibilizacion
        DailyTip("Desensibilización", "Hoy intenta una conversación que normalmente evitarías. Pequeños retos construyen gran confianza."),
        DailyTip("Desensibilización", "Contarle a alguien que tartamudeas puede quitarte mucha presión de encima."),
        DailyTip("Desensibilización", "Mantén el contacto visual durante un bloqueo. Muestra seguridad y te ayuda a ti también."),
        DailyTip("Desensibilización", "Hacer una llamada corta (preguntar un horario, pedir un domicilio) es una práctica real muy valiosa."),
        DailyTip("Desensibilización", "La mayoría de las personas se fijan más en lo que dices que en cómo lo dices."),
        DailyTip("Desensibilización", "Cada vez que hablas a pesar del miedo, el miedo se hace un poco más pequeño."),
        // Motivacion
        DailyTip("Motivación", "La constancia vale más que la perfección. Cinco minutos hoy suman mucho en un mes."),
        DailyTip("Motivación", "Compara tu progreso con tu yo de hace un mes, no con los demás."),
        DailyTip("Motivación", "Un mal día de habla no borra tus avances. Mañana es otra oportunidad."),
        DailyTip("Motivación", "Celebra las pequeñas victorias: una llamada, una pregunta en clase, un saludo tranquilo."),
        DailyTip("Motivación", "Tu voz merece ser escuchada, con o sin tartamudez."),
        DailyTip("Motivación", "Practicar cuando no tienes ganas es justo lo que construye el hábito."),
        DailyTip("Motivación", "Muchas personas que tartamudean son grandes oradores, actores y líderes. La fluidez se entrena."),
        DailyTip("Motivación", "Sé amable contigo mismo. Le hablarías con paciencia a un amigo; háblate igual."),
        DailyTip("Motivación", "Tu racha no es lo importante; lo importante es volver a practicar cada vez."),
        DailyTip("Motivación", "El progreso no es una línea recta. Los altibajos son parte del camino."),
        DailyTip("Motivación", "Hoy es un buen día para decir lo que quieres decir.")
    )

    fun forToday(): DailyTip {
        val epochDay = TimeUnit.MILLISECONDS.toDays(
            System.currentTimeMillis() + java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis())
        )
        return tips[(epochDay % tips.size).toInt()]
    }
}
