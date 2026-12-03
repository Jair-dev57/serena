package com.example.serena.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.ExerciseEntity
import com.example.serena.ui.components.SerenaField
import com.example.serena.ui.components.SerenaPrimaryButton
import com.example.serena.ui.theme.*
import kotlin.math.roundToInt

/** Lo que el usuario contesto en la autoevaluacion. */
data class SelfAssessment(val severity: Int, val anxiety: Int, val note: String?)

/**
 * Autoevaluacion al terminar un ejercicio: tartamudez de hoy (0 a 9),
 * ansiedad al hablar (0 a 10) y una nota opcional.
 *
 * [onSave] recibe la respuesta; [onSkip] se llama si el usuario cierra sin contestar
 * (la practica igual cuenta para la racha y los minutos).
 */
@Composable
fun SelfAssessmentScreen(
    exercise: ExerciseEntity,
    onSave: (SelfAssessment) -> Unit,
    onSkip: () -> Unit
) {
    var severity by remember { mutableStateOf<Int?>(null) }
    var anxiety by remember { mutableStateOf<Int?>(null) }
    var note by remember { mutableStateOf("") }

    BackHandler { onSkip() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .systemBarsPadding()
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(BgCard, shape = CircleShape)
                    .clickable { onSkip() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Saltar autoevaluacion", tint = TextSecondary, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text("Como fue hoy?", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(exercise.name, color = TextSecondary, fontSize = 12.sp)
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Gravedad 0 a 9: una fila de botones
            Column {
                Text("Tartamudez hoy", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("Piensa en todo el dia, no solo en la practica.", color = TextSecondary, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (0..9).forEach { value ->
                        val selected = severity == value
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .background(if (selected) BlueAccent else BgCard, shape = RoundedCornerShape(10.dp))
                                .clickable { severity = value },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                value.toString(),
                                color = if (selected) BgPage else TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Nada", color = TextSecondary, fontSize = 11.sp)
                    Text("Muy fuerte", color = TextSecondary, fontSize = 11.sp)
                }
            }

            // Ansiedad 0 a 10: deslizador
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text("Ansiedad al hablar", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(anxiety?.toString() ?: "-", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = (anxiety ?: 0).toFloat(),
                    onValueChange = { anxiety = it.roundToInt() },
                    valueRange = 0f..10f,
                    steps = 9,
                    colors = SliderDefaults.colors(
                        thumbColor = if (anxiety == null) TextSecondary else OrangeStreak,
                        activeTrackColor = if (anxiety == null) BgCardIcon else OrangeStreak,
                        inactiveTrackColor = BgCardIcon,
                        activeTickColor = BgCard,
                        inactiveTickColor = BgCard
                    )
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("0 tranquilo", color = TextSecondary, fontSize = 11.sp)
                    Text("10 panico", color = TextSecondary, fontSize = 11.sp)
                }
            }

            SerenaField(
                label = "Nota (opcional)",
                value = note,
                onValueChange = { note = it.take(280) },
                placeholder = "Que paso hoy al hablar?",
                imeAction = ImeAction.Done
            )
        }

        val ready = severity != null && anxiety != null
        if (!ready) {
            Text(
                "Elige un numero en cada pregunta para guardar.",
                color = TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        SerenaPrimaryButton(
            text = "Guardar y terminar",
            modifier = Modifier.fillMaxWidth(),
            loading = false,
            onClick = {
                val s = severity
                val a = anxiety
                if (s != null && a != null) {
                    onSave(SelfAssessment(s, a, note.trim().ifEmpty { null }))
                }
            }
        )
    }
}
