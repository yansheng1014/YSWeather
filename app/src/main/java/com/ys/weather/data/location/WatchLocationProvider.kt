package com.ys.weather.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import com.ys.weather.model.CityLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * 三星 Watch7 国行无 GMS 高精度原生定位器：
 * 1. 优先并行请求 AOSP FUSED / GPS / NETWORK 实时位置，彻底解决定位漂移或误映射大城市问题；
 * 2. 结合在线逆地理编码 + 系统 Geocoder 精准还原真实地级市/区县名（如南阳、卧龙区）。
 */
class WatchLocationProvider(private val context: Context) {

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    suspend fun resolveCurrentCity(
        forceFresh: Boolean = false,
        reverseGeocode: suspend (Double, Double) -> Pair<String, String>?
    ): CityLocation? {
        if (!hasLocationPermission()) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null

        val bestLast = getBestLastKnown(lm)
        val location = if (!forceFresh && bestLast != null && System.currentTimeMillis() - bestLast.time < 5 * 60_000L) {
            bestLast
        } else {
            requestFreshLocation(lm) ?: bestLast
        } ?: return null

        val (name, admin) = reverseGeocode(location.latitude, location.longitude)
            ?: androidGeocode(location.latitude, location.longitude)
            ?: ("当前位置" to String.format(Locale.US, "%.2f°, %.2f°", location.latitude, location.longitude))

        return CityLocation(
            id = "gps_current",
            name = name,
            admin = admin,
            latitude = location.latitude,
            longitude = location.longitude,
            isCurrentGps = true
        )
    }

    @SuppressLint("MissingPermission")
    private fun getBestLastKnown(lm: LocationManager): Location? {
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        return providers.mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.maxWithOrNull(
            compareBy<Location> { it.time / 60_000L }.thenByDescending { it.accuracy }
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFreshLocation(lm: LocationManager): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return coroutineScope {
            val candidates = buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    runCatching { lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) }.getOrDefault(false)
                ) {
                    add(LocationManager.FUSED_PROVIDER)
                }
                if (runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) {
                    add(LocationManager.GPS_PROVIDER)
                }
                if (runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) {
                    add(LocationManager.NETWORK_PROVIDER)
                }
            }
            if (candidates.isEmpty()) return@coroutineScope null

            // 并行请求各可用定位源，优先选取精度最高（accuracy 最小）的有效定位
            val jobs = candidates.map { provider ->
                async { requestProviderOnce(lm, provider, timeoutMs = 8000L) }
            }
            val results = jobs.mapNotNull { it.await() }
            results.minByOrNull { it.accuracy }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestProviderOnce(
        lm: LocationManager,
        provider: String,
        timeoutMs: Long
    ): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                runCatching {
                    lm.getCurrentLocation(provider, signal, context.mainExecutor) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun androidGeocode(lat: Double, lon: Double): Pair<String, String>? =
        withContext(Dispatchers.IO) {
            if (!Geocoder.isPresent()) return@withContext null
            runCatching {
                val geocoder = Geocoder(context, Locale.SIMPLIFIED_CHINESE)
                val list = geocoder.getFromLocation(lat, lon, 1)
                val addr = list?.firstOrNull() ?: return@runCatching null
                val city = (addr.locality ?: addr.subAdminArea ?: addr.adminArea)?.trim().orEmpty()
                if (city.isBlank()) return@runCatching null
                val admin = listOfNotNull(
                    addr.adminArea?.removeSuffix("省")?.removeSuffix("市"),
                    addr.subLocality?.takeIf { it != city }
                ).distinct().joinToString(" · ")
                city.removeSuffix("市") to admin
            }.getOrNull()
        }
}
