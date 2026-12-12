package com.example.serena.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.SeriPose
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.data.AppDatabase
import com.example.serena.data.PracticeSessionEntity
import com.example.serena.data.ProgressCalculator
import com.example.serena.ui.theme.*

private data class Achievement(val icon: androidx.compose.ui.graphics.vector.ImageVector, val title: String, val subtitle: String, val unlocked: Boolean)

@Composable
fun ProgressScreen(onOpenJournal: () -> Unit, onStartMonthly: () -> Unit = {}, onOpenProfile: () -> Unit = {}) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getInstance(context) }
    var sessions by remember { mutableStateOf(listOf<PracticeSessionEntity>()) }

    var blockEntries by remember { mutableStateOf(listOf<com.example.serena.data.BlockEntryEntity>()) }
    LaunchedEffect(Unit) {
        sessions = db.practiceSessionDao().getAll()
        blockEntries = db.blockEntryDao().getAll()
    }

    val streakDays = ProgressCalculator.getStreakDays(sessions)
    val minutesThisWeek = ProgressCalculator.getMinutesThisWeek(sessions)
    val averageSeverity = ProgressCalculator.getAverageSeverity(sessions)
    val minutesPerDay = ProgressCalculator.getMinutesPerDayLast7(sessions)
    val assessments = ProgressCalculator.getRecentAssessments(sessions)

    val achievements = listOf(
        Achievement(Icons.Filled.WaterDrop, "3 días de práctica", "Constancia inicial desbloqueada", streakDays >= 3),
        Achievement(Icons.Filled.Mic, "Primera conversacion", "Completaste tu primer ejercicio de habla", sessions.isNotEmpty()),
        Achievement(Icons.Filled.DarkMode, "10 sesiones totales", "Ya llevas 10 practicas en Serena", sessions.size >= 10),
        // Trofeo: meses en que Seri llegó a Súper Seri (20 días o más de práctica)
        ProgressCalculator.superMonths(sessions).let { months ->
            Achievement(
                Icons.Filled.EmojiEvents,
                if (months == 1) "Súper Seri: 1 mes" else "Súper Seri: $months meses",
                "Meses con 20 días o más de práctica",
                months > 0
            )
        }
    ).filter { it.unlocked }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        // Cabecera con Seri: te dice en una frase cómo vas
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Tu progreso", color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        streakDays >= 3 -> "Llevas $streakDays días de práctica. Sigue así."
                        sessions.isEmpty() -> "Aquí verás cómo avanzas."
                        else -> "Cada práctica suma."
                    },
                    color = TextSecondary, fontSize = 14.sp
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        // Evaluación del mes: video leyendo el mismo texto, para ver cuánto mejoraste
        MonthlyEvaluationCard(sessions = sessions, onStart = onStartMonthly)
        Spacer(modifier = Modifier.height(16.dp))

        Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(streakDays.toString(), "DÍAS DE\nPRÁCTICA", Modifier.weight(1f))
            StatCard(minutesThisWeek.toString(), "MINUTOS\nESTA SEMANA", Modifier.weight(1f))
            StatCard(
                averageSeverity?.let { String.format(java.util.Locale.US, "%.1f", it) } ?: "-",
                "TARTAMUDEZ\n(0 A 9)",
                Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))


        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .background(BgCard, shape = RoundedCornerShape(24.dp))
                .padding(16.dp)
        ) {
            Text("Minutos por día", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(10.dp))
            BarChart(data = minutesPerDay, modifier = Modifier.fillMaxWidth().weight(1f))
        }
        Spacer(modifier = Modifier.height(16.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .background(BgCard, shape = RoundedCornerShape(24.dp))
                .padding(16.dp)
        ) {
            Text("Tu autoevaluación en las últimas prácticas", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(10.dp))
            if (assessments.size < 2) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        "Cuando termines dos practicas con autoevaluacion, aqui veras tu tartamudez y tu ansiedad.",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                AssessmentChart(
                    severity = assessments.map { it.severity ?: 0 },
                    anxiety = assessments.map { it.anxiety ?: 0 },
                    modifier = Modifier.fillMaxWidth().weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LegendItem(BlueAccent, "Tartamudez 0 a 9")
                LegendItem(OrangeStreak, "Ansiedad 0 a 10")
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        if (achievements.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BgCard, shape = RoundedCornerShape(24.dp))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Todavía no tienes logros. Sigue practicando para desbloquear el primero.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                achievements.forEach { achievement ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(BgCard, shape = RoundedCornerShape(24.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(BgCardIcon, shape = CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(achievement.icon, contentDescription = null, tint = BlueAccent, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(achievement.title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(achievement.subtitle, color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // ¿Estás mejorando? Al final: comparación honesta de dos semanas contra las dos anteriores
        Spacer(modifier = Modifier.height(16.dp))
        HonestTrendCard(
            trend = ProgressCalculator.trend(sessions),
            missions = ProgressCalculator.missionsLast30(blockEntries)
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun StatCard(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(BgCard, shape = RoundedCornerShape(20.dp))
            .padding(vertical = 16.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(value, color = TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(label, color = TextSecondary, fontSize = 10.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun BarChart(data: List<Pair<String, Int>>, modifier: Modifier = Modifier) {
    val maxValue = (data.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1).toFloat()
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        data.forEach { (label, minutes) ->
            val isPeak = minutes.toFloat() == maxValue && minutes > 0
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight((minutes / maxValue).coerceIn(0.02f, 1f))
                        .background(if (isPeak) OrangeStreak else BlueAccent, shape = RoundedCornerShape(3.dp))
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(label, color = TextSecondary, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun LegendItem(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.width(12.dp).height(3.dp).background(color, shape = RoundedCornerShape(2.dp)))
        Spacer(modifier = Modifier.width(5.dp))
        Text(label, color = TextSecondary, fontSize = 10.sp)
    }
}

/**
 * Dos lineas en la misma grafica: tartamudez (escala 0 a 9) y ansiedad (escala 0 a 10).
 * Cada una usa su escala fija para que un dia malo se vea igual de alto siempre.
 */
@Composable
private fun AssessmentChart(severity: List<Int>, anxiety: List<Int>, modifier: Modifier = Modifier) {
    val severityColor = BlueAccent
    val anxietyColor = OrangeStreak
    val gridColor = BgCardIcon

    androidx.compose.foundation.Canvas(modifier = modifier) {
        val count = maxOf(severity.size, anxiety.size)
        if (count < 2) return@Canvas
        val top = size.height * 0.05f
        val usable = size.height * 0.9f
        val stepX = size.width / (count - 1)

        // Lineas guia en 0, la mitad y el maximo
        listOf(0f, 0.5f, 1f).forEach { f ->
            val y = top + usable * (1f - f)
            drawLine(gridColor, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), strokeWidth = 1f)
        }

        fun drawSeries(values: List<Int>, max: Float, color: androidx.compose.ui.graphics.Color) {
            val points = values.mapIndexed { index, v ->
                androidx.compose.ui.geometry.Offset(stepX * index, top + usable * (1f - v / max))
            }
            val path = androidx.compose.ui.graphics.Path().apply {
                points.forEachIndexed { index, p -> if (index == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
            }
            drawPath(
                path = path,
                color = color,
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = 4f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round
                )
            )
            drawCircle(color = color, radius = 6f, center = points.last())
        }

        drawSeries(anxiety, 10f, anxietyColor)
        drawSeries(severity, 9f, severityColor)
    }
}



/**
 * Progreso honesto: no inventa mejoras. Compara lo que TÚ calificaste (tartamudez 0 a 9, ansiedad 0 a 10)
 * en las últimas 2 semanas con las 2 anteriores, y solo habla de cambio si hay al menos 3 prácticas en cada una.
 */
@Composable
private fun HonestTrendCard(trend: ProgressCalculator.Trend, missions: Pair<Int, Int>) {
    fun change(now: Double?, before: Double?, what: String): String {
        if (now == null || before == null) return ""
        val d = now - before
        return when {
            kotlin.math.abs(d) < 0.5 -> "$what: igual que antes (${"%.1f".format(java.util.Locale.US, now)})."
            d < 0 -> "$what: bajó ${"%.1f".format(java.util.Locale.US, -d)} puntos, de ${"%.1f".format(java.util.Locale.US, before)} a ${"%.1f".format(java.util.Locale.US, now)}."
            else -> "$what: subió ${"%.1f".format(java.util.Locale.US, d)} puntos, de ${"%.1f".format(java.util.Locale.US, before)} a ${"%.1f".format(java.util.Locale.US, now)}."
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth().background(BgCard, shape = RoundedCornerShape(24.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("¿Estás mejorando?", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        if (!trend.enough) {
            // Todavía no hay base para comparar: un mensaje corto y amable, sin números confusos
            Text("Aún es pronto para comparar. Sigue practicando y calificando cómo te fue: en unas semanas verás aquí tu cambio.", color = TextSecondary, fontSize = 13.sp)
        } else {
            Text(change(trend.severityNow, trend.severityBefore, "Tartamudez"), color = TextPrimary, fontSize = 14.sp)
            Text(change(trend.anxietyNow, trend.anxietyBefore, "Ansiedad"), color = TextPrimary, fontSize = 14.sp)
            Text("Un día malo no es un retroceso: mira varias semanas seguidas.", color = TextSecondary, fontSize = 12.sp)
        }
        if (missions.first > 0) {
            Text(
                "Misiones de la vida real este mes: ${missions.first} hechas, ${missions.second} te salieron bien.",
                color = TextPrimary, fontSize = 14.sp
            )
        }
        if (trend.enough) Text("Sale de lo que tú calificas, no mide tu voz.", color = TextSecondary, fontSize = 11.sp)
    }
}


/** Mis palabras difíciles: resumen corto en el diario; ver, quitar y agregar se hace en una pantalla aparte. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun HardWordsCard() {
    val context = LocalContext.current
    var words by remember { mutableStateOf(com.example.serena.data.HardWords.all(context)) }
    var editing by remember { mutableStateOf(false) }
    var pickRecord by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0) }
    var recording by remember { mutableStateOf(0) } // 0 cerrado, 1 de a una, 2 mezcladas, 3 frases, 4 lectura rápida
    val pattern = com.example.serena.data.HardWords.pattern(context).take(3)
    Column(
        modifier = Modifier.fillMaxWidth().background(BgCard, shape = RoundedCornerShape(24.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Mis palabras difíciles", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(
            if (words.isEmpty()) "Aún no tienes ninguna."
            else "${words.size} palabras" + if (words.size >= 5 && pattern.isNotEmpty()) " · sobre todo " + pattern.joinToString(", ") { it.first } else "",
            color = TextSecondary, fontSize = 14.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Box(
                Modifier.weight(1f).background(BgCardIcon, RoundedCornerShape(16.dp)).clickable { editing = true }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) { Text("Ver y agregar", color = BlueAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
            if (words.isNotEmpty()) Box(
                Modifier.weight(1f).background(BlueAccent, RoundedCornerShape(16.dp)).clickable { pickRecord = !pickRecord }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Mic, contentDescription = null, tint = BgPage, modifier = Modifier.size(18.dp))
                    Text("Grabar", color = BgPage, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        com.example.serena.ui.components.TrainingCounter(plain = true, refresh = tick)
        Text("Exportar para entrenar", color = BlueAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clickable {
                val n = com.example.serena.data.voice.TrainingExport.export(context)
                android.widget.Toast.makeText(context, if (n != null) "Guardado en Descargas: $n" else "No pude exportar", android.widget.Toast.LENGTH_LONG).show()
            }.padding(vertical = 2.dp))
    }

    if (pickRecord) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { pickRecord = false }) {
            Column(
                Modifier.fillMaxWidth().background(BgCard, RoundedCornerShape(24.dp)).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("¿Cómo quieres grabar?", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                listOf(
                    Triple(1, "De a una", "Una palabra a la vez. Lo más fácil."),
                    Triple(2, "Mezcladas", "Tres palabras seguidas y rápido."),
                    Triple(3, "Frases completas", "Frases de la vida real. Lo más difícil."),
                    Triple(4, "Lectura rápida (para entrenar)", "Frases con P, T, B y K que aparecen de sorpresa. Léelas rápido.")
                ).forEach { (mode, title, desc) ->
                    Column(
                        Modifier.fillMaxWidth().background(BgCardIcon, RoundedCornerShape(16.dp))
                            .clickable { recording = mode; pickRecord = false }.padding(14.dp)
                    ) {
                        Text(title, color = BlueAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(desc, color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }
    }

    if (recording != 0) {
        val prompts = remember(recording) {
            val ws = words.map { it.first }
            when (recording) {
                2 -> ws.shuffled().chunked(3).filter { it.size >= 2 }.map { it.joinToString(" · ") }
                3 -> {
                    // Las frases con más palabras de tus sonidos (y de tus palabras) van primero
                    val sounds = com.example.serena.data.HardWords.pattern(context).take(3).map { it.first }.toSet()
                    val mine = ws.toSet()
                    HARD_PHRASES.sortedByDescending { f ->
                        f.split(" ").map { com.example.serena.data.HardWords.normalize(it) }
                            .count { it in mine || com.example.serena.data.HardWords.soundOf(it) in sounds }
                    }.take(30)
                }
                4 -> QUICK_READ_PHRASES.shuffled().take(30)
                else -> ws
            }
        }
        WordRecorderDialog(prompts, mixed = recording == 2, phrases = recording == 3, quick = recording == 4) { recording = 0; tick++; words = com.example.serena.data.HardWords.all(context) }
    }

    if (editing) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { editing = false; words = com.example.serena.data.HardWords.all(context) },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(Modifier.fillMaxSize().background(BgPage).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Mis palabras difíciles", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Listo", color = BlueAccent, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { editing = false; words = com.example.serena.data.HardWords.all(context) }.padding(8.dp))
                }
                Text("Toca una palabra para agregarla (azul) o quitarla.", color = TextSecondary, fontSize = 13.sp)
                val have = words.map { it.first }.toSet()
                val extras = words.map { it.first }.filter { w -> SUGGESTED_HARD_WORDS.none { g -> g.second.any { com.example.serena.data.HardWords.normalize(it) == w } } }
                val seen = mutableSetOf<String>()
                val groups = (if (extras.isEmpty()) SUGGESTED_HARD_WORDS else SUGGESTED_HARD_WORDS + ("Otras mías" to extras))
                    .map { (g, l) -> g to l.filter { w -> seen.add(com.example.serena.data.HardWords.normalize(w)) } }
                    .filter { it.second.isNotEmpty() }
                groups.forEach { (group, list) ->
                    Text(group, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        list.forEach { w ->
                            val on = com.example.serena.data.HardWords.normalize(w) in words.map { it.first }.toSet()
                            Box(
                                modifier = Modifier
                                    .background(if (on) BlueAccent else BgCardIcon, RoundedCornerShape(14.dp))
                                    .clickable {
                                        if (on) com.example.serena.data.HardWords.remove(context, w)
                                        else com.example.serena.data.HardWords.add(context, listOf(w))
                                        words = com.example.serena.data.HardWords.all(context)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) { Text(w, color = if (on) BgPage else TextPrimary, fontSize = 14.sp) }
                        }
                    }
                }
            }
        }
    }
}

/** Palabras que suelen costar, por sonido: tú eliges las tuyas. Sin repetidas. */
private val SUGGESTED_HARD_WORDS = listOf(
    "Empiezan con P" to listOf("pero", "porque", "pedir", "pagar", "problema", "película", "perdón", "puedo", "producto", "para", "pues", "poder", "preguntar", "precio", "pregunta", "plata", "persona", "parque", "pasar", "paciente", "presentar", "proyecto", "permiso", "por favor", "pronto", "paquete", "pedido", "pensar", "primero", "pueblo"),
    "Empiezan con T" to listOf("teléfono", "tarjeta", "trabajo", "tiempo", "también", "tengo", "tienda", "turno", "todo", "tarde", "tarea", "tema", "temprano", "tomar", "trabajar", "tranquilo", "tratar", "traer", "tercero", "tío", "título", "terminar", "transferencia", "tutor"),
    "Empiezan con K (c, qu, k)" to listOf("cuenta", "cédula", "cuando", "compañero", "cómo", "quiero", "casa", "colegio", "cuánto", "carro", "calle", "cita", "claro", "clase", "comprar", "correo", "contrato", "consulta", "carrera", "cliente", "completo", "condición", "coger", "cambio", "caja", "qué", "quién", "quisiera", "cumpleaños", "código"),
    "Empiezan con B o V" to listOf("buenos", "bueno", "banco", "buscar", "vender", "voy", "bastante", "buenas", "bien", "barrio", "bolsa", "boleta", "billete", "botella", "vamos", "ventana", "viaje", "verdad", "vivir", "valor", "visita", "vecino", "vuelta", "venir", "vendedor"),
    "Empiezan con D" to listOf("dirección", "documento", "dinero", "domicilio", "disculpe", "decir", "después", "día", "dónde", "donde", "dato", "deuda", "descuento", "devolver", "desayuno", "dolor", "doctor", "departamento", "diferente", "dudas", "debo", "dejar", "dos", "derecho"),
    "Empiezan con G" to listOf("gracias", "gusto", "grande", "guardar", "general", "gerente", "gasto", "ganar", "grupo", "gratis", "garantía", "guía", "gente", "gestión", "gripa", "gol"),
    "Empiezan con F, J, H" to listOf("favor", "factura", "familia", "fecha", "fin", "formulario", "fila", "firmar", "jefe", "jueves", "jugar", "juntos", "hablar", "hacer", "hola", "horario", "hospital", "hora", "hermano", "historia", "hoja"),
    "Empiezan con M, N o S" to listOf("mucho", "momento", "mañana", "nombre", "número", "necesito", "señor", "servicio", "solicitud", "mensaje", "medio", "mesa", "miércoles", "mamá", "mercado", "minuto", "más", "nada", "negocio", "nunca", "nuevo", "noche", "normal", "saber", "semana", "sábado", "seguro", "salir", "sistema", "solo", "soy"),
    "Empiezan con L o R" to listOf("libro", "luego", "llamar", "llegar", "lugar", "lunes", "listo", "lista", "local", "llave", "reunión", "respuesta", "resultado", "recibo", "reserva", "registro", "regalo", "repetir", "rápido", "revisar", "restaurante", "recoger", "reclamo"),
    "Empiezan con vocal" to listOf("aló", "así", "ahora", "es", "usted", "entrevista", "ayuda", "ocupado", "empresa", "estudiar", "entonces", "oficina", "otro", "igual", "información", "inscripción", "interesa", "aquí", "allá", "ayer", "año", "abrir", "apellido", "adelante", "ustedes", "entregar", "evento", "examen"),
    "Frases cortas de llamadas" to listOf("quisiera pedir una cita", "buenas tardes", "mi nombre es", "con quién hablo", "me puede ayudar", "un momento por favor", "cuánto cuesta", "a qué hora abren", "necesito hablar con", "gracias por su ayuda", "perdón, no entendí", "me repite por favor"),
    "Nombres, lugares y datos" to listOf("Colombia", "Computadora", "Medellín", "Bogotá", "mi nombre", "mi cédula", "mi número", "mi dirección", "mi correo", "Cartagena", "Cali", "Barranquilla", "Bucaramanga", "mi apellido", "mi teléfono", "mi edad", "mi barrio", "mi trabajo")
)

/** Frases de la vida real para grabar: llamadas, tienda, trabajo, familia. */
private val HARD_PHRASES = listOf(
    "Buenas tardes, quisiera pedir una cita para mañana",
    "Mi nombre es Jair y quiero hacer una pregunta",
    "Perdón, ¿me puede repetir el precio, por favor?",
    "Necesito pagar la cuenta con tarjeta",
    "¿Cuánto cuesta el producto que está en la vitrina?",
    "Quiero cambiar este pedido por otro, pero no tengo la factura",
    "Buenos días, me comunica con el gerente, por favor",
    "Tengo un problema con mi cuenta del banco",
    "¿A qué hora abren la tienda el sábado?",
    "Te llamo para preguntarte si puedes venir temprano",
    "Voy a trabajar toda la tarde en el proyecto",
    "Pásame el teléfono de tu compañero, por favor",
    "Quiero pedir una pizza grande para el domicilio",
    "Mi cédula es la que aparece en el documento",
    "Disculpe, ¿dónde queda la oficina de pagos?",
    "Pienso que podemos terminar la tarea para el jueves",
    "Cuando llegue a casa te cuento todo con calma",
    "Perdón por la tardanza, tuve un problema en el camino",
    "Compré un carro pequeño para ir al colegio",
    "Tengo cita con el doctor a las cuatro de la tarde",
    "Gracias por su paciencia, ya le paso con el jefe",
    "Quiero hablar con alguien de servicio al cliente",
    "¿Puedo dejarle un mensaje para que me devuelva la llamada?",
    "Bueno, pues, creo que tiene razón en lo que dice",
    "Por favor, necesito el recibo con mi nombre completo",
    "Tomé el bus para llegar temprano a la reunión",
    "Les cuento que terminé el trabajo con tiempo",
    "Mi dirección es calle cuarenta con carrera diez",
    "Perdone, ¿tiene este producto en otro color?",
    "Cuando pueda, me confirma el turno para la consulta",
    "Buenas noches, tengo una reserva para cuatro personas",
    "Quiero presentarme: soy Jair, mucho gusto",
    "Mañana a primera hora paso por el banco a pagar",
    "Perdón, creo que me equivoqué de número",
    "Todavía tengo una duda sobre el contrato",
    "Puedo explicarle el problema en un momento, si quiere",
    "Compramos pan, queso y café para el desayuno",
    "Cuando termine la clase, te busco en la cafetería",
    "Tengo que pedir permiso para salir temprano del trabajo",
    "Pagué con tarjeta, pero el cobro salió dos veces"
)

/**
 * Lectura rápida para entrenar el detector: frases llenas de P, T, B y K al inicio, palabras largas,
 * números y datos. Se leen rápido y sin técnicas, para que los bloqueos y repeticiones salgan de verdad.
 */
private val QUICK_READ_PHRASES = listOf(
    "Pedro pidió permiso para pagar la pizza",
    "Tengo turno temprano el martes en la tienda",
    "Busco el banco de Bogotá en la calle tercera",
    "Compré café, queso y pan para la casa",
    "¿Puedo pagar con tarjeta o tiene que ser en efectivo?",
    "Perdón, ¿cuánto cuesta el paquete completo?",
    "Te paso el teléfono de la profesora Patricia",
    "Buenas tardes, busco a la persona encargada de compras",
    "Por favor, pásame la cuenta de cobro del contrato",
    "Quiero cancelar la cita del próximo jueves",
    "Tomás trajo tres tortas para la tarde",
    "Pablo puso el plato en la puerta del patio",
    "Carlos compró un carro color café",
    "Benito bebe batido de banano en el bus",
    "Mi número de cédula es uno, cero, cuatro, siete, dos, ocho",
    "Mi teléfono es tres, uno, cero, dos, cinco, siete, nueve",
    "La dirección es carrera catorce número treinta y dos",
    "Pagué ciento cuarenta y cinco mil pesos",
    "Quedamos a las cuatro y cuarto en el parque",
    "El pedido llega el treinta de diciembre",
    "Buenos días, ¿con quién tengo el gusto?",
    "Perdón, ¿me puede repetir el código postal?",
    "Tengo un problema con la transferencia de ayer",
    "Quisiera confirmar la reserva para cuatro personas",
    "¿Cuándo puedo pasar por el certificado?",
    "Cuéntame cómo te fue con el proyecto",
    "Presento el trabajo del colegio el próximo lunes",
    "Pienso preguntarle al profesor por la tarea",
    "Bueno, pues, también te puedo prestar el computador",
    "Tranquilo, te devuelvo la plata pasado mañana",
    "Prefiero comprar productos baratos en la plaza",
    "Te propongo tomar un taxi para llegar puntual",
    "¿Ya pusiste la batería del celular a cargar?",
    "Para pedir el préstamo traigo la cédula y el recibo",
    "Combinaron bien la presentación con el contrato",
    "Pídele a tu compañero que te pase el correo",
    "Trabajé todo el día en el computador de la oficina",
    "Cuando termine la película te paso a buscar",
    "Quiero que me cambien la camiseta por una talla más pequeña",
    "Tengo que tomar el bus de las cinco y treinta",
    "Buenas noches, llamo por el producto que compré ayer",
    "Por la tarde paso a pagar la tarjeta de crédito",
    "Tres tristes tigres tragaban trigo en un trigal",
    "Pepe pide pan, pero Paco prefiere papas",
    "Caco compra cocos y Coco come caquis",
    "Bárbara barre bien la baranda del balcón",
    "Particularmente prefiero participar el próximo período",
    "La comunicación con la compañía fue complicada",
    "Necesito la constancia de pago para la transferencia",
    "Problemas técnicos con la plataforma de pagos",
    "Mi nombre es Jair, ¿con quién hablo?",
    "Perdón, ¿podría hablar un poquito más despacio?",
    "Tengo treinta y tantos pendientes para el jueves",
    "¿Cuánto tiempo tarda el trámite?",
    "Te cuento que conseguí trabajo en una tienda",
    "Pásate por la panadería y compra pan tostado",
    "Quiero participar en la capacitación de computadores",
    "Busco un buen precio para un boleto a Barranquilla",
    "Compañero, ¿me colabora con la caja, por favor?"
)
