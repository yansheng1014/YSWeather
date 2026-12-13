package com.ys.weather.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

object WeatherPalette {
    val DeepNight = Color(0xFF080B14)
    val SurfaceDark = Color(0xFF141A29)
    val SurfaceCard = Color(0xCC1B2235)
    val SurfaceCardActive = Color(0xE6263552)
    val SkyAccent = Color(0xFF8CC4FF)
    val SunsetCoral = Color(0xFFFF986E)
    val SunsetGold = Color(0xFFFFD080)
    val AqiGood = Color(0xFF6FE6A6)
    val AqiModerate = Color(0xFFFFD36B)
    val AqiPoor = Color(0xFFFF866E)
    val RainBlue = Color(0xFF5CB8FF)
    val TextPrimary = Color(0xFFF6F8FF)
    val TextSecondary = Color(0xFFB3C0D8)
    val TextMuted = Color(0xFF7D8BA6)
}

private val WearDarkColorScheme = ColorScheme(
    primary = WeatherPalette.SkyAccent,
    onPrimary = Color(0xFF071A30),
    primaryContainer = Color(0xFF1E375B),
    onPrimaryContainer = Color(0xFFD6E8FF),
    secondary = WeatherPalette.SunsetCoral,
    onSecondary = Color(0xFF331108),
    secondaryContainer = Color(0xFF47252B),
    onSecondaryContainer = Color(0xFFFFD9C9),
    tertiary = WeatherPalette.AqiGood,
    onTertiary = Color(0xFF072B19),
    background = Color.Black,
    onBackground = WeatherPalette.TextPrimary,
    surfaceContainerLow = Color(0xFF111622),
    surfaceContainer = WeatherPalette.SurfaceDark,
    surfaceContainerHigh = Color(0xFF20283D),
    onSurface = WeatherPalette.TextPrimary,
    onSurfaceVariant = WeatherPalette.TextSecondary,
    outline = Color(0xFF3B4763),
    outlineVariant = Color(0xFF263047)
)

@Composable
fun YSWeatherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WearDarkColorScheme,
        content = content
    )
}
