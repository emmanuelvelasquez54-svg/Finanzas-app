package com.finanzas.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Blue = Color(0xFF2D6BFF)
val Graphite = Color(0xFF16171B)
val Green = Color(0xFF3DBE7A)
val Red = Color(0xFFE5534B)
val Amber = Color(0xFFF2B01E)
val Silver = Color(0xFF9AA0AA)

private val scheme = darkColorScheme(
    primary = Blue,
    background = Color(0xFF0A0A0C),
    surface = Graphite,
    surfaceVariant = Graphite,
    onBackground = Color.White,
    onSurface = Color.White,
    onPrimary = Color.White
)

@Composable
fun FinanzasTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
