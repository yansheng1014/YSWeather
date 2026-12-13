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
import com.ys.weather.model.CityCatalog
import com.ys.weather.model.CityLocation
import com.ys.weather.model.PressureSample
import com.ys.weather.model.SmartWeatherAlert
import com.ys.weather.model.WeatherSnapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class WeatherUiState(
    val snapshot: WeatherSnapshot? = null,
    val selectedCity: CityLocation = CityCatalog.defaultCity,
    val savedCities: List<CityLocation> = emptyList(),
    val astronomy: AstronomyInfo = AstronomyEngine.compute(
        CityCatalog.defaultCity.latitude,
        CityCatalog.defaultCity.longitude
    ),
    val barometer: BarometerReading? = null,
    val smartAlert: SmartWeatherAlert? = null,
    val isRefreshing: Boolean = false,
    val isLocating: Boolean = false,
    val isOffline: Boolean = false,
    val searchQuery: String = "",
    val searchResults: List<CityLocation> = emptyList(),
    val isSearching: Boolean = false
)

class WeatherViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = WeatherRepository(application)

    private val _baseState = MutableStateFlow(WeatherUiState())
    private val _pressureHistory = MutableStateFlow<List<PressureSample>>(emptyList())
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
        _pressureHistory
    ) { base, rawPressure, history ->
        val sensorHpa = rawPressure.takeUnless { it.isNaN() }
        val reading = BarometerAltitudeEngine.compute(
            sensorPressureHpa = sensorHpa,
            seaLevelPressureHpa = base.snapshot?.current?.pressureHpa,
            temperatureC = base.snapshot?.current?.temperatureC,
            history = history
        )
        val alert = BarometerAltitudeEngine.deriveSmartAlert(base.snapshot, reading)
        base.copy(barometer = reading, smartAlert = alert)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(3_000L),
        initialValue = WeatherUiState()
    )

    init {
        viewModelScope.launch {
            _pressureHistory.value = repository.cache.getPressureHistory()
        }
        viewModelScope.launch {
            repository.savedCitiesFlow.collect { cities ->
                _baseState.update { it.copy(savedCities = cities) }
            }
        }
        viewModelScope.launch {
            val persistedCity = repository.cache.getPersistedSelectedCity()
            if (persistedCity != null) {
                val cached = repository.loadOffline(persistedCity.id)
                _baseState.update {
                    it.copy(
                        selectedCity = persistedCity,
                        snapshot = cached,
                        astronomy = AstronomyEngine.compute(persistedCity.latitude, persistedCity.longitude),
                        isOffline = cached != null
                    )
                }
                cacheReady.complete(Unit)
                refreshCurrent()
            } else {
                // 全新安装从未选过城市：若有定位权限则直接定位真实所在城市，不再强行进入杭州
                cacheReady.complete(Unit)
                if (repository.locationProvider.hasLocationPermission()) {
                    locateAndRefresh(forceFresh = true)
                } else {
                    refreshCurrent()
                }
            }
        }
    }

    fun refreshIfStale(maxAgeMillis: Long = 10 * 60_000L) {
        viewModelScope.launch {
            cacheReady.await()
            val lastUpdated = _baseState.value.snapshot?.updatedAtMillis ?: 0L
            if (!_baseState.value.isRefreshing && System.currentTimeMillis() - lastUpdated >= maxAgeMillis) {
                refreshCurrent()
            }
        }
    }

    fun refreshCurrent() {
        viewModelScope.launch {
            cacheReady.await()
            val targetCity = _baseState.value.selectedCity
            _baseState.update { it.copy(isRefreshing = true) }
            val result = repository.refresh(targetCity)
            result.onSuccess { fresh ->
                // 防止异步返回时用户已切换到其他城市
                if (_baseState.value.selectedCity.id == fresh.city.id) {
                    _baseState.update {
                        it.copy(
                            snapshot = fresh,
                            selectedCity = fresh.city,
                            astronomy = AstronomyEngine.compute(fresh.city.latitude, fresh.city.longitude),
                            isRefreshing = false,
                            isOffline = false
                        )
                    }
                } else {
                    _baseState.update { it.copy(isRefreshing = false) }
                }
            }.onFailure {
                // 无网或刷新失败时，严守当前选中城市与本地缓存，绝不回退默认城市
                _baseState.update { it.copy(isRefreshing = false, isOffline = true) }
            }
        }
    }

    fun locateAndRefresh(forceFresh: Boolean = true) {
        viewModelScope.launch {
            cacheReady.await()
            _baseState.update { it.copy(isRefreshing = true, isLocating = true) }
            val result = repository.locateAndRefresh(forceFresh = forceFresh)
            result.onSuccess { fresh ->
                _baseState.update {
                    it.copy(
                        snapshot = fresh,
                        selectedCity = fresh.city,
                        astronomy = AstronomyEngine.compute(fresh.city.latitude, fresh.city.longitude),
                        isRefreshing = false,
                        isLocating = false,
                        isOffline = false
                    )
                }
            }.onFailure {
                _baseState.update { it.copy(isRefreshing = false, isLocating = false, isOffline = true) }
            }
        }
    }

    fun selectCity(city: CityLocation) {
        viewModelScope.launch {
            cacheReady.await()
            val cached = repository.switchCity(city)
            _baseState.update {
                it.copy(
                    selectedCity = city,
                    snapshot = cached ?: it.snapshot,
                    astronomy = AstronomyEngine.compute(city.latitude, city.longitude),
                    isOffline = cached != null,
                    searchQuery = "",
                    searchResults = emptyList(),
                    isSearching = false
                )
            }
            refreshCurrent()
        }
    }

    fun removeCity(cityId: String) {
        viewModelScope.launch {
            repository.removeCity(cityId)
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
}
