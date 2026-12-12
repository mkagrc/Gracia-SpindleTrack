package com.example.spindletrack_android.ui.shops

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicBoolean

sealed interface ShopLocationOutcome {
    data class Success(val latitude: Double, val longitude: Double) : ShopLocationOutcome
    data object TimedOut : ShopLocationOutcome
    data object Unavailable : ShopLocationOutcome
}

/** One-shot device location for "Near me"; no Play Services dependency. */
object ShopLocationProvider {

    const val TIMEOUT_MS = 10_000L

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun request(context: Context, onResult: (ShopLocationOutcome) -> Unit) {
        if (!hasPermission(context)) {
            onResult(ShopLocationOutcome.Unavailable)
            return
        }
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (manager == null) {
            onResult(ShopLocationOutcome.Unavailable)
            return
        }
        val lastKnown = lastKnown(manager)
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER
        ).filter { provider ->
            runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
        }
        if (providers.isEmpty()) {
            onResult(
                lastKnown?.let { ShopLocationOutcome.Success(it.latitude, it.longitude) }
                    ?: ShopLocationOutcome.Unavailable
            )
            return
        }

        val handler = Handler(Looper.getMainLooper())
        val delivered = AtomicBoolean(false)
        lateinit var listener: LocationListener

        fun deliver(outcome: ShopLocationOutcome) {
            if (!delivered.compareAndSet(false, true)) return
            runCatching { manager.removeUpdates(listener) }
            handler.removeCallbacksAndMessages(null)
            onResult(outcome)
        }

        listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                deliver(ShopLocationOutcome.Success(location.latitude, location.longitude))
            }

            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

            override fun onProviderEnabled(provider: String) = Unit

            override fun onProviderDisabled(provider: String) {
                if (providers.none { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }) {
                    deliver(
                        lastKnown?.let { ShopLocationOutcome.Success(it.latitude, it.longitude) }
                            ?: ShopLocationOutcome.Unavailable
                    )
                }
            }
        }

        try {
            providers.forEach { provider ->
                manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
            }
        } catch (_: SecurityException) {
            deliver(ShopLocationOutcome.Unavailable)
            return
        }

        handler.postDelayed({
            deliver(
                lastKnown?.let { ShopLocationOutcome.Success(it.latitude, it.longitude) }
                    ?: ShopLocationOutcome.TimedOut
            )
        }, TIMEOUT_MS)
    }

    @Suppress("MissingPermission")
    private fun lastKnown(manager: LocationManager): Location? =
        runCatching {
            listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            ).mapNotNull { provider -> manager.getLastKnownLocation(provider) }
                .maxByOrNull { it.time }
        }.getOrNull()
}
