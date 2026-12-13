package com.ys.weather.data.network

import com.ys.weather.engine.SunsetGlowEngine
import com.ys.weather.model.AirQualityData
import com.ys.weather.model.CityLocation
import com.ys.weather.model.CurrentWeather
import com.ys.weather.model.DailyPoint
import com.ys.weather.model.HourlyPoint
import com.ys.weather.model.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class OpenMeteoClient {

    companion object {
        private val sharedJson = Json { ignoreUnknownKeys = true }
        private val sharedHttp: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .callTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()
        }
    }

    private val json get() = sharedJson
    private val http get() = sharedHttp

    suspend fun fetchWeather(city: CityLocation): WeatherSnapshot = coroutineScope {
        val forecastDeferred = async(Dispatchers.IO) { fetchForecastJson(city.latitude, city.longitude) }
        val aqiDeferred = async(Dispatchers.IO) {
            runCatching { fetchAirQuality(city.latitude, city.longitude) }
                .getOrDefault(AirQualityData(aqi = 35, pm25 = 12.0, pm10 = 24.0, ozone = 48.0))
        }

        val forecastObj = forecastDeferred.await()
        val airQuality = aqiDeferred.await()

        val currentObj = forecastObj["current"]?.jsonObject
            ?: error("Missing current weather payload")
        val hourlyObj = forecastObj["hourly"]?.jsonObject
            ?: error("Missing hourly weather payload")
        val dailyObj = forecastObj["daily"]?.jsonObject
            ?: error("Missing daily weather payload")

        val hourlyList = parseHourly(hourlyObj)
        val dailyList = parseDaily(dailyObj)

        val currentHour = hourlyList.firstOrNull()
        val current = CurrentWeather(
            temperatureC = currentObj.double("temperature_2m", 20.0),
            apparentTempC = currentObj.double("apparent_temperature", currentObj.double("temperature_2m", 20.0)),
            weatherCode = currentObj.int("weather_code", 0),
            isDay = currentObj.int("is_day", 1) == 1,
            humidityPercent = currentObj.int("relative_humidity_2m", 50),
            dewPointC = currentObj.double("dew_point_2m", 12.0),
            pressureHpa = currentObj.double("pressure_msl", 1013.0),
            windSpeedKmh = currentObj.double("wind_speed_10m", 8.0),
            windDirectionDeg = currentObj.int("wind_direction_10m", 135),
            uvIndex = currentObj.double("uv_index", dailyList.firstOrNull()?.uvIndexMax ?: 2.0),
            visibilityKm = (currentHour?.visibilityKm ?: 15.0),
            cloudCoverPercent = currentObj.int("cloud_cover", 20),
            cloudLowPercent = currentHour?.cloudLow ?: 15,
            cloudMidPercent = currentHour?.cloudMid ?: 20,
            cloudHighPercent = currentHour?.cloudHigh ?: 35,
            precipitationMm = currentObj.double("precipitation", 0.0)
        )

        val sunsetGlow = SunsetGlowEngine.calculate(current, hourlyList, airQuality)

        WeatherSnapshot(
            city = city,
            updatedAtMillis = System.currentTimeMillis(),
            current = current,
            hourly = hourlyList,
            daily = dailyList,
            airQuality = airQuality,
            sunsetGlow = sunsetGlow,
            isFromCache = false
        )
    }

    /**
     * 免 Key 国内 IP 定位兜底（无 GMS 时 GPS 不可用可秒级定位）
     */
    suspend fun fetchIpCity(): CityLocation? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("http://ip-api.com/json/?lang=zh-CN&fields=status,city,regionName,lat,lon")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string() ?: return@runCatching null
                val obj = json.parseToJsonElement(body).jsonObject
                if (obj["status"]?.jsonPrimitive?.content != "success") return@runCatching null
                val cityName = obj["city"]?.jsonPrimitive?.content?.removeSuffix("市").orEmpty()
                val region = obj["regionName"]?.jsonPrimitive?.content?.removeSuffix("省").orEmpty()
                val lat = obj["lat"]?.jsonPrimitive?.doubleOrNull ?: return@runCatching null
                val lon = obj["lon"]?.jsonPrimitive?.doubleOrNull ?: return@runCatching null
                if (cityName.isBlank()) return@runCatching null
                CityLocation(
                    id = "ip_${lat.toInt()}_${lon.toInt()}",
                    name = cityName,
                    admin = region,
                    latitude = lat,
                    longitude = lon,
                    isCurrentGps = true
                )
            }
        }.getOrNull()
    }

    private fun fetchForecastJson(lat: Double, lon: Double): JsonObject {
        val url = buildString {
            append("https://api.open-meteo.com/v1/forecast")
            append("?latitude=").append(lat)
            append("&longitude=").append(lon)
            append("&timezone=auto")
            append("&forecast_days=7")
            append("&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code,cloud_cover,pressure_msl,wind_speed_10m,wind_direction_10m,dew_point_2m,uv_index")
            append("&hourly=temperature_2m,relative_humidity_2m,precipitation_probability,weather_code,cloud_cover_low,cloud_cover_mid,cloud_cover_high,visibility,wind_speed_10m,is_day")
            append("&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max")
        }
        val req = Request.Builder().url(url).build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val body = resp.body?.string() ?: error("Empty forecast response")
            return json.parseToJsonElement(body).jsonObject
        }
    }

    private fun fetchAirQuality(lat: Double, lon: Double): AirQualityData {
        val url = "https://air-quality-api.open-meteo.com/v1/air-quality" +
            "?latitude=$lat&longitude=$lon&current=us_aqi,pm2_5,pm10,ozone&timezone=auto"
        val req = Request.Builder().url(url).build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("AQI HTTP ${resp.code}")
            val body = resp.body?.string() ?: error("Empty AQI response")
            val cur = json.parseToJsonElement(body).jsonObject["current"]?.jsonObject
                ?: error("Missing AQI current")
            return AirQualityData(
                aqi = cur.int("us_aqi", 35),
                pm25 = cur.double("pm2_5", 12.0),
                pm10 = cur.double("pm10", 24.0),
                ozone = cur.double("ozone", 45.0)
            )
        }
    }

    private fun parseHourly(obj: JsonObject): List<HourlyPoint> {
        val times = obj["time"]?.jsonArray ?: return emptyList()
        val temps = obj["temperature_2m"]?.jsonArray ?: return emptyList()
        val codes = obj["weather_code"]?.jsonArray
        val isDays = obj["is_day"]?.jsonArray
        val probs = obj["precipitation_probability"]?.jsonArray
        val winds = obj["wind_speed_10m"]?.jsonArray
        val cLow = obj["cloud_cover_low"]?.jsonArray
        val cMid = obj["cloud_cover_mid"]?.jsonArray
        val cHigh = obj["cloud_cover_high"]?.jsonArray
        val hums = obj["relative_humidity_2m"]?.jsonArray
        val vis = obj["visibility"]?.jsonArray

        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }
        val nowMinusHalfHour = System.currentTimeMillis() - 30 * 60_000L

        val result = ArrayList<HourlyPoint>(24)
        for (i in 0 until times.size) {
            val iso = times[i].jsonPrimitive.content
            val millis = runCatching { sdf.parse(iso)?.time }.getOrNull() ?: continue
            if (millis < nowMinusHalfHour) continue
            val hourLabel = iso.substringAfter('T', "00:00").take(5)
            result.add(
                HourlyPoint(
                    epochMillis = millis,
                    hourLabel = hourLabel,
                    temperatureC = temps.doubleAt(i, 20.0),
                    weatherCode = codes?.intAt(i, 0) ?: 0,
                    isDay = (isDays?.intAt(i, 1) ?: 1) == 1,
                    precipitationProb = probs?.intAt(i, 0) ?: 0,
                    windSpeedKmh = winds?.doubleAt(i, 5.0) ?: 5.0,
                    cloudLow = cLow?.intAt(i, 10) ?: 10,
                    cloudMid = cMid?.intAt(i, 20) ?: 20,
                    cloudHigh = cHigh?.intAt(i, 30) ?: 30,
                    humidity = hums?.intAt(i, 50) ?: 50,
                    visibilityKm = ((vis?.doubleAt(i, 15000.0) ?: 15000.0) / 1000.0).coerceIn(0.5, 50.0)
                )
            )
            if (result.size >= 24) break
        }
        return result
    }

    private fun parseDaily(obj: JsonObject): List<DailyPoint> {
        val dates = obj["time"]?.jsonArray ?: return emptyList()
        val codes = obj["weather_code"]?.jsonArray
        val maxT = obj["temperature_2m_max"]?.jsonArray
        val minT = obj["temperature_2m_min"]?.jsonArray
        val probs = obj["precipitation_probability_max"]?.jsonArray
        val uvs = obj["uv_index_max"]?.jsonArray
        val rises = obj["sunrise"]?.jsonArray
        val sets = obj["sunset"]?.jsonArray

        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val weekNames = arrayOf("", "周日", "周一", "周二", "周三", "周四", "周五", "周六")

        return List(dates.size.coerceAtMost(7)) { i ->
            val dateStr = dates[i].jsonPrimitive.content
            val label = when (i) {
                0 -> "今天"
                1 -> "明天"
                else -> {
                    val cal = Calendar.getInstance()
                    runCatching { sdf.parse(dateStr)?.let { cal.time = it } }
                    weekNames[cal.get(Calendar.DAY_OF_WEEK)]
                }
            }
            DailyPoint(
                dateIso = dateStr,
                dayLabel = label,
                weatherCode = codes?.intAt(i, 0) ?: 0,
                tempMinC = minT?.doubleAt(i, 12.0) ?: 12.0,
                tempMaxC = maxT?.doubleAt(i, 22.0) ?: 22.0,
                precipitationProbMax = probs?.intAt(i, 0) ?: 0,
                uvIndexMax = uvs?.doubleAt(i, 3.0) ?: 3.0,
                sunriseIso = rises?.getOrNull(i)?.jsonPrimitive?.content.orEmpty(),
                sunsetIso = sets?.getOrNull(i)?.jsonPrimitive?.content.orEmpty()
            )
        }
    }

    private fun JsonObject.double(key: String, default: Double): Double =
        this[key]?.jsonPrimitive?.doubleOrNull ?: default

    private fun JsonObject.int(key: String, default: Int): Int =
        this[key]?.jsonPrimitive?.intOrNull ?: default

    private fun JsonArray.doubleAt(index: Int, default: Double): Double =
        this.getOrNull(index)?.jsonPrimitive?.doubleOrNull ?: default

    private fun JsonArray.intAt(index: Int, default: Int): Int =
        this.getOrNull(index)?.jsonPrimitive?.intOrNull ?: default
}
