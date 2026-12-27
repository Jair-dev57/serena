package com.example.serena.ui.screens

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.serena.data.AppDatabase
import com.example.serena.data.ExerciseCatalog
import com.example.serena.data.PracticeSessionEntity
import com.example.serena.data.RecordingEntity
import com.example.serena.ui.components.NavRow
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.SeriPose
import com.example.serena.ui.theme.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val DAY_MS = 24L * 60 * 60 * 1000
/** Cada cuántos días toca la evaluación. */
private const val EVERY_DAYS = 28

private fun shortDate(millis: Long) =
    SimpleDateFormat("d MMM", Locale.forLanguageTag("es")).format(Date(millis))

/**
 * Fila de Progreso: la evaluación del mes (video leyendo el mismo texto + autoevaluación).
 * La primera vez abre la grabación; después abre tu evolución, con los videos y "Hacer la de este mes" cuando toca.
 */
@Composable
fun MonthlyEvaluationRow(sessions: List<PracticeSessionEntity>, onStart: () -> Unit) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    var monthlyId by remember { mutableStateOf<Int?>(null) }
    var videos by remember { mutableStateOf(listOf<RecordingEntity>()) }
    var showCompare by remember { mutableStateOf(false) }

    LaunchedEffect(sessions) {
        val id = db.exerciseDao().getAllExercises().firstOrNull { it.shortName == ExerciseCatalog.MONTHLY }?.id
        monthlyId = id
        videos = if (id == null) emptyList() else db.recordingDao().getAllForExercise(id)
    }

    val evaluations = sessions
        .filter { it.exerciseId == monthlyId && it.severity != null }
        .sortedBy { it.completedAt }
    val first = evaluations.firstOrNull()
    val latest = evaluations.lastOrNull()
    val daysSince = latest?.let { ((System.currentTimeMillis() - it.completedAt) / DAY_MS).toInt() }
    val due = daysSince == null || daysSince >= EVERY_DAYS

    val hasHistory = evaluations.isNotEmpty() || videos.isNotEmpty()
    NavRow(
        title = "Evaluación del mes",
        subtitle = run {
            val next = if (due || daysSince == null) "Te toca" else "Próxima en ${EVERY_DAYS - daysSince} días"
            when {
                first == null || latest == null -> "Lee el mismo texto y compárate"
                first == latest -> "Primera: ${shortDate(first.completedAt)} · $next"
                else -> "Tartamudez ${first.severity} → ${latest.severity} · $next"
            }
        },
        leading = { Seri(SeriPose.MICROFONO, size = 52.dp) },
        onClick = { if (hasHistory) showCompare = true else onStart() }
    )

    if (showCompare) {
        CompareDialog(
            evaluations = evaluations, videos = videos,
            onStart = if (due) ({ showCompare = false; onStart() }) else null,
            onDismiss = { showCompare = false }
        )
    }
}

/** Primera evaluación contra la última, con sus videos. */
@Composable
private fun CompareDialog(
    evaluations: List<PracticeSessionEntity>,
    videos: List<RecordingEntity>,
    onStart: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var playing by remember { mutableStateOf<String?>(null) }
    val firstVideo = videos.firstOrNull()
    val lastVideo = videos.lastOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgCard,
        title = { Text("Tu evolución", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                evaluations.forEach { e ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(shortDate(e.completedAt), color = TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text("Tartamudez ${e.severity}", color = BlueAccent, fontSize = 13.sp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Ansiedad ${e.anxiety ?: "-"}", color = OrangeStreak, fontSize = 13.sp)
                    }
                }
                // Lo medido en la voz de cada video de lectura (mismo texto: se puede comparar)
                val context = LocalContext.current
                val measured = remember { com.example.serena.data.voice.VoiceStore.all(context)
                    .filter { it.kind == com.example.serena.data.voice.VoiceStore.KIND_LECTURA && it.metrics.usable } }
                measured.forEach { e ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(shortDate(e.at), color = TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text("%.0f bloqueos/min".format(e.metrics.blocksPerMin), color = OrangeStreak, fontSize = 13.sp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("pausa %.1f s".format(e.metrics.longestPauseSec), color = BlueAccent, fontSize = 13.sp)
                    }
                }
                if (measured.size >= 2) {
                    val a = measured.first().metrics; val b = measured.last().metrics
                    val diff = a.blocksPerMin - b.blocksPerMin
                    Text(
                        when {
                            diff > 1f -> "Bajaste ${"%.0f".format(diff)} posibles bloqueos por minuto desde tu primera lectura."
                            diff < -1f -> "Subiste ${"%.0f".format(-diff)} posibles bloqueos por minuto. Puede ser un mal día: repite la lectura."
                            else -> "Estás parecido a tu primera lectura."
                        },
                        color = TextPrimary, fontSize = 13.sp
                    )
                }
                measured.lastOrNull()?.let { VoiceReportBlock(it.metrics, it.gestures, it.text, it.path) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (firstVideo != null) {
                        VideoChip("Video ${shortDate(firstVideo.createdAt)}", playing == firstVideo.filePath, Modifier.weight(1f)) {
                            playing = firstVideo.filePath
                        }
                    }
                    if (lastVideo != null && lastVideo != firstVideo) {
                        VideoChip("Video ${shortDate(lastVideo.createdAt)}", playing == lastVideo.filePath, Modifier.weight(1f)) {
                            playing = lastVideo.filePath
                        }
                    }
                }
                val path = playing
                if (path != null && File(path).exists()) {
                    key(path) {
                        AndroidView(
                            modifier = Modifier.fillMaxWidth().height(320.dp),
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setVideoURI(Uri.fromFile(File(path)))
                                    setOnPreparedListener { start() }
                                }
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (onStart != null) TextButton(onClick = onStart) { Text("Hacer la de este mes", color = BlueAccent, fontWeight = FontWeight.Bold) }
            else TextButton(onClick = onDismiss) { Text("Cerrar", color = BlueAccent) }
        },
        dismissButton = if (onStart != null) ({ TextButton(onClick = onDismiss) { Text("Cerrar", color = TextSecondary) } }) else null
    )
}

@Composable
private fun VideoChip(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .background(if (selected) BlueAccent else BgCardIcon, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) BgPage else TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
