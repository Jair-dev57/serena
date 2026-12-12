package com.example.serena.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.AppDatabase
import com.example.serena.data.ExerciseEntity
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.SeriDorado
import com.example.serena.ui.components.SeriMood
import com.example.serena.ui.components.SeriPose
import com.example.serena.ui.components.SeriStage
import com.example.serena.ui.components.hapticConfirm
import com.example.serena.ui.components.hapticTick
import com.example.serena.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val LAST = 10

/**
 * Primer uso: Seri te conoce, te evalúa, arma tu plan y sellas un acuerdo contigo.
 * Pasos: 0 hola · 1 meta · 2 video · 3 cuándo · 4 cómo · 5 resultado · 6 plan · 7 tu plan · 8 firma · 9 huella · 10 listo
 */
@Composable
fun OnboardingFlow(userName: String, onDone: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val db = remember { AppDatabase.getInstance(context) }
    var page by remember { mutableStateOf(0) }
    var a by remember { mutableStateOf(Welcome.answers(context).copy(goal = null)) }
    var scanExercise by remember { mutableStateOf<ExerciseEntity?>(null) }

    LaunchedEffect(Unit) {
        scanExercise = db.exerciseDao().getAllExercises().firstOrNull { it.shortName == "Escaneo" }
    }

    // Sin tartamudez no salen las preguntas 3 y 4 (ni el nivel): del video se pasa directo a lo que noté
    val stutter = Welcome.isStutterGoal(a.goal)

    BackHandler(enabled = page in 1..9) {
        page = when {
            page == 3 -> 1
            page == 5 && !stutter -> 1
            else -> page - 1
        }
    }

    fun next() { page++ }

    // El video usa toda la pantalla
    if (page == 2) {
        val ex = scanExercise
        if (ex == null) {
            LaunchedEffect(Unit) { delay(300); if (scanExercise == null) page = if (stutter) 3 else 6 }
            Box(Modifier.fillMaxSize().background(BgPage))
        } else {
            VideoScanScreen(
                exercise = ex,
                onFinish = { page = if (stutter) 3 else 5 },
                maxSeconds = 120,
                heading = "TU VOZ HOY",
                instruction = "Hasta 2 minutos. Habla normal, sin esforzarte:",
                prompt = Welcome.VIDEO_TEXT,
                kind = com.example.serena.data.voice.VoiceStore.KIND_LIBRE
            )
        }
        return
    }

    val canGo = when (page) {
        1 -> a.goal != null
        3 -> a.hardWhen.isNotEmpty()
        4 -> a.blocks.isNotEmpty()
        else -> true
    }
    val buttonText = when (page) {
        0 -> "Empezar"
        5 -> "Armar mi plan"
        7 -> "Me gusta"
        10 -> "Ir a Inicio"
        else -> "Seguir"
    }
    // La firma y la huella tienen su propio botón
    val ownButton = page == 8 || page == 9

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(LAST) { i ->
                Box(
                    Modifier
                        .size(width = if (i == page) 20.dp else 7.dp, height = 7.dp)
                        .background(if (i <= page) BlueAccent else BgCardIcon, CircleShape)
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        AnimatedContent(
            targetState = page,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "onboarding"
        ) { p ->
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                when (p) {
                    0 -> {
                        Seri(SeriPose.HOLA, size = 240.dp, stage = SeriStage.BROTE, mood = SeriMood.NORMAL)
                        Spacer(Modifier.height(20.dp))
                        Title("Hola, soy Seri")
                        Spacer(Modifier.height(8.dp))
                        Sub("Entrena tu voz conmigo. Primero te conozco un poco: es una sola vez.")
                    }
                    1 -> {
                        Seri(SeriPose.PIENSA, size = 130.dp, stage = SeriStage.BROTE, mood = SeriMood.NORMAL)
                        Title("¿Para qué quieres entrenar tu voz?", 24)
                        Sub("Elige una. Puedes cambiarla después.", 13)
                        Spacer(Modifier.height(12.dp))
                        Welcome.GOALS.forEach { g ->
                            GoalOption(g, Welcome.GOAL_HINTS[g], a.goal == g) {
                                view.hapticTick()
                                // Si no es tartamudez, se borran respuestas viejas de esas preguntas
                                a = if (Welcome.isStutterGoal(g)) a.copy(goal = g)
                                else a.copy(goal = g, hardWhen = emptySet(), easyWhen = emptySet(), blocks = emptySet(), impact = 5, anxiety = 5)
                            }
                        }
                    }
                    3 -> {
                        Seri(SeriPose.PIENSA, size = 100.dp, stage = SeriStage.BROTE, mood = SeriMood.NORMAL)
                        Title("¿Cuándo sientes que tartamudeas más?", 22)
                        Sub("Elige todas las que apliquen", 13)
                        Spacer(Modifier.height(10.dp))
                        Chips(Welcome.HARD, a.hardWhen) { a = a.copy(hardWhen = a.hardWhen.toggle(it)) }
                        Spacer(Modifier.height(16.dp))
                        Title("¿Y cuándo menos?", 18)
                        Spacer(Modifier.height(10.dp))
                        Chips(Welcome.EASY, a.easyWhen) { a = a.copy(easyWhen = a.easyWhen.toggle(it)) }
                    }
                    4 -> {
                        Seri(SeriPose.QUIETO, size = 100.dp, stage = SeriStage.BROTE, mood = SeriMood.NORMAL)
                        Title("Cuando se bloquea, ¿qué pasa?", 22)
                        Spacer(Modifier.height(10.dp))
                        Chips(Welcome.BLOCKS, a.blocks) { a = a.copy(blocks = a.blocks.toggle(it)) }
                        Spacer(Modifier.height(16.dp))
                        Scale("¿Qué tanto te afecta en tu día?", a.impact) { view.hapticTick(); a = a.copy(impact = it) }
                        Spacer(Modifier.height(12.dp))
                        Scale("¿Cuánta ansiedad sientes al hablar?", a.anxiety) { view.hapticTick(); a = a.copy(anxiety = it) }
                    }
                    5 -> {
                        // La medición del video tarda unos segundos: se busca hasta que esté lista
                        var entry by remember { mutableStateOf<com.example.serena.data.voice.VoiceStore.Entry?>(null) }
                        var waited by remember { mutableStateOf(0) }
                        LaunchedEffect(Unit) {
                            // Se vuelve a mirar hasta que estén los gestos y el texto de Seri (o pasen ~2 minutos)
                            while (waited < 120) {
                                entry = com.example.serena.data.voice.VoiceStore
                                    .latest(context, com.example.serena.data.voice.VoiceStore.KIND_LIBRE)
                                val e = entry
                                val noServer = com.example.serena.data.DailySessionRepository(context).serverUrl.isBlank()
                                if (e != null && (!e.metrics.usable || e.text != null || (e.gestures != null && noServer))) break
                                delay(1000); waited++
                            }
                        }
                        val voice = entry?.metrics
                        Seri(SeriPose.HOLA, size = 100.dp, stage = SeriStage.BROTE, mood = SeriMood.NORMAL)
                        Title(if (stutter) "Esto fue lo que noté" else "Así suena tu voz hoy", 22)
                        Spacer(Modifier.height(12.dp))
                        if (stutter) {
                            LevelCard(Welcome.level(a, voice), Welcome.levelPosition(a, voice))
                            Text(
                                "Sale de tus respuestas (afectación ${a.impact}/10, ansiedad ${a.anxiety}/10)" +
                                    if (voice != null && voice.usable) " y de lo medido en tu video." else ".",
                                color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        if (voice == null) {
                            Text("Midiendo tu voz…", color = BlueAccent, fontSize = 13.sp)
                        } else {
                            VoiceReportBlock(voice, entry?.gestures, entry?.text, entry?.path)
                            if (entry?.gestures == null && voice.usable && waited < 120) {
                                Spacer(Modifier.height(6.dp))
                                Text("Mirando tus gestos…", color = BlueAccent, fontSize = 13.sp)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Welcome.observations(a, voice).forEach {
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                Text("●  ", color = BlueAccent, fontSize = 12.sp)
                                Text(it, color = TextPrimary, fontSize = 14.sp)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Tu video quedó guardado como punto de partida para ver cuánto mejoras en la Evaluación del mes." +
                                if (stutter) " Esto es una estimación con tus respuestas, no un diagnóstico: lo ideal es validarlo con un logopeda." else "",
                            color = TextSecondary, fontSize = 12.sp
                        )
                    }
                    6 -> {
                        Seri(SeriPose.SUAVE, size = 120.dp, stage = SeriStage.BROTE, mood = SeriMood.NORMAL)
                        Title("¿Cómo armamos tu plan?", 24)
                        Spacer(Modifier.height(14.dp))
                        PlanOption("Plan de Seri", "Seri arma tu plan con lo que me contaste y lo ajusta según cómo te va.", a.aiPlan, "RECOMENDADO") {
                            view.hapticTick(); a = a.copy(aiPlan = true)
                        }
                        Spacer(Modifier.height(8.dp))
                        PlanOption("Personalizado", "Tú eliges cuántos minutos y cuántos días.", !a.aiPlan, null) {
                            view.hapticTick(); a = a.copy(aiPlan = false)
                        }
                        if (!a.aiPlan) {
                            Spacer(Modifier.height(14.dp))
                            Text("Minutos por día", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            NumberChips(listOf(10, 15, 20), a.minutes) { a = a.copy(minutes = it) }
                            Spacer(Modifier.height(10.dp))
                            Text("Días por semana", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            NumberChips(listOf(3, 4, 5, 6), a.days) { a = a.copy(days = it) }
                        }
                    }
                    7 -> {
                        Title("Tu plan de 12 semanas", 24)
                        Sub("${Welcome.minutesFor(a)} min al día · ${Welcome.daysFor(a)} días por semana", 14)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Phase("Sem 1-3", "Calma y aire", BlueAccent, Modifier.weight(1f))
                            Phase("Sem 4-7", "Habla suave", BlueAccent, Modifier.weight(1f))
                            Phase("Sem 8-12", "Situaciones", SeriDorado, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(10.dp))
                        Welcome.weekRows(a).forEach { PlanRowView(it) }
                        Spacer(Modifier.height(8.dp))
                        Text("El resto de días, descansa. Primero lo que más te cuesta.", color = TextSecondary, fontSize = 12.sp)
                    }
                    8 -> AgreementPage(userName, a) { view.hapticConfirm(); next() }
                    9 -> SealPage { view.hapticConfirm(); next() }
                    10 -> {
                        Seri(SeriPose.HOLA, size = 230.dp, stage = SeriStage.BROTE, mood = SeriMood.NORMAL)
                        Spacer(Modifier.height(16.dp))
                        Title("¡Trato hecho!", 30)
                        Spacer(Modifier.height(8.dp))
                        Sub("Tu plan empieza hoy. Yo estaré contigo cada día.")
                    }
                }
            }
        }

        if (!ownButton) {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .background(if (canGo) BlueAccent else BgCardIcon, RoundedCornerShape(30.dp))
                    .clickable(enabled = canGo) {
                        view.hapticTick()
                        if (page == 10) {
                            Welcome.finish(context, System.currentTimeMillis())
                            view.hapticConfirm()
                            onDone()
                        } else {
                            Welcome.saveAnswers(context, a)
                            next()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(buttonText, color = if (canGo) BgPage else TextSecondary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

// ---------- Pantallas con lógica propia ----------

@Composable
private fun AgreementPage(userName: String, a: OnboardingAnswers, onSigned: () -> Unit) {
    val view = LocalView.current
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var inkLength by remember { mutableStateOf(0f) }
    val signed = inkLength > 350f

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Title("Mi acuerdo conmigo", 24)
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier.fillMaxWidth().background(BgCard, RoundedCornerShape(18.dp)).padding(14.dp)
        ) {
            Text("Yo, $userName, me comprometo a:", color = TextPrimary, fontSize = 15.sp)
            Spacer(Modifier.height(6.dp))
            Text("• Practicar ${Welcome.minutesFor(a)} minutos, ${Welcome.daysFor(a)} días a la semana.", color = TextPrimary, fontSize = 14.sp)
            Text("• Ser paciente conmigo en los días difíciles.", color = TextPrimary, fontSize = 14.sp)
            Text("• Volver a practicar si me salto un día.", color = TextPrimary, fontSize = 14.sp)
            if (a.goal != null) {
                Spacer(Modifier.height(6.dp))
                Text("Mi meta: ${a.goal}", color = TextSecondary, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("FIRMA CON TU DEDO", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            if (strokes.isNotEmpty()) {
                Text("Borrar", color = BlueAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable {
                    view.hapticTick(); strokes.clear(); inkLength = 0f
                })
            }
        }
        Spacer(Modifier.height(6.dp))
        var sinceTick by remember { mutableStateOf(0f) }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .background(BgCard, RoundedCornerShape(16.dp))
                .border(1.5.dp, if (signed) BlueAccent else BgCardIcon, RoundedCornerShape(16.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { strokes.add(listOf(it)); view.hapticTick() },
                        onDragEnd = { view.hapticTick() }
                    ) { change, _ ->
                        change.consume()
                        val last = strokes.lastIndex
                        val prev = strokes[last].last()
                        val step = (change.position - prev).getDistance()
                        strokes[last] = strokes[last] + change.position
                        inkLength += step
                        // Un "tic" muy suave cada cierto trazo, como si el papel rozara
                        sinceTick += step
                        if (sinceTick > 70f) { sinceTick = 0f; view.hapticTick() }
                    }
                }
        ) {
            strokes.forEach { pts ->
                if (pts.size > 1) {
                    val path = Path().apply {
                        moveTo(pts[0].x, pts[0].y)
                        pts.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(path, Color(0xFFEDEDED), style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Se guarda solo en tu teléfono.", color = TextSecondary, fontSize = 12.sp)
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .background(if (signed) BlueAccent else BgCardIcon, RoundedCornerShape(30.dp))
                .clickable(enabled = signed) { onSigned() },
            contentAlignment = Alignment.Center
        ) {
            Text("Firmar", color = if (signed) BgPage else TextSecondary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun SealPage(onSealed: () -> Unit) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf(0f) }
    var pressing by remember { mutableStateOf(false) }
    val date = remember { SimpleDateFormat("d 'de' MMMM 'de' yyyy", Locale("es")).format(Date()) }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Title("Pon tu huella para sellarlo", 24)
        Spacer(Modifier.height(8.dp))
        Sub("Es tu promesa contigo. Mantén el dedo sobre la huella hasta que se llene.", 14)
        Spacer(Modifier.height(24.dp))
        // Huella simulada: no usa el sensor del teléfono, así funciona en cualquier celular
        Box(
            modifier = Modifier
                .size(190.dp)
                .pointerInput(Unit) {
                    detectTapGestures(onPress = {
                        pressing = true
                        val job = scope.launch {
                            val steps = 14
                            for (i in 1..steps) {
                                delay(120)
                                progress = i / steps.toFloat()
                                view.hapticTick()
                            }
                            view.hapticConfirm()
                            onSealed()
                        }
                        tryAwaitRelease()
                        job.cancel()
                        pressing = false
                        progress = 0f
                    })
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(Color(0xFF1B1E1D))
                drawCircle(BgCardIcon, style = Stroke(width = 8f))
                drawArc(
                    color = BlueAccent,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    style = Stroke(width = 8f, cap = StrokeCap.Round)
                )
            }
            Icon(
                Icons.Filled.Fingerprint,
                contentDescription = "Mantén presionado",
                tint = if (pressing) BlueAccent else TextSecondary,
                modifier = Modifier.size(104.dp)
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            if (pressing) "Sigue así…" else "Mantén presionado",
            color = if (pressing) BlueAccent else TextSecondary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(18.dp))
        Column(
            Modifier.fillMaxWidth().background(BgCard, RoundedCornerShape(20.dp)).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Acuerdo firmado", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(date, color = TextSecondary, fontSize = 13.sp)
        }
    }
}

// ---------- Piezas pequeñas ----------

private fun Set<String>.toggle(item: String) = if (item in this) this - item else this + item

@Composable
private fun Title(text: String, size: Int = 28) =
    Text(text, color = TextPrimary, fontSize = size.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, lineHeight = (size + 4).sp)

@Composable
private fun Sub(text: String, size: Int = 16) =
    Text(text, color = TextSecondary, fontSize = size.sp, textAlign = TextAlign.Center)

@Composable
private fun GoalOption(text: String, hint: String?, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .background(if (selected) BlueAccent.copy(alpha = 0.18f) else BgCard, RoundedCornerShape(18.dp))
            .border(1.5.dp, if (selected) BlueAccent else BgCard, RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Column {
            Text(text, color = if (selected) BlueAccent else TextPrimary, fontSize = 16.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
            if (hint != null) Text(hint, color = TextSecondary, fontSize = 12.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(items: List<String>, selected: Set<String>, onToggle: (String) -> Unit) {
    val view = LocalView.current
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        items.forEach { t ->
            val on = t in selected
            Box(
                modifier = Modifier
                    .background(if (on) BlueAccent.copy(alpha = 0.18f) else BgCard, RoundedCornerShape(999.dp))
                    .border(1.5.dp, if (on) BlueAccent else BgCardIcon, RoundedCornerShape(999.dp))
                    .clickable { view.hapticTick(); onToggle(t) }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Text(t, color = if (on) BlueAccent else TextPrimary, fontSize = 14.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun NumberChips(options: List<Int>, selected: Int, onPick: (Int) -> Unit) {
    val view = LocalView.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        options.forEach { n ->
            val on = n == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(if (on) BlueAccent.copy(alpha = 0.18f) else BgCard, RoundedCornerShape(14.dp))
                    .border(1.5.dp, if (on) BlueAccent else BgCardIcon, RoundedCornerShape(14.dp))
                    .clickable { view.hapticTick(); onPick(n) }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("$n", color = if (on) BlueAccent else TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Scale(label: String, value: Int, onPick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
            for (i in 1..10) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .background(if (i <= value) BlueAccent else BgCard, RoundedCornerShape(8.dp))
                        .clickable { onPick(i) }
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("casi nada", color = TextSecondary, fontSize = 11.sp)
            Text("muchísimo", color = TextSecondary, fontSize = 11.sp)
        }
    }
}

@Composable
private fun LevelCard(level: String, position: Float) {
    val color = when (level) { "Leve" -> BlueAccent; "Moderado" -> SeriDorado; else -> Color(0xFFE0704F) }
    Column(Modifier.fillMaxWidth().background(BgCard, RoundedCornerShape(22.dp)).padding(16.dp)) {
        Text("NIVEL ESTIMADO", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(level, color = color, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().height(16.dp)) {
            Box(
                Modifier.fillMaxWidth().height(10.dp).align(Alignment.Center)
                    .background(Brush.horizontalGradient(listOf(BlueAccent, SeriDorado, Color(0xFFE0704F))), RoundedCornerShape(5.dp))
            )
            Box(
                Modifier.offset(x = maxWidth * position - 3.dp).width(6.dp).fillMaxHeight()
                    .background(Color.White, RoundedCornerShape(3.dp))
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("leve", color = TextSecondary, fontSize = 11.sp)
            Text("moderado", color = TextSecondary, fontSize = 11.sp)
            Text("severo", color = TextSecondary, fontSize = 11.sp)
        }
    }
}

@Composable
private fun PlanOption(title: String, sub: String, selected: Boolean, tag: String?, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (selected) BlueAccent.copy(alpha = 0.14f) else BgCard, RoundedCornerShape(20.dp))
            .border(1.5.dp, if (selected) BlueAccent else BgCardIcon, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            if (tag != null) {
                Spacer(Modifier.width(8.dp))
                Text(tag, color = Color(0xFF2A1F00), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.background(SeriDorado, RoundedCornerShape(999.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(sub, color = TextSecondary, fontSize = 13.sp)
    }
}

@Composable
private fun Phase(weeks: String, name: String, color: Color, modifier: Modifier) {
    Column(
        modifier.background(BgCard, RoundedCornerShape(12.dp)).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(weeks, color = color, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
        Text(name, color = TextSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun PlanRowView(row: PlanRow) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).background(BgCard, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(30.dp).background(BlueAccent.copy(alpha = 0.2f), CircleShape), contentAlignment = Alignment.Center) {
            Text(row.day, color = BlueAccent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.width(10.dp))
        Text(row.text, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}
