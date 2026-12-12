package com.lukasschwei.diceroller.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.lukasschwei.diceroller.model.AppThemeMode

private val GoldPrimary = Color(0xFFE5B94E)
private val GoldOnPrimary = Color(0xFF281D00)
private val GoldContainer = Color(0xFF47360A)
private val GoldOnContainer = Color(0xFFFFE08D)

private val DarkScheme = darkColorScheme(
    primary = GoldPrimary,
    onPrimary = GoldOnPrimary,
    primaryContainer = GoldContainer,
    onPrimaryContainer = GoldOnContainer,
    secondary = Color(0xFF7EC8A7),
    onSecondary = Color(0xFF003826),
    secondaryContainer = Color(0xFF164D38),
    onSecondaryContainer = Color(0xFFA7F3CF),
    tertiary = Color(0xFF9BB4FF),
    background = Color(0xFF0E1017),
    onBackground = Color(0xFFECEEF4),
    surface = Color(0xFF151822),
    onSurface = Color(0xFFECEEF4),
    surfaceVariant = Color(0xFF212636),
    onSurfaceVariant = Color(0xFFB5BCCB),
    error = Color(0xFFFF6B6B),
    outline = Color(0xFF394156)
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF8C6400),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE08D),
    onPrimaryContainer = Color(0xFF2C1F00),
    secondary = Color(0xFF1A6B4D),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC0F2D8),
    onSecondaryContainer = Color(0xFF002114),
    tertiary = Color(0xFF3B5BA9),
    background = Color(0xFFF6F6F9),
    onBackground = Color(0xFF171920),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF171920),
    surfaceVariant = Color(0xFFE8EBF2),
    onSurfaceVariant = Color(0xFF4B5263),
    error = Color(0xFFBA1A1A),
    outline = Color(0xFFC2C7D4)
)

@Composable
fun DiceRollerTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        content = content
    )
}
