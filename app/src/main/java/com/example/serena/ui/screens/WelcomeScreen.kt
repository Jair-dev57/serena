package com.example.serena.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.SeriMood
import com.example.serena.ui.components.SeriPose
import com.example.serena.ui.components.SeriStage
import com.example.serena.ui.theme.*

/** Bienvenida de la primera vez: Seri se presenta y pregunta para qué quieres entrenar tu voz. */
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

    fun seen(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("vista", false)

    fun goal(context: Context): String? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("meta", null)

    fun save(context: Context, goal: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("vista", true)
            .putString("meta", goal)
            .apply()
    }
}

@Composable
fun WelcomeScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    var page by remember { mutableStateOf(0) }
    var goal by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = page > 0) { page-- }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Puntos de avance
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { i ->
                Box(
                    Modifier
                        .size(width = if (i == page) 22.dp else 8.dp, height = 8.dp)
                        .background(if (i <= page) BlueAccent else BgCardIcon, CircleShape)
                )
            }
        }

        AnimatedContent(
            targetState = page,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "bienvenida"
        ) { p ->
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                when (p) {
                    0 -> {
                        Seri(SeriPose.HOLA, size = 240.dp, stage = SeriStage.BROTE, mood = SeriMood.NORMAL)
                        Spacer(Modifier.height(20.dp))
                        Title("Hola, soy Seri")
                        Spacer(Modifier.height(8.dp))
                        Sub("Entreno tu voz contigo, unos minutos al día. Sin prisa y a tu ritmo.")
                    }
                    1 -> {
                        Seri(SeriPose.PIENSA, size = 150.dp, stage = SeriStage.BROTE, mood = SeriMood.NORMAL)
                        Spacer(Modifier.height(12.dp))
                        Title("¿Para qué quieres entrenar tu voz?")
                        Spacer(Modifier.height(16.dp))
                        Welcome.GOALS.forEach { g ->
                            val selected = goal == g
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .background(if (selected) BlueAccent.copy(alpha = 0.18f) else BgCard, RoundedCornerShape(18.dp))
                                    .border(1.5.dp, if (selected) BlueAccent else BgCard, RoundedCornerShape(18.dp))
                                    .clickable { goal = g }
                                    .padding(horizontal = 18.dp, vertical = 14.dp)
                            ) {
                                Text(
                                    g,
                                    color = if (selected) BlueAccent else TextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                    else -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy((-14).dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Seri(SeriPose.QUIETO, size = 90.dp, stage = SeriStage.BROTE, mood = SeriMood.NORMAL)
                            Seri(SeriPose.QUIETO, size = 110.dp, stage = SeriStage.FUERTE, mood = SeriMood.NORMAL)
                            Seri(SeriPose.QUIETO, size = 140.dp, stage = SeriStage.LEGENDARIO, mood = SeriMood.NORMAL)
                        }
                        Spacer(Modifier.height(20.dp))
                        Title("Practica y crezco contigo")
                        Spacer(Modifier.height(8.dp))
                        Sub("Cada día que practicas me hago más fuerte. Con 30 días en el mes llego a Guardián.")
                    }
                }
            }
        }

        // Botón grande
        val canGo = page != 1 || goal != null
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .background(if (canGo) BlueAccent else BgCardIcon, RoundedCornerShape(30.dp))
                .clickable(enabled = canGo) {
                    if (page < 2) page++ else {
                        Welcome.save(context, goal)
                        onDone()
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                when (page) { 0 -> "Empezar"; 1 -> "Seguir"; else -> "Vamos" },
                color = if (canGo) BgPage else TextSecondary,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun Title(text: String) =
    Text(text, color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)

@Composable
private fun Sub(text: String) =
    Text(text, color = TextSecondary, fontSize = 16.sp, textAlign = TextAlign.Center)
