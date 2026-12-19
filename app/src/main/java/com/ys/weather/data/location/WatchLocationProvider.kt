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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * 三星 Watch7 高速高精度定位器：
 * 1. 并行竞态 FUSED / GPS / NETWORK：只要拿到 ≤150m 的高精度有效点立即返回，不再死等最慢通道；
 * 2. 若先拿到 ≤1500m 的粗略点，仅再短暂等待 1.8s 争取更精准的 GPS 锁定，总体硬上限 6s；
 * 3. 自动剔除 >3000m 的漂移点（除非无任何其他有效点），避免出现错位到隔壁城市的问题。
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
        val isLastFreshAndAccurate = bestLast != null &&
            System.currentTimeMillis() - bestLast.time < 3 * 60_000L &&
            bestLast.hasAccuracy() && bestLast.accuracy <= 500f

        val location = if (!forceFresh && isLastFreshAndAccurate) {
            bestLast
        } else {
            requestFreshLocationFast(lm) ?: bestLast?.takeIf {
                System.currentTimeMillis() - it.time < 30 * 60_000L && it.accuracy <= 3000f
            }
        } ?: return null

        val geo = withTimeoutOrNull(4000L) {
            reverseGeocode(location.latitude, location.longitude)
        } ?: androidGeocode(location.latitude, location.longitude)
            ?: ("当前位置" to String.format(Locale.US, "%.2f°, %.2f°", location.latitude, location.longitude))

        return CityLocation(
            id = "gps_current",
            name = geo.first,
            admin = geo.second,
            latitude = location.latitude,
            longitude = location.longitude,
            isCurrentGps = true
        )
    }

    @SuppressLint("MissingPermission")
    private fun getBestLastKnown(lm: LocationManager): Location? {
        val now = System.currentTimeMillis()
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        val all = providers.mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.filter { loc ->
            now - loc.time <= 6 * 3600_000L
        }
        if (all.isEmpty()) return null
        // 优先考虑 30 分钟以内且精度更高的点，避免旧的 5km 基站漂移点胜出
        return all.maxWithOrNull(
            compareBy<Location> { loc ->
                val ageMin = (now - loc.time) / 60_000L
                val accScore = if (loc.hasAccuracy()) loc.accuracy else 9999f
                when {
                    ageMin <= 5 && accScore <= 150f -> 4
                    ageMin <= 15 && accScore <= 600f -> 3
                    ageMin <= 30 && accScore <= 1500f -> 2
                    accScore <= 3000f -> 1
                    else -> 0
                }
            }.thenBy { it.time }.thenByDescending { if (it.hasAccuracy()) it.accuracy else 9999f }
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFreshLocationFast(lm: LocationManager): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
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
        if (candidates.isEmpty()) return null

        return coroutineScope {
            val channel = Channel<Location?>(candidates.size)
            val jobs = candidates.map { provider ->
                launch {
                    val loc = requestProviderOnce(lm, provider, timeoutMs = 5800L)
                    channel.trySend(loc)
                }
            }

            var best: Location? = null
            var received = 0
            var graceDeadline = Long.MAX_VALUE
            val hardDeadline = System.currentTimeMillis() + 6000L

            while (received < candidates.size) {
                val now = System.currentTimeMillis()
                val remaining = minOf(hardDeadline - now, graceDeadline - now)
                if (remaining <= 0L) break

                val next = withTimeoutOrNull(remaining) { channel.receive() } ?: break
                received++
                if (next != null) {
                    val acc = if (next.hasAccuracy()) next.accuracy else 9999f
                    if (best == null || acc < (if (best.hasAccuracy()) best.accuracy else 9999f)) {
                        best = next
                    }
                    // 拿到 ≤150m 高精度点立即结束竞态！
                    if (acc <= 150f) break
                    // 拿到 ≤1500m 有效点时最多再给 1.8 秒等待 GPS/FUSED 锁定
                    if (acc <= 1500f && graceDeadline == Long.MAX_VALUE) {
                        graceDeadline = System.currentTimeMillis() + 1800L
                    }
                }
            }

            jobs.forEach { it.cancel() }
            channel.close()
            best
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
