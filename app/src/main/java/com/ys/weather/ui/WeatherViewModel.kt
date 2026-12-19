package com.ys.weather.ui

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ys.weather.data.WeatherRepository
import com.ys.weather.engine.AstronomyEngine
import com.ys.weather.engine.BarometerAltitudeEngine
import com.ys.weather.model.AstronomyInfo
import com.ys.weather.model.BarometerReading
import com.ys.weather.model.CityLocation
import com.ys.weather.model.PressureSample
import com.ys.weather.model.SkyTimePhase
import com.ys.weather.model.SmartWeatherAlert
import com.ys.weather.model.WeatherSnapshot
import com.ys.weather.model.resolveSkyTimePhase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.SimpleTimeZone

@Immutable
data class WeatherUiState(
    val isStorageLoaded: Boolean = false,
    val snapshot: WeatherSnapshot? = null,
    val selectedCity: CityLocation? = null,
    val savedCities: List<CityLocation> = emptyList(),
    val astronomy: AstronomyInfo? = null,
    val skyPhase: SkyTimePhase = SkyTimePhase.DAY,
    val nowMillis: Long = System.currentTimeMillis(),
    val cityMinuteOfDay: Int = 720,
    val barometer: BarometerReading? = null,
    val smartAlert: SmartWeatherAlert? = null,
    val isRefreshing: Boolean = false,
    val isLocating: Boolean = false,
    val isOffline: Boolean = false,
    val errorHint: String? = null,
    val searchQuery: String = "",
    val searchResults: List<CityLocation> = emptyList(),
    val isSearching: Boolean = false
)

private data class BaseWeatherState(
    val isStorageLoaded: Boolean = false,
    val rawSnapshot: WeatherSnapshot? = null,
    val selectedCity: CityLocation? = null,
    val savedCities: List<CityLocation> = emptyList(),
    val isRefreshing: Boolean = false,
    val isLocating: Boolean = false,
    val isOffline: Boolean = false,
    val errorHint: String? = null,
    val searchQuery: String = "",
    val searchResults: List<CityLocation> = emptyList(),
    val isSearching: Boolean = false
)

class WeatherViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = WeatherRepository(application)

    private val _baseState = MutableStateFlow(BaseWeatherState())
    private val _pressureHistory = MutableStateFlow<List<PressureSample>>(emptyList())
    private val _clockMillis = MutableStateFlow(System.currentTimeMillis())
    private val _isStorageLoaded = MutableStateFlow(false)
    val isStorageLoaded: StateFlow<Boolean> = _isStorageLoaded.asStateFlow()

    private val cacheReady = CompletableDeferred<Unit>()
    private var searchJob: Job? = null

    // 仅在前台活跃态监听 Watch7 硬件气压计，熄屏或切后台 3 秒后自动注销
    private val hardwarePressureFlow = repository.barometerSensor.pressureFlow()
        .onEach { hpa ->
            viewModelScope.launch {
                val updated = repository.cache.recordPressureSample(hpa)
                _pressureHistory.value = updated
            }
        }
        .onStart { emit(Float.NaN) }

    val uiState: StateFlow<WeatherUiState> = combine(
        _baseState,
        hardwarePressureFlow,
        _pressureHistory,
        _clockMillis
    ) { base, rawPressure, history, nowMillis ->
        val projectedSnap = base.rawSnapshot?.projectAt(nowMillis)
        val city = base.selectedCity ?: projectedSnap?.city
        val utcOffsetSec = projectedSnap?.utcOffsetSeconds ?: 28800
        val cityTz = SimpleTimeZone(utcOffsetSec * 1000, "CITY_TZ")
        val nowCal = Calendar.getInstance(cityTz).apply { timeInMillis = nowMillis }
        val cityMinute = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)

        val astro = city?.let {
            AstronomyEngine.compute(
                latitude = it.latitude,
                longitude = it.longitude,
                epochMillis = nowMillis,
                timeZone = cityTz
            )
        }

        val skyPhase = if (astro != null) {
            resolveSkyTimePhase(
                nowMinuteOfDay = cityMinute,
                astronomy = astro,
                isDayFallback = projectedSnap?.current?.isDay ?: true
            )
        } else {
            if (nowCal.get(Calendar.HOUR_OF_DAY) in 6..18) SkyTimePhase.DAY else SkyTimePhase.NIGHT
        }

        val sensorHpa = rawPressure.takeUnless { it.isNaN() }
        val reading = BarometerAltitudeEngine.compute(
            sensorPressureHpa = sensorHpa,
            seaLevelPressureHpa = projectedSnap?.current?.pressureHpa,
            temperatureC = projectedSnap?.current?.temperatureC,
            history = history,
            terrainElevationMeters = projectedSnap?.elevationMeters,
            nowMillis = nowMillis
        )
        val alert = BarometerAltitudeEngine.deriveSmartAlert(
            snapshot = projectedSnap,
            barometer = reading,
            astronomy = astro,
            nowMillis = nowMillis
        )

        WeatherUiState(
            isStorageLoaded = base.isStorageLoaded,
            snapshot = projectedSnap,
            selectedCity = city,
            savedCities = base.savedCities,
            astronomy = astro,
            skyPhase = skyPhase,
            nowMillis = nowMillis,
            cityMinuteOfDay = cityMinute,
            barometer = reading,
            smartAlert = alert,
            isRefreshing = base.isRefreshing,
            isLocating = base.isLocating,
            isOffline = base.isOffline,
            errorHint = base.errorHint,
            searchQuery = base.searchQuery,
            searchResults = base.searchResults,
            isSearching = base.isSearching
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(3_000L),
        initialValue = WeatherUiState()
    )

    init {
        // 每分钟边界准时推进离线时间线、24小时进度、天文轨道与首页提醒
        viewModelScope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                _clockMillis.value = now
                val msToNextMinute = (60_000L - (now % 60_000L)).coerceAtLeast(1_000L)
                delay(msToNextMinute)
            }
        }
        viewModelScope.launch {
            _pressureHistory.value = repository.cache.getPressureHistory()
        }
        viewModelScope.launch {
            repository.savedCitiesFlow.collect { cities ->
                _baseState.update { it.copy(savedCities = cities) }
            }
        }
        viewModelScope.launch {
            val rawPersisted = repository.cache.getPersistedSelectedCity()
            val persistedCity = rawPersisted?.let { sanitizeCorruptedGeoCity(it) }
            if (persistedCity != null) {
                if (persistedCity != rawPersisted && rawPersisted != null) {
                    repository.cache.removeCity(rawPersisted.id)
                    repository.cache.addOrUpdateCity(persistedCity, select = true)
                }
                val cached = repository.loadOffline(persistedCity.id)
                _baseState.update {
                    it.copy(
                        isStorageLoaded = true,
                        selectedCity = persistedCity,
                        rawSnapshot = cached,
                        isOffline = cached != null
                    )
                }
                _isStorageLoaded.value = true
                cacheReady.complete(Unit)
                refreshCurrent()
            } else {
                // 全新安装无任何已存城市：绝不闪现默认杭州；先释放启动页，再静默尝试定位真实城市
                _baseState.update {
                    it.copy(
                        isStorageLoaded = true,
                        selectedCity = null,
                        rawSnapshot = null
                    )
                }
                _isStorageLoaded.value = true
                cacheReady.complete(Unit)
                if (repository.locationProvider.hasLocationPermission()) {
                    locateAndRefresh(forceFresh = true)
                }
            }
        }
    }

    fun tickClock() {
        _clockMillis.value = System.currentTimeMillis()
    }

    fun refreshIfStale(maxAgeMillis: Long = 10 * 60_000L) {
        viewModelScope.launch {
            cacheReady.await()
            tickClock()
            val currentCity = _baseState.value.selectedCity ?: return@launch
            val lastUpdated = _baseState.value.rawSnapshot?.updatedAtMillis ?: 0L
            if (!_baseState.value.isRefreshing && System.currentTimeMillis() - lastUpdated >= maxAgeMillis) {
                refreshCurrent(currentCity)
            }
        }
    }

    fun refreshCurrent(explicitCity: CityLocation? = null) {
        viewModelScope.launch {
            cacheReady.await()
            tickClock()
            val targetCity = explicitCity ?: _baseState.value.selectedCity
            if (targetCity == null) {
                locateAndRefresh(forceFresh = true)
                return@launch
            }
            _baseState.update { it.copy(isRefreshing = true, errorHint = null) }
            val result = repository.refresh(targetCity)
            result.onSuccess { fresh ->
                if (_baseState.value.selectedCity?.id == fresh.city.id || _baseState.value.selectedCity == null) {
                    _baseState.update {
                        it.copy(
                            rawSnapshot = fresh,
                            selectedCity = fresh.city,
                            isRefreshing = false,
                            isOffline = false,
                            errorHint = null
                        )
                    }
                } else {
                    _baseState.update { it.copy(isRefreshing = false) }
                }
            }.onFailure {
                // 断网或请求失败时严守当前选中城市与本地缓存，绝不回退默认城市
                _baseState.update {
                    it.copy(
                        isRefreshing = false,
                        isOffline = true,
                        errorHint = if (it.rawSnapshot == null) "当前无网络，请稍后重试" else null
                    )
                }
            }
        }
    }

    fun locateAndRefresh(forceFresh: Boolean = true) {
        viewModelScope.launch {
            cacheReady.await()
            tickClock()
            _baseState.update { it.copy(isRefreshing = true, isLocating = true, errorHint = null) }
            val result = repository.locateAndRefresh(forceFresh = forceFresh)
            result.onSuccess { fresh ->
                _baseState.update {
                    it.copy(
                        rawSnapshot = fresh,
                        selectedCity = fresh.city,
                        isRefreshing = false,
                        isLocating = false,
                        isOffline = false,
                        errorHint = null
                    )
                }
            }.onFailure { err ->
                _baseState.update {
                    it.copy(
                        isRefreshing = false,
                        isLocating = false,
                        isOffline = it.rawSnapshot == null,
                        errorHint = err.message ?: "未能获取精准定位，请重试或手动搜索"
                    )
                }
            }
        }
    }

    fun selectCity(city: CityLocation) {
        viewModelScope.launch {
            cacheReady.await()
            tickClock()
            val cached = repository.switchCity(city)
            _baseState.update {
                it.copy(
                    selectedCity = city,
                    rawSnapshot = cached,
                    isOffline = cached != null,
                    errorHint = null,
                    searchQuery = "",
                    searchResults = emptyList(),
                    isSearching = false
                )
            }
            refreshCurrent(city)
        }
    }

    fun removeCity(cityId: String) {
        viewModelScope.launch {
            val prevSelectedId = _baseState.value.selectedCity?.id
            val nextCity = repository.removeCity(cityId)
            if (prevSelectedId == cityId) {
                val cached = nextCity?.let { repository.loadOffline(it.id) }
                _baseState.update {
                    it.copy(
                        selectedCity = nextCity,
                        rawSnapshot = cached,
                        isOffline = cached != null
                    )
                }
                if (nextCity != null) {
                    refreshCurrent(nextCity)
                }
            }
        }
    }

    fun searchCities(query: String) {
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _baseState.update { it.copy(searchQuery = "", searchResults = emptyList(), isSearching = false) }
            return
        }
        _baseState.update { it.copy(searchQuery = trimmed, isSearching = true, searchResults = emptyList()) }
        searchJob = viewModelScope.launch {
            val results = repository.searchCities(trimmed)
            _baseState.update { it.copy(searchResults = results, isSearching = false) }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _baseState.update { it.copy(searchQuery = "", searchResults = emptyList(), isSearching = false) }
    }

    private fun sanitizeCorruptedGeoCity(city: CityLocation): CityLocation {
        val nameIsAscii = city.name.isNotBlank() && city.name.all { it.code < 128 }
        val adminHasChinese = city.admin.any { it in '\u4e00'..'\u9fff' }
        if (city.id.startsWith("geo_") && nameIsAscii && adminHasChinese) {
            val parts = city.admin.split("·").map { it.trim() }.filter { it.isNotBlank() }
            if (parts.size >= 2) {
                return city.copy(
                    name = parts.last(),
                    admin = parts.first()
                )
            }
        }
        return city
    }
}
