package com.ys.weather

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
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
import java.util.Calendar
import kotlin.math.abs

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        setContent {
            YSWeatherAppRoot()
        }
    }
}

@Composable
private fun YSWeatherAppRoot(
    viewModel: WeatherViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberSwipeDismissableNavController()

    // 每次回到前台自动检查数据新鲜度，确保实时更新并同步表盘组件与磁贴
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshIfStale(maxAgeMillis = 10 * 60_000L)
    }

    val current = state.snapshot?.current
    val glow = state.snapshot?.sunsetGlow
    val nowMinute = Calendar.getInstance().let {
        it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE)
    }
    val nearSunset = abs(nowMinute - state.astronomy.sunsetMinute) <= 75
    val isSunsetGolden = nearSunset && (glow?.sunsetScore ?: 0) >= 55

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.locateAndRefresh(forceFresh = true)
        navController.popBackStack("weather", inclusive = false)
    }

    YSWeatherTheme(
        category = current?.category ?: WeatherCategory.CLEAR,
        isDay = current?.isDay ?: true,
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
                        onLocateCurrent = {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    )
                }
            }
        }
    }
}
