package com.example.serena.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private val FireOrange = Color(0xFFFF9F43)
private val FireRed = Color(0xFFFF6B3D)
private val FireGold = Color(0xFFE9C46A)

/** Una llama (forma de gota) centrada en [c], de alto [h]. */
private fun DrawScope.flame(c: Offset, h: Float, color: Brush) {
    val w = h * 0.72f
    val p = Path().apply {
        moveTo(c.x, c.y - h / 2f)
        cubicTo(c.x + w * 0.15f, c.y - h * 0.22f, c.x + w / 2f, c.y - h * 0.05f, c.x + w / 2f, c.y + h * 0.18f)
        cubicTo(c.x + w / 2f, c.y + h * 0.42f, c.x + w * 0.25f, c.y + h / 2f, c.x, c.y + h / 2f)
        cubicTo(c.x - w * 0.25f, c.y + h / 2f, c.x - w / 2f, c.y + h * 0.42f, c.x - w / 2f, c.y + h * 0.18f)
        cubicTo(c.x - w / 2f, c.y - h * 0.02f, c.x - w * 0.22f, c.y - h * 0.12f, c.x - w * 0.1f, c.y - h * 0.3f)
        cubicTo(c.x - w * 0.05f, c.y - h * 0.38f, c.x, c.y - h * 0.44f, c.x, c.y - h / 2f)
        close()
    }
    drawPath(p, color)
}

/**
 * Al terminar al menos un ejercicio del día, Seri enciende el fuego: una llama grande en medio de la pantalla
 * y el contador de días sube de [from] a [to]. Vibra al encender. Se cierra sola (o al tocarla).
 */
@Composable
fun FireScene(from: Int, to: Int, onDone: () -> Unit) {
    val context = LocalContext.current
    val pop = remember { Animatable(0f) }
    val fade = remember { Animatable(0f) }
    val sparks = remember { List(18) { Triple(Random.nextFloat(), Random.nextFloat(), 0.5f + Random.nextFloat()) } }
    val tr = rememberInfiniteTransition(label = "fuego")
    val flick by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "flick")
    val rise by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "rise")

    LaunchedEffect(Unit) {
        fade.animateTo(1f, tween(250))
        seriVibrate(context, longArrayOf(60, 50, 90))
        pop.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        seriVibrate(context, longArrayOf(40, 40, 40, 40, 140))
        delay(1900)
        fade.animateTo(0f, tween(350))
        onDone()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fade.value }
            .background(Color.Black.copy(alpha = 0.88f))
            .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(300.dp)) {
                // La llama grande, con chispas que suben
                Canvas(modifier = Modifier.size(300.dp)) {
                    val c = Offset(size.width / 2f, size.height * 0.5f)
                    val s = pop.value * (1f + 0.05f * flick)
                    scale(s, pivot = Offset(c.x, size.height * 0.85f)) {
                        drawCircle(Brush.radialGradient(listOf(FireOrange.copy(alpha = 0.35f), Color.Transparent), center = c, radius = size.width * 0.55f), size.width * 0.55f, c)
                        flame(c, size.height * (0.78f + 0.04f * flick), Brush.verticalGradient(listOf(FireGold, FireOrange, FireRed), c.y - size.height * 0.4f, c.y + size.height * 0.4f))
                        flame(Offset(c.x, c.y + size.height * 0.07f), size.height * (0.48f + 0.05f * (1f - flick)), Brush.verticalGradient(listOf(Color(0xFFFFF1B8), FireGold), c.y - size.height * 0.2f, c.y + size.height * 0.3f))
                    }
                    if (pop.value > 0.6f) sparks.forEachIndexed { i, (x, start, speed) ->
                        val p = (start + rise * speed) % 1f
                        val px = c.x + (x - 0.5f) * size.width * 0.7f + sin((p + i) * 2f * PI.toFloat()) * 8f
                        val py = size.height * 0.75f - p * size.height * 0.7f
                        drawCircle(FireGold.copy(alpha = 1f - p), 3.5f * (1f - p * 0.5f) + 1f, Offset(px, py))
                    }
                }
                // Seri, contento, delante de la llama
                Seri(
                    SeriPose.HOLA, size = 130.dp, motion = SeriMotion(happy = true, waving = true),
                    modifier = Modifier.graphicsLayer { translationY = 30.dp.toPx(); alpha = pop.value; scaleX = 0.7f + 0.3f * pop.value; scaleY = 0.7f + 0.3f * pop.value }
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            // El contador sube de [from] a [to]
            val shown = if (pop.value >= 1f) to else from
            Text("$shown", color = FireOrange, fontSize = 64.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.graphicsLayer { alpha = pop.value })
            Text(
                if (to == 1) "¡Primer día de práctica!" else "¡Un día más de práctica!",
                color = Color(0xFFEDEDED), fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = pop.value }
            )
        }
    }
}
