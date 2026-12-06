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

    LaunchedEffect(Unit) {
        sessions = db.practiceSessionDao().getAll()
    }

    val streakDays = ProgressCalculator.getStreakDays(sessions)
    val minutesThisWeek = ProgressCalculator.getMinutesThisWeek(sessions)
    val averageSeverity = ProgressCalculator.getAverageSeverity(sessions)
    val minutesPerDay = ProgressCalculator.getMinutesPerDayLast7(sessions)
    val assessments = ProgressCalculator.getRecentAssessments(sessions)

    val achievements = listOf(
        Achievement(Icons.Filled.WaterDrop, "3 dias seguidos", "Constancia inicial desbloqueada", streakDays >= 3),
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
                        streakDays >= 3 -> "Llevas $streakDays días seguidos. Sigue así."
                        sessions.isEmpty() -> "Aquí verás cómo avanzas."
                        else -> "Cada práctica suma."
                    },
                    color = TextSecondary, fontSize = 14.sp
                )
            }
            Box(
                modifier = Modifier.size(40.dp).background(BgCard, shape = CircleShape).clickable { onOpenProfile() },
                contentAlignment = Alignment.Center
            ) {
                Icon(androidx.compose.material.icons.Icons.Outlined.PersonOutline, contentDescription = "Perfil", tint = BlueAccent, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        // Evaluación del mes: video leyendo el mismo texto, para ver cuánto mejoraste
        MonthlyEvaluationCard(sessions = sessions, onStart = onStartMonthly)
        Spacer(modifier = Modifier.height(16.dp))

        Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(streakDays.toString(), "DÍAS\nSEGUIDOS", Modifier.weight(1f))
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

