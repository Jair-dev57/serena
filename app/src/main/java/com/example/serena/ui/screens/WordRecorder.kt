package com.example.serena.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.serena.audio.ChatRecorder
import com.example.serena.data.voice.LabelStore
import com.example.serena.ui.theme.*
import kotlinx.coroutines.delay
import java.io.File

private enum class WrState { LISTO, GRABANDO, ETIQUETAR }

/**
 * Sesión de grabación de tus palabras difíciles: dices cada palabra, y luego marcas cómo salió
 * (fluida, repetición o bloqueo). El audio y tu marca quedan guardados como ejemplos para entrenar.
 * No usa el reconocimiento de voz, así que no se pelea por el micrófono.
 */
@Composable
fun WordRecorderDialog(words: List<String>, mixed: Boolean = false, phrases: Boolean = false, quick: Boolean = false, onClose: () -> Unit) {
    val context = LocalContext.current
    var hasMic by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasMic = it }
    var index by remember { mutableStateOf(0) }
    var state by remember { mutableStateOf(WrState.LISTO) }
    var recorder by remember { mutableStateOf<ChatRecorder?>(null) }
    var seconds by remember { mutableStateOf(0) }
    var saved by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }

    fun stopRec() {
        recorder?.stop()
        state = if (recorder?.heardSomething == true) WrState.ETIQUETAR else WrState.LISTO
        if (recorder?.heardSomething != true) error = "No se oyó nada. Habla más cerca del micrófono e inténtalo otra vez."
    }
    DisposableEffect(Unit) { onDispose { recorder?.delete() } }
    LaunchedEffect(state) {
        if (state != WrState.GRABANDO) return@LaunchedEffect
        seconds = 0
        val max = if (phrases || quick) 10 else 6
        while (state == WrState.GRABANDO && seconds < max) { delay(1000); seconds++ }
        if (state == WrState.GRABANDO) stopRec()
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Column(
            Modifier.fillMaxSize().background(BgPage).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (index < words.size) "${index + 1} de ${words.size}" else "", color = TextSecondary, fontSize = 13.sp)
                Text("Cerrar ✕", color = TextSecondary, fontSize = 14.sp, modifier = Modifier.clickable { onClose() })
            }
            Spacer(Modifier.weight(1f))
            if (!hasMic) {
                Text("Necesito el micrófono para grabar tus palabras.", color = TextPrimary, fontSize = 16.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                WrButton("Dar permiso", BlueAccent) { permission.launch(Manifest.permission.RECORD_AUDIO) }
            } else if (index >= words.size) {
                Text("Listo", color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Guardé $saved palabras con tu voz.", color = TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(20.dp))
                WrButton("Terminar", BlueAccent) { onClose() }
            } else {
                val word = words[index]
                Text(if (quick) "Lectura rápida: la frase aparece al tocar Grabar" else if (phrases) "Di la frase como la dirías de verdad" else if (mixed) "Di las tres seguidas, rápido, como en una frase" else "Di la palabra", color = TextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                // En lectura rápida la frase se esconde hasta que empieza a grabar: así no la preparas
                val hidden = quick && state == WrState.LISTO
                Text(if (hidden) "• • •" else word, color = TextPrimary, fontSize = if (phrases || quick) 26.sp else if (mixed) 30.sp else 40.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Text(
                    if (quick) "Léela en voz alta apenas aparezca, rápido y sin usar técnicas. No finjas: si sale fluida, márcala fluida. Si te trabas, no la corrijas."
                    else "Dila de forma natural, como si hablaras con alguien. Si te trabas, no la corrijas.",
                    color = TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
                error?.let { Spacer(Modifier.height(8.dp)); Text(it, color = OrangeStreak, fontSize = 13.sp, textAlign = TextAlign.Center) }
                Spacer(Modifier.height(28.dp))
                when (state) {
                    WrState.LISTO -> WrButton("Grabar", Color(0xFFD64545), Icons.Filled.Mic) {
                        error = null
                        val r = ChatRecorder(context)
                        if (r.start()) { recorder = r; state = WrState.GRABANDO } else error = "No pude abrir el micrófono."
                    }
                    WrState.GRABANDO -> {
                        Text("Grabando… ${seconds}s", color = Color(0xFFD64545), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        WrButton("Listo", BlueAccent, Icons.Filled.Stop) { stopRec() }
                    }
                    WrState.ETIQUETAR -> {
                        Text("¿Cómo salió?", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        fun save(kind: String) {
                            val r = recorder
                            if (r != null) {
                                val out = File(context.filesDir, "entrenamiento/${kind}_${System.currentTimeMillis()}.wav")
                                out.parentFile?.mkdirs()
                                runCatching { r.file.copyTo(out, overwrite = true) }
                                LabelStore.saveSample(context, out.path, word, kind)
                                r.delete(); saved++
                            }
                            recorder = null; index++; state = WrState.LISTO
                        }
                        WrButton("Salió fluida", Color(0xFF3E8E6B)) { save("FLUIDO") }
                        Spacer(Modifier.height(10.dp))
                        WrButton("Repetí un sonido", Color(0xFFB8862F)) { save("REPETICION") }
                        Spacer(Modifier.height(10.dp))
                        WrButton("Me bloqueé", Color(0xFFB04A3A)) { save("BLOQUEO") }
                        Spacer(Modifier.height(14.dp))
                        Text("Volver a grabar", color = BlueAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { recorder?.delete(); recorder = null; state = WrState.LISTO }.padding(8.dp))
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (index < words.size && hasMic) {
                Text("Saltar palabra", color = TextSecondary, fontSize = 13.sp,
                    modifier = Modifier.clickable { recorder?.delete(); recorder = null; state = WrState.LISTO; index++ }.padding(8.dp))
            }
        }
    }
}

@Composable
private fun WrButton(text: String, color: Color, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().background(color, RoundedCornerShape(18.dp)).clickable { onClick() }.padding(vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            Text(text, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}
