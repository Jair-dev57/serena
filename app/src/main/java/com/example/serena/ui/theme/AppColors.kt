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

private val DarkPalette = ColorPalette(
    bgPage = Color(0xFF0D1B26),
    bgCard = Color(0xFF132534),
    bgCardIcon = Color(0xFF1A3548),
    blueAccent = Color(0xFF7FB3E0),
    orangeStreak = Color(0xFFE8825A),
    greenSuccess = Color(0xFF5DCAA5),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFF8A99A3),
    redChallenging = Color(0xFFE24B4A),
    amberMedium = Color(0xFFEF9F27)
)

private val LightPalette = ColorPalette(
    bgPage = Color(0xFFF5F7FA),
    bgCard = Color(0xFFFFFFFF),
    bgCardIcon = Color(0xFFE8F0F7),
    blueAccent = Color(0xFF4A90D9),
    orangeStreak = Color(0xFFE8825A),
    greenSuccess = Color(0xFF3FA383),
    textPrimary = Color(0xFF1A2B36),
    textSecondary = Color(0xFF6B7C87),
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
