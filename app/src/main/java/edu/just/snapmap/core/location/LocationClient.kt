package edu.just.snapmap.core.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import edu.just.snapmap.domain.model.GeoPoint
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

interface LocationProvider {
    fun hasPermission(): Boolean
    suspend fun currentLocation(): GeoPoint?
}

class AndroidLocationProvider(context: Context) : LocationProvider {
    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    override fun hasPermission(): Boolean =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
            ContextCompat.checkSelfPermission(appContext, it) == PackageManager.PERMISSION_GRANTED
        }

    @SuppressLint("MissingPermission")
    override suspend fun currentLocation(): GeoPoint? {
        if (!hasPermission() || !LocationManagerCompat.isLocationEnabled(manager)) return null

        lastFix?.let { (point, at) -> if (SystemClock.elapsedRealtime() - at < REUSE_MS) return point }

        return findLocation()?.also { lastFix = it to SystemClock.elapsedRealtime() }
    }

    @Volatile
    private var lastFix: Pair<GeoPoint, Long>? = null

    @SuppressLint("MissingPermission")
    private suspend fun findLocation(): GeoPoint? {
        val recent = lastKnown()?.takeIf { System.currentTimeMillis() - it.time < RECENT_MS }
        if (recent != null) return recent.toGeoPoint()

        val provider = bestProvider() ?: return lastKnown()?.toGeoPoint()
        val fresh = withTimeoutOrNull(TIMEOUT_MS) {
            suspendCancellableCoroutine<Location?> { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                LocationManagerCompat.getCurrentLocation(
                    manager, provider, signal, ContextCompat.getMainExecutor(appContext),
                ) { location -> if (cont.isActive) cont.resume(location) }
            }
        }
        return (fresh ?: lastKnown())?.toGeoPoint()
    }

    private fun bestProvider(): String? {
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
        }
        return candidates.firstOrNull { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
    }

    @SuppressLint("MissingPermission")
    private fun lastKnown(): Location? = manager.getProviders(true)
        .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }

    private fun Location.toGeoPoint() = GeoPoint(latitude, longitude)

    private companion object {
        const val RECENT_MS = 30 * 60 * 1000L
        const val TIMEOUT_MS = 10_000L
        const val REUSE_MS = 2 * 60 * 1000L
    }
}
