package com.example.serena.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.ui.theme.*
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.Ink
import kotlinx.coroutines.delay

/**
 * Escribir con el dedo: dibujas la palabra y ML Kit (en el teléfono) la reconoce.
 * Solo la primera vez descarga el modelo de español (unos 20 MB); después funciona sin internet.
 */
@Composable
fun HandwritingPad(onUse: (String) -> Unit, onClose: () -> Unit) {
    // Cada trazo es una lista de puntos (x, y, tiempo)
    val strokes = remember { mutableStateListOf<List<Triple<Float, Float, Long>>>() }
    var current by remember { mutableStateOf<List<Triple<Float, Float, Long>>>(emptyList()) }
    var candidates by remember { mutableStateOf<List<String>>(emptyList()) }
    var status by remember { mutableStateOf("Preparando el reconocedor…") }
    var ready by remember { mutableStateOf(false) }

    val recognizer = remember {
        val id = DigitalInkRecognitionModelIdentifier.fromLanguageTag("es")
        val model = DigitalInkRecognitionModel.builder(id!!).build()
        model to DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model).build())
    }

    LaunchedEffect(Unit) {
        val manager = RemoteModelManager.getInstance()
        manager.isModelDownloaded(recognizer.first).addOnSuccessListener { has ->
            if (has) {
                ready = true; status = "Escribe la palabra con el dedo"
            } else {
                status = "Descargando el reconocedor (solo la primera vez)…"
                manager.download(recognizer.first, DownloadConditions.Builder().build())
                    .addOnSuccessListener { ready = true; status = "Escribe la palabra con el dedo" }
                    .addOnFailureListener { status = "No se pudo descargar. Revisa tu internet e inténtalo de nuevo." }
            }
        }
    }

    // Reconoce un momento después de levantar el dedo
    val version = strokes.size
    LaunchedEffect(version, ready) {
        if (!ready || strokes.isEmpty()) return@LaunchedEffect
        delay(600)
        val ink = Ink.builder().apply {
            strokes.forEach { pts ->
                addStroke(Ink.Stroke.builder().apply {
                    pts.forEach { (x, y, t) -> addPoint(Ink.Point.create(x, y, t)) }
                }.build())
            }
        }.build()
        recognizer.second.recognize(ink)
            .addOnSuccessListener { r -> candidates = r.candidates.take(3).map { it.text } }
            .addOnFailureListener { status = "No pude leerlo, inténtalo otra vez" }
    }
    DisposableEffect(Unit) { onDispose { recognizer.second.close() } }

    Column(
        modifier = Modifier.fillMaxWidth().background(BgCard, shape = RoundedCornerShape(20.dp)).padding(14.dp)
    ) {
        Text(status, color = TextSecondary, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .background(BgPage, shape = RoundedCornerShape(16.dp))
        ) {
            val lineColor = BlueAccent
            Canvas(
                modifier = Modifier.fillMaxSize().pointerInput(ready) {
                    if (!ready) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val t0 = System.currentTimeMillis()
                        var pts = listOf(Triple(down.position.x, down.position.y, 0L))
                        current = pts
                        drag(down.id) { change ->
                            pts = pts + Triple(change.position.x, change.position.y, System.currentTimeMillis() - t0)
                            current = pts
                            change.consume()
                        }
                        strokes.add(pts)
                        current = emptyList()
                    }
                }
            ) {
                fun draw(pts: List<Triple<Float, Float, Long>>) {
                    if (pts.size < 2) return
                    val path = Path().apply {
                        moveTo(pts[0].first, pts[0].second)
                        pts.drop(1).forEach { lineTo(it.first, it.second) }
                    }
                    drawPath(path, lineColor, style = Stroke(width = 8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                strokes.forEach { draw(it) }
                draw(current)
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (candidates.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                candidates.forEach { c ->
                    Text(
                        c, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .background(BgCardIcon, shape = RoundedCornerShape(14.dp))
                            .clickable { onUse(c) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
            Text("Toca la que sea", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            Spacer(modifier = Modifier.height(6.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Borrar", color = BlueAccent, fontSize = 14.sp, modifier = Modifier.clickable { strokes.clear(); candidates = emptyList() })
            Text("Cerrar", color = TextSecondary, fontSize = 14.sp, modifier = Modifier.clickable { onClose() })
        }
    }
}
