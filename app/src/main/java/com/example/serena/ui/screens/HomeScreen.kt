package com.example.serena.ui.screens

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
    // Atajos: primero los que faltan hoy
    val others = (exercises.filter { !it.completed } + exercises.filter { it.completed }).take(4)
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            // Se puede deslizar hacia abajo: asi nada queda aplastado en pantallas pequenas
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Hola, ${user.firstName.trim().substringBefore(" ")}!", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Sigamos practicando hoy", color = TextSecondary, fontSize = 12.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .background(OrangeStreak, shape = RoundedCornerShape(16.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    // Texto oscuro: se lee bien sobre el dorado y sobre el coral del modo claro
                    Text("$streakDays dias", color = Color(0xFF1A1A1A), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.width(10.dp))
                // Tu foto: abre el Perfil
                UserAvatar(user = user, size = 40.dp, modifier = Modifier.clickable { onOpenProfile() })
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        DailySessionCard(
            session = dailySession,
            source = sessionSource,
            serverUrl = serverUrl,
            onStart = onStartDaily,
            onChangeServer = { showServerDialog = true }
        )
        Spacer(modifier = Modifier.height(14.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            others.chunked(2).forEach { pair ->
                Row(
                    // Las dos tarjetas de la fila miden lo mismo, segun la mas alta
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { exercise ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(BgCard, shape = RoundedCornerShape(12.dp))
                                .clickable { onStart(exercise) }
                                .padding(12.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .background(BgCardIcon, shape = RoundedCornerShape(9.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(iconForExercise(exercise.icon), contentDescription = null, tint = BlueAccent, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(exercise.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                            Spacer(modifier = Modifier.height(3.dp))
                            Text("${exercise.durationMinutes} min - ${exercise.difficulty.label}", color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BgCard, shape = RoundedCornerShape(18.dp))
                .border(1.dp, BlueAccent, shape = RoundedCornerShape(18.dp))
                .clickable { onOpenWarmup() }
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .background(BlueAccent, shape = RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("\uD83D\uDD25", fontSize = 14.sp)
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("Calentamiento rapido", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("3 min - 3 pasos", color = TextSecondary, fontSize = 10.sp)
            }
            Text("\u203A", color = BlueAccent, fontSize = 16.sp)
        }
    }
}

private fun iconForExercise(icon: String) = when (icon) {
    "air" -> Icons.Filled.Air
    "menu_book" -> Icons.Filled.MenuBook
    "mic" -> Icons.Filled.Mic
    "chat_bubble" -> Icons.Filled.Chat
    "graphic_eq" -> Icons.Filled.GraphicEq
    else -> Icons.Filled.Air
}

/** Tarjeta "Sesion de hoy": los pasos que mando el servidor y el boton para empezar. */
@Composable
private fun DailySessionCard(
    session: DailySession?,
    source: SessionSource?,
    serverUrl: String,
    onStart: () -> Unit,
    onChangeServer: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BgCard, shape = RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text("Sesion de hoy", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (session != null) Text("${session.totalMinutes} min", color = TextSecondary, fontSize = 12.sp)
        }
        Spacer(modifier = Modifier.height(8.dp))

        if (session == null) {
            Text("Buscando tu sesion...", color = TextSecondary, fontSize = 12.sp)
        } else {
            session.steps.forEachIndexed { index, step ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .border(1.5.dp, BgCardIcon, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${index + 1}", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(step.title, color = TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    // Nivel de 1 a 10 (respiracion y autoevaluacion no tienen nivel)
                    if (step.type != "RESPIRACION" && step.type != "AUTOEVALUACION") {
                        Text(
                            "Nv ${step.level}",
                            color = BlueAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                    Text("${step.minutes} min", color = TextSecondary, fontSize = 12.sp)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            SerenaPrimaryButton("Empezar sesion", modifier = Modifier.fillMaxWidth(), onClick = onStart)
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    serverUrl.isBlank() -> "Sin servidor configurado"
                    source == SessionSource.SERVER && session?.writtenBy == "claude" -> "Escrita por Claude para tu nivel"
                    source != null -> source.label
                    else -> serverUrl
                },
                color = TextSecondary,
                fontSize = 10.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (serverUrl.isBlank()) "Configurar" else "Cambiar",
                color = BlueAccent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onChangeServer() }.padding(4.dp)
            )
        }
    }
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
