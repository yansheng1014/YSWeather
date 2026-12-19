package com.ys.weather.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.os.SystemClock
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
 * 三星 Watch7 高精度防漂移定位器：
 * 1. 并行启动 FUSED / GPS / NETWORK 实时更新（兼顾 getCurrentLocation 与 requestLocationUpdates），
 *    避免室内/蓝牙桥接冷启动 6s 过早超时；
 * 2. 拿到 ≤200m 高精度点立即返回；拿到 ≤1000m 有效点最多再等 3.5s 等待更精准 GPS 锁定，硬上限 12s；
 * 3. 严格剔除 >2500m 的粗略基站/IP 漂移点及过期缓存，修复此前精度排序方向反转的 bug。
 */
class WatchLocationProvider(private val context: Context) {

    companion object {
        private const val HARD_TIMEOUT_MS = 12_000L
        private const val GRACE_WAIT_MS = 3_500L
        private const val INSTANT_ACCEPT_ACC_M = 200f
        private const val USABLE_ACC_M = 1_000f
        private const val MAX_ACCEPT_ACC_M = 2_500f
        private const val MAX_FRESH_AGE_MS = 3 * 60_000L
        private const val MAX_FALLBACK_AGE_MS = 15 * 60_000L
    }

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
            ageMillis(bestLast) <= MAX_FRESH_AGE_MS &&
            bestLast.hasAccuracy() &&
            bestLast.accuracy <= 250f

        val location = if (!forceFresh && isLastFreshAndAccurate) {
            bestLast
        } else {
            val fresh = requestFreshLocation(lm)
            fresh ?: bestLast?.takeIf {
                ageMillis(it) <= MAX_FALLBACK_AGE_MS &&
                    it.hasAccuracy() &&
                    it.accuracy <= 1_500f
            }
        } ?: return null

        val geo = withTimeoutOrNull(4_500L) {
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

    private fun isValidCoordinate(loc: Location): Boolean {
        val lat = loc.latitude
        val lon = loc.longitude
        if (lat.isNaN() || lon.isNaN()) return false
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return false
        if (kotlin.math.abs(lat) < 0.01 && kotlin.math.abs(lon) < 0.01) return false
        return true
    }

    private fun ageMillis(loc: Location): Long {
        val elapsedAge = if (loc.elapsedRealtimeNanos > 0L) {
            (SystemClock.elapsedRealtimeNanos() - loc.elapsedRealtimeNanos) / 1_000_000L
        } else {
            Long.MAX_VALUE
        }
        val wallAge = (System.currentTimeMillis() - loc.time).coerceAtLeast(0L)
        return minOf(elapsedAge.coerceAtLeast(0L), wallAge)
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
        val all = providers.mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.filter { loc ->
            val acc = if (loc.hasAccuracy()) loc.accuracy else Float.MAX_VALUE
            isValidCoordinate(loc) && ageMillis(loc) <= 2 * 3600_000L && acc <= MAX_ACCEPT_ACC_M
        }
        if (all.isEmpty()) return null

        // 严格优先：时效+精度分档 -> 精度数值越小越优 -> 时间越新越优
        return all.maxWithOrNull(
            compareBy<Location> { loc ->
                val ageMin = ageMillis(loc) / 60_000L
                val acc = if (loc.hasAccuracy()) loc.accuracy else 9999f
                when {
                    ageMin <= 5 && acc <= 200f -> 4
                    ageMin <= 15 && acc <= 600f -> 3
                    ageMin <= 30 && acc <= 1500f -> 2
                    acc <= MAX_ACCEPT_ACC_M -> 1
                    else -> 0
                }
            }
                .thenBy { loc -> -(if (loc.hasAccuracy()) loc.accuracy else 9999f) }
                .thenBy { it.time }
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFreshLocation(lm: LocationManager): Location? {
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
            val channel = Channel<Location>(capacity = Channel.UNLIMITED)
            val jobs = buildList {
                candidates.forEach { provider ->
                    // 持续监听位置更新，以便逐步收敛到更高精度卫星点
                    add(launch { listenProviderUpdates(lm, provider, channel) })
                    // API 30+ 同步发起一次快速单点请求以加速首帧响应
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        add(launch {
                            val loc = requestCurrentOnce(lm, provider, timeoutMs = HARD_TIMEOUT_MS - 500L)
                            if (loc != null) channel.trySend(loc)
                        })
                    }
                }
            }

            var best: Location? = null
            var bestAcc = Float.MAX_VALUE
            var graceDeadline = Long.MAX_VALUE
            val hardDeadline = System.currentTimeMillis() + HARD_TIMEOUT_MS

            while (true) {
                val now = System.currentTimeMillis()
                val remaining = minOf(hardDeadline - now, graceDeadline - now)
                if (remaining <= 0L) break

                val next = withTimeoutOrNull(remaining) { channel.receive() } ?: break
                val acc = if (next.hasAccuracy()) next.accuracy else Float.MAX_VALUE
                if (!isValidCoordinate(next) || ageMillis(next) > MAX_FRESH_AGE_MS || acc > MAX_ACCEPT_ACC_M) continue

                if (best == null || acc < bestAcc || (acc == bestAcc && next.time > best.time)) {
                    best = next
                    bestAcc = acc
                }

                // 拿到高精度 GPS / FUSED 定位立即返回
                if (bestAcc <= INSTANT_ACCEPT_ACC_M) break

                // 拿到可用点（≤1000m）后最多再等 3.5s 尝试更精准锁定
                if (bestAcc <= USABLE_ACC_M && graceDeadline == Long.MAX_VALUE) {
                    graceDeadline = System.currentTimeMillis() + GRACE_WAIT_MS
                }
            }

            jobs.forEach { it.cancel() }
            channel.close()
            best
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun listenProviderUpdates(
        lm: LocationManager,
        provider: String,
        channel: Channel<Location>
    ) {
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine<Unit> { cont ->
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        channel.trySend(location)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                    override fun onProviderEnabled(provider: String) = Unit
                    override fun onProviderDisabled(provider: String) = Unit
                }
                val registered = runCatching {
                    lm.requestLocationUpdates(
                        provider,
                        500L,
                        0f,
                        listener,
                        Looper.getMainLooper()
                    )
                }.isSuccess
                if (!registered) {
                    if (cont.isActive) cont.resume(Unit)
                    return@suspendCancellableCoroutine
                }
                cont.invokeOnCancellation {
                    runCatching { lm.removeUpdates(listener) }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestCurrentOnce(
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
                val cleanCity = city.removeSuffix("市").removeSuffix("地区")
                val admin = listOfNotNull(
                    addr.adminArea?.removeSuffix("省")?.removeSuffix("市")?.removeSuffix("自治区"),
                    addr.subLocality?.takeIf { it != city && it != cleanCity }
                ).distinct().joinToString(" · ")
                cleanCity to admin
            }.getOrNull()
        }
}
