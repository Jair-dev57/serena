package com.example.serena.ui.screens

import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.KeyboardType
import com.example.serena.data.DailySession
import com.example.serena.data.UserEntity
import androidx.compose.material.icons.filled.LocalFireDepartment
import com.example.serena.ui.components.UserAvatar
import com.example.serena.data.SessionSource
import com.example.serena.ui.components.SerenaPrimaryButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.ExerciseEntity
import com.example.serena.ui.theme.*
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.SeriPose
import com.example.serena.ui.components.LocalSeriDays
import com.example.serena.ui.components.LocalSeriStage
import com.example.serena.ui.components.LocalSeriMood
import com.example.serena.ui.components.LocalSeriDaysSince
import com.example.serena.ui.components.SeriMood
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    user: UserEntity,
    onOpenProfile: () -> Unit,
    exercises: List<ExerciseEntity>,
    streakDays: Int,
    dailySession: DailySession?,
    sessionSource: SessionSource?,
    serverUrl: String,
    onStartDaily: () -> Unit,
    onChangeServer: (String) -> Unit,
    onStart: (ExerciseEntity) -> Unit,
    onOpenWarmup: () -> Unit
) {
    var showServerDialog by remember { mutableStateOf(false) }

    if (showServerDialog) {
        ServerDialog(
            current = serverUrl,
            onDismiss = { showServerDialog = false },
            onSave = { url ->
                showServerDialog = false
                onChangeServer(url)
            }
        )
    }

    val today = remember {
        SimpleDateFormat("EEEE d", Locale.forLanguageTag("es")).format(Date())
            .replaceFirstChar { it.uppercase() }
    }
    val firstName = user.firstName.trim().substringBefore(" ")

    // Diseño "Calma con Seri": poco texto, un solo botón grande y Seri que te invita.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(today, color = TextSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f))
            androidx.compose.material3.Icon(
                androidx.compose.material.icons.Icons.Filled.LocalFireDepartment,
                contentDescription = "Racha",
                tint = OrangeStreak,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                if (streakDays == 1) "1 día" else "$streakDays días",
                color = OrangeStreak,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Light)) { append("Hola, ") }
                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append(firstName) }
            },
            color = TextPrimary,
            fontSize = 34.sp
        )
        // Tema de la semana: Claude escribe todas las frases alrededor de el
        val theme = dailySession?.weeklyTheme.orEmpty()
        if (theme.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text("Esta semana: $theme", color = BlueAccent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        // La meta que eligió en la bienvenida
        val goal = Welcome.goal(androidx.compose.ui.platform.LocalContext.current)
        if (goal != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text("Tu meta: $goal", color = TextSecondary, fontSize = 13.sp)
            Welcome.homeLine(goal)?.let { Text(it, color = BlueAccent.copy(alpha = 0.8f), fontSize = 13.sp) }
        }
        Spacer(modifier = Modifier.height(24.dp))

        // Globo de Seri
        Box(
            modifier = Modifier
                .align(Alignment.End)
                .widthIn(max = 230.dp)
                .background(BgCard, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 6.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                when {
                    dailySession == null && serverUrl.isBlank() -> "Configura el servidor y practicamos juntos."
                    dailySession == null -> "Estoy preparando tu sesión..."
                    // La frase del día la escribe Claude; si no hay, la de siempre
                    dailySession.seriLine.isNotBlank() -> dailySession.seriLine
                    else -> "¿${dailySession.totalMinutes} minutos conmigo?"
                },
                color = TextPrimary,
                fontSize = 15.sp
            )
        }

        // Seri dentro de un brillo suave
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(240.dp)
                    .background(
                        Brush.radialGradient(listOf(BlueAccent.copy(alpha = 0.18f), BlueAccent.copy(alpha = 0.04f), Color.Transparent)),
                        CircleShape
                    )
            )
            Seri(SeriPose.ALARGA, size = 200.dp)
        }
        // Etapa de Seri: crece con los días que practicas este mes; se debilita o se duerme si no practicas
        val stage = LocalSeriStage.current
        val mood = LocalSeriMood.current
        val monthDays = LocalSeriDays.current
        val daysSince = LocalSeriDaysSince.current ?: 0
        val next = stage.next
        val (line1, line2) = when (mood) {
            SeriMood.DORMIDO -> "Seri está dormido" to "Practica hoy para despertarlo"
            SeriMood.DEBIL -> "Seri está débil" to "Llevas $daysSince días sin practicar. A los 10 se duerme."
            SeriMood.NORMAL -> "${stage.label}  ·  $monthDays ${if (monthDays == 1) "día" else "días"} este mes" to
                (if (next != null) (next.fromDays - monthDays).let { n -> "${if (n == 1) "Falta 1 día" else "Faltan $n días"} para la etapa ${next.label}" } else "¡Seri está al máximo este mes!")
        }
        Text(
            line1,
            color = if (mood == SeriMood.NORMAL) TextPrimary else OrangeStreak,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Text(line2, color = TextSecondary, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(12.dp))

        // El único botón grande
        val ready = dailySession != null
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .background(if (ready) BlueAccent else BgCardIcon, RoundedCornerShape(30.dp))
                .clickable(enabled = ready) { onStartDaily() },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = if (ready) BgPage else TextSecondary)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                if (ready) "Empezar · ${dailySession!!.totalMinutes} min" else "Empezar",
                color = if (ready) BgPage else TextSecondary,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        if (dailySession != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                dailySession.steps.joinToString("  ·  ") { stepLabel(it.type) },
                color = TextSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(modifier = Modifier.height(24.dp))

        // Calentamiento rápido, con Seri respirando
        HorizontalDivider(color = BgCardIcon)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenWarmup() }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Seri(SeriPose.RESPIRA, size = 60.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Antes de hablar", color = TextSecondary, fontSize = 12.sp)
                Text("Calentamiento · 3 min", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = TextSecondary)
        }
        HorizontalDivider(color = BgCardIcon)

        Spacer(modifier = Modifier.height(16.dp))
        DailyMission()

        // Servidor: pequeño, al final
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                when {
                    serverUrl.isBlank() -> "Sin servidor configurado"
                    sessionSource == SessionSource.SERVER && dailySession?.writtenBy == "claude" -> "Sesión escrita por Claude para tu nivel"
                    sessionSource != null -> sessionSource.label
                    else -> serverUrl
                },
                color = TextSecondary,
                fontSize = 11.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (serverUrl.isBlank()) "Configurar" else "Cambiar",
                color = BlueAccent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { showServerDialog = true }.padding(4.dp)
            )
        }
    }
}

/** Nombre de una palabra para cada paso de la sesión: menos texto en Hoy. */
private fun stepLabel(type: String) = when (type) {
    "RESPIRACION" -> "Respirar"
    "SILABAS_PROLONGADAS" -> "Alargar"
    "PALABRAS_DIFICILES" -> "Palabras"
    "FRASES_CORTAS" -> "Frases"
    "LECTURA" -> "Leer"
    "HABLA_ESPONTANEA" -> "Hablar"
    "PENSAMIENTO_TCC" -> "Ensayar"
    "LLAMADA_SIMULADA" -> "Llamada"
    "AUTOEVALUACION" -> "¿Cómo te fue?"
    else -> "Practicar"
}

/** Dialogo para escribir la direccion (IP) del computador donde corre el servidor. */
@Composable
private fun ServerDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(current.removePrefix("http://")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Direccion del servidor") },
        text = {
            Column {
                Text("Escribe la IP de tu computador, por ejemplo 192.168.100.20", fontSize = 13.sp)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    placeholder = { Text("192.168.100.20") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}


private val missions = listOf(
    "Saluda a alguien que no conoces, por ejemplo al vecino o al vigilante.",
    "Pregunta la hora o una dirección a una persona.",
    "Pide algo en una tienda hablando despacio.",
    "Llama a alguien de confianza y cuéntale algo de tu día.",
    "Di tu nombre completo en voz alta a alguien nuevo.",
    "Pide un café o un jugo en voz alta, sin señalar.",
    "Haz una pregunta en una conversación en grupo."
)

/** Misión de la vida real del día y autorregistro: cómo te fue se guarda en el diario. */
@Composable
private fun DailyMission() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("serena_mision", android.content.Context.MODE_PRIVATE) }
    val todayKey = remember { java.time.LocalDate.now().toString() }
    val mission = remember { missions[java.time.LocalDate.now().dayOfYear % missions.size] }
    var doneResult by remember { mutableStateOf(if (prefs.getString("fecha", "") == todayKey) prefs.getString("resultado", "") else "") }
    var asking by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    fun save(label: String, intensity: com.example.serena.data.BlockIntensity) {
        prefs.edit().putString("fecha", todayKey).putString("resultado", label).apply()
        doneResult = label
        asking = false
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.example.serena.data.AppDatabase.getInstance(context).blockEntryDao().insert(
                com.example.serena.data.BlockEntryEntity(
                    word = "", situation = "Misión: $mission", intensity = intensity,
                    createdAt = System.currentTimeMillis(), note = "Me fue: $label"
                )
            )
        }
    }

    // Seri te saluda con la misión; al marcarla como hecha, le sale una hojita dorada en el brote
    val done = doneResult.orEmpty().isNotBlank()
    val leaf by androidx.compose.animation.core.animateFloatAsState(
        if (done) 1f else 0f, androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "hojita"
    )
    Box(modifier = Modifier.fillMaxWidth().background(BgCard, RoundedCornerShape(20.dp))) {
    Seri(
        SeriPose.HOLA, size = 84.dp,
        motion = com.example.serena.ui.components.SeriMotion(waving = !done, happy = done, goldLeaf = leaf),
        modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp)
    )
    Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp)
    ) {
        Text("Misión de hoy", color = TextSecondary, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(4.dp))
        Text(mission, color = TextPrimary, fontSize = 15.sp, modifier = Modifier.padding(end = 70.dp))
        Spacer(modifier = Modifier.height(10.dp))
        when {
            doneResult.orEmpty().isNotBlank() ->
                Text("Hecha · $doneResult. Quedó en tu diario.", color = BlueAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            asking -> {
                Text("¿Cómo te fue?", color = TextSecondary, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "Bien" to com.example.serena.data.BlockIntensity.LEVE,
                        "Más o menos" to com.example.serena.data.BlockIntensity.MEDIO,
                        "Me costó" to com.example.serena.data.BlockIntensity.FUERTE
                    ).forEach { (label, intensity) ->
                        Box(
                            modifier = Modifier.background(BgCardIcon, RoundedCornerShape(14.dp)).clickable { save(label, intensity) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) { Text(label, color = TextPrimary, fontSize = 13.sp) }
                    }
                }
            }
            else -> Box(
                modifier = Modifier.background(BlueAccent, RoundedCornerShape(14.dp)).clickable { asking = true }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) { Text("Ya lo hice", color = BgPage, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }
    }
    }
}
