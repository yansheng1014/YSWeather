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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.TransformationSpec
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import com.ys.weather.engine.AstronomyEngine
import com.ys.weather.model.AstronomyInfo
import com.ys.weather.model.BarometerReading
import com.ys.weather.model.DailyPoint
import com.ys.weather.model.HourlyPoint
import com.ys.weather.model.SmartAlertKind
import com.ys.weather.model.SmartWeatherAlert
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Wear OS 5 / Material 3 Expressive 原生一体化上下滚动天气主屏：
 * - 无默认「杭州」闪现：首次未选城市时展示原生定位/选城引导；
 * - 离线随时间自动推进：24 小时曲线、天文轨道、当前天气与首页提醒均绑定实时分钟时钟；
 * - 全时段 × 全天气连续物理动态背景，配色与提醒胶囊浑然一体；
 * - 晚霞去除困惑圆环，高概率时在首页单独醒目提示；
 * - 海拔卡片并列展示「参考海拔（抓取地形）」与「实测海拔（手表气压反推）」。
 */
@Composable
fun MainWeatherScreen(
    state: WeatherUiState,
    onRefresh: () -> Unit,
    onLocateCurrent: () -> Unit,
    onOpenCityManage: () -> Unit
) {
    val atmosphere = LocalWeatherAtmosphere.current
    val current = state.snapshot?.current
    val glow = state.snapshot?.sunsetGlow
    val astro = state.astronomy
    val nearSunset = astro != null && abs(state.cityMinuteOfDay - astro.sunsetMinute) <= 70
    val isSunsetGolden = nearSunset && (glow?.sunsetScore ?: 0) >= 55

    Box(modifier = Modifier.fillMaxSize()) {
        WeatherDynamicBackground(
            category = current?.category ?: WeatherCategory.CLEAR,
            skyPhase = state.skyPhase,
            isSunsetGolden = isSunsetGolden,
            animate = true
        )

        if (state.selectedCity == null) {
            NoCityWelcomeScreen(
                isLocating = state.isLocating,
                errorHint = state.errorHint,
                onLocateCurrent = onLocateCurrent,
                onOpenCityManage = onOpenCityManage
            )
            return@Box
        }

        val listState = rememberTransformingLazyColumnState()
        val transformationSpec = rememberTransformationSpec()

        val snap = state.snapshot
        val today = snap?.daily?.firstOrNull()
        val hourly = snap?.hourly.orEmpty()
        val daily = snap?.daily.orEmpty()
        val aqi = snap?.airQuality
        val barometer = state.barometer

        val weekMin = remember(daily) { daily.minOfOrNull { it.tempMinC } ?: 0.0 }
        val weekMax = remember(daily) { daily.maxOfOrNull { it.tempMaxC } ?: 30.0 }
        val weekSpan = (weekMax - weekMin).coerceAtLeast(1.0)

        ScreenScaffold(
            scrollState = listState,
            contentPadding = PaddingValues(top = 34.dp, bottom = 42.dp, start = 16.dp, end = 16.dp),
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
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // 1. 顶部实时天气 Hero
                item(key = "hero") {
                    HeroWeatherSection(
                        state = state,
                        onOpenCityManage = onOpenCityManage,
                        onRefresh = onRefresh
                    )
                }

                // 2. 与全局主题融为一体的动态智能提醒 / 晚霞概率提示胶囊
                if (state.smartAlert != null) {
                    item(key = "alert") {
                        HarmonizedAlertPill(
                            alert = state.smartAlert,
                            onClick = onRefresh
                        )
                    }
                }

                // 3. 24 小时可手指拖动曲线（实时随分钟推进，含极值与跨日标记）
                if (hourly.isNotEmpty()) {
                    item(key = "hourly_header") {
                        ListHeader(
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec),
                            transformation = SurfaceTransformation(transformationSpec)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "24 小时预报",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = atmosphere.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item(key = "hourly_chart") {
                        WeatherGlassPanel(
                            modifier = Modifier
                                .fillMaxWidth()
                                .wearGlassTransform(this, transformationSpec),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                        ) {
                            InteractiveHourlyCurveContent(hourly = hourly)
                        }
                    }
                }

                // 4. 未来 7 日预报（单个通透圆角玻璃卡片）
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

                    item(key = "daily_unified_card") {
                        WeatherGlassPanel(
                            modifier = Modifier
                                .fillMaxWidth()
                                .wearGlassTransform(this, transformationSpec),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            daily.forEachIndexed { index, day ->
                                val startFrac = ((day.tempMinC - weekMin) / weekSpan).toFloat().coerceIn(0f, 1f)
                                val endFrac = ((day.tempMaxC - weekMin) / weekSpan).toFloat().coerceIn(startFrac + 0.10f, 1f)
                                val currentDotFrac = if (index == 0 && current != null) {
                                    ((current.temperatureC - weekMin) / weekSpan).toFloat().coerceIn(startFrac, endFrac)
                                } else {
                                    null
                                }
                                DailyForecastRow(
                                    day = day,
                                    isToday = index == 0,
                                    startFrac = startFrac,
                                    endFrac = endFrac,
                                    currentDotFrac = currentDotFrac
                                )
                                if (index < daily.lastIndex) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 5.dp)
                                            .height(0.6.dp)
                                            .background(Color(0x1EFFFFFF))
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. 日月天象（绑定全局实时分钟时钟，绝不冻结！）
                if (astro != null) {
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
                        WeatherGlassPanel(
                            modifier = Modifier
                                .fillMaxWidth()
                                .wearGlassTransform(this, transformationSpec),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                        ) {
                            AstronomyCardContent(
                                astronomy = astro,
                                nowMinute = state.cityMinuteOfDay
                            )
                        }
                    }
                }

                // 6. 气象详情与手表硬件传感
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

                // 6.1 朝晚霞展望（移除困惑圆环，改为清晰概率条 + 观赏条件）
                if (glow != null) {
                    item(key = "sunset_glow") {
                        SunsetGlowDetailCard(
                            sunsetScore = glow.sunsetScore,
                            sunsetGrade = glow.sunsetGrade,
                            sunriseScore = glow.sunriseScore,
                            sunriseGrade = glow.sunriseGrade,
                            highCloudPercent = glow.highCloudPercent,
                            visibilityKm = glow.visibilityKm,
                            windowText = astro?.let {
                                "${AstronomyEngine.formatMinute(it.goldenHourStartMinute)}–${AstronomyEngine.formatMinute(it.sunsetMinute)}"
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .wearGlassTransform(this, transformationSpec)
                        )
                    }
                }

                // 6.2 海拔对比卡片（抓取参考地形海拔 vs 手表气压反推海拔）
                item(key = "barometer") {
                    BarometerAltitudeCard(
                        barometer = barometer,
                        fallbackPressureHpa = current?.pressureHpa,
                        surfacePressureHpa = current?.surfacePressureHpa,
                        modifier = Modifier
                            .fillMaxWidth()
                            .wearGlassTransform(this, transformationSpec)
                    )
                }

                // 6.3 空气质量 & 紫外线
                item(key = "aqi_uv") {
                    WeatherGlassPanel(
                        modifier = Modifier
                            .fillMaxWidth()
                            .wearGlassTransform(this, transformationSpec),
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
                                accent = atmosphere.primaryAccent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 6.4 湿度露点 & 能见度降水
                item(key = "humidity_vis") {
                    WeatherGlassPanel(
                        modifier = Modifier
                            .fillMaxWidth()
                            .wearGlassTransform(this, transformationSpec),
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
                                accent = atmosphere.secondaryAccent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 6.5 风向罗盘 & 阵风
                item(key = "wind") {
                    WeatherGlassPanel(
                        modifier = Modifier
                            .fillMaxWidth()
                            .wearGlassTransform(this, transformationSpec),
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
                                        val gust = it.windGustsKmh?.let { g -> " · 阵风${g.roundToInt()}" }.orEmpty()
                                        "${windSpeedToBeaufort(it.windSpeedKmh)}级 ${it.windSpeedKmh.roundToInt()}km/h$gust"
                                    } ?: "--",
                                    fontSize = 10.sp,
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

                // 7. 精简多数据源页脚（点击即可刷新，移除与 EdgeButton 重叠的冗余大按钮）
                item(key = "source_footer") {
                    val timeStr = remember(snap?.updatedAtMillis, state.nowMillis) {
                        formatRelativeUpdate(snap?.updatedAtMillis, state.nowMillis)
                    }
                    val sourceText = snap?.dataSourceLabel ?: "等待同步"
                    val hfTime = snap?.huafengObs?.obsTime?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onRefresh)
                            .padding(vertical = 8.dp, horizontal = 6.dp)
                    ) {
                        Text(
                            text = if (state.isRefreshing) "正在同步气象数据…" else "$sourceText$hfTime",
                            fontSize = 10.sp,
                            color = atmosphere.onSurfaceVariant.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "$timeStr · 点击刷新",
                            fontSize = 9.5.sp,
                            color = atmosphere.primaryAccent.copy(alpha = 0.90f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoCityWelcomeScreen(
    isLocating: Boolean,
    errorHint: String?,
    onLocateCurrent: () -> Unit,
    onOpenCityManage: () -> Unit
) {
    val atmosphere = LocalWeatherAtmosphere.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 34.dp, bottom = 30.dp, start = 20.dp, end = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WeatherIcon(
            category = WeatherCategory.PARTLY_CLOUDY,
            isDay = true,
            size = 34.dp,
            animated = true
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "云晴天气",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = atmosphere.onSurface
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = errorHint ?: "首次使用请定位或添加城市",
            fontSize = 10.sp,
            lineHeight = 13.sp,
            color = atmosphere.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(0.92f)
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onLocateCurrent,
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .height(38.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = atmosphere.primaryAccent,
                contentColor = Color(0xFF0A1D36)
            )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isLocating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.8.dp
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("正在定位…", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                } else {
                    Text("◎ 定位当前城市", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        FilledTonalButton(
            onClick = onOpenCityManage,
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .height(35.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = atmosphere.cardContainerElevated,
                contentColor = atmosphere.onSurface
            )
        ) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("手动搜索城市", fontSize = 11.5.sp)
            }
        }
    }
}

private fun Modifier.wearGlassTransform(
    scope: TransformingLazyColumnItemScope,
    spec: TransformationSpec
): Modifier = this
    .transformedHeight(scope, spec)
    .graphicsLayer {
        with(scope) {
            with(spec) {
                applyContainerTransformation(scrollProgress)
            }
        }
    }

@Composable
private fun WeatherGlassPanel(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(12.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val atmosphere = LocalWeatherAtmosphere.current
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        atmosphere.cardContainerElevated.copy(alpha = (atmosphere.cardContainerElevated.alpha * 0.92f).coerceIn(0f, 1f)),
                        atmosphere.cardContainer
                    )
                )
            )
            .border(
                width = 0.8.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        atmosphere.cardBorder.copy(alpha = (atmosphere.cardBorder.alpha * 1.15f).coerceIn(0f, 1f)),
                        atmosphere.cardBorder.copy(alpha = (atmosphere.cardBorder.alpha * 0.40f).coerceIn(0f, 1f))
                    )
                ),
                shape = shape
            )
            .padding(contentPadding),
        content = content
    )
}

@Composable
private fun HarmonizedAlertPill(
    alert: SmartWeatherAlert,
    onClick: () -> Unit
) {
    val atmosphere = LocalWeatherAtmosphere.current
    val isGlow = alert.kind == SmartAlertKind.SUNSET_GLOW || alert.kind == SmartAlertKind.SUNRISE_GLOW
    val dotColor = when {
        isGlow -> WeatherPalette.SunsetCoral
        alert.isWarning -> atmosphere.primaryAccent
        else -> atmosphere.secondaryAccent
    }
    val bgColor = if (isGlow) Color(0x5A3F2536) else atmosphere.alertBg
    val borderColor = if (isGlow) WeatherPalette.SunsetCoral.copy(alpha = 0.50f) else atmosphere.alertBorder
    val textColor = if (isGlow) Color(0xFFFFE5D4) else atmosphere.alertContent

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(bgColor)
                .border(0.75.dp, borderColor, RoundedCornerShape(50))
                .clickable(onClick = onClick)
                .padding(horizontal = 13.dp, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = alert.label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
    val city = state.selectedCity ?: return
    val snap = state.snapshot
    val current = snap?.current
    val today = snap?.daily?.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onOpenCityManage)
                .padding(horizontal = 10.dp, vertical = 3.dp)
        ) {
            Text(
                text = if (city.isCurrentGps) "◎ ${city.name}" else city.name,
                fontSize = 15.sp,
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

        if (city.admin.isNotBlank()) {
            Text(
                text = city.admin,
                fontSize = 10.sp,
                color = atmosphere.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.height(10.dp))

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
                size = 48.dp,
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
                    fontSize = 54.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    letterSpacing = (-1.5).sp
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        Text(
            text = if (current != null) {
                "${current.label} · 体感 ${current.apparentTempC.roundToInt()}°"
            } else {
                state.errorHint ?: "正在同步气象数据…"
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = atmosphere.onSurface
        )

        if (today != null) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = "最高 ${today.tempMaxC.roundToInt()}°   最低 ${today.tempMinC.roundToInt()}°",
                fontSize = 11.5.sp,
                color = atmosphere.onSurfaceVariant
            )
        }
    }
}

/**
 * 朝晚霞详情卡片：去除令人困惑的圆环百分比，改为清晰直白的横向概率条 + 观赏时段 + 云层/能见度说明
 */
@Composable
private fun SunsetGlowDetailCard(
    sunsetScore: Int,
    sunsetGrade: String,
    sunriseScore: Int,
    sunriseGrade: String,
    highCloudPercent: Int,
    visibilityKm: Double,
    windowText: String?,
    modifier: Modifier = Modifier
) {
    val atmosphere = LocalWeatherAtmosphere.current
    val glowProgress by animateFloatAsState(
        targetValue = (sunsetScore / 100f).coerceIn(0f, 1f),
        animationSpec = tween(750, easing = FastOutSlowInEasing),
        label = "glow_bar"
    )
    WeatherGlassPanel(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 11.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "晚霞概率 · $sunsetGrade",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = WeatherPalette.SunsetCoral
            )
            Text(
                text = "$sunsetScore%",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFFFE5D0)
            )
        }

        Spacer(Modifier.height(6.dp))

        //  sleek 横向霞光渐变概率条
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
        ) {
            val r = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(color = Color(0x2EFFFFFF), cornerRadius = r)
            val w = (size.width * glowProgress).coerceAtLeast(size.height)
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF9C7AD6), WeatherPalette.SunsetCoral, WeatherPalette.SunsetGold)
                ),
                size = Size(w, size.height),
                cornerRadius = r
            )
        }

        Spacer(Modifier.height(6.dp))

        val condText = buildString {
            append("高云 ${highCloudPercent}% · 能见度 ${visibilityKm.roundToInt()}km")
            if (windowText != null) append(" · $windowText")
        }
        Text(
            text = condText,
            fontSize = 9.5.sp,
            color = atmosphere.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "次日朝霞 $sunriseScore% ($sunriseGrade)",
            fontSize = 9.5.sp,
            color = WeatherPalette.SunsetGold.copy(alpha = 0.90f)
        )
    }
}

/**
 * 24 小时全景可拖动温度折线：
 * - 自动跟随全局分钟时钟推进（无网也同步前进）；
 * - 显示区间高低温极值与「明日」跨日虚线分割。
 */
@Composable
private fun InteractiveHourlyCurveContent(hourly: List<HourlyPoint>) {
    val atmosphere = LocalWeatherAtmosphere.current
    val haptic = LocalHapticFeedback.current
    var selectedIdx by remember(hourly.firstOrNull()?.epochMillis) { mutableIntStateOf(0) }
    val safeIdx = selectedIdx.coerceIn(0, (hourly.size - 1).coerceAtLeast(0))
    val selected = hourly[safeIdx]

    val animatedIdx by animateFloatAsState(
        targetValue = safeIdx.toFloat(),
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "hourly_scrub"
    )

    val minT = remember(hourly) { hourly.minOfOrNull { it.temperatureC } ?: 0.0 }
    val maxT = remember(hourly) { hourly.maxOfOrNull { it.temperatureC } ?: 0.0 }
    val boundaryIdx = remember(hourly) { hourly.indexOfFirst { it.isDayBoundary } }

    Column(modifier = Modifier.fillMaxWidth()) {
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
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (safeIdx == 0) "现在" else selected.hourLabel,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = atmosphere.onSurface
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "${selected.temperatureC.roundToInt()}°",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = atmosphere.primaryAccent
                )
            }
            Text(
                text = "降水${selected.precipitationProb}% · ${windSpeedToBeaufort(selected.windSpeedKmh)}级",
                fontSize = 9.5.sp,
                color = atmosphere.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "高 ${maxT.roundToInt()}° / 低 ${minT.roundToInt()}°",
                fontSize = 9.sp,
                color = atmosphere.onSurfaceVariant.copy(alpha = 0.78f)
            )
            if (boundaryIdx in 1 until hourly.size) {
                Text(
                    text = "┆ 明日",
                    fontSize = 9.sp,
                    color = atmosphere.secondaryAccent.copy(alpha = 0.85f)
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(78.dp)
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

            // 跨日虚线分割线
            if (boundaryIdx in 1 until coords.size) {
                val bx = coords[boundaryIdx].x
                drawLine(
                    color = atmosphere.secondaryAccent.copy(alpha = 0.45f),
                    start = Offset(bx, topY * 0.3f),
                    end = Offset(bx, barBottomY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
            }

            // 降水概率细柱
            val barW = (stepX * 0.54f).coerceIn(2.dp.toPx(), 5.5.dp.toPx())
            hourly.forEachIndexed { i, pt ->
                if (pt.precipitationProb > 0) {
                    val barH = (pt.precipitationProb / 100f) * (h * 0.28f)
                    val isNear = i == safeIdx
                    drawRoundRect(
                        color = WeatherPalette.RainBlue.copy(alpha = if (isNear) 0.85f else 0.32f),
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
                    colors = listOf(atmosphere.primaryAccent.copy(alpha = 0.26f), Color.Transparent),
                    startY = topY,
                    endY = barBottomY
                )
            )

            drawPath(
                path = linePath,
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF7CC8FF), atmosphere.primaryAccent, WeatherPalette.SunsetGold)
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
                color = Color(0x50FFFFFF),
                start = Offset(curX, topY * 0.5f),
                end = Offset(curX, barBottomY),
                strokeWidth = 1.dp.toPx()
            )
            drawCircle(
                color = atmosphere.primaryAccent.copy(alpha = 0.35f),
                radius = 7.dp.toPx(),
                center = Offset(curX, curY)
            )
            drawCircle(
                color = atmosphere.primaryAccent,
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
            size = 22.dp,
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
                color = Color(0x30FFFFFF),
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
                    radius = h * 0.45f,
                    center = Offset(dotX, h / 2f)
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = "${day.tempMaxC.roundToInt()}°",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = atmosphere.onSurface,
            modifier = Modifier.width(26.dp)
        )
    }
}

@Composable
private fun AstronomyCardContent(
    astronomy: AstronomyInfo,
    nowMinute: Int
) {
    val atmosphere = LocalWeatherAtmosphere.current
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
                color = if (scrubbedMinute != null) atmosphere.primaryAccent else atmosphere.onSurfaceVariant.copy(alpha = 0.78f),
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

/**
 * 海拔对比卡片：
 * 明确同时展示「抓取海拔（接口参考地形）」与「实测海拔（手表气压计反推）」及实时气压与 3 小时趋势。
 */
@Composable
private fun BarometerAltitudeCard(
    barometer: BarometerReading?,
    fallbackPressureHpa: Double?,
    surfacePressureHpa: Double?,
    modifier: Modifier = Modifier
) {
    val atmosphere = LocalWeatherAtmosphere.current
    val accent = if (barometer?.isStormRisk == true) WeatherPalette.AqiPoor else WeatherPalette.AltitudeLavender
    val terrainAlt = barometer?.terrainElevationMeters
    val inferredAlt = barometer?.takeIf { it.isFromHardwareSensor }?.altitudeMeters

    WeatherGlassPanel(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "参考海拔 (抓取)",
                    fontSize = 9.5.sp,
                    color = atmosphere.onSurfaceVariant
                )
                Text(
                    text = terrainAlt?.let { "${it.roundToInt()} m" } ?: "-- m",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = atmosphere.onSurface
                )
            }
            Box(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .width(1.dp)
                    .height(32.dp)
                    .background(Color(0x26FFFFFF))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "实测海拔 (反推)",
                    fontSize = 9.5.sp,
                    color = atmosphere.onSurfaceVariant
                )
                Text(
                    text = inferredAlt?.let { "${it.roundToInt()} m" }
                        ?: if (barometer != null && !barometer.isFromHardwareSensor) "无气压计" else "-- m",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.6.dp)
                .background(Color(0x1EFFFFFF))
        )
        Spacer(Modifier.height(5.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val pressStr = barometer?.let { String.format(Locale.US, "%.1f hPa", it.sensorPressureHpa) }
                ?: surfacePressureHpa?.let { String.format(Locale.US, "%.1f hPa", it) }
                ?: fallbackPressureHpa?.let { "${it.roundToInt()} hPa" }
                ?: "-- hPa"
            Text(
                text = pressStr,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = atmosphere.onSurface
            )
            val trendText = barometer?.trendLabel?.takeIf { it.isNotBlank() && it != "监测中" }.orEmpty()
            val diffOnly = barometer?.elevationDiffMeters?.let { d ->
                val sign = if (d >= 0) "+" else ""
                "差${sign}${d.roundToInt()}m"
            }.orEmpty()
            val statusLine = listOf(trendText, diffOnly).filter { it.isNotBlank() }.joinToString(" · ")
            if (statusLine.isNotEmpty()) {
                Text(
                    text = statusLine,
                    fontSize = 9.5.sp,
                    color = if (barometer?.isStormRisk == true) WeatherPalette.SunsetGold else atmosphere.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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

private fun formatRelativeUpdate(updatedAtMillis: Long?, nowMillis: Long): String {
    if (updatedAtMillis == null || updatedAtMillis <= 0L) return "尚未同步"
    val diffMin = ((nowMillis - updatedAtMillis) / 60_000L).coerceAtLeast(0L)
    return when {
        diffMin < 2 -> "刚刚更新"
        diffMin < 60 -> "${diffMin} 分钟前"
        diffMin < 24 * 60 -> "${diffMin / 60} 小时前"
        else -> SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(updatedAtMillis))
    }
}
