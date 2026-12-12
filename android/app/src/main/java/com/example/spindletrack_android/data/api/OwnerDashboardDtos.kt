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
    val longitude: Double? = null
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
