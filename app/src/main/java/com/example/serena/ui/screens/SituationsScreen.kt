package com.example.serena.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment.Companion.CenterVertically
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
        topWords = all.groupBy { it.word.lowercase() }.entries.sortedByDescending { it.value.size }.take(3).map { it.key }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Situaciones", color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            Seri(SeriPose.MICROFONO, size = 84.dp)
        }
        Spacer(modifier = Modifier.height(16.dp))

        // Las que mas te han costado (segun tu diario) van primero
        val ordered = remember(hardCount) {
            defaultSituations.sortedByDescending { hardCount[it.title] ?: 0 }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Mi diario: bloqueos y palabras dificiles (adentro tiene dos pestanas)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BgCard, shape = RoundedCornerShape(24.dp))
                        .clickable { onOpenJournal() }
                        .padding(18.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mi diario", color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                if (blocks == 0) "Cómo te sientes y tus palabras"
                                else "$blocks ${if (blocks == 1) "nota" else "notas"}",
                                color = TextSecondary, fontSize = 13.sp
                            )
                        }
                        Box(
                            modifier = Modifier.size(34.dp).background(BgCardIcon, shape = CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Text("›", color = BlueAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                    }
                    if (topWords.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            topWords.forEach {
                                Text(
                                    it, color = OrangeStreak, fontSize = 12.sp,
                                    modifier = Modifier.background(BgCardIcon, shape = RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
            item {
                Text("Ensayar", color = TextSecondary, fontSize = 13.sp)
            }
            items(ordered) { situation ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BgCard, shape = RoundedCornerShape(24.dp))
                        .clickable { onStart(situation) }
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(situation.title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        if ((hardCount[situation.title] ?: 0) > 0) {
                            Text("Te ha costado", color = OrangeStreak, fontSize = 12.sp)
                        }
                    }
                    Box(
                        modifier = Modifier.size(34.dp).background(BgCardIcon, shape = CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("›", color = BlueAccent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}


/** Selector de dos opciones arriba de Entrenar: Ejercicios o Situaciones y diario. */
@Composable
fun TrainingSwitch(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BgPage)
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .background(BgCard, shape = RoundedCornerShape(20.dp))
            .padding(4.dp)
    ) {
        listOf("Ejercicios", "Situaciones y diario").forEachIndexed { i, name ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .background(if (selected == i) BlueAccent else BgCard, shape = RoundedCornerShape(16.dp))
                    .clickable { onSelect(i) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(name, color = if (selected == i) BgPage else TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
