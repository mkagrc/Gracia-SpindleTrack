package com.example.spindletrack_android.data.api

import kotlinx.serialization.Serializable

/** Matches com.spindletrack.welcome.service.PublicShopDirectoryService.PublicShopSummary. */
@Serializable
data class PublicShopSummaryDto(
    val shopId: String? = null,
    val name: String? = null,
    val address: String? = null,
    val contactNumber: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val municipality: String? = null,
    val province: String? = null,
    val distanceKm: Double? = null,
    val profileImageUrl: String? = null,
    val ratingAverage: Double? = null,
    val ratingCount: Int = 0
)

@Serializable
data class PublicShopServiceDto(
    val name: String? = null,
    val unit: String? = null,
    val referencePrice: Double? = null,
    val category: String? = null,
    val billingType: String? = null,
    val capacityKg: Double? = null,
    val minimumKg: Double? = null,
    val notes: String? = null,
    val active: Boolean? = null
)

@Serializable
data class PublicShopAddOnDto(
    val name: String? = null,
    val category: String? = null,
    val unit: String? = null,
    val price: Double? = null,
    val active: Boolean? = null
)

@Serializable
data class PublicShopOpenHoursDto(
    val day: Int = -1,
    val closed: Boolean = false,
    val open: String? = null,
    val close: String? = null
)

/** Matches PublicShopDirectoryService.PublicShopDetail. */
@Serializable
data class PublicShopDetailDto(
    val shopId: String? = null,
    val name: String? = null,
    val address: String? = null,
    val contactNumber: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val municipality: String? = null,
    val province: String? = null,
    val services: List<PublicShopServiceDto> = emptyList(),
    val addOns: List<PublicShopAddOnDto> = emptyList(),
    val profileImageUrl: String? = null,
    val openHours: List<PublicShopOpenHoursDto> = emptyList(),
    val ratingAverage: Double? = null,
    val ratingCount: Int = 0
)

@Serializable
data class MunicipalityGroupDto(
    val municipality: String? = null,
    val shops: List<PublicShopSummaryDto> = emptyList()
)

/** Matches PublicShopDirectoryService.NearbyResult. */
@Serializable
data class NearbyResultDto(
    val customerMunicipality: String? = null,
    val ownMunicipalityShops: List<PublicShopSummaryDto> = emptyList(),
    val hasOwnMunicipalityShops: Boolean = false,
    val nearbyGroups: List<MunicipalityGroupDto> = emptyList()
) {
    val allShops: List<PublicShopSummaryDto>
        get() = ownMunicipalityShops + nearbyGroups.flatMap { it.shops }
}

@Serializable
data class ReverseGeocodeDto(
    val municipality: String? = null,
    val province: String? = null
)

@Serializable
data class ForwardGeocodeDto(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val displayName: String? = null
)

@Serializable
data class ShopReviewDto(
    val customerName: String? = null,
    val stars: Int = 0,
    val comment: String? = null,
    val createdAt: String? = null
)

/** Matches com.spindletrack.common.service.ShopRatingService.ShopRatingSummary. */
@Serializable
data class ShopRatingSummaryDto(
    val average: Double? = null,
    val count: Int = 0,
    val reviews: List<ShopReviewDto> = emptyList()
)
