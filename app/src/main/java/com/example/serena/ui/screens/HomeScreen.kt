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
    onOpenWarmup: () -> Unit,
    onOpenMission: () -> Unit = {},
    onOpenPlant: () -> Unit = {}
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
    // Saludo según la hora del día
    val greeting = remember {
        when (java.time.LocalTime.now().hour) {
            in 5..11 -> "Buenos días, "
            in 12..18 -> "Buenas tardes, "
            else -> "Buenas noches, "
        }
    }

    // Diseño "Calma con Seri": solo saludo, Seri, su globo y un botón. Nada más.
    var showStage by remember { mutableStateOf(false) }

    // Evolución de Seri: si cambió desde la última vez que lo viste (nació, creció, se desarmó,
    // murió o revivió), aquí se ve la animación una sola vez, con vibración.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val seriStage = LocalSeriStage.current
    val seriMood = LocalSeriMood.current
    val seriDays = LocalSeriDays.current
    val seriMissed = com.example.serena.ui.components.LocalSeriMissed.current
    val seriLoaded = com.example.serena.ui.components.LocalSeriLoaded.current
    val seriDead = seriMood == SeriMood.MUERTO
    var seriChange by remember { mutableStateOf<com.example.serena.ui.components.SeriChange?>(null) }
    var seriSays by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(seriLoaded, seriStage, seriDead) {
        if (seriLoaded && seriChange == null) {
            seriChange = com.example.serena.ui.components.SeriEvents.pending(ctx, seriStage, seriDead)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(today, color = TextSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f))
            if (streakDays > 0) {
                Icon(
                    Icons.Filled.LocalFireDepartment,
                    contentDescription = "Racha",
                    tint = OrangeStreak,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("$streakDays", color = OrangeStreak, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Light)) { append(greeting) }
                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append(firstName) }
            },
            color = TextPrimary,
            fontSize = 30.sp
        )

        Spacer(modifier = Modifier.height(20.dp))
        Column(modifier = Modifier.fillMaxWidth()) {
            val noServer = dailySession == null && serverUrl.isBlank()
            Box(
                modifier = Modifier
                    .align(Alignment.End)
                    .widthIn(max = 240.dp)
                    .background(BgCard, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 6.dp))
                    .clickable(enabled = noServer) { showServerDialog = true }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(
                    when {
                        seriSays != null -> seriSays!!
                        seriDead -> "Te esperé 7 días… Practica hoy para revivirme."
                        seriMissed >= 5 -> "Casi no tengo fuerzas… Practica hoy y recupero mi energía."
                        seriMissed >= 3 -> "Me estoy desarmando… Practica hoy y me recupero."
                        seriMissed >= 1 -> "Ayer no practicamos y me siento cansado. ¿Practicamos hoy?"
                        noServer -> "Toca aquí para conectar el servidor."
                        dailySession == null -> "Estoy preparando tu sesión..."
                        // La frase del día la escribe Claude; si no hay, la de tu meta o la de siempre
                        dailySession.seriLine.isNotBlank() -> dailySession.seriLine
                        else -> Welcome.homeLine(Welcome.goal(androidx.compose.ui.platform.LocalContext.current))
                            ?: "¿${dailySession.totalMinutes} minutos conmigo?"
                    },
                    color = TextPrimary,
                    fontSize = 15.sp
                )
            }

            // Seri dentro de un brillo suave. Al tocarlo te dice cómo va (sin presionar).
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null
                    ) { showStage = !showStage },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(250.dp)
                        .background(
                            Brush.radialGradient(listOf(BlueAccent.copy(alpha = 0.18f), BlueAccent.copy(alpha = 0.04f), Color.Transparent)),
                            CircleShape
                        )
                )
                val change = seriChange
                if (change != null) {
                    com.example.serena.ui.components.SeriEvolutionScene(
                        change = change,
                        onMessage = { seriSays = it },
                        onDone = {
                            com.example.serena.ui.components.SeriEvents.markSeen(ctx, change.to, seriDead)
                            seriChange = null
                        }
                    )
                } else {
                    Seri(if (seriStage.isEgg || seriMood != SeriMood.NORMAL) SeriPose.QUIETO else SeriPose.ALARGA, size = 220.dp)
                }
            }
            // Debajo de Seri, siempre: su etapa y cuánto falta para la siguiente (o su energía si está débil)
            val next = seriStage.next
            val line1 = when {
                seriDead -> "Seri murió"
                seriMissed > 0 -> "${seriStage.label} · energía ${maxOf(5, 100 - seriMissed * 15)}%"
                else -> "${seriStage.label} · $seriDays ${if (seriDays == 1) "día" else "días"} de práctica"
            }
            val line2 = when {
                seriDead -> "Practica hoy para revivirlo"
                seriMissed > 0 -> "Practica hoy para que recupere su energía"
                next == null -> "¡Seri es Legendario! Próxima estrella en ${25 - (seriDays - 50) % 25} ${if (25 - (seriDays - 50) % 25 == 1) "día" else "días"}"
                else -> (next.fromDays - seriDays).let { n ->
                    "${if (n == 1) "Falta 1 día" else "Faltan $n días"} para ${if (next == com.example.serena.ui.components.SeriStage.BROTE) "que nazca" else next.label}"
                }
            }
            Text(
                line1,
                color = if (seriDead || seriMissed > 0) OrangeStreak else TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Text(line2, color = TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            if (!seriDead && seriMissed == 0) {
                // Barrita: cuánto llevas de esta etapa a la siguiente
                val from = seriStage.fromDays
                val to = next?.fromDays ?: (seriDays + 25 - (seriDays - 50) % 25)
                val start = if (next == null) to - 25 else from
                val frac = ((seriDays - start).toFloat() / (to - start)).coerceIn(0f, 1f)
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier.align(Alignment.CenterHorizontally).width(160.dp).height(5.dp)
                        .background(BgCard, RoundedCornerShape(3.dp))
                ) {
                    Box(
                        modifier = Modifier.fillMaxHeight().fillMaxWidth(frac)
                            .background(if (next == null) com.example.serena.ui.components.SeriDorado else BlueAccent, RoundedCornerShape(3.dp))
                    )
                }
            }
            if (showStage) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    dailySession?.steps?.mapNotNull { shortStep(it.type) }?.distinct()?.take(4)?.joinToString(" · ")?.ifBlank { null }?.let { "Hoy: $it" } ?: " ",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // El único botón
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
        Spacer(modifier = Modifier.height(20.dp))

        // Calentamiento y Misión de hoy: se quedan en Inicio porque se usan cada día
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BgCard, RoundedCornerShape(20.dp))
                .clickable { onOpenWarmup() }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Seri(SeriPose.RESPIRA, size = 52.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Text("Calentamiento · 3 min", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = TextSecondary)
        }
        Spacer(modifier = Modifier.height(12.dp))
        MissionCard(onOpen = onOpenMission)
        Spacer(modifier = Modifier.height(8.dp))
    }
}

/** Dialogo para escribir la direccion (IP) del computador donde corre el servidor. */
@Composable
fun ServerDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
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

/** Una palabra por paso de la sesión, para la línea bajo Seri. */
private fun shortStep(type: String): String? = when (type) {
    "RESPIRACION" -> "Respirar"
    "SILABAS_PROLONGADAS", "FRASES_CORTAS" -> "Hablar suave"
    "PALABRAS_DIFICILES" -> "Palabras"
    "LECTURA" -> "Leer"
    "HABLA_ESPONTANEA", "LLAMADA_SIMULADA" -> "Conversar"
    "PENSAMIENTO_TCC" -> "Pensar"
    else -> null
}

