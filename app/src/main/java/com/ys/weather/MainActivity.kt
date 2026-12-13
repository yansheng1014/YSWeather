package com.ys.weather

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.HorizontalPageIndicator
import androidx.wear.compose.material3.TimeText
import com.ys.weather.ui.WeatherViewModel
import com.ys.weather.ui.screens.AstronomyScreen
import com.ys.weather.ui.screens.CityManagerScreen
import com.ys.weather.ui.screens.CurrentWeatherScreen
import com.ys.weather.ui.screens.DailyForecastScreen
import com.ys.weather.ui.screens.HourlyForecastScreen
import com.ys.weather.ui.screens.MetricsScreen
import com.ys.weather.ui.theme.YSWeatherTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        val initialPage = intent?.getIntExtra("initial_page", 0)?.coerceIn(0, 5) ?: 0

        setContent {
            YSWeatherTheme {
                WeatherPagerRoot(initialPage = initialPage)
            }
        }
    }
}

@Composable
private fun WeatherPagerRoot(
    initialPage: Int,
    viewModel: WeatherViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pagerState = rememberPagerState(initialPage = initialPage) { 6 }
    val scope = rememberCoroutineScope()

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        // 无论是否授权 GPS，均执行定位（未授权自动回退国内免 Key IP 定位）
        viewModel.locateAndRefresh()
    }

    AppScaffold(
        timeText = { TimeText() }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val isActive = pagerState.currentPage == page
                when (page) {
                    0 -> CurrentWeatherScreen(
                        state = state,
                        isActivePage = isActive,
                        onJumpToCities = { scope.launch { pagerState.animateScrollToPage(5) } },
                        onJumpToMetrics = { scope.launch { pagerState.animateScrollToPage(4) } },
                        onJumpToAstronomy = { scope.launch { pagerState.animateScrollToPage(3) } }
                    )

                    1 -> HourlyForecastScreen(
                        hourly = state.snapshot?.hourly.orEmpty(),
                        isActivePage = isActive
                    )

                    2 -> DailyForecastScreen(
                        daily = state.snapshot?.daily.orEmpty(),
                        currentTempC = state.snapshot?.current?.temperatureC,
                        isActivePage = isActive
                    )

                    3 -> AstronomyScreen(
                        astronomy = state.astronomy,
                        isActivePage = isActive
                    )

                    4 -> MetricsScreen(
                        snapshot = state.snapshot,
                        barometer = state.barometer,
                        isActivePage = isActive
                    )

                    5 -> CityManagerScreen(
                        selectedCity = state.selectedCity,
                        savedCities = state.savedCities,
                        isRefreshing = state.isRefreshing,
                        isActivePage = isActive,
                        onSelectCity = { city ->
                            viewModel.selectCity(city)
                            scope.launch { pagerState.animateScrollToPage(0) }
                        },
                        onLocateCurrent = {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                )
                            )
                            scope.launch { pagerState.animateScrollToPage(0) }
                        },
                        onRefresh = {
                            viewModel.refreshCurrent()
                            scope.launch { pagerState.animateScrollToPage(0) }
                        }
                    )
                }
            }

            HorizontalPageIndicator(
                pagerState = pagerState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
            )
        }
    }
}
