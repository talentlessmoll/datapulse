package com.hexaro.datapulse.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val PulseBg = Color(0xFF0E1117)
val PulseSurface = Color(0xFF151922)
val PulseCard = Color(0xFF1B202C)
val PulseBorder = Color(0xFF283040)
val PulseBlue = Color(0xFF38BDF8)
val PulseGreen = Color(0xFF22C55E)
val PulseRed = Color(0xFFEF4444)
val PulsePurple = Color(0xFF818CF8)
val PulseText = Color(0xFFF8FAFC)
val PulseMuted = Color(0xFF94A3B8)

private val DarkColors = darkColorScheme(
    primary = PulsePurple,
    onPrimary = Color(0xFF0B0E14),
    secondary = PulseBlue,
    tertiary = PulseGreen,
    background = PulseBg,
    surface = PulseSurface,
    surfaceVariant = PulseCard,
    onBackground = PulseText,
    onSurface = PulseText,
    onSurfaceVariant = PulseMuted,
    outline = PulseBorder,
    error = PulseRed
)

@Composable
fun DataPulseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        content = content
    )
}
