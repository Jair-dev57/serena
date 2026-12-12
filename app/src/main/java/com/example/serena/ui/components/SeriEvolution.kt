package com.example.serena.ui.components

import android.content.Context
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Los cambios de Seri que se ven con animación en Inicio. */
enum class SeriEvent { CRACK, HATCH, GROW, DROP, DEATH, REVIVE }

data class SeriChange(val event: SeriEvent, val from: SeriStage, val to: SeriStage)

/**
 * Recuerda cómo vio el usuario a Seri la última vez en Inicio. Si ahora está distinto
 * (creció, se desarmó, murió o revivió), Inicio muestra la animación una sola vez.
 */
object SeriEvents {
    private const val PREFS = "serena_seri"

    fun pending(context: Context, stage: SeriStage, dead: Boolean): SeriChange? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = p.getString("stage", null)?.let { n -> SeriStage.entries.firstOrNull { it.name == n } } ?: SeriStage.HUEVO
        val seenDead = p.getBoolean("dead", false)
        val event = when {
            dead && !seenDead -> SeriEvent.DEATH
            !dead && seenDead -> SeriEvent.REVIVE
            dead -> null
            seen.isEgg && !stage.isEgg -> SeriEvent.HATCH
            seen == SeriStage.HUEVO && stage == SeriStage.GRIETA -> SeriEvent.CRACK
            stage.ordinal > seen.ordinal -> SeriEvent.GROW
            stage.ordinal < seen.ordinal -> SeriEvent.DROP
            else -> null
        } ?: return null
        return SeriChange(event, seen, stage)
    }

    fun markSeen(context: Context, stage: SeriStage, dead: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("stage", stage.name).putBoolean("dead", dead).apply()
    }

    /** Lo que dice Seri al terminar cada animación. */
    fun message(c: SeriChange): String = when (c.event) {
        SeriEvent.CRACK -> "¿Escuchaste eso? ¡Crack! Ya casi salgo."
        SeriEvent.HATCH -> "¡Hola! Ya nací. Gracias por practicar conmigo."
        SeriEvent.GROW -> when (c.to) {
            SeriStage.CRECIENDO -> "¡Mira mi bufanda! Estoy creciendo."
            SeriStage.FUERTE -> "¡Mira mi capa! Me siento fuerte. Tú también."
            SeriStage.SUPER -> "¡Súper Seri! Lo logramos juntos."
            SeriStage.LEGENDARIO -> "Seri Legendario. Tu voz es tuya."
            else -> "¡Estoy creciendo!"
        }
        SeriEvent.DROP -> when (c.from) {
            SeriStage.LEGENDARIO -> "Perdí mis alas y mi armadura… Practica hoy y me recupero."
            SeriStage.SUPER -> "Se me cayó la capa grande y el antifaz… Practica hoy y me recupero."
            SeriStage.FUERTE -> "Perdí mi capa y mis músculos… Practica hoy y me recupero."
            else -> "Perdí mi bufanda… Practica hoy y me recupero."
        }
        SeriEvent.DEATH -> "Te esperé 7 días… Practica hoy para revivirme."
        SeriEvent.REVIVE -> "¡Volví! Vigía me trajo de vuelta. Gracias por practicar."
    }
}

/** Vibra con un patrón tipo "encendido, apagado, encendido..." (en milisegundos), fuerte. */
fun seriVibrate(context: Context, pattern: LongArray) {
    val vibrator: android.os.Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
    }
    if (vibrator == null || !vibrator.hasVibrator()) return
    val timings = longArrayOf(0L) + pattern
    if (Build.VERSION.SDK_INT >= 26) {
        val amps = IntArray(timings.size) { if (it % 2 == 1) 255 else 0 }
        vibrator.vibrate(android.os.VibrationEffect.createWaveform(timings, amps, -1))
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(timings, -1)
    }
}

// ---------- Efectos ----------

private class Bit(
    val ox: Float, val oy: Float, val angle: Float, val r: Float, val size: Float, val color: Color,
    val star: Boolean, val start: Int, val dur: Int, val fall: Float, val spin: Float
)

private class Fx(
    val total: Int,
    val bits: List<Bit>,
    val rings: List<Triple<Int, Color, Float>>,        // inicio, color, tamaño final
    val glows: List<Triple<Int, Int, Color>>,          // inicio, duración, color
    val flashes: List<Pair<Int, Int>>,                 // inicio, duración
    val shakes: List<Pair<Int, Float>>,                // inicio, fuerza
    val vibes: List<Pair<Int, LongArray>>              // momento, patrón
)

private val Cyan = Color(0xFF8FE3FF)
private val Shell1 = Color(0xFFE4F7EE)
private val Shell2 = Color(0xFFB9E6D1)
private val Cape = Color(0xFF1F5C4A)
private val Cape2 = Color(0xFF2F7A63)

private fun burst(
    rnd: Random, n: Int, colors: List<Color>, ox: Float, oy: Float, r: Float, start: Int,
    fall: Boolean = false, size: Float = 0f, star: Boolean = false, dur: Int = 900
) = List(n) {
    Bit(
        ox, oy, rnd.nextFloat() * 2f * PI.toFloat(), r * (0.5f + rnd.nextFloat() * 0.7f),
        if (size > 0f) size else 4f + rnd.nextFloat() * 5f, colors[it % colors.size], star,
        start, dur + rnd.nextInt(400), if (fall) 40f else 0f, rnd.nextFloat() * 540f
    )
}

private fun fxFor(c: SeriChange): Fx {
    val rnd = Random(c.hashCode())
    return when (c.event) {
        SeriEvent.CRACK -> Fx(
            2300, burst(rnd, 10, listOf(Shell1, Shell2, Color.White), 90f, 60f, 60f, 860, fall = true),
            emptyList(), emptyList(), listOf(860 to 500), listOf(860 to 7f), listOf(860 to longArrayOf(60, 40, 90))
        )
        SeriEvent.HATCH -> Fx(
            4300,
            (0..2).flatMap { i -> burst(rnd, 4, listOf(Shell1, Shell2), 60f + i * 20f, 80f, 30f, i * 700, fall = true, size = 3f) } +
                burst(rnd, 18, listOf(Shell1, Shell2, Color(0xFF86C9AB), Color.White), 80f, 82f, 95f, 2100, fall = true) +
                burst(rnd, 10, listOf(SeriDorado, Color.White), 80f, 70f, 80f, 2100, size = 5f, star = true, dur = 1100),
            emptyList(), emptyList(), listOf(2100 to 900), listOf(2100 to 9f),
            listOf(0 to longArrayOf(40), 700 to longArrayOf(70), 1400 to longArrayOf(100), 2100 to longArrayOf(120, 50, 160))
        )
        SeriEvent.GROW -> {
            val legend = c.to == SeriStage.LEGENDARIO
            val ring = if (legend) SeriDorado else SeriMenta
            Fx(
                2300,
                burst(rnd, if (legend) 20 else 12, if (legend) listOf(SeriDorado, Color.White, Cyan) else listOf(SeriMenta, Color.White, SeriDorado),
                    80f, 60f, if (legend) 110f else 80f, 620, size = 4.5f, star = true, dur = 1100),
                listOf(Triple(620, ring, 1.8f), Triple(820, ring, 2.4f)),
                listOf(Triple(0, 1300, if (legend) SeriDorado else Color(0xFFC7F2DF))),
                listOf(620 to if (legend) 900 else 500),
                if (legend) listOf(620 to 6f) else emptyList(),
                listOf(0 to longArrayOf(50, 40, 50)) + if (legend) listOf(620 to longArrayOf(80, 40, 80, 40, 200)) else emptyList()
            )
        }
        SeriEvent.DROP -> Fx(
            2500,
            burst(rnd, 14, when (c.from) {
                SeriStage.LEGENDARIO -> listOf(SeriDorado, Cyan, SeriMenta)
                SeriStage.CRECIENDO -> listOf(Cape, Cape2)
                else -> listOf(Cape, SeriDorado, Cape2)
            }, 80f, 80f, 60f, 500, fall = true, size = 7f, dur = 1300),
            emptyList(), emptyList(), emptyList(), listOf(0 to 3f),
            listOf(0 to longArrayOf(80, 60, 80), 500 to longArrayOf(150))
        )
        SeriEvent.DEATH -> Fx(4800, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), listOf(0 to longArrayOf(200, 300, 400)))
        SeriEvent.REVIVE -> {
            val shocks = (0..2).map { 3570 + it * 800 + 380 }
            Fx(
                8800,
                burst(rnd, 6, listOf(Cyan, Color.White), 22f, 122f, 26f, 1100, size = 3f) +
                    shocks.flatMap { burst(rnd, 5, listOf(Color(0xFFC9F4FF), Color.White), 80f, 92f, 24f, it, size = 3f, dur = 500) } +
                    burst(rnd, 18, listOf(Cyan, SeriMenta, Color.White, SeriDorado), 80f, 60f, 95f, 6050, size = 4.5f, star = true, dur = 1100),
                listOf(Triple(3220, Cyan, 0.6f)) + shocks.mapIndexed { i, t -> Triple(t, Cyan, 1f + (i + 1) * 0.4f) },
                shocks.map { Triple(it, 500, Cyan) },
                shocks.map { it to 300 } + listOf(6050 to 900),
                listOf(1100 to 4f, 6050 to 7f),
                listOf(
                    1100 to longArrayOf(80), 3220 to longArrayOf(60),
                    shocks[0] to longArrayOf(110), shocks[1] to longArrayOf(150), shocks[2] to longArrayOf(190),
                    6050 to longArrayOf(120, 40, 220)
                )
            )
        }
    }
}

private fun seg(ms: Float, a: Int, b: Int): Float = ((ms - a) / (b - a)).coerceIn(0f, 1f)
private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun easeOut(t: Float) = 1f - (1f - t) * (1f - t) * (1f - t)
private fun easeInOut(t: Float) = 0.5f - 0.5f * cos(PI.toFloat() * t)
/** Sube de 0 a 1 y vuelve a 0 entre a y b. */
private fun bump(ms: Float, a: Int, b: Int): Float { val p = seg(ms, a, b); return if (ms < a || ms > b) 0f else sin(p * PI.toFloat()) }

private fun DrawScope.drawBits(bits: List<Bit>, ms: Float) {
    for (b in bits) {
        if (ms < b.start) continue
        val p = ((ms - b.start) / b.dur).coerceIn(0f, 1f)
        if (p >= 1f) continue
        val e = easeOut(p)
        val x = b.ox + cos(b.angle) * b.r * e
        val y = b.oy + sin(b.angle) * b.r * e + b.fall * p * p
        val col = b.color.copy(alpha = 1f - p)
        if (b.star) drawStar(Offset(x, y), b.size, col)
        else rotate(b.spin * p, pivot = Offset(x, y)) {
            drawPath(Path().apply { moveTo(x, y); lineTo(x + b.size, y + b.size * 0.4f); lineTo(x + b.size * 0.3f, y + b.size); close() }, col)
        }
    }
}

/** Vigía: el mismo Seri convertido en robot (metal gris, visor celeste, brote-antena y propulsores). */
private fun DrawScope.drawVigia(arm: Float, core: Float, flicker: Float) {
    val m = Color(0xFF5C6B66); val m2 = Color(0xFF7E8F89); val d = Color(0xFF2A3532)
    // Propulsores
    for (x in listOf(62f, 86f)) {
        scale(1f, 0.85f + 0.3f * flicker, pivot = Offset(x + 6f, 120f)) {
            drawPath(Path().apply { moveTo(x, 120f); lineTo(x + 6f, 152f); lineTo(x + 12f, 120f); close() }, Cyan.copy(alpha = 0.55f + 0.4f * flicker))
        }
    }
    // Brazos
    drawPath(Path().apply { moveTo(52f, 80f); quadraticTo(42f, 88f, 44f, 98f) }, m, style = Stroke(12f, cap = StrokeCap.Round))
    drawCircle(d, 6f, Offset(44f, 100f)); drawCircle(Cyan, 6f, Offset(44f, 100f), style = Stroke(1.5f))
    rotate(arm, pivot = Offset(108f, 80f)) {
        drawPath(Path().apply { moveTo(108f, 80f); quadraticTo(122f, 86f, 128f, 96f) }, m, style = Stroke(12f, cap = StrokeCap.Round))
        drawCircle(d, 6f, Offset(129f, 98f)); drawCircle(Cyan, 6f, Offset(129f, 98f), style = Stroke(1.5f))
    }
    // Antena con forma de brote
    val sprout = Path().apply {
        moveTo(80f, 36f); quadraticTo(76f, 22f, 64f, 20f); quadraticTo(76f, 20f, 80f, 30f)
        quadraticTo(84f, 18f, 96f, 18f); quadraticTo(84f, 22f, 80f, 36f); close()
    }
    drawPath(sprout, m2); drawPath(sprout, Cyan, style = Stroke(1.2f))
    drawCircle(Cyan.copy(alpha = 0.5f + 0.5f * flicker), 2.5f, Offset(64f, 20f))
    drawCircle(Cyan.copy(alpha = 0.5f + 0.5f * flicker), 2.5f, Offset(96f, 18f))
    // Cuerpo de metal
    drawRoundRect(m, Offset(52f, 36f), Size(56f, 78f), CornerRadius(28f, 28f))
    drawLine(d.copy(alpha = 0.7f), Offset(58f, 52f), Offset(102f, 52f), 1.5f)
    drawLine(d.copy(alpha = 0.7f), Offset(54f, 74f), Offset(106f, 74f), 1.5f)
    drawRoundRect(Color.White.copy(alpha = 0.12f), Offset(56f, 38f), Size(10f, 70f), CornerRadius(5f, 5f))
    for (p in listOf(Offset(58f, 80f), Offset(102f, 80f), Offset(58f, 104f), Offset(102f, 104f))) drawCircle(d, 1.6f, p)
    // Visor
    drawRoundRect(d, Offset(58f, 55f), Size(44f, 14f), CornerRadius(7f, 7f))
    drawRoundRect(Cyan, Offset(62f, 58f), Size(14f, 8f), CornerRadius(4f, 4f))
    drawRoundRect(Cyan, Offset(84f, 58f), Size(14f, 8f), CornerRadius(4f, 4f))
    drawLine(d, Offset(73f, 76f), Offset(87f, 76f), 2.5f, cap = StrokeCap.Round)
    // Peto con el núcleo de energía
    val plate = Path().apply { moveTo(64f, 84f); lineTo(96f, 84f); lineTo(92f, 106f); quadraticTo(80f, 110f, 68f, 106f); close() }
    drawPath(plate, d); drawPath(plate, SeriDorado, style = Stroke(1.5f))
    drawCircle(Cyan.copy(alpha = 0.25f), 9f * core, Offset(80f, 95f))
    drawCircle(Cyan, 5f, Offset(80f, 95f))
    // Hombreras doradas y pies
    drawPath(Path().apply { moveTo(44f, 74f); lineTo(56f, 62f); lineTo(64f, 70f); lineTo(56f, 82f); close() }, SeriDorado)
    drawPath(Path().apply { moveTo(116f, 74f); lineTo(104f, 62f); lineTo(96f, 70f); lineTo(104f, 82f); close() }, SeriDorado)
    drawRoundRect(d, Offset(60f, 112f), Size(18f, 9f), CornerRadius(4f, 4f))
    drawRoundRect(d, Offset(82f, 112f), Size(18f, 9f), CornerRadius(4f, 4f))
}

private val CablePaths = listOf(
    Path().apply { moveTo(24f, 100f); cubicTo(40f, 128f, 60f, 118f, 77f, 93f) },
    Path().apply { moveTo(24f, 106f); cubicTo(46f, 136f, 70f, 124f, 83f, 97f) }
)
private val CableEnds = listOf(Offset(77f, 93f), Offset(83f, 97f))

/**
 * La animación de un cambio de Seri, en el mismo lugar donde está Seri en Inicio.
 * Vibra en los momentos fuertes. Al terminar llama a [onDone].
 */
@Composable
fun SeriEvolutionScene(
    change: SeriChange,
    modifier: Modifier = Modifier,
    seriSize: Dp = 220.dp,
    onMessage: (String) -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val fx = remember(change) { fxFor(change) }
    val clock = remember(change) { Animatable(0f) }
    LaunchedEffect(change) {
        onMessage("…")
        launch {
            var last = 0
            for ((at, pattern) in fx.vibes.sortedBy { it.first }) {
                delay((at - last).toLong()); last = at
                seriVibrate(context, pattern)
            }
        }
        clock.animateTo(fx.total.toFloat(), tween(fx.total, easing = LinearEasing))
        onMessage(SeriEvents.message(change))
        onDone()
    }
    val ms = clock.value
    val density = LocalDensity.current
    val unit = with(density) { seriSize.toPx() } / 160f
    val origin = TransformOrigin(0.5f, 124f / 140f)
    val shake = fx.shakes.sumOf { (t, a) ->
        val p = seg(ms, t, t + 420)
        if (ms < t || p >= 1f) 0.0 else (a * sin(ms * 0.25f) * (1f - p)).toDouble()
    }.toFloat()

    // Escenario: el mismo marco que Seri en Inicio, para que la animación se vea donde él está
    fun DrawScope.inSeri(block: DrawScope.() -> Unit) {
        val sw = seriSize.toPx()
        translate((size.width - sw) / 2f, (size.height - sw * 140f / 160f) / 2f) {
            scale(sw / 160f, pivot = Offset.Zero) { block() }
        }
    }

    Box(
        modifier = modifier.fillMaxWidth().height(260.dp).graphicsLayer { translationX = shake * unit },
        contentAlignment = Alignment.Center
    ) {
        // Detrás: brillos, anillos, rayos y la rejilla del escaneo
        Canvas(modifier = Modifier.matchParentSize()) {
            inSeri {
                for ((t, d, col) in fx.glows) {
                    if (ms < t || ms > t + d) continue
                    val p = seg(ms, t, t + d)
                    val sc = if (p < 0.5f) lerp(0.3f, 1f, p / 0.5f) else lerp(1f, 1.3f, (p - 0.5f) / 0.5f)
                    val a = if (p < 0.5f) 0.55f * p / 0.5f else 0.55f * (1f - (p - 0.5f) / 0.5f)
                    drawCircle(col.copy(alpha = a), 70f * sc, Offset(80f, 78f))
                }
                for ((t, col, max) in fx.rings) {
                    if (ms < t || ms > t + 900) continue
                    val p = seg(ms, t, t + 900)
                    drawCircle(col.copy(alpha = 1f - p), 50f * lerp(0.4f, max, easeOut(p)), Offset(80f, 78f), style = Stroke(3f))
                }
                if (change.event == SeriEvent.HATCH) {
                    val a = if (ms < 2100) seg(ms, 0, 2100) else 1f - seg(ms, 2100, 3500)
                    if (a > 0f) rotate(ms * 0.02f, pivot = Offset(80f, 78f)) {
                        for (i in 0 until 10) rotate(i * 36f, pivot = Offset(80f, 78f)) {
                            drawPath(Path().apply { moveTo(80f, 78f); lineTo(73f, -30f); lineTo(87f, -30f); close() }, Color(0xFFE9FFF4).copy(alpha = 0.25f * a))
                        }
                    }
                }
                if (change.event == SeriEvent.REVIVE && ms in 1100f..6050f) {
                    val a = seg(ms, 1100, 1400) * 0.35f
                    for (j in 0..6) drawLine(Cyan.copy(alpha = a), Offset(40f, 24f + j * 16f), Offset(120f, 24f + j * 16f), 0.6f)
                    for (j in 0..5) drawLine(Cyan.copy(alpha = a), Offset(40f + j * 16f, 24f), Offset(40f + j * 16f, 120f), 0.6f)
                    drawRect(Cyan.copy(alpha = a * 2.5f), Offset(40f, 24f), Size(80f, 96f), style = Stroke(1.2f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 4f))))
                }
            }
        }

        // Seri (con las mismas piezas y animaciones de siempre)
        SeriLayers(change, ms, seriSize, unit, origin)

        // Delante: cáscara, pedacitos, Vigía, cables y la lucecita del alma
        Canvas(modifier = Modifier.matchParentSize()) {
            inSeri {
                when (change.event) {
                    SeriEvent.CRACK -> {
                        val w = if (ms in 300f..950f) { val p = seg(ms, 300, 950); sin(p * PI.toFloat() * 5f) * 9f * (1f - p * 0.3f) } else 0f
                        drawSeriEgg(crack = seg(ms, 860, 1040), glow = 0.5f + 0.5f * bump(ms, 860, 2300), wobble = w)
                    }
                    SeriEvent.HATCH -> {
                        if (ms < 2100) {
                            var w = 0f; var zig = 0f
                            for (i in 0..2) {
                                val t = i * 700
                                val p = seg(ms, t, t + 420)
                                if (ms >= t && p < 1f) w = sin(p * PI.toFloat() * 4f) * (5f + i * 4f) * (1f - p)
                                zig += seg(ms, t, t + 300)
                            }
                            drawSeriEgg(crack = 1f, zig = zig / 3f, glow = 0.5f + 0.5f * seg(ms, 0, 2100), wobble = w)
                        } else if (ms < 3000) {
                            val e = easeOut(seg(ms, 2100, 3000))
                            drawSeriEgg(
                                top = Offset(-18f * e, -110f * e - 0.01f), topRot = -50f * e, topAlpha = 1f - seg(ms, 2100, 3000),
                                bottomDrop = 26f * seg(ms, 2100, 2900), bottomAlpha = 1f - seg(ms, 2100, 2900)
                            )
                        }
                    }
                    SeriEvent.DEATH -> if (ms in 1800f..4000f) {
                        val p = seg(ms, 1800, 4000)
                        val c = Offset(80f + 8f * sin(p * PI.toFloat() * 1.5f), 90f - 130f * p)
                        drawCircle(Color(0xFFC7F2DF).copy(alpha = 0.35f * (1f - p)), 13f, c)
                        drawCircle(Color(0xFFC7F2DF).copy(alpha = 0.9f * (1f - p)), 7f, c)
                    }
                    SeriEvent.REVIVE -> drawRevive(ms)
                    else -> {}
                }
                drawBits(fx.bits, ms)
            }
        }

        // Pantalla del robot (solo al revivir)
        if (change.event == SeriEvent.REVIVE && ms < 8750f) {
            val hud = when {
                ms < 1100 -> "SEÑAL DE AUXILIO"
                ms < 2600 -> "ESCANEANDO · VITALES 0%"
                ms < 3570 -> "CONECTANDO CABLES…"
                ms < 6050 -> { val n = ((ms - 3570) / 800).toInt().coerceIn(0, 2); "DESCARGA ${n + 1}/3 · VITALES ${listOf(34, 67, 100)[n]}%" }
                else -> "SERI EN LÍNEA ✓"
            }
            val a = when {
                ms < 700 -> if (((ms / 175).toInt()) % 2 == 0) 1f else 0.3f
                ms > 8350 -> 1f - seg(ms, 8350, 8750)
                else -> 1f
            }
            Text(
                hud, color = Cyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 2.dp).graphicsLayer { alpha = a }
            )
        }

        // Oscurecer (al desarmarse y al morir) y destellos
        val dim = when (change.event) {
            SeriEvent.DROP -> 0.4f * bump(ms, 500, 1900)
            SeriEvent.DEATH -> if (ms < 2500) 0.45f * seg(ms, 0, 2500) else 0.45f * (1f - seg(ms, 2500, 4200))
            else -> 0f
        }
        if (dim > 0f) Box(modifier = Modifier.matchParentSize().background(Color.Black.copy(alpha = dim)))
        val flash = fx.flashes.maxOfOrNull { (t, d) -> if (ms < t || ms > t + d) 0f else 0.95f * (1f - seg(ms, t, t + d)) } ?: 0f
        if (flash > 0f) Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.radialGradient(listOf(Color.White.copy(alpha = flash), Color(0xFFC7F2DF).copy(alpha = flash * 0.6f), Color.Transparent))
            )
        )
    }
}

/** Los Seri de cada animación: el de antes, el de después, y el gris cuando muere o revive. */
@Composable
private fun SeriLayers(change: SeriChange, ms: Float, seriSize: Dp, unit: Float, origin: TransformOrigin) {
    val to = change.to
    when (change.event) {
        SeriEvent.CRACK -> {}
        SeriEvent.HATCH -> if (ms >= 2100) {
            val p = seg(ms, 2100, 3000)
            val sc = when { p < 0.55f -> lerp(0.2f, 1.12f, p / 0.55f); p < 0.8f -> lerp(1.12f, 0.96f, (p - 0.55f) / 0.25f); else -> lerp(0.96f, 1f, (p - 0.8f) / 0.2f) }
            val ty = when { p < 0.55f -> lerp(10f, -26f, p / 0.55f); p < 0.8f -> lerp(-26f, 0f, (p - 0.55f) / 0.25f); else -> 0f }
            Seri(
                SeriPose.HOLA, size = seriSize, stage = to, mood = SeriMood.NORMAL,
                motion = SeriMotion(happy = true, waving = true),
                modifier = Modifier.graphicsLayer { transformOrigin = origin; scaleX = sc; scaleY = sc; translationY = ty * unit }
            )
        }
        SeriEvent.GROW -> if (ms < 620) {
            val p = seg(ms, 0, 650)
            val sx = if (p < 0.4f) lerp(1f, 1.08f, p / 0.4f) else lerp(1.08f, 0.9f, (p - 0.4f) / 0.6f)
            val sy = if (p < 0.4f) lerp(1f, 0.9f, p / 0.4f) else lerp(0.9f, 1.15f, (p - 0.4f) / 0.6f)
            Seri(
                SeriPose.QUIETO, size = seriSize, stage = change.from, mood = SeriMood.NORMAL,
                modifier = Modifier.graphicsLayer { transformOrigin = origin; scaleX = sx; scaleY = sy; alpha = lerp(1f, 0.2f, p) }
            )
        } else {
            val p = seg(ms, 620, 1320)
            val sx = if (p < 0.5f) lerp(0.75f, 1.1f, p / 0.5f) else lerp(1.1f, 1f, (p - 0.5f) / 0.5f)
            val sy = if (p < 0.5f) lerp(1.2f, 0.92f, p / 0.5f) else lerp(0.92f, 1f, (p - 0.5f) / 0.5f)
            Seri(
                SeriPose.HOLA, size = seriSize, stage = to, mood = SeriMood.NORMAL, motion = SeriMotion(happy = true),
                modifier = Modifier.graphicsLayer { transformOrigin = origin; scaleX = sx; scaleY = sy; alpha = lerp(0.3f, 1f, (p * 2f).coerceAtMost(1f)) }
            )
        }
        SeriEvent.DROP -> {
            val dx = if (ms < 500) sin(seg(ms, 0, 500) * PI.toFloat() * 6f) * 4f else 0f
            val fade = seg(ms, 500, 1400)
            if (fade < 1f) Seri(
                SeriPose.QUIETO, size = seriSize, stage = change.from, mood = SeriMood.DEBIL,
                modifier = Modifier.graphicsLayer { transformOrigin = origin; translationX = dx * unit; alpha = 1f - fade }
            )
            if (fade > 0f) Seri(SeriPose.QUIETO, size = seriSize, stage = to, modifier = Modifier.graphicsLayer { alpha = fade })
        }
        SeriEvent.DEATH -> {
            val p = seg(ms, 0, 2600)
            val keys = floatArrayOf(0f, -4f, 3f, -2f, -8f)
            val k = (p * 4f).coerceAtMost(3.999f)
            val rot = lerp(keys[k.toInt()], keys[k.toInt() + 1], k - k.toInt())
            val live = 1f - seg(ms, 2000, 2600)
            if (live > 0f) Seri(
                SeriPose.QUIETO, size = seriSize, stage = to, mood = SeriMood.MUY_DEBIL,
                modifier = Modifier.graphicsLayer { transformOrigin = origin; rotationZ = rot; translationY = 6f * p * unit; alpha = live }
            )
            val gray = seg(ms, 1040, 2600)
            if (gray > 0f) Seri(SeriPose.QUIETO, size = seriSize, stage = to, mood = SeriMood.MUERTO, modifier = Modifier.graphicsLayer { alpha = gray })
        }
        SeriEvent.REVIVE -> {
            val jump = (0..2).maxOf { bump(ms, 3570 + it * 800 + 380, 3570 + it * 800 + 640) }
            val grayA = 1f - seg(ms, 6050, 6450)
            if (grayA > 0f) Seri(
                SeriPose.QUIETO, size = seriSize, stage = to, mood = SeriMood.MUERTO,
                modifier = Modifier.graphicsLayer { translationY = -7f * jump * unit; alpha = grayA }
            )
            if (ms >= 6050) {
                val p = seg(ms, 6050, 6850)
                val ty = if (p < 0.5f) lerp(6f, -24f, p / 0.5f) else lerp(-24f, 0f, (p - 0.5f) / 0.5f)
                val sx = if (p < 0.5f) lerp(0.9f, 1.06f, p / 0.5f) else lerp(1.06f, 1f, (p - 0.5f) / 0.5f)
                val sy = if (p < 0.5f) lerp(1.1f, 1.06f, p / 0.5f) else lerp(1.06f, 1f, (p - 0.5f) / 0.5f)
                Seri(
                    SeriPose.HOLA, size = seriSize, stage = to, mood = SeriMood.NORMAL, motion = SeriMotion(happy = true),
                    modifier = Modifier.graphicsLayer { transformOrigin = origin; translationY = ty * unit; scaleX = sx; scaleY = sy; alpha = (p * 2f).coerceAtMost(1f) }
                )
            }
        }
    }
}

/** Vigía llega volando, escanea, conecta dos cables al pecho de Seri, da tres descargas y se va. */
private fun DrawScope.drawRevive(ms: Float) {
    if (ms >= 8350f) return
    // Dónde está Vigía (en unidades de Seri) y su inclinación
    var x = 0f; var y = 0f; var r = 0f
    if (ms < 1100) {
        val p = seg(ms, 0, 1100)
        if (p < 0.85f) { val e = easeOut(p / 0.85f); x = lerp(-110f, 2f, e); y = lerp(-240f, -6f, e); r = lerp(-20f, 4f, e) }
        else { val e = (p - 0.85f) / 0.15f; x = lerp(2f, 0f, e); y = lerp(-6f, 0f, e); r = lerp(4f, 0f, e) }
    } else if (ms >= 7450) {
        val p = seg(ms, 7450, 8350)
        if (p < 0.2f) { val e = p / 0.2f; x = lerp(0f, 4f, e); y = lerp(0f, -10f, e) }
        else { val e = ((p - 0.2f) / 0.8f).let { it * it }; x = lerp(4f, -100f, e); y = lerp(-10f, -260f, e); r = lerp(0f, -15f, e) }
    }
    // Escaneo: una línea de luz baja, sube y vuelve a bajar
    if (ms in 1100f..2600f) {
        val u = seg(ms, 1100, 2600) * 3f
        val leg = u.toInt().coerceAtMost(2)
        val f = easeInOut(u - leg)
        val yy = 22f + 98f * (if (leg == 1) 1f - f else f)
        drawRect(Cyan.copy(alpha = 0.25f), Offset(36f, yy - 4f), Size(88f, 11f))
        drawRect(Cyan, Offset(36f, yy), Size(88f, 3f))
    }
    // Cables: salen del pecho de Vigía y se conectan al pecho de Seri
    val retract = 1f - seg(ms, 5700, 6050)
    CablePaths.forEachIndexed { i, path ->
        val grow = seg(ms, 2600 + i * 120, 3100 + i * 120)
        val c = (if (ms < 5700) grow else retract)
        if (c > 0f && ms < 6050) {
            drawPartial(path, c, Color(0xFF2A3532), 3.4f)
            drawPartial(path, c, Cyan.copy(alpha = 0.5f), 1f)
            if (ms in 3220f..5700f) drawCircle(SeriDorado, 2.6f, CableEnds[i])
            for (n in 0..2) {
                val t = 3570 + n * 800
                if (ms in t.toFloat()..(t + 380).toFloat()) {
                    val p = seg(ms, t, t + 380)
                    drawPartial(path, p, Color(0xFFE9FFFF), 3f, from = (p - 0.14f).coerceAtLeast(0f))
                }
            }
        }
    }
    val core = 1f + (0..2).maxOf { bump(ms, 3570 + it * 800, 3570 + it * 800 + 420) } * 0.8f
    val arm = if (ms >= 6950) -110f * seg(ms, 6950, 7250) else 0f
    val flicker = 0.5f + 0.5f * sin(ms * 0.05f)
    translate(x, y) {
        rotate(r, pivot = Offset(22f, 100f)) {
            translate(-22f, 52f) { scale(0.55f, pivot = Offset.Zero) { drawVigia(arm, core, flicker) } }
        }
    }
}
