package com.ys.weather.ui.screens

import android.app.RemoteInput
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.Card
import androidx.wear.compose.material3.CardDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.input.RemoteInputIntentHelper
import com.ys.weather.model.CityLocation
import com.ys.weather.ui.WeatherUiState
import com.ys.weather.ui.theme.LocalWeatherAtmosphere

/**
 * 原生 Wear OS 5 城市管理与实时搜索页：
 * - 修复圆形表盘底部安全边距不足导致的末项裁剪（bottom = 72.dp + 额外底部留白）；
 * - 支持手表原生 RemoteInput（语音/手写/键盘）实时搜索全国任意地市/区县；
 * - 无默认「杭州」占位城市，无多余热门城市列表。
 */
@Composable
fun CityManageScreen(
    state: WeatherUiState,
    onSearchQuery: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSelectCity: (CityLocation) -> Unit,
    onRemoveCity: (String) -> Unit,
    onLocateCurrent: () -> Unit
) {
    val atmosphere = LocalWeatherAtmosphere.current
    val listState = rememberTransformingLazyColumnState()
    val transformationSpec = rememberTransformationSpec()

    val remoteInputLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val inputText = result.data?.let { data ->
            RemoteInput.getResultsFromIntent(data)?.getCharSequence("city_query")?.toString()
        }
        if (!inputText.isNullOrBlank()) {
            onSearchQuery(inputText)
        }
    }

    fun launchWatchSearchInput() {
        val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        val remoteInputs = listOf(
            RemoteInput.Builder("city_query")
                .setLabel("如：南阳 或 河南 南阳")
                .build()
        )
        RemoteInputIntentHelper.putRemoteInputsExtra(intent, remoteInputs)
        remoteInputLauncher.launch(intent)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(atmosphere.skyTop, atmosphere.skyMid, atmosphere.skyBottom)
                )
            )
    ) {
        ScreenScaffold(
            scrollState = listState,
            contentPadding = PaddingValues(top = 36.dp, bottom = 72.dp, start = 16.dp, end = 16.dp)
        ) { contentPadding ->
            TransformingLazyColumn(
                state = listState,
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "header") {
                    ListHeader(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec)
                    ) {
                        Text(
                            text = "城市管理",
                            style = MaterialTheme.typography.titleMedium,
                            color = atmosphere.onSurface
                        )
                    }
                }

                // 原生手表输入搜索城市
                item(key = "search_btn") {
                    Button(
                        onClick = { launchWatchSearchInput() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = atmosphere.primaryAccent,
                            contentColor = Color(0xFF0A1D36)
                        )
                    ) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (state.searchQuery.isNotBlank()) "搜索：${state.searchQuery}" else "搜索添加城市",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // GPS 实时精准定位
                item(key = "gps_btn") {
                    FilledTonalButton(
                        onClick = onLocateCurrent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = atmosphere.cardContainerElevated,
                            contentColor = atmosphere.onSurface
                        )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (state.isLocating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 1.8.dp
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("正在定位…", fontSize = 12.sp)
                            } else {
                                Text("◎  GPS 重新定位", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }

                // 搜索结果区
                if (state.isSearching) {
                    item(key = "searching_indicator") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        }
                    }
                } else if (state.searchQuery.isNotBlank()) {
                    item(key = "search_res_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (state.searchResults.isEmpty()) "未找到相关城市" else "搜索结果",
                                fontSize = 11.sp,
                                color = atmosphere.onSurfaceVariant
                            )
                            Text(
                                text = "清除",
                                fontSize = 11.sp,
                                color = atmosphere.primaryAccent,
                                modifier = Modifier.clickable(onClick = onClearSearch)
                            )
                        }
                    }

                    items(state.searchResults, key = { "res_${it.id}" }) { city ->
                        Card(
                            onClick = { onSelectCity(city) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec),
                            transformation = SurfaceTransformation(transformationSpec),
                            colors = CardDefaults.cardColors(
                                containerColor = atmosphere.cardContainerElevated,
                                contentColor = atmosphere.onSurface
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = city.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = atmosphere.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (city.admin.isNotBlank()) {
                                        Text(
                                            text = city.admin,
                                            fontSize = 10.sp,
                                            color = atmosphere.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = "+ 添加",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = atmosphere.primaryAccent
                                )
                            }
                        }
                    }
                }

                // 我的已保存城市列表
                item(key = "saved_header") {
                    ListHeader(
                        modifier = Modifier
                            .fillMaxWidth()
                            .transformedHeight(this, transformationSpec),
                        transformation = SurfaceTransformation(transformationSpec)
                    ) {
                        Text(
                            text = "我的城市",
                            style = MaterialTheme.typography.titleSmall,
                            color = atmosphere.onSurfaceVariant
                        )
                    }
                }

                if (state.savedCities.isEmpty()) {
                    item(key = "empty_cities") {
                        Text(
                            text = "暂未添加城市\n点击上方定位或搜索添加",
                            fontSize = 11.sp,
                            color = atmosphere.onSurfaceVariant.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                        )
                    }
                } else {
                    items(state.savedCities, key = { "saved_${it.id}" }) { city ->
                        val isSelected = city.id == state.selectedCity?.id
                        Card(
                            onClick = { onSelectCity(city) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .transformedHeight(this, transformationSpec),
                            transformation = SurfaceTransformation(transformationSpec),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) atmosphere.cardContainerElevated else atmosphere.cardContainer,
                                contentColor = atmosphere.onSurface
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (city.isCurrentGps) "◎ ${city.name}" else city.name,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = atmosphere.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (city.admin.isNotBlank()) {
                                        Text(
                                            text = city.admin,
                                            fontSize = 10.sp,
                                            color = atmosphere.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Spacer(Modifier.width(6.dp))

                                if (isSelected) {
                                    Text(
                                        text = "当前",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = atmosphere.primaryAccent
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color(0x2AFFFFFF))
                                            .clickable { onRemoveCity(city.id) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "×",
                                            fontSize = 14.sp,
                                            color = atmosphere.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 圆形表盘额外底部安全容量垫片，确保最后一项永远完整可点且零裁剪
                item(key = "bottom_safe_spacer") {
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }
        }
    }
}
