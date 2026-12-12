package com.example.serena.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.audio.SeriVoice
import com.example.serena.data.ExerciseEntity
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.SeriMotion
import com.example.serena.ui.components.SeriPose
import com.example.serena.ui.theme.*
import org.json.JSONObject

/** Una pregunta de Seri con respuestas rápidas para tocar en vez de escribir. */
private data class ThinkStep(val question: String, val quick: List<String>)

private val steps = listOf(
    ThinkStep(
        "¿Qué situación te da nervios?",
        listOf("Llamar por teléfono", "Pedir en un restaurante", "Presentarme", "Una entrevista", "Hablar en una reunión")
    ),
    ThinkStep(
        "¿Qué temes que pase?",
        listOf("Trabarme y que se rían", "Que piensen que soy raro", "Que no me entiendan", "Quedarme callado")
    ),
    ThinkStep(
        "¿Cómo se llama ese pensamiento?",
        listOf("Adivino el futuro", "Exagero lo malo", "Leo la mente de los demás", "Todo o nada")
    ),
    ThinkStep(
        "¿Qué le dirías a un amigo que piensa eso?",
        listOf("Trabarse no es tan grave", "La mayoría ni lo nota", "Lo importante es lo que digo", "Puedo tomarme mi tiempo")
    )
)

/** Mini experimento para comprobar el pensamiento en la vida real, segun su tipo. */
private fun experimentFor(type: String) = when (type) {
    "Adivino el futuro" -> "Antes de la situación anota qué crees que pasará. Después anota qué pasó de verdad."
    "Exagero lo malo" -> "Después de la situación califica de 0 a 10 qué tan grave fue de verdad."
    "Leo la mente de los demás" -> "Si puedes, pregunta a alguien de confianza si notó algo. Casi nadie nota tanto."
    "Todo o nada" -> "Cuenta cuántas frases salieron bien, no solo las que se trabaron."
    else -> "Anota qué pasó de verdad y compáralo con lo que temías."
}

/**
 * Pensar distinto (TCC): Seri pregunta qué situación da nervios, qué temes y qué le dirías
 * a un amigo. Al final ves tu frase nueva. Se guarda la última para recordártela la próxima vez.
 */
@Composable
fun ThinkScreen(
    exercise: ExerciseEntity,
    onFinish: (ExerciseEntity?) -> Unit,
    /** Situación del día, si viene de la sesión (si no, la eliges tú). */
    situation: String? = null
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("serena_pensar", Context.MODE_PRIVATE) }
    val last = remember { runCatching { JSONObject(prefs.getString("ultimo", "") ?: "") }.getOrNull() }

    var step by remember { mutableStateOf(0) }
    val answers = remember { mutableStateListOf(situation.orEmpty(), "", "", "") }

    // Seri lee en voz alta cada pregunta y, al final, tu pensamiento nuevo
    val voice = remember { SeriVoice(context, "Pensar") }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }
    LaunchedEffect(step) {
        // Las preguntas ya están escritas en pantalla: con voz solo si está encendido en Configuración
        if (step < steps.size) voice.sayInstruction(steps[step].question, showText = false)
        else voice.sayInstruction("Tu pensamiento nuevo: " + answers[3] + ". Dilo conmigo, despacio.", showText = false)
    }
    // La nube del miedo se aclara a medida que avanzas: gris con lluvia al empezar, menta al terminar
    val cloudTarget = if (step >= steps.size) 1f else step / steps.size.toFloat() * 0.85f
    val cloud by androidx.compose.animation.core.animateFloatAsState(cloudTarget, androidx.compose.animation.core.tween(1800, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "nube")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = TextSecondary, modifier = Modifier.clickable { onFinish(null) })
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                repeat(steps.size + 1) { index ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .background(if (index <= step) GreenSuccess else BgCardIcon, RoundedCornerShape(2.dp))
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(12.dp))
            if (step < steps.size) {
                Seri(if (voice.speaking) SeriPose.QUIETO else SeriPose.PIENSA, size = 170.dp, speech = voice, motion = SeriMotion(cloud = cloud, gazeX = 0.6f, gazeY = -0.6f))
                Spacer(modifier = Modifier.height(8.dp))
                Text(steps[step].question, color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(16.dp))

                // La vez pasada: para comparar lo que temías con lo que de verdad pasó
                if (step == 0 && last != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(BgCard, RoundedCornerShape(16.dp))
                            .padding(14.dp)
                    ) {
                        Text("La vez pasada temías", color = TextSecondary, fontSize = 12.sp)
                        Text("\"${last.optString("miedo")}\"", color = TextPrimary, fontSize = 15.sp)
                        val exp = last.optString("experimento")
                        Text(
                            if (exp.isNotBlank()) "Tu experimento era: $exp" else "¿Pasó de verdad? Casi nunca es tan grave.",
                            color = BlueAccent, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                OutlinedTextField(
                    value = answers[step],
                    onValueChange = { answers[step] = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Escribe o toca una opción", color = TextSecondary) },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = BlueAccent,
                        unfocusedBorderColor = BgCardIcon,
                        cursorColor = BlueAccent
                    )
                )
                Spacer(modifier = Modifier.height(12.dp))
                steps[step].quick.forEach { option ->
                    val selected = answers[step] == option
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .background(if (selected) BgCardIcon else BgCard, RoundedCornerShape(14.dp))
                            .clickable { answers[step] = option }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(option, color = if (selected) BlueAccent else TextPrimary, fontSize = 15.sp)
                    }
                }
            } else {
                // Resumen: el miedo tachado y tu frase nueva en grande
                Seri(SeriPose.HOLA, size = 170.dp, speech = voice, motion = SeriMotion(cloud = 1f, happy = !voice.speaking, waving = !voice.speaking))
                Spacer(modifier = Modifier.height(8.dp))
                Text(answers[0], color = TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    answers[1],
                    color = TextSecondary,
                    fontSize = 18.sp,
                    textDecoration = TextDecoration.LineThrough,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(answers[3], color = BlueAccent, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(16.dp))
                Column(
                    modifier = Modifier.fillMaxWidth().background(BgCard, RoundedCornerShape(16.dp)).padding(14.dp)
                ) {
                    Text("Mini experimento", color = TextSecondary, fontSize = 12.sp)
                    Text(experimentFor(answers[2]), color = TextPrimary, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text("Dila en voz alta, despacio, antes de la situación.", color = TextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
            }
        }

        val canContinue = step >= steps.size || answers[step].isNotBlank()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (canContinue) BlueAccent else BgCardIcon, RoundedCornerShape(18.dp))
                .clickable(enabled = canContinue) {
                    if (step < steps.size) {
                        step += 1
                    } else {
                        prefs.edit().putString(
                            "ultimo",
                            JSONObject()
                                .put("situacion", answers[0])
                                .put("miedo", answers[1])
                                .put("tipo", answers[2])
                                .put("frase", answers[3])
                                .put("experimento", experimentFor(answers[2]))
                                .put("fecha", System.currentTimeMillis())
                                .toString()
                        ).apply()
                        onFinish(exercise)
                    }
                }
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (step < steps.size) "Seguir" else "Guardar",
                color = if (canContinue) BgPage else TextSecondary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
