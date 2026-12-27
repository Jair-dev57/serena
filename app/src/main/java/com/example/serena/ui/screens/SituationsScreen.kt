package com.example.serena.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.MenuBook
import com.example.serena.ui.components.GroupCard
import com.example.serena.ui.components.GroupLine
import com.example.serena.ui.components.GroupTitle
import com.example.serena.ui.components.NavRow
import com.example.serena.ui.components.RowIcon
import com.example.serena.ui.components.ScreenTitle
import com.example.serena.ui.components.Seri
import com.example.serena.ui.components.SeriPose
import com.example.serena.ui.theme.*

/** Una situacion real para ensayar: lo que vas a decir, paso a paso. */
data class Situation(
    val title: String,
    val description: String,
    /** Lo que dices en cada turno; se muestra como en Conversacion guiada y se graba. */
    val lines: List<String>
)

/** Las 8 situaciones del diseno de la v1. Mas adelante las ordenaras de menor a mayor miedo. */
val defaultSituations = listOf(
    Situation(
        "Preguntar una dirección", "Con alguien en la calle",
        listOf("Disculpe, como llego a la estacion mas cercana?", "Esta lejos caminando?", "Muchas gracias, que tenga buen dia.")
    ),
    Situation(
        "Comprar en la panaderia", "Pedir y pagar en el mostrador",
        listOf("Buenos dias, me regala cuatro panes, por favor.", "Cuanto le debo?", "Aqui tiene, gracias.")
    ),
    Situation(
        "Pedir en un restaurante", "Ordenar tu comida y pedir la cuenta",
        listOf("Hola, quisiera el almuerzo del dia, por favor.", "Que bebidas tienen?", "Me trae la cuenta, por favor?")
    ),
    Situation(
        "Presentarte a alguien", "Decir tu nombre y algo de ti",
        listOf("Hola, mucho gusto, me llamo Jair.", "Trabajo en tecnologia y me gusta programar.", "Y tu, a que te dedicas?")
    ),
    Situation(
        "Llamar al médico", "Pedir una cita por telefono",
        listOf("Buenas, quisiera pedir una cita con medicina general.", "Mi nombre completo es...", "Me sirve el jueves en la tarde.")
    ),
    Situation(
        "Llamar a atención al cliente", "Explicar un problema",
        listOf("Hola, llamo porque tengo un problema con mi factura.", "Me cobraron dos veces el mismo mes.", "Que debo hacer para que me devuelvan el dinero?")
    ),
    Situation(
        "Dar tu opinión en una reunión", "Hablar frente a varias personas",
        listOf("Quisiera agregar algo sobre ese punto.", "Creo que podriamos probar primero con un grupo pequeno.", "Asi vemos si funciona antes de hacerlo en grande.")
    ),
    Situation(
        "Entrevista de trabajo", "Contar quien eres y que sabes hacer",
        listOf("Buenos dias, gracias por recibirme.", "Hablame de ti: tengo experiencia desarrollando apps.", "Me interesa este cargo porque quiero seguir aprendiendo.")
    )
)

@Composable
fun SituationsScreen(onStart: (Situation) -> Unit, onOpenJournal: () -> Unit = {}) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var blocks by remember { mutableStateOf(0) }
    var topWords by remember { mutableStateOf(listOf<String>()) }
    var hardCount by remember { mutableStateOf(mapOf<String, Int>()) }
    LaunchedEffect(Unit) {
        val all = com.example.serena.data.AppDatabase.getInstance(context).blockEntryDao().getAll()
        blocks = all.size
        // Cuenta las notas medias o fuertes de cada situacion
        hardCount = all.filter { it.intensity != com.example.serena.data.BlockIntensity.LEVE }
            .groupingBy { it.situation }.eachCount()
        topWords = all.filter { it.word.isNotBlank() }.groupBy { it.word.lowercase() }.entries.sortedByDescending { it.value.size }.take(3).map { it.key }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                ScreenTitle("Situaciones", "Ensaya antes de vivirlo")
            }
            Seri(SeriPose.MICROFONO, size = 84.dp)
        }
        Spacer(modifier = Modifier.height(16.dp))

        // Las que mas te han costado (segun tu diario) van primero
        val ordered = remember(hardCount) {
            defaultSituations.sortedByDescending { hardCount[it.title] ?: 0 }
        }
        LazyColumn {
            // Mi diario: notas y palabras difíciles
            item {
                GroupCard {
                    NavRow(
                        Icons.Filled.MenuBook, "Mi diario",
                        when {
                            blocks == 0 -> "Cómo te sientes y tus palabras"
                            topWords.isEmpty() -> "$blocks ${if (blocks == 1) "nota" else "notas"}"
                            else -> "$blocks ${if (blocks == 1) "nota" else "notas"} · " + topWords.joinToString(", ")
                        },
                        onClick = onOpenJournal
                    )
                }
            }
            item {
                GroupTitle("Ensayar")
                GroupCard {
                    ordered.forEachIndexed { i, situation ->
                        if (i > 0) GroupLine()
                        val hard = (hardCount[situation.title] ?: 0) > 0
                        NavRow(
                            title = situation.title,
                            subtitle = if (hard) "Te ha costado" else situation.description,
                            subtitleColor = if (hard) AmberMedium else TextSecondary,
                            leading = { RowIcon(Icons.Filled.Chat) },
                            onClick = { onStart(situation) }
                        )
                    }
                }
            }
        }
    }
}
