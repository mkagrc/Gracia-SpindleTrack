package com.example.spindletrack_android.data.shops

import com.example.spindletrack_android.data.api.PublicShopAddOnDto
import com.example.spindletrack_android.data.api.PublicShopServiceDto
import com.example.spindletrack_android.data.api.ShopRatingSummaryDto
import com.example.spindletrack_android.data.api.ShopReviewDto
import com.example.spindletrack_android.data.orders.OrderFormatters

data class ShopServiceGroup(
    val category: String,
    val services: List<PublicShopServiceDto>
)

data class RatingBucket(
    val stars: Int,
    val count: Int
)

/** Mirrors frontend/src/shared/utils/shopDetail.js and the review panel rules. */
object ShopCatalog {

    const val OTHER_CATEGORY = "Other"

    fun groupServicesByCategory(services: List<PublicShopServiceDto>?): List<ShopServiceGroup> {
        val groups = mutableListOf<ShopServiceGroup>()
        val byCategory = linkedMapOf<String, MutableList<PublicShopServiceDto>>()
        services.orEmpty().forEach { service ->
            if (service.active == false) return@forEach
            val category = service.category?.trim().orEmpty().ifEmpty { OTHER_CATEGORY }
            byCategory.getOrPut(category) { mutableListOf() } += service
        }
        byCategory.forEach { (category, items) ->
            if (category != OTHER_CATEGORY) groups += ShopServiceGroup(category, items)
        }
        byCategory[OTHER_CATEGORY]?.let { groups += ShopServiceGroup(OTHER_CATEGORY, it) }
        return groups
    }

    fun billingType(service: PublicShopServiceDto): String =
        OrderFormatters.normalizeBillingType(service.billingType, service.unit)

    fun billingUnit(type: String): String = when (type) {
        "PER_LOAD" -> "load"
        "PER_PIECE" -> "piece"
        "FLAT" -> "flat"
        else -> "kg"
    }

    fun serviceUnitLabel(service: PublicShopServiceDto): String {
        val type = billingType(service)
        return if (type == "FLAT") "flat rate" else "per ${billingUnit(type)}"
    }

    fun serviceNote(service: PublicShopServiceDto): String {
        return when {
            billingType(service) == "PER_LOAD" && service.capacityKg != null ->
                OrderFormatters.capacityNote(service.capacityKg).ifBlank { "Available at this shop" }
            billingType(service) == "PER_KG" && service.minimumKg != null ->
                OrderFormatters.minimumNote(service.minimumKg).ifBlank { "Available at this shop" }
            else -> "Available at this shop"
        }
    }

    fun visibleAddOns(addOns: List<PublicShopAddOnDto>?): List<PublicShopAddOnDto> =
        addOns.orEmpty().filter { it.active != false }

    fun addOnUnitSuffix(addOn: PublicShopAddOnDto): String? =
        addOn.unit?.trim()?.takeIf { it.isNotEmpty() }?.let { "per $it" }

    fun ratingDistribution(reviews: List<ShopReviewDto>?): List<RatingBucket> =
        (5 downTo 1).map { star ->
            RatingBucket(star, reviews.orEmpty().count { it.stars == star })
        }

    fun distributionPercent(count: Int, shown: Int): Float =
        if (shown <= 0) 0f else count.toFloat() / shown.toFloat()

    fun ratingCountLabel(summary: ShopRatingSummaryDto?): String {
        val count = summary?.count ?: 0
        return if (count > 0) "$count rating${if (count == 1) "" else "s"}" else "No ratings yet"
    }
}
