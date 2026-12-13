package com.ys.weather.tile

import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.wrap
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material.Text
import androidx.wear.protolayout.material.Typography
import androidx.wear.protolayout.material.layouts.PrimaryLayout
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.ys.weather.MainActivity
import com.ys.weather.data.local.WeatherCacheStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class WeatherTileService : TileService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        CallbackToFutureAdapter.getFuture { completer ->
            val job = serviceScope.launch {
                try {
                    val cache = WeatherCacheStore(applicationContext)
                    val snap = cache.getCachedSnapshot()

                    val city = snap?.city?.name ?: "云晴"
                    val temp = snap?.current?.temperatureC?.roundToInt()?.let { "${it}°" } ?: "--°"
                    val cond = snap?.current?.label ?: "点击刷新"
                    val hiLo = snap?.daily?.firstOrNull()?.let {
                        "${it.tempMaxC.roundToInt()}°/${it.tempMinC.roundToInt()}°"
                    } ?: ""
                    val glow = snap?.sunsetGlow?.let { "晚霞 ${it.sunsetScore}%" } ?: ""

                    val openAppClickable = ModifiersBuilders.Clickable.Builder()
                        .setId("open_weather_app")
                        .setOnClick(
                            ActionBuilders.LaunchAction.Builder()
                                .setAndroidActivity(
                                    ActionBuilders.AndroidActivity.Builder()
                                        .setPackageName(packageName)
                                        .setClassName(MainActivity::class.java.name)
                                        .build()
                                )
                                .build()
                        )
                        .build()

                    val content = LayoutElementBuilders.Column.Builder()
                        .setWidth(expand())
                        .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                        .addContent(
                            Text.Builder(this@WeatherTileService, temp)
                                .setTypography(Typography.TYPOGRAPHY_DISPLAY1)
                                .setColor(argb(0xFFF6F8FF.toInt()))
                                .build()
                        )
                        .addContent(
                            Text.Builder(this@WeatherTileService, "$cond  $hiLo".trim())
                                .setTypography(Typography.TYPOGRAPHY_BODY2)
                                .setColor(argb(0xFFB8CBE8.toInt()))
                                .build()
                        )
                        .apply {
                            if (glow.isNotEmpty()) {
                                addContent(
                                    LayoutElementBuilders.Spacer.Builder().setHeight(dp(6f)).build()
                                )
                                addContent(
                                    LayoutElementBuilders.Box.Builder()
                                        .setWidth(wrap())
                                        .setModifiers(
                                            ModifiersBuilders.Modifiers.Builder()
                                                .setBackground(
                                                    ModifiersBuilders.Background.Builder()
                                                        .setColor(argb(0xFF3E2430.toInt()))
                                                        .setCorner(
                                                            ModifiersBuilders.Corner.Builder()
                                                                .setRadius(dp(12f))
                                                                .build()
                                                        )
                                                        .build()
                                                )
                                                .setPadding(
                                                    ModifiersBuilders.Padding.Builder()
                                                        .setStart(dp(10f))
                                                        .setEnd(dp(10f))
                                                        .setTop(dp(3f))
                                                        .setBottom(dp(3f))
                                                        .build()
                                                )
                                                .build()
                                        )
                                        .addContent(
                                            Text.Builder(this@WeatherTileService, glow)
                                                .setTypography(Typography.TYPOGRAPHY_CAPTION1)
                                                .setColor(argb(0xFFFFC194.toInt()))
                                                .build()
                                        )
                                        .build()
                                )
                            }
                        }
                        .build()

                    val primaryLayout = PrimaryLayout.Builder(requestParams.deviceConfiguration)
                        .setPrimaryLabelTextContent(
                            Text.Builder(this@WeatherTileService, city)
                                .setTypography(Typography.TYPOGRAPHY_TITLE3)
                                .setColor(argb(0xFF9AC8FF.toInt()))
                                .build()
                        )
                        .setContent(content)
                        .build()

                    val rootBox = LayoutElementBuilders.Box.Builder()
                        .setWidth(expand())
                        .setHeight(expand())
                        .setModifiers(
                            ModifiersBuilders.Modifiers.Builder()
                                .setClickable(openAppClickable)
                                .setBackground(
                                    ModifiersBuilders.Background.Builder()
                                        .setColor(argb(0xFF0E1424.toInt()))
                                        .build()
                                )
                                .build()
                        )
                        .addContent(primaryLayout)
                        .build()

                    val tile = TileBuilders.Tile.Builder()
                        .setResourcesVersion("1")
                        .setFreshnessIntervalMillis(30 * 60_000L)
                        .setTileTimeline(
                            TimelineBuilders.Timeline.Builder()
                                .addTimelineEntry(
                                    TimelineBuilders.TimelineEntry.Builder()
                                        .setLayout(
                                            LayoutElementBuilders.Layout.Builder()
                                                .setRoot(rootBox)
                                                .build()
                                        )
                                        .build()
                                )
                                .build()
                        )
                        .build()
                    completer.set(tile)
                } catch (t: Throwable) {
                    completer.setException(t)
                }
            }
            completer.addCancellationListener({ job.cancel() }, Runnable::run)
            "WeatherTileRequest"
        }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest
    ): ListenableFuture<ResourceBuilders.Resources> =
        CallbackToFutureAdapter.getFuture { completer ->
            completer.set(
                ResourceBuilders.Resources.Builder()
                    .setVersion("1")
                    .build()
            )
            "WeatherTileResources"
        }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
