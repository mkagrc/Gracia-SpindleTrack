package com.example.spindletrack_android.data.api

import kotlinx.serialization.Serializable

/** ShopServiceCatalog.ShopService. */
@Serializable
data class ShopServiceDto(
    val id: String = "",
    val name: String = "",
    val pricePerUnit: Double? = null,
    val unit: String? = null,
    val active: Boolean = false,
    val createdAt: String? = null,
    val category: String? = null,
    val billingType: String? = null,
    val capacityKg: Double? = null,
    val minimumKg: Double? = null,
    val notes: String? = null
)

/** ShopAddOnCatalog.AddOn. */
@Serializable
data class ShopAddOnDto(
    val id: String = "",
    val itemName: String = "",
    val category: String? = null,
    val unit: String = "",
    val addOnPrice: Double? = null,
    val stockOnHand: Int? = null,
    val stockDeductionPerUnit: Int? = null,
    val trackStock: Boolean = false,
    val active: Boolean = false,
    val notes: String? = null,
    val createdAt: String? = null
)

/** ShopServiceCatalog.ServiceRequest. */
@Serializable
data class ShopServiceRequest(
    val name: String,
    val category: String,
    val billingType: String,
    val pricePerUnit: Double,
    val capacityKg: Double? = null,
    val minimumKg: Double? = null,
    val notes: String,
    val active: Boolean
)

/** ShopAddOnCatalog.AddOnRequest. */
@Serializable
data class ShopAddOnRequest(
    val itemName: String,
    val category: String,
    val unit: String,
    val addOnPrice: Double,
    val stockOnHand: Int? = null,
    val stockDeductionPerUnit: Int,
    val trackStock: Boolean,
    val active: Boolean,
    val notes: String
)

/** ShopOrderService.OrderSummary. */
@Serializable
data class StaffOrderSummaryDto(
    val id: String = "",
    val shopId: String? = null,
    val orderCode: String = "",
    val customerName: String = "",
    val mobile: String = "",
    val customerUserId: String? = null,
    val serviceId: String? = null,
    val serviceName: String? = null,
    val kilos: Double? = null,
    val quantity: Double? = null,
    val totalPrice: Double? = null,
    val notes: String? = null,
    val stage: String? = null,
    val createdAt: String? = null,
    val createdBy: String? = null,
    val paymentStatus: String? = null,
    val paymentMethod: String? = null,
    val paidAt: String? = null,
    val paidByUid: String? = null,
    val paidByName: String? = null,
    val paymentLinkId: String? = null,
    val paymentLinkUrl: String? = null,
    val paymentAmountCentavos: Long? = null,
    val paymentOrderIdReference: String? = null,
    val unit: String? = null,
    val quantityUnit: String? = null,
    val paymentMethodPreference: String? = null,
    val paymentTiming: String? = null,
    val billingType: String? = null,
    val actualWeightKg: Double? = null
) {
    val effectiveQuantity: Double? get() = quantity ?: kilos
    val effectiveUnit: String? get() = quantityUnit ?: unit
}

@Serializable
data class StaffStageHistoryDto(
    val id: String = "",
    val stage: String? = null,
    val changedBy: String? = null,
    val changedByName: String? = null,
    val changedAt: String? = null
)

@Serializable
data class StaffPriceLogDto(
    val id: String = "",
    val previousPrice: Double? = null,
    val newPrice: Double? = null,
    val changedByUid: String? = null,
    val changedByName: String? = null,
    val changedAt: String? = null
)

@Serializable
data class StaffAuditChangeDto(
    val field: String? = null,
    val previousValue: String? = null,
    val newValue: String? = null
)

@Serializable
data class StaffAuditEntryDto(
    val id: String = "",
    val action: String? = null,
    val changedByUid: String? = null,
    val changedByName: String? = null,
    val changedAt: String? = null,
    val reason: String? = null,
    val changes: List<StaffAuditChangeDto> = emptyList()
)

@Serializable
data class StaffOrderDetailResponse(
    val order: StaffOrderSummaryDto? = null,
    val history: List<StaffStageHistoryDto> = emptyList(),
    val priceLog: List<StaffPriceLogDto> = emptyList(),
    val audit: List<StaffAuditEntryDto> = emptyList(),
    val invoice: OrderInvoice? = null
)

@Serializable
data class StaffOrdersPageResponse(
    val content: List<StaffOrderSummaryDto> = emptyList(),
    val number: Int = 0,
    val size: Int = 20,
    val totalElements: Long = 0L,
    val totalPages: Int = 0
)

@Serializable
data class ReadyOrderDto(
    val id: String = "",
    val orderCode: String = "",
    val customerName: String? = null,
    val kilos: Double? = null,
    val quantity: Double? = null,
    val totalPrice: Double? = null,
    val paymentStatus: String? = null,
    val readyAt: String? = null,
    val overdue: Boolean = false,
    val unit: String? = null,
    val quantityUnit: String? = null,
    val billingType: String? = null,
    val actualWeightKg: Double? = null
) {
    val effectiveQuantity: Double? get() = quantity ?: kilos
    val effectiveUnit: String? get() = quantityUnit ?: unit
}

@Serializable
data class ClaimedOrderDto(
    val id: String = "",
    val orderCode: String = "",
    val customerName: String? = null,
    val kilos: Double? = null,
    val quantity: Double? = null,
    val totalPrice: Double? = null,
    val paymentStatus: String? = null,
    val claimedAt: String? = null,
    val unit: String? = null,
    val quantityUnit: String? = null,
    val billingType: String? = null,
    val actualWeightKg: Double? = null
) {
    val effectiveQuantity: Double? get() = quantity ?: kilos
    val effectiveUnit: String? get() = quantityUnit ?: unit
}

@Serializable
data class ReadyOrdersResponse(
    val unclaimed: List<ReadyOrderDto> = emptyList(),
    val claimed: List<ClaimedOrderDto> = emptyList()
)

@Serializable
data class AdvanceStageRequest(
    val expectedStage: String,
    val clientRequestId: String
)

@Serializable
data class UpdateShopOrderAddOnRequest(
    val addOnId: String,
    val quantity: Int
)

@Serializable
data class UpdateShopOrderRequest(
    val customerName: String,
    val mobile: String,
    val serviceId: String,
    val quantity: Double,
    val actualWeightKg: Double? = null,
    val addOns: List<UpdateShopOrderAddOnRequest> = emptyList(),
    val notes: String = ""
)

@Serializable
data class DeleteShopOrderRequest(
    val reason: String? = null
)

@Serializable
data class CustomerMatchResponse(
    val name: String = ""
)

@Serializable
data class CreateShopOrderAddOnRequest(
    val addOnId: String,
    val quantity: Int
)

@Serializable
data class CreateShopOrderRequest(
    val customerName: String,
    val mobile: String,
    val serviceId: String,
    val quantity: Double,
    val actualWeightKg: Double? = null,
    val addOns: List<CreateShopOrderAddOnRequest> = emptyList(),
    val notes: String = "",
    val customerEmail: String? = null,
    val paymentMethodPreference: String,
    val paymentTiming: String,
    val clientRequestId: String
)
