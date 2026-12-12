package com.example.spindletrack_android.data.shops

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** A customer start point for directions (saved profile pin or a fresh GPS fix). */
data class ShopDirectionsOrigin(
    val latitude: Double,
    val longitude: Double
)

/**
 * Directions links mirrored from frontend/src/shared/utils/maps.js and
 * directionsStartPoint.js. The saved profile pin is the preferred origin; GPS
 * is only the fallback, and the shop address is used when the shop has no pin.
 */
data class ShopDirectionsPlan(
    val directionsUrl: String,
    val viewOnMapUrl: String,
    val approximate: Boolean,
    val hasShopPin: Boolean
) {
    val available: Boolean get() = directionsUrl.isNotEmpty()
}

object ShopDirections {

    const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"

    /** Valid saved pin from POST /api/auth/session (or the profile); null when absent or invalid. */
    fun savedOrigin(latitude: Double?, longitude: Double?): ShopDirectionsOrigin? {
        if (!ShopRules.isValidPhCoordinate(latitude, longitude)) return null
        return ShopDirectionsOrigin(latitude!!, longitude!!)
    }

    /** Saved pin first; GPS is only the fallback, matching directionsStartPoint.js. */
    fun preferredOrigin(
        savedOrigin: ShopDirectionsOrigin?,
        gpsOrigin: ShopDirectionsOrigin? = null
    ): ShopDirectionsOrigin? =
        savedOrigin?.takeIf { ShopRules.isValidPhCoordinate(it.latitude, it.longitude) }
            ?: gpsOrigin?.takeIf { ShopRules.isValidPhCoordinate(it.latitude, it.longitude) }

    fun buildDirectionsUrl(
        shopLatitude: Double?,
        shopLongitude: Double?,
        shopAddress: String?,
        origin: ShopDirectionsOrigin? = null
    ): String {
        val destination = if (ShopRules.isValidPhCoordinate(shopLatitude, shopLongitude)) {
            "${ShopRules.plainCoordinate(shopLatitude!!)},${ShopRules.plainCoordinate(shopLongitude!!)}"
        } else {
            encode(shopAddress.orEmpty().trim())
        }
        if (destination.isEmpty()) return ""
        val originParam = origin
            ?.takeIf { ShopRules.isValidPhCoordinate(it.latitude, it.longitude) }
            ?.let { "&origin=${ShopRules.plainCoordinate(it.latitude)},${ShopRules.plainCoordinate(it.longitude)}" }
            .orEmpty()
        return "https://www.google.com/maps/dir/?api=1$originParam&destination=$destination&travelmode=driving"
    }

    fun plan(
        latitude: Double?,
        longitude: Double?,
        address: String?
    ): ShopDirectionsPlan {
        val hasPin = ShopRules.isValidPhCoordinate(latitude, longitude)
        val destination = if (hasPin) {
            "${ShopRules.plainCoordinate(latitude!!)},${ShopRules.plainCoordinate(longitude!!)}"
        } else {
            encode(address.orEmpty().trim())
        }
        val directionsUrl = if (destination.isEmpty()) {
            ""
        } else {
            "https://www.google.com/maps/dir/?api=1&destination=$destination&travelmode=driving"
        }
        val viewUrl = if (destination.isEmpty()) {
            ""
        } else {
            "https://www.google.com/maps/search/?api=1&query=$destination"
        }
        return ShopDirectionsPlan(
            directionsUrl = directionsUrl,
            viewOnMapUrl = viewUrl,
            approximate = directionsUrl.isNotEmpty() && !hasPin,
            hasShopPin = hasPin
        )
    }

    fun telUri(contactNumber: String?): String? {
        val sanitized = contactNumber.orEmpty().replace(Regex("[^\\d+]"), "")
        return sanitized.takeIf { it.any(Char::isDigit) }?.let { "tel:$it" }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
}
