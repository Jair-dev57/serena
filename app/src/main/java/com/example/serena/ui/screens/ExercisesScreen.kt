package com.example.serena.ui.screens

import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.AppDatabase
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.SeriConversando
import com.example.serena.ui.components.friendlyName
import com.example.serena.ui.components.seriPoseFor
import com.example.serena.data.ExerciseEntity
import com.example.serena.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun ExercisesScreen(
    exercises: List<ExerciseEntity>,
    onStart: (ExerciseEntity) -> Unit,
    onOpenSituations: () -> Unit = {},
    onOpenJournal: () -> Unit = {},
    onOpenWarmup: () -> Unit = {}
) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()

    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playingExerciseId by remember { mutableStateOf<Int?>(null) }

    fun playLatestRecording(exercise: ExerciseEntity) {
        scope.launch {
            val recording = db.recordingDao().getLatestForExercise(exercise.id)
            if (recording != null) {
                player?.release()
                player = MediaPlayer().apply {
                    setDataSource(recording.filePath)
                    prepare()
                    setOnCompletionListener { playingExerciseId = null }
                    start()
                }
                playingExerciseId = exercise.id
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            player?.release()
        }
    }

    // Diseño "Calma con Seri": una cuadrícula de bloques, cada uno con Seri y una palabra.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Text("Ejercicios", color = TextPrimary, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 8.dp))
        Text("Elige uno", color = TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 8.dp))
        Spacer(modifier = Modifier.height(10.dp))
        com.example.serena.ui.components.TrainingCounter(Modifier.padding(horizontal = 8.dp))
        Spacer(modifier = Modifier.height(14.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Respirar ya no es un ejercicio aparte: está dentro del Calentamiento y de la sesión del día
            items(exercises.filter { it.shortName != "Sosten" }, key = { it.id }) { exercise ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .background(BgCard, shape = RoundedCornerShape(26.dp))
                        .clickable { onStart(exercise) }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        if (exercise.shortName == "Charla") {
                            SeriConversando(size = 120.dp)
                        } else {
                            com.example.serena.ui.components.SeriPreview(exercise.shortName, size = 120.dp)
                        }
                        Text(friendlyName(exercise), color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        Text("${exercise.durationMinutes} min", color = TextSecondary, fontSize = 12.sp)
                    }
                    // Hecho hoy: un punto verde arriba a la izquierda
                    if (exercise.completed) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(12.dp)
                                .size(22.dp)
                                .background(BlueAccent, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = "Hecho", tint = BgPage, modifier = Modifier.size(14.dp))
                        }
                    }
                    // Escuchar tu último intento
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = "Escuchar ultimo intento",
                        tint = if (playingExerciseId == exercise.id) BlueAccent else TextSecondary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(36.dp)
                            .clickable { playLatestRecording(exercise) }
                            .padding(8.dp)
                    )
                }
            }
            // Debajo de los ejercicios: situaciones para ensayar y el diario
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Calentamiento y Misión de hoy vivían en Inicio: ahora están aquí para que Inicio quede limpio
                    LinkCard("Calentamiento", "3 min antes de hablar", onOpenWarmup)
                    DailyMission()
                    LinkCard("Situaciones", "Ensaya antes de vivirlo", onOpenSituations)
                    LinkCard("Mi diario", "Cómo te sientes y tus palabras difíciles", onOpenJournal)
                }
            }
        }
    }
}

@Composable
private fun LinkCard(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BgCard, shape = RoundedCornerShape(24.dp))
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = TextSecondary, fontSize = 13.sp)
        }
        Box(
            modifier = Modifier.size(34.dp).background(BgCardIcon, shape = CircleShape),
            contentAlignment = Alignment.Center
        ) { Text("›", color = BlueAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
    }
}

private fun exerciseIcon(icon: String) = when (icon) {
    "air" -> Icons.Filled.Air
    "menu_book" -> Icons.Filled.MenuBook
    "mic" -> Icons.Filled.Mic
    "chat_bubble" -> Icons.Filled.Chat
    "graphic_eq" -> Icons.Filled.GraphicEq
    else -> Icons.Filled.Air
}
