package com.ys.weather.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.Text
import com.ys.weather.model.CityCatalog
import com.ys.weather.model.CityLocation
import com.ys.weather.ui.theme.WeatherPalette

@Composable
fun CityManagerScreen(
    selectedCity: CityLocation,
    savedCities: List<CityLocation>,
    isRefreshing: Boolean,
    isActivePage: Boolean,
    onSelectCity: (CityLocation) -> Unit,
    onLocateCurrent: () -> Unit,
    onRefresh: () -> Unit
) {
    val listState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(isActivePage) {
        if (isActivePage) runCatching { focusRequester.requestFocus() }
    }

    val extraPresets = remember(savedCities) {
        val savedIds = savedCities.map { it.id }.toSet()
        CityCatalog.presets.filterNot { it.id in savedIds }.take(10)
    }

    ScreenScaffold(
        scrollState = listState,
        scrollIndicator = { ScrollIndicator(state = listState) }
    ) {
        ScalingLazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .rotaryScrollable(
                    behavior = RotaryScrollableDefaults.behavior(scrollableState = listState),
                    focusRequester = focusRequester
                ),
            contentPadding = PaddingValues(top = 30.dp, bottom = 34.dp, start = 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                Text(
                    text = "城市与定位",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = WeatherPalette.SkyAccent,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }

            // 顶部快捷操作：GPS/IP 定位 + 立即刷新
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ActionPill(
                        label = "定位当前",
                        accent = WeatherPalette.SkyAccent,
                        onClick = onLocateCurrent,
                        modifier = Modifier.weight(1f)
                    )
                    ActionPill(
                        label = if (isRefreshing) "同步中" else "刷新天气",
                        accent = WeatherPalette.AqiGood,
                        onClick = onRefresh,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 已保存城市
            items(savedCities, key = { it.id }) { city ->
                CityRow(
                    city = city,
                    isSelected = city.id == selectedCity.id,
                    onClick = { onSelectCity(city) }
                )
            }

            if (extraPresets.isNotEmpty()) {
                item {
                    Text(
                        text = "热门城市",
                        fontSize = 10.5.sp,
                        color = WeatherPalette.TextMuted,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                items(extraPresets, key = { "preset_${it.id}" }) { city ->
                    CityRow(
                        city = city,
                        isSelected = false,
                        onClick = { onSelectCity(city) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionPill(
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(accent.copy(alpha = 0.18f))
            .border(0.8.dp, accent.copy(alpha = 0.50f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = accent
        )
    }
}

@Composable
private fun CityRow(
    city: CityLocation,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (isSelected) WeatherPalette.SurfaceCardActive else WeatherPalette.SurfaceCard)
            .border(
                width = if (isSelected) 0.9.dp else 0.dp,
                color = if (isSelected) WeatherPalette.SkyAccent.copy(alpha = 0.55f) else Color.Transparent,
                shape = RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = city.name,
                    fontSize = 12.5.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = WeatherPalette.TextPrimary
                )
                if (city.isCurrentGps) {
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "定位",
                        fontSize = 9.sp,
                        color = WeatherPalette.SkyAccent
                    )
                }
            }
            if (city.admin.isNotEmpty()) {
                Text(
                    text = city.admin,
                    fontSize = 9.5.sp,
                    color = WeatherPalette.TextMuted
                )
            }
        }

        if (isSelected) {
            Text(
                text = "当前",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = WeatherPalette.SkyAccent
            )
        }
    }
}
