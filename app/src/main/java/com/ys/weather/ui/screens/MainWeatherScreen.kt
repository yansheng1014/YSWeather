package com.ys.weather.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.itemsIndexed
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.ys.weather.engine.AstronomyEngine
import com.ys.weather.model.AstronomyInfo
import com.ys.weather.model.BarometerReading
import com.ys.weather.model.DailyPoint
import com.ys.weather.model.HourlyPoint
import com.ys.weather.model.WeatherCategory
import com.ys.weather.model.windDirectionChinese
import com.ys.weather.model.windSpeedToBeaufort
import com.ys.weather.ui.WeatherUiState
import com.ys.weather.ui.components.RealisticMoonPhaseDisc
import com.ys.weather.ui.components.SunMoonOrbitCanvas
import com.ys.weather.ui.components.WeatherDynamicBackground
import com.ys.weather.ui.components.WeatherIcon
import com.ys.weather.ui.theme.LocalWeatherAtmosphere
import com.ys.weather.ui.theme.WeatherPalette
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Wear OS 5 / Material 3 Expressive 原生一体化上下滚动天气主屏：
 * - AppScaffold + ScreenScaffold 自动在滚动时隐去顶部 TimeText，并在底端顺滑贴合 EdgeButton，零遮挡；
 * - TransformingLazyColumn + SurfaceTransformation 让卡片在圆表上下边缘自然缩放弯曲，彻底杜绝生硬裁剪；
 * - 全屏动态天空配色随真实天气与昼夜流动，搭配半透明 Material 3 质感容器卡片。
 */
@Composable
fun MainWeatherScreen(
    state: WeatherUiState,
    onRefresh: () -> Unit,
    onOpenCityManage: () -> Unit
) {
    val atmosphere = LocalWeatherAtmosphere.current
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    val snap = state.snapshot
    val current = snap?.current
    val today = snap?.daily?.firstOrNull()
    val hourly = snap?.hourly.orEmpty()
    val daily = snap?.daily.orEmpty()
    val aqi = snap?.airQuality
    val glow = snap?.sunsetGlow
    val barometer = state.barometer

    val nowMinute = remember {
        Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
    }
    val nearSunset = abs(nowMinute - state.astronomy.sunsetMinute) <= 75
    val isSunsetGolden = nearSunset && (glow?.sunsetScore ?: 0) >= 55

    val weekMin = remember(daily) { daily.minOfOrNull { it.tempMinC } ?: 0.0 }
    val weekMax = remember(daily) { daily.maxOfOrNull { it.tempMaxC } ?: 30.0 }
    val weekSpan = (weekMax - weekMin).coerceAtLeast(1.0)

    Box(modifier = Modifier.fillMaxSize()) {
        // 全屏通透动态气象背景
        WeatherDynamicBackground(
            category = current?.category ?: WeatherCategory.CLEAR,
            isDay = current?.isDay ?: true,
            isSunsetGolden = isSunsetGolden,
            animate = true
        )

        ScreenScaffold(
            scrollState = listState,
            contentPadding = PaddingValues(top = 34.dp, bottom = 20.dp, start = 14.dp, end = 14.dp),
            edgeButton = {
                EdgeButton(
                    onClick = onOpenCityManage,
                    buttonSize = EdgeButtonSize.Small
                ) {
                    Text(
                        text = "管理城市",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        ) { contentPadding ->
            TransformingLazyColumn(
                state = listState,
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // 1. 顶部实时天气 Hero（完整圆表呼吸感，点击城市名可切换城市）
                item(key = "hero") {
                    HeroWeatherSection(
                        state = state,
                        onOpenCityManage = onOpenCityManage,
                        onRefresh = onRefresh
                    )
                }

                // 2. 智能预警横幅（仅当有降水/气压骤降/大风/强UV/重污染时出现）
                if (state.smartAlert != null) {
                    item(key = "alert") {
                        Card(
                            onClick = onRefresh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec),
                            transformation = SurfaceTransformation(transformationSpec),
                            colors = CardDefaults.cardColors(
                                containerColor = Color(0x6B4D2818),
                                contentColor = WeatherPalette.SunsetGold
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = state.smartAlert.label,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = WeatherPalette.SunsetGold
                            )
                        }
                    }
                }

                // 3. 24 小时可手指直接拖动折线图卡片
                if (hourly.isNotEmpty()) {
                    item(key = "hourly_header") {
                        ListHeader(
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec),
                            transformation = SurfaceTransformation(transformationSpec)
                        ) {
                            Text(
                                text = "24 小时预报",
                                style = MaterialTheme.typography.titleSmall,
                                color = atmosphere.onSurfaceVariant
                            )
                        }
                    }

                    item(key = "hourly_chart") {
                        Card(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec),
                            transformation = SurfaceTransformation(transformationSpec),
                            colors = CardDefaults.cardColors(
                                containerColor = atmosphere.cardContainer,
                                contentColor = atmosphere.onSurface,
                                disabledContainerColor = atmosphere.cardContainer,
                                disabledContentColor = atmosphere.onSurface
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                        ) {
                            InteractiveHourlyCurveContent(hourly = hourly)
                        }
                    }
                }

                // 4. 未来 7 日预报
                if (daily.isNotEmpty()) {
                    item(key = "daily_header") {
                        ListHeader(
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec),
                            transformation = SurfaceTransformation(transformationSpec)
                        ) {
                            Text(
                                text = "未来 7 日",
                                style = MaterialTheme.typography.titleSmall,
                                color = atmosphere.onSurfaceVariant
                            )
                        }
                    }

                    itemsIndexed(daily, key = { _, d -> "day_${d.dateIso}" }) { index, day ->
                        val startFrac = ((day.tempMinC - weekMin) / weekSpan).toFloat().coerceIn(0f, 1f)
                        val endFrac = ((day.tempMaxC - weekMin) / weekSpan).toFloat().coerceIn(startFrac + 0.10f, 1f)
                        val currentDotFrac = if (index == 0 && current != null) {
                            ((current.temperatureC - weekMin) / weekSpan).toFloat().coerceIn(startFrac, endFrac)
                        } else {
                            null
                        }

                        Card(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec),
                            transformation = SurfaceTransformation(transformationSpec),
                            colors = CardDefaults.cardColors(
                                containerColor = if (index == 0) atmosphere.cardContainerElevated else atmosphere.cardContainer,
                                contentColor = atmosphere.onSurface,
                                disabledContainerColor = if (index == 0) atmosphere.cardContainerElevated else atmosphere.cardContainer,
                                disabledContentColor = atmosphere.onSurface
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            DailyForecastRow(
                                day = day,
                                isToday = index == 0,
                                startFrac = startFrac,
                                endFrac = endFrac,
                                currentDotFrac = currentDotFrac
                            )
                        }
                    }
                }

                // 5. 日月天象（可拖动太阳/月亮轨迹 + 3D 月相圆盘）
                item(key = "astro_header") {
                    ListHeader(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec)
                    ) {
                        Text(
                            text = "日月天象",
                            style = MaterialTheme.typography.titleSmall,
                            color = atmosphere.onSurfaceVariant
                        )
                    }
                }

                item(key = "astro_card") {
                    Card(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = CardDefaults.cardColors(
                            containerColor = atmosphere.cardContainer,
                            contentColor = atmosphere.onSurface,
                            disabledContainerColor = atmosphere.cardContainer,
                            disabledContentColor = atmosphere.onSurface
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        AstronomyCardContent(astronomy = state.astronomy)
                    }
                }

                // 6. 气象指标与手表传感（晚霞 + 气压海拔 + 空气质量 + UV + 湿度/能见度 + 风向罗盘）
                item(key = "metrics_header") {
                    ListHeader(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec)
                    ) {
                        Text(
                            text = "气象详情",
                            style = MaterialTheme.typography.titleSmall,
                            color = atmosphere.onSurfaceVariant
                        )
                    }
                }

                // 6.1 晚霞 & 朝霞
                item(key = "sunset_glow") {
                    val glowProgress by animateFloatAsState(
                        targetValue = (glow?.sunsetScore ?: 0) / 100f,
                        animationSpec = tween(750, easing = FastOutSlowInEasing),
                        label = "glow_arc"
                    )
                    Card(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0x5E381D2E),
                            contentColor = atmosphere.onSurface,
                            disabledContainerColor = Color(0x5E381D2E),
                            disabledContentColor = atmosphere.onSurface
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(42.dp)) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val sw = 4.dp.toPx()
                                    val inset = sw / 2f
                                    drawArc(
                                        color = Color(0x30FFFFFF),
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = Size(size.width - sw, size.height - sw),
                                        style = Stroke(width = sw, cap = StrokeCap.Round)
                                    )
                                    drawArc(
                                        brush = Brush.sweepGradient(
                                            listOf(WeatherPalette.SunsetGold, WeatherPalette.SunsetCoral, Color(0xFFE8729A))
                                        ),
                                        startAngle = -90f,
                                        sweepAngle = 360f * glowProgress,
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = Size(size.width - sw, size.height - sw),
                                        style = Stroke(width = sw, cap = StrokeCap.Round)
                                    )
                                }
                                Text(
                                    text = "${glow?.sunsetScore ?: "--"}%",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFFE5D4)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "晚霞 · ${glow?.sunsetGrade ?: "--"}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WeatherPalette.SunsetCoral
                                )
                                Text(
                                    text = "高云 ${glow?.highCloudPercent ?: "--"}% · 能见度 ${glow?.visibilityKm?.roundToInt() ?: "--"}km",
                                    fontSize = 10.sp,
                                    color = atmosphere.onSurfaceVariant
                                )
                                Text(
                                    text = "朝霞 ${glow?.sunriseScore ?: "--"}% (${glow?.sunriseGrade ?: "--"})",
                                    fontSize = 10.sp,
                                    color = WeatherPalette.SunsetGold
                                )
                            }
                        }
                    }
                }

                // 6.2 手表硬件气压反推海拔与变天预警
                item(key = "barometer") {
                    BarometerAltitudeCard(
                        barometer = barometer,
                        fallbackPressureHpa = current?.pressureHpa,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec)
                    )
                }

                // 6.3 空气质量 & 紫外线
                item(key = "aqi_uv") {
                    Card(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = CardDefaults.cardColors(
                            containerColor = atmosphere.cardContainer,
                            contentColor = atmosphere.onSurface,
                            disabledContainerColor = atmosphere.cardContainer,
                            disabledContentColor = atmosphere.onSurface
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        val aqiColor = when {
                            (aqi?.aqi ?: 35) <= 50 -> WeatherPalette.AqiGood
                            (aqi?.aqi ?: 35) <= 100 -> WeatherPalette.AqiModerate
                            else -> WeatherPalette.AqiPoor
                        }
                        val uv = current?.uvIndex ?: 0.0
                        val uvLevel = when {
                            uv < 3 -> "弱"
                            uv < 6 -> "中等"
                            uv < 8 -> "强"
                            else -> "极强"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetricPairCell(
                                title = "空气质量",
                                value = if (aqi != null) "${aqi.aqi} ${aqi.levelLabel}" else "--",
                                sub = if (aqi != null) "PM2.5 ${aqi.pm25.roundToInt()}" else "--",
                                accent = aqiColor,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 8.dp)
                                    .width(1.dp)
                                    .height(38.dp)
                                    .background(Color(0x26FFFFFF))
                                    .align(Alignment.CenterVertically)
                            )
                            MetricPairCell(
                                title = "紫外线",
                                value = "${uv.roundToInt()} $uvLevel",
                                sub = "云量 ${current?.cloudCoverPercent ?: "--"}%",
                                accent = WeatherPalette.SunsetGold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 6.4 湿度露点 & 能见度降水
                item(key = "humidity_vis") {
                    Card(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = CardDefaults.cardColors(
                            containerColor = atmosphere.cardContainer,
                            contentColor = atmosphere.onSurface,
                            disabledContainerColor = atmosphere.cardContainer,
                            disabledContentColor = atmosphere.onSurface
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetricPairCell(
                                title = "湿度",
                                value = "${current?.humidityPercent ?: "--"}%",
                                sub = "露点 ${current?.dewPointC?.roundToInt() ?: "--"}°",
                                accent = WeatherPalette.RainBlue,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 8.dp)
                                    .width(1.dp)
                                    .height(38.dp)
                                    .background(Color(0x26FFFFFF))
                                    .align(Alignment.CenterVertically)
                            )
                            MetricPairCell(
                                title = "能见度",
                                value = current?.let { "${it.visibilityKm.roundToInt()} km" } ?: "--",
                                sub = current?.let { "降水 ${String.format(Locale.US, "%.1f", it.precipitationMm)}mm" } ?: "--",
                                accent = atmosphere.primaryAccent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 6.5 风向罗盘
                item(key = "wind") {
                    Card(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = CardDefaults.cardColors(
                            containerColor = atmosphere.cardContainer,
                            contentColor = atmosphere.onSurface,
                            disabledContainerColor = atmosphere.cardContainer,
                            disabledContentColor = atmosphere.onSurface
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = current?.let { windDirectionChinese(it.windDirectionDeg) } ?: "风向",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = atmosphere.onSurface
                                )
                                Text(
                                    text = current?.let {
                                        "${windSpeedToBeaufort(it.windSpeedKmh)}级 · ${it.windSpeedKmh.roundToInt()} km/h"
                                    } ?: "--",
                                    fontSize = 10.5.sp,
                                    color = atmosphere.onSurfaceVariant
                                )
                            }
                            WindCompassDial(
                                directionDeg = current?.windDirectionDeg ?: 0,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }
                }

                // 7. 底部快捷刷新按钮
                item(key = "refresh_btn") {
                    Button(
                        onClick = onRefresh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = atmosphere.cardContainerElevated,
                            contentColor = atmosphere.onSurface
                        )
                    ) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (state.isRefreshing) "正在同步气象数据…" else "立即刷新数据",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroWeatherSection(
    state: WeatherUiState,
    onOpenCityManage: () -> Unit,
    onRefresh: () -> Unit
) {
    val atmosphere = LocalWeatherAtmosphere.current
    val snap = state.snapshot
    val current = snap?.current
    val today = snap?.daily?.firstOrNull()
    val aqi = snap?.airQuality
    val glow = snap?.sunsetGlow

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 城市标题（点击进入城市管理）
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onOpenCityManage)
                .padding(horizontal = 10.dp, vertical = 3.dp)
        ) {
            if (state.isOffline) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(WeatherPalette.SunsetGold)
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = if (state.selectedCity.isCurrentGps) "◎ ${state.selectedCity.name}" else state.selectedCity.name,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = atmosphere.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (state.isRefreshing) {
                Spacer(Modifier.width(6.dp))
                CircularProgressIndicator(
                    modifier = Modifier.size(12.dp),
                    strokeWidth = 1.8.dp
                )
            }
        }

        if (state.selectedCity.admin.isNotBlank()) {
            Text(
                text = state.selectedCity.admin,
                fontSize = 10.sp,
                color = atmosphere.onSurfaceVariant.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.height(6.dp))

        // 主视觉：精致矢量动效图标 + 超大温度（点击可手动刷新）
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .clickable(onClick = onRefresh)
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            WeatherIcon(
                category = current?.category ?: WeatherCategory.PARTLY_CLOUDY,
                isDay = current?.isDay ?: true,
                size = 40.dp,
                animated = true
            )
            Spacer(Modifier.width(8.dp))
            val tempDisplay = current?.temperatureC?.roundToInt()?.let { "${it}°" } ?: "--°"
            AnimatedContent(
                targetState = tempDisplay,
                transitionSpec = {
                    (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 5 })
                        .togetherWith(fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 5 })
                },
                label = "hero_temp"
            ) { text ->
                Text(
                    text = text,
                    fontSize = 52.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    letterSpacing = (-1.5).sp
                )
            }
        }

        // 天气状态与体感
        Text(
            text = if (current != null) {
                "${current.label} · 体感 ${current.apparentTempC.roundToInt()}°"
            } else {
                "正在获取实时气象…"
            },
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = atmosphere.onSurface
        )

        if (today != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = "最高 ${today.tempMaxC.roundToInt()}°   最低 ${today.tempMinC.roundToInt()}°",
                fontSize = 11.sp,
                color = atmosphere.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(10.dp))

        // 精炼状态胶囊：AQI 与 晚霞
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val aqiColor = when {
                (aqi?.aqi ?: 35) <= 50 -> WeatherPalette.AqiGood
                (aqi?.aqi ?: 35) <= 100 -> WeatherPalette.AqiModerate
                else -> WeatherPalette.AqiPoor
            }
            HeroTonalBadge(
                text = if (aqi != null) "空气${aqi.levelLabel} ${aqi.aqi}" else "AQI --",
                accent = aqiColor
            )
            HeroTonalBadge(
                text = if (glow != null) "晚霞 ${glow.sunsetScore}%" else "晚霞 --",
                accent = WeatherPalette.SunsetCoral
            )
        }
    }
}

@Composable
private fun HeroTonalBadge(text: String, accent: Color) {
    val atmosphere = LocalWeatherAtmosphere.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(atmosphere.cardContainer)
            .border(0.75.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            color = accent
        )
    }
}

/**
 * 24 小时全景可拖动温度折线 + 降水柱：
 * 无多余按钮，手指直接在曲线上左右滑动或点按即可丝滑定位任意整点并伴随微震反馈。
 */
@Composable
private fun InteractiveHourlyCurveContent(hourly: List<HourlyPoint>) {
    val atmosphere = LocalWeatherAtmosphere.current
    val haptic = LocalHapticFeedback.current
    var selectedIdx by remember(hourly) { mutableIntStateOf(0) }
    val safeIdx = selectedIdx.coerceIn(0, (hourly.size - 1).coerceAtLeast(0))
    val selected = hourly[safeIdx]

    val animatedIdx by animateFloatAsState(
        targetValue = safeIdx.toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "hourly_scrub"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        // 顶部实时选中时刻读数（纯信息展示，非多余按钮）
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WeatherIcon(
                    category = selected.category,
                    isDay = selected.isDay,
                    size = 20.dp,
                    animated = false
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (safeIdx == 0) "现在" else selected.hourLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = atmosphere.onSurface
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${selected.temperatureC.roundToInt()}°",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = WeatherPalette.SunsetGold
                )
            }
            Text(
                text = "降水${selected.precipitationProb}% · ${windSpeedToBeaufort(selected.windSpeedKmh)}级",
                fontSize = 10.sp,
                color = atmosphere.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(8.dp))

        // 可直接手指拖动的 24 小时完整曲线与降水概率柱
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .pointerInput(hourly) {
                    detectTapGestures { pos ->
                        val pad = 8.dp.toPx()
                        val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                        val frac = ((pos.x - pad) / usable).coerceIn(0f, 1f)
                        val next = (frac * (hourly.size - 1)).roundToInt().coerceIn(0, hourly.size - 1)
                        if (next != selectedIdx) {
                            selectedIdx = next
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
                .pointerInput(hourly) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val pad = 8.dp.toPx()
                        val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                        val frac = ((change.position.x - pad) / usable).coerceIn(0f, 1f)
                        val next = (frac * (hourly.size - 1)).roundToInt().coerceIn(0, hourly.size - 1)
                        if (next != selectedIdx) {
                            selectedIdx = next
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
        ) {
            if (hourly.size < 2) return@Canvas
            val padX = 8.dp.toPx()
            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
            val h = size.height

            val minT = hourly.minOf { it.temperatureC }
            val maxT = hourly.maxOf { it.temperatureC }
            val span = (maxT - minT).coerceAtLeast(3.0)
            val midT = (minT + maxT) / 2.0
            val adjMin = midT - span / 2.0

            val topY = h * 0.14f
            val curveBottomY = h * 0.62f
            val barBottomY = h * 0.96f

            val stepX = usableW / (hourly.size - 1)
            val coords = hourly.mapIndexed { i, pt ->
                val x = padX + i * stepX
                val ratio = ((pt.temperatureC - adjMin) / span).toFloat().coerceIn(0f, 1f)
                val y = curveBottomY - ratio * (curveBottomY - topY)
                Offset(x, y)
            }

            // 降水概率细柱
            val barW = (stepX * 0.56f).coerceIn(2.dp.toPx(), 5.5.dp.toPx())
            hourly.forEachIndexed { i, pt ->
                if (pt.precipitationProb > 0) {
                    val barH = (pt.precipitationProb / 100f) * (h * 0.30f)
                    val isNear = abs(i - safeIdx) == 0
                    drawRoundRect(
                        color = WeatherPalette.RainBlue.copy(alpha = if (isNear) 0.85f else 0.34f),
                        topLeft = Offset(coords[i].x - barW / 2f, barBottomY - barH),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }

            // 三次贝塞尔平滑温度折线
            val linePath = Path().apply {
                moveTo(coords[0].x, coords[0].y)
                for (i in 0 until coords.size - 1) {
                    val p0 = coords[i]
                    val p1 = coords[i + 1]
                    val midX = (p0.x + p1.x) / 2f
                    cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                }
            }

            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(coords.last().x, barBottomY)
                lineTo(coords.first().x, barBottomY)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(atmosphere.primaryAccent.copy(alpha = 0.28f), Color.Transparent),
                    startY = topY,
                    endY = barBottomY
                )
            )

            drawPath(
                path = linePath,
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF7CC8FF), Color(0xFFB5E4FF), WeatherPalette.SunsetGold)
                ),
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
            )

            // 拖动游标垂直细线 + 发光节点
            val fIdx = animatedIdx.coerceIn(0f, (coords.size - 1).toFloat())
            val i0 = fIdx.toInt().coerceIn(0, coords.size - 1)
            val i1 = (i0 + 1).coerceIn(0, coords.size - 1)
            val frac = fIdx - i0
            val curX = coords[i0].x + (coords[i1].x - coords[i0].x) * frac
            val curY = coords[i0].y + (coords[i1].y - coords[i0].y) * frac

            drawLine(
                color = Color(0x55FFFFFF),
                start = Offset(curX, topY * 0.5f),
                end = Offset(curX, barBottomY),
                strokeWidth = 1.dp.toPx()
            )
            drawCircle(
                color = WeatherPalette.SunsetGold.copy(alpha = 0.35f),
                radius = 7.5.dp.toPx(),
                center = Offset(curX, curY)
            )
            drawCircle(
                color = WeatherPalette.SunsetGold,
                radius = 3.8.dp.toPx(),
                center = Offset(curX, curY)
            )
            drawCircle(
                color = Color.White,
                radius = 1.6.dp.toPx(),
                center = Offset(curX, curY)
            )
        }

        Spacer(Modifier.height(4.dp))

        // 4 个宽松对齐的时间刻度（安全内缩，绝不被圆表裁切）
        val tickIndices = remember(hourly.size) {
            val last = (hourly.size - 1).coerceAtLeast(0)
            listOf(0, last / 3, (last * 2) / 3, last).distinct()
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            tickIndices.forEach { idx ->
                val label = if (idx == 0) "现在" else hourly[idx].hourLabel.take(2) + "时"
                Text(
                    text = label,
                    fontSize = 9.5.sp,
                    color = atmosphere.onSurfaceVariant.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun DailyForecastRow(
    day: DailyPoint,
    isToday: Boolean,
    startFrac: Float,
    endFrac: Float,
    currentDotFrac: Float?
) {
    val atmosphere = LocalWeatherAtmosphere.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = day.dayLabel,
            fontSize = 11.5.sp,
            fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal,
            color = atmosphere.onSurface,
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
            color = atmosphere.onSurfaceVariant,
            modifier = Modifier.width(26.dp)
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
        ) {
            val h = size.height
            val r = CornerRadius(h / 2f, h / 2f)
            drawRoundRect(
                color = Color(0x33FFFFFF),
                cornerRadius = r
            )
            val x0 = size.width * startFrac
            val w = (size.width * (endFrac - startFrac)).coerceAtLeast(h)
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF66C2FF), Color(0xFF8CE8CE), Color(0xFFFFD478), Color(0xFFFF8F66))
                ),
                topLeft = Offset(x0, 0f),
                size = Size(w, h),
                cornerRadius = r
            )
            if (currentDotFrac != null) {
                val dotX = (size.width * currentDotFrac).coerceIn(h / 2f, size.width - h / 2f)
                drawCircle(
                    color = Color(0xFF0E1D33),
                    radius = h * 0.72f,
                    center = Offset(dotX, h / 2f)
                )
                drawCircle(
                    color = Color.White,
                    radius = h * 0.46f,
                    center = Offset(dotX, h / 2f)
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = "${day.tempMaxC.roundToInt()}°",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = atmosphere.onSurface
        )
    }
}

@Composable
private fun AstronomyCardContent(astronomy: AstronomyInfo) {
    val atmosphere = LocalWeatherAtmosphere.current
    val nowMinute = remember {
        Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
    }
    var scrubbedMinute by remember { mutableStateOf<Int?>(null) }
    val targetMinute = scrubbedMinute ?: nowMinute
    val smoothMinute by animateFloatAsState(
        targetValue = targetMinute.toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "astro_scrub"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "日出 ${AstronomyEngine.formatMinute(astronomy.sunriseMinute)}",
                fontSize = 10.sp,
                color = WeatherPalette.SunsetGold
            )
            Text(
                text = if (scrubbedMinute != null) {
                    "${AstronomyEngine.formatMinute(smoothMinute.roundToInt())} · 重置"
                } else {
                    "拖动预览"
                },
                fontSize = 9.5.sp,
                color = if (scrubbedMinute != null) atmosphere.primaryAccent else atmosphere.onSurfaceVariant.copy(alpha = 0.75f),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(enabled = scrubbedMinute != null) { scrubbedMinute = null }
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            )
            Text(
                text = "日落 ${AstronomyEngine.formatMinute(astronomy.sunsetMinute)}",
                fontSize = 10.sp,
                color = WeatherPalette.SunsetCoral
            )
        }

        Spacer(Modifier.height(4.dp))

        SunMoonOrbitCanvas(
            astronomy = astronomy,
            previewMinuteOfDay = smoothMinute.roundToInt().coerceIn(0, 1439),
            onScrubMinute = { scrubbedMinute = it },
            animate = true
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RealisticMoonPhaseDisc(
                phaseFraction = astronomy.moonPhaseFraction,
                size = 36.dp
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = "${astronomy.moonPhaseName} · ${(astronomy.moonIllumination * 100).roundToInt()}%",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = atmosphere.onSurface
                )
                Text(
                    text = "月升 ${AstronomyEngine.formatMinute(astronomy.moonriseMinute)} · 月落 ${AstronomyEngine.formatMinute(astronomy.moonsetMinute)}",
                    fontSize = 10.sp,
                    color = atmosphere.onSurfaceVariant
                )
                Text(
                    text = "黄金时刻 ${AstronomyEngine.formatMinute(astronomy.goldenHourStartMinute)}–${AstronomyEngine.formatMinute(astronomy.sunsetMinute)}",
                    fontSize = 9.5.sp,
                    color = WeatherPalette.SunsetGold
                )
            }
        }
    }
}

@Composable
private fun BarometerAltitudeCard(
    barometer: BarometerReading?,
    fallbackPressureHpa: Double?,
    modifier: Modifier,
    transformation: SurfaceTransformation
) {
    val atmosphere = LocalWeatherAtmosphere.current
    val accent = if (barometer?.isStormRisk == true) WeatherPalette.AqiPoor else WeatherPalette.AltitudeLavender
    Card(
        onClick = {},
        enabled = false,
        modifier = modifier,
        transformation = transformation,
        colors = CardDefaults.cardColors(
            containerColor = atmosphere.cardContainer,
            contentColor = atmosphere.onSurface,
            disabledContainerColor = atmosphere.cardContainer,
            disabledContentColor = atmosphere.onSurface
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (barometer?.isFromHardwareSensor == true) "实测海拔 (QNH校准)" else "气压海拔",
                    fontSize = 10.sp,
                    color = atmosphere.onSurfaceVariant
                )
                Text(
                    text = barometer?.let { "${it.altitudeMeters.roundToInt()} m" } ?: "-- m",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Text(
                    text = barometer?.trendLabel ?: "等待气压计",
                    fontSize = 10.sp,
                    color = if (barometer?.isStormRisk == true) WeatherPalette.SunsetGold else atmosphere.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = barometer?.let { String.format(Locale.US, "%.1f", it.sensorPressureHpa) }
                        ?: fallbackPressureHpa?.roundToInt()?.toString()
                        ?: "--",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = atmosphere.onSurface
                )
                Text(
                    text = "hPa",
                    fontSize = 9.5.sp,
                    color = atmosphere.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MetricPairCell(
    title: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val atmosphere = LocalWeatherAtmosphere.current
    Column(modifier = modifier) {
        Text(
            text = title,
            fontSize = 10.sp,
            color = atmosphere.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = accent
        )
        Text(
            text = sub,
            fontSize = 9.5.sp,
            color = atmosphere.onSurfaceVariant.copy(alpha = 0.85f)
        )
    }
}

@Composable
private fun WindCompassDial(
    directionDeg: Int,
    modifier: Modifier = Modifier
) {
    val atmosphere = LocalWeatherAtmosphere.current
    val animatedDeg by animateFloatAsState(
        targetValue = directionDeg.toFloat(),
        animationSpec = tween(600, easing = FastOutSlowInEasing),
        label = "wind_compass"
    )
    Canvas(modifier = modifier) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
            color = Color(0x33FFFFFF),
            radius = r,
            center = c,
            style = Stroke(width = 1.4.dp.toPx())
        )
        // 四方位刻度
        for (i in 0 until 4) {
            val a = (i * PI / 2.0).toFloat()
            val p0 = Offset(c.x + cos(a) * r * 0.82f, c.y + sin(a) * r * 0.82f)
            val p1 = Offset(c.x + cos(a) * r * 0.98f, c.y + sin(a) * r * 0.98f)
            drawLine(
                color = if (i == 3) WeatherPalette.SunsetCoral else Color(0x66FFFFFF),
                start = p0,
                end = p1,
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        val rad = ((animatedDeg - 90.0) * PI / 180.0).toFloat()
        val tip = Offset(c.x + cos(rad) * r * 0.70f, c.y + sin(rad) * r * 0.70f)
        val tail = Offset(c.x - cos(rad) * r * 0.42f, c.y - sin(rad) * r * 0.42f)
        drawLine(
            color = atmosphere.primaryAccent,
            start = tail,
            end = tip,
            strokeWidth = 2.2.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawCircle(color = WeatherPalette.SunsetCoral, radius = 2.6.dp.toPx(), center = tip)
    }
}
