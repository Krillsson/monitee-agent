package com.krillsson.monitee.desktop.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

private val LightColors = lightColorScheme(
    primary = Color(0xFF103A5C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE9F5),
    onPrimaryContainer = Color(0xFF00203B),
    secondaryContainer = Color(0xFFE6EBF0),
    onSecondaryContainer = Color(0xFF15191D),
    background = Color(0xFFF2F4F6),
    onBackground = Color(0xFF15191D),
    surface = Color.White,
    onSurface = Color(0xFF15191D),
    onSurfaceVariant = Color(0xFF5B646D),
    surfaceContainer = Color(0xFFF2F4F6),
    surfaceContainerHigh = Color(0xFFEAEDF0),
    outline = Color(0xFFC2C8CE),
    outlineVariant = Color(0xFFE2E6EA),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFCEBE9),
    onErrorContainer = Color(0xFF8C1D18)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA3CDF2),
    onPrimary = Color(0xFF00203B),
    primaryContainer = Color(0xFF173A58),
    onPrimaryContainer = Color(0xFFDCE9F5),
    secondaryContainer = Color(0xFF2B3238),
    onSecondaryContainer = Color(0xFFE2E6EA),
    background = Color(0xFF111416),
    onBackground = Color(0xFFE4E7EA),
    surface = Color(0xFF1A1E21),
    onSurface = Color(0xFFE4E7EA),
    onSurfaceVariant = Color(0xFF9AA3AB),
    surfaceContainer = Color(0xFF111416),
    surfaceContainerHigh = Color(0xFF242A2E),
    outline = Color(0xFF414A52),
    outlineVariant = Color(0xFF2A3035),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF3A1A18),
    onErrorContainer = Color(0xFFF9DEDC)
)

private val BaseTypography = Typography()

private val MoniteeTypography = BaseTypography.copy(
    headlineSmall = BaseTypography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = BaseTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = BaseTypography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = BaseTypography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
)

fun moniteeColors(dark: Boolean): ColorScheme = if (dark) DarkColors else LightColors

@Composable
fun MoniteeTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = moniteeColors(dark), typography = MoniteeTypography, content = content)
}
