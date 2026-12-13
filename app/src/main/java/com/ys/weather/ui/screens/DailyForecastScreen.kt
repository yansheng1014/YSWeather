package com.ys.weather.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.Text
import com.ys.weather.model.DailyPoint
import com.ys.weather.ui.components.WeatherIcon
import com.ys.weather.ui.theme.WeatherPalette
import kotlin.math.roundToInt

@Composable
fun DailyForecastScreen(
    daily: List<DailyPoint>,
    currentTempC: Double?,
    isActivePage: Boolean
) {
    val listState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(isActivePage) {
        if (isActivePage) runCatching { focusRequester.requestFocus() }
    }

    val barReveal by animateFloatAsState(
        targetValue = if (isActivePage) 1f else 0.15f,
        animationSpec = tween(520, easing = FastOutSlowInEasing),
        label = "daily_bar_reveal"
    )

    val weekMin = daily.minOfOrNull { it.tempMinC } ?: 0.0
    val weekMax = daily.maxOfOrNull { it.tempMaxC } ?: 30.0
    val span = (weekMax - weekMin).coerceAtLeast(1.0)

    ScreenScaffold(
        scrollState = listState,
        scrollIndicator = { ScrollIndicator(state = listState) }
    ) {
        ScalingLazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .rotaryScrollable(
                    behavior = RotaryScrollableDefaults.behavior(scrollableState = listState),
                    focusRequester = focusRequester
                ),
            contentPadding = PaddingValues(top = 30.dp, bottom = 32.dp, start = 10.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            item {
                Text(
                    text = "7日预报",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = WeatherPalette.SkyAccent,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }

            itemsIndexed(daily) { index, day ->
                val startFrac = ((day.tempMinC - weekMin) / span).toFloat().coerceIn(0f, 1f)
                val endFrac = ((day.tempMaxC - weekMin) / span).toFloat().coerceIn(startFrac + 0.08f, 1f)
                val currentDotFrac = if (index == 0 && currentTempC != null) {
                    ((currentTempC - weekMin) / span).toFloat().coerceIn(startFrac, endFrac)
                } else {
                    null
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(if (index == 0) WeatherPalette.SurfaceCardActive else WeatherPalette.SurfaceCard)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = day.dayLabel,
                        fontSize = 11.5.sp,
                        fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal,
                        color = WeatherPalette.TextPrimary,
                        modifier = Modifier.width(30.dp)
                    )

                    WeatherIcon(
                        category = day.category,
                        isDay = true,
                        size = 20.dp,
                        animated = false
                    )

                    Spacer(Modifier.width(6.dp))

                    Text(
                        text = "${day.tempMinC.roundToInt()}°",
                        fontSize = 11.sp,
                        color = WeatherPalette.TextSecondary,
                        modifier = Modifier.width(24.dp)
                    )

                    TemperatureRangeBar(
                        startFrac = startFrac,
                        endFrac = startFrac + (endFrac - startFrac) * barReveal,
                        currentDotFrac = currentDotFrac,
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                    )

                    Spacer(Modifier.width(6.dp))

                    Text(
                        text = "${day.tempMaxC.roundToInt()}°",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = WeatherPalette.TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun TemperatureRangeBar(
    startFrac: Float,
    endFrac: Float,
    currentDotFrac: Float?,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val h = size.height
        val r = CornerRadius(h / 2f, h / 2f)
        drawRoundRect(
            color = Color(0x30FFFFFF),
            cornerRadius = r
        )
        val x0 = size.width * startFrac
        val w = (size.width * (endFrac - startFrac)).coerceAtLeast(h)
        drawRoundRect(
            brush = Brush.horizontalGradient(
                listOf(Color(0xFF5EB8FF), Color(0xFF8BE2C8), Color(0xFFFFCF70), Color(0xFFFF8C61))
            ),
            topLeft = Offset(x0, 0f),
            size = Size(w, h),
            cornerRadius = r
        )
        if (currentDotFrac != null) {
            val dotX = (size.width * currentDotFrac).coerceIn(h / 2f, size.width - h / 2f)
            drawCircle(
                color = Color(0xFF0A1220),
                radius = h * 0.68f,
                center = Offset(dotX, h / 2f)
            )
            drawCircle(
                color = Color.White,
                radius = h * 0.45f,
                center = Offset(dotX, h / 2f)
            )
        }
    }
}
