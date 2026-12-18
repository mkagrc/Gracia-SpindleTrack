package com.example.spindletrack_android.data.api

import kotlinx.serialization.Serializable

/** ShopRegistrationController GET /api/shops/mine/registration (ShopRegistrationStatusResponse). */
@Serializable
data class ShopRegistrationStatusDto(
    val shopId: String? = null,
    val shopName: String? = null,
    val address: String? = null,
    val contactNumber: String? = null,
    val municipality: String? = null,
    val province: String? = null,
    val status: String? = null,
    val rejectionReason: String? = null,
    val registeredAt: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val documents: List<ShopDocumentDto> = emptyList(),
    val businessType: String? = null,
    val description: String? = null,
    val businessEmail: String? = null,
    val ownerFullName: String? = null,
    val termsAcceptedAt: String? = null,
    val termsVersion: String? = null
)

/** ShopDocumentController/ShopRegistrationController document metadata. */
@Serializable
data class ShopDocumentDto(
    val id: String = "",
    val documentType: String? = null,
    val originalFilename: String? = null,
    val contentType: String? = null,
    val sizeBytes: Long = 0L,
    val uploadedAt: String? = null
)

/** ShopRegistrationController register/resubmit response (ShopRegistrationResponse). */
@Serializable
data class ShopRegistrationResultDto(
    val shopId: String? = null,
    val shopName: String? = null,
    val status: String? = null,
    val message: String? = null
)

/** ShopRegistrationController GET /api/shops/mine/registration/history (ShopHistoryEntry). */
@Serializable
data class ShopHistoryEntryDto(
    val id: String? = null,
    val action: String? = null,
    val reason: String? = null,
    val actedBy: String? = null,
    val actedAt: String? = null
)

/** Multipart JSON part "shop" for POST /api/shops/register (ShopRegistrationRequest). */
@Serializable
data class ShopRegistrationRequestDto(
    val shopName: String,
    val address: String,
    val contactNumber: String,
    val municipality: String,
    val province: String,
    val businessType: String,
    val description: String?,
    val businessEmail: String,
    val latitude: Double,
    val longitude: Double,
    val ownerFullName: String,
    val acceptedTerms: Boolean,
    val termsVersion: String
)

/** OwnerShopService.OpenHoursEntry. day: 0 = Monday … 6 = Sunday. */
@Serializable
data class OpenHoursEntryDto(
    val day: Int? = null,
    val closed: Boolean? = null,
    val open: String? = null,
    val close: String? = null
)

/** OwnerShopController GET /api/shops/mine (OwnerShopService.ShopProfile). */
@Serializable
data class ShopProfileDto(
    val id: String? = null,
    val name: String? = null,
    val address: String? = null,
    val contactNumber: String? = null,
    val status: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val municipality: String? = null,
    val province: String? = null,
    val profileImageUrl: String? = null,
    val openHours: List<OpenHoursEntryDto>? = null
)

/** OwnerShopController PUT /api/shops/mine (OwnerShopService.UpdateRequest). */
@Serializable
data class ShopProfileUpdateRequest(
    val name: String,
    val address: String,
    val contactNumber: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val municipality: String? = null,
    val province: String? = null,
    val openHours: List<OpenHoursEntryDto>? = null
)

/** OwnerShopController GET /api/shops/mine/geocode (NominatimReverseGeocoder.ForwardResult). */
@Serializable
data class ShopGeocodeDto(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val displayName: String? = null
)

/** StaffManagementService.StaffMember. */
@Serializable
data class StaffMemberDto(
    val id: String = "",
    val firebaseUid: String? = null,
    val name: String? = null,
    val email: String? = null,
    val active: Boolean = false,
    val online: Boolean = false,
    val lastSeen: Long? = null
)

/** UserPresenceService.StaffPresence. */
@Serializable
data class StaffPresenceDto(
    val name: String? = null,
    val online: Boolean = false,
    val lastSeen: Long? = null
)

/** OwnerOperationsService.DailyMetric. */
@Serializable
data class DailyMetricDto(
    val date: String? = null,
    val orderCount: Int = 0,
    val income: Double? = null,
    val paidOrderCount: Int = 0
)

/** OwnerOperationsService.MonthlyMetric. */
@Serializable
data class MonthlyMetricDto(
    val month: String? = null,
    val orderCount: Int = 0,
    val income: Double? = null,
    val paidOrderCount: Int = 0
)

/** OwnerOperationsController GET /api/shops/mine/reports (OwnerOperationsService.OwnerReport). */
@Serializable
data class OwnerReportDto(
    val today: DailyMetricDto? = null,
    val thisMonth: MonthlyMetricDto? = null,
    val yesterday: DailyMetricDto? = null,
    val daily: List<DailyMetricDto> = emptyList()
)
