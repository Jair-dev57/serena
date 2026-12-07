package com.example.serena.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.serena.audio.SeriVoice
import com.example.serena.data.ChatClient
import com.example.serena.data.ExerciseEntity
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.SeriPose
import com.example.serena.ui.components.hapticTick
import com.example.serena.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Globo de dialogo redondeado con una colita abajo a la izquierda, hacia Seri. */
private val SpeechBubbleShape = androidx.compose.foundation.shape.GenericShape { size, _ ->
    val tail = 14f * 2.2f
    val body = size.height - tail
    val r = 52f
    addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, body, androidx.compose.ui.geometry.CornerRadius(r, r)))
    moveTo(size.width * 0.18f, body - 1f)
    lineTo(size.width * 0.18f + 22f, body + tail)
    lineTo(size.width * 0.18f + 70f, body - 1f)
    close()
}

private enum class ChatPhase { SERI_HABLA, ESCUCHA, PENSANDO }

private const val MAX_ANSWERS = 6

private val backupQuestions = listOf(
    "¿Qué hiciste hoy que te gustó?",
    "¿Qué plan tienes para este fin de semana?",
    "¿Qué comida te hace sentir en casa?",
    "¿A quién le contarías algo bueno que te pasó?",
    "¿Qué te gustaría aprender este año?",
    "¿Cuál es tu lugar favorito de la ciudad?"
)
/** Cuánto silencio se espera antes de dar por terminada tu respuesta (con tartamudez, hay que dar tiempo). */
private const val SILENCE_MS = 5000L

/**
 * Conversar con Seri: Seri pregunta con voz, te escucha sin prisa, entiende lo que dijiste
 * (reconocimiento de voz del teléfono) y responde con Claude (por el servidor).
 */
@Composable
fun ChatWithSeriScreen(
    exercise: ExerciseEntity,
    topic: String,
    firstQuestion: String,
    /** Preguntas de respaldo para seguir la charla si no hay conexion con el servidor. */
    questions: List<String> = emptyList(),
    onFinish: (ExerciseEntity?) -> Unit,
    onFallback: () -> Unit
) {
    val context = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    val voice = remember { SeriVoice(context) }
    val scope = rememberCoroutineScope()
    val turns = remember { mutableStateListOf<Pair<String, String>>() }
    var phase by remember { mutableStateOf(ChatPhase.SERI_HABLA) }
    var seriLine by remember { mutableStateOf("") }
    var heard by remember { mutableStateOf("") }
    var partial by remember { mutableStateOf("") }
    var lastHeardAt by remember { mutableStateOf(0L) }
    var answers by remember { mutableStateOf(0) }
    var silenceProgress by remember { mutableStateOf(0f) }
    var level by remember { mutableStateOf(0f) }
    var closing by remember { mutableStateOf(false) }
    var offlineWarned by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var hasMic by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasMic = it }

    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
    }
    val intent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-CO")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
        }
    }

    fun listen() {
        if (phase != ChatPhase.ESCUCHA) return
        runCatching { recognizer?.startListening(intent) }
    }

    fun beginListening() {
        heard = ""; partial = ""; lastHeardAt = 0L
        phase = ChatPhase.ESCUCHA
        view.hapticTick()
        listen()
    }

    fun seriSays(text: String, thenListen: Boolean) {
        seriLine = text
        turns.add("seri" to text)
        phase = ChatPhase.SERI_HABLA
        voice.speak(text) {
            if (thenListen) beginListening() else onFinish(exercise)
        }
    }

    // Reconocimiento: junta lo que vas diciendo; si se corta por una pausa, vuelve a escuchar
    DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                // Volumen de tu voz (0 a 1), suavizado, para las ondas
                level = level * 0.6f + ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) * 0.4f
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {
                partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (partial.isNotBlank()) lastHeardAt = System.currentTimeMillis()
            }
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) {
                    heard = (heard + " " + text).trim()
                    lastHeardAt = System.currentTimeMillis()
                }
                partial = ""
                listen()
            }
            override fun onError(error: Int) {
                partial = ""
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> listen()
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> { /* se reintenta en el ciclo */ }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> message = "Falta el permiso del micrófono"
                    else -> message = "No pude escucharte bien. Toca Listo o intenta de nuevo."
                }
            }
        })
        onDispose {
            recognizer?.destroy()
            voice.shutdown()
        }
    }

    fun send() {
        val said = (heard + " " + partial).trim()
        if (said.isBlank() || phase != ChatPhase.ESCUCHA) return
        runCatching { recognizer?.stopListening() }
        phase = ChatPhase.PENSANDO
        turns.add("tu" to said)
        answers += 1
        val snapshot = turns.toList()
        val count = answers
        scope.launch {
            val reply = withContext(Dispatchers.IO) {
                ChatClient.reply(context, topic, snapshot, count, MAX_ANSWERS)
            }
            if (reply == null) {
                // Sin servidor la charla sigue: Seri te hace la siguiente pregunta de la lista
                if (!offlineWarned) {
                    offlineWarned = true
                    android.widget.Toast.makeText(context, "Sin conexión con el servidor: Seri sigue con preguntas guardadas.", android.widget.Toast.LENGTH_LONG).show()
                }
                if (count >= MAX_ANSWERS) {
                    closing = true
                    seriSays("Muy bien, terminamos. Gracias por conversar conmigo.", thenListen = false)
                } else {
                    val bank = (questions.drop(1) + backupQuestions).filter { it != firstQuestion }
                    val next = bank.getOrNull(count - 1) ?: backupQuestions[(count - 1) % backupQuestions.size]
                    seriSays("Gracias por contarme. $next", thenListen = true)
                }
            } else {
                closing = reply.ends
                seriSays(reply.text, thenListen = !reply.ends)
            }
        }
    }

    // Empieza: pide el micrófono y Seri hace la primera pregunta
    LaunchedEffect(hasMic) {
        if (!hasMic) { permission.launch(Manifest.permission.RECORD_AUDIO); return@LaunchedEffect }
        if (recognizer == null) {
            android.widget.Toast.makeText(context, "Este teléfono no tiene reconocimiento de voz (instala Google o Servicios de voz).", android.widget.Toast.LENGTH_LONG).show()
            onFallback(); return@LaunchedEffect
        }
        if (turns.isEmpty()) seriSays(firstQuestion, thenListen = true)
    }

    // Cuando ya dijiste algo y haces una pausa, una barrita se llena y al completarse Seri responde
    LaunchedEffect(phase) {
        silenceProgress = 0f
        if (phase != ChatPhase.ESCUCHA) return@LaunchedEffect
        while (true) {
            delay(100)
            val said = (heard + " " + partial).trim()
            if (said.isBlank() || lastHeardAt == 0L) { silenceProgress = 0f; continue }
            silenceProgress = ((System.currentTimeMillis() - lastHeardAt).toFloat() / SILENCE_MS).coerceIn(0f, 1f)
            if (silenceProgress >= 1f) {
                send()
                break
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(BgPage).padding(20.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = TextSecondary,
                modifier = Modifier.clickable { voice.stop(); onFinish(null) })
            Text("${minOf(answers + 1, MAX_ANSWERS)} de $MAX_ANSWERS", color = TextSecondary, fontSize = 13.sp)
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            // Dos personajes: Seri (menta) y tú (dorado). El que habla ahora se ve grande; el otro, chico y atenuado.
            val seriTurn = phase != ChatPhase.ESCUCHA
            val seriSize by androidx.compose.animation.core.animateDpAsState(if (seriTurn) 170.dp else 90.dp, label = "seriSize")
            val youSize by androidx.compose.animation.core.animateDpAsState(if (seriTurn) 90.dp else 170.dp, label = "youSize")
            // Lo que dice Seri: globo de dialogo con colita hacia Seri; solo aparece mientras Seri habla
            Box(
                modifier = Modifier.fillMaxWidth().heightIn(min = 130.dp),
                contentAlignment = Alignment.BottomStart
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = seriTurn && seriLine.isNotBlank(),
                    enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.9f),
                    exit = androidx.compose.animation.fadeOut()
                ) {
                    Text(
                        seriLine, color = TextPrimary, fontSize = 16.sp, lineHeight = 22.sp,
                        modifier = Modifier
                            .fillMaxWidth(0.88f)
                            .background(BgCard, shape = SpeechBubbleShape)
                            .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 26.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(190.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom
            ) {
                Seri(
                    SeriPose.QUIETO, size = seriSize,
                    modifier = Modifier.alpha(if (seriTurn) 1f else 0.45f)
                )
                Seri(
                    SeriPose.MICROFONO, size = youSize, body = com.example.serena.ui.components.SeriDorado,
                    modifier = Modifier
                        .alpha(if (seriTurn) 0.45f else 1f)
                        .clickable(enabled = !seriTurn && (heard + partial).isNotBlank()) { send() }
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Text("Seri", color = if (seriTurn) TextPrimary else TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("Tú", color = if (seriTurn) TextSecondary else TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(20.dp))
            val live = (heard + " " + partial).trim()
            if (!seriTurn) {
                // Ondas que se mueven con tu voz (no se muestra lo que dices, solo que te escucha)
                Row(
                    modifier = Modifier.height(48.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(0.5f, 0.8f, 1f, 0.8f, 0.5f).forEach { f ->
                        Box(
                            modifier = Modifier
                                .width(6.dp)
                                .height((8f + 40f * level * f).dp)
                                .background(com.example.serena.ui.components.SeriDorado, shape = RoundedCornerShape(3.dp))
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                // Barrita de pausa: al llenarse, Seri responde
                Box(
                    modifier = Modifier.fillMaxWidth(0.6f).height(4.dp).background(BgCardIcon, shape = RoundedCornerShape(2.dp))
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(silenceProgress).fillMaxHeight()
                            .background(BlueAccent, shape = RoundedCornerShape(2.dp))
                    )
                }
            }
        }
        Text(
            message ?: when (phase) {
                ChatPhase.SERI_HABLA -> if (closing) "Seri se despide…" else "Seri está hablando…"
                ChatPhase.ESCUCHA -> "Te escucho. Habla sin prisa: cuando haces una pausa larga, Seri responde."
                ChatPhase.PENSANDO -> "Seri está pensando…"
            },
            color = TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
        )
    }
}
