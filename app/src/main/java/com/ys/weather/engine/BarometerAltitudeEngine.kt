package com.ys.weather.engine

import com.ys.weather.model.BarometerReading
import com.ys.weather.model.PressureSample
import com.ys.weather.model.SmartWeatherAlert
import com.ys.weather.model.WeatherSnapshot
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 手表气压计反推海拔与气压变天预警引擎：
 * 结合 Open-Meteo 实时海平面气压 (QNH) 与实测气温，使用国际压高公式 (Hypsometric Formula)
 * 比标准 1013.25 hPa 静态换算精度高一个量级，并基于 3 小时气压变化率判断变天风险。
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

        val delta3h = compute3HourDelta(localP, history, nowMillis)
        val (trendLabel, isStormRisk) = classifyTrend(delta3h)

        return BarometerReading(
            sensorPressureHpa = localP,
            seaLevelPressureHpa = qnh,
            altitudeMeters = altitudeMeters,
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
        // 寻找 20 分钟前至 6 小时前之间最接近 3 小时前的样本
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
     * 提炼极简 1 条最值得关注的气象提示，避免信息过载
     */
    fun deriveSmartAlert(
        snapshot: WeatherSnapshot?,
        barometer: BarometerReading?
    ): SmartWeatherAlert? {
        if (barometer?.isStormRisk == true) {
            return SmartWeatherAlert("气压骤降 · 警惕变天", isWarning = true)
        }
        val snap = snapshot ?: return null
        val soonRain = snap.hourly.take(3).firstOrNull { it.precipitationProb >= 60 }
        if (soonRain != null) {
            return SmartWeatherAlert("${soonRain.hourLabel} 降水 ${soonRain.precipitationProb}%", isWarning = true)
        }
        if (snap.current.windSpeedKmh >= 39.0) {
            return SmartWeatherAlert("大风 · 阵风 ${snap.current.windSpeedKmh.roundToInt()}km/h", isWarning = true)
        }
        if (snap.current.uvIndex >= 8.0 && snap.current.isDay) {
            return SmartWeatherAlert("极强紫外线 · 注意防晒", isWarning = true)
        }
        if (snap.airQuality.aqi > 150) {
            return SmartWeatherAlert("空气${snap.airQuality.levelLabel} · 减少户外", isWarning = true)
        }
        return null
    }
}
