package com.example.serena.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.core.content.ContextCompat
import com.example.serena.audio.SeriVoice
import com.example.serena.data.AppDatabase
import com.example.serena.data.ExerciseEntity
import com.example.serena.data.RecordingEntity
import com.example.serena.ui.theme.*
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.hapticConfirm
import com.example.serena.ui.components.SeriMotion
import com.example.serena.ui.components.SeriPose
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private data class PullPhase(val name: String, val seconds: Int, val instruction: String, val targetFill: Float, val color: Color)

private val slidePhases = listOf(
    PullPhase("Bloqueo", 2, "Alarga el primer sonido", 0.08f, AmberMedium),
    PullPhase("Desliza y termina", 4, "Desliza hasta el final de la palabra", 1f, BlueAccent)
)

// Cancelar: si te bloqueas, paras, sueltas la tension y repites la palabra mas suave
private val cancelPhases = listOf(
    PullPhase("Bloqueo", 2, "Finge un bloqueo al empezar", 0.08f, AmberMedium),
    PullPhase("Suelta", 3, "Haz una pausa y suelta la tensión", 0.3f, GreenSuccess),
    PullPhase("Repite suave", 3, "Dila otra vez, más suave", 1f, BlueAccent)
)

// Preparar: antes de hablar, respira y piensa el primer sonido
private val preparePhases = listOf(
    PullPhase("Prepara", 3, "Respira y piensa el primer sonido", 0.3f, AmberMedium),
    PullPhase("Dila", 3, "Dila con aire, suave", 1f, BlueAccent)
)

/** Una palabra por tecnica: deslizar, cancelar, preparar (el ejercicio dura poco, ~1 minuto). */
private fun phasesFor(wordIndex: Int): List<PullPhase> = when (wordIndex % 3) {
    0 -> slidePhases
    1 -> cancelPhases
    else -> preparePhases
}

private fun displayWord(technique: Int, phaseIndex: Int, word: String): String {
    if (technique != 0 || phaseIndex != 1) return word
    // Ch, Ll, Qu y Gu (gue, gui) son un solo sonido: no se parten
    val first = if (Regex("^(ch|ll|qu|gu(?=[eéií]))", RegexOption.IGNORE_CASE).containsMatchIn(word)) 2 else 1
    return word.take(first) + "~" + word.drop(first)
}

@Composable
fun PullOutScreen(
    exercise: ExerciseEntity,
    onFinish: (ExerciseEntity?) -> Unit
) {
    val context = LocalContext.current
    // Tus palabras difíciles primero (distintas cada vez); si aún no hay, las de siempre
    val pullOutWords = remember {
        com.example.serena.data.HardWords.next(context, 3, listOf("Colombia", "Computadora", "Teléfono"))
            .map { w -> w.replaceFirstChar { it.uppercase() } }
    }
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()

    var wordIndex by remember { mutableStateOf(0) }
    var phaseIndex by remember { mutableStateOf(0) }
    var secondsLeft by remember { mutableStateOf(slidePhases[0].seconds) }
    var paused by remember { mutableStateOf(false) }
    val fillAnim = remember { Animatable(0.08f) }

    var showSummary by remember { mutableStateOf(false) }
    val savedRecordings = remember { mutableStateListOf<RecordingEntity?>() }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var currentFile by remember { mutableStateOf<File?>(null) }
    var lastRecordingPath by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    fun startRecordingForWord() {
        if (!hasPermission) return
        try {
            val outputFile = File(context.filesDir, "serena_pullout_${System.currentTimeMillis()}.m4a")
            val newRecorder = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                // AAC a 44,1 kHz: se escucha claro tu voz (antes AMR a 8 kHz, calidad de telefono viejo)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(96000)
                setOutputFile(outputFile.absolutePath)
                prepare()
                start()
            }
            recorder = newRecorder
            currentFile = outputFile
        } catch (e: Exception) {
            recorder = null
            currentFile = null
        }
    }

    fun stopAndSaveRecording() {
        try {
            recorder?.stop()
            recorder?.release()
        } catch (e: Exception) {
        }
        recorder = null
        val savedFile = currentFile
        if (savedFile != null && savedFile.exists() && savedFile.length() > 0) {
            lastRecordingPath = savedFile.absolutePath
            val entity = RecordingEntity(
                exerciseId = exercise.id,
                filePath = savedFile.absolutePath,
                createdAt = System.currentTimeMillis()
            )
            savedRecordings.add(entity)
            scope.launch {
                db.recordingDao().insert(entity)
            }
        } else {
            savedRecordings.add(null)
        }
        currentFile = null
    }

    fun playLastRecording() {
        val path = lastRecordingPath ?: return
        player?.release()
        player = MediaPlayer().apply {
            setDataSource(path)
            prepare()
            setOnCompletionListener { isPlaying = false }
            start()
        }
        isPlaying = true
    }

    fun goToPhase(newWord: Int, newPhase: Int) {
        wordIndex = newWord
        phaseIndex = newPhase
        val ph = phasesFor(newWord)[newPhase]
        secondsLeft = ph.seconds
        scope.launch {
            fillAnim.animateTo(
                ph.targetFill,
                animationSpec = tween(durationMillis = ph.seconds * 1000)
            )
        }
    }

    fun advance(): Boolean {
        val nextPhase = phaseIndex + 1
        if (nextPhase < phasesFor(wordIndex).size) {
            goToPhase(wordIndex, nextPhase)
            return true
        }
        stopAndSaveRecording()
        val nextWord = wordIndex + 1
        if (nextWord < pullOutWords.size) {
            scope.launch { fillAnim.snapTo(phasesFor(nextWord)[0].targetFill) }
            goToPhase(nextWord, 0)
            startRecordingForWord()
            return true
        }
        showSummary = true
        return false
    }

    // Seri te guía en voz alta: dice la palabra y qué hacer en cada paso.
    // Mientras habla, el tiempo y la grabación esperan.
    val voice = remember { SeriVoice(context, "Soltar bloqueo") }
    var seriTalking by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }
    LaunchedEffect(wordIndex, phaseIndex) {
        val phase = phasesFor(wordIndex)[phaseIndex]
        seriTalking = true
        try { recorder?.pause() } catch (e: Exception) { }
        // La palabra y la instrucción ya están escritas: con voz solo si está encendido en Configuración
        voice.sayInstruction(if (phaseIndex == 0) "${pullOutWords[wordIndex]}. ${phase.instruction}" else phase.instruction, showText = false)
        try { if (!paused) recorder?.resume() } catch (e: Exception) { }
        seriTalking = false
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(hasPermission) {
        // Espera a que Seri termine de hablar para empezar a grabar
        while (seriTalking) delay(100)
        if (hasPermission && recorder == null && wordIndex == 0 && phaseIndex == 0) {
            startRecordingForWord()
        }
    }

    LaunchedEffect(Unit) {
        scope.launch {
            fillAnim.animateTo(slidePhases[0].targetFill, animationSpec = tween(durationMillis = slidePhases[0].seconds * 1000))
        }
        while (true) {
            delay(1000)
            if (paused || seriTalking) continue
            secondsLeft -= 1
            if (secondsLeft <= 0) {
                advance()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                recorder?.stop()
                recorder?.release()
            } catch (e: Exception) {
            }
            player?.release()
        }
    }

    if (showSummary) {
        PullOutSummaryScreen(
            words = pullOutWords,
            recordings = savedRecordings,
            onDone = { onFinish(exercise) }
        )
        return
    }

    val phasesNow = phasesFor(wordIndex)
    val currentPhase = phasesNow[phaseIndex]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Cerrar",
                tint = TextSecondary,
                modifier = Modifier.clickable {
                    try {
                        recorder?.stop()
                        recorder?.release()
                    } catch (e: Exception) {
                    }
                    currentFile?.delete()
                    onFinish(null)
                }
            )
            Text("Palabra ${wordIndex + 1} de ${pullOutWords.size}", color = TextSecondary, fontSize = 11.sp)
        }
        Spacer(modifier = Modifier.height(14.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            pullOutWords.forEachIndexed { index, _ ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .background(if (index < wordIndex) GreenSuccess else BgCardIcon, shape = RoundedCornerShape(2.dp))
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            phasesNow.forEachIndexed { index, phase ->
                val isActive = index == phaseIndex
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .background(
                            if (isActive) phase.color.copy(alpha = 0.15f) else Color.Transparent,
                            shape = RoundedCornerShape(18.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        if (isActive) "\u25CF ${phase.name}" else phase.name,
                        color = if (isActive) phase.color else TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(20.dp))

        Text(
            displayWord(wordIndex % 3, phaseIndex, pullOutWords[wordIndex]),
            color = if (phaseIndex == 0) currentPhase.color else TextPrimary,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(currentPhase.instruction, color = TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())

        Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Seri desliza el sonido: le sale una cinta larga y suave
                // Seri vive cada paso: Bloqueo = se aprieta y tiembla; Suelta = rebote suave y respira; Desliza = sonido largo
                // El celular vibra al ritmo del temblor de Seri mientras estás en el bloqueo, y da un "listo" al soltar
                val ctxVib = LocalContext.current
                val viewVib = androidx.compose.ui.platform.LocalView.current
                val vibrar = currentPhase.name == "Bloqueo" && !seriTalking && !paused
                DisposableEffect(vibrar) {
                    val stop = if (vibrar) com.example.serena.ui.components.startBlockVibration(ctxVib) else ({})
                    onDispose { stop() }
                }
                LaunchedEffect(currentPhase.name, wordIndex) {
                    if (currentPhase.name == "Suelta") viewVib.hapticConfirm()
                }
                val soltar = currentPhase.name == "Suelta"
                val bloqueo = currentPhase.name == "Bloqueo"
                val rebote = remember { androidx.compose.animation.core.Animatable(0f) }
                LaunchedEffect(currentPhase.name, wordIndex) {
                    if (soltar) {
                        rebote.snapTo(1f)
                        rebote.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.35f, stiffness = 140f))
                    } else rebote.snapTo(0f)
                }
                Seri(
                    SeriPose.ALARGA, size = 170.dp, speech = voice,
                    motion = SeriMotion(
                        tense = if (bloqueo && !seriTalking) 1f else 0f,
                        squash = if (bloqueo && !seriTalking) 0.8f else rebote.value * -1f,
                        shaking = bloqueo && !seriTalking,
                        happy = false,
                        ring = if (soltar) 1f - rebote.value else 0f
                    ),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .background(BgCardIcon, shape = RoundedCornerShape(7.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fillAnim.value.coerceIn(0.04f, 1f))
                            .background(currentPhase.color, shape = RoundedCornerShape(7.dp))
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                Text(secondsLeft.toString(), color = currentPhase.color, fontSize = 30.sp, fontWeight = FontWeight.Light, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Text("segundos", color = TextSecondary, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BgCard, shape = RoundedCornerShape(18.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(BgCardIcon, shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Mic, contentDescription = null, tint = BlueAccent, modifier = Modifier.size(15.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                if (!hasPermission) "Se necesita permiso de microfono" else "Grabando tu intento...",
                color = TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(BgCard, shape = RoundedCornerShape(18.dp))
                    .clickable { paused = !paused },
                contentAlignment = Alignment.Center
            ) {
                Icon(if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, contentDescription = null, tint = TextSecondary)
            }
        }
    }
}
