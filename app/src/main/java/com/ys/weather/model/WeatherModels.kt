package com.ys.weather.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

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
    val precipitationMm: Double
) {
    val category: WeatherCategory get() = wmoToCategory(weatherCode)
    val label: String get() = wmoToChineseLabel(weatherCode)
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
    val visibilityKm: Double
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
    val delta3hHpa: Float?,
    val trendLabel: String,
    val isStormRisk: Boolean,
    val isFromHardwareSensor: Boolean
)

@Immutable
data class SmartWeatherAlert(
    val label: String,
    val isWarning: Boolean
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
    val isFromCache: Boolean = false
)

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
