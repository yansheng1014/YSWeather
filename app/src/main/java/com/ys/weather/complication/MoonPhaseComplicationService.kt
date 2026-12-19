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
import com.ys.weather.engine.AstronomyEngine
import kotlin.math.roundToInt

class MoonPhaseComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        buildData(type, "盈凸月", 86, "17:20", null)

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val city = WeatherCacheStore(applicationContext).getSelectedCity()
        val astro = if (city != null) {
            AstronomyEngine.compute(city.latitude, city.longitude)
        } else {
            // 尚无已选城市时按默认东八区中纬度计算全球近似月相（月相全球几乎一致）
            AstronomyEngine.compute(35.0, 110.0)
        }
        val illumPct = (astro.moonIllumination * 100).roundToInt()
        val rise = AstronomyEngine.formatMinute(astro.moonriseMinute)

        val tapAction = PendingIntent.getActivity(
            applicationContext,
            1003,
            Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("initial_page", 3)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return buildData(request.complicationType, astro.moonPhaseName, illumPct, rise, tapAction)
    }

    private fun buildData(
        type: ComplicationType,
        phaseName: String,
        illumPct: Int,
        moonrise: String,
        tapAction: PendingIntent?
    ): ComplicationData? {
        val icon = MonochromaticImage.Builder(
            Icon.createWithResource(applicationContext, R.drawable.ic_complication_moon)
        ).build()
        val desc = PlainComplicationText.Builder("$phaseName 照明 $illumPct%").build()

        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                text = PlainComplicationText.Builder("$illumPct%").build(),
                contentDescription = desc
            )
                .setTitle(PlainComplicationText.Builder(phaseName.take(3)).build())
                .setMonochromaticImage(icon)
                .setTapAction(tapAction)
                .build()

            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                text = PlainComplicationText.Builder("$phaseName $illumPct% · 月升$moonrise").build(),
                contentDescription = desc
            )
                .setMonochromaticImage(icon)
                .setTapAction(tapAction)
                .build()

            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(
                value = illumPct.coerceIn(0, 100).toFloat(),
                min = 0f,
                max = 100f,
                contentDescription = desc
            )
                .setText(PlainComplicationText.Builder("$illumPct%").build())
                .setTitle(PlainComplicationText.Builder(phaseName.take(3)).build())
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
