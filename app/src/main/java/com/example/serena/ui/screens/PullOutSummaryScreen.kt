package com.example.serena.ui.screens

import androidx.activity.compose.BackHandler
import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.RecordingEntity
import com.example.serena.ui.theme.*

@Composable
fun PullOutSummaryScreen(
    words: List<String>,
    recordings: List<RecordingEntity?>,
    onDone: () -> Unit
) {
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    // Atras aqui cuenta como terminar, para no perder el ejercicio ya hecho
    BackHandler { onDone() }

    DisposableEffect(Unit) {
        onDispose { player?.release() }
    }

    fun play(path: String) {
        player?.release()
        player = MediaPlayer().apply {
            setDataSource(path)
            prepare()
            start()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .padding(20.dp)
    ) {
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            "SESION COMPLETA",
            color = BlueAccent,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            "${words.size} palabras practicadas",
            color = TextPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            "Toca cualquiera para reescuchar tu intento",
            color = TextSecondary,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(20.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            words.forEachIndexed { index, word ->
                val recording = recordings.getOrNull(index)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BgCard, shape = RoundedCornerShape(12.dp))
                        .clickable(enabled = recording != null) {
                            recording?.let { play(it.filePath) }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = if (recording != null) BlueAccent else BgCardIcon,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(word, color = TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    if (recording != null) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = GreenSuccess, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(BlueAccent, shape = RoundedCornerShape(14.dp))
                .clickable { onDone() }
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Terminar", color = BgPage, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}
