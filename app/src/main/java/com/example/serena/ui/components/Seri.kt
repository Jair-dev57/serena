package com.example.serena.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import com.example.serena.data.ExerciseEntity
import com.example.serena.audio.SeriVoice

/**
 * Seri: el personaje de Serena. Un muñequito verde menta con un brote en la cabeza
 * que muestra con su cuerpo cómo se hace cada ejercicio.
 * Se dibuja con código (sin imágenes), en una cuadrícula de 160 x 140.
 */
/**
 * Gestos de Seri para cada ejercicio (todo entre 0 y 1 salvo lo que se indique).
 * La pantalla los mueve con animaciones suaves; Seri solo los dibuja.
 */
data class SeriMotion(
    /** Inclinación del cuerpo en grados (+ = hacia adelante, a la derecha). */
    val lean: Float = 0f,
    /** Salto: 0 en el piso, 1 arriba. */
    val lift: Float = 0f,
    /** Aplastarse al caer o al soltar la tensión (se ensancha y baja). Puede ser negativo: se estira. */
    val squash: Float = 0f,
    /** Tensión de bloqueo: ojos y boca apretados. */
    val tense: Float = 0f,
    /** Ojos contentos (^ ^) y sonrisa grande. */
    val happy: Boolean = false,
    /** Si no es null, saluda con el brazo derecho; el valor (-1..1) es el vaivén de la mano. */
    val wave: Float? = null,
    /** Si no es null, se dibujan los labios; 0 = cerrados (se tocan), 1 = abiertos. */
    val lips: Float? = null,
    /** Lengua arriba tocando (para la t y la d), 0..1. */
    val tongue: Float = 0f,
    /** Anillo suave que sale de la boca al tocar o soltar, 0..1 (0 = no hay). */
    val ring: Float = 0f,
    /** Hacia dónde mira: -1 izquierda, 1 derecha / -1 arriba, 1 abajo. */
    val gazeX: Float = 0f,
    val gazeY: Float = 0f,
    /** Nube sobre la cabeza: null = sin nube; 0 = gris con lluvia, 1 = menta y tranquila. */
    val cloud: Float? = null,
    /** Hojita dorada en el brote (0..1 = qué tan crecida). */
    val goldLeaf: Float = 0f,
    /** Tiembla rápido (bloqueo). */
    val shaking: Boolean = false,
    /** Saluda moviendo la mano sola. */
    val waving: Boolean = false,
    /** Estira el brazo derecho hacia adelante (para regar la planta), 0..1. La mano queda en (136, 74). */
    val reach: Float = 0f
) {
    companion object { val Still = SeriMotion() }
}

enum class SeriPose { HOLA, RESPIRA, SUAVE, ALARGA, LEE, LLAMA, MICROFONO, PIENSA, QUIETO }

/**
 * Etapas de Seri: nace de un huevo y crece con TODOS los días que practicas (no tienen que ser seguidos
 * y nunca se reinicia). Los números deben coincidir con ProgressCalculator.SERI_STAGE_DAYS.
 */
enum class SeriStage(val label: String, val fromDays: Int) {
    HUEVO("Huevo", 0),
    GRIETA("Huevo con grieta", 2),
    BROTE("Seri bebé", 3),
    CRECIENDO("Creciendo", 5),
    FUERTE("Fuerte", 15),
    SUPER("Súper Seri", 30),
    LEGENDARIO("Seri Legendario", 50);

    val next: SeriStage? get() = entries.getOrNull(ordinal + 1)
    val isEgg: Boolean get() = this == HUEVO || this == GRIETA

    companion object {
        fun forDays(days: Int): SeriStage = entries.last { days >= it.fromDays }
    }
}

/**
 * Cómo está Seri hoy. Mientras nace no le pasa nada; desde que empieza a crecer, cada día seguido
 * sin practicar lo debilita (y los días 3 y 5 se desarma una etapa). Al día 7 muere; al practicar, Vigía lo revive.
 */
enum class SeriMood {
    NORMAL, CANSADO, DEBIL, MUY_DEBIL, MUERTO;

    val weak: Boolean get() = this == CANSADO || this == DEBIL || this == MUY_DEBIL

    companion object {
        fun from(missed: Int, dead: Boolean): SeriMood = when {
            dead -> MUERTO
            missed >= 5 -> MUY_DEBIL
            missed >= 3 -> DEBIL
            missed >= 1 -> CANSADO
            else -> NORMAL
        }
    }
}

/** Estrellas doradas en el aura de Legendario: una cada 25 días después del día 50 (75, 100, 125...). */
fun seriStars(days: Int): Int = if (days >= 75) (days - 50) / 25 else 0

/** La etapa de Seri, cómo se siente y los días que cuentan este mes, para toda la app. */
val LocalSeriStage = compositionLocalOf { SeriStage.FUERTE }
val LocalSeriMood = compositionLocalOf { SeriMood.NORMAL }
val LocalSeriDays = compositionLocalOf { 0 }
val LocalSeriDaysSince = compositionLocalOf<Int?> { null }
/** Días seguidos sin practicar (cuentan solo desde que Seri empezó a crecer). */
val LocalSeriMissed = compositionLocalOf { 0 }
/** true cuando ya se calculó cómo está Seri (antes, la etapa es la de por defecto). */
val LocalSeriLoaded = compositionLocalOf { false }

val SeriMenta = Color(0xFF7FD1AE)
val SeriDorado = Color(0xFFE9C46A)
private val Oscuro = Color(0xFF062018)
private val Brote = Color(0xFF5FD39A)
private val Mejillas = Color(0xFFF2A7A0)

/** Qué pose usa Seri para cada ejercicio. */
fun seriPoseFor(exercise: ExerciseEntity): SeriPose = when (exercise.shortName) {
    "Sosten" -> SeriPose.RESPIRA
    "Inicio" -> SeriPose.SUAVE
    "Lectura", "Metronomo" -> SeriPose.LEE
    "Ritmo", "PullOut", "Alargar" -> SeriPose.ALARGA
    "Contacto", "Suave", "Voluntario" -> SeriPose.SUAVE
    "Pensar" -> SeriPose.PIENSA
    "Charla" -> SeriPose.MICROFONO
    "Escaneo" -> SeriPose.HOLA
    else -> SeriPose.QUIETO
}

/** Nombre corto y amable de cada ejercicio, para las pantallas con poco texto. */
fun friendlyName(exercise: ExerciseEntity): String = when (exercise.shortName) {
    "Sosten" -> "Respirar"
    "Lectura" -> "Leer"
    "Ritmo" -> "Ritmo"
    "Inicio" -> "Inicio suave"
    "Charla" -> "Conversar"
    "Metronomo" -> "Leer con ritmo"
    "Alargar" -> "Alargar"
    "Suave" -> "Hablar suave"
    "Contacto" -> "Contacto suave"
    "Voluntario" -> "Tartamudeo suave"
    "Pensar" -> "Pensar distinto"
    "PullOut" -> "Soltar bloqueo"
    "Escaneo" -> "Evaluación del mes"
    else -> exercise.name
}

/**
 * Dibuja a Seri.
 * @param bellyScale tamaño de la barriga (1 = normal). Si es null y la pose es RESPIRA, respira sola.
 * @param voice 0..1, qué tan fuerte suena tu voz: abre la boca y hace crecer las ondas.
 */
@Composable
fun Seri(
    pose: SeriPose,
    modifier: Modifier = Modifier,
    size: Dp = 120.dp,
    body: Color = SeriMenta,
    animate: Boolean = true,
    bellyScale: Float? = null,
    voice: Float? = null,
    /** 0..1: cuánto aire tiene Seri ahora (0 = vacío, 1 = lleno). Si se da, el cuerpo respira con ese valor. */
    breathLevel: Float? = null,
    /** Con breathLevel: true mientras exhala (sale un soplo de aire). */
    exhaling: Boolean = false,
    /** Gestos del ejercicio (saltos, labios, tensión, nube...). */
    motion: SeriMotion = SeriMotion.Still,
    /** La voz de Seri: si está hablando, su boca sigue las sílabas de lo que dice. */
    speech: SeriVoice? = null,
    stage: SeriStage = LocalSeriStage.current,
    mood: SeriMood = LocalSeriMood.current,
    /** Estrellas que giran en el aura de Legendario. */
    stars: Int = seriStars(LocalSeriDays.current)
) {
    val transition = rememberInfiniteTransition(label = "seri")
    // Movimiento propio de cada etapa: una sola fase lenta y suave (sin saltos bruscos)
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart),
        label = "idle"
    )
    val breath by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (animate) 1.3f else 1f,
        animationSpec = infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath"
    )
    val flame by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (animate) 1.08f else 1f,
        animationSpec = infiniteRepeatable(tween(600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "flame"
    )
    val ribbon by transition.animateFloat(
        initialValue = 0.05f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "ribbon"
    )

    // Vaivén suave (capa, bufanda, brote, saludo) y parpadeo de vez en cuando
    val sway by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "sway"
    )
    // Temblor y saludo rápidos (solo si el ejercicio los pide)
    val fast by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(170, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "fast"
    )
    val blink by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(keyframes {
            durationMillis = 4200
            1f at 0; 1f at 3900; 0f at 3980; 1f at 4100
        }),
        label = "blink"
    )

    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(30000, easing = LinearEasing), RepeatMode.Restart),
        label = "spin"
    )

    val belly = bellyScale ?: if (pose == SeriPose.RESPIRA) breath else 1f
    val bl = breathLevel?.coerceIn(0f, 1f)
    val ribbonProgress = if (animate) ribbon else 1f

    Canvas(modifier = modifier.size(width = size, height = size * (140f / 160f))) {
        val s = this.size.width / 160f
        val mo = if (motion.shaking || motion.waving)
            motion.copy(
                wave = if (motion.waving) fast else motion.wave,
                // El temblor es una vibración del cuerpo (sube y baja, se aprieta y se afloja), no un balanceo de lado a lado
                lift = motion.lift + if (motion.shaking) 0.1f * kotlin.math.abs(fast) else 0f,
                squash = motion.squash + if (motion.shaking) 0.25f * fast else 0f
            ) else motion
        // El Guardián (Legendario) tiene alas y corona: se dibuja un poco más pequeño para que quepa
        val fit = if (stage == SeriStage.LEGENDARIO) 0.84f else 1f
        if (stage.isEgg) {
            // Mientras es huevo: se mece de vez en cuando y brilla por dentro. En los ejercicios
            // brilla al ritmo de la respiración o de la voz de Seri (que guía desde adentro).
            val talk = if (speech != null && speech.speaking) speech.mouth else null
            val heartbeat = if (animate) { val u = (phase * 2f) % 1f; if (u < 0.15f) u / 0.15f else if (u < 0.3f) 1f - (u - 0.15f) / 0.15f * 0.7f else if (u < 0.45f) 0.3f + (u - 0.3f) / 0.15f * 0.6f else 0.9f * (1f - (u - 0.45f) / 0.55f) } else 0.3f
            val glow = (bl ?: talk ?: voice ?: heartbeat).coerceIn(0f, 1f)
            val w = if (animate && phase > 0.7f) { val u = (phase - 0.7f) / 0.3f; sin(u * 3f * PI.toFloat()) * 4f * (1f - u) } else 0f
            scale(scale = s, pivot = Offset.Zero) {
                drawSeriEgg(crack = if (stage == SeriStage.GRIETA) 1f else 0f, glow = 0.25f + 0.75f * glow, wobble = w)
            }
            return@Canvas
        }
        scale(scale = s, pivot = Offset.Zero) {
            scale(fit, pivot = Offset(80f, 84f)) {
              // Gestos del ejercicio: saltito, inclinación y aplastarse al caer
              translate(top = -mo.lift * 9f) {
               rotate(mo.lean, pivot = Offset(80f, 118f)) {
                scale(scaleX = 1f + 0.06f * mo.squash, scaleY = 1f - 0.06f * mo.squash, pivot = Offset(80f, 118f)) {
                if (stage == SeriStage.LEGENDARIO && stars > 0 && mood != SeriMood.MUERTO) rotate(spin, pivot = Offset(80f, 72f)) {
                    for (n in 0 until stars) {
                        val a = n.toFloat() / stars * 2f * PI.toFloat() - PI.toFloat() / 2f
                        drawStar(Offset(80f + cos(a) * 92f, 72f + sin(a) * 92f), 7f, SeriDorado)
                    }
                }
                // Débil: pierde color poco a poco. Muerto: gris, caído de lado y con una chispita en el pecho
                val sat = when (mood) { SeriMood.CANSADO -> 0.7f; SeriMood.DEBIL -> 0.45f; SeriMood.MUY_DEBIL -> 0.25f; SeriMood.MUERTO -> 0f; else -> 1f }
                withSaturation(sat, if (mood == SeriMood.MUERTO) 0.55f else 1f) {
                rotate(if (mood == SeriMood.MUERTO) -8f else 0f, pivot = Offset(80f, 124f)) {
                translate(top = if (mood == SeriMood.MUERTO) 4f else 0f) {
                idleMotion(if (animate) phase else 0f, if (mood != SeriMood.MUERTO) stage else null) {
                    // Respiración real: el cuerpo se ensancha y el pecho sube al inhalar, y baja al exhalar
                    val b = bl ?: 0f
                    scale(scaleX = 1f + 0.07f * b, scaleY = 1f + 0.04f * b, pivot = Offset(80f, 118f)) {
                        drawSeri(
                            pose, body, belly, voice, ribbonProgress, stage, mood, flame,
                            if (bl != null) (b * 2f - 1f) * 0.6f else if (animate) sway else 0f,
                            animate && blink < 0.5f && bl == null,
                            bl, exhaling, mo,
                            // La boca sigue lo que Seri dice (sílaba por sílaba); si no habla, usa el volumen de tu voz
                            if (speech != null && speech.speaking) speech.mouth else null,
                            speech?.wide ?: 0.5f
                        )
                    }
                }
                }
                }
                }
                if (mood == SeriMood.MUERTO) {
                    drawCircle(Color(0xFFC7F2DF).copy(alpha = 0.25f + 0.45f * (breath - 1f) / 0.3f), 5f, Offset(80f, 92f))
                    drawCircle(Color(0xFFC7F2DF), 2.5f, Offset(80f, 92f))
                }
                }
               }
              }
            }
        }
    }
}

/**
 * Cada etapa se mueve distinto, siempre suave:
 * Brote se mece de lado a lado, Creciendo da saltitos, Fuerte respira hondo e infla el pecho,
 * Súper Héroe flota con pose de héroe y el Guardián levita despacio. Débil o dormido: solo respira.
 */
private inline fun DrawScope.idleMotion(phase: Float, stage: SeriStage?, block: DrawScope.() -> Unit) {
    // Movimiento de reposo calmado y orgánico (antes cada etapa daba saltitos y bamboleos mecánicos).
    // Solo una respiración suave del pecho.
    val t = phase * 2f * PI.toFloat()
    val feet = Offset(80f, 118f)
    val breathe = (1f - cos(t)) / 2f                    // 0..1, un ciclo cada 4 s
    val float = if (stage == SeriStage.LEGENDARIO) sin(t * 0.5f) * 5f else 0f
    translate(top = float) {
        // Solo respira (sube y baja el pecho); el cuerpo ya no se mece de lado a lado
        scale(scaleX = 1f + 0.012f * breathe, scaleY = 1f + 0.022f * breathe, pivot = feet) { block() }
    }
}

/** Dos personajes conversando: hablan por turnos, el que habla abre la boca y se inclina un poquito. */
@Composable
fun SeriConversando(modifier: Modifier = Modifier, size: Dp = 120.dp) {
    val tr = rememberInfiniteTransition(label = "conv")
    val t by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(5000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val seriTurn = t < 0.5f
    val u = if (seriTurn) t * 2f else (t - 0.5f) * 2f
    val talk = 0.45f + 0.35f * sin(u * 2f * PI.toFloat() * 3f)
    Box(modifier = modifier.size(width = size, height = size * (140f / 160f))) {
        Seri(
            SeriPose.QUIETO, size = size * 0.62f, voice = if (seriTurn) talk else null,
            motion = SeriMotion(lean = if (seriTurn) 2f else 0f, gazeX = if (seriTurn) 0f else 0.8f),
            modifier = Modifier.align(Alignment.BottomStart)
        )
        Seri(
            SeriPose.SUAVE, size = size * 0.62f, body = SeriDorado, voice = if (!seriTurn) talk else null,
            motion = SeriMotion(lean = if (!seriTurn) -2f else 0f, gazeX = if (!seriTurn) 0f else -0.8f),
            modifier = Modifier.align(Alignment.BottomEnd)
        )
    }
}

/**
 * Seri en las tarjetas de Entrenar: cada uno hace un movimiento propio de su ejercicio, en bucle suave.
 * (Respirar respira, Leer mueve los ojos por el libro, Soltar bloqueo se aprieta y se suelta, etc.)
 */
@Composable
fun SeriPreview(shortName: String, modifier: Modifier = Modifier, size: Dp = 120.dp) {
    val tr = rememberInfiniteTransition(label = "preview")
    val t by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val tau = 2f * PI.toFloat()
    when (shortName) {
        "Sosten" -> {
            val b = (1f - cos(t * tau)) / 2f
            Seri(SeriPose.RESPIRA, size = size, modifier = modifier, bellyScale = 0.6f + 0.8f * b, breathLevel = b, exhaling = t > 0.5f)
        }
        "Lectura", "Metronomo" -> {
            // Los ojos recorren el renglón y vuelven al principio; la cabeza acompaña
            val line = (t * 2f) % 1f
            Seri(
                SeriPose.LEE, size = size, modifier = modifier,
                motion = SeriMotion(gazeX = -1f + 2f * line, gazeY = 0.7f, lean = 1.2f * sin(line * PI.toFloat()))
            )
        }
        "Alargar", "Ritmo" -> {
            // Estira el sonido: la cinta crece y él se inclina hacia adelante
            val p = (t * 1.25f).coerceAtMost(1f)
            Seri(SeriPose.ALARGA, size = size, modifier = modifier, voice = 0.25f + 0.75f * p, motion = SeriMotion(lean = 3f * sin(p * PI.toFloat())))
        }
        "Suave", "Inicio" -> {
            // Voz que sube suave: la boca se abre poco a poco y salen las ondas
            val v = ease(((t * 2f) % 1f))
            Seri(SeriPose.SUAVE, size = size, modifier = modifier, voice = 0.15f + 0.7f * v)
        }
        "Contacto" -> {
            val lips = 0.5f + 0.5f * cos(t * tau * 2f)
            Seri(SeriPose.SUAVE, size = size, modifier = modifier, motion = SeriMotion(lips = lips, ring = if (lips < 0.12f) 0.5f else 0f))
        }
        "Voluntario" -> {
            val h = if (t < 0.5f) abs(sin(t * tau * 2f)) else 0f
            Seri(
                SeriPose.SUAVE, size = size, modifier = modifier,
                motion = SeriMotion(lift = h, squash = if (h < 0.12f && t < 0.5f) 0.6f else 0f),
                voice = if (t < 0.5f) 0.35f else null
            )
        }
        "PullOut" -> {
            // Se aprieta y tiembla, suelta con un rebote suave y desliza el sonido
            if (t < 0.3f) Seri(SeriPose.ALARGA, size = size, modifier = modifier, motion = SeriMotion(tense = 1f, squash = 0.8f, shaking = true))
            else {
                val u = (t - 0.3f) / 0.7f
                Seri(
                    SeriPose.ALARGA, size = size, modifier = modifier,
                    motion = SeriMotion(squash = -kotlin.math.exp(-4f * u) * cos(u * 10f), ring = if (u < 0.5f) u * 2f else 0f),
                    voice = if (u > 0.45f) 0.6f else null
                )
            }
        }
        "Pensar" -> {
            val k = if (t < 0.45f) t * 0.3f else ease(((t - 0.45f) / 0.35f).coerceIn(0f, 1f)).let { 0.14f + 0.86f * it }
            Seri(SeriPose.PIENSA, size = size, modifier = modifier, motion = SeriMotion(cloud = k, gazeX = 0.6f, gazeY = -0.6f, happy = t > 0.85f))
        }
        "Escaneo" -> Seri(SeriPose.HOLA, size = size, modifier = modifier, motion = SeriMotion(waving = true))
        else -> Seri(SeriPose.QUIETO, size = size, modifier = modifier)
    }
}

private fun ease(x: Float): Float = 0.5f - 0.5f * cos(PI.toFloat() * x.coerceIn(0f, 1f))

private fun quad(x0: Float, y0: Float, cx: Float, cy: Float, x1: Float, y1: Float) = Path().apply {
    moveTo(x0, y0)
    quadraticTo(cx, cy, x1, y1)
}

private fun DrawScope.limb(path: Path, color: Color, width: Float = 9f) =
    drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round))

private fun DrawScope.drawSeri(
    pose: SeriPose,
    bodyIn: Color,
    belly: Float,
    voice: Float?,
    ribbon: Float,
    stageIn: SeriStage,
    mood: SeriMood,
    flame: Float,
    sway: Float = 0f,
    blinking: Boolean = false,
    breathLevel: Float? = null,
    exhaling: Boolean = false,
    motion: SeriMotion = SeriMotion.Still,
    mouthOpen: Float? = null,
    mouthWide: Float = 0.5f
) {
    // Débil o dormido: se ve flaco aunque haya crecido; las llamas y la flor se apagan
    val stage = stageIn
    val legend = stage == SeriStage.LEGENDARIO
    // Tamaño según la etapa: Brote es delgado y bajito; Súper y Legendario son grandes y robustos
    val w = when (stage) {
        SeriStage.HUEVO, SeriStage.GRIETA, SeriStage.BROTE -> 48f
        SeriStage.CRECIENDO -> 54f; SeriStage.FUERTE -> 60f; SeriStage.SUPER -> 66f; SeriStage.LEGENDARIO -> 70f
    }
    val top = when (stage) {
        SeriStage.HUEVO, SeriStage.GRIETA, SeriStage.BROTE -> 44f; SeriStage.CRECIENDO -> 39f; SeriStage.FUERTE -> 34f; SeriStage.SUPER -> 30f; SeriStage.LEGENDARIO -> 28f
    }
    val dx = (w - 60f) / 2f
    val armWidth = when (stage) { SeriStage.HUEVO, SeriStage.GRIETA, SeriStage.BROTE -> 7f; SeriStage.CRECIENDO -> 9f; else -> 12f }
    val sproutScale = when (stage) {
        SeriStage.HUEVO, SeriStage.GRIETA, SeriStage.BROTE -> 0.55f; SeriStage.CRECIENDO -> 0.8f; SeriStage.FUERTE -> 1f; SeriStage.SUPER -> 1.2f; SeriStage.LEGENDARIO -> 1.3f
    }
    val isMint = bodyIn == SeriMenta
    val body = when {
        !isMint -> bodyIn
        stage == SeriStage.BROTE -> Color(0xFFA8DCC5)
        else -> bodyIn
    }

    // Seri héroe: cada etapa suma una pieza (bufanda, capa, antifaz, armadura)
    val hero = stage.ordinal >= SeriStage.FUERTE.ordinal
    val capeColor = Color(0xFF1F5C4A)
    if (legend) {
        // Guardián: brillo suave, alas de energía y anillo dorado donde flota
        drawCircle(SeriDorado.copy(alpha = 0.07f), 80f, Offset(80f, 70f))
        val wingL = Path().apply {
            moveTo(56f, 70f); cubicTo(20f, 40f, -6f, 50f, -14f, 20f); cubicTo(10f, 30f, 20f, 20f, 30f, 6f)
            cubicTo(34f, 30f, 48f, 40f, 60f, 52f); close()
        }
        val wingR = Path().apply {
            moveTo(104f, 70f); cubicTo(140f, 40f, 166f, 50f, 174f, 20f); cubicTo(150f, 30f, 140f, 20f, 130f, 6f)
            cubicTo(126f, 30f, 112f, 40f, 100f, 52f); close()
        }
        scale(scaleX = 1f, scaleY = flame, pivot = Offset(56f, 70f)) { drawPath(wingL, SeriMenta.copy(alpha = 0.45f)) }
        scale(scaleX = 1f, scaleY = flame, pivot = Offset(104f, 70f)) { drawPath(wingR, SeriMenta.copy(alpha = 0.45f)) }
        drawPath(Path().apply { moveTo(56f, 70f); cubicTo(30f, 50f, 10f, 50f, 0f, 34f) }, Color(0xFFC7F2DF).copy(alpha = 0.7f), style = Stroke(width = 2f))
        drawPath(Path().apply { moveTo(104f, 70f); cubicTo(130f, 50f, 150f, 50f, 160f, 34f) }, Color(0xFFC7F2DF).copy(alpha = 0.7f), style = Stroke(width = 2f))
        drawOval(SeriDorado.copy(alpha = 0.25f), topLeft = Offset(46f, 127f), size = Size(68f, 10f))
        drawOval(SeriDorado, topLeft = Offset(34f, 124f), size = Size(92f, 16f), style = Stroke(width = 3f))
    } else if (stage == SeriStage.FUERTE || stage == SeriStage.SUPER) {
        // Capa: corta en Fuerte, completa en Súper Héroe
        val full = stage == SeriStage.SUPER
        val bottom = if (full) 122f else 102f
        val spread = if (full) 1f else 0.75f
        val l = 80f - 58f * spread + sway * 4f
        val r = 80f + 58f * spread + sway * 4f
        val cape = Path().apply {
            moveTo(52f, 66f); cubicTo(80f - 50f * spread, 90f, l + 4f, 110f, l, bottom)
            lineTo(r, bottom); cubicTo(r - 4f, 110f, 80f + 50f * spread, 90f, 108f, 66f); close()
        }
        drawPath(cape, capeColor)
        drawPath(Path().apply { moveTo(52f, 66f); cubicTo(80f - 40f * spread, 90f, l + 12f, 110f, l + 12f, bottom) }, Color(0xFF2F7A63), style = Stroke(width = 2f))
    }

    val bellyColor = if (bodyIn == SeriMenta) Color(0xFFB8EBD5) else Color(0xFFF3DC9E)
    val feet = if (bodyIn == SeriMenta) Color(0xFF4F9C7C) else Color(0xFFB8963F)
    val v = (voice ?: 0f).coerceIn(0f, 1f)

    // Sombra
    if (!legend) drawOval(Color.White.copy(alpha = 0.07f), topLeft = Offset(50f, 118f), size = Size(60f, 8f))

    // Brote en la cabeza
    val sprout = Path().apply {
        moveTo(80f, 34f)
        quadraticTo(76f, 20f, 64f, 18f)
        quadraticTo(76f, 18f, 80f, 28f)
        quadraticTo(84f, 16f, 96f, 16f)
        quadraticTo(84f, 20f, 80f, 34f)
        close()
    }
    if (mood == SeriMood.MUY_DEBIL || mood == SeriMood.MUERTO) {
        // Brote caído y sin color
        val wilted = if (mood == SeriMood.MUERTO) Color(0xFF8A7B5A) else Color(0xFF8FAE7F)
        translate(top = top - 34f) {
            drawPath(Path().apply { moveTo(80f, 34f); quadraticTo(82f, 24f, 92f, 26f); quadraticTo(88f, 32f, 80f, 34f); close() }, wilted)
            drawPath(Path().apply { moveTo(80f, 34f); quadraticTo(86f, 30f, 94f, 40f); quadraticTo(86f, 40f, 80f, 34f); close() }, wilted)
        }
    } else if (legend) {
        // Corona de hojas de energía dorada
        val crown = Path().apply {
            moveTo(80f, 28f); lineTo(66f, 14f); lineTo(72f, 16f); lineTo(62f, -2f); lineTo(76f, 12f); lineTo(80f, -8f)
            lineTo(84f, 12f); lineTo(98f, -2f); lineTo(88f, 16f); lineTo(94f, 14f); close()
        }
        scale(1.25f, pivot = Offset(80f, 28f)) { drawPath(crown, SeriDorado.copy(alpha = 0.35f)) }
        drawPath(crown, SeriDorado)
    } else translate(top = top - 34f) {
        rotate(sway * 2.5f, pivot = Offset(80f, 34f)) {
            scale(sproutScale, pivot = Offset(80f, 34f)) {
                drawPath(sprout, Brote)
            }
        }
    }

    // Brazos (detrás del cuerpo)
    val leftArm = when (pose) {
        SeriPose.RESPIRA -> quad(52f, 82f, 56f, 94f, 68f, 94f)
        SeriPose.LEE -> quad(52f, 80f, 54f, 90f, 64f, 92f)
        else -> quad(52f, 80f, 42f, 88f, 44f, 98f)
    }
    val rightArm = when (pose) {
        SeriPose.RESPIRA -> quad(108f, 82f, 104f, 94f, 92f, 94f)
        SeriPose.LEE -> quad(108f, 80f, 106f, 90f, 96f, 92f)
        SeriPose.LLAMA -> quad(108f, 80f, 122f, 76f, 116f, 60f)
        SeriPose.MICROFONO -> quad(108f, 82f, 110f, 92f, 102f, 92f)
        SeriPose.PIENSA -> quad(108f, 84f, 106f, 94f, 90f, 84f)
        else -> quad(108f, 80f, 118f, 88f, 116f, 98f)
    }
    val rightArmFinal = motion.wave?.let { quad(108f, 80f, 122f + 3f * it, 76f, 116f + 7f * it, 60f) } ?: rightArm
        .let { arm -> if (motion.reach > 0f && motion.wave == null) { val r = motion.reach.coerceIn(0f, 1f); quad(108f, 80f, 118f + 6f * r, 88f - 8f * r, 116f + 20f * r, 98f - 24f * r) } else arm }
    val armsInFront = (motion.wave == null && motion.reach == 0f) && (pose == SeriPose.RESPIRA || pose == SeriPose.LEE || pose == SeriPose.PIENSA)
    if (!armsInFront) {
        translate(left = -dx) { limb(leftArm, body, armWidth) }
        translate(left = dx) { limb(rightArmFinal, body, armWidth) }
        if (hero) {
            // Bíceps
            drawOval(body, topLeft = Offset(39f - dx, 81f), size = Size(14f, 11f))
            if (pose == SeriPose.HOLA || pose == SeriPose.QUIETO || pose == SeriPose.SUAVE || pose == SeriPose.ALARGA) drawOval(body, topLeft = Offset(107f + dx, 81f), size = Size(14f, 11f))
        }
    }

    // Cuerpo, barriga y pies
    drawRoundRect(body, topLeft = Offset(80f - w / 2f, top), size = Size(w, 114f - top), cornerRadius = CornerRadius(w / 2f, w / 2f))
    val bw = 17f * belly * (w / 60f)
    val bh = 12f * belly
    drawOval(bellyColor, topLeft = Offset(80f - bw, 96f - bh), size = Size(bw * 2, bh * 2))
    if (hero && !legend && pose != SeriPose.RESPIRA && isMint) {
        // Six-pack
        for (row in (if (stage == SeriStage.SUPER) 1 else 0)..2) for (side in listOf(-1f, 1f)) {
            drawRoundRect(
                SeriMenta.copy(alpha = 0.55f),
                topLeft = Offset(80f + side * 6.5f - 5.5f, 89f + row * 6.5f),
                size = Size(11f, 5.5f),
                cornerRadius = CornerRadius(2.5f, 2.5f)
            )
        }
    }
    if (isMint && (stage == SeriStage.CRECIENDO || stage == SeriStage.FUERTE)) {
        // Bufanda verde (en Creciendo ondea; en Fuerte ya es parte de la capa)
        drawRoundRect(capeColor, topLeft = Offset(80f - w / 2f, 79f), size = Size(w, 7f), cornerRadius = CornerRadius(4f, 4f))
        if (stage == SeriStage.CRECIENDO) {
            drawPath(Path().apply { moveTo(80f + w / 2f - 6f, 82f); quadraticTo(96f + w / 2f, 84f + sway * 3f, 104f + w / 2f, 94f + sway * 4f); quadraticTo(92f + w / 2f, 92f + sway * 3f, 84f + w / 2f, 90f); close() }, capeColor)
        }
    }
    if (isMint && stage == SeriStage.SUPER) {
        // Emblema dorado en el pecho
        drawPath(Path().apply { moveTo(80f, 80f); lineTo(86f, 84f); lineTo(84f, 92f); lineTo(76f, 92f); lineTo(74f, 84f); close() }, SeriDorado)
        drawPath(Path().apply { moveTo(80f, 82.5f); quadraticTo(77.5f, 86.5f, 80f, 90.5f); quadraticTo(82.5f, 86.5f, 80f, 82.5f); close() }, capeColor)
    }
    if (isMint && legend) {
        // Armadura del Guardián: hombreras puntiagudas y peto con un cristal
        drawPath(Path().apply { moveTo(36f, 76f); lineTo(50f, 62f); lineTo(64f, 72f); lineTo(56f, 86f); close() }, SeriDorado)
        drawPath(Path().apply { moveTo(124f, 76f); lineTo(110f, 62f); lineTo(96f, 72f); lineTo(104f, 86f); close() }, SeriDorado)
        drawLine(SeriDorado, Offset(40f, 70f), Offset(32f, 60f), strokeWidth = 4f, cap = StrokeCap.Round)
        drawLine(SeriDorado, Offset(120f, 70f), Offset(128f, 60f), strokeWidth = 4f, cap = StrokeCap.Round)
        val plate = Path().apply { moveTo(62f, 81f); lineTo(98f, 81f); lineTo(95f, 93f); quadraticTo(80f, 97f, 65f, 93f); close() }
        drawPath(plate, Color(0xFF1F3A30))
        drawPath(plate, SeriDorado, style = Stroke(width = 2.2f))
        drawPath(Path().apply { moveTo(80f, 83f); lineTo(84f, 88f); lineTo(80f, 93f); lineTo(76f, 88f); close() }, Color(0xFF8FE3FF))
    }
    drawOval(feet, topLeft = Offset(59f, 112f), size = Size(18f, 8f))
    drawOval(feet, topLeft = Offset(83f, 112f), size = Size(18f, 8f))

    // Ojos
    if (mood == SeriMood.MUERTO) {
        limb(quad(66f, 63f, 70f, 66f, 74f, 63f), Oscuro, 2.5f)
        limb(quad(86f, 63f, 90f, 66f, 94f, 63f), Oscuro, 2.5f)
    } else if (motion.tense > 0.5f) {
        // Apretado: ojos como > <
        limb(Path().apply { moveTo(66f, 59f); lineTo(73f, 62f); lineTo(66f, 65f) }, Oscuro, 2.5f)
        limb(Path().apply { moveTo(94f, 59f); lineTo(87f, 62f); lineTo(94f, 65f) }, Oscuro, 2.5f)
    } else if (motion.happy) {
        limb(quad(66f, 63f, 70f, 58f, 74f, 63f), Oscuro, 2.5f)
        limb(quad(86f, 63f, 90f, 58f, 94f, 63f), Oscuro, 2.5f)
    } else when (pose) {
        SeriPose.RESPIRA -> {
            // Los ojos cerrados suben un poquito al inhalar y se relajan al exhalar
            val up = -1.5f * (breathLevel ?: 0f)
            limb(quad(66f, 62f + up, 70f, 65f + up, 74f, 62f + up), Oscuro, 2.5f)
            limb(quad(86f, 62f + up, 90f, 65f + up, 94f, 62f + up), Oscuro, 2.5f)
        }
        SeriPose.LEE -> {
            drawCircle(Oscuro, 4f, Offset(70f, 66f))
            drawCircle(Oscuro, 4f, Offset(90f, 66f))
        }
        SeriPose.PIENSA -> {
            drawCircle(Oscuro, 4f, Offset(73f, 59f))
            drawCircle(Oscuro, 4f, Offset(93f, 59f))
        }
        else -> if (blinking) {
            limb(quad(66f, 62f, 70f, 64f, 74f, 62f), Oscuro, 2.5f)
            limb(quad(86f, 62f, 90f, 64f, 94f, 62f), Oscuro, 2.5f)
        } else {
            val gx = motion.gazeX * 2.2f
            val gy = motion.gazeY * 2f
            drawCircle(Oscuro, 4f, Offset(70f + gx, 62f + gy))
            drawCircle(Oscuro, 4f, Offset(90f + gx, 62f + gy))
            drawCircle(Color.White.copy(alpha = 0.8f), 1.2f, Offset(71.3f + gx, 60.6f + gy))
            drawCircle(Color.White.copy(alpha = 0.8f), 1.2f, Offset(91.3f + gx, 60.6f + gy))
        }
    }

    if (mood.weak) {
        // Párpados cansados (más caídos cuanto más débil) y una gotita de sudor
        val lid = when (mood) { SeriMood.CANSADO -> 1f; SeriMood.DEBIL -> 2f; else -> 3f }
        drawLine(body, Offset(64f, 57.5f + lid), Offset(76f, 57.5f + lid), strokeWidth = 3f + lid * 1.6f)
        drawLine(body, Offset(84f, 57.5f + lid), Offset(96f, 57.5f + lid), strokeWidth = 3f + lid * 1.6f)
        if (mood != SeriMood.CANSADO) drawPath(Path().apply { moveTo(104f, 50f); quadraticTo(108f, 57f, 104f, 59f); quadraticTo(100f, 57f, 104f, 50f); close() }, Color(0xFF9FD3F0))
    }
    if (false) {
        // Párpados cansados y una gotita de sudor
        drawLine(body, Offset(64f, 58.5f), Offset(76f, 58.5f), strokeWidth = 4f)
        drawLine(body, Offset(84f, 58.5f), Offset(96f, 58.5f), strokeWidth = 4f)
        drawPath(Path().apply { moveTo(104f, 50f); quadraticTo(108f, 57f, 104f, 59f); quadraticTo(100f, 57f, 104f, 50f); close() }, Color(0xFF9FD3F0))
    }
    if (mood == SeriMood.NORMAL && isMint && (stage == SeriStage.SUPER || legend)) {
        val eyeY = when (pose) { SeriPose.LEE -> 66f; SeriPose.PIENSA -> 59f; else -> 62f }
        val eyeDx = if (pose == SeriPose.PIENSA) 3f else 0f
        val closed = pose == SeriPose.RESPIRA || blinking
        if (stage == SeriStage.SUPER) {
            // Antifaz de héroe
            drawPath(Path().apply {
                moveTo(56f, 56f); quadraticTo(80f, 50f, 104f, 56f); lineTo(104f, 68f)
                quadraticTo(92f, 72f, 80f, 66f); quadraticTo(68f, 72f, 56f, 68f); close()
            }, Color(0xFF0F2E25))
        } else {
            drawCircle(body, 5.5f, Offset(70f + eyeDx, eyeY))
            drawCircle(body, 5.5f, Offset(90f + eyeDx, eyeY))
        }
        val eyeColor = if (legend) Color(0xFF8FE3FF) else Color.White
        if (closed) {
            limb(quad(66f, eyeY, 70f, eyeY + 3f, 74f, eyeY), eyeColor, 2.5f)
            limb(quad(86f, eyeY, 90f, eyeY + 3f, 94f, eyeY), eyeColor, 2.5f)
        } else {
            if (legend) {
                drawCircle(eyeColor.copy(alpha = 0.35f), 7f, Offset(70f + eyeDx, eyeY))
                drawCircle(eyeColor.copy(alpha = 0.35f), 7f, Offset(90f + eyeDx, eyeY))
            }
            drawOval(eyeColor, topLeft = Offset(65f + eyeDx, eyeY - 3.6f), size = Size(10f, 7.2f))
            drawOval(eyeColor, topLeft = Offset(85f + eyeDx, eyeY - 3.6f), size = Size(10f, 7.2f))
        }
    }
    if (hero && (mood == SeriMood.NORMAL || mood == SeriMood.CANSADO) && isMint && pose != SeriPose.RESPIRA) {
        // Cejas de decidido
        drawLine(Oscuro, Offset(62f, 53f), Offset(75f, 57.5f), strokeWidth = 3f, cap = StrokeCap.Round)
        drawLine(Oscuro, Offset(98f, 53f), Offset(85f, 57.5f), strokeWidth = 3f, cap = StrokeCap.Round)
    }

    // Mejillas: solo de pequeño
    if (!hero) {
        drawCircle(Mejillas.copy(alpha = 0.55f), 4.5f, Offset(63f, 72f))
        drawCircle(Mejillas.copy(alpha = 0.55f), 4.5f, Offset(97f, 72f))
    }

    // Boca: si hablas, se abre más
    val talking = voice != null && v > 0.2f
    when {
        mouthOpen != null -> {
            // Habla de verdad: la boca sigue las sílabas (abre según la vocal, se cierra entre palabras)
            if (mouthOpen < 0.07f) limb(quad(74f, 74f, 80f, 78f, 86f, 74f), Oscuro, 2.5f)
            else {
                val rx = 2.8f + (1.4f + 3f * mouthWide) * (0.5f + mouthOpen)
                val ry = 0.9f + 6.2f * mouthOpen
                drawOval(Oscuro, topLeft = Offset(80f - rx, 76f - ry * 0.6f), size = Size(rx * 2, ry * 1.6f))
            }
        }
        motion.lips != null -> {
            // Labios: se acercan, se tocan (suave, como una pluma) y se abren; con la lengua para t y d
            val g = 0.3f + 3.7f * motion.lips
            val lip = Color(0xFFC46F6A)
            drawPath(Path().apply { moveTo(73f, 76f - g); quadraticTo(80f, 72f - g, 87f, 76f - g); quadraticTo(80f, 77f - g, 73f, 76f - g); close() }, lip)
            drawPath(Path().apply { moveTo(73f, 76f + g); quadraticTo(80f, 81f + g, 87f, 76f + g); quadraticTo(80f, 77f + g, 73f, 76f + g); close() }, lip)
            if (g > 1f) drawOval(Oscuro, topLeft = Offset(74f, 76f - g + 1f), size = Size(12f, 2f * g - 1f))
            if (motion.tongue > 0.01f && g > 1.2f) drawOval(Color(0xFFE98B86), topLeft = Offset(76.4f, 76f + g - 3.5f - 3f * motion.tongue), size = Size(7.2f, 4.4f))
        }
        motion.tense > 0.5f -> limb(Path().apply { moveTo(73f, 76f); lineTo(76f, 74f); lineTo(79f, 77f); lineTo(82f, 74f); lineTo(85f, 77f); lineTo(87f, 75f) }, Oscuro, 2.2f)
        motion.happy -> limb(quad(73f, 73f, 80f, 82f, 87f, 73f), Oscuro, 2.8f)
        pose == SeriPose.SUAVE && !talking -> drawCircle(Oscuro, 3.5f, Offset(80f, 76f))
        pose == SeriPose.ALARGA || pose == SeriPose.MICROFONO || talking -> {
            val rx = 4f + 2f * v
            val ry = 3.5f + 3f * v
            drawOval(Oscuro, topLeft = Offset(80f - rx, 76f - ry), size = Size(rx * 2, ry * 2))
        }
        hero -> limb(quad(73f, 76f, 80f, 80f, 87f, 73f), Oscuro, 2.8f)
        else -> limb(quad(74f, 74f, 80f, 79f, 86f, 74f), Oscuro, 2.5f)
    }

    // Brazos por delante y objetos de cada pose
    if (armsInFront) {
        if (pose == SeriPose.LEE) {
            drawRoundRect(SeriDorado, topLeft = Offset(58f, 84f), size = Size(44f, 26f), cornerRadius = CornerRadius(3f, 3f))
            drawLine(Color(0xFFB8963F), Offset(80f, 84f), Offset(80f, 110f), strokeWidth = 2f)
        }
        translate(left = -dx) { limb(leftArm, body, armWidth) }
        translate(left = dx) { limb(rightArmFinal, body, armWidth) }
    }

    val waveAlpha = if (voice != null) 0.25f + 0.6f * v else 0.55f
    when (pose) {
        SeriPose.RESPIRA -> {
            if (breathLevel != null) {
                // Al exhalar sale un soplo de aire que se aleja de la boca; al inhalar entra un hilo de aire
                val out = if (exhaling) (1f - breathLevel) else 0f
                if (out > 0.02f) {
                    val a = (0.7f * (1f - out * 0.6f)).coerceIn(0f, 0.7f)
                    val d = 8f + 26f * out
                    limb(quad(88f + d * 0.3f, 76f, 92f + d * 0.6f, 74f, 96f + d, 76f), SeriMenta.copy(alpha = a), 2.5f)
                    limb(quad(90f + d * 0.4f, 82f, 96f + d * 0.7f, 82f, 100f + d * 1.1f, 86f), SeriMenta.copy(alpha = a * 0.7f), 2.5f)
                } else if (!exhaling) {
                    val inn = breathLevel
                    limb(quad(112f - 16f * inn, 74f, 104f - 10f * inn, 76f, 96f, 76f), SeriMenta.copy(alpha = 0.5f * (1f - inn)), 2.5f)
                }
            } else {
                limb(quad(118f, 48f, 126f, 42f, 134f, 48f), SeriMenta.copy(alpha = 0.5f * (belly - 0.7f).coerceIn(0f, 1f) * 2f), 2.5f)
            }
        }
        SeriPose.SUAVE -> {
            limb(quad(114f, 68f, 120f, 74f, 114f, 80f), SeriMenta.copy(alpha = waveAlpha), 2.5f)
            limb(quad(122f, 63f, 132f, 74f, 122f, 85f), SeriMenta.copy(alpha = waveAlpha * 0.8f), 2.5f)
            limb(quad(130f, 58f, 144f, 74f, 130f, 90f), SeriMenta.copy(alpha = waveAlpha * 0.6f), 2.5f)
        }
        SeriPose.ALARGA -> {
            val full = Path().apply {
                moveTo(88f, 76f)
                cubicTo(104f, 66f, 112f, 90f, 128f, 78f)
                cubicTo(144f, 66f, 148f, 64f, 158f, 72f)
            }
            val measure = PathMeasure()
            measure.setPath(full, false)
            val part = Path()
            val p = if (voice != null) v.coerceAtLeast(0.05f) else ribbon
            measure.getSegment(0f, measure.length * p, part, true)
            drawPath(part, SeriDorado, style = Stroke(width = 4f, cap = StrokeCap.Round))
        }
        SeriPose.LLAMA -> {
            drawRoundRect(Color(0xFF232826), topLeft = Offset(108f, 44f), size = Size(12f, 20f), cornerRadius = CornerRadius(3f, 3f))
            drawRoundRect(SeriDorado, topLeft = Offset(108f, 44f), size = Size(12f, 20f), cornerRadius = CornerRadius(3f, 3f), style = Stroke(width = 2f))
            limb(quad(128f, 44f, 133f, 48f, 128f, 54f), SeriDorado, 2f)
        }
        SeriPose.MICROFONO -> {
            drawLine(Color(0xFF9DA29F), Offset(100f, 92f), Offset(94f, 80f), strokeWidth = 4f, cap = StrokeCap.Round)
            drawCircle(Color(0xFFEDEDED), 6f, Offset(93f, 77f))
            limb(quad(116f, 60f, 120f, 57f, 124f, 54f), SeriDorado.copy(alpha = waveAlpha), 2.5f)
            limb(quad(118f, 70f, 123f, 70f, 128f, 70f), SeriDorado.copy(alpha = waveAlpha), 2.5f)
        }
        SeriPose.PIENSA -> {
            drawCircle(Color(0xFFEDEDED).copy(alpha = 0.7f), 3f, Offset(118f, 46f))
            drawCircle(Color(0xFFEDEDED).copy(alpha = 0.7f), 5f, Offset(127f, 35f))
            drawCircle(Color(0xFFEDEDED).copy(alpha = 0.7f), 9f, Offset(140f, 20f))
        }
        SeriPose.HOLA, SeriPose.LEE, SeriPose.QUIETO -> Unit
    }
    if (motion.ring > 0.01f) {
        drawCircle(SeriMenta.copy(alpha = 0.55f * (1f - motion.ring)), 4f + 28f * motion.ring, Offset(80f, 76f), style = Stroke(width = 2f))
    }
    if (motion.goldLeaf > 0.01f) {
        translate(left = 88f, top = 26f - 8f) { rotate(-20f, pivot = Offset.Zero) { scale(motion.goldLeaf, pivot = Offset.Zero) {
            drawPath(Path().apply { moveTo(0f, 8f); quadraticTo(4f, 0f, 12f, 2f); quadraticTo(8f, 10f, 0f, 8f); close() }, SeriDorado)
        } } }
    }
    motion.cloud?.let { k ->
        // Pensamiento: nube gris con lluvia que se aclara y se vuelve menta
        val c = Color(0xFF4D5551).let { g -> Color(g.red + (SeriMenta.red - g.red) * k, g.green + (SeriMenta.green - g.green) * k, g.blue + (SeriMenta.blue - g.blue) * k) }
        drawCircle(c, 3f, Offset(118f, 46f)); drawCircle(c, 5f, Offset(127f, 35f))
        translate(left = 146f, top = 14f) {
            scale(0.9f + 0.08f * k, pivot = Offset.Zero) {
                drawCircle(c, 10f, Offset(-12f, 4f)); drawCircle(c, 13f, Offset(0f, -4f)); drawCircle(c, 10f, Offset(13f, 3f))
                drawRoundRect(c, topLeft = Offset(-20f, 2f), size = Size(40f, 11f), cornerRadius = CornerRadius(5.5f, 5.5f))
            }
        }
        val rain = 1f - k
        if (rain > 0.02f) for (n in 0 until 4) {
            val y = ((System.nanoTime() / 33_000_000L).toInt() * 1.1f + n * 7f) % 14f
            drawLine(Color(0xFF8FB8D6).copy(alpha = 0.7f * rain), Offset(136f + n * 7f, 30f + y), Offset(134f + n * 7f, 34f + y), strokeWidth = 1.6f, cap = StrokeCap.Round)
        }
    }
    if (false) {
        // "Z z" dibujadas con líneas
        val z = Color(0xFF9DA29F)
        translate(top = -3f - sway * 3f) {
        drawPath(Path().apply { moveTo(114f, 28f); lineTo(126f, 28f); lineTo(114f, 40f); lineTo(126f, 40f) }, z, style = Stroke(width = 2.5f, cap = StrokeCap.Round))
        drawPath(Path().apply { moveTo(130f, 16f); lineTo(137f, 16f); lineTo(130f, 23f); lineTo(137f, 23f) }, z, style = Stroke(width = 2f, cap = StrokeCap.Round))
        }
    }
}

/** Pinta lo de [block] con menos color (0 = gris) y algo transparente. */
internal inline fun DrawScope.withSaturation(sat: Float, alpha: Float = 1f, block: DrawScope.() -> Unit) {
    if (sat >= 1f && alpha >= 1f) { block(); return }
    val paint = androidx.compose.ui.graphics.Paint().apply {
        colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(sat) })
        this.alpha = alpha
    }
    drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(-80f, -80f, 260f, 240f), paint)
    block()
    drawContext.canvas.restore()
}

/** Estrella de 4 puntas. */
internal fun DrawScope.drawStar(c: Offset, r: Float, color: Color) {
    val k = r * 0.3f
    drawPath(Path().apply {
        moveTo(c.x, c.y - r); lineTo(c.x + k, c.y - k); lineTo(c.x + r, c.y); lineTo(c.x + k, c.y + k)
        lineTo(c.x, c.y + r); lineTo(c.x - k, c.y + k); lineTo(c.x - r, c.y); lineTo(c.x - k, c.y - k); close()
    }, color)
}

private val EggShell: Path get() = Path().apply {
    moveTo(80f, 28f); cubicTo(104f, 28f, 116f, 70f, 116f, 92f); cubicTo(116f, 112f, 100f, 124f, 80f, 124f)
    cubicTo(60f, 124f, 44f, 112f, 44f, 92f); cubicTo(44f, 70f, 56f, 28f, 80f, 28f); close()
}
/** La línea en zigzag por donde se parte el huevo al nacer Seri. */
internal val EggZig = listOf(40f to 82f, 50f to 74f, 58f to 86f, 68f to 74f, 78f to 88f, 88f to 74f, 98f to 86f, 108f to 74f, 120f to 82f)
private val SmallCrack = listOf(92f to 36f, 85f to 52f, 95f to 60f, 86f to 74f, 93f to 84f)

private fun polyPath(points: List<Pair<Float, Float>>) = Path().apply {
    points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) }
}

/** Dibuja un trazo hasta [progress] (0..1) de su largo. */
internal fun DrawScope.drawPartial(path: Path, progress: Float, color: Color, width: Float, from: Float = 0f) {
    if (progress <= 0f) return
    val pm = PathMeasure(); pm.setPath(path, false)
    val len = pm.length
    val out = Path()
    pm.getSegment(len * from.coerceIn(0f, 1f), len * progress.coerceIn(0f, 1f), out, true)
    drawPath(out, color, style = Stroke(width = width, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
}

private fun DrawScope.eggDeco() {
    drawPath(EggShell, androidx.compose.ui.graphics.Brush.linearGradient(
        listOf(Color(0xFFE4F7EE), Color(0xFFB9E6D1), Color(0xFF86C9AB)), start = Offset(48f, 30f), end = Offset(116f, 124f)
    ))
    val spot = Color(0xFF7FBFA4).copy(alpha = 0.45f)
    drawOval(spot, Offset(60f, 56f), Size(12f, 8f)); drawOval(spot, Offset(92f, 47f), Size(8f, 6f))
    drawOval(spot, Offset(92f, 96f), Size(14f, 10f)); drawOval(spot, Offset(57f, 101f), Size(8f, 6f))
    rotate(-20f, pivot = Offset(63f, 54f)) { drawOval(Color.White.copy(alpha = 0.35f), Offset(57f, 41f), Size(12f, 26f)) }
}

/**
 * El huevo de Seri (mismo sistema de coordenadas que Seri: 160 x 140).
 * @param crack 0..1 cuánto se ve la grieta pequeña (día 2)
 * @param zig 0..1 cuánto avanza la grieta grande en zigzag (al nacer)
 * @param glow 0..1 brillo de adentro
 * @param wobble grados de balanceo
 * @param top/topRot/topAlpha/bottomDrop/bottomAlpha: para cuando la cáscara se rompe
 */
internal fun DrawScope.drawSeriEgg(
    crack: Float = 0f, zig: Float = 0f, glow: Float = 0.3f, wobble: Float = 0f,
    top: Offset = Offset.Zero, topRot: Float = 0f, topAlpha: Float = 1f, bottomDrop: Float = 0f, bottomAlpha: Float = 1f
) {
    drawOval(Color.White.copy(alpha = 0.07f * bottomAlpha), Offset(50f, 120f), Size(60f, 8f))
    rotate(wobble, pivot = Offset(80f, 124f)) {
        val broken = top != Offset.Zero || topAlpha < 1f || bottomDrop != 0f
        if (!broken) eggDeco() else {
            val zigTop = Path().apply { moveTo(10f, -20f); lineTo(150f, -20f); lineTo(150f, 82f); EggZig.reversed().forEach { (x, y) -> lineTo(x, y) }; lineTo(10f, 82f); close() }
            val zigBot = Path().apply { moveTo(10f, 82f); EggZig.forEach { (x, y) -> lineTo(x, y) }; lineTo(150f, 82f); lineTo(150f, 150f); lineTo(10f, 150f); close() }
            withSaturation(1f, bottomAlpha) { translate(top = bottomDrop) { clipPath(zigBot) { eggDeco() } } }
            withSaturation(1f, topAlpha) {
                translate(left = top.x, top = top.y) { rotate(topRot, pivot = Offset(80f, 60f)) { clipPath(zigTop) { eggDeco() } } }
            }
        }
        if (!broken) {
            drawOval(androidx.compose.ui.graphics.Brush.radialGradient(
                listOf(Color(0xFFE9FFF4).copy(alpha = 0.9f * glow), Color(0x007FD1AE)), center = Offset(80f, 84f), radius = 30f
            ), Offset(54f, 54f), Size(52f, 60f))
            if (crack > 0f) {
                drawPartial(polyPath(SmallCrack), crack, Color(0xFFE9FFF4).copy(alpha = 0.4f + 0.5f * glow), 6f)
                drawPartial(polyPath(SmallCrack), crack, Color(0xFF2C5A48), 2.4f)
            }
            if (zig > 0f) drawPartial(polyPath(EggZig.drop(1).dropLast(1)), zig, Color(0xFF2C5A48), 2.4f)
        }
    }
}
