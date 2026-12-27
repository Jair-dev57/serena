package com.example.serena.ui.screens

import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.AppDatabase
import com.example.serena.ui.components.CardShape
import com.example.serena.ui.components.GroupCard
import com.example.serena.ui.components.GroupLine
import com.example.serena.ui.components.GroupTitle
import com.example.serena.ui.components.NavRow
import com.example.serena.ui.components.ScreenTitle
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
    onOpenMission: () -> Unit = {}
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
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        ScreenTitle("Entrenar", "Elige uno")
        Spacer(modifier = Modifier.height(14.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Los 7 ejercicios en el orden del catálogo y, al final, la Misión: 8 tarjetas iguales
            items(exercises, key = { it.id }) { exercise ->
                Box {
                    ExerciseCard(friendlyName(exercise), "${exercise.durationMinutes} min", onClick = { onStart(exercise) }) {
                        if (exercise.shortName == "Charla") {
                            SeriConversando(size = 112.dp)
                        } else {
                            com.example.serena.ui.components.SeriPreview(exercise.shortName, size = 112.dp)
                        }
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
            item(key = "mision") {
                ExerciseCard("Misión", "En la vida real", onClick = onOpenMission) {
                    com.example.serena.ui.components.Seri(com.example.serena.ui.components.SeriPose.HOLA, size = 112.dp)
                }
            }
            // Debajo de los ejercicios: situaciones para ensayar y el diario
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Column {
                    GroupTitle("Más")
                    GroupCard {
                        NavRow(Icons.Filled.Chat, "Situaciones", "Ensaya antes de vivirlo", onClick = onOpenSituations)
                        GroupLine()
                        NavRow(Icons.Filled.MenuBook, "Mi diario", "Cómo te sientes y tus palabras difíciles", onClick = onOpenJournal)
                    }
                }
            }
        }
    }
}

/** Una tarjeta de la cuadrícula: Seri haciendo el ejercicio, el nombre y cuánto dura. */
@Composable
private fun ExerciseCard(title: String, detail: String, onClick: () -> Unit, seri: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
            .clip(CardShape)
            .background(BgCard)
            .clickable { onClick() }
            .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.Bottom
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { seri() }
        Text(title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        Text(detail, color = TextSecondary, fontSize = 13.sp, maxLines = 1)
    }
}
