package com.example.serena.ui.screens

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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.AppDatabase
import com.example.serena.data.ProgressCalculator
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.SeriDorado
import com.example.serena.ui.components.SeriMenta
import com.example.serena.ui.components.SeriPose
import com.example.serena.ui.components.SeriStage
import com.example.serena.ui.components.LocalSeriStage
import com.example.serena.ui.theme.*
import kotlin.random.Random
import kotlinx.coroutines.delay

/**
 * Al terminar la sesión del día: Seri salta, cae confeti y ves tu racha.
 * @param serverMessage mensaje del servidor sobre tus niveles (null mientras llega o si no hay conexión).
 */
@Composable
fun CelebrationScreen(serverMessage: String?, onDone: () -> Unit) {
    val context = LocalContext.current
    var streak by remember { mutableStateOf<Int?>(null) }
    var grewTo by remember { mutableStateOf<SeriStage?>(null) }
    LaunchedEffect(Unit) {
        // Espera un momento a que se guarde la práctica de hoy, para contarla en la racha
        delay(600)
        val sessions = AppDatabase.getInstance(context).practiceSessionDao().getAll()
        streak = ProgressCalculator.getStreakDays(sessions)
        // Si hoy Seri llegó a una etapa nueva, se celebra
        val monthDays = ProgressCalculator.daysPracticedThisMonth(sessions)
        val stage = SeriStage.forDays(monthDays)
        if (stage != SeriStage.BROTE && monthDays == stage.fromDays) grewTo = stage
    }

    val transition = rememberInfiniteTransition(label = "fiesta")
    val jump by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "salto"
    )
    val fall by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart),
        label = "confeti"
    )
    // Confeti: posición, velocidad y color al azar, fijos para toda la pantalla
    val confetti = remember {
        val colors = listOf(SeriMenta, SeriDorado, Color(0xFFF2A7A0), Color(0xFFEDEDED))
        List(40) { Triple(Random.nextFloat(), Random.nextFloat(), colors[it % colors.size]) }
    }

    Box(modifier = Modifier.fillMaxSize().background(BgPage)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            confetti.forEachIndexed { i, (x, start, color) ->
                val speed = 0.6f + (i % 5) * 0.12f
                val y = ((start + fall * speed) % 1f) * size.height
                drawCircle(color.copy(alpha = 0.8f), radius = 4.dp.toPx() + (i % 3), center = Offset(x * size.width, y))
            }
        }

        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.weight(1f))
            Seri(
                SeriPose.HOLA,
                size = 230.dp,
                stage = grewTo ?: LocalSeriStage.current,
                animate = false,
                modifier = Modifier.graphicsLayer { translationY = -jump * 28.dp.toPx() }
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                grewTo?.let { "¡Seri creció!" } ?: "¡Lo lograste!",
                color = TextPrimary,
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold
            )
            grewTo?.let {
                Text("Ahora es ${it.label}", color = SeriDorado, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(14.dp))
            val days = streak
            if (days != null && days > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(10.dp).background(OrangeStreak, CircleShape))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (days == 1) "1 día de racha" else "$days días seguidos",
                        color = OrangeStreak,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                serverMessage ?: "Seri te espera mañana",
                color = TextSecondary,
                fontSize = 15.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .background(BlueAccent, RoundedCornerShape(29.dp))
                    .clickable { onDone() },
                contentAlignment = Alignment.Center
            ) {
                Text("Listo", color = BgPage, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
