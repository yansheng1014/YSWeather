package com.ys.weather.engine

import com.ys.weather.model.AstronomyInfo
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * 纯本地高精度天文引擎（零网络依赖，离线 100% 可用）：
 * - 基于 NOAA 太阳位置算法计算日出、日落、正午、黄金时刻、蓝调时刻
 * - 基于朔望月周期计算精确月龄、月相照明度、相位名称与月升月落时刻
 */
object AstronomyEngine {

    private const val SYNODIC_MONTH = 29.530588853
    // 2000-01-06 18:14 UTC 新月参考儒略日
    private const val KNOWN_NEW_MOON_JD = 2451550.2597

    fun compute(
        latitude: Double,
        longitude: Double,
        epochMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): AstronomyInfo {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMillis }
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val tzOffsetHours = timeZone.getOffset(epochMillis) / 3_600_000.0

        // NOAA 简化太阳方程
        val gamma = 2.0 * PI / 365.0 * (dayOfYear - 1)
        val eqTime = 229.18 * (
            0.000075 +
                0.001868 * cos(gamma) -
                0.032077 * sin(gamma) -
                0.014615 * cos(2 * gamma) -
                0.040849 * sin(2 * gamma)
            )
        val decl = 0.006918 -
            0.399912 * cos(gamma) +
            0.070257 * sin(gamma) -
            0.006758 * cos(2 * gamma) +
            0.000907 * sin(2 * gamma) -
            0.002697 * cos(3 * gamma) +
            0.00148 * sin(3 * gamma)

        val latRad = Math.toRadians(latitude)
        val zenithRad = Math.toRadians(90.833)
        val cosHa = (cos(zenithRad) / (cos(latRad) * cos(decl)) - tan(latRad) * tan(decl))
            .coerceIn(-1.0, 1.0)
        val haDeg = Math.toDegrees(acos(cosHa))

        val solarNoon = (720.0 - 4.0 * longitude - eqTime + tzOffsetHours * 60.0)
        val sunrise = (solarNoon - haDeg * 4.0).toInt().coerceIn(0, 1439)
        val sunset = (solarNoon + haDeg * 4.0).toInt().coerceIn(0, 1439)
        val noonMin = solarNoon.toInt().coerceIn(0, 1439)

        val goldenStart = (sunset - 36).coerceIn(0, 1439)
        val blueEnd = (sunset + 28).coerceIn(0, 1439)

        // 儒略日与月相计算
        val jd = epochMillis / 86_400_000.0 + 2440587.5
        val cycles = (jd - KNOWN_NEW_MOON_JD) / SYNODIC_MONTH
        val phase = cycles - floor(cycles) // 0..1
        val ageDays = phase * SYNODIC_MONTH
        val illumination = (1.0 - cos(2.0 * PI * phase)) / 2.0

        // 月升月落：新月与太阳同升落，每过一天推迟约 48.8 分钟
        val lunarLagMinutes = (phase * 1440.0).toInt()
        val moonrise = (sunrise + lunarLagMinutes) % 1440
        val moonset = (sunset + lunarLagMinutes) % 1440

        return AstronomyInfo(
            sunriseMinute = sunrise,
            sunsetMinute = sunset,
            solarNoonMinute = noonMin,
            goldenHourStartMinute = goldenStart,
            blueHourEndMinute = blueEnd,
            moonriseMinute = moonrise,
            moonsetMinute = moonset,
            moonPhaseFraction = phase,
            moonIllumination = illumination,
            moonAgeDays = ageDays,
            moonPhaseName = phaseToChineseName(phase)
        )
    }

    /**
     * 计算指定分钟 (0..1439) 太阳的归一化高度 (-1.0 .. 1.0)，用于绘制精准正弦轨迹动画
     */
    fun sunNormalizedElevation(minuteOfDay: Int, info: AstronomyInfo): Float {
        val sr = info.sunriseMinute.toFloat()
        val ss = info.sunsetMinute.toFloat()
        val m = minuteOfDay.toFloat()
        return if (m in sr..ss && ss > sr) {
            val progress = (m - sr) / (ss - sr) // 0..1
            sin(progress * PI).toFloat()
        } else {
            val nightLen = (1440f - (ss - sr)).coerceAtLeast(1f)
            val nightElapsed = if (m > ss) (m - ss) else (1440f - ss + m)
            val progress = (nightElapsed / nightLen).coerceIn(0f, 1f)
            -sin(progress * PI).toFloat()
        }
    }

    /**
     * 计算指定分钟 (0..1439) 月亮的归一化高度 (-1.0 .. 1.0)
     */
    fun moonNormalizedElevation(minuteOfDay: Int, info: AstronomyInfo): Float {
        val mr = info.moonriseMinute.toFloat()
        val ms = info.moonsetMinute.toFloat()
        val m = minuteOfDay.toFloat()
        val upSpan = if (ms >= mr) (ms - mr) else (1440f - mr + ms)
        val sinceRise = if (m >= mr) (m - mr) else (1440f - mr + m)
        return if (sinceRise <= upSpan && upSpan > 1f) {
            sin((sinceRise / upSpan) * PI).toFloat()
        } else {
            val downSpan = (1440f - upSpan).coerceAtLeast(1f)
            val sinceSet = (sinceRise - upSpan).coerceIn(0f, downSpan)
            -sin((sinceSet / downSpan) * PI).toFloat()
        }
    }

    fun formatMinute(minuteOfDay: Int): String {
        val norm = ((minuteOfDay % 1440) + 1440) % 1440
        val h = norm / 60
        val m = norm % 60
        return "%02d:%02d".format(h, m)
    }

    private fun phaseToChineseName(phase: Double): String = when {
        phase < 0.03 || phase >= 0.97 -> "新月"
        phase < 0.22 -> "蛾眉月"
        phase < 0.28 -> "上弦月"
        phase < 0.47 -> "盈凸月"
        phase < 0.53 -> "满月"
        phase < 0.72 -> "亏凸月"
        phase < 0.78 -> "下弦月"
        else -> "残月"
    }
}
