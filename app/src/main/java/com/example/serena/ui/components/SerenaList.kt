package com.example.serena.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.serena.ui.theme.*

/*
 * Guía de estilo de Serena, en piezas: todas las pantallas usan estas mismas.
 * Título 28 · nombre de grupo 13 gris · tarjetas con esquinas 20 y relleno 16 · filas de 58 con línea fina.
 * Un solo botón verde lleno por pantalla; las demás acciones son texto verde (TextAction).
 */
val CardShape = RoundedCornerShape(20.dp)
private val ROW_HEIGHT = 58.dp

/** "‹ Volver" o "‹ Configuración", arriba del título. */
@Composable
fun BackLink(text: String = "Volver", modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        "‹ $text", color = TextSecondary, fontSize = 14.sp,
        modifier = modifier.clickable { onClick() }.padding(vertical = 10.dp)
    )
}

/** Título de pantalla y, si hace falta, una sola frase gris. */
@Composable
fun ScreenTitle(text: String, subtitle: String = "", modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(text, color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        if (subtitle.isNotBlank()) Text(subtitle, color = TextSecondary, fontSize = 14.sp)
    }
}

/** Nombre de grupo: gris, en minúscula normal. */
@Composable
fun GroupTitle(text: String) {
    Text(
        text, color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp)
    )
}

/** Tarjeta de filas: adentro van NavRow / ToggleRow separadas con GroupLine. */
@Composable
fun GroupCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(CardShape).background(BgCard), content = content)
}

/** Tarjeta normal, con relleno 16. */
@Composable
fun PaddedCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(BgCard, CardShape).padding(16.dp), content = content)
}

/** Línea fina entre dos filas. */
@Composable
fun GroupLine() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(BgCardIcon))
}

/** Ícono dentro de su círculo. */
@Composable
fun RowIcon(icon: ImageVector, tint: Color = BlueAccent, background: Color = BgCardIcon) {
    Box(Modifier.size(34.dp).background(background, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

/** Fila que se toca: dibujo a la izquierda, texto, valor a la derecha y flecha. */
@Composable
fun NavRow(
    title: String,
    subtitle: String = "",
    value: String = "",
    subtitleColor: Color = TextSecondary,
    arrow: Boolean = true,
    leading: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.heightIn(min = ROW_HEIGHT).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leading()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (subtitle.isNotBlank()) Text(subtitle, color = subtitleColor, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (value.isNotBlank()) Text(value, color = TextSecondary, fontSize = 14.sp, maxLines = 1)
        if (arrow) Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
    }
}

/** La misma fila con un ícono. */
@Composable
fun NavRow(
    icon: ImageVector,
    title: String,
    subtitle: String = "",
    value: String = "",
    arrow: Boolean = true,
    onClick: () -> Unit
) = NavRow(title = title, subtitle = subtitle, value = value, arrow = arrow, leading = { RowIcon(icon) }, onClick = onClick)

/** Fila con interruptor. */
@Composable
fun ToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String = "",
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = ROW_HEIGHT).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (subtitle.isNotBlank()) Text(subtitle, color = TextSecondary, fontSize = 13.sp)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = BgPage,
                checkedTrackColor = BlueAccent,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = BgCardIcon
            )
        )
    }
}

/** Acción secundaria: solo texto verde, sin caja. */
@Composable
fun TextAction(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        text, color = BlueAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold,
        modifier = modifier.clickable { onClick() }.padding(horizontal = 4.dp, vertical = 12.dp)
    )
}
