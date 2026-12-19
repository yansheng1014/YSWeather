package com.ys.weather.complication

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.MonochromaticImageComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.ys.weather.MainActivity
import com.ys.weather.R
import com.ys.weather.data.local.WeatherCacheStore
import com.ys.weather.data.sensor.WatchBarometerSensor
import com.ys.weather.engine.BarometerAltitudeEngine
import kotlin.math.roundToInt

/**
 * 三星表盘第三方组件：实时气压反推海拔
 * 直接调用 Watch7 硬件气压计并结合缓存的当地 QNH 海平面气压与气温精准反推当前海拔。
 */
class BarometerAltitudeComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        buildData(type, 128, 1008f, "气压平稳", null)

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val cache = WeatherCacheStore(applicationContext)
        val snap = cache.getCachedSnapshot()
        val sensorPressure = WatchBarometerSensor(applicationContext).readOnce()
        val history = if (sensorPressure != null) {
            cache.recordPressureSample(sensorPressure)
        } else {
            cache.getPressureHistory()
        }

        val reading = BarometerAltitudeEngine.compute(
            sensorPressureHpa = sensorPressure,
            seaLevelPressureHpa = snap?.current?.pressureHpa,
            temperatureC = snap?.current?.temperatureC,
            history = history,
            terrainElevationMeters = snap?.elevationMeters
        )

        val altMeters = reading?.altitudeMeters?.roundToInt() ?: 0
        val hpa = reading?.sensorPressureHpa ?: 1013f
        val trend = reading?.trendLabel ?: "气压平稳"

        val tapAction = PendingIntent.getActivity(
            applicationContext,
            1004,
            Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("initial_page", 4)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return buildData(request.complicationType, altMeters, hpa, trend, tapAction)
    }

    private fun buildData(
        type: ComplicationType,
        altMeters: Int,
        hpa: Float,
        trend: String,
        tapAction: PendingIntent?
    ): ComplicationData? {
        val icon = MonochromaticImage.Builder(
            Icon.createWithResource(applicationContext, R.drawable.ic_complication_altitude)
        ).build()
        val altStr = "${altMeters}m"
        val hpaInt = hpa.roundToInt()
        val desc = PlainComplicationText.Builder("海拔 $altStr 气压 ${hpaInt}hPa").build()

        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                text = PlainComplicationText.Builder(altStr).build(),
                contentDescription = desc
            )
                .setTitle(PlainComplicationText.Builder("${hpaInt}hPa").build())
                .setMonochromaticImage(icon)
                .setTapAction(tapAction)
                .build()

            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                text = PlainComplicationText.Builder("海拔 $altStr · ${hpaInt}hPa · $trend").build(),
                contentDescription = desc
            )
                .setMonochromaticImage(icon)
                .setTapAction(tapAction)
                .build()

            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(
                value = hpa.coerceIn(960f, 1040f),
                min = 960f,
                max = 1040f,
                contentDescription = desc
            )
                .setText(PlainComplicationText.Builder(altStr).build())
                .setTitle(PlainComplicationText.Builder("${hpaInt}hPa").build())
                .setMonochromaticImage(icon)
                .setTapAction(tapAction)
                .build()

            ComplicationType.MONOCHROMATIC_IMAGE -> MonochromaticImageComplicationData.Builder(
                monochromaticImage = icon,
                contentDescription = desc
            )
                .setTapAction(tapAction)
                .build()

            else -> null
        }
    }
}
