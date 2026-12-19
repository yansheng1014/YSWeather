package com.ys.weather.engine

import com.ys.weather.model.AstronomyInfo
import com.ys.weather.model.BarometerReading
import com.ys.weather.model.PressureSample
import com.ys.weather.model.SmartAlertKind
import com.ys.weather.model.SmartWeatherAlert
import com.ys.weather.model.WeatherSnapshot
import java.util.Calendar
import java.util.SimpleTimeZone
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 手表气压计反推海拔与智能提醒引擎：
 * - 对比「抓取的地形海拔 (DEM elevation)」与「手表气压计 + QNH 压高公式反推海拔」；
 * - 按当前真实时间动态筛选未来预警（自动淘汰过期降水提示），融合华风官方预警与高晚霞/朝霞概率提示。
 */
object BarometerAltitudeEngine {

    private const val STD_SEA_LEVEL_HPA = 1013.25f
    private const val LAPSE_RATE = 0.0065 // K/m
    private const val HYPSOMETRIC_EXP = 0.190263 // (R * L) / (g * M)

    fun compute(
        sensorPressureHpa: Float?,
        seaLevelPressureHpa: Double?,
        temperatureC: Double?,
        history: List<PressureSample>,
        terrainElevationMeters: Double? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): BarometerReading? {
        val qnh = (seaLevelPressureHpa?.toFloat() ?: STD_SEA_LEVEL_HPA).coerceIn(870f, 1085f)
        val isHardware = sensorPressureHpa != null && sensorPressureHpa in 300f..1100f
        val localP = if (isHardware) sensorPressureHpa!! else qnh
        val tempK = (temperatureC ?: 15.0).coerceIn(-50.0, 55.0) + 273.15

        // 国际压高公式：h = (T / L) * ((P0 / P)^0.190263 - 1)
        val ratio = (qnh.toDouble() / localP.toDouble()).coerceIn(0.5, 3.5)
        val altitudeMeters = ((tempK / LAPSE_RATE) * (ratio.pow(HYPSOMETRIC_EXP) - 1.0))
            .coerceIn(-450.0, 8900.0)

        val diff = if (isHardware && terrainElevationMeters != null) {
            altitudeMeters - terrainElevationMeters
        } else {
            null
        }

        val delta3h = compute3HourDelta(localP, history, nowMillis)
        val (trendLabel, isStormRisk) = classifyTrend(delta3h)

        return BarometerReading(
            sensorPressureHpa = localP,
            seaLevelPressureHpa = qnh,
            altitudeMeters = altitudeMeters,
            terrainElevationMeters = terrainElevationMeters,
            elevationDiffMeters = diff,
            delta3hHpa = delta3h,
            trendLabel = trendLabel,
            isStormRisk = isStormRisk,
            isFromHardwareSensor = isHardware
        )
    }

    private fun compute3HourDelta(
        currentPressure: Float,
        history: List<PressureSample>,
        nowMillis: Long
    ): Float? {
        if (history.isEmpty()) return null
        val targetMillis = nowMillis - 3 * 3600_000L
        val candidate = history
            .filter { nowMillis - it.timestampMillis in 20 * 60_000L..6 * 3600_000L }
            .minByOrNull { abs(it.timestampMillis - targetMillis) }
            ?: return null
        val elapsedHours = ((nowMillis - candidate.timestampMillis) / 3600_000.0).coerceAtLeast(0.5)
        val normalized3h = ((currentPressure - candidate.pressureHpa) / elapsedHours) * 3.0
        return normalized3h.toFloat()
    }

    private fun classifyTrend(delta3h: Float?): Pair<String, Boolean> {
        if (delta3h == null) return "气压监测中" to false
        return when {
            delta3h <= -3.0f -> "骤降 · 警惕变天" to true
            delta3h <= -1.2f -> "缓降 · 云量增多" to false
            delta3h >= 2.2f -> "稳升 · 趋于晴好" to false
            else -> "气压平稳" to false
        }
    }

    /**
     * 按当前真实时间动态提炼首页最值得关注的 1 条提示：
     * - 自动过滤已经过去的降水时刻（离线时间推进后旧提醒立即消失/切换为新时刻）；
     * - 融合华风/中国天气官方预警；
     * - 若当天晚霞概率高（>=65%）且尚未日落结束，单独给出醒目的晚霞概率提示。
     */
    fun deriveSmartAlert(
        snapshot: WeatherSnapshot?,
        barometer: BarometerReading?,
        astronomy: AstronomyInfo? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): SmartWeatherAlert? {
        val snap = snapshot ?: return null

        // 1. 华风/中国气象台官方气象预警（最高优先级）
        val official = snap.officialAlerts.firstOrNull()
        if (official != null && official.title.isNotBlank()) {
            val short = listOf(official.type, official.level)
                .filter { it.isNotBlank() }
                .joinToString("")
                .ifBlank { official.title }
            return SmartWeatherAlert(
                label = "${short}预警",
                isWarning = true,
                kind = SmartAlertKind.OFFICIAL_WARNING,
                detail = official.title
            )
        }

        // 2. 手表硬件气压骤降
        if (barometer?.isStormRisk == true) {
            return SmartWeatherAlert(
                label = "气压骤降 · 警惕变天",
                isWarning = true,
                kind = SmartAlertKind.STORM_PRESSURE
            )
        }

        // 3. 未来 3 小时内有降水（严格按当前时间过滤过期时段）
        val soonRain = snap.hourly
            .filter { it.epochMillis in (nowMillis - 20 * 60_000L)..(nowMillis + 3 * 3600_000L + 20 * 60_000L) }
            .firstOrNull { it.precipitationProb >= 55 }
        if (soonRain != null) {
            val whenText = if (abs(soonRain.epochMillis - nowMillis) <= 35 * 60_000L) "即将" else soonRain.hourLabel
            return SmartWeatherAlert(
                label = "$whenText 降水 ${soonRain.precipitationProb}%",
                isWarning = true,
                kind = SmartAlertKind.RAIN_SOON
            )
        }

        // 4. 大风 / 强阵风
        val gusts = snap.current.windGustsKmh ?: 0.0
        if (snap.current.windSpeedKmh >= 39.0 || gusts >= 55.0) {
            val display = maxOf(snap.current.windSpeedKmh, gusts).roundToInt()
            return SmartWeatherAlert(
                label = "阵风 ${display} km/h · 注意防风",
                isWarning = true,
                kind = SmartAlertKind.WIND
            )
        }

        // 5. 高紫外线
        if (snap.current.uvIndex >= 8.0 && snap.current.isDay) {
            return SmartWeatherAlert(
                label = "极强紫外线 · 注意防晒",
                isWarning = true,
                kind = SmartAlertKind.UV
            )
        }

        // 6. 重污染
        if (snap.airQuality.aqi > 150) {
            return SmartWeatherAlert(
                label = "空气${snap.airQuality.levelLabel} · 减少户外",
                isWarning = true,
                kind = SmartAlertKind.AQI
            )
        }

        // 7. 当天晚霞概率高（>=65%）且处于日落结束前：单独优雅提示晚霞概率
        val cityTz = SimpleTimeZone(snap.utcOffsetSeconds * 1000, "CITY_TZ")
        val nowCal = Calendar.getInstance(cityTz).apply { timeInMillis = nowMillis }
        val nowMin = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)
        val glow = snap.sunsetGlow

        if (astronomy != null) {
            if (glow.sunsetScore >= 65 && nowMin <= astronomy.sunsetMinute + 25) {
                val window = "${AstronomyEngine.formatMinute(astronomy.goldenHourStartMinute)}–${AstronomyEngine.formatMinute(astronomy.sunsetMinute)}"
                return SmartWeatherAlert(
                    label = "今日晚霞 ${glow.sunsetScore}% · $window",
                    isWarning = false,
                    kind = SmartAlertKind.SUNSET_GLOW
                )
            }
            if (glow.sunriseScore >= 65 && nowMin in (astronomy.sunriseMinute - 120)..(astronomy.sunriseMinute + 20)) {
                return SmartWeatherAlert(
                    label = "今日朝霞 ${glow.sunriseScore}% · 适宜观赏",
                    isWarning = false,
                    kind = SmartAlertKind.SUNRISE_GLOW
                )
            }
        } else if (glow.sunsetScore >= 65) {
            return SmartWeatherAlert(
                label = "今日晚霞概率 ${glow.sunsetScore}%",
                isWarning = false,
                kind = SmartAlertKind.SUNSET_GLOW
            )
        }

        return null
    }
}
