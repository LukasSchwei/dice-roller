package com.lukasschwei.diceroller.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.lukasschwei.diceroller.model.AppThemeMode

private val DarkBg = Color(0xFF111318)
private val LightBg = Color(0xFFF5F6F9)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFE5B94E),
    onPrimary = Color(0xFF281D00),
    primaryContainer = Color(0xFF3E3010),
    onPrimaryContainer = Color(0xFFFFE08D),
    secondary = Color(0xFF7EC8A7),
    onSecondary = Color(0xFF003826),
    secondaryContainer = Color(0xFF164D38),
    onSecondaryContainer = Color(0xFFA7F3CF),
    tertiary = Color(0xFF9BB4FF),
    background = DarkBg,
    onBackground = Color(0xFFECEEF4),
    surface = Color(0xFF181B23),
    onSurface = Color(0xFFECEEF4),
    surfaceVariant = Color(0xFF222633),
    onSurfaceVariant = Color(0xFFAAB2C4),
    error = Color(0xFFFF6B6B),
    outline = Color(0xFF343A4B)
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
    background = LightBg,
    onBackground = Color(0xFF171920),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF171920),
    surfaceVariant = Color(0xFFE9ECF3),
    onSurfaceVariant = Color(0xFF525868),
    error = Color(0xFFBA1A1A),
    outline = Color(0xFFC8CDD9)
)

@Composable
fun isThemeDark(themeMode: AppThemeMode): Boolean = when (themeMode) {
    AppThemeMode.DARK -> true
    AppThemeMode.LIGHT -> false
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun DiceRollerTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit
) {
    val darkTheme = isThemeDark(themeMode)
    val context = LocalContext.current

    val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dynamic = if (darkTheme) {
            dynamicDarkColorScheme(context)
        } else {
            dynamicLightColorScheme(context)
        }
        dynamic.copy(
            background = if (darkTheme) DarkBg else LightBg
        )
    } else {
        if (darkTheme) DarkScheme else LightScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
