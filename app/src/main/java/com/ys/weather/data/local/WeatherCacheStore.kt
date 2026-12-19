package com.ys.weather.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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

/**
 * 本地持久化存储（彻底移除任何默认「杭州」硬编码兜底）：
 * - 未选择城市前 selectedCityFlow 返回 null，savedCitiesFlow 返回空列表；
 * - saveSnapshot 绝不反向覆盖用户当前选中城市；
 * - removeCity 若删除了当前选中城市，自动返回切换后的剩余首城（或 null）。
 */
class WeatherCacheStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val keySelectedCity = stringPreferencesKey("selected_city")
    private val keySavedCities = stringPreferencesKey("saved_cities")
    private val keyLastSnapshot = stringPreferencesKey("last_snapshot")
    private val keyPressureHistory = stringPreferencesKey("pressure_history")

    val selectedCityFlow: Flow<CityLocation?> = context.weatherDataStore.data.map { prefs ->
        prefs[keySelectedCity]?.let { raw ->
            runCatching { json.decodeFromString<CityLocation>(raw) }.getOrNull()
        }
    }

    val savedCitiesFlow: Flow<List<CityLocation>> = context.weatherDataStore.data.map { prefs ->
        prefs[keySavedCities]?.let { raw ->
            runCatching { json.decodeFromString<List<CityLocation>>(raw) }.getOrNull()
        }.orEmpty()
    }

    val snapshotFlow: Flow<WeatherSnapshot?> = context.weatherDataStore.data.map { prefs ->
        prefs[keyLastSnapshot]?.let { raw ->
            runCatching { json.decodeFromString<WeatherSnapshot>(raw) }.getOrNull()
        }
    }

    suspend fun getSelectedCity(): CityLocation? = selectedCityFlow.first()

    suspend fun getPersistedSelectedCity(): CityLocation? = getSelectedCity()

    suspend fun getCachedSnapshot(cityId: String? = null): WeatherSnapshot? {
        val prefs = context.weatherDataStore.data.first()
        if (cityId != null) {
            val perCity = prefs[stringPreferencesKey("snap_$cityId")]
            if (perCity != null) {
                return runCatching { json.decodeFromString<WeatherSnapshot>(perCity) }.getOrNull()
            }
        }
        val last = prefs[keyLastSnapshot]?.let {
            runCatching { json.decodeFromString<WeatherSnapshot>(it) }.getOrNull()
        }
        if (cityId != null && last != null && last.city.id != cityId) {
            return null
        }
        return last
    }

    suspend fun saveSnapshot(snapshot: WeatherSnapshot) {
        val encoded = json.encodeToString(snapshot.copy(isFromCache = false, isProjectedFromCache = false))
        context.weatherDataStore.edit { prefs ->
            prefs[stringPreferencesKey("snap_${snapshot.city.id}")] = encoded
            val currentSelected = prefs[keySelectedCity]?.let { raw ->
                runCatching { json.decodeFromString<CityLocation>(raw) }.getOrNull()
            }
            if (currentSelected == null || currentSelected.id == snapshot.city.id) {
                prefs[keyLastSnapshot] = encoded
                if (currentSelected == null) {
                    prefs[keySelectedCity] = json.encodeToString(snapshot.city)
                    val existing = prefs[keySavedCities]?.let {
                        runCatching { json.decodeFromString<List<CityLocation>>(it) }.getOrNull()
                    }.orEmpty()
                    if (existing.none { it.id == snapshot.city.id }) {
                        prefs[keySavedCities] = json.encodeToString((listOf(snapshot.city) + existing).take(10))
                    }
                }
            }
        }
    }

    suspend fun selectCity(city: CityLocation) {
        context.weatherDataStore.edit { prefs ->
            prefs[keySelectedCity] = json.encodeToString(city)
            val existing = prefs[keySavedCities]?.let {
                runCatching { json.decodeFromString<List<CityLocation>>(it) }.getOrNull()
            }.orEmpty()
            if (existing.none { it.id == city.id }) {
                val updated = (listOf(city) + existing).take(10)
                prefs[keySavedCities] = json.encodeToString(updated)
            }
        }
    }

    suspend fun addOrUpdateCity(city: CityLocation) {
        context.weatherDataStore.edit { prefs ->
            val existing = prefs[keySavedCities]?.let {
                runCatching { json.decodeFromString<List<CityLocation>>(it) }.getOrNull()
            }.orEmpty().filterNot { it.id == city.id || (city.isCurrentGps && it.isCurrentGps) }
            val updated = (listOf(city) + existing).take(10)
            prefs[keySavedCities] = json.encodeToString(updated)
            prefs[keySelectedCity] = json.encodeToString(city)
        }
    }

    /**
     * 移除指定城市；若删掉的是当前选中城市，自动切换到剩余首城并返回它（全部清空返回 null）。
     */
    suspend fun removeCity(cityId: String): CityLocation? {
        var nextSelected: CityLocation? = null
        context.weatherDataStore.edit { prefs ->
            val existing = prefs[keySavedCities]?.let {
                runCatching { json.decodeFromString<List<CityLocation>>(it) }.getOrNull()
            }.orEmpty()
            val updated = existing.filterNot { it.id == cityId }
            prefs[keySavedCities] = json.encodeToString(updated)
            prefs.remove(stringPreferencesKey("snap_$cityId"))

            val current = prefs[keySelectedCity]?.let {
                runCatching { json.decodeFromString<CityLocation>(it) }.getOrNull()
            }
            if (current?.id == cityId) {
                val fallback = updated.firstOrNull()
                nextSelected = fallback
                if (fallback != null) {
                    prefs[keySelectedCity] = json.encodeToString(fallback)
                } else {
                    prefs.remove(keySelectedCity)
                    prefs.remove(keyLastSnapshot)
                }
            } else {
                nextSelected = current
            }
        }
        return nextSelected
    }

    suspend fun getPressureHistory(): List<PressureSample> {
        val prefs = context.weatherDataStore.data.first()
        return prefs[keyPressureHistory]?.let { raw ->
            runCatching { json.decodeFromString<List<PressureSample>>(raw) }.getOrNull()
        }.orEmpty()
    }

    suspend fun recordPressureSample(
        pressureHpa: Float,
        nowMillis: Long = System.currentTimeMillis()
    ): List<PressureSample> {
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
