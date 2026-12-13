package com.ys.weather.data

import android.content.ComponentName
import android.content.Context
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.ys.weather.complication.BarometerAltitudeComplicationService
import com.ys.weather.complication.MoonPhaseComplicationService
import com.ys.weather.complication.SunsetGlowComplicationService
import com.ys.weather.complication.WeatherComplicationService
import com.ys.weather.data.local.WeatherCacheStore
import com.ys.weather.data.location.WatchLocationProvider
import com.ys.weather.data.network.OpenMeteoClient
import com.ys.weather.data.sensor.WatchBarometerSensor
import com.ys.weather.model.CityLocation
import com.ys.weather.model.WeatherSnapshot
import com.ys.weather.tile.WeatherTileService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeoutOrNull

class WeatherRepository(
    private val context: Context,
    private val api: OpenMeteoClient = OpenMeteoClient(),
    val cache: WeatherCacheStore = WeatherCacheStore(context),
    val locationProvider: WatchLocationProvider = WatchLocationProvider(context),
    val barometerSensor: WatchBarometerSensor = WatchBarometerSensor(context)
) {
    val selectedCityFlow: Flow<CityLocation> = cache.selectedCityFlow
    val savedCitiesFlow: Flow<List<CityLocation>> = cache.savedCitiesFlow
    val snapshotFlow: Flow<WeatherSnapshot?> = cache.snapshotFlow

    suspend fun loadOffline(cityId: String? = null): WeatherSnapshot? {
        return cache.getCachedSnapshot(cityId)?.copy(isFromCache = true)
    }

    suspend fun refresh(city: CityLocation? = null): Result<WeatherSnapshot> {
        val targetCity = city ?: cache.getSelectedCity()
        return runCatching {
            val fresh = api.fetchWeather(targetCity)
            cache.saveSnapshot(fresh)
            requestSystemWidgetsUpdate()
            fresh
        }
    }

    /**
     * 供表盘组件与磁贴调用：若本地缓存超过 maxAgeMillis，则限时静默拉取最新实时数据，确保各系统组件数据始终准确实时。
     */
    suspend fun getFreshSnapshotForWidget(
        maxAgeMillis: Long = 30 * 60_000L,
        timeoutMs: Long = 4500L
    ): WeatherSnapshot? {
        val cached = cache.getCachedSnapshot()
        val now = System.currentTimeMillis()
        if (cached != null && now - cached.updatedAtMillis < maxAgeMillis) {
            return cached
        }
        val live = withTimeoutOrNull(timeoutMs) {
            refresh(cached?.city).getOrNull()
        }
        return live ?: cached
    }

    suspend fun locateAndRefresh(forceFresh: Boolean = true): Result<WeatherSnapshot> {
        val gpsCity = locationProvider.resolveCurrentCity(
            forceFresh = forceFresh,
            reverseGeocode = { lat, lon -> api.reverseGeocode(lat, lon) }
        )
        val resolved = gpsCity ?: api.fetchIpCity() ?: cache.getSelectedCity()
        cache.addOrUpdateCity(resolved)
        return refresh(resolved)
    }

    suspend fun searchCities(query: String): List<CityLocation> = api.searchCities(query)

    suspend fun switchCity(city: CityLocation): WeatherSnapshot? {
        cache.selectCity(city)
        val cached = cache.getCachedSnapshot(city.id)?.copy(isFromCache = true)
        requestSystemWidgetsUpdate()
        return cached
    }

    suspend fun removeCity(cityId: String) {
        cache.removeCity(cityId)
        requestSystemWidgetsUpdate()
    }

    fun requestSystemWidgetsUpdate() {
        runCatching {
            TileService.getUpdater(context).requestUpdate(WeatherTileService::class.java)
        }
        val complications = listOf(
            WeatherComplicationService::class.java,
            SunsetGlowComplicationService::class.java,
            MoonPhaseComplicationService::class.java,
            BarometerAltitudeComplicationService::class.java
        )
        complications.forEach { serviceClass ->
            runCatching {
                ComplicationDataSourceUpdateRequester.create(
                    context = context,
                    complicationDataSourceComponent = ComponentName(context, serviceClass)
                ).requestUpdateAll()
            }
        }
    }
}
