package com.ys.weather

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.ys.weather.model.WeatherCategory
import com.ys.weather.ui.WeatherViewModel
import com.ys.weather.ui.screens.CityManageScreen
import com.ys.weather.ui.screens.MainWeatherScreen
import com.ys.weather.ui.theme.YSWeatherTheme
import kotlin.math.abs

class MainActivity : ComponentActivity() {

    private val weatherViewModel: WeatherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        // 保持系统启动页直到本地 DataStore 读取完成，彻底杜绝闪现默认「杭州」界面
        splashScreen.setKeepOnScreenCondition { !weatherViewModel.isStorageLoaded.value }

        setContent {
            YSWeatherAppRoot(viewModel = weatherViewModel)
        }
    }
}

@Composable
private fun YSWeatherAppRoot(viewModel: WeatherViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberSwipeDismissableNavController()

    // 每次回到前台立即推进离线时钟并检查数据新鲜度
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.tickClock()
        viewModel.refreshIfStale(maxAgeMillis = 10 * 60_000L)
    }

    val current = state.snapshot?.current
    val glow = state.snapshot?.sunsetGlow
    val astro = state.astronomy
    val nearSunset = astro != null && abs(state.cityMinuteOfDay - astro.sunsetMinute) <= 70
    val isSunsetGolden = nearSunset && (glow?.sunsetScore ?: 0) >= 55

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.locateAndRefresh(forceFresh = true)
        navController.popBackStack("weather", inclusive = false)
    }

    val requestLocationAndLocate = {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    YSWeatherTheme(
        category = current?.category ?: WeatherCategory.CLEAR,
        skyPhase = state.skyPhase,
        isSunsetGolden = isSunsetGolden
    ) {
        AppScaffold(
            timeText = { TimeText() }
        ) {
            SwipeDismissableNavHost(
                navController = navController,
                startDestination = "weather"
            ) {
                composable("weather") {
                    MainWeatherScreen(
                        state = state,
                        onRefresh = { viewModel.refreshCurrent() },
                        onLocateCurrent = requestLocationAndLocate,
                        onOpenCityManage = { navController.navigate("cities") }
                    )
                }

                composable("cities") {
                    CityManageScreen(
                        state = state,
                        onSearchQuery = { viewModel.searchCities(it) },
                        onClearSearch = { viewModel.clearSearch() },
                        onSelectCity = { city ->
                            viewModel.selectCity(city)
                            navController.popBackStack("weather", inclusive = false)
                        },
                        onRemoveCity = { cityId ->
                            viewModel.removeCity(cityId)
                        },
                        onLocateCurrent = requestLocationAndLocate
                    )
                }
            }
        }
    }
}
