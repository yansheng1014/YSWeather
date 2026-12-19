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
import com.ys.weather.model.SkyTimePhase
import com.ys.weather.model.WeatherCategory

/**
 * 全时段 × 全天气动态气象色阶体系：
 * 参考 Apple Weather / Samsung One UI 6 Weather，
 * 按真实昼夜时段（黎明/白天/黄金日落/暮色/深夜）与天气状况自适应生成和谐的玻璃容器与提醒色板。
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
    val alertBg: Color,
    val alertBorder: Color,
    val alertContent: Color,
    val onSurface: Color = Color(0xFFF6F9FF),
    val onSurfaceVariant: Color = Color(0xFFCDE0F7)
)

object WeatherPalette {
    val SunsetCoral = Color(0xFFFFA585)
    val SunsetGold = Color(0xFFFFD88A)
    val AqiGood = Color(0xFF7AEFA8)
    val AqiModerate = Color(0xFFFFDC7A)
    val AqiPoor = Color(0xFFFF927D)
    val RainBlue = Color(0xFF7CCAFF)
    val AltitudeLavender = Color(0xFFD2BEFF)
    val TextPrimary = Color(0xFFF6F9FF)
    val TextSecondary = Color(0xFFCDE0F7)
    val TextMuted = Color(0xFF9EB6D4)
}

fun resolveWeatherAtmosphere(
    category: WeatherCategory,
    skyPhase: SkyTimePhase,
    isSunsetGolden: Boolean
): WeatherAtmosphere {
    val isNight = skyPhase == SkyTimePhase.NIGHT
    val isTwilight = skyPhase == SkyTimePhase.DAWN || skyPhase == SkyTimePhase.DUSK

    // 黄金晚霞 / 高概率火烧云时段
    if ((skyPhase == SkyTimePhase.GOLDEN_HOUR || isSunsetGolden) &&
        category in listOf(WeatherCategory.CLEAR, WeatherCategory.PARTLY_CLOUDY)
    ) {
        return WeatherAtmosphere(
            skyTop = Color(0xFF282A5E),
            skyMid = Color(0xFF6B3E6B),
            skyBottom = Color(0xFFB86759),
            cardContainer = Color(0x521C1126),
            cardContainerElevated = Color(0x6E2E1C38),
            cardBorder = Color(0x38FFCCB0),
            primaryAccent = Color(0xFFFFD194),
            secondaryAccent = Color(0xFFFF9E80),
            alertBg = Color(0x5C4D2A38),
            alertBorder = Color(0x55FFBE99),
            alertContent = Color(0xFFFFE5CC)
        )
    }

    // 黎明 / 暮色微光
    if (isTwilight && category in listOf(WeatherCategory.CLEAR, WeatherCategory.PARTLY_CLOUDY)) {
        return if (skyPhase == SkyTimePhase.DAWN) {
            WeatherAtmosphere(
                skyTop = Color(0xFF1F2A56),
                skyMid = Color(0xFF47487D),
                skyBottom = Color(0xFF9E6E78),
                cardContainer = Color(0x50141730),
                cardContainerElevated = Color(0x6B212547),
                cardBorder = Color(0x33E6C2CC),
                primaryAccent = Color(0xFFFFCFA8),
                secondaryAccent = Color(0xFFAEC8FF),
                alertBg = Color(0x59362E54),
                alertBorder = Color(0x4DE6BFC8),
                alertContent = Color(0xFFFCE6E0)
            )
        } else {
            WeatherAtmosphere(
                skyTop = Color(0xFF131D3F),
                skyMid = Color(0xFF2C3263),
                skyBottom = Color(0xFF61445E),
                cardContainer = Color(0x540F132B),
                cardContainerElevated = Color(0x701A1F40),
                cardBorder = Color(0x30C7B8E8),
                primaryAccent = Color(0xFFBBD0FF),
                secondaryAccent = Color(0xFFFFBE9E),
                alertBg = Color(0x592A2648),
                alertBorder = Color(0x4DC0B8E8),
                alertContent = Color(0xFFEAE8FF)
            )
        }
    }

    return when (category) {
        WeatherCategory.CLEAR -> if (!isNight) {
            WeatherAtmosphere(
                skyTop = Color(0xFF174F99),
                skyMid = Color(0xFF2D79C7),
                skyBottom = Color(0xFF4B9CE0),
                cardContainer = Color(0x4509244A),
                cardContainerElevated = Color(0x61103568),
                cardBorder = Color(0x36C7E5FF),
                primaryAccent = Color(0xFFFFE599),
                secondaryAccent = Color(0xFFB5DCFF),
                alertBg = Color(0x52123866),
                alertBorder = Color(0x4DB8E0FF),
                alertContent = Color(0xFFEEF7FF)
            )
        } else {
            WeatherAtmosphere(
                skyTop = Color(0xFF0A1128),
                skyMid = Color(0xFF14244F),
                skyBottom = Color(0xFF1B3160),
                cardContainer = Color(0x52091124),
                cardContainerElevated = Color(0x6E122040),
                cardBorder = Color(0x2E9EC0F5),
                primaryAccent = Color(0xFFA8CCFF),
                secondaryAccent = Color(0xFFFFD89E),
                alertBg = Color(0x5C192A52),
                alertBorder = Color(0x479CC2FF),
                alertContent = Color(0xFFE6F0FF)
            )
        }

        WeatherCategory.PARTLY_CLOUDY -> if (!isNight) {
            WeatherAtmosphere(
                skyTop = Color(0xFF244E7E),
                skyMid = Color(0xFF3E6F9E),
                skyBottom = Color(0xFF5682A8),
                cardContainer = Color(0x4A0F2238),
                cardContainerElevated = Color(0x66173252),
                cardBorder = Color(0x33C5E0FA),
                primaryAccent = Color(0xFFFFE29A),
                secondaryAccent = Color(0xFFB5D8FA),
                alertBg = Color(0x521C3A5C),
                alertBorder = Color(0x4DB8DAFA),
                alertContent = Color(0xFFF0F7FF)
            )
        } else {
            WeatherAtmosphere(
                skyTop = Color(0xFF10192E),
                skyMid = Color(0xFF1D2C4D),
                skyBottom = Color(0xFF243559),
                cardContainer = Color(0x540B1324),
                cardContainerElevated = Color(0x7015223D),
                cardBorder = Color(0x2EA6C0E8),
                primaryAccent = Color(0xFFA8CCFF),
                secondaryAccent = Color(0xFFFFCF99),
                alertBg = Color(0x5C1C2D4F),
                alertBorder = Color(0x45A8C4EB),
                alertContent = Color(0xFFE8F1FF)
            )
        }

        WeatherCategory.CLOUDY, WeatherCategory.FOG -> if (!isNight) {
            WeatherAtmosphere(
                skyTop = Color(0xFF3A4C61),
                skyMid = Color(0xFF52667D),
                skyBottom = Color(0xFF62758A),
                cardContainer = Color(0x4D172230),
                cardContainerElevated = Color(0x69223245),
                cardBorder = Color(0x30D4E4F7),
                primaryAccent = Color(0xFFC2E0FF),
                secondaryAccent = Color(0xFFFFD89E),
                alertBg = Color(0x5426364A),
                alertBorder = Color(0x47CBE0F7),
                alertContent = Color(0xFFF2F7FC)
            )
        } else {
            WeatherAtmosphere(
                skyTop = Color(0xFF161E2B),
                skyMid = Color(0xFF222E40),
                skyBottom = Color(0xFF2A384C),
                cardContainer = Color(0x54101621),
                cardContainerElevated = Color(0x701B2536),
                cardBorder = Color(0x2EBDCEE6),
                primaryAccent = Color(0xFFB5D2F5),
                secondaryAccent = Color(0xFFFFCF9E),
                alertBg = Color(0x5C243044),
                alertBorder = Color(0x45B0C6E0),
                alertContent = Color(0xFFEAF2FC)
            )
        }

        WeatherCategory.DRIZZLE, WeatherCategory.RAIN, WeatherCategory.HEAVY_RAIN -> WeatherAtmosphere(
            skyTop = if (isNight) Color(0xFF0E1D2F) else Color(0xFF1B3652),
            skyMid = if (isNight) Color(0xFF192E47) else Color(0xFF284B6E),
            skyBottom = if (isNight) Color(0xFF203854) else Color(0xFF30587E),
            cardContainer = Color(0x520C1C2E),
            cardContainerElevated = Color(0x6E142C47),
            cardBorder = Color(0x339FD4FF),
            primaryAccent = Color(0xFF8CD5FF),
            secondaryAccent = Color(0xFFFFD28F),
            alertBg = Color(0x5C153859),
            alertBorder = Color(0x4D8CD5FF),
            alertContent = Color(0xFFE5F4FF)
        )

        WeatherCategory.THUNDERSTORM -> WeatherAtmosphere(
            skyTop = Color(0xFF141730),
            skyMid = Color(0xFF242852),
            skyBottom = Color(0xFF2E3361),
            cardContainer = Color(0x58101229),
            cardContainerElevated = Color(0x731C2042),
            cardBorder = Color(0x36BFC7FF),
            primaryAccent = Color(0xFFFFE38A),
            secondaryAccent = Color(0xFFA8C6FF),
            alertBg = Color(0x612A2E5C),
            alertBorder = Color(0x52C8D0FF),
            alertContent = Color(0xFFF2F3FF)
        )

        WeatherCategory.SNOW -> WeatherAtmosphere(
            skyTop = if (isNight) Color(0xFF1A2940) else Color(0xFF385778),
            skyMid = if (isNight) Color(0xFF273E5C) else Color(0xFF52779E),
            skyBottom = if (isNight) Color(0xFF304B6B) else Color(0xFF6B91B5),
            cardContainer = Color(0x4A13263B),
            cardContainerElevated = Color(0x661C3754),
            cardBorder = Color(0x3CE0F2FF),
            primaryAccent = Color(0xFFD9F1FF),
            secondaryAccent = Color(0xFFFFE09E),
            alertBg = Color(0x54264566),
            alertBorder = Color(0x4DD9F1FF),
            alertContent = Color(0xFFF2FAFF)
        )
    }
}

val LocalWeatherAtmosphere = staticCompositionLocalOf {
    resolveWeatherAtmosphere(WeatherCategory.CLEAR, SkyTimePhase.DAY, isSunsetGolden = false)
}

@Composable
fun YSWeatherTheme(
    category: WeatherCategory = WeatherCategory.CLEAR,
    skyPhase: SkyTimePhase = SkyTimePhase.DAY,
    isSunsetGolden: Boolean = false,
    content: @Composable () -> Unit
) {
    val target = resolveWeatherAtmosphere(category, skyPhase, isSunsetGolden)
    val skyTop by animateColorAsState(target.skyTop, tween(800), label = "skyTop")
    val skyMid by animateColorAsState(target.skyMid, tween(800), label = "skyMid")
    val skyBottom by animateColorAsState(target.skyBottom, tween(800), label = "skyBottom")
    val cardContainer by animateColorAsState(target.cardContainer, tween(550), label = "cardBg")
    val cardElevated by animateColorAsState(target.cardContainerElevated, tween(550), label = "cardBgHi")
    val primary by animateColorAsState(target.primaryAccent, tween(550), label = "primary")
    val secondary by animateColorAsState(target.secondaryAccent, tween(550), label = "secondary")
    val alertBg by animateColorAsState(target.alertBg, tween(550), label = "alertBg")
    val alertBorder by animateColorAsState(target.alertBorder, tween(550), label = "alertBorder")
    val alertContent by animateColorAsState(target.alertContent, tween(550), label = "alertContent")

    val animatedAtmosphere = target.copy(
        skyTop = skyTop,
        skyMid = skyMid,
        skyBottom = skyBottom,
        cardContainer = cardContainer,
        cardContainerElevated = cardElevated,
        primaryAccent = primary,
        secondaryAccent = secondary,
        alertBg = alertBg,
        alertBorder = alertBorder,
        alertContent = alertContent
    )

    val colorScheme = ColorScheme(
        primary = primary,
        onPrimary = Color(0xFF0A1D36),
        primaryContainer = cardElevated,
        onPrimaryContainer = Color(0xFFF4F8FF),
        secondary = secondary,
        onSecondary = Color(0xFF24140B),
        secondaryContainer = cardContainer,
        onSecondaryContainer = Color(0xFFFCEFE5),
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
