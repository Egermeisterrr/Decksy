package dev.egermeister.decksy.presentation.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import dev.egermeister.decksy.presentation.designsystem.StudyColors

private val DarkColorScheme =
    darkColorScheme(
        primary = StudyColors.Blue,
        secondaryContainer = StudyColors.Blue,
        onSecondaryContainer = StudyColors.Ink,
        onPrimary = StudyColors.Ink,
        background = Color(0xFF101827),
        onBackground = Color(0xFFF9FAFF),
        surface = Color(0xFF222E40),
        onSurface = Color(0xFFF9FAFF),
        surfaceVariant = Color(0xFF2C394D),
        onSurfaceVariant = Color(0xFFBBC9E2),
    )
private val LightColorScheme =
    lightColorScheme(
        primary = Color(0xFF064BFF),
        secondaryContainer = Color(0xFF064BFF),
        onSecondaryContainer = Color.White,
        onPrimary = Color.White,
        background = Color(0xFFFFFBF7),
        onBackground = StudyColors.Ink,
        surface = Color.White,
        onSurface = StudyColors.Ink,
        surfaceVariant = Color(0xFFEAF0FF),
        onSurfaceVariant = Color(0xFF4A5C85),
    )

@Composable
fun DecksyTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography,
        content = content,
    )
}
