package com.tingke.demo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BrandAmber = Color(0xFFEF9F27)
val BrandTeal = Color(0xFF5DCAA5)

private val DarkScheme = darkColorScheme(
    primary = BrandAmber,
    onPrimary = Color(0xFF1A1206),
    secondary = BrandTeal,
    onSecondary = Color(0xFF06231A),
    tertiary = Color(0xFF7F77DD),
    background = Color(0xFF0B0B0D),
    onBackground = Color(0xFFF2F2F4),
    surface = Color(0xFF141416),
    onSurface = Color(0xFFF2F2F4),
    surfaceVariant = Color(0xFF1C1C20),
    onSurfaceVariant = Color(0xFFA8A8B0),
    outline = Color(0xFF3A3A40),
    outlineVariant = Color(0xFF26262B)
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFFB4690E),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF0F6E56),
    onSecondary = Color(0xFFFFFFFF),
    tertiary = Color(0xFF534AB7),
    background = Color(0xFFF4F4F6),
    onBackground = Color(0xFF16161A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF16161A),
    surfaceVariant = Color(0xFFEAEAEF),
    onSurfaceVariant = Color(0xFF5B5B66),
    outline = Color(0xFFBFBFC7),
    outlineVariant = Color(0xFFDDDDE3)
)

@Composable
fun TingKeTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        content = content
    )
}
