package com.ys.weather.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import com.ys.weather.engine.AstronomyEngine
import com.ys.weather.model.AstronomyInfo
import com.ys.weather.ui.components.RealisticMoonPhaseDisc
import com.ys.weather.ui.components.SunMoonOrbitCanvas
import com.ys.weather.ui.components.watchRotaryStep
import com.ys.weather.ui.theme.WeatherPalette
import java.util.Calendar
import kotlin.math.roundToInt

@Composable
fun AstronomyScreen(
    astronomy: AstronomyInfo,
    isActivePage: Boolean
) {
    val currentMinute = remember {
        Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
    }
    var offsetMinutes by remember { mutableIntStateOf(0) }
    val animatedOffset by animateFloatAsState(
        targetValue = offsetMinutes.toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "astro_orbit_scrub"
    )
    val previewMinute = ((currentMinute + animatedOffset.roundToInt()) % 1440 + 1440) % 1440

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A0F24), Color(0xFF151836), Color(0xFF080A14))
                )
            )
            .watchRotaryStep(active = isActivePage, stepThresholdPx = 28f) { delta ->
                offsetMinutes += delta * 15
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 24.dp, bottom = 22.dp, start = 14.dp, end = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 顶部：时间预览胶囊（点击重置为当前时刻）
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (offsetMinutes != 0) Color(0x553B5288) else Color.Transparent)
                    .clickable { offsetMinutes = 0 }
                    .padding(horizontal = 10.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (offsetMinutes == 0) "日月天象" else AstronomyEngine.formatMinute(previewMinute),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (offsetMinutes == 0) WeatherPalette.SkyAccent else WeatherPalette.SunsetGold
                )
            }

            // 中央：日出日落 + 月升月落双轨动画
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                SunMoonOrbitCanvas(
                    astronomy = astronomy,
                    previewMinuteOfDay = previewMinute,
                    animate = isActivePage
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "日出 ${AstronomyEngine.formatMinute(astronomy.sunriseMinute)}",
                        fontSize = 10.sp,
                        color = WeatherPalette.SunsetGold
                    )
                    Text(
                        text = "日落 ${AstronomyEngine.formatMinute(astronomy.sunsetMinute)}",
                        fontSize = 10.sp,
                        color = WeatherPalette.SunsetCoral
                    )
                }
            }

            // 底部：3D 月相圆盘 + 精炼天文参数
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            ) {
                RealisticMoonPhaseDisc(
                    phaseFraction = astronomy.moonPhaseFraction,
                    size = 40.dp
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "${astronomy.moonPhaseName} · ${(astronomy.moonIllumination * 100).roundToInt()}%",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WeatherPalette.TextPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "月升 ${AstronomyEngine.formatMinute(astronomy.moonriseMinute)}  月落 ${AstronomyEngine.formatMinute(astronomy.moonsetMinute)}",
                        fontSize = 9.5.sp,
                        color = WeatherPalette.TextSecondary
                    )
                    Text(
                        text = "黄金 ${AstronomyEngine.formatMinute(astronomy.goldenHourStartMinute)}–${AstronomyEngine.formatMinute(astronomy.sunsetMinute)}",
                        fontSize = 9.5.sp,
                        color = WeatherPalette.SunsetGold.copy(alpha = 0.88f)
                    )
                }
            }
        }
    }
}
