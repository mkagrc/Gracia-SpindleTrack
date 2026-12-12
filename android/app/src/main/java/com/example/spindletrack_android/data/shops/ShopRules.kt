package com.example.spindletrack_android.data.shops

import com.example.spindletrack_android.data.api.PublicShopDetailDto
import com.example.spindletrack_android.data.api.PublicShopSummaryDto
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Pure directory rules mirrored from frontend/src/shared/utils (philippines.js,
 * maps.js, PublicShopsPage.jsx) and the backend public shop service.
 */
object ShopRules {

    const val PAGE_SIZE = 20

    private val pesoFormat: DecimalFormat
        get() = DecimalFormat("₱#,##0.00", DecimalFormatSymbols(Locale.US))

    fun formatPeso(amount: Double?): String {
        val safe = if (amount != null && amount.isFinite()) amount else 0.0
        return pesoFormat.format(safe)
    }

    fun isValidPhCoordinate(lat: Double?, lng: Double?): Boolean {
        if (lat == null || lng == null || !lat.isFinite() || !lng.isFinite()) return false
        if (lat == 0.0 && lng == 0.0) return false
        return lat in 4.5..21.5 && lng in 116.0..127.0
    }

    /** Null for a valid pin; otherwise "missing", "swapped" or "out-of-bounds". */
    fun phCoordinateIssue(lat: Double?, lng: Double?): String? {
        if (lat == null || lng == null || !lat.isFinite() || !lng.isFinite()) return "missing"
        if (lat == 0.0 && lng == 0.0) return "missing"
        if (isValidPhCoordinate(lat, lng)) return null
        val swapped = lng in 4.5..21.5 && lat in 116.0..127.0
        return if (swapped) "swapped" else "out-of-bounds"
    }

    fun formatMunicipalityProvince(shop: PublicShopSummaryDto): String =
        listOfNotNull(
            shop.municipality?.trim()?.takeIf { it.isNotEmpty() },
            shop.province?.trim()?.takeIf { it.isNotEmpty() }
        ).joinToString(", ")

    fun fullShopAddress(shop: PublicShopSummaryDto): String =
        joinUnique(shop.address, shop.municipality, shop.province)

    fun fullShopAddress(shop: PublicShopDetailDto): String =
        joinUnique(shop.address, shop.municipality, shop.province)

    private fun joinUnique(vararg parts: String?): String {
        val unique = mutableListOf<String>()
        for (raw in parts) {
            val part = raw?.trim().orEmpty()
            if (part.isEmpty()) continue
            val lower = part.lowercase(Locale.ROOT)
            val duplicates = unique.any { existing ->
                val other = existing.lowercase(Locale.ROOT)
                other == lower || lower.contains(other) || other.contains(lower)
            }
            if (!duplicates) unique += part
        }
        return unique.joinToString(", ")
    }

    fun areaFromAddress(shop: PublicShopSummaryDto): String {
        val first = shop.address.orEmpty().split(',').firstOrNull()?.trim().orEmpty()
        return first.ifEmpty {
            formatMunicipalityProvince(shop).ifEmpty { "Location not set" }
        }
    }

    fun matchesQuery(shop: PublicShopSummaryDto, query: String): Boolean {
        val term = query.trim().lowercase(Locale.ROOT)
        if (term.isEmpty()) return true
        return listOf(shop.name, shop.address, shop.municipality, shop.province)
            .filterNotNull()
            .any { it.lowercase(Locale.ROOT).contains(term) }
    }

    fun distanceLabel(km: Double?): String? {
        if (km == null || !km.isFinite()) return null
        if (km < 1) return "${Math.round(km * 1000)} m away"
        return String.format(Locale.US, "%.1f km away", km)
    }

    fun startingPrice(services: List<com.example.spindletrack_android.data.api.PublicShopServiceDto>?): Double? =
        services.orEmpty()
            .mapNotNull { it.referencePrice }
            .filter { it.isFinite() }
            .minOrNull()

    fun formatRatingAverage(value: Double?): String =
        String.format(Locale.US, "%.1f", value ?: 0.0)

    fun reviewCountLabel(count: Int): String =
        "$count review${if (count == 1) "" else "s"}"

    fun shopInitials(name: String?): String {
        val initials = name.orEmpty().trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(2)
            .map { it.first().uppercaseChar() }
            .joinToString("")
        return initials.ifEmpty { "ST" }
    }

    /** Mirrors the backend's display normalization so client-side matching agrees. */
    fun normalizeMunicipality(value: String?): String? {
        var trimmed = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val lower = trimmed.lowercase(Locale.ROOT)
        trimmed = when {
            lower.startsWith("city of ") -> trimmed.substring("city of ".length).trim()
            lower.startsWith("municipality of ") -> trimmed.substring("municipality of ".length).trim()
            else -> trimmed
        }
        val normalized = trimmed.lowercase(Locale.ROOT)
        if (normalized == "cebu") return "Cebu City"
        if (normalized.endsWith(" city") && normalized != "cebu city") {
            return trimmed.substring(0, trimmed.length - " city".length).trim()
        }
        return trimmed
    }

    fun sameMunicipality(a: String?, b: String?): Boolean {
        val left = normalizeMunicipality(a)?.lowercase(Locale.ROOT) ?: return false
        val right = normalizeMunicipality(b)?.lowercase(Locale.ROOT) ?: return false
        return left == right
    }

    /** Resolves backend-relative image paths (e.g. /api/shops/profile-image/...) against the API host. */
    fun resolveImageUrl(raw: String?, baseUrl: String): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        if (value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true)) {
            return value
        }
        return baseUrl.trimEnd('/') + "/" + value.trimStart('/')
    }

    fun plainCoordinate(value: Double): String =
        java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
}
