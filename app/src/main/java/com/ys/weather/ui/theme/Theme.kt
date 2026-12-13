package com.ys.weather.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import com.ys.weather.model.WeatherCategory

/**
 * 动态气象调色体系：
 * 参考 Google Weather / Apple Weather / Samsung One UI 6 Weather，
 * 按真实天气与昼夜呈现通透、富有层次感的天空渐变与半透明 Material 3 质感卡片，彻底告别压抑纯黑底。
 */
@Immutable
data class WeatherAtmosphere(
    val skyTop: Color,
    val skyMid: Color,
    val skyBottom: Color,
    val cardContainer: Color,
    val cardContainerElevated: Color,
    val cardBorder: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val onSurface: Color = Color(0xFFF7FAFF),
    val onSurfaceVariant: Color = Color(0xFFD6E4F7)
)

object WeatherPalette {
    val SunsetCoral = Color(0xFFFFA07A)
    val SunsetGold = Color(0xFFFFD67A)
    val AqiGood = Color(0xFF7BF2B0)
    val AqiModerate = Color(0xFFFFDC73)
    val AqiPoor = Color(0xFFFF8F7A)
    val RainBlue = Color(0xFF72CAFF)
    val AltitudeLavender = Color(0xFFD0B8FF)
    val TextPrimary = Color(0xFFF7FAFF)
    val TextSecondary = Color(0xFFD2E1F5)
    val TextMuted = Color(0xFFA6BCD9)
}

fun resolveWeatherAtmosphere(
    category: WeatherCategory,
    isDay: Boolean,
    isSunsetGolden: Boolean
): WeatherAtmosphere {
    if (isSunsetGolden && category in listOf(WeatherCategory.CLEAR, WeatherCategory.PARTLY_CLOUDY)) {
        return WeatherAtmosphere(
            skyTop = Color(0xFF2E2A66),
            skyMid = Color(0xFF7D3F68),
            skyBottom = Color(0xFFC46A54),
            cardContainer = Color(0x52211124),
            cardContainerElevated = Color(0x6E381B33),
            cardBorder = Color(0x38FFD0B0),
            primaryAccent = Color(0xFFFFC98A),
            secondaryAccent = Color(0xFFFF9878)
        )
    }
    return when (category) {
        WeatherCategory.CLEAR -> if (isDay) {
            WeatherAtmosphere(
                skyTop = Color(0xFF195EB3),
                skyMid = Color(0xFF2F88E0),
                skyBottom = Color(0xFF1A4F8C),
                cardContainer = Color(0x470B2A52),
                cardContainerElevated = Color(0x63113B70),
                cardBorder = Color(0x36B8DEFF),
                primaryAccent = Color(0xFFFFE07D),
                secondaryAccent = Color(0xFFA8D8FF)
            )
        } else {
            WeatherAtmosphere(
                skyTop = Color(0xFF101C40),
                skyMid = Color(0xFF1D3063),
                skyBottom = Color(0xFF111C3B),
                cardContainer = Color(0x540B132B),
                cardContainerElevated = Color(0x70152247),
                cardBorder = Color(0x30A8C8FF),
                primaryAccent = Color(0xFFA4CCFF),
                secondaryAccent = Color(0xFFFFD68A)
            )
        }

        WeatherCategory.PARTLY_CLOUDY -> if (isDay) {
            WeatherAtmosphere(
                skyTop = Color(0xFF28558A),
                skyMid = Color(0xFF4277AB),
                skyBottom = Color(0xFF23456B),
                cardContainer = Color(0x4A112742),
                cardContainerElevated = Color(0x6619385C),
                cardBorder = Color(0x33C2E0FF),
                primaryAccent = Color(0xFFFFDF88),
                secondaryAccent = Color(0xFFAAD4FF)
            )
        } else {
            WeatherAtmosphere(
                skyTop = Color(0xFF182542),
                skyMid = Color(0xFF27395E),
                skyBottom = Color(0xFF152038),
                cardContainer = Color(0x520E172B),
                cardContainerElevated = Color(0x6E182645),
                cardBorder = Color(0x2EAAC5EB),
                primaryAccent = Color(0xFFA6CEFF),
                secondaryAccent = Color(0xFFFFC88A)
            )
        }

        WeatherCategory.CLOUDY, WeatherCategory.FOG -> WeatherAtmosphere(
            skyTop = Color(0xFF394C63),
            skyMid = Color(0xFF51667E),
            skyBottom = Color(0xFF2D3C4F),
            cardContainer = Color(0x4D172230),
            cardContainerElevated = Color(0x69223245),
            cardBorder = Color(0x30D4E4F7),
            primaryAccent = Color(0xFFB5DCFF),
            secondaryAccent = Color(0xFFFFD18A)
        )

        WeatherCategory.DRIZZLE, WeatherCategory.RAIN, WeatherCategory.HEAVY_RAIN -> WeatherAtmosphere(
            skyTop = Color(0xFF1F3B57),
            skyMid = Color(0xFF2F5375),
            skyBottom = Color(0xFF182E45),
            cardContainer = Color(0x4F0E2033),
            cardContainerElevated = Color(0x6B15304A),
            cardBorder = Color(0x339FD4FF),
            primaryAccent = Color(0xFF88D4FF),
            secondaryAccent = Color(0xFFFFCB80)
        )

        WeatherCategory.THUNDERSTORM -> WeatherAtmosphere(
            skyTop = Color(0xFF23254A),
            skyMid = Color(0xFF373A69),
            skyBottom = Color(0xFF1A1C38),
            cardContainer = Color(0x5412142B),
            cardContainerElevated = Color(0x701E2142),
            cardBorder = Color(0x36C0C8FF),
            primaryAccent = Color(0xFFFFE078),
            secondaryAccent = Color(0xFFA3C4FF)
        )

        WeatherCategory.SNOW -> WeatherAtmosphere(
            skyTop = Color(0xFF3A5B7D),
            skyMid = Color(0xFF567CA3),
            skyBottom = Color(0xFF2F4B69),
            cardContainer = Color(0x4A152940),
            cardContainerElevated = Color(0x661F3B59),
            cardBorder = Color(0x3CE0F2FF),
            primaryAccent = Color(0xFFD6F0FF),
            secondaryAccent = Color(0xFFFFDE8C)
        )
    }
}

val LocalWeatherAtmosphere = staticCompositionLocalOf {
    resolveWeatherAtmosphere(WeatherCategory.CLEAR, isDay = true, isSunsetGolden = false)
}

@Composable
fun YSWeatherTheme(
    category: WeatherCategory = WeatherCategory.CLEAR,
    isDay: Boolean = true,
    isSunsetGolden: Boolean = false,
    content: @Composable () -> Unit
) {
    val target = resolveWeatherAtmosphere(category, isDay, isSunsetGolden)
    val skyTop by animateColorAsState(target.skyTop, tween(650), label = "skyTop")
    val skyMid by animateColorAsState(target.skyMid, tween(650), label = "skyMid")
    val skyBottom by animateColorAsState(target.skyBottom, tween(650), label = "skyBottom")
    val cardContainer by animateColorAsState(target.cardContainer, tween(500), label = "cardBg")
    val cardElevated by animateColorAsState(target.cardContainerElevated, tween(500), label = "cardBgHi")
    val primary by animateColorAsState(target.primaryAccent, tween(500), label = "primary")
    val secondary by animateColorAsState(target.secondaryAccent, tween(500), label = "secondary")

    val animatedAtmosphere = target.copy(
        skyTop = skyTop,
        skyMid = skyMid,
        skyBottom = skyBottom,
        cardContainer = cardContainer,
        cardContainerElevated = cardElevated,
        primaryAccent = primary,
        secondaryAccent = secondary
    )

    val colorScheme = ColorScheme(
        primary = primary,
        onPrimary = Color(0xFF0A1E38),
        primaryContainer = cardElevated,
        onPrimaryContainer = Color(0xFFF4F8FF),
        secondary = secondary,
        onSecondary = Color(0xFF2B130A),
        secondaryContainer = cardContainer,
        onSecondaryContainer = Color(0xFFFFE4D6),
        tertiary = WeatherPalette.AqiGood,
        onTertiary = Color(0xFF062917),
        background = skyBottom,
        onBackground = WeatherPalette.TextPrimary,
        surfaceContainerLow = cardContainer,
        surfaceContainer = cardContainer,
        surfaceContainerHigh = cardElevated,
        onSurface = WeatherPalette.TextPrimary,
        onSurfaceVariant = WeatherPalette.TextSecondary,
        outline = target.cardBorder,
        outlineVariant = Color(0x26FFFFFF)
    )

    CompositionLocalProvider(LocalWeatherAtmosphere provides animatedAtmosphere) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
