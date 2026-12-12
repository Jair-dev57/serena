package com.example.serena.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.audio.SeriVoice
import com.example.serena.ui.theme.BgCard
import com.example.serena.ui.theme.BlueAccent
import com.example.serena.ui.theme.TextPrimary

/**
 * Cuando Seri no puede hablar (sin servidor, sin internet o sin cuota de ElevenLabs), lo que iba a
 * decir sale aquí escrito, abajo en la pantalla, como un subtítulo. Va una sola vez encima de toda la app
 * (en MainActivity) y no tapa los toques.
 */
@Composable
fun SeriCaption() {
    val text = SeriVoice.caption
    // se recuerda el último texto para que no desaparezca de golpe mientras se desvanece
    var last by remember { mutableStateOf("") }
    if (text != null) last = text
    Box(modifier = Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(visible = text != null, enter = fadeIn(), exit = fadeOut()) {
            Text(
                "Seri: $last",
                color = TextPrimary,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 90.dp)
                    .background(BgCard, RoundedCornerShape(14.dp))
                    .border(1.dp, BlueAccent, RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }
}
