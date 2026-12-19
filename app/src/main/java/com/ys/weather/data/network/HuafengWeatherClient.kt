package com.ys.weather.data.network

import com.ys.weather.model.CityLocation
import com.ys.weather.model.HuafengObservation
import com.ys.weather.model.OfficialWeatherAlert
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class HuafengBundle(
    val observation: HuafengObservation?,
    val alerts: List<OfficialWeatherAlert>
)

/**
 * 华风爱科 / 中国天气网公开免 Key 实况与官方预警补充数据源：
 * - 仅针对中国境内经纬度并发辅助拉取，带独立短超时，失败时无感降级至 Open-Meteo 主源；
 * - 提供中国气象站实测温湿度、风向风力、能见度、气压、AQI/PM2.5 与官方气象灾害预警。
 */
class HuafengWeatherClient(
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    companion object {
        private val stationCache = ConcurrentHashMap<String, String>()
        private val shortHttp: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(4, TimeUnit.SECONDS)
                .callTimeout(5, TimeUnit.SECONDS)
                .build()
        }
    }

    fun isInChina(lat: Double, lon: Double): Boolean =
        lat in 15.0..55.5 && lon in 72.0..136.0

    suspend fun fetchBundle(city: CityLocation): HuafengBundle? = withContext(Dispatchers.IO) {
        if (!isInChina(city.latitude, city.longitude)) return@withContext null
        runCatching {
            val code = resolveStationCode(city) ?: return@runCatching null
            val obs = fetchObservation(code)
            val alerts = fetchOfficialAlerts(code)
            if (obs == null && alerts.isEmpty()) null else HuafengBundle(obs, alerts)
        }.getOrNull()
    }

    private fun resolveStationCode(city: CityLocation): String? {
        val cleanName = city.name
            .replace("市", "")
            .replace("区", "")
            .replace("县", "")
            .trim()
        if (cleanName.isBlank()) return null

        val provinceHint = city.admin
            .substringBefore("·")
            .replace("省", "")
            .replace("市", "")
            .replace("自治区", "")
            .trim()
        val cacheKey = "$cleanName|$provinceHint"
        stationCache[cacheKey]?.let { return it }

        // 先尝试原始城市名（避免区名无气象站时再 fallback）
        val candidates = listOf(city.name.removeSuffix("市").trim(), cleanName).distinct()
        for (query in candidates) {
            val code = searchStationCode(query, provinceHint)
            if (code != null) {
                stationCache[cacheKey] = code
                return code
            }
        }
        return null
    }

    private fun searchStationCode(query: String, provinceHint: String): String? {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://toy1.weather.com.cn/search?cityname=$encoded")
            .header("User-Agent", "Mozilla/5.0 YSWeather-WearOS/1.0")
            .header("Referer", "https://www.weather.com.cn/")
            .build()
        return runCatching {
            shortHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string()?.trim() ?: return@use null
                val start = raw.indexOf('[')
                val end = raw.lastIndexOf(']')
                if (start < 0 || end <= start) return@use null
                val arr = json.parseToJsonElement(raw.substring(start, end + 1)).jsonArray

                // 过滤掉 12 位景区代码（尾带 A）等非标准气象站
                val parsed = arr.mapNotNull { elem ->
                    val ref = elem.jsonObject["ref"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val parts = ref.split("~")
                    if (parts.size < 3) return@mapNotNull null
                    val id = parts[0].trim()
                    if (id.length != 9 || !id.all { it.isDigit() }) return@mapNotNull null
                    val stationName = parts[2].trim()
                    val prov = parts.getOrNull(9)?.trim().orEmpty()
                    Triple(id, stationName, prov)
                }

                // 优先精确匹配名称与省份
                val exact = parsed.firstOrNull { (_, name, prov) ->
                    name == query && (provinceHint.isBlank() || prov.contains(provinceHint) || provinceHint.contains(prov))
                }
                if (exact != null) return@use exact.first

                val byProv = if (provinceHint.isNotBlank()) {
                    parsed.firstOrNull { (_, name, prov) ->
                        (prov.contains(provinceHint) || provinceHint.contains(prov)) && name.contains(query)
                    }
                } else null
                byProv?.first ?: parsed.firstOrNull { (_, name, _) -> name == query }?.first
            }
        }.getOrNull()
    }

    private fun fetchObservation(code: String): HuafengObservation? {
        val req = Request.Builder()
            .url("https://d1.weather.com.cn/sk_2d/$code.html")
            .header("User-Agent", "Mozilla/5.0 YSWeather-WearOS/1.0")
            .header("Referer", "https://www.weather.com.cn/")
            .build()
        return runCatching {
            shortHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val obj = extractJsonObject(body, "dataSK") ?: return@use null

                val temp = obj.str("temp").toDoubleOrNull()
                val hum = obj.str("SD").replace("%", "").trim().toIntOrNull()
                    ?: obj.str("sd").replace("%", "").trim().toIntOrNull()
                val wSpeed = obj.str("wse").lowercase().replace("km/h", "").replace("\\/", "/").trim().toDoubleOrNull()
                val vis = obj.str("njd").lowercase().replace("km", "").trim().toDoubleOrNull()
                val pressure = obj.str("qy").trim().toDoubleOrNull()
                val aqi = obj.str("aqi").trim().toIntOrNull()?.takeIf { it in 1..500 }
                val pm25 = obj.str("aqi_pm25").trim().toDoubleOrNull()?.takeIf { it >= 0.0 }

                HuafengObservation(
                    stationCode = code,
                    stationName = obj.str("cityname"),
                    obsTime = obj.str("time"),
                    tempC = temp,
                    weatherLabel = obj.str("weather"),
                    humidityPercent = hum,
                    windDir = obj.str("WD"),
                    windScale = obj.str("WS"),
                    windSpeedKmh = wSpeed,
                    pressureHpa = pressure,
                    visibilityKm = vis,
                    aqi = aqi,
                    pm25 = pm25
                )
            }
        }.getOrNull()
    }

    private fun fetchOfficialAlerts(code: String): List<OfficialWeatherAlert> {
        val req = Request.Builder()
            .url("https://d1.weather.com.cn/dingzhi/$code.html")
            .header("User-Agent", "Mozilla/5.0 YSWeather-WearOS/1.0")
            .header("Referer", "https://www.weather.com.cn/")
            .build()
        return runCatching {
            shortHttp.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string() ?: return@use emptyList()
                val alarmObj = extractJsonObject(body, "alarmDZ$code") ?: return@use emptyList()
                val list = alarmObj["w"]?.jsonArray ?: return@use emptyList()
                list.mapNotNull { elem ->
                    val o = elem.jsonObject
                    val type = o.str("w5")
                    val level = o.str("w7")
                    val issue = o.str("w8")
                    val title = o.str("w1").ifBlank { "$type$level" }
                    if (title.isBlank()) return@mapNotNull null
                    OfficialWeatherAlert(
                        title = title,
                        level = level,
                        type = type,
                        issueTime = issue
                    )
                }.take(3)
            }
        }.getOrDefault(emptyList())
    }

    private fun extractJsonObject(raw: String, varPrefix: String): JsonObject? {
        val idx = raw.indexOf(varPrefix)
        if (idx < 0) return null
        val braceStart = raw.indexOf('{', idx)
        if (braceStart < 0) return null
        var depth = 0
        var inString = false
        var escape = false
        for (i in braceStart until raw.length) {
            val ch = raw[i]
            if (escape) {
                escape = false
                continue
            }
            if (ch == '\\') {
                escape = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '{') depth++
                else if (ch == '}') {
                    depth--
                    if (depth == 0) {
                        val slice = raw.substring(braceStart, i + 1)
                        return runCatching { json.parseToJsonElement(slice).jsonObject }.getOrNull()
                    }
                }
            }
        }
        return null
    }

    private fun JsonObject.str(key: String): String =
        this[key]?.jsonPrimitive?.content?.trim().orEmpty()
}
