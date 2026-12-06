package com.example.serena.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

private data class ColorPalette(
    val bgPage: Color,
    val bgCard: Color,
    val bgCardIcon: Color,
    val blueAccent: Color,
    val orangeStreak: Color,
    val greenSuccess: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val redChallenging: Color,
    val amberMedium: Color
)

// Colores de los mockups de Serena: azul tranquilo, superficies lavanda
// y coral solo para grabar o marcar lo importante.
private val DarkPalette = ColorPalette(
    bgPage = Color(0xFF000000),
    bgCard = Color(0xFF141615),
    bgCardIcon = Color(0xFF232826),
    blueAccent = Color(0xFF7FD1AE),
    orangeStreak = Color(0xFFE9C46A),
    greenSuccess = Color(0xFF5FD39A),
    textPrimary = Color(0xFFEDEDED),
    textSecondary = Color(0xFF9DA29F),
    redChallenging = Color(0xFFE24B4A),
    amberMedium = Color(0xFFEF9F27)
)

private val LightPalette = ColorPalette(
    bgPage = Color(0xFFF6FBF8),
    bgCard = Color(0xFFE6F3EC),
    bgCardIcon = Color(0xFFD0E9DC),
    blueAccent = Color(0xFF23895F),
    orangeStreak = Color(0xFFC48A12),
    greenSuccess = Color(0xFF1F8A5B),
    textPrimary = Color(0xFF14201B),
    textSecondary = Color(0xFF5C6E66),
    redChallenging = Color(0xFFD03B3A),
    amberMedium = Color(0xFFD98A1F)
)

var BgPage by mutableStateOf(DarkPalette.bgPage)
var BgCard by mutableStateOf(DarkPalette.bgCard)
var BgCardIcon by mutableStateOf(DarkPalette.bgCardIcon)
var BlueAccent by mutableStateOf(DarkPalette.blueAccent)
var OrangeStreak by mutableStateOf(DarkPalette.orangeStreak)
var GreenSuccess by mutableStateOf(DarkPalette.greenSuccess)
var TextPrimary by mutableStateOf(DarkPalette.textPrimary)
var TextSecondary by mutableStateOf(DarkPalette.textSecondary)
var RedChallenging by mutableStateOf(DarkPalette.redChallenging)
var AmberMedium by mutableStateOf(DarkPalette.amberMedium)

fun applyTheme(darkMode: Boolean) {
    val palette = if (darkMode) DarkPalette else LightPalette
    BgPage = palette.bgPage
    BgCard = palette.bgCard
    BgCardIcon = palette.bgCardIcon
    BlueAccent = palette.blueAccent
    OrangeStreak = palette.orangeStreak
    GreenSuccess = palette.greenSuccess
    TextPrimary = palette.textPrimary
    TextSecondary = palette.textSecondary
    RedChallenging = palette.redChallenging
    AmberMedium = palette.amberMedium
}
