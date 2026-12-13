package com.ys.weather.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import com.ys.weather.model.CityCatalog
import com.ys.weather.model.CityLocation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * 三星 Watch7 国行无 GMS 原生定位器：
 * 完全不依赖 Google Play Services FusedLocation，直接使用 Android LocationManager。
 */
class WatchLocationProvider(private val context: Context) {

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    suspend fun resolveCurrentCity(): CityLocation? {
        if (!hasLocationPermission()) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null

        val bestLast = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }

        // 若有 30 分钟内的有效缓存位置直接使用，避免手表耗电
        val freshLocation = if (bestLast != null && System.currentTimeMillis() - bestLast.time < 30 * 60_000L) {
            bestLast
        } else {
            requestSingleLocation(lm) ?: bestLast
        } ?: return null

        val nearest = CityCatalog.nearestCity(freshLocation.latitude, freshLocation.longitude)
        return CityLocation(
            id = "gps_current",
            name = nearest.name,
            admin = nearest.admin,
            latitude = freshLocation.latitude,
            longitude = freshLocation.longitude,
            isCurrentGps = true
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleLocation(lm: LocationManager): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val provider = when {
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> return null
        }
        return withTimeoutOrNull(6000L) {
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
}
