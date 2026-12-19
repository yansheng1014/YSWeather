package com.ys.weather.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import java.util.Calendar
import java.util.SimpleTimeZone
import kotlin.math.abs

@Immutable
@Serializable
data class CityLocation(
    val id: String,
    val name: String,
    val admin: String = "",
    val latitude: Double,
    val longitude: Double,
    val isCurrentGps: Boolean = false
)

@Serializable
enum class WeatherCategory {
    CLEAR,
    PARTLY_CLOUDY,
    CLOUDY,
    FOG,
    DRIZZLE,
    RAIN,
    HEAVY_RAIN,
    SNOW,
    THUNDERSTORM
}

enum class SkyTimePhase {
    DAWN,
    DAY,
    GOLDEN_HOUR,
    DUSK,
    NIGHT
}

@Immutable
@Serializable
data class OfficialWeatherAlert(
    val title: String,
    val level: String = "",
    val type: String = "",
    val issueTime: String = ""
)

@Immutable
@Serializable
data class HuafengObservation(
    val stationCode: String,
    val stationName: String,
    val obsTime: String = "",
    val tempC: Double? = null,
    val weatherLabel: String = "",
    val humidityPercent: Int? = null,
    val windDir: String = "",
    val windScale: String = "",
    val windSpeedKmh: Double? = null,
    val pressureHpa: Double? = null,
    val visibilityKm: Double? = null,
    val aqi: Int? = null,
    val pm25: Double? = null
)

@Immutable
@Serializable
data class CurrentWeather(
    val temperatureC: Double,
    val apparentTempC: Double,
    val weatherCode: Int,
    val isDay: Boolean,
    val humidityPercent: Int,
    val dewPointC: Double,
    val pressureHpa: Double,
    val windSpeedKmh: Double,
    val windDirectionDeg: Int,
    val uvIndex: Double,
    val visibilityKm: Double,
    val cloudCoverPercent: Int,
    val cloudLowPercent: Int,
    val cloudMidPercent: Int,
    val cloudHighPercent: Int,
    val precipitationMm: Double,
    val surfacePressureHpa: Double? = null,
    val windGustsKmh: Double? = null,
    val overrideLabel: String? = null
) {
    val category: WeatherCategory get() = wmoToCategory(weatherCode)
    val label: String get() = overrideLabel?.takeIf { it.isNotBlank() } ?: wmoToChineseLabel(weatherCode)
}

@Immutable
@Serializable
data class HourlyPoint(
    val epochMillis: Long,
    val hourLabel: String,
    val temperatureC: Double,
    val weatherCode: Int,
    val isDay: Boolean,
    val precipitationProb: Int,
    val windSpeedKmh: Double,
    val cloudLow: Int,
    val cloudMid: Int,
    val cloudHigh: Int,
    val humidity: Int,
    val visibilityKm: Double,
    val apparentTempC: Double? = null,
    val windGustsKmh: Double? = null,
    val isDayBoundary: Boolean = false
) {
    val category: WeatherCategory get() = wmoToCategory(weatherCode)
}

@Immutable
@Serializable
data class DailyPoint(
    val dateIso: String,
    val dayLabel: String,
    val weatherCode: Int,
    val tempMinC: Double,
    val tempMaxC: Double,
    val precipitationProbMax: Int,
    val uvIndexMax: Double,
    val sunriseIso: String = "",
    val sunsetIso: String = ""
) {
    val category: WeatherCategory get() = wmoToCategory(weatherCode)
    val label: String get() = wmoToChineseLabel(weatherCode)
}

@Immutable
@Serializable
data class AirQualityData(
    val aqi: Int,
    val pm25: Double,
    val pm10: Double,
    val ozone: Double
) {
    val levelLabel: String
        get() = when {
            aqi <= 50 -> "优"
            aqi <= 100 -> "良"
            aqi <= 150 -> "轻度"
            aqi <= 200 -> "中度"
            aqi <= 300 -> "重度"
            else -> "严重"
        }
}

@Immutable
@Serializable
data class SunsetGlowForecast(
    val sunsetScore: Int,
    val sunriseScore: Int,
    val sunsetGrade: String,
    val sunriseGrade: String,
    val highCloudPercent: Int,
    val visibilityKm: Double
)

@Immutable
@Serializable
data class AstronomyInfo(
    val sunriseMinute: Int,
    val sunsetMinute: Int,
    val solarNoonMinute: Int,
    val goldenHourStartMinute: Int,
    val blueHourEndMinute: Int,
    val moonriseMinute: Int,
    val moonsetMinute: Int,
    val moonPhaseFraction: Double,   // 0.0 = 新月, 0.5 = 满月, 1.0 = 新月
    val moonIllumination: Double,    // 0.0 .. 1.0
    val moonAgeDays: Double,         // 0.0 .. 29.53
    val moonPhaseName: String
)

@Immutable
@Serializable
data class PressureSample(
    val timestampMillis: Long,
    val pressureHpa: Float
)

@Immutable
data class BarometerReading(
    val sensorPressureHpa: Float,
    val seaLevelPressureHpa: Float,
    val altitudeMeters: Double,
    val terrainElevationMeters: Double? = null,
    val elevationDiffMeters: Double? = null,
    val delta3hHpa: Float?,
    val trendLabel: String,
    val isStormRisk: Boolean,
    val isFromHardwareSensor: Boolean
)

enum class SmartAlertKind {
    OFFICIAL_WARNING,
    STORM_PRESSURE,
    RAIN_SOON,
    WIND,
    UV,
    AQI,
    SUNSET_GLOW,
    SUNRISE_GLOW,
    GENERAL
}

@Immutable
data class SmartWeatherAlert(
    val label: String,
    val isWarning: Boolean,
    val kind: SmartAlertKind = SmartAlertKind.GENERAL,
    val detail: String = ""
)

@Immutable
@Serializable
data class WeatherSnapshot(
    val city: CityLocation,
    val updatedAtMillis: Long,
    val current: CurrentWeather,
    val hourly: List<HourlyPoint>,
    val daily: List<DailyPoint>,
    val airQuality: AirQualityData,
    val sunsetGlow: SunsetGlowForecast,
    val isFromCache: Boolean = false,
    val elevationMeters: Double? = null,
    val utcOffsetSeconds: Int = 28800,
    val dataSourceLabel: String = "Open-Meteo",
    val huafengObs: HuafengObservation? = null,
    val officialAlerts: List<OfficialWeatherAlert> = emptyList(),
    val isProjectedFromCache: Boolean = false,
    val projectedAtMillis: Long = 0L
) {
    /**
     * 按给定当前时间戳动态推演快照：
     * - 离线/无网或缓存超过一定时间时，自动将 24 小时序列推进到当前整点；
     * - 同步推演当前气温、天气、昼夜、湿度、风速、云量、能见度；
     * - 严格使用城市自身 UTC 偏移标识跨日节点，避免跨时区错位。
     */
    fun projectAt(nowMillis: Long): WeatherSnapshot {
        if (hourly.isEmpty()) return copy(projectedAtMillis = nowMillis)

        val cityTz = SimpleTimeZone(utcOffsetSeconds * 1000, "CITY_TZ")
        val nowCal = Calendar.getInstance(cityTz).apply { timeInMillis = nowMillis }
        val nowDayKey = nowCal.get(Calendar.YEAR) * 1000 + nowCal.get(Calendar.DAY_OF_YEAR)

        // 找到当前及未来的逐小时节点（容忍 30 分钟内仍显示当前整点）
        val upcoming = hourly.filter { it.epochMillis >= nowMillis - 30 * 60_000L }
        val activeWindow = if (upcoming.size >= 2) {
            upcoming.take(24)
        } else {
            // 若缓存时间过久已全部过期，保留末尾节点避免空白
            hourly.takeLast(minOf(24, hourly.size))
        }

        // 标注跨日边界（供 24 小时折线绘制「明天」分割）
        val enrichedWindow = activeWindow.mapIndexed { idx, pt ->
            val cal = Calendar.getInstance(cityTz).apply { timeInMillis = pt.epochMillis }
            val dayKey = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
            val prevDayKey = if (idx > 0) {
                val pCal = Calendar.getInstance(cityTz).apply { timeInMillis = activeWindow[idx - 1].epochMillis }
                pCal.get(Calendar.YEAR) * 1000 + pCal.get(Calendar.DAY_OF_YEAR)
            } else {
                nowDayKey
            }
            val label = "%02d:00".format(cal.get(Calendar.HOUR_OF_DAY))
            pt.copy(
                hourLabel = label,
                isDayBoundary = idx > 0 && dayKey != prevDayKey
            )
        }

        // 若数据较陈旧 (>= 35 分钟) 或处于离线状态，则用最接近当前时刻的小时预报推进实况显示
        val ageMillis = nowMillis - updatedAtMillis
        val matched = hourly.minByOrNull { abs(it.epochMillis - nowMillis) }
        val shouldProjectCurrent = matched != null &&
            (isFromCache || ageMillis >= 35 * 60_000L) &&
            abs(matched.epochMillis - nowMillis) <= 3 * 3600_000L

        val projectedCurrent = if (shouldProjectCurrent && matched != null) {
            val apparentDelta = current.apparentTempC - current.temperatureC
            val projectedApparent = matched.apparentTempC ?: (matched.temperatureC + apparentDelta)
            val projectedCloudTotal = ((matched.cloudLow * 0.45 + matched.cloudMid * 0.35 + matched.cloudHigh * 0.20))
                .toInt().coerceIn(0, 100)
            current.copy(
                temperatureC = matched.temperatureC,
                apparentTempC = projectedApparent,
                weatherCode = matched.weatherCode,
                isDay = matched.isDay,
                humidityPercent = matched.humidity,
                windSpeedKmh = matched.windSpeedKmh,
                windGustsKmh = matched.windGustsKmh ?: current.windGustsKmh,
                visibilityKm = matched.visibilityKm,
                cloudCoverPercent = maxOf(projectedCloudTotal, matched.cloudLow / 2),
                cloudLowPercent = matched.cloudLow,
                cloudMidPercent = matched.cloudMid,
                cloudHighPercent = matched.cloudHigh,
                overrideLabel = null
            )
        } else {
            current
        }

        return copy(
            current = projectedCurrent,
            hourly = enrichedWindow,
            isProjectedFromCache = shouldProjectCurrent,
            projectedAtMillis = nowMillis
        )
    }
}

fun resolveSkyTimePhase(
    nowMinuteOfDay: Int,
    astronomy: AstronomyInfo,
    isDayFallback: Boolean
): SkyTimePhase {
    val sr = astronomy.sunriseMinute
    val ss = astronomy.sunsetMinute
    return when {
        nowMinuteOfDay in (sr - 42)..(sr + 38) -> SkyTimePhase.DAWN
        nowMinuteOfDay in (sr + 39) until (ss - 65) -> SkyTimePhase.DAY
        nowMinuteOfDay in (ss - 65)..(ss + 22) -> SkyTimePhase.GOLDEN_HOUR
        nowMinuteOfDay in (ss + 23)..(ss + 72) -> SkyTimePhase.DUSK
        nowMinuteOfDay < (sr - 42) || nowMinuteOfDay > (ss + 72) -> SkyTimePhase.NIGHT
        isDayFallback -> SkyTimePhase.DAY
        else -> SkyTimePhase.NIGHT
    }
}

fun wmoToCategory(code: Int): WeatherCategory = when (code) {
    0 -> WeatherCategory.CLEAR
    1, 2 -> WeatherCategory.PARTLY_CLOUDY
    3 -> WeatherCategory.CLOUDY
    45, 48 -> WeatherCategory.FOG
    51, 53, 55, 56, 57 -> WeatherCategory.DRIZZLE
    61, 63, 80, 81 -> WeatherCategory.RAIN
    65, 66, 67, 82 -> WeatherCategory.HEAVY_RAIN
    71, 73, 75, 77, 85, 86 -> WeatherCategory.SNOW
    95, 96, 99 -> WeatherCategory.THUNDERSTORM
    else -> WeatherCategory.PARTLY_CLOUDY
}

fun wmoToChineseLabel(code: Int): String = when (code) {
    0 -> "晴"
    1 -> "晴间多云"
    2 -> "多云"
    3 -> "阴"
    45 -> "雾"
    48 -> "冻雾"
    51 -> "毛毛雨"
    53 -> "小雨"
    55 -> "中雨"
    56, 57 -> "冻雨"
    61 -> "小雨"
    63 -> "中雨"
    65 -> "大雨"
    66, 67 -> "冻雨"
    71 -> "小雪"
    73 -> "中雪"
    75 -> "大雪"
    77 -> "雪粒"
    80 -> "阵雨"
    81 -> "中阵雨"
    82 -> "暴雨"
    85, 86 -> "阵雪"
    95 -> "雷阵雨"
    96, 99 -> "雷暴冰雹"
    else -> "多云"
}

fun windDirectionChinese(deg: Int): String {
    val dirs = arrayOf("北", "东北", "东", "东南", "南", "西南", "西", "西北")
    val idx = (((deg % 360) + 360) % 360 + 22.5) / 45.0
    return dirs[idx.toInt() % 8] + "风"
}

fun windSpeedToBeaufort(kmh: Double): Int = when {
    kmh < 1 -> 0
    kmh < 6 -> 1
    kmh < 12 -> 2
    kmh < 20 -> 3
    kmh < 29 -> 4
    kmh < 39 -> 5
    kmh < 50 -> 6
    kmh < 62 -> 7
    kmh < 75 -> 8
    kmh < 89 -> 9
    kmh < 103 -> 10
    kmh < 118 -> 11
    else -> 12
}
