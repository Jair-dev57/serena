package com.example.serena.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.serena.audio.SeriVoice
import com.example.serena.data.AppDatabase
import com.example.serena.data.BlockEntryEntity
import com.example.serena.data.BlockIntensity
import com.example.serena.data.Missions
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.SeriMotion
import com.example.serena.ui.components.SeriPose
import com.example.serena.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

private val Gold = Color(0xFFE9C46A)

/** Color de un número de 0 a 10: dorado (bajo) a menta (alto). */
private fun scaleColor(v: Int) = lerp(Gold, Color(0xFF7FD1AE), v / 10f)

/** La misión con las palabras difíciles subrayadas en dorado. */
private fun missionText(text: String, words: List<String>) = buildAnnotatedString {
    val marks = words.filter { it.isNotBlank() }
    var i = 0
    while (i < text.length) {
        val hit = marks.firstNotNullOfOrNull { w ->
            if (text.regionMatches(i, w, 0, w.length, ignoreCase = true) &&
                (i == 0 || !text[i - 1].isLetter()) && (i + w.length >= text.length || !text[i + w.length].isLetter())) w else null
        }
        if (hit != null) {
            withStyle(SpanStyle(color = Gold, textDecoration = TextDecoration.Underline)) { append(text.substring(i, i + hit.length)) }
            i += hit.length
        } else {
            append(text[i]); i++
        }
    }
}

@Composable
private fun LevelDots(level: Int, showName: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(Missions.LEVELS.size) { i ->
            Box(Modifier.padding(end = 4.dp).size(7.dp).background(if (i <= level) Gold else BgCardIcon, CircleShape))
        }
        if (showName) {
            Spacer(Modifier.width(2.dp))
            Text(Missions.LEVELS[level], color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun PillButton(text: String, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(if (primary) Modifier.background(if (enabled) BlueAccent else BgCardIcon, RoundedCornerShape(26.dp))
                  else Modifier.border(1.dp, BgCardIcon, RoundedCornerShape(26.dp)))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (primary) BgPage else if (enabled) TextPrimary else TextSecondary,
            fontSize = if (primary) 17.sp else 15.sp, fontWeight = if (primary) FontWeight.ExtraBold else FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

// ---------------------------------------------------------------------------------------------
// Tarjeta en Inicio
// ---------------------------------------------------------------------------------------------

/** Misión de hoy en Inicio: elegida para ti, con nivel, Cambiar (3 al día) y Hoy no puedo. */
@Composable
fun MissionCard(onOpen: () -> Unit) {
    val context = LocalContext.current
    var mission by remember { mutableStateOf(Missions.current(context)) }
    val status = remember { Missions.status(context) }
    LaunchedEffect(Unit) { if (mission == null) mission = Missions.todayMission(context) }
    // Una sola fila, igual que Calentamiento: lo demás está adentro
    Row(
        modifier = Modifier.fillMaxWidth().background(BgCard, RoundedCornerShape(20.dp)).clickable { onOpen() }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Seri(SeriPose.HOLA, size = 52.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Misión de hoy", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                when (status) { "hecha" -> "Hecha ✓"; "descanso" -> "Hoy descansas"; else -> mission?.text ?: "…" },
                color = if (status == "hecha") BlueAccent else TextSecondary, fontSize = 13.sp,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = TextSecondary)
    }
}

/** Dentro de la misión: la misión grande, Empezar, cambiar y Hoy no puedo. */
@Composable
private fun MissionIntro(onStart: () -> Unit, onOpenPlant: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mission by remember { mutableStateOf(Missions.current(context)) }
    var status by remember { mutableStateOf(Missions.status(context)) }
    var changes by remember { mutableStateOf(Missions.changesLeft(context)) }
    var level by remember { mutableStateOf(Missions.todayLevel(context)) }
    var flipping by remember { mutableStateOf(false) }
    var cantToday by remember { mutableStateOf(false) }
    val leaves = remember { Missions.leaves(context) }

    LaunchedEffect(Unit) {
        if (mission == null) mission = Missions.todayMission(context)
        level = Missions.todayLevel(context)
    }
    val alpha by animateFloatAsState(if (flipping) 0f else 1f, tween(250), label = "cambio")

    Column(modifier = Modifier.fillMaxSize()) {
        Seri(SeriPose.HOLA, size = 130.dp, motion = SeriMotion(waving = true), modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(16.dp))
        if (cantToday) {
            // Hoy no puedo: sin culpa
            Text("Está bien.", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Text("Tu fueguito no se apaga.", color = TextSecondary, fontSize = 14.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            PillButton("Dame una más fácil", Modifier.fillMaxWidth()) {
                cantToday = false; flipping = true
                scope.launch { mission = Missions.change(context, easier = true); level = Missions.todayLevel(context); status = Missions.status(context); flipping = false }
            }
            Spacer(Modifier.height(8.dp))
            PillButton("Hoy descanso", Modifier.fillMaxWidth()) { Missions.rest(context); status = Missions.status(context); cantToday = false }
            Spacer(Modifier.height(8.dp))
            PillButton("Volver", Modifier.fillMaxWidth()) { cantToday = false }
            return@Column
        }
        // Arriba: título, nivel en puntitos y la planta de Seri (hojas)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Misión de hoy", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            if (status != "descanso") Box(Modifier.clickable { onOpenPlant() }.padding(4.dp)) { LevelDots(level, showName = false) }
            Spacer(Modifier.width(10.dp))
            Row(
                Modifier.clickable { onOpenPlant() }.padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Eco, contentDescription = "La planta de Seri", tint = BlueAccent, modifier = Modifier.size(16.dp))
                Text(" $leaves", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (status == "descanso") {
            Text("Hoy descansas. Mañana sigue.", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            PillButton("Volver a mi misión", Modifier.fillMaxWidth()) { Missions.unrest(context); status = Missions.status(context) }
            return@Column
        }
        val m = mission
        Box(Modifier.graphicsAlpha(alpha)) {
            if (m != null) Text(missionText(m.text, m.words), color = TextPrimary, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 30.sp)
            else Text("Seri está eligiendo tu misión…", color = TextSecondary, fontSize = 16.sp)
        }
        Spacer(Modifier.weight(1f))
        if (status == "hecha") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Hecha hoy ✓", color = BlueAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                PillButton("Ver la planta", primary = true) { onOpenPlant() }
            }
        } else {
            // Una sola fila: Empezar, cambiar (icono) y "Hoy no"
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Empezar", Modifier.weight(1f), primary = true, enabled = m != null) { onStart() }
                Box(
                    Modifier.size(48.dp).border(1.dp, BgCardIcon, CircleShape)
                        .clickable(enabled = changes > 0 && !flipping && m != null) {
                            flipping = true
                            scope.launch {
                                delay(250)
                                Missions.change(context)?.let { mission = it }
                                changes = Missions.changesLeft(context)
                                flipping = false
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Cambiar misión ($changes)", tint = if (changes > 0) TextPrimary else BgCardIcon, modifier = Modifier.size(22.dp))
                }
                Text("Hoy no", color = TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { cantToday = true }.padding(horizontal = 6.dp, vertical = 14.dp))
            }
        }
    }
}

private fun Modifier.graphicsAlpha(a: Float) = this.alpha(a)

// ---------------------------------------------------------------------------------------------
// La misión paso a paso
// ---------------------------------------------------------------------------------------------

private enum class MStep { INTRO, ANTES, MISION, CUENTA, DESPUES, LISTO }

@Composable
fun MissionFlowScreen(onClose: () -> Unit, onOpenPlant: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mission by remember { mutableStateOf(Missions.current(context)) }
    var level by remember { mutableStateOf(Missions.todayLevel(context)) }
    var step by remember { mutableStateOf(MStep.INTRO) }
    var before by remember { mutableStateOf(5) }
    var after by remember { mutableStateOf(6) }
    var stuck by remember { mutableStateOf("") }
    var told by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Missions.Result?>(null) }

    BackHandler {
        when (step) {
            MStep.INTRO, MStep.LISTO -> onClose()
            MStep.ANTES -> step = MStep.INTRO
            MStep.MISION -> step = MStep.ANTES
            MStep.CUENTA -> step = MStep.MISION
            MStep.DESPUES -> step = MStep.CUENTA
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(BgPage).systemBarsPadding().padding(horizontal = 22.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("✕", color = TextSecondary, fontSize = 20.sp, modifier = Modifier.clickable { onClose() }.padding(10.dp))
            Text(
                when (step) { MStep.INTRO -> ""; MStep.ANTES -> "Antes"; MStep.MISION -> Missions.THEMES[level]; MStep.CUENTA -> "Cuéntale a Seri"; MStep.DESPUES -> "Después"; MStep.LISTO -> "Listo" },
                color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center
            )
            Spacer(Modifier.width(40.dp))
        }
        val cur = mission
        if (step == MStep.INTRO) MissionIntro(
            onStart = { mission = Missions.current(context); level = Missions.todayLevel(context); step = MStep.ANTES },
            onOpenPlant = onOpenPlant
        ) else if (cur != null) when (step) {
            MStep.INTRO -> {}
            MStep.ANTES -> ScaleStep("¿Cómo te sientes?", before, "Muy nervioso", "Tranquilo", "Voy", { before = it }) { step = MStep.MISION }
            MStep.MISION -> MissionStep(cur, level) { step = MStep.CUENTA }
            MStep.CUENTA -> TellSeriStep(cur.text, onDone = { t -> told = t; step = MStep.DESPUES })
            MStep.DESPUES -> ScaleStep("¿Cómo te fue?", after, "Mal", "Muy bien", "Guardar", { after = it }, stuck = stuck, onStuck = { stuck = it }) {
                result = Missions.complete(context, before, after, stuck, told)
                // También queda en las notas del diario (y en Progreso: "misiones de la vida real")
                scope.launch(Dispatchers.IO) {
                    AppDatabase.getInstance(context).blockEntryDao().insert(
                        BlockEntryEntity(
                            word = "", situation = "Misión: ${cur.text}",
                            intensity = when { after >= 7 -> BlockIntensity.LEVE; after >= 4 -> BlockIntensity.MEDIO; else -> BlockIntensity.FUERTE },
                            createdAt = System.currentTimeMillis(),
                            note = "Antes $before · me fue $after" + (if (stuck.isNotBlank()) " · $stuck" else "")
                        )
                    )
                }
                step = MStep.LISTO
            }
            MStep.LISTO -> DoneStep(cur.text, before, after, told, result, onOpenPlant, onClose)
        }
    }
}

@Composable
private fun ScaleStep(
    title: String, value: Int, low: String, high: String, button: String, onValue: (Int) -> Unit,
    stuck: String? = null, onStuck: (String) -> Unit = {}, onNext: () -> Unit
) {
    val tr = rememberInfiniteTransition(label = "escala")
    val t by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(8.dp))
        // Seri cambia de cara contigo: tenso si estás muy nervioso, feliz si estás tranquilo
        Seri(
            SeriPose.QUIETO, size = 140.dp,
            motion = SeriMotion(
                tense = if (value <= 3) (4 - value) / 4f else 0f,
                happy = value >= 8,
                lift = if (value <= 2) 0.04f * abs(sin(t * 2f * PI.toFloat() * 7f)) else 0f,
                squash = if (value <= 3) 0.05f else 0f
            )
        )
        Text(title, color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text("$value", color = scaleColor(value), fontSize = 54.sp, fontWeight = FontWeight.ExtraBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (i in 0..10) {
                Box(
                    Modifier.weight(1f).height(46.dp)
                        .background(if (i == value) scaleColor(i) else BgCard, RoundedCornerShape(10.dp))
                        .clickable { onValue(i) },
                    contentAlignment = Alignment.Center
                ) { Text("$i", color = if (i == value) BgPage else TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(low, color = TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(high, color = TextSecondary, fontSize = 13.sp)
        }
        if (stuck != null) {
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Fluido", "Un poco", "Me trabé").forEach { c ->
                    val on = stuck == c
                    Text(c, color = if (on) BlueAccent else TextPrimary, fontSize = 14.sp,
                        modifier = Modifier.border(1.dp, if (on) BlueAccent else BgCardIcon, RoundedCornerShape(20.dp))
                            .clickable { onStuck(if (on) "" else c) }.padding(horizontal = 14.dp, vertical = 10.dp))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        PillButton(button, Modifier.fillMaxWidth(), primary = true) { onNext() }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun MissionStep(mission: Missions.Mission, level: Int, onNext: () -> Unit) {
    val voice = rememberSeriVoice()
    // La misión ya está escrita: con voz solo si está encendido en Configuración
    LaunchedEffect(Unit) { voice.speakInstruction(mission.text, showText = false) }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(8.dp))
        Seri(SeriPose.HOLA, size = 140.dp, speech = voice, motion = SeriMotion(waving = true, happy = !voice.speaking))
        Column(Modifier.fillMaxWidth().background(Color(0xFF17140B), RoundedCornerShape(20.dp)).border(1.5.dp, Color(0xFF4A3F1F), RoundedCornerShape(20.dp)).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tu misión", color = Gold, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                LevelDots(level)
            }
            Spacer(Modifier.height(6.dp))
            Text(missionText(mission.text, mission.words), color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 26.sp)
        }
        mission.words.firstOrNull()?.let { w ->
            Spacer(Modifier.height(12.dp))
            Text(buildAnnotatedString {
                append("Respira. Empieza suave en ")
                withStyle(SpanStyle(color = Gold, textDecoration = TextDecoration.Underline)) { append(w) }
                append(".")
            }, color = Color(0xFFCFE9DC), fontSize = 15.sp, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.weight(1f))
        PillButton("Ya lo hice", Modifier.fillMaxWidth(), primary = true) { voice.stop(); onNext() }
        Spacer(Modifier.height(8.dp))
        PillButton("Lo intenté", Modifier.fillMaxWidth()) { voice.stop(); onNext() }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun rememberSeriVoice(): SeriVoice {
    val context = LocalContext.current
    val voice = remember { SeriVoice(context, "Misión de hoy") }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }
    return voice
}

/**
 * Cuéntale a Seri: 20 segundos de tu voz contando cómo te fue. Es la prueba de que hiciste la misión
 * (la app comprueba que hablaste) y Claude te hace una pregunta sobre lo que contaste. No graba a nadie más.
 */
@Composable
private fun TellSeriStep(missionText: String, onDone: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val voice = rememberSeriVoice()
    var hasMic by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasMic = it }

    // fase: 0 listo para grabar, 1 grabando, 2 Seri pregunta, 3 respondiendo, 4 no se escuchó
    var phase by remember { mutableStateOf(0) }
    var seconds by remember { mutableStateOf(0) }
    var level by remember { mutableStateOf(0f) }
    var heard by remember { mutableStateOf("") }
    var question by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    val limit = if (phase == 3) 15 else 20

    val recognizer = remember { if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null }
    val intent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-CO")
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4000L)
        }
    }
    DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { level = level * 0.6f + ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) * 0.4f }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) heard = (heard + " " + text).trim()
                listening = false
            }
            override fun onError(error: Int) { listening = false }
        })
        onDispose { recognizer?.destroy() }
    }

    fun words() = heard.split(" ").count { it.isNotBlank() }

    // Mientras graba: cuenta los segundos y vuelve a escuchar si Android corta por una pausa
    LaunchedEffect(phase) {
        if (phase != 1 && phase != 3) return@LaunchedEffect
        seconds = 0
        while (seconds < limit) {
            if (!listening && recognizer != null) { listening = true; runCatching { recognizer.startListening(intent) }.onFailure { listening = false } }
            delay(1000); seconds++
        }
        runCatching { recognizer?.stopListening() }
        delay(700)
        if (phase == 1) {
            if (recognizer != null && words() < 4) { phase = 4; return@LaunchedEffect }
            question = Missions.question(context, missionText, heard)
            phase = 2
            voice.speak(question)
        } else {
            onDone(true)
        }
    }

    val tr = rememberInfiniteTransition(label = "cuenta")
    val t by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val rec = phase == 1 || phase == 3

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(8.dp))
        Seri(
            SeriPose.QUIETO, size = 140.dp, speech = voice,
            motion = SeriMotion(
                happy = phase == 2 && !voice.speaking,
                gazeX = if (rec) -0.6f else 0f,
                lean = if (rec) 3f * sin(t * 2f * PI.toFloat()) else 0f
            )
        )
        when (phase) {
            2 -> {
                Text("✓ Seri te escuchó", color = BlueAccent, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(10.dp))
                Column(Modifier.fillMaxWidth().background(BgCard, RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)).border(1.dp, Color(0xFF2C5A48), RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)).padding(14.dp)) {
                    Text("Seri pregunta", color = BlueAccent, fontSize = 12.sp)
                    Text(question, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Responder", Modifier.weight(1f)) { voice.stop(); heard = ""; phase = 3 }
                    PillButton("Seguir", Modifier.weight(1f)) { voice.stop(); onDone(true) }
                }
            }
            4 -> {
                Text("No te escuché bien", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text("¿Lo intentas otra vez? Habla cerca del celular.", color = TextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                PillButton("Intentar otra vez", Modifier.fillMaxWidth(), primary = true) { heard = ""; phase = 1 }
            }
            else -> {
                Text(if (phase == 3) "Responde a Seri" else "¿Cómo te fue?", color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Text(if (phase == 3) "Hasta 15 segundos." else "Cuéntaselo en 20 segundos.", color = TextSecondary, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                // Ondas: se llenan con el tiempo y se mueven con tu voz
                Row(Modifier.height(46.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    val filled = if (rec) (seconds * 30 / limit) else 0
                    for (i in 0 until 30) {
                        val on = i < filled
                        Box(Modifier.width(4.dp).height(if (on) (8 + 30 * abs(sin(i * 1.7f + i * i * 0.3f)) * (0.5f + level)).coerceAtMost(44f).dp else 6.dp)
                            .background(if (on) BlueAccent else BgCardIcon, RoundedCornerShape(3.dp)))
                    }
                }
                Text(if (rec) "$seconds / $limit s" else "0 / $limit s", color = TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                val pulse = if (rec) 1f + 0.08f * sin(t * 2f * PI.toFloat()) else 1f
                Box(
                    Modifier.size((72 * pulse).dp).background(BlueAccent, CircleShape)
                        .clickable(enabled = !rec) {
                            if (!hasMic) permission.launch(Manifest.permission.RECORD_AUDIO) else { heard = ""; phase = 1 }
                        },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Filled.Mic, contentDescription = "Grabar", tint = BgPage, modifier = Modifier.size(32.dp)) }
                if (rec && seconds >= 8) {
                    Spacer(Modifier.height(8.dp))
                    Text("Ya terminé", color = BlueAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { seconds = limit }.padding(8.dp))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text("Solo tu voz. No grabas a nadie más.", color = TextSecondary, fontSize = 13.sp)
        if (phase != 2 && !rec) {
            Spacer(Modifier.height(8.dp))
            PillButton("Ahora no", Modifier.fillMaxWidth()) { voice.stop(); onDone(false) }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun DoneStep(missionText: String, before: Int, after: Int, told: Boolean, result: Missions.Result?, onOpenPlant: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var writing by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<String?>(null) }
    var phrase by remember { mutableStateOf("Hoy: ${missionText.trimEnd('.')}. Lo hice.") }
    val tr = rememberInfiniteTransition(label = "listo")
    val t by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(900)) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Seri(SeriPose.QUIETO, size = 130.dp, motion = SeriMotion(happy = true, lift = 0.25f * abs(sin(t * PI.toFloat()))))
        Text(
            when { after > before -> "Te fue mejor de lo que sentías."; after == before -> "Te fue como esperabas. Lo hiciste."; else -> "Fue difícil, y aun así lo hiciste." },
            color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text("+1 hoja nueva en la planta de Seri", color = Gold, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(12.dp))
        listOf("Antes" to before, "Te fue" to after).forEach { (label, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, color = TextSecondary, fontSize = 14.sp, modifier = Modifier.width(70.dp))
                Box(Modifier.weight(1f).height(12.dp).background(BgCard, RoundedCornerShape(8.dp))) {
                    Box(Modifier.fillMaxWidth(v / 10f * grow.value).fillMaxHeight().background(scaleColor(v), RoundedCornerShape(8.dp)))
                }
                Text("$v", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(30.dp), textAlign = TextAlign.End)
            }
        }
        Spacer(Modifier.height(10.dp))
        val r = result
        when {
            r != null && r.leveledUp -> Text("Subes a ${Missions.LEVELS[r.newLevel]}: ${Missions.THEMES[r.newLevel]}", color = Gold, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            r != null && r.newLevel < Missions.MAX_LEVEL -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    repeat(Missions.TO_LEVEL_UP) { i -> Box(Modifier.padding(end = 6.dp).size(10.dp).background(if (i < r.progress) Gold else BgCardIcon, CircleShape)) }
                    Text("${r.progress} de ${Missions.TO_LEVEL_UP} para ${Missions.LEVELS[r.newLevel + 1]}", color = TextSecondary, fontSize = 14.sp)
                }
                if (!told) Text("Para subir, cuéntale a Seri cómo te fue.", color = TextSecondary, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        // Frasco de valentía
        when {
            saved != null -> Text("En tu frasco: \"$saved\"", color = Color(0xFFF3DC9E), fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().background(Color(0xFF17140B), RoundedCornerShape(14.dp)).padding(12.dp))
            writing -> {
                OutlinedTextField(value = phrase, onValueChange = { phrase = it.take(160) }, modifier = Modifier.fillMaxWidth(), label = { Text("Tu frase de valentía") })
                Spacer(Modifier.height(6.dp))
                PillButton("Guardar en el frasco", Modifier.fillMaxWidth()) { Missions.addToJar(context, phrase); saved = phrase.trim(); writing = false }
            }
            else -> Text("+ Guardar una frase en el frasco", color = Color(0xFFF3DC9E), fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF4A3F1F), RoundedCornerShape(14.dp)).clickable { writing = true }.padding(14.dp))
        }
        Spacer(Modifier.height(18.dp))
        PillButton("Ver la planta de Seri", Modifier.fillMaxWidth(), primary = true) { onOpenPlant() }
        Spacer(Modifier.height(8.dp))
        PillButton("Listo", Modifier.fillMaxWidth()) { onClose() }
        Spacer(Modifier.height(10.dp))
    }
}

// ---------------------------------------------------------------------------------------------
// La planta de Seri, el frasco de valentía y los niveles
// ---------------------------------------------------------------------------------------------

@Composable
fun SeriPlantScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    BackHandler { onBack() }
    val leaves = remember { Missions.leaves(context) }
    var level by remember { mutableStateOf(Missions.level(context)) }
    val progress = remember { Missions.progress(context) }
    val jar = remember { Missions.jar(context) }
    var jarOpen by remember { mutableStateOf(false) }

    // Animación de regar: sola después de cumplir una misión, o con "Ver regar otra vez"
    val anim = remember { Animatable(if (Missions.takeWateringPending(context)) 0f else 7f) }
    var replay by remember { mutableStateOf(0) }
    LaunchedEffect(replay) {
        if (replay > 0 || anim.value < 7f) { anim.snapTo(0f); anim.animateTo(7f, tween(7000, easing = LinearEasing)) }
    }
    val tr = rememberInfiniteTransition(label = "planta")
    val sway by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart), label = "sway")
    val T = anim.value
    fun seg(a: Float, b: Float) = ((T - a) / (b - a)).coerceIn(0f, 1f)
    val up = seg(0f, 0.6f) * (1f - seg(3f, 3.6f))
    val tilt = -38f * seg(0.7f, 1.2f) * (1f - seg(2.6f, 3f))
    val pouring = T in 1.2f..2.9f
    val happy = T in 3.6f..6.5f
    val growth = if (T >= 6.9f) 1f else seg(3f, 4.8f)
    val hop = if (happy) abs(sin((T - 3.6f) * 5f)) * (1f - seg(5f, 6f)) else 0f

    Column(
        Modifier.fillMaxSize().background(BgPage).systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("‹", color = TextSecondary, fontSize = 26.sp, modifier = Modifier.clickable { onBack() }.padding(horizontal = 10.dp))
            Text("La planta de Seri", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            Spacer(Modifier.width(40.dp))
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Box(Modifier.size(width = 150.dp, height = 132.dp)) {
                Seri(SeriPose.QUIETO, size = 150.dp, motion = SeriMotion(reach = up, happy = happy, gazeX = 0.8f, lift = 0.25f * hop))
                // Regadera en la mano de Seri y gotas que caen a la tierra
                Canvas(Modifier.matchParentSize()) {
                    val k = size.width / 160f
                    if (up > 0.02f) scale(k, pivot = Offset.Zero) {
                        rotate(tilt, pivot = Offset(136f, 74f)) {
                            val a = up
                            drawRoundRect(Color(0xFF4F9C7C).copy(alpha = a), topLeft = Offset(126f, 66f), size = Size(20f, 16f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f))
                            drawLine(Color(0xFF4F9C7C).copy(alpha = a), Offset(145f, 70f), Offset(160f, 61f), strokeWidth = 4f, cap = StrokeCap.Round)
                            drawCircle(Color(0xFF4F9C7C).copy(alpha = a), 3f, Offset(161f, 60.5f))
                            drawArc(Color(0xFF4F9C7C).copy(alpha = a), 180f, 180f, false, topLeft = Offset(129f, 59f), size = Size(14f, 14f), style = Stroke(2.5f))
                        }
                    }
                }
            }
            Box(Modifier.size(width = 100.dp, height = 190.dp).offset(x = (-26).dp)) {
                Canvas(Modifier.matchParentSize()) {
                    val k = size.height / 175f
                    scale(k, pivot = Offset.Zero) {
                        drawPlant(leaves, sway * 2f * PI.toFloat() * 6f, growth)
                        if (pouring) for (i in 0 until 5) {
                            val f = ((T * 1.6f + i / 5f) % 1f)
                            drawCircle(Color(0xFF8FD3F0).copy(alpha = 0.9f - 0.6f * f), 1.8f, Offset(4f + 30f * f, 92f + 56f * f * f))
                        }
                    }
                }
            }
        }
        Text(
            "$leaves ${if (leaves == 1) "hoja" else "hojas"}" + if (leaves < Missions.FLOWER_AT) " · ${Missions.FLOWER_AT - leaves} más y la planta florece" else " · la planta floreció",
            color = TextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center
        )
        if (leaves > 0) Text("↻ Ver regar otra vez", color = TextSecondary, fontSize = 13.sp,
            modifier = Modifier.clickable { replay++ }.padding(10.dp))
        if (leaves == 0) Text("Cumple tu primera misión y Seri riega la planta.", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(8.dp))

        // Frasco de valentía
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().background(BgCard, RoundedCornerShape(18.dp)).clickable { jarOpen = !jarOpen }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Canvas(Modifier.size(54.dp)) { drawJar(jar.size) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Frasco de valentía", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (jar.isEmpty()) "Guarda aquí lo que logras" else "${jar.size} ${if (jar.size == 1) "frase tuya" else "frases tuyas"} · toca para ${if (jarOpen) "cerrar" else "leer"}",
                    color = TextSecondary, fontSize = 13.sp
                )
            }
        }
        if (jarOpen) jar.forEach { p ->
            Spacer(Modifier.height(6.dp))
            Text(p, color = Color(0xFFF3DC9E), fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth().background(Color(0xFF17140B), RoundedCornerShape(12.dp)).border(1.dp, Color(0xFF3A321A), RoundedCornerShape(12.dp)).padding(10.dp))
        }

        // Lo que se abre al subir de nivel
        Spacer(Modifier.height(14.dp))
        Missions.UNLOCKS.forEach { (title, at) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).background(BgCard, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 9.dp)) {
                Text("Conversar: $title", color = TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(if (level >= at) "Abierto" else "En ${Missions.LEVELS[at]}", color = if (level >= at) BlueAccent else TextSecondary, fontSize = 13.sp)
            }
        }

        // Niveles
        Spacer(Modifier.height(16.dp))
        Text("Niveles", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        Missions.LEVELS.forEachIndexed { i, name ->
            Column(
                Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    .background(BgCard, RoundedCornerShape(16.dp))
                    .then(if (i == level) Modifier.border(1.dp, BlueAccent, RoundedCornerShape(16.dp)) else Modifier)
                    .clickable(enabled = i != level) { Missions.setLevel(context, i); level = Missions.level(context) }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row {
                    Text("$name · ${Missions.THEMES[i]}", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(if (i == level) "Aquí estás" else "Elegir", color = if (i == level) BlueAccent else TextSecondary, fontSize = 12.sp)
                }
                Text(Missions.LEVEL_DESC[i], color = TextSecondary, fontSize = 13.sp)
                if (i == level && level < Missions.MAX_LEVEL) Text("$progress de ${Missions.TO_LEVEL_UP} para subir", color = Gold, fontSize = 12.sp)
            }
        }
        Text("Subes con 3 misiones de 6 o más, contadas a Seri. O toca el nivel que quieras, hasta Difícil de una.", color = TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 8.dp))
        Spacer(Modifier.height(20.dp))
    }
}

/** La planta: tallo verde que sube con las hojas, hojas nuevas claras y chicas, viejas grandes y oscuras; flor con 15. */
private fun DrawScope.drawPlant(n: Int, t: Float, g: Float) {
    val m = (n - 1 + g).coerceAtLeast(0f)
    val h = min(128f, 34f + m * 6f)
    val sw = 1.8f * sin(t * 0.18f)
    fun px(k: Float) = 45f + 6f * sin(k * 2.2f) * (1f - k) + sw * k * k
    fun py(k: Float) = 158f - h * k
    val stem = Path().apply { moveTo(45f, 158f); var k = 0.1f; while (k <= 1.001f) { lineTo(px(k), py(k)); k += 0.1f } }
    drawPath(stem, Color(0xFF3E8E68), style = Stroke(width = 3f + min(2f, m * 0.15f), cap = StrokeCap.Round))
    for (i in 0 until n) {
        val k = (i + 0.8f) / (m + 0.6f)
        val x = px(k); val y = py(k)
        val side = if (i % 2 == 1) 1f else -1f
        val age = n - 1 - i
        val isNew = i == n - 1
        val sz = (11f + min(9f, age * 1.6f)) * (if (isNew) g else 1f)
        if (sz < 0.5f) continue
        val ang = side * (if (isNew) 30f + 42f * g else 72f - min(14f, age * 1.5f)) + 2.5f * sin(t * 0.25f + i)
        val col = if (isNew) lerp(Color(0xFFA8E6C8), Color(0xFF5FB88F), g) else lerp(Color(0xFF5FB88F), Color(0xFF2F7A57), min(1f, age / 10f))
        translate(x, y) {
            rotate(ang - 90f * side, pivot = Offset.Zero) {
                scale(side, 1f, pivot = Offset.Zero) {
                    val leaf = Path().apply {
                        moveTo(0f, 0f)
                        cubicTo(sz * 0.35f, -sz * 0.55f, sz * 1.05f, -sz * 0.6f, sz * 1.5f, -sz * 0.15f)
                        cubicTo(sz * 1.05f, sz * 0.3f, sz * 0.4f, sz * 0.3f, 0f, 0f)
                    }
                    drawPath(leaf, col)
                }
            }
        }
        if (isNew && g > 0f && g < 1f) drawCircle(Gold.copy(alpha = 0.7f * (1f - g)), 4f + 14f * g, Offset(x, y), style = Stroke(1.2f))
    }
    val tx = px(1f); val ty = py(1f)
    drawCircle(Color(0xFFA8E6C8), 2.4f, Offset(tx, ty))
    if (n >= Missions.FLOWER_AT) {
        for (r in 0 until 5) rotate(r * 72f + sw * 3f, pivot = Offset(tx, ty - 2f)) {
            drawOval(Color(0xFFF2A7A0), topLeft = Offset(tx - 4f, ty - 14f), size = Size(8f, 12f))
        }
        drawCircle(Gold, 3.5f, Offset(tx, ty - 2f))
    }
    // Maceta de barro
    drawPath(Path().apply { moveTo(24f, 150f); lineTo(66f, 150f); lineTo(61f, 172f); lineTo(29f, 172f); close() }, Color(0xFF9B6A4F))
    drawRoundRect(Color(0xFFB07C5E), topLeft = Offset(21f, 146f), size = Size(48f, 7f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f))
    drawOval(Color(0xFF3B2A20), topLeft = Offset(25f, 145.5f), size = Size(40f, 5f))
}

/** Frasco con papelitos dorados (uno por frase, hasta 6). */
private fun DrawScope.drawJar(count: Int) {
    val k = size.width / 54f
    scale(k, pivot = Offset.Zero) {
        drawRoundRect(Color(0xFF4F9C7C), topLeft = Offset(14f, 6f), size = Size(26f, 7f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f))
        val body = Path().apply {
            moveTo(12f, 14f); lineTo(42f, 14f); quadraticTo(46f, 18f, 46f, 26f); lineTo(46f, 44f)
            quadraticTo(46f, 50f, 40f, 50f); lineTo(14f, 50f); quadraticTo(8f, 50f, 8f, 44f); lineTo(8f, 26f); quadraticTo(8f, 18f, 12f, 14f); close()
        }
        drawPath(body, Color(0xFF7FD1AE).copy(alpha = 0.12f))
        drawPath(body, Color(0xFF7FD1AE), style = Stroke(2f))
        for (i in 0 until min(count, 6)) {
            val x = 14f + (i % 3) * 9f; val y = 40f - (i / 3) * 8f
            rotate(((i * 23) % 30 - 15).toFloat(), pivot = Offset(x + 4f, y + 3f)) {
                drawRoundRect(Gold, topLeft = Offset(x, y), size = Size(8f, 6f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f))
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Historial en Mi diario
// ---------------------------------------------------------------------------------------------

/** Misiones con su antes y después; los días de descanso sin marcas rojas. */
@Composable
fun MissionHistoryCard() {
    val context = LocalContext.current
    val history = remember { Missions.history(context) }
    if (history.isEmpty()) return
    val done = history.filterNot { it.rest }
    val better = done.count { it.after > it.before }
    Column(Modifier.fillMaxWidth().background(BgCard, RoundedCornerShape(20.dp)).padding(16.dp)) {
        Text("Mis misiones", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        if (done.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(buildAnnotatedString {
                append("Te fue mejor de lo que sentías en ")
                withStyle(SpanStyle(color = BlueAccent, fontWeight = FontWeight.ExtraBold)) { append("$better de ${done.size}") }
                append(".")
            }, color = TextPrimary, fontSize = 15.sp)
            // Barras: antes (dorado) y cómo te fue (menta), de la más vieja a la más nueva
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                history.take(7).reversed().forEach { e ->
                    Row(Modifier.weight(1f).fillMaxHeight(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (e.rest) Box(Modifier.weight(1f).height(4.dp).background(BgCardIcon, RoundedCornerShape(2.dp)))
                        else {
                            Box(Modifier.weight(1f).fillMaxHeight((e.before + 0.5f) / 10.5f).background(Gold, RoundedCornerShape(4.dp, 4.dp, 2.dp, 2.dp)))
                            Box(Modifier.weight(1f).fillMaxHeight((e.after + 0.5f) / 10.5f).background(BlueAccent, RoundedCornerShape(4.dp, 4.dp, 2.dp, 2.dp)))
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center) {
                Box(Modifier.size(9.dp).background(Gold, RoundedCornerShape(3.dp)).align(Alignment.CenterVertically))
                Text(" Antes   ", color = TextSecondary, fontSize = 12.sp)
                Box(Modifier.size(9.dp).background(BlueAccent, RoundedCornerShape(3.dp)).align(Alignment.CenterVertically))
                Text(" Te fue", color = TextSecondary, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        val fmt = remember { java.time.format.DateTimeFormatter.ofPattern("EEE d", java.util.Locale("es")) }
        history.take(30).forEach { e ->
            val date = runCatching { java.time.LocalDate.parse(e.date).let { if (it == java.time.LocalDate.now()) "Hoy" else it.format(fmt).replaceFirstChar { c -> c.uppercase() } } }.getOrDefault(e.date)
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).background(BgPage.copy(alpha = 0.35f), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (e.rest) "Descanso" else e.text, color = if (e.rest) TextSecondary else TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(date + (if (!e.rest) " · ${Missions.LEVELS[e.level.coerceIn(0, Missions.MAX_LEVEL)]}" else "") + (if (e.stuck.isNotBlank()) " · ${e.stuck}" else ""), color = TextSecondary, fontSize = 12.sp)
                }
                if (!e.rest) Text(buildAnnotatedString {
                    withStyle(SpanStyle(color = scaleColor(e.before))) { append("${e.before}") }
                    append(" → ")
                    withStyle(SpanStyle(color = scaleColor(e.after))) { append("${e.after}") }
                }, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
