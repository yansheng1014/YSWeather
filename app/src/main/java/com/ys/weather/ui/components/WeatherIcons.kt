package com.ys.weather.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ys.weather.R
import com.ys.weather.model.WeatherCategory

/**
 * 精致 3D 质感开源天气图标（Microsoft Fluent 3D 高清 WebP 素材，MIT 协议）：
 * 主视觉支持轻微呼吸悬浮动效，列表内静态渲染零额外开销。
 */
@Composable
fun WeatherIcon(
    category: WeatherCategory,
    isDay: Boolean = true,
    size: Dp = 28.dp,
    animated: Boolean = true,
    modifier: Modifier = Modifier
) {
    @DrawableRes
    val resId = when (category) {
        WeatherCategory.CLEAR -> if (isDay) R.drawable.ic_wx_clear_day else R.drawable.ic_wx_clear_night
        WeatherCategory.PARTLY_CLOUDY -> if (isDay) R.drawable.ic_wx_partly_cloudy_day else R.drawable.ic_wx_partly_cloudy_night
        WeatherCategory.CLOUDY -> R.drawable.ic_wx_cloudy
        WeatherCategory.FOG -> R.drawable.ic_wx_fog
        WeatherCategory.DRIZZLE -> R.drawable.ic_wx_drizzle
        WeatherCategory.RAIN -> R.drawable.ic_wx_rain
        WeatherCategory.HEAVY_RAIN -> R.drawable.ic_wx_heavy_rain
        WeatherCategory.SNOW -> R.drawable.ic_wx_snow
        WeatherCategory.THUNDERSTORM -> R.drawable.ic_wx_thunderstorm
    }

    val motionModifier = if (animated) {
        val transition = rememberInfiniteTransition(label = "wx_3d_float")
        val floatY by transition.animateFloat(
            initialValue = -2.2f,
            targetValue = 2.2f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "wx_float_y"
        )
        val scale by transition.animateFloat(
            initialValue = 0.97f,
            targetValue = 1.03f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "wx_scale"
        )
        Modifier.graphicsLayer {
            translationY = floatY
            scaleX = scale
            scaleY = scale
        }
    } else {
        Modifier
    }

    Image(
        painter = painterResource(id = resId),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .size(size)
            .then(motionModifier)
    )
}
