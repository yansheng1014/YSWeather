package com.ys.weather.data.network

import com.ys.weather.engine.AstronomyEngine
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
import kotlinx.coroutines.withTimeoutOrNull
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
import java.util.SimpleTimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class OpenMeteoClient {

    companion object {
        private val sharedJson = Json { ignoreUnknownKeys = true }
        private val sharedHttp: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(7, TimeUnit.SECONDS)
                .readTimeout(9, TimeUnit.SECONDS)
                .callTimeout(13, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()
        }
        private val huafengClient = HuafengWeatherClient(sharedJson)

        // 常见逆地理编码繁体字转简体字映射（如 BigDataCloud 返回 "臥龍區"）
        private val tradToSimpMap = mapOf(
            '區' to '区', '縣' to '县', '市' to '市', '省' to '省', '鎮' to '镇',
            '鄉' to '乡', '東' to '东', '西' to '西', '南' to '南', '北' to '北',
            '臥' to '卧', '龍' to '龙', '臺' to '台', '灣' to '湾', '廣' to '广',
            '州' to '州', '華' to '华', '陽' to '阳', '陰' to '阴', '門' to '门',
            '開' to '开', '關' to '关', '國' to '国', '內' to '内', '邊' to '边',
            '島' to '岛', '嶺' to '岭', '莊' to '庄', '橋' to '桥', '濱' to '滨',
            '蘇' to '苏', '漢' to '汉', '澤' to '泽', '滬' to '沪', '鄭' to '郑',
            '溫' to '温', '雙' to '双', '雲' to '云', '風' to '风', '長' to '长',
            '興' to '兴', '寧' to '宁', '慶' to '庆', '樂' to '乐', '寶' to '宝',
            '貴' to '贵', '麗' to '丽', '豐' to '丰', '鳳' to '凤', '萬' to '万',
            '義' to '义', '聯' to '联', '匯' to '汇', '創' to '创', '新' to '新',
            '黃' to '黄', '盧' to '卢', '楊' to '杨', '張' to '张', '劉' to '刘',
            '陳' to '陈', '趙' to '赵', '吳' to '吴', '孫' to '孙', '錢' to '钱',
            '馬' to '马', '鄧' to '邓', '陸' to '陆', '葉' to '叶', '韓' to '韩',
            '藍' to '蓝', '紅' to '红', '綠' to '绿', '金' to '金', '銀' to '银',
            '鐵' to '铁', '銅' to '铜', '錦' to '锦', '鏡' to '镜', '電' to '电',
            '車' to '车', '書' to '书', '學' to '学', '會' to '会', '眾' to '众',
            '為' to '为', '發' to '发', '頭' to '头', '點' to '点', '線' to '线',
            '經' to '经', '緯' to '纬', '環' to '环', '園' to '园', '場' to '场',
            '樓' to '楼', '館' to '馆', '站' to '站', '港' to '港', '灣' to '湾',
            '河' to '河', '湖' to '湖', '溪' to '溪', '溝' to '沟', '峽' to '峡',
            '峰' to '峰', '巖' to '岩', '岡' to '冈', '崗' to '岗', '壇' to '坛'
        )
    }

    private val json get() = sharedJson
    private val http get() = sharedHttp

    suspend fun fetchWeather(city: CityLocation): WeatherSnapshot = coroutineScope {
        val nowMillis = System.currentTimeMillis()
        val forecastDeferred = async(Dispatchers.IO) { fetchForecastJson(city.latitude, city.longitude) }
        val aqiDeferred = async(Dispatchers.IO) {
            runCatching { fetchAirQuality(city.latitude, city.longitude) }
                .getOrDefault(AirQualityData(aqi = 35, pm25 = 12.0, pm10 = 24.0, ozone = 48.0))
        }
        val huafengDeferred = async(Dispatchers.IO) {
            withTimeoutOrNull(4500L) { huafengClient.fetchBundle(city) }
        }

        val forecastObj = forecastDeferred.await()
        val baseAqi = aqiDeferred.await()
        val huafengBundle = huafengDeferred.await()
        val hfObs = huafengBundle?.observation
        val officialAlerts = huafengBundle?.alerts.orEmpty()

        val currentObj = forecastObj["current"]?.jsonObject
            ?: error("Missing current weather payload")
        val hourlyObj = forecastObj["hourly"]?.jsonObject
            ?: error("Missing hourly weather payload")
        val dailyObj = forecastObj["daily"]?.jsonObject
            ?: error("Missing daily weather payload")

        val elevationMeters = forecastObj["elevation"]?.jsonPrimitive?.doubleOrNull
        val utcOffsetSeconds = forecastObj["utc_offset_seconds"]?.jsonPrimitive?.intOrNull ?: 28800
        val cityTz = SimpleTimeZone(utcOffsetSeconds * 1000, "CITY_TZ")

        // 保存最多 72 小时逐小时序列，保障离线数小时/跨日仍能顺滑推进完整的 24 小时进度
        val hourlyList = parseHourly(hourlyObj, utcOffsetSeconds, nowMillis)
        val dailyList = parseDaily(dailyObj)
        val currentHour = hourlyList.minByOrNull { abs(it.epochMillis - nowMillis) } ?: hourlyList.firstOrNull()

        // 融合华风 / 中国天气网实测 AQI（国内城市优先采用中国国标实测 AQI）
        val fusedAqi = if (hfObs?.aqi != null && hfObs.aqi in 1..500) {
            baseAqi.copy(
                aqi = hfObs.aqi,
                pm25 = hfObs.pm25 ?: baseAqi.pm25
            )
        } else {
            baseAqi
        }

        val omTemp = currentObj.double("temperature_2m", 20.0)
        val omApparent = currentObj.double("apparent_temperature", omTemp)
        val omHumidity = currentObj.int("relative_humidity_2m", 50)
        val omWindSpeed = currentObj.double("wind_speed_10m", 8.0)
        val omVisibility = currentHour?.visibilityKm ?: 15.0

        // 若华风站实测温度合理（与主源相差 ≤ 6°C），使用其作为实时站观测补充
        val hfValidTemp = hfObs?.tempC?.takeIf { abs(it - omTemp) <= 6.0 }
        val fusedTemp = hfValidTemp ?: omTemp
        val fusedApparent = if (hfValidTemp != null) omApparent + (hfValidTemp - omTemp) else omApparent
        val fusedHumidity = hfObs?.humidityPercent?.takeIf { it in 1..100 } ?: omHumidity
        val fusedVisibility = hfObs?.visibilityKm?.takeIf { it in 0.2..50.0 } ?: omVisibility

        val current = CurrentWeather(
            temperatureC = fusedTemp,
            apparentTempC = fusedApparent,
            weatherCode = currentObj.int("weather_code", 0),
            isDay = currentObj.int("is_day", 1) == 1,
            humidityPercent = fusedHumidity,
            dewPointC = currentObj.double("dew_point_2m", 12.0),
            // 始终保留 Open-Meteo 标准 QNH 海平面气压用于手表气压反推海拔
            pressureHpa = currentObj.double("pressure_msl", 1013.25),
            windSpeedKmh = omWindSpeed,
            windDirectionDeg = currentObj.int("wind_direction_10m", 135),
            uvIndex = currentObj.double("uv_index", dailyList.firstOrNull()?.uvIndexMax ?: 2.0),
            visibilityKm = fusedVisibility,
            cloudCoverPercent = currentObj.int("cloud_cover", 20),
            cloudLowPercent = currentHour?.cloudLow ?: 15,
            cloudMidPercent = currentHour?.cloudMid ?: 20,
            cloudHighPercent = currentHour?.cloudHigh ?: 35,
            precipitationMm = currentObj.double("precipitation", 0.0),
            surfacePressureHpa = currentObj["surface_pressure"]?.jsonPrimitive?.doubleOrNull ?: hfObs?.pressureHpa,
            windGustsKmh = currentObj["wind_gusts_10m"]?.jsonPrimitive?.doubleOrNull,
            overrideLabel = hfObs?.weatherLabel?.takeIf { it.isNotBlank() && it.length <= 6 }
        )

        val astro = AstronomyEngine.compute(city.latitude, city.longitude, nowMillis, cityTz)
        val sunsetGlow = SunsetGlowEngine.calculate(
            current = current,
            hourly = hourlyList,
            airQuality = fusedAqi,
            utcOffsetSeconds = utcOffsetSeconds,
            sunsetHourHint = astro.sunsetMinute / 60,
            sunriseHourHint = astro.sunriseMinute / 60
        )

        val sourceLabel = if (hfObs != null) "Open-Meteo + 华风实况" else "Open-Meteo"

        WeatherSnapshot(
            city = city,
            updatedAtMillis = nowMillis,
            current = current,
            hourly = hourlyList,
            daily = dailyList,
            airQuality = fusedAqi,
            sunsetGlow = sunsetGlow,
            isFromCache = false,
            elevationMeters = elevationMeters,
            utcOffsetSeconds = utcOffsetSeconds,
            dataSourceLabel = sourceLabel,
            huafengObs = hfObs,
            officialAlerts = officialAlerts,
            isProjectedFromCache = false,
            projectedAtMillis = nowMillis
        )
    }

    /**
     * 精准简体中文逆地理编码（并行竞态 Nominatim + BigDataCloud，修复繁体字与跨城漂移）
     */
    suspend fun reverseGeocode(lat: Double, lon: Double): Pair<String, String>? = withContext(Dispatchers.IO) {
        val bdcDeferred = async {
            withTimeoutOrNull(3200L) { fetchBigDataCloudReverse(lat, lon) }
        }
        val nomDeferred = async {
            withTimeoutOrNull(3500L) { fetchNominatimReverse(lat, lon) }
        }
        // 优先使用 BigDataCloud 更快响应，若出现明显行政区缺失或为空则取 Nominatim
        val nom = nomDeferred.await()
        val bdc = bdcDeferred.await()
        nom ?: bdc
    }

    private fun fetchBigDataCloudReverse(lat: Double, lon: Double): Pair<String, String>? = runCatching {
        val url = "https://api.bigdatacloud.net/data/reverse-geocode-client" +
            "?latitude=$lat&longitude=$lon&localityLanguage=zh-CN"
        val req = Request.Builder().url(url).build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val body = resp.body?.string() ?: return@runCatching null
            val obj = json.parseToJsonElement(body).jsonObject
            val city = normalizeChinese(obj["city"]?.jsonPrimitive?.content?.trim().orEmpty())
            val locality = normalizeChinese(obj["locality"]?.jsonPrimitive?.content?.trim().orEmpty())
            val province = normalizeChinese(obj["principalSubdivision"]?.jsonPrimitive?.content?.trim().orEmpty())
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
    }.getOrNull()

    private fun fetchNominatimReverse(lat: Double, lon: Double): Pair<String, String>? = runCatching {
        val url = "https://nominatim.openstreetmap.org/reverse?format=json&lat=$lat&lon=$lon&zoom=11&accept-language=zh-CN"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "YSWeather-WearOS/1.1")
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val body = resp.body?.string() ?: return@runCatching null
            val addr = json.parseToJsonElement(body).jsonObject["address"]?.jsonObject
                ?: return@runCatching null
            val rawName = listOf("city", "county", "municipality", "state_district", "town", "village")
                .firstNotNullOfOrNull { k ->
                    addr[k]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotBlank() }
                }?.let(::normalizeChinese) ?: return@runCatching null
            val state = normalizeChinese(addr["state"]?.jsonPrimitive?.content?.trim().orEmpty())
            val district = normalizeChinese(
                addr["city_district"]?.jsonPrimitive?.content?.trim()
                    ?: addr["suburb"]?.jsonPrimitive?.content?.trim().orEmpty()
            )
            val cleanName = rawName.removeSuffix("市")
            val adminParts = listOf(
                state.removeSuffix("省").removeSuffix("市").removeSuffix("自治区"),
                district.takeIf { it.isNotBlank() && it != rawName && it != cleanName }
            ).filterNotNull().filter { it.isNotBlank() }.distinct()
            cleanName to adminParts.joinToString(" · ")
        }
    }.getOrNull()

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
                        name = normalizeChinese(name).removeSuffix("市"),
                        admin = normalizeChinese(admin),
                        latitude = lat,
                        longitude = lon,
                        isCurrentGps = false
                    )
                }
            }
        }.getOrDefault(emptyList())

        if (primary.isNotEmpty()) return@withContext primary

        runCatching {
            val url = "https://nominatim.openstreetmap.org/search?q=$encoded&format=json&limit=6&accept-language=zh-CN&addressdetails=1"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "YSWeather-WearOS/1.1")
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
                        name = normalizeChinese(name).removeSuffix("市"),
                        admin = normalizeChinese(admin),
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
                val cityName = normalizeChinese(obj["city"]?.jsonPrimitive?.content.orEmpty()).removeSuffix("市")
                val region = normalizeChinese(obj["regionName"]?.jsonPrimitive?.content.orEmpty()).removeSuffix("省")
                val lat = obj["lat"]?.jsonPrimitive?.doubleOrNull ?: return@runCatching null
                val lon = obj["lon"]?.jsonPrimitive?.doubleOrNull ?: return@runCatching null
                if (cityName.isBlank()) return@runCatching null
                CityLocation(
                    id = "ip_${(lat * 10).toInt()}_${(lon * 10).toInt()}",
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
            append("&timeformat=unixtime")
            append("&forecast_days=7")
            append("&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code,cloud_cover,pressure_msl,surface_pressure,wind_speed_10m,wind_direction_10m,wind_gusts_10m,dew_point_2m,uv_index")
            append("&hourly=temperature_2m,apparent_temperature,relative_humidity_2m,precipitation_probability,weather_code,cloud_cover_low,cloud_cover_mid,cloud_cover_high,visibility,wind_speed_10m,wind_gusts_10m,is_day")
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

    private fun parseHourly(
        obj: JsonObject,
        utcOffsetSeconds: Int,
        nowMillis: Long
    ): List<HourlyPoint> {
        val times = obj["time"]?.jsonArray ?: return emptyList()
        val temps = obj["temperature_2m"]?.jsonArray ?: return emptyList()
        val apparents = obj["apparent_temperature"]?.jsonArray
        val codes = obj["weather_code"]?.jsonArray
        val isDays = obj["is_day"]?.jsonArray
        val probs = obj["precipitation_probability"]?.jsonArray
        val winds = obj["wind_speed_10m"]?.jsonArray
        val gusts = obj["wind_gusts_10m"]?.jsonArray
        val cLow = obj["cloud_cover_low"]?.jsonArray
        val cMid = obj["cloud_cover_mid"]?.jsonArray
        val cHigh = obj["cloud_cover_high"]?.jsonArray
        val hums = obj["relative_humidity_2m"]?.jsonArray
        val vis = obj["visibility"]?.jsonArray

        val cityTz = SimpleTimeZone(utcOffsetSeconds * 1000, "CITY_TZ")
        val nowMinusOneHour = nowMillis - 60 * 60_000L

        val result = ArrayList<HourlyPoint>(72)
        for (i in 0 until times.size) {
            val epochSec = times[i].jsonPrimitive.content.toLongOrNull() ?: continue
            val millis = epochSec * 1000L
            if (millis < nowMinusOneHour) continue
            val cal = Calendar.getInstance(cityTz).apply { timeInMillis = millis }
            val hourLabel = "%02d:00".format(cal.get(Calendar.HOUR_OF_DAY))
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
                    visibilityKm = ((vis?.doubleAt(i, 15000.0) ?: 15000.0) / 1000.0).coerceIn(0.5, 50.0),
                    apparentTempC = apparents?.getOrNull(i)?.jsonPrimitive?.doubleOrNull,
                    windGustsKmh = gusts?.getOrNull(i)?.jsonPrimitive?.doubleOrNull
                )
            )
            if (result.size >= 72) break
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

        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val weekNames = arrayOf("", "周日", "周一", "周二", "周三", "周四", "周五", "周六")

        return List(dates.size.coerceAtMost(7)) { i ->
            val raw = dates[i].jsonPrimitive.content
            val epochSec = raw.toLongOrNull()
            val dateCal = Calendar.getInstance().apply {
                if (epochSec != null) timeInMillis = epochSec * 1000L
            }
            val dateStr = if (epochSec != null) isoFmt.format(dateCal.time) else raw
            val label = when (i) {
                0 -> "今天"
                1 -> "明天"
                else -> {
                    if (epochSec == null) runCatching { isoFmt.parse(raw)?.let { dateCal.time = it } }
                    weekNames[dateCal.get(Calendar.DAY_OF_WEEK)]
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

    private fun normalizeChinese(input: String): String {
        if (input.isEmpty()) return input
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(tradToSimpMap[ch] ?: ch)
        }
        return sb.toString()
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
