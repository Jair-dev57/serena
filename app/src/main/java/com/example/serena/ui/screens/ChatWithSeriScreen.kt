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
import com.example.serena.ui.components.SeriMotion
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
private fun ChatSession(
    exercise: ExerciseEntity,
    topic: String,
    firstQuestion: String,
    /** Preguntas de respaldo para seguir la charla si no hay conexion con el servidor. */
    questions: List<String> = emptyList(),
    onFinish: (ExerciseEntity?) -> Unit,
    onFallback: () -> Unit,
    /** Llamada simulada: cronómetro, botón Colgar y presión de silencio ("¿Aló? ¿Me escucha?"). */
    callName: String? = null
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
    // Llamada: segundos que lleva la llamada y cuántas veces Seri preguntó "¿Aló?" por tu silencio
    var callSeconds by remember { mutableStateOf(0) }
    var nudges by remember { mutableStateOf(0) }
    // Palabras donde parece que te trabaste (pausa larga antes de una palabra, o repetida); tú confirmas al final
    val candidates = remember { mutableStateListOf<String>() }
    // En qué milisegundo de la grabación se marcó cada palabra (para poder oír ese momento al final)
    val candidateTimes = remember { mutableStateMapOf<String, Long>() }
    val recorder = remember { com.example.serena.audio.ChatRecorder(context) }
    // Tus turnos de habla (ms de la grabación): solo ahí se buscan bloqueos con el sonido
    val turnRanges = remember { mutableListOf<LongRange>() }
    var turnStartMs by remember { mutableStateOf(-1L) }
    var audioMoments by remember { mutableStateOf<List<com.example.serena.audio.ChatRecorder.Moment>>(emptyList()) }
    fun closeTurn() {
        if (turnStartMs >= 0) { turnRanges.add(turnStartMs..recorder.elapsedMs()); turnStartMs = -1L }
    }
    DisposableEffect(Unit) { onDispose { recorder.delete() } }
    var prevPartialWords by remember { mutableStateOf(listOf<String>()) }
    var lastPartialChangeAt by remember { mutableStateOf(0L) }
    var reviewResult by remember { mutableStateOf<Pair<Boolean, ExerciseEntity?>?>(null) }
    fun userWords(): List<String> = turns.filter { it.first == "tu" }.joinToString(" ") { it.second }
        .split(" ", "\n").map { it.trim(',', '.', '¿', '?', '¡', '!', ';', ':', '"') }.filter { it.isNotBlank() }
    fun finishChat(result: ExerciseEntity?) {
        closeTurn()
        recorder.stop()
        if (recorder.heardSomething) audioMoments = recorder.analyzeTurns(turnRanges.toList())
        if (result != null && userWords().isNotEmpty()) reviewResult = true to result else onFinish(result)
    }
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

    // El "pip" de Android cada vez que empieza a escuchar se silencia mientras es tu turno
    // (se vuelve a activar apenas Seri habla), para que se sienta como una llamada y no como un chat.
    val audioManager = remember { context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager }
    val audioPrefs = remember { context.getSharedPreferences("serena_audio", android.content.Context.MODE_PRIVATE) }
    val beepStreams = remember {
        listOf(
            android.media.AudioManager.STREAM_MUSIC,
            android.media.AudioManager.STREAM_SYSTEM,
            android.media.AudioManager.STREAM_NOTIFICATION,
            android.media.AudioManager.STREAM_ALARM,
            android.media.AudioManager.STREAM_RING
        )
    }
    var beepMuted by remember { mutableStateOf(false) }
    // Quita el volumen de esos canales (y lo guarda para devolverlo): en algunos teléfonos, como Oppo, solo "silenciar" no bastaba
    fun restoreVolumes() {
        beepStreams.forEach { st ->
            val saved = audioPrefs.getInt("vol_$st", -1)
            if (saved >= 0) runCatching { audioManager.setStreamVolume(st, saved, 0) }
            audioPrefs.edit().remove("vol_$st").apply()
        }
    }
    fun setBeepMuted(mute: Boolean) {
        if (beepMuted == mute) return
        beepMuted = mute
        if (mute) {
            beepStreams.forEach { st ->
                runCatching {
                    audioPrefs.edit().putInt("vol_$st", audioManager.getStreamVolume(st)).apply()
                    audioManager.setStreamVolume(st, 0, 0)
                    audioManager.adjustStreamVolume(st, android.media.AudioManager.ADJUST_MUTE, 0)
                }
            }
        } else {
            beepStreams.forEach { st -> runCatching { audioManager.adjustStreamVolume(st, android.media.AudioManager.ADJUST_UNMUTE, 0) } }
            restoreVolumes()
        }
    }
    // Si la app se cerró mientras estaba silenciado, devuelve el volumen al abrir
    LaunchedEffect(Unit) { restoreVolumes() }

    // ¿Hay una escucha en marcha? Si se cae (ocupado, sin coincidencias, tiempo agotado), un vigilante la reinicia enseguida.
    var recActive by remember { mutableStateOf(false) }
    var recStartedAt by remember { mutableStateOf(0L) }

    fun listen() {
        if (phase != ChatPhase.ESCUCHA) return
        recActive = true
        recStartedAt = System.currentTimeMillis()
        val feed = if (recorder.canShareNow) recorder.newFeed() else null
        val feedIntent = if (feed != null) Intent(intent).apply {
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, feed)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, android.media.AudioFormat.ENCODING_PCM_16BIT)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, com.example.serena.audio.ChatRecorder.RATE)
        } else intent
        runCatching { recognizer?.startListening(feedIntent) }.onFailure { recActive = false }
    }

    fun beginListening() {
        heard = ""; partial = ""; lastHeardAt = 0L
        setBeepMuted(true)
        if (com.example.serena.audio.ChatRecorder.canShare && !recorder.running) recorder.start()
        if (turnStartMs < 0 && recorder.running) turnStartMs = recorder.elapsedMs()
        phase = ChatPhase.ESCUCHA
        view.hapticTick()
        listen()
    }

    fun seriSays(text: String, thenListen: Boolean) {
        closeTurn()
        recorder.endFeed()
        setBeepMuted(false)
        seriLine = text
        turns.add("seri" to text)
        phase = ChatPhase.SERI_HABLA
        voice.speak(text) {
            if (thenListen) beginListening() else finishChat(exercise)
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
                // ¿Te trabaste? Una pausa larga antes de una palabra nueva, o una palabra repetida, la marca como candidata
                val now = System.currentTimeMillis()
                val ws = partial.split(" ").map { com.example.serena.data.HardWords.normalize(it) }.filter { it.isNotBlank() }
                if (ws.size > prevPartialWords.size && prevPartialWords.isNotEmpty() && now - lastPartialChangeAt > 1800L) {
                    val w = ws[prevPartialWords.size]
                    if (com.example.serena.data.HardWords.isCandidate(w) && w !in candidates) { candidates.add(w); candidateTimes[w] = recorder.elapsedMs() }
                }
                for (i in 1 until ws.size) if (ws[i] == ws[i - 1] && com.example.serena.data.HardWords.isCandidate(ws[i]) && ws[i] !in candidates) { candidates.add(ws[i]); candidateTimes[ws[i]] = recorder.elapsedMs() }
                if (ws.size != prevPartialWords.size) lastPartialChangeAt = now
                prevPartialWords = ws
            }
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) {
                    heard = (heard + " " + text).trim()
                    lastHeardAt = System.currentTimeMillis()
                }
                partial = ""
                // El vigilante la reinicia en una fracción de segundo
                recActive = false
                prevPartialWords = emptyList()
            }
            override fun onError(error: Int) {
                partial = ""
                recActive = false
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> { /* el vigilante la reinicia */ }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> runCatching { recognizer?.cancel() }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> message = "Falta el permiso del micrófono"
                    else -> message = "No pude escucharte bien. Toca Listo o intenta de nuevo."
                }
            }
        })
        onDispose {
            setBeepMuted(false)
            recognizer?.destroy()
            voice.shutdown()
        }
    }

    fun send() {
        val said = (heard + " " + partial).trim()
        if (said.isBlank() || phase != ChatPhase.ESCUCHA) return
        runCatching { recognizer?.stopListening() }
        setBeepMuted(false)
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

    // Vigilante de la escucha: si se cayó, la reinicia sin que lo notes (antes a veces dejaba de escuchar)
    LaunchedEffect(phase) {
        if (phase != ChatPhase.ESCUCHA) return@LaunchedEffect
        while (true) {
            delay(250)
            val stuck = recActive && System.currentTimeMillis() - recStartedAt > 20_000L
            if (!recActive || stuck) {
                if (stuck) runCatching { recognizer?.cancel() }
                listen()
            }
        }
    }

    // Cuando ya dijiste algo y haces una pausa, una barrita se llena y al completarse Seri responde
    LaunchedEffect(phase) {
        silenceProgress = 0f
        if (phase != ChatPhase.ESCUCHA) return@LaunchedEffect
        while (true) {
            delay(100)
            val said = (heard + " " + partial).trim()
            if (said.isBlank() || lastHeardAt == 0L) { silenceProgress = 0f; continue }
            silenceProgress = ((System.currentTimeMillis() - lastHeardAt).toFloat() / (if (callName != null) 3000L else SILENCE_MS)).coerceIn(0f, 1f)
            if (silenceProgress >= 1f) {
                send()
                break
            }
        }
    }

    if (callName != null) {
        // Cronómetro de la llamada y un poco más de prisa en la voz de quien atiende
        LaunchedEffect(Unit) {
            voice.setRate(1.0f)
            while (true) { delay(1000); callSeconds += 1 }
        }
        // Presión real de una llamada: si te quedas callado mucho rato, la otra persona pregunta si sigues ahí
        LaunchedEffect(phase, nudges) {
            if (phase != ChatPhase.ESCUCHA || nudges >= 3) return@LaunchedEffect
            delay(9000)
            if ((heard + " " + partial).isBlank() && phase == ChatPhase.ESCUCHA) {
                nudges += 1
                runCatching { recognizer?.stopListening() }
                seriSays(if (nudges == 1) "¿Aló? ¿Me escucha?" else "¿Sigue ahí? Tómese su tiempo.", thenListen = true)
            }
        }
    }

    reviewResult?.let { (_, res) ->
        WordReview(
            words = userWords(),
            suggested = candidates.toList(),
            onDone = { stuck, all ->
                if (stuck.isNotEmpty()) com.example.serena.data.HardWords.add(context, stuck)
                com.example.serena.data.voice.LabelStore.saveWords(context, all, stuck)
                onFinish(res)
            }
        )
        return
    }

    Column(
        modifier = Modifier.fillMaxSize().background(BgPage).padding(20.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            if (callName != null) {
                Column {
                    Text(callName, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("%d:%02d".format(callSeconds / 60, callSeconds % 60), color = BlueAccent, fontSize = 13.sp)
                }
                // Colgar: si ya hablaste cuenta como hecho; si colgaste al inicio, no
                Box(
                    modifier = Modifier
                        .background(androidx.compose.ui.graphics.Color(0xFFD64545), RoundedCornerShape(20.dp))
                        .clickable { voice.stop(); finishChat(if (answers >= 1) exercise else null) }
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) { Text("Colgar", color = androidx.compose.ui.graphics.Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
            } else {
                Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = TextSecondary,
                    modifier = Modifier.clickable { voice.stop(); onFinish(null) })
                Text("${minOf(answers + 1, MAX_ANSWERS)} de $MAX_ANSWERS", color = TextSecondary, fontSize = 13.sp)
            }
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
                    SeriPose.QUIETO, size = seriSize, speech = voice,
                    motion = SeriMotion(lean = if (voice.speaking) 1.2f else 0f, gazeX = if (seriTurn) 0f else -0.4f),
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


private data class ChatRole(val title: String, val subtitle: String, val topic: String, val opening: String, val questions: List<String>)

private val chatRoles = listOf(
    ChatRole(
        "En una tienda", "Seri es el vendedor",
        "Rol: Seri es un vendedor amable de una tienda de ropa y la persona es el cliente. Responde como vendedor, no como Seri. A partir de la tercera respuesta haz una pregunta inesperada, como el precio, la talla o el medio de pago.",
        "Buenas tardes, bienvenido. ¿En qué le puedo ayudar?",
        listOf("¿Qué talla busca?", "¿Prefiere algún color?", "¿Cómo va a pagar?")
    ),
    ChatRole(
        "Entrevista de trabajo", "Seri es el entrevistador",
        "Rol: Seri es un entrevistador de trabajo amable y la persona es el candidato. Responde como entrevistador, no como Seri. Sube la presión poco a poco: empieza con preguntas fáciles y a partir de la tercera respuesta pregunta por fortalezas y por un reto difícil.",
        "Hola, gracias por venir. Cuénteme, ¿quién es usted?",
        listOf("¿Qué le gusta de su trabajo?", "¿Cuál es su mayor fortaleza?", "¿Cómo maneja la presión?")
    ),
    ChatRole(
        "Pedir en un restaurante", "Seri es el mesero",
        "Rol: Seri es un mesero de un restaurante y la persona es el cliente que pide. Responde como mesero, no como Seri. Hazle preguntas rápidas como bebida, acompañamiento o cambios, para que decida sin tiempo.",
        "Buenas noches. ¿Ya sabe qué va a pedir?",
        listOf("¿Algo de tomar?", "¿Con papas o ensalada?", "¿Algo más?")
    ),
    ChatRole(
        "Reunión con el jefe", "Seri es tu jefe",
        "Rol: Seri es el jefe de la persona y están en una reunión de trabajo corta. Responde como el jefe, no como Seri. Pide que cuente en qué va su trabajo, hazle una pregunta directa sobre un retraso o un problema, y a partir de la tercera respuesta pide su opinión sobre una decisión. Sé serio pero respetuoso.",
        "Buenos días. Cuénteme, ¿cómo va con lo que le encargué?",
        listOf("¿Hay algún problema que deba saber?", "¿Para cuándo estaría listo?", "¿Qué opina usted que deberíamos hacer?")
    ),
    ChatRole(
        "Presentarte con alguien", "Seri es alguien que conoces hoy",
        "Rol: Seri es una persona simpática que la persona conoce por primera vez en una reunión de amigos. Responde como esa persona, no como Seri. Pregunta cómo se llama, a qué se dedica y de dónde es, y comenta algo de lo que diga.",
        "Hola, mucho gusto. Creo que no nos conocemos. ¿Cómo te llamas?",
        listOf("¿A qué te dedicas?", "¿De dónde eres?", "¿Y cómo conociste a los demás?")
    ),
    ChatRole(
        "Pedir una dirección", "Seri es un desconocido en la calle",
        "Rol: Seri es un transeúnte amable al que la persona le pregunta cómo llegar a un lugar. Responde como transeúnte, no como Seri. Da indicaciones con algún detalle y haz que la persona repita o confirme lo que entendió.",
        "Hola, dígame, ¿en qué le puedo ayudar?",
        listOf("¿Sabe cómo se llama la calle?", "¿Me entendió la dirección?", "¿Quiere que se lo repita?")
    ),
    ChatRole(
        "Exponer en clase o en el trabajo", "Seri es el público",
        "Rol: Seri es parte del público de una exposición corta y la persona es quien expone. Responde como público, no como Seri. Primero escucha, luego haz una pregunta amable sobre el tema y después una más difícil.",
        "Adelante, lo escuchamos. ¿De qué nos va a hablar hoy?",
        listOf("¿Puede explicar eso con un ejemplo?", "¿Por qué eligió ese tema?", "¿Qué es lo más importante que debemos recordar?")
    ),
    ChatRole(
        "Hablar con un compañero", "Seri es un compañero de trabajo o clase",
        "Rol: Seri es un compañero de trabajo o de clase que se acerca a conversar. Responde como compañero, no como Seri. Habla de cosas cotidianas: el fin de semana, un proyecto, el almuerzo, y pregunta la opinión de la persona.",
        "¡Hola! ¿Qué tal? ¿Cómo te fue el fin de semana?",
        listOf("¿Y qué hiciste el sábado?", "¿Vas a almorzar ahora?", "¿Qué te pareció lo de la reunión?")
    ),
    ChatRole(
        "Llamada simulada", "Suena el teléfono y Seri contesta",
        "CALL", "", emptyList()
    ),
    ChatRole(
        "Charla libre", "Seri conversa contigo",
        "", "", emptyList()
    )
)

/** Al terminar: ¿en cuáles de estas palabras te trabaste? Las que marcas pasan a "Mis palabras difíciles". */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun BlockReview(
    words: List<String>,
    recorder: com.example.serena.audio.ChatRecorder,
    times: Map<String, Long>,
    moments: List<com.example.serena.audio.ChatRecorder.Moment>,
    onDone: (List<String>) -> Unit
) {
    val ctx = LocalContext.current
    val picked = remember { mutableStateListOf<String>() }
    val answered = remember { mutableStateMapOf<String, Boolean>() }
    var player by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    DisposableEffect(Unit) { onDispose { runCatching { player?.release() } } }
    // Cada tarjeta es un momento. Con audio: los que marcó el sonido (y la palabra más cercana que oyó el reconocimiento).
    // Sin audio: las palabras donde el reconocimiento notó una pausa o repetición.
    class Item(val key: String, val title: String, val word: String?, val tMs: Long)
    val items = remember {
        if (moments.isNotEmpty()) moments.take(12).mapIndexed { i, m ->
            val near = times.entries.minByOrNull { Math.abs(it.value - m.startMs) }?.takeIf { Math.abs(it.value - m.startMs) < 3500 }?.key
            val what = when (m.type) {
                com.example.serena.data.voice.VoiceEvent.Type.POSIBLE_BLOQUEO -> "Pausa larga"
                com.example.serena.data.voice.VoiceEvent.Type.REPETICION -> "Sonidos repetidos"
                else -> "Sonido alargado"
            }
            Item("m$i", if (near != null) "$what · \"$near\"" else what, near, (m.startMs + m.endMs) / 2)
        } else words.map { Item(it, it, it, times[it] ?: 0L) }
    }
    val clips = remember {
        items.associate { it.key to run {
            val f = java.io.File(ctx.filesDir, "etiquetas/clip_${System.currentTimeMillis()}_${it.key.hashCode()}.wav")
            if (recorder.clip(it.tMs - 2500, it.tMs + 2000, f)) f else null
        } }
    }
    fun play(f: java.io.File) {
        runCatching { player?.release() }
        player = android.media.MediaPlayer().apply { setDataSource(f.path); prepare(); start() }
    }
    fun label(item: Item, real: Boolean) {
        answered[item.key] = real
        val w = item.word
        if (w != null) { if (real) { if (w !in picked) picked.add(w) } else picked.remove(w) }
        clips[item.key]?.let { com.example.serena.data.voice.LabelStore.saveClip(ctx, it.path, item.title, real, "CONVERSAR") }
    }
    Column(
        modifier = Modifier.fillMaxSize().background(BgPage).verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        Seri(SeriPose.QUIETO, size = 110.dp)
        Spacer(Modifier.height(12.dp))
        Text("¿Te trabaste en alguna?", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text("Noté una pausa o una repetición en estas palabras. Oye cada una y dime si de verdad te trabaste: así aprendo a detectar tus bloqueos.", color = TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        if (!recorder.heardSomething) {
            Text("Ojo: no pude grabar tu voz en esta charla (el micrófono lo usaba el reconocimiento), así que no hay audio para oír. Igual puedes confirmar las palabras.",
                color = OrangeStreak, fontSize = 12.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            items.forEach { item ->
                val ans = answered[item.key]
                val clip = clips[item.key]
                Column(Modifier.fillMaxWidth().background(BgCard, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(item.title, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (clip != null && recorder.heardSomething) {
                            Text("▶ Oír", color = BgPage, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.background(BlueAccent, RoundedCornerShape(50)).clickable { play(clip) }.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                        listOf(true to "Sí me trabé", false to "No").forEach { (v, txt) ->
                            val sel = ans == v
                            Text(txt, color = if (sel) BgPage else TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.background(if (sel) BlueAccent else androidx.compose.ui.graphics.Color(0x22FFFFFF), RoundedCornerShape(50)).clickable { label(item, v) }.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Box(
            modifier = Modifier.fillMaxWidth().background(BlueAccent, RoundedCornerShape(18.dp)).clickable { onDone(picked.toList()) }.padding(vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) { Text(if (picked.isEmpty()) "Ninguna, seguir" else "Guardar ${picked.size}", color = BgPage, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
    }
}

/** Escenarios de la llamada: uno al azar cada vez, para que no sepas qué te van a preguntar. */
private data class CallScenario(val name: String, val topic: String, val opening: String, val questions: List<String>)

private val callScenarios = listOf(
    CallScenario(
        "Servicio al cliente",
        "Rol: Seri atiende una llamada de servicio al cliente y la persona es quien llama. Responde como la persona que atiende, no como Seri. Habla con un poco de prisa, como en una llamada real. Pide el nombre, el motivo de la llamada y un dato como la cédula o el número. Si la persona se demora, espera con paciencia.",
        "Aló, buenas tardes. Habla con servicio al cliente. ¿Con quién tengo el gusto?",
        listOf("¿Cuál es el motivo de su llamada?", "¿Me puede confirmar su número de cédula?", "¿Algo más en lo que le pueda ayudar?")
    ),
    CallScenario(
        "Consultorio médico",
        "Rol: Seri es la recepcionista de un consultorio médico y la persona llama para pedir una cita. Responde como recepcionista, no como Seri. Pregunta el nombre completo, el motivo de la cita y qué día le queda bien. Ofrece dos horarios y pide que elija.",
        "Consultorio médico, buenas tardes. ¿En qué le puedo colaborar?",
        listOf("¿Me regala su nombre completo?", "¿Para qué día quiere la cita?", "¿Le queda bien a las diez o a las tres?")
    ),
    CallScenario(
        "Pedir un domicilio",
        "Rol: Seri recibe pedidos por teléfono en una pizzería y la persona llama a pedir un domicilio. Responde como quien toma el pedido, no como Seri. Pregunta qué quiere, el tamaño, la dirección y cómo va a pagar, con un poco de prisa.",
        "Pizzería, buenas noches. ¿Qué se le ofrece?",
        listOf("¿De qué tamaño la quiere?", "¿Me confirma la dirección?", "¿Va a pagar en efectivo o con tarjeta?")
    ),
    CallScenario(
        "Preguntar un horario",
        "Rol: Seri atiende el teléfono de un banco y la persona llama a preguntar por horarios y un trámite. Responde como quien atiende, no como Seri. Da respuestas breves y haz una pregunta de seguimiento, como si tuvieras otras llamadas esperando.",
        "Banco, buenas tardes, le habla Seri. ¿En qué le puedo ayudar?",
        listOf("¿Es para un trámite en la oficina?", "¿Me confirma su nombre?", "¿Hay algo más que necesite saber?")
    )
)

/** Pantalla de timbre: suena unos segundos y luego contestan. */
@Composable
private fun CallRinging(name: String, onAnswer: () -> Unit, onHangUp: () -> Unit) {
    var dots by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        val tone = runCatching { android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 70) }.getOrNull()
        try {
            runCatching { tone?.startTone(android.media.ToneGenerator.TONE_SUP_RINGTONE, 2600) }
            repeat(8) { delay(400); dots = (dots + 1) % 4 }
            onAnswer()
        } finally {
            tone?.release()
        }
    }
    Column(
        modifier = Modifier.fillMaxSize().background(BgPage).padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(Modifier.height(24.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Seri(SeriPose.QUIETO, size = 150.dp, motion = SeriMotion(gazeY = -0.3f))
            Spacer(Modifier.height(16.dp))
            Text(name, color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("Llamando" + ".".repeat(dots), color = TextSecondary, fontSize = 15.sp)
        }
        Box(
            modifier = Modifier
                .background(androidx.compose.ui.graphics.Color(0xFFD64545), RoundedCornerShape(30.dp))
                .clickable { onHangUp() }
                .padding(horizontal = 36.dp, vertical = 16.dp)
        ) { Text("Colgar", color = androidx.compose.ui.graphics.Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    }
}

/** Conversar con Seri: primero eliges la situación (o charla libre) y luego empieza la charla. */
@Composable
fun ChatWithSeriScreen(
    exercise: ExerciseEntity,
    topic: String,
    firstQuestion: String,
    questions: List<String> = emptyList(),
    onFinish: (ExerciseEntity?) -> Unit,
    onFallback: () -> Unit
) {
    var role by remember { mutableStateOf<ChatRole?>(null) }
    val chosen = role
    // Tus palabras difíciles: Seri hace que salgan de forma natural en la conversación
    val hardCtx = LocalContext.current
    val hardHint = remember {
        com.example.serena.data.HardWords.top(hardCtx, 4, emptyList()).let { ws ->
            if (ws.isEmpty()) "" else " Palabras que le cuestan a la persona: ${ws.joinToString(", ")}. Haz que salgan de forma natural en tus preguntas, sin señalarlas."
        }
    }
    // Llamada: se elige un escenario al azar y primero suena el timbre
    val scenario = remember(role) { if (role?.topic == "CALL") callScenarios.random() else null }
    var answered by remember(role) { mutableStateOf(false) }
    if (chosen == null) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.fillMaxSize().background(BgPage).verticalScroll(rememberScrollState()).padding(20.dp)
        ) {
            Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = TextSecondary, modifier = Modifier.clickable { onFinish(null) })
            Spacer(Modifier.height(24.dp))
            Text("¿Con qué quieres practicar?", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            chatRoles.forEach { r ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .background(BgCard, RoundedCornerShape(18.dp))
                        .clickable { role = r }
                        .padding(16.dp)
                ) {
                    Text(r.title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(r.subtitle, color = TextSecondary, fontSize = 12.sp)
                }
            }
        }
    } else if (scenario != null) {
        if (!answered) CallRinging(scenario.name, onAnswer = { answered = true }, onHangUp = { onFinish(null) })
        else ChatSession(exercise, scenario.topic + hardHint, scenario.opening, scenario.questions, onFinish, onFallback, callName = scenario.name)
    } else if (chosen.topic.isBlank()) {
        ChatSession(exercise, topic, firstQuestion, questions, onFinish, onFallback)
    } else {
        ChatSession(exercise, chosen.topic + hardHint, chosen.opening, chosen.questions, onFinish, onFallback)
    }
}


/** Al terminar: todo lo que dijiste, palabra por palabra. Toca donde te trabaste. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun WordReview(words: List<String>, suggested: List<String>, onDone: (List<String>, List<String>) -> Unit) {
    val picked = remember { mutableStateListOf<Int>() }
    Column(
        modifier = Modifier.fillMaxSize().background(BgPage).verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        Seri(SeriPose.QUIETO, size = 100.dp)
        Spacer(Modifier.height(12.dp))
        Text("¿Dónde te trabaste?", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text("Esto es lo que dijiste. Toca las palabras donde te costó. Las subrayadas son donde noté una pausa o repetición.", color = TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            words.forEachIndexed { i, w ->
                val on = i in picked
                val hint = com.example.serena.data.HardWords.normalize(w) in suggested
                Box(
                    modifier = Modifier
                        .background(if (on) BlueAccent else BgCard, RoundedCornerShape(12.dp))
                        .clickable { if (on) picked.remove(i) else picked.add(i) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        w, color = if (on) BgPage else TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        textDecoration = if (hint) androidx.compose.ui.text.style.TextDecoration.Underline else null
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Box(
            modifier = Modifier.fillMaxWidth().background(BlueAccent, RoundedCornerShape(18.dp))
                .clickable {
                    val stuck = picked.sorted().map { words[it] }
                    onDone(stuck.map { com.example.serena.data.HardWords.normalize(it) }.filter { com.example.serena.data.HardWords.isCandidate(it) }, words)
                }
                .padding(vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) { Text(if (picked.isEmpty()) "No me trabé, seguir" else "Guardar ${picked.size}", color = BgPage, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
    }
}
