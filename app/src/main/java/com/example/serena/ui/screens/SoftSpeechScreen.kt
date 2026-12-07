package com.example.serena.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import com.example.serena.data.ExerciseEntity
import com.example.serena.data.SOFT_SEPARATOR
import com.example.serena.ui.theme.*

/**
 * Hablar suave: tres partes seguidas y una pregunta final.
 * 1) Inicio suave (empezar cada palabra con aire), 2) Alargar, 3) Contacto suave,
 * 4) "¿Qué tan natural sonó?" (se guarda; si suena robot, la próxima vez no hay que exagerar tanto).
 * Al terminar cuenta como un solo ejercicio hecho.
 */
@Composable
fun SoftSpeechScreen(
    exercise: ExerciseEntity,
    onFinish: (ExerciseEntity?) -> Unit,
    content: List<String> = emptyList()
) {
    val context = LocalContext.current
    var part by remember { mutableStateOf(0) }
    // content = frases de alargar + SOFT_SEPARATOR + frases de inicio suave (cualquiera puede venir vacia)
    val stretch = remember(content) { content.takeWhile { it != SOFT_SEPARATOR } }
    val starts = remember(content) { content.dropWhile { it != SOFT_SEPARATOR }.drop(1) }

    fun next(done: ExerciseEntity?) {
        if (done == null) onFinish(null) else part += 1
    }

    key(part) {
        when (part) {
            0 -> TalkScreen(exercise = exercise.copy(shortName = "Inicio"), onFinish = ::next, content = starts)
            1 -> PacerScreen(exercise = exercise.copy(shortName = "Alargar"), mode = PacerMode.ALARGAR, onFinish = ::next, content = stretch)
            2 -> PacerScreen(exercise = exercise.copy(shortName = "Contacto"), mode = PacerMode.CONTACTO, onFinish = ::next)
            else -> NaturalnessRating { score ->
                context.getSharedPreferences("serena_suave", Context.MODE_PRIVATE).edit().putInt("naturalidad", score).apply()
                onFinish(exercise)
            }
        }
    }
}

@Composable
private fun NaturalnessRating(onPick: (Int) -> Unit) {
    val options = listOf(1 to "Muy robot", 2 to "Algo robot", 3 to "Natural")
    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("¿Cómo sonó tu voz?", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text("Hablar suave debe sonar tranquilo, no lento ni robot.", color = TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        options.forEach { (score, label) ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .background(BgCard, RoundedCornerShape(18.dp))
                    .clickable { onPick(score) }
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) { Text(label, color = TextPrimary, fontSize = 15.sp) }
        }
    }
}
