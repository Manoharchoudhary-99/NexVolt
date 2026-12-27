package com.example.data.remote

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.domain.model.GeoPoint
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class GeoFix(
    val point: GeoPoint,
    val bearing: Float = 0f,
    val speedMps: Float = 0f,
    val accuracyM: Float = 999f,
    val provider: String = "gps",
)

/**
 * Provides real device GPS location fixes and continuous live location updates
 * using BOTH Android hardware LocationManager (GPS_PROVIDER + NETWORK_PROVIDER)
 * and Play Services FusedLocationProviderClient for rock-solid accuracy.
 * Never emits fake or hardcoded coordinates.
 */
object LiveLocationHelper {

    /** Reference hub in central Pune (Shivajinagar) when user chooses Pune inside the app. */
    val PUNE_DEFAULT_POINT = GeoPoint(18.5308, 73.8475)
    const val PUNE_DEFAULT_LABEL = "Shivajinagar, Pune"

    /** Geographic bounds covering Pune Municipal Corporation & PCMC region. */
    fun isInPuneOrPcmc(point: GeoPoint): Boolean =
        point.latitude in 18.38..18.75 && point.longitude in 73.65..74.05

    /** Geographic bounds covering India (used to ignore out-of-region emulator default GPS). */
    fun isInIndia(point: GeoPoint): Boolean =
        point.latitude in 6.5..37.5 && point.longitude in 68.0..97.5

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun hasFineLocation(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

    fun isLocationEnabled(context: Context): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return LocationManagerCompat.isLocationEnabled(lm)
    }

    fun openLocationSettings(context: Context) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        } catch (_: Exception) {
        }
    }

    private fun Location.toGeoFix(): GeoFix? {
        if (!latitude.isFinite() || !longitude.isFinite()) return null
        if (latitude == 0.0 && longitude == 0.0) return null
        return GeoFix(
            point = GeoPoint(latitude, longitude),
            bearing = if (hasBearing()) bearing else 0f,
            speedMps = if (hasSpeed()) speed else 0f,
            accuracyM = if (hasAccuracy()) accuracy else 999f,
            provider = provider ?: "gps",
        )
    }

    private fun isBetterFix(candidate: GeoFix, current: GeoFix?): Boolean {
        if (current == null) return true
        if (candidate.provider == LocationManager.GPS_PROVIDER && current.provider != LocationManager.GPS_PROVIDER) {
            return true
        }
        return candidate.accuracyM <= current.accuracyM + 15f
    }

    /**
     * Emits real live GPS location fixes (position + bearing + speed) while collected.
     * Listens simultaneously to hardware GPS_PROVIDER, NETWORK_PROVIDER, and FusedLocationProviderClient.
     */
    @SuppressLint("MissingPermission")
    fun observeLiveFixes(
        context: Context,
        intervalMs: Long = 2000L,
        minDistanceMeters: Float = 5f,
    ): Flow<GeoFix> = callbackFlow {
        if (!hasLocationPermission(context)) {
            close()
            return@callbackFlow
        }

        val appCtx = context.applicationContext
        val lm = appCtx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val fused = LocationServices.getFusedLocationProviderClient(appCtx)
        var bestFix: GeoFix? = null

        fun emitFix(loc: Location?) {
            val fix = loc?.toGeoFix() ?: return
            if (isBetterFix(fix, bestFix) || fix.provider == LocationManager.GPS_PROVIDER) {
                bestFix = fix
                trySend(fix)
            }
        }

        // 1. Seed immediately from best real last-known device fix (GPS preferred)
        try {
            val gpsLast = if (hasFineLocation(appCtx)) lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER) else null
            val netLast = lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            val bestLast = listOfNotNull(gpsLast, netLast)
                .filter { it.latitude.isFinite() && it.longitude.isFinite() && !(it.latitude == 0.0 && it.longitude == 0.0) }
                .minByOrNull { if (it.hasAccuracy()) it.accuracy else 9999f }
            emitFix(bestLast)
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }

        // 2. Hardware LocationManager listener (direct mobile GPS chip + network fallback)
        val hwListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                emitFix(location)
            }

            @Deprecated("Deprecated in Android API")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }

        try {
            if (lm != null && lm.isProviderEnabled(LocationManager.GPS_PROVIDER) && hasFineLocation(appCtx)) {
                lm.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    intervalMs,
                    minDistanceMeters,
                    hwListener,
                    Looper.getMainLooper(),
                )
            }
            if (lm != null && lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    intervalMs * 2,
                    minDistanceMeters * 2,
                    hwListener,
                    Looper.getMainLooper(),
                )
            }
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }

        // 3. FusedLocationProviderClient listener (sensor-fused GPS)
        val fusedRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis(1000L)
            .setMinUpdateDistanceMeters(minDistanceMeters)
            .setWaitForAccurateLocation(false)
            .build()

        val fusedCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                emitFix(result.lastLocation)
            }
        }

        try {
            fused.lastLocation.addOnSuccessListener { loc -> emitFix(loc) }
            fused.requestLocationUpdates(fusedRequest, fusedCallback, Looper.getMainLooper())
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }

        awaitClose {
            try {
                lm?.removeUpdates(hwListener)
            } catch (_: Exception) {
            }
            try {
                fused.removeLocationUpdates(fusedCallback)
            } catch (_: Exception) {
            }
        }
    }

    fun observeLiveLocation(
        context: Context,
        intervalMs: Long = 2000L,
        minDistanceMeters: Float = 5f,
    ): Flow<GeoPoint> = observeLiveFixes(context, intervalMs, minDistanceMeters).map { it.point }

    @SuppressLint("MissingPermission")
    suspend fun fetchFreshLocation(context: Context): GeoPoint? = fetchFreshFix(context)?.point

    @SuppressLint("MissingPermission")
    suspend fun fetchFreshFix(context: Context): GeoFix? {
        if (!hasLocationPermission(context)) return null
        val appCtx = context.applicationContext
        val lm = appCtx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val fused = LocationServices.getFusedLocationProviderClient(appCtx)

        // 1. Direct hardware GPS provider last fix if very fresh (< 20s)
        try {
            if (lm != null && hasFineLocation(appCtx)) {
                val gpsLast = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                if (gpsLast != null && (System.currentTimeMillis() - gpsLast.time) in 0..20_000L) {
                    gpsLast.toGeoFix()?.let { return it }
                }
            }
        } catch (_: Exception) {
        }

        // 2. Fresh high-accuracy Fused fix (5s timeout)
        val fresh = withTimeoutOrNull(5000L) {
            suspendCancellableCoroutine<GeoFix?> { cont ->
                val cts = CancellationTokenSource()
                cont.invokeOnCancellation { cts.cancel() }
                try {
                    fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                        .addOnSuccessListener { loc ->
                            if (cont.isActive) cont.resume(loc?.toGeoFix())
                        }
                        .addOnFailureListener {
                            if (cont.isActive) cont.resume(null)
                        }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
        if (fresh != null) return fresh

        // 3. Direct hardware LocationManager single GPS/Network update (6s timeout)
        if (lm != null) {
            val hwFix = withTimeoutOrNull(6000L) {
                suspendCancellableCoroutine<GeoFix?> { cont ->
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            val fix = location.toGeoFix()
                            if (fix != null && cont.isActive) {
                                lm.removeUpdates(this)
                                cont.resume(fix)
                            }
                        }
                        @Deprecated("Deprecated in Android API")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                        override fun onProviderEnabled(provider: String) {}
                        override fun onProviderDisabled(provider: String) {}
                    }
                    cont.invokeOnCancellation {
                        try { lm.removeUpdates(listener) } catch (_: Exception) {}
                    }
                    try {
                        var registered = false
                        if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER) && hasFineLocation(appCtx)) {
                            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0L, 0f, listener, Looper.getMainLooper())
                            registered = true
                        }
                        if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                            lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 0L, 0f, listener, Looper.getMainLooper())
                            registered = true
                        }
                        if (!registered && cont.isActive) cont.resume(null)
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
            if (hwFix != null) return hwFix
        }

        // 4. Last known real device fix (never hardcoded!)
        try {
            val gpsLast = if (hasFineLocation(appCtx)) lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER) else null
            val netLast = lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            listOfNotNull(gpsLast, netLast)
                .mapNotNull { it.toGeoFix() }
                .minByOrNull { it.accuracyM }
                ?.let { return it }
        } catch (_: Exception) {
        }

        return withTimeoutOrNull(2500L) {
            suspendCancellableCoroutine<GeoFix?> { cont ->
                try {
                    fused.lastLocation
                        .addOnSuccessListener { loc ->
                            if (cont.isActive) cont.resume(loc?.toGeoFix())
                        }
                        .addOnFailureListener {
                            if (cont.isActive) cont.resume(null)
                        }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }
}
