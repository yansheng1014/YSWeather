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

class SunsetGlowComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        buildData(type, 84, "绚丽", 68, null)

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val snap = WeatherRepository(applicationContext).getFreshSnapshotForWidget()
        val glow = snap?.sunsetGlow
        val score = glow?.sunsetScore ?: 55
        val grade = glow?.sunsetGrade ?: "较佳"
        val sunriseScore = glow?.sunriseScore ?: 50

        val tapAction = PendingIntent.getActivity(
            applicationContext,
            1002,
            Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("initial_page", 4)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return buildData(request.complicationType, score, grade, sunriseScore, tapAction)
    }

    private fun buildData(
        type: ComplicationType,
        score: Int,
        grade: String,
        sunriseScore: Int,
        tapAction: PendingIntent?
    ): ComplicationData? {
        val icon = MonochromaticImage.Builder(
            Icon.createWithResource(applicationContext, R.drawable.ic_complication_glow)
        ).build()
        val pct = "$score%"
        val desc = PlainComplicationText.Builder("晚霞概率 $pct $grade").build()

        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                text = PlainComplicationText.Builder(pct).build(),
                contentDescription = desc
            )
                .setTitle(PlainComplicationText.Builder("晚霞").build())
                .setMonochromaticImage(icon)
                .setTapAction(tapAction)
                .build()

            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                text = PlainComplicationText.Builder("晚霞 $pct($grade) · 朝霞$sunriseScore%").build(),
                contentDescription = desc
            )
                .setMonochromaticImage(icon)
                .setTapAction(tapAction)
                .build()

            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(
                value = score.coerceIn(0, 100).toFloat(),
                min = 0f,
                max = 100f,
                contentDescription = desc
            )
                .setText(PlainComplicationText.Builder(pct).build())
                .setTitle(PlainComplicationText.Builder("晚霞").build())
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
