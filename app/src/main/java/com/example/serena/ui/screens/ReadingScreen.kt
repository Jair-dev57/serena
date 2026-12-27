package com.example.serena.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.ExerciseEntity
import com.example.serena.ui.theme.*
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.SeriPose
import com.example.serena.ui.components.friendlyName
import kotlinx.coroutines.delay
import android.media.AudioManager
import com.example.serena.audio.SeriVoice
import com.example.serena.ui.components.SeriMotion
import androidx.compose.ui.platform.LocalContext
import android.media.ToneGenerator
import androidx.compose.runtime.DisposableEffect

private val defaultPhrases = listOf(
    "El cielo se pintaba de naranja mientras el sol se escondia despacio.",
    "Camine tranquilo por el parque, sintiendo el aire fresco en mi cara.",
    "Cada palabra que digo la practico con calma y sin apuro.",
    "Hoy elijo hablar despacio, dandome el tiempo que necesito.",
    "El agua del rio corria suave entre las piedras grises.",
    "Respire profundo antes de empezar a contar mi historia."
)

/**
 * Las palabras que Seri dice en Eco, una por pulso: sin signos y en minúscula. Así cada palabra se
 * guarda una sola vez ("Despacio." y "despacio" son el mismo audio) y se paga una sola vez a ElevenLabs.
 */
private fun echoWords(phrase: String): List<String> =
    phrase.split(" ").map { w -> w.trim { !it.isLetterOrDigit() }.lowercase() }.filter { it.isNotBlank() }

private const val ECHO_RATE = 0.8f
private const val CHORUS_RATE = 0.7f

private enum class ReadMode(val hint: String) {
    CORO("Seri y tú leen la misma frase a la vez, despacio"),
    SOLO("Di una palabra por cada bip"),
    ECO("Seri dice una palabra por pulso. Luego repites tú")
}

@Composable
fun ReadingScreen(
    exercise: ExerciseEntity,
    onFinish: (ExerciseEntity?) -> Unit,
    /** Frases de la sesion del dia; si viene vacia se usan las de siempre. */
    content: List<String> = emptyList()
) {
    val phrases = remember(content) { content.ifEmpty { defaultPhrases } }
    var phraseIndex by remember { mutableStateOf(0) }
    var pulse by remember { mutableStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    // La variante cambia cada dia (sin gastar IA): solo, con pausas marcadas o eco con Seri
    // Empieza en coro con Seri (leer a la vez), sigue con eco y termina tú solo; puedes cambiarlo tocando
    var mode by remember { mutableStateOf(ReadMode.CORO) }
    var manualMode by remember { mutableStateOf(false) }
    var echoIdx by remember { mutableStateOf(0) }
    val context = LocalContext.current
    val voice = remember { SeriVoice(context, "Leer") }
    var listening by remember { mutableStateOf(false) }
    // true mientras Seri trae las palabras de Eco: el metrónomo espera (no cuenta ni pita)
    var preparing by remember { mutableStateOf(false) }
    // Pulsos por minuto del metronomo (40 a 120, de 5 en 5)
    var bpm by rememberSaveable { mutableStateOf(60) }

    val toneGenerator = remember { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }

    DisposableEffect(Unit) {
        onDispose { toneGenerator.release(); voice.shutdown() }
    }

    // Empieza en coro, sigue en eco y termina solo (un tercio de las frases cada uno)
    fun autoMode(i: Int): ReadMode {
        val n = phrases.size
        return when {
            i < (n + 2) / 3 -> ReadMode.CORO
            i < (2 * n + 2) / 3 -> ReadMode.ECO
            else -> ReadMode.SOLO
        }
    }

    /** Trae en segundo plano el audio de la siguiente frase, según cómo se va a leer. */
    fun preloadNext() {
        val i = phraseIndex + 1
        val next = phrases.getOrNull(i) ?: return
        when (if (manualMode) mode else autoMode(i)) {
            ReadMode.CORO -> voice.preload(listOf(next), CHORUS_RATE)
            ReadMode.ECO -> voice.preload(echoWords(next), ECHO_RATE)
            ReadMode.SOLO -> {}
        }
    }

    fun advance(): Boolean {
        val next = phraseIndex + 1
        if (next < phrases.size) {
            phraseIndex = next
            return true
        }
        onFinish(exercise)
        return false
    }

    LaunchedEffect(phraseIndex) {
        if (!manualMode) {
            mode = autoMode(phraseIndex)
        }
    }

    LaunchedEffect(phraseIndex, mode) {
        voice.stop()
        echoIdx = 0
        listening = false
        if (mode == ReadMode.ECO) {
            // En Eco, Seri va primero: dice una palabra por cada pulso del metronomo.
            // Antes trae con la voz elegida todas las palabras de la frase (cada una se paga una sola vez)
            // para que suenen justo en el pulso; si el servidor tarda, empieza igual a los pocos segundos.
            voice.setRate(ECHO_RATE)
            preparing = true
            try {
                voice.preloadAndWait(echoWords(phrases[phraseIndex]), timeoutMs = 6000L)
            } finally {
                preparing = false
            }
            listening = true
        } else if (mode == ReadMode.CORO) {
            // Coro: Seri lee la frase despacio mientras tú la lees a la vez, como una sola voz
            voice.setRate(CHORUS_RATE)
            voice.preload(listOf(phrases[phraseIndex]))
            delay(900)
            voice.speak(phrases[phraseIndex])
        }
        // la siguiente frase se trae mientras lees esta: así empieza sin espera
        preloadNext()
    }

    LaunchedEffect(Unit) {
        // Cada frase pasa sola a la siguiente cuando termina su tiempo.
        var msInPhrase = 0L
        var lastPhrase = phraseIndex
        while (true) {
            val beatMs = 60_000L / bpm
            delay(beatMs)
            if (paused || preparing) continue
            if (listening) {
                val w = echoWords(phrases[phraseIndex])
                if (echoIdx < w.size) { voice.speak(w[echoIdx]); echoIdx += 1 } else listening = false
                pulse = (pulse + 1) % 3
                continue
            }
            if (phraseIndex != lastPhrase) {
                // Se paso de frase con el boton: empieza a contar de nuevo
                lastPhrase = phraseIndex
                msInPhrase = 0L
            }
            pulse = (pulse + 1) % 3
            if (mode != ReadMode.CORO) toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, 60)
            msInPhrase += beatMs
            // Cada frase dura segun su largo: unos 0,7 s por palabra mas 2 s, minimo 5 s
            val phraseMs = maxOf(5_000L, phrases[phraseIndex].split(" ").size * 700L + 2_000L)
            if (msInPhrase >= phraseMs) {
                msInPhrase = 0L
                advance()
                lastPhrase = phraseIndex
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Cerrar",
                tint = TextSecondary,
                modifier = Modifier.clickable { onFinish(null) }
            )
        }
        Spacer(modifier = Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            phrases.forEachIndexed { index, _ ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .background(if (index <= phraseIndex) GreenSuccess else BgCardIcon, shape = RoundedCornerShape(2.dp))
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))

        Text(friendlyName(exercise), color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            listOf(ReadMode.CORO to "Coro", ReadMode.ECO to "Eco", ReadMode.SOLO to "Solo").forEach { (m, label) ->
                Box(
                    modifier = Modifier
                        .background(if (m == mode) BlueAccent else BgCard, RoundedCornerShape(14.dp))
                        .clickable { mode = m; manualMode = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) { Text(label, color = if (m == mode) BgPage else TextSecondary, fontSize = 12.sp) }
            }
        }
        Text(mode.hint, color = TextSecondary, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
        // Seri lee contigo
        // Seri marca el pulso con un cabeceo suave; en Eco te mira cuando es tu turno
        val bob = remember { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(pulse, paused) {
            if (!paused) {
                bob.snapTo(1f)
                bob.animateTo(0f, androidx.compose.animation.core.tween(350, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            }
        }
        Seri(
            SeriPose.LEE, size = 120.dp, speech = voice,
            motion = SeriMotion(lean = bob.value * 2.2f, lift = bob.value * 0.25f, gazeY = 0.6f, gazeX = if (mode == ReadMode.ECO && !listening) 0.8f else 0f, happy = false),
            modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(BgCard, shape = RoundedCornerShape(20.dp))
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                phrases[phraseIndex],
                color = TextPrimary,
                fontSize = 19.sp,
                textAlign = TextAlign.Center
            )
        }
        Spacer(modifier = Modifier.height(20.dp))

        run {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            repeat(3) { index ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(10.dp)
                        .background(if (index == pulse) BlueAccent else BgCardIcon, shape = CircleShape)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BpmButton("-", enabled = bpm > 40) { bpm = (bpm - 5).coerceAtLeast(40) }
            Text(
                "$bpm pulsos por minuto",
                color = TextSecondary,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(150.dp)
            )
            BpmButton("+", enabled = bpm < 120) { bpm = (bpm + 5).coerceAtMost(120) }
        }
        }
        Spacer(modifier = Modifier.height(20.dp))

        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(56.dp)
                .background(BgCard, shape = RoundedCornerShape(20.dp))
                .clickable { paused = !paused },
            contentAlignment = Alignment.Center
        ) {
            Icon(if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, contentDescription = if (paused) "Seguir" else "Pausar", tint = TextSecondary)
        }
    }
}

/** Boton redondo para subir o bajar la velocidad del metronomo. */
@Composable
private fun BpmButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .background(BgCard, shape = CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (enabled) TextPrimary else BgCardIcon, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}
