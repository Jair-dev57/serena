package com.example.serena.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
        "Preguntar una direccion", "Con alguien en la calle",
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
        "Llamar al medico", "Pedir una cita por telefono",
        listOf("Buenas, quisiera pedir una cita con medicina general.", "Mi nombre completo es...", "Me sirve el jueves en la tarde.")
    ),
    Situation(
        "Llamar a atencion al cliente", "Explicar un problema",
        listOf("Hola, llamo porque tengo un problema con mi factura.", "Me cobraron dos veces el mismo mes.", "Que debo hacer para que me devuelvan el dinero?")
    ),
    Situation(
        "Dar tu opinion en una reunion", "Hablar frente a varias personas",
        listOf("Quisiera agregar algo sobre ese punto.", "Creo que podriamos probar primero con un grupo pequeno.", "Asi vemos si funciona antes de hacerlo en grande.")
    ),
    Situation(
        "Entrevista de trabajo", "Contar quien eres y que sabes hacer",
        listOf("Buenos dias, gracias por recibirme.", "Hablame de ti: tengo experiencia desarrollando apps.", "Me interesa este cargo porque quiero seguir aprendiendo.")
    )
)

@Composable
fun SituationsScreen(onStart: (Situation) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgPage)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Text("ENSAYA ANTES DE VIVIRLO", color = BlueAccent, fontSize = 11.sp)
        Text("Situaciones", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(
            "Elige una situacion y dila en voz alta, frase por frase. Se graba para que te escuches.",
            color = TextSecondary,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(14.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(defaultSituations) { situation ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BgCard, shape = RoundedCornerShape(18.dp))
                        .clickable { onStart(situation) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(situation.title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(situation.description, color = TextSecondary, fontSize = 12.sp)
                    }
                    Text("›", color = BlueAccent, fontSize = 18.sp)
                }
            }
        }
    }
}
