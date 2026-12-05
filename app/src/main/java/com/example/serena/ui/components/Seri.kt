package com.example.serena.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.serena.data.ExerciseEntity

/**
 * Seri: el personaje de Serena. Un muñequito verde menta con un brote en la cabeza
 * que muestra con su cuerpo cómo se hace cada ejercicio.
 * Se dibuja con código (sin imágenes), en una cuadrícula de 160 x 140.
 */
enum class SeriPose { HOLA, RESPIRA, SUAVE, ALARGA, LEE, LLAMA, MICROFONO, PIENSA, QUIETO }

/**
 * Etapas de Seri: crece según los días que practicas en el mes (no tienen que ser seguidos).
 * Nunca se enferma: si no practicas, solo no crece. Cada mes vuelve a empezar como Brote.
 */
enum class SeriStage(val label: String, val fromDays: Int) {
    BROTE("Brote", 0),
    CRECIENDO("Creciendo", 5),
    FUERTE("Fuerte", 12),
    SUPER("Súper Seri", 20);

    val next: SeriStage? get() = entries.getOrNull(ordinal + 1)

    companion object {
        fun forDays(days: Int): SeriStage = entries.last { days >= it.fromDays }
    }
}

/** La etapa de Seri y los días practicados este mes, para toda la app. */
val LocalSeriStage = compositionLocalOf { SeriStage.FUERTE }
val LocalSeriDays = compositionLocalOf { 0 }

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
    "Contacto" -> SeriPose.SUAVE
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
    "Contacto" -> "Contacto suave"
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
    stage: SeriStage = LocalSeriStage.current
) {
    val transition = rememberInfiniteTransition(label = "seri")
    val bob by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (animate) -4f else 0f,
        animationSpec = infiniteRepeatable(tween(1750, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob"
    )
    val breath by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (animate) 1.3f else 1f,
        animationSpec = infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath"
    )
    val ribbon by transition.animateFloat(
        initialValue = 0.05f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "ribbon"
    )

    val belly = bellyScale ?: if (pose == SeriPose.RESPIRA) breath else 1f
    val ribbonProgress = if (animate) ribbon else 1f

    Canvas(modifier = modifier.size(width = size, height = size * (140f / 160f))) {
        val s = this.size.width / 160f
        scale(scale = s, pivot = Offset.Zero) {
            translate(top = bob) {
                drawSeri(pose, body, belly, voice, ribbonProgress, stage)
            }
        }
    }
}

/** Dos personajes conversando (Seri y un amigo dorado). */
@Composable
fun SeriConversando(modifier: Modifier = Modifier, size: Dp = 120.dp) {
    Box(modifier = modifier.size(width = size, height = size * (140f / 160f))) {
        Seri(SeriPose.QUIETO, size = size * 0.62f, modifier = Modifier.align(Alignment.BottomStart))
        Seri(SeriPose.SUAVE, size = size * 0.62f, body = SeriDorado, modifier = Modifier.align(Alignment.BottomEnd))
    }
}

private fun quad(x0: Float, y0: Float, cx: Float, cy: Float, x1: Float, y1: Float) = Path().apply {
    moveTo(x0, y0)
    quadraticTo(cx, cy, x1, y1)
}

private fun DrawScope.limb(path: Path, color: Color, width: Float = 9f) =
    drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round))

private fun DrawScope.drawSeri(pose: SeriPose, bodyIn: Color, belly: Float, voice: Float?, ribbon: Float, stage: SeriStage) {
    // Tamaño según la etapa: Brote es delgado y bajito; Súper Seri es grande y robusto
    val w = when (stage) { SeriStage.BROTE -> 48f; SeriStage.CRECIENDO -> 54f; SeriStage.FUERTE -> 60f; SeriStage.SUPER -> 66f }
    val top = when (stage) { SeriStage.BROTE -> 44f; SeriStage.CRECIENDO -> 39f; SeriStage.FUERTE -> 34f; SeriStage.SUPER -> 30f }
    val dx = (w - 60f) / 2f
    val armWidth = when (stage) { SeriStage.BROTE -> 7f; SeriStage.SUPER -> 11f; else -> 9f }
    val sproutScale = when (stage) { SeriStage.BROTE -> 0.55f; SeriStage.CRECIENDO -> 0.8f; SeriStage.FUERTE -> 1f; SeriStage.SUPER -> 1.2f }
    val body = if (bodyIn == SeriMenta && stage == SeriStage.BROTE) Color(0xFFA8DCC5) else bodyIn

    if (stage == SeriStage.SUPER) {
        // Brillo dorado y chispas
        drawCircle(SeriDorado.copy(alpha = 0.12f), 66f, Offset(80f, 74f))
        drawCircle(SeriDorado.copy(alpha = 0.8f), 2.5f, Offset(28f, 42f))
        drawCircle(SeriDorado.copy(alpha = 0.8f), 2f, Offset(136f, 100f))
        drawCircle(SeriDorado.copy(alpha = 0.8f), 2f, Offset(22f, 96f))
    }

    val bellyColor = if (bodyIn == SeriMenta) Color(0xFFB8EBD5) else Color(0xFFF3DC9E)
    val feet = if (bodyIn == SeriMenta) Color(0xFF4F9C7C) else Color(0xFFB8963F)
    val v = (voice ?: 0f).coerceIn(0f, 1f)

    // Sombra
    drawOval(Color.White.copy(alpha = 0.07f), topLeft = Offset(50f, 118f), size = Size(60f, 8f))

    // Brote en la cabeza
    val sprout = Path().apply {
        moveTo(80f, 34f)
        quadraticTo(76f, 20f, 64f, 18f)
        quadraticTo(76f, 18f, 80f, 28f)
        quadraticTo(84f, 16f, 96f, 16f)
        quadraticTo(84f, 20f, 80f, 34f)
        close()
    }
    translate(top = top - 34f) {
        scale(sproutScale, pivot = Offset(80f, 34f)) {
            drawPath(sprout, Brote)
            if (stage == SeriStage.SUPER) {
                // Flor dorada en el brote
                listOf(Offset(0f, -5f), Offset(5f, -1.5f), Offset(3f, 4.5f), Offset(-3f, 4.5f), Offset(-5f, -1.5f)).forEach {
                    drawCircle(SeriDorado, 3.2f, Offset(80f, 12f) + it)
                }
                drawCircle(Color(0xFFF2A7A0), 2.6f, Offset(80f, 12f))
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
        SeriPose.HOLA -> quad(108f, 78f, 122f, 70f, 124f, 50f)
        SeriPose.RESPIRA -> quad(108f, 82f, 104f, 94f, 92f, 94f)
        SeriPose.LEE -> quad(108f, 80f, 106f, 90f, 96f, 92f)
        SeriPose.LLAMA -> quad(108f, 80f, 122f, 76f, 116f, 60f)
        SeriPose.MICROFONO -> quad(108f, 82f, 110f, 92f, 102f, 92f)
        SeriPose.PIENSA -> quad(108f, 84f, 106f, 94f, 90f, 84f)
        else -> quad(108f, 80f, 118f, 88f, 116f, 98f)
    }
    val armsInFront = pose == SeriPose.RESPIRA || pose == SeriPose.LEE || pose == SeriPose.PIENSA
    if (!armsInFront) {
        translate(left = -dx) { limb(leftArm, body, armWidth) }
        translate(left = dx) { limb(rightArm, body, armWidth) }
    }

    // Cuerpo, barriga y pies
    drawRoundRect(body, topLeft = Offset(80f - w / 2f, top), size = Size(w, 114f - top), cornerRadius = CornerRadius(w / 2f, w / 2f))
    val bw = 17f * belly * (w / 60f)
    val bh = 12f * belly
    drawOval(bellyColor, topLeft = Offset(80f - bw, 96f - bh), size = Size(bw * 2, bh * 2))
    drawOval(feet, topLeft = Offset(59f, 112f), size = Size(18f, 8f))
    drawOval(feet, topLeft = Offset(83f, 112f), size = Size(18f, 8f))

    // Ojos
    when (pose) {
        SeriPose.RESPIRA -> {
            limb(quad(66f, 62f, 70f, 65f, 74f, 62f), Oscuro, 2.5f)
            limb(quad(86f, 62f, 90f, 65f, 94f, 62f), Oscuro, 2.5f)
        }
        SeriPose.LEE -> {
            drawCircle(Oscuro, 4f, Offset(70f, 66f))
            drawCircle(Oscuro, 4f, Offset(90f, 66f))
        }
        SeriPose.PIENSA -> {
            drawCircle(Oscuro, 4f, Offset(73f, 59f))
            drawCircle(Oscuro, 4f, Offset(93f, 59f))
        }
        else -> {
            drawCircle(Oscuro, 4f, Offset(70f, 62f))
            drawCircle(Oscuro, 4f, Offset(90f, 62f))
        }
    }

    // Mejillas
    drawCircle(Mejillas.copy(alpha = 0.55f), 4.5f, Offset(63f, 72f))
    drawCircle(Mejillas.copy(alpha = 0.55f), 4.5f, Offset(97f, 72f))

    // Boca: si hablas, se abre más
    val talking = voice != null && v > 0.2f
    when {
        pose == SeriPose.SUAVE && !talking -> drawCircle(Oscuro, 3.5f, Offset(80f, 76f))
        pose == SeriPose.ALARGA || pose == SeriPose.MICROFONO || talking -> {
            val rx = 4f + 2f * v
            val ry = 3.5f + 3f * v
            drawOval(Oscuro, topLeft = Offset(80f - rx, 76f - ry), size = Size(rx * 2, ry * 2))
        }
        else -> limb(quad(74f, 74f, 80f, 79f, 86f, 74f), Oscuro, 2.5f)
    }

    // Brazos por delante y objetos de cada pose
    if (armsInFront) {
        if (pose == SeriPose.LEE) {
            drawRoundRect(SeriDorado, topLeft = Offset(58f, 84f), size = Size(44f, 26f), cornerRadius = CornerRadius(3f, 3f))
            drawLine(Color(0xFFB8963F), Offset(80f, 84f), Offset(80f, 110f), strokeWidth = 2f)
        }
        translate(left = -dx) { limb(leftArm, body, armWidth) }
        translate(left = dx) { limb(rightArm, body, armWidth) }
    }

    val waveAlpha = if (voice != null) 0.25f + 0.6f * v else 0.55f
    when (pose) {
        SeriPose.HOLA -> {
            limb(quad(132f, 40f, 136f, 44f, 134f, 50f), SeriMenta.copy(alpha = 0.6f), 2.5f)
            limb(quad(138f, 36f, 144f, 42f, 141f, 51f), SeriMenta.copy(alpha = 0.6f), 2.5f)
        }
        SeriPose.RESPIRA -> {
            limb(quad(118f, 48f, 126f, 42f, 134f, 48f), SeriMenta.copy(alpha = 0.5f * (belly - 0.7f).coerceIn(0f, 1f) * 2f), 2.5f)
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
        SeriPose.LEE, SeriPose.QUIETO -> Unit
    }
}
