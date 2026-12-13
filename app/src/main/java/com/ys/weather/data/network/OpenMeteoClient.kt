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
import java.net.URLEncoder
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
     * 免 Key 精准逆地理编码（将 GPS 经纬度解析为真实中文城市/区县名，绝不错误映射到大城市）
     */
    suspend fun reverseGeocode(lat: Double, lon: Double): Pair<String, String>? = withContext(Dispatchers.IO) {
        // 1. 主通道：BigDataCloud 免 Key 逆地理编码（国内直连快、中文地名完整）
        runCatching {
            val url = "https://api.bigdatacloud.net/data/reverse-geocode-client" +
                "?latitude=$lat&longitude=$lon&localityLanguage=zh"
            val req = Request.Builder().url(url).build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string() ?: return@runCatching null
                val obj = json.parseToJsonElement(body).jsonObject
                val city = obj["city"]?.jsonPrimitive?.content?.trim().orEmpty()
                val locality = obj["locality"]?.jsonPrimitive?.content?.trim().orEmpty()
                val province = obj["principalSubdivision"]?.jsonPrimitive?.content?.trim().orEmpty()
                val rawName = when {
                    city.isNotBlank() -> city
                    locality.isNotBlank() -> locality
                    province.isNotBlank() -> province
                    else -> return@runCatching null
                }
                val cleanName = rawName.removeSuffix("市").removeSuffix("地区")
                val adminParts = listOf(
                    province.removeSuffix("省").removeSuffix("市").removeSuffix("自治区"),
                    locality.takeIf { it.isNotBlank() && it != rawName && it != cleanName }
                ).filterNotNull().filter { it.isNotBlank() }.distinct()
                cleanName to adminParts.joinToString(" · ")
            }
        }.getOrNull()?.let { return@withContext it }

        // 2. 备用通道：OpenStreetMap Nominatim 中文逆地理编码
        runCatching {
            val url = "https://nominatim.openstreetmap.org/reverse?format=json&lat=$lat&lon=$lon&zoom=10&accept-language=zh-CN"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "YSWeather-WearOS/1.0")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string() ?: return@runCatching null
                val addr = json.parseToJsonElement(body).jsonObject["address"]?.jsonObject
                    ?: return@runCatching null
                val rawName = listOf("city", "county", "town", "municipality", "state_district", "village")
                    .firstNotNullOfOrNull { k -> addr[k]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotBlank() } }
                    ?: return@runCatching null
                val state = addr["state"]?.jsonPrimitive?.content?.trim().orEmpty()
                val cleanName = rawName.removeSuffix("市")
                cleanName to state.removeSuffix("省").removeSuffix("市")
            }
        }.getOrNull()
    }

    /**
     * 免 Key 真实全球/全国城市与区县搜索（Open-Meteo Geocoding + Nominatim 兜底）
     */
    suspend fun searchCities(query: String): List<CityLocation> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")

        val primary = runCatching {
            val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=10&language=zh&format=json"
            val req = Request.Builder().url(url).build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val body = resp.body?.string() ?: return@runCatching emptyList()
                val results = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray
                    ?: return@runCatching emptyList()
                results.mapNotNull { elem ->
                    val o = elem.jsonObject
                    val name = o["name"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    val lat = o["latitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                    val lon = o["longitude"]?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
                    val id = o["id"]?.jsonPrimitive?.content ?: "${lat}_${lon}"
                    val admin1 = o["admin1"]?.jsonPrimitive?.content?.trim().orEmpty()
                    val admin2 = o["admin2"]?.jsonPrimitive?.content?.trim().orEmpty()
                    val country = o["country"]?.jsonPrimitive?.content?.trim().orEmpty()
                    val admin = listOf(admin1, admin2, country)
                        .filter { it.isNotBlank() && it != name }
                        .distinct()
                        .take(2)
                        .joinToString(" · ")
                    CityLocation(
                        id = "geo_$id",
                        name = name.removeSuffix("市"),
                        admin = admin,
                        latitude = lat,
                        longitude = lon,
                        isCurrentGps = false
                    )
                }
            }
        }.getOrDefault(emptyList())

        if (primary.isNotEmpty()) return@withContext primary

        // Open-Meteo 未命中细分县区时，回退 Nominatim 搜索
        runCatching {
            val url = "https://nominatim.openstreetmap.org/search?q=$encoded&format=json&limit=6&accept-language=zh-CN&addressdetails=1"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "YSWeather-WearOS/1.0")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val body = resp.body?.string() ?: return@runCatching emptyList()
                val arr = json.parseToJsonElement(body).jsonArray
                arr.mapNotNull { elem ->
                    val o = elem.jsonObject
                    val lat = o["lat"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: return@mapNotNull null
                    val lon = o["lon"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: return@mapNotNull null
                    val name = o["name"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotBlank() }
                        ?: o["display_name"]?.jsonPrimitive?.content?.substringBefore(",")?.trim()
                        ?: return@mapNotNull null
                    val addr = o["address"]?.jsonObject
                    val state = addr?.get("state")?.jsonPrimitive?.content?.trim().orEmpty()
                    val city = addr?.get("city")?.jsonPrimitive?.content?.trim().orEmpty()
                    val admin = listOf(state, city)
                        .filter { it.isNotBlank() && it != name }
                        .distinct()
                        .joinToString(" · ")
                    CityLocation(
                        id = "nom_${(lat * 1000).toInt()}_${(lon * 1000).toInt()}",
                        name = name.removeSuffix("市"),
                        admin = admin,
                        latitude = lat,
                        longitude = lon,
                        isCurrentGps = false
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * 免 Key 国内 IP 定位兜底（无 GMS 且 GPS 无信号时启用）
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
