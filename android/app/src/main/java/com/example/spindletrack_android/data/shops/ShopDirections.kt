package com.example.spindletrack_android.data.shops

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Directions targets mirrored from frontend/src/shared/utils/maps.js. The app
 * prefers the Google Navigation scheme, falls back to a geo: intent, and finally
 * opens the browser Google Maps directions URL.
 */
data class ShopDirectionsPlan(
    val navigationUri: String?,
    val geoUri: String?,
    val browserUrl: String,
    val viewOnMapUrl: String,
    val approximate: Boolean
) {
    val available: Boolean get() = navigationUri != null || geoUri != null || browserUrl.isNotEmpty()
}

object ShopDirections {

    fun plan(
        latitude: Double?,
        longitude: Double?,
        name: String?,
        address: String?
    ): ShopDirectionsPlan {
        val exact = ShopRules.isValidPhCoordinate(latitude, longitude)
        val label = name?.trim().orEmpty()
        val navUri = if (exact) {
            "google.navigation:q=${ShopRules.plainCoordinate(latitude!!)},${ShopRules.plainCoordinate(longitude!!)}&mode=d"
        } else {
            null
        }
        val geoUri = if (exact) {
            val coordinates = "${ShopRules.plainCoordinate(latitude!!)},${ShopRules.plainCoordinate(longitude!!)}"
            val query = if (label.isEmpty()) coordinates else "$coordinates(${encode(label)})"
            "geo:$coordinates?q=$query"
        } else {
            null
        }
        val destination = if (exact) {
            "${ShopRules.plainCoordinate(latitude!!)},${ShopRules.plainCoordinate(longitude!!)}"
        } else {
            encode(address.orEmpty().trim())
        }
        val browserUrl = if (destination.isEmpty()) {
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
            navigationUri = navUri,
            geoUri = geoUri,
            browserUrl = browserUrl,
            viewOnMapUrl = viewUrl,
            approximate = browserUrl.isNotEmpty() && !exact
        )
    }

    fun telUri(contactNumber: String?): String? {
        val sanitized = contactNumber.orEmpty().replace(Regex("[^\\d+]"), "")
        return sanitized.takeIf { it.any(Char::isDigit) }?.let { "tel:$it" }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
}
