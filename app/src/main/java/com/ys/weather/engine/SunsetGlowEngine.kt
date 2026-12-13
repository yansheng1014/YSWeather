package com.ys.weather.engine

import com.ys.weather.model.AirQualityData
import com.ys.weather.model.CurrentWeather
import com.ys.weather.model.HourlyPoint
import com.ys.weather.model.SunsetGlowForecast
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 晚霞 / 朝霞物理概率模型：
 * 依据瑞利/米氏散射规律与大气云层结构评估火烧云概率：
 * - 最佳高云量 (cloudHigh): 35%~75%（高空卷云/卷积云最易被低角度红光照亮）
 * - 适度中云量 (cloudMid): 20%~55%（增强层次感）
 * - 低云量惩罚 (cloudLow): >60% 易遮挡地平线光线，大幅降低概率
 * - 能见度 & 空气质量: 高能见度 (>12km) 且 AQI 洁净 (<90) 红光穿透距离更长
 * - 相对湿度: 35%~72% 最佳，过高易起雾发灰
 */
object SunsetGlowEngine {

    fun calculate(
        current: CurrentWeather,
        hourly: List<HourlyPoint>,
        airQuality: AirQualityData
    ): SunsetGlowForecast {
        // 选取傍晚 (17~19点) 的逐小时数据评估今日晚霞，若无则用当前数据
        val sunsetTarget = hourly.firstOrNull {
            it.hourLabel.startsWith("18") || it.hourLabel.startsWith("17") || it.hourLabel.startsWith("19")
        }
        val sunriseTarget = hourly.firstOrNull {
            it.hourLabel.startsWith("06") || it.hourLabel.startsWith("05") || it.hourLabel.startsWith("07")
        }

        val sunsetScore = if (sunsetTarget != null) {
            scoreGlow(
                cloudHigh = sunsetTarget.cloudHigh,
                cloudMid = sunsetTarget.cloudMid,
                cloudLow = sunsetTarget.cloudLow,
                humidity = sunsetTarget.humidity,
                visibilityKm = sunsetTarget.visibilityKm,
                aqi = airQuality.aqi,
                precipProb = sunsetTarget.precipitationProb
            )
        } else {
            scoreGlow(
                cloudHigh = current.cloudHighPercent,
                cloudMid = current.cloudMidPercent,
                cloudLow = current.cloudLowPercent,
                humidity = current.humidityPercent,
                visibilityKm = current.visibilityKm,
                aqi = airQuality.aqi,
                precipProb = if (current.precipitationMm > 0.2) 70 else 10
            )
        }

        val sunriseScore = if (sunriseTarget != null) {
            scoreGlow(
                cloudHigh = sunriseTarget.cloudHigh,
                cloudMid = sunriseTarget.cloudMid,
                cloudLow = sunriseTarget.cloudLow,
                humidity = sunriseTarget.humidity,
                visibilityKm = sunriseTarget.visibilityKm,
                aqi = airQuality.aqi,
                precipProb = sunriseTarget.precipitationProb
            )
        } else {
            (sunsetScore * 0.85).roundToInt().coerceIn(5, 95)
        }

        return SunsetGlowForecast(
            sunsetScore = sunsetScore,
            sunriseScore = sunriseScore,
            sunsetGrade = gradeFor(sunsetScore),
            sunriseGrade = gradeFor(sunriseScore),
            highCloudPercent = sunsetTarget?.cloudHigh ?: current.cloudHighPercent,
            visibilityKm = sunsetTarget?.visibilityKm ?: current.visibilityKm
        )
    }

    private fun scoreGlow(
        cloudHigh: Int,
        cloudMid: Int,
        cloudLow: Int,
        humidity: Int,
        visibilityKm: Double,
        aqi: Int,
        precipProb: Int
    ): Int {
        // 1. 高云得分 (0..42)：以 52% 为峰值
        val highIdeal = (1.0 - abs(cloudHigh - 52) / 58.0).coerceIn(0.0, 1.0)
        val highScore = highIdeal * 42.0

        // 2. 中云得分 (0..24)：以 38% 为峰值
        val midIdeal = (1.0 - abs(cloudMid - 38) / 55.0).coerceIn(0.0, 1.0)
        val midScore = midIdeal * 24.0

        // 3. 纯净天空保底（晴空也有柔和晚霞余晖）
        val clearSkyBonus = if (cloudHigh < 15 && cloudMid < 15 && cloudLow < 15) 18.0 else 0.0

        // 4. 能见度 & AQI 透光得分 (0..22)
        val visScore = ((visibilityKm / 20.0).coerceIn(0.1, 1.0)) * 14.0
        val aqiScore = ((1.0 - (aqi - 25).coerceAtLeast(0) / 180.0).coerceIn(0.1, 1.0)) * 8.0

        // 5. 湿度得分 (0..12)：52% 附近最优
        val humScore = (1.0 - abs(humidity - 52) / 55.0).coerceIn(0.0, 1.0) * 12.0

        // 6. 低云与降水遮挡系数
        val lowCloudFactor = when {
            cloudLow <= 25 -> 1.0
            cloudLow <= 60 -> 1.0 - (cloudLow - 25) * 0.011
            else -> (0.61 - (cloudLow - 60) * 0.012).coerceAtLeast(0.15)
        }
        val rainFactor = when {
            precipProb <= 20 -> 1.0
            precipProb <= 55 -> 0.82
            else -> 0.45
        }

        val raw = (highScore + midScore + clearSkyBonus + visScore + aqiScore + humScore) * lowCloudFactor * rainFactor
        return raw.roundToInt().coerceIn(5, 98)
    }

    private fun gradeFor(score: Int): String = when {
        score >= 82 -> "绝佳"
        score >= 65 -> "极佳"
        score >= 48 -> "较佳"
        score >= 30 -> "一般"
        else -> "偏低"
    }
}
