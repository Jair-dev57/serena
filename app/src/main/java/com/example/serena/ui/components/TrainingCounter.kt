package com.example.serena.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.voice.LabelStore
import com.example.serena.ui.theme.*

const val TRAINING_GOAL = 200

/** Cuántas grabaciones de tu voz llevas para entrenar el modelo (meta: 200). */
@Composable
fun TrainingCounter(modifier: Modifier = Modifier, plain: Boolean = false, refresh: Int = 0) {
    val context = LocalContext.current
    val n = remember(refresh) { LabelStore.audioCount(context) }
    Column(
        modifier.fillMaxWidth().then(if (plain) Modifier else Modifier.background(BgCard, RoundedCornerShape(16.dp)).padding(12.dp)),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("Grabaciones para entrenar: $n de $TRAINING_GOAL", color = TextPrimary, fontSize = 13.sp)
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(BgCardIcon)) {
            Box(Modifier.fillMaxWidth((n / TRAINING_GOAL.toFloat()).coerceIn(0f, 1f)).height(6.dp).background(BlueAccent))
        }
        if (!plain) Text("Se suman al grabar tus palabras y con los ejercicios de voz.", color = TextSecondary, fontSize = 11.sp)
    }
}
