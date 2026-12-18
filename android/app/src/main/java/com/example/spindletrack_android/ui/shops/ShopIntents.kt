package com.example.spindletrack_android.ui.shops

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.spindletrack_android.data.shops.ShopDirections
import com.example.spindletrack_android.data.shops.ShopDirectionsOrigin

/** A directions request for one shop, with the customer's saved pin when available. */
data class ShopDirectionsRequest(
    val latitude: Double?,
    val longitude: Double?,
    val address: String?,
    val savedOrigin: ShopDirectionsOrigin?
)

/** Opens a Maps directions URL in the Maps app, then any browser. */
fun openDirectionsUrl(context: Context, url: String) {
    if (url.isEmpty()) return
    val uri = Uri.parse(url)
    val mapsIntent = Intent(Intent.ACTION_VIEW, uri)
        .setPackage(ShopDirections.GOOGLE_MAPS_PACKAGE)
    if (runCatching { context.startActivity(mapsIntent) }.isSuccess) return
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
}

/**
 * Mirrors the website: the saved profile pin is used when valid; otherwise a
 * location permission prompt and the latest GPS/last-known fix supply the
 * origin, and the URL is opened without an origin when neither is available.
 */
class ShopDirectionsLauncher(
    private val context: Context,
    private val requestPermission: (Array<String>) -> Unit
) {
    private var pending: ShopDirectionsRequest? = null

    fun open(request: ShopDirectionsRequest) {
        val saved = ShopDirections.savedOrigin(
            request.savedOrigin?.latitude,
            request.savedOrigin?.longitude
        )
        if (saved != null) {
            openWithOrigin(request, saved)
            return
        }
        if (ShopLocationProvider.hasPermission(context)) {
            openWithGps(request)
        } else {
            pending = request
            requestPermission(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    fun onPermissionResult(granted: Boolean) {
        val request = pending ?: return
        pending = null
        if (granted) {
            openWithGps(request)
        } else {
            openWithOrigin(request, null)
        }
    }

    private fun openWithGps(request: ShopDirectionsRequest) {
        ShopLocationProvider.request(context) { outcome ->
            val gps = (outcome as? ShopLocationOutcome.Success)?.let {
                ShopDirectionsOrigin(it.latitude, it.longitude)
            }
            openWithOrigin(request, gps)
        }
    }

    private fun openWithOrigin(
        request: ShopDirectionsRequest,
        gpsOrigin: ShopDirectionsOrigin?
    ) {
        val saved = ShopDirections.savedOrigin(
            request.savedOrigin?.latitude,
            request.savedOrigin?.longitude
        )
        openDirectionsUrl(
            context,
            ShopDirections.buildDirectionsUrl(
                shopLatitude = request.latitude,
                shopLongitude = request.longitude,
                shopAddress = request.address,
                origin = ShopDirections.preferredOrigin(saved, gpsOrigin)
            )
        )
    }
}

@Composable
fun rememberShopDirectionsLauncher(): ShopDirectionsLauncher {
    val context = LocalContext.current
    val holder = remember { PermissionRequestHolder() }
    val launcher = remember(context) {
        ShopDirectionsLauncher(context) { permissions -> holder.launch?.invoke(permissions) }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        launcher.onPermissionResult(granted)
    }
    SideEffect { holder.launch = permissionLauncher::launch }
    return launcher
}

private class PermissionRequestHolder {
    var launch: ((Array<String>) -> Unit)? = null
}

fun openShopDialer(context: Context, contactNumber: String?) {
    val uri = ShopDirections.telUri(contactNumber) ?: return
    runCatching {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse(uri)))
    }
}
