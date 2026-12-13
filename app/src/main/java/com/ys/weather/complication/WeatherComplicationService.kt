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
import com.ys.weather.data.WeatherRepository
import kotlin.math.roundToInt

class WeatherComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        buildData(type, 24f, 16f, 27f, "晴", 82, null)

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val snap = WeatherRepository(applicationContext).getFreshSnapshotForWidget()
        val temp = snap?.current?.temperatureC?.toFloat() ?: 22f
        val min = snap?.daily?.firstOrNull()?.tempMinC?.toFloat() ?: (temp - 5f)
        val max = snap?.daily?.firstOrNull()?.tempMaxC?.toFloat() ?: (temp + 5f)
        val label = snap?.current?.label ?: "晴"
        val glow = snap?.sunsetGlow?.sunsetScore ?: 60

        val tapAction = PendingIntent.getActivity(
            applicationContext,
            1001,
            Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return buildData(request.complicationType, temp, min, max, label, glow, tapAction)
    }

    private fun buildData(
        type: ComplicationType,
        tempC: Float,
        minC: Float,
        maxC: Float,
        label: String,
        glowScore: Int,
        tapAction: PendingIntent?
    ): ComplicationData? {
        val icon = MonochromaticImage.Builder(
            Icon.createWithResource(applicationContext, R.drawable.ic_complication_sun)
        ).build()
        val tempStr = "${tempC.roundToInt()}°"
        val desc = PlainComplicationText.Builder("$label $tempStr").build()

        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                text = PlainComplicationText.Builder(tempStr).build(),
                contentDescription = desc
            )
                .setTitle(PlainComplicationText.Builder(label.take(3)).build())
                .setMonochromaticImage(icon)
                .setTapAction(tapAction)
                .build()

            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                text = PlainComplicationText.Builder("$tempStr $label · 晚霞$glowScore%").build(),
                contentDescription = desc
            )
                .setMonochromaticImage(icon)
                .setTapAction(tapAction)
                .build()

            ComplicationType.RANGED_VALUE -> {
                val safeMax = if (maxC <= minC) minC + 1f else maxC
                RangedValueComplicationData.Builder(
                    value = tempC.coerceIn(minC, safeMax),
                    min = minC,
                    max = safeMax,
                    contentDescription = desc
                )
                    .setText(PlainComplicationText.Builder(tempStr).build())
                    .setMonochromaticImage(icon)
                    .setTapAction(tapAction)
                    .build()
            }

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
