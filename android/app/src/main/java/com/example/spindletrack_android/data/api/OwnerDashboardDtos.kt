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
    val day: String? = null,
    val period: String? = null,
    val orderCount: Int? = null,
    val orders: Int? = null,
    val income: Double? = null,
    val sales: Double? = null,
    val amount: Double? = null,
    val paidOrderCount: Int? = null
)

/** OwnerOperationsService.MonthlyMetric. */
@Serializable
data class MonthlyMetricDto(
    val month: String? = null,
    val period: String? = null,
    val orderCount: Int? = null,
    val orders: Int? = null,
    val income: Double? = null,
    val sales: Double? = null,
    val amount: Double? = null,
    val paidOrderCount: Int? = null
)

/** OwnerOperationsService.PaymentMethodTotal. */
@Serializable
data class PaymentMethodTotalDto(
    val method: String? = null,
    val count: Int = 0,
    val amount: Double? = null
)

/** OwnerOperationsService.ReportTransaction. */
@Serializable
data class ReportTransactionDto(
    val orderCode: String? = null,
    val customerName: String? = null,
    val serviceName: String? = null,
    val paymentMethod: String? = null,
    val amount: Double? = null,
    val paidAt: String? = null
)

/** OwnerOperationsController GET /api/shops/mine/reports (OwnerOperationsService.OwnerReport). */
@Serializable
data class OwnerReportDto(
    val today: DailyMetricDto? = null,
    val thisMonth: MonthlyMetricDto? = null,
    val busiestDays: List<DailyMetricDto> = emptyList(),
    val daily: List<DailyMetricDto> = emptyList(),
    val monthly: List<MonthlyMetricDto> = emptyList(),
    val from: String? = null,
    val to: String? = null,
    val year: Int? = null,
    val timezone: String? = null,
    val yesterday: DailyMetricDto? = null,
    val rangeIncome: Double? = null,
    val rangePaidOrders: Int = 0,
    val averageOrderValue: Double? = null,
    val paymentMethods: List<PaymentMethodTotalDto> = emptyList(),
    val transactions: List<ReportTransactionDto> = emptyList()
)
