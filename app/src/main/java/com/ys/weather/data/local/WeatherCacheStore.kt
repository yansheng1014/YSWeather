package com.ys.weather.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ys.weather.model.CityCatalog
import com.ys.weather.model.CityLocation
import com.ys.weather.model.PressureSample
import com.ys.weather.model.WeatherSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.weatherDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ys_weather_cache"
)

class WeatherCacheStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val keySelectedCity = stringPreferencesKey("selected_city")
    private val keySavedCities = stringPreferencesKey("saved_cities")
    private val keyLastSnapshot = stringPreferencesKey("last_snapshot")
    private val keyPressureHistory = stringPreferencesKey("pressure_history")

    val selectedCityFlow: Flow<CityLocation> = context.weatherDataStore.data.map { prefs ->
        prefs[keySelectedCity]?.let { raw ->
            runCatching { json.decodeFromString<CityLocation>(raw) }.getOrNull()
        } ?: CityCatalog.defaultCity
    }

    val savedCitiesFlow: Flow<List<CityLocation>> = context.weatherDataStore.data.map { prefs ->
        prefs[keySavedCities]?.let { raw ->
            runCatching { json.decodeFromString<List<CityLocation>>(raw) }.getOrNull()
        }?.takeIf { it.isNotEmpty() } ?: listOf(
            CityCatalog.defaultCity,
            CityCatalog.presets.first { it.id == "shanghai" },
            CityCatalog.presets.first { it.id == "beijing" }
        )
    }

    val snapshotFlow: Flow<WeatherSnapshot?> = context.weatherDataStore.data.map { prefs ->
        prefs[keyLastSnapshot]?.let { raw ->
            runCatching { json.decodeFromString<WeatherSnapshot>(raw) }.getOrNull()
        }
    }

    suspend fun getSelectedCity(): CityLocation = selectedCityFlow.first()

    suspend fun getCachedSnapshot(cityId: String? = null): WeatherSnapshot? {
        val prefs = context.weatherDataStore.data.first()
        if (cityId != null) {
            val perCity = prefs[stringPreferencesKey("snap_$cityId")]
            if (perCity != null) {
                return runCatching { json.decodeFromString<WeatherSnapshot>(perCity) }.getOrNull()
            }
        }
        return prefs[keyLastSnapshot]?.let {
            runCatching { json.decodeFromString<WeatherSnapshot>(it) }.getOrNull()
        }
    }

    suspend fun saveSnapshot(snapshot: WeatherSnapshot) {
        val encoded = json.encodeToString(snapshot.copy(isFromCache = false))
        context.weatherDataStore.edit { prefs ->
            prefs[keyLastSnapshot] = encoded
            prefs[stringPreferencesKey("snap_${snapshot.city.id}")] = encoded
            prefs[keySelectedCity] = json.encodeToString(snapshot.city)
        }
    }

    suspend fun selectCity(city: CityLocation) {
        context.weatherDataStore.edit { prefs ->
            prefs[keySelectedCity] = json.encodeToString(city)
            val existing = prefs[keySavedCities]?.let {
                runCatching { json.decodeFromString<List<CityLocation>>(it) }.getOrNull()
            }.orEmpty()
            if (existing.none { it.id == city.id }) {
                val updated = (listOf(city) + existing).take(8)
                prefs[keySavedCities] = json.encodeToString(updated)
            }
        }
    }

    suspend fun addOrUpdateCity(city: CityLocation) {
        context.weatherDataStore.edit { prefs ->
            val existing = prefs[keySavedCities]?.let {
                runCatching { json.decodeFromString<List<CityLocation>>(it) }.getOrNull()
            }.orEmpty().filterNot { it.id == city.id || (city.isCurrentGps && it.isCurrentGps) }
            val updated = (listOf(city) + existing).take(8)
            prefs[keySavedCities] = json.encodeToString(updated)
            prefs[keySelectedCity] = json.encodeToString(city)
        }
    }

    suspend fun getPressureHistory(): List<PressureSample> {
        val prefs = context.weatherDataStore.data.first()
        return prefs[keyPressureHistory]?.let { raw ->
            runCatching { json.decodeFromString<List<PressureSample>>(raw) }.getOrNull()
        }.orEmpty()
    }

    /**
     * 每 15 分钟最多落盘一次气压样本，避免高频写盘并精确支持 3 小时变天趋势
     */
    suspend fun recordPressureSample(pressureHpa: Float, nowMillis: Long = System.currentTimeMillis()): List<PressureSample> {
        var result: List<PressureSample> = emptyList()
        context.weatherDataStore.edit { prefs ->
            val existing = prefs[keyPressureHistory]?.let { raw ->
                runCatching { json.decodeFromString<List<PressureSample>>(raw) }.getOrNull()
            }.orEmpty()
            val last = existing.lastOrNull()
            val updated = if (last == null || nowMillis - last.timestampMillis >= 15 * 60_000L) {
                (existing + PressureSample(nowMillis, pressureHpa))
                    .filter { nowMillis - it.timestampMillis <= 12 * 3600_000L }
                    .takeLast(12)
            } else {
                existing
            }
            prefs[keyPressureHistory] = json.encodeToString(updated)
            result = updated
        }
        return result
    }
}
