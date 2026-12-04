package com.example.serena.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * Tema de Serena. Los colores salen de AppColors (los de los mockups), asi que
 * los componentes de Material (deslizadores, dialogos, selector de hora) usan
 * los mismos colores que el resto de la app, y no los del fondo de pantalla.
 */
@Composable
fun SerenaTheme(content: @Composable () -> Unit) {
    val base = if (BgPage.luminance() > 0.5f) lightColorScheme() else darkColorScheme()
    val colorScheme = base.copy(
        primary = BlueAccent,
        onPrimary = BgPage,
        primaryContainer = BgCardIcon,
        onPrimaryContainer = TextPrimary,
        secondary = BlueAccent,
        onSecondary = BgPage,
        tertiary = OrangeStreak,
        background = BgPage,
        onBackground = TextPrimary,
        surface = BgPage,
        onSurface = TextPrimary,
        surfaceVariant = BgCard,
        onSurfaceVariant = TextSecondary,
        surfaceContainer = BgCard,
        surfaceContainerHigh = BgCard,
        surfaceContainerHighest = BgCardIcon,
        outline = TextSecondary,
        outlineVariant = BgCardIcon,
        error = RedChallenging
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
