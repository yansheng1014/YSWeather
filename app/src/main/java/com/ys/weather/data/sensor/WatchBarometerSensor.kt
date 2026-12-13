package com.ys.weather.data.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * 三星 Galaxy Watch7 硬件气压计传感器适配器：
 * 1. 前台按需注册，离开页面或熄屏自动注销监听，零后台耗电；
 * 2. 提供低延迟单次采样 readOnce() 供表盘第三方组件实时反推海拔。
 */
class WatchBarometerSensor(private val context: Context) {

    private val sensorManager: SensorManager?
        get() = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    fun isAvailable(): Boolean =
        sensorManager?.getDefaultSensor(Sensor.TYPE_PRESSURE) != null

    fun pressureFlow(): Flow<Float> = callbackFlow {
        val sm = sensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_PRESSURE)
        if (sm == null || sensor == null) {
            close()
            return@callbackFlow
        }

        var lastEmitted = Float.NaN
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val hpa = event.values.firstOrNull() ?: return
                if (hpa !in 300f..1100f) return
                // 0.08 hPa 抖动过滤，减少无意义 Compose 重组
                if (lastEmitted.isNaN() || kotlin.math.abs(hpa - lastEmitted) >= 0.08f) {
                    lastEmitted = hpa
                    trySend(hpa)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sm.unregisterListener(listener) }
    }

    suspend fun readOnce(timeoutMs: Long = 1600L): Float? {
        val sm = sensorManager ?: return null
        val sensor = sm.getDefaultSensor(Sensor.TYPE_PRESSURE) ?: return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        val hpa = event.values.firstOrNull()
                        if (hpa != null && hpa in 300f..1100f) {
                            sm.unregisterListener(this)
                            if (cont.isActive) cont.resume(hpa)
                        }
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }
                cont.invokeOnCancellation { sm.unregisterListener(listener) }
                val ok = sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_FASTEST)
                if (!ok && cont.isActive) {
                    cont.resume(null)
                }
            }
        }
    }
}
