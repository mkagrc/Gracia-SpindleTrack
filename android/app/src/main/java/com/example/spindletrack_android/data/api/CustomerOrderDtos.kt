package com.example.spindletrack_android.data.api

import kotlinx.serialization.Serializable

@Serializable
data class CustomerOrderSummary(
    val id: String,
    val orderCode: String = "",
    val shopName: String? = null,
    val serviceName: String? = null,
    val kilos: Double? = null,
    val quantity: Double? = null,
    val totalPrice: Double? = null,
    val stage: String? = null,
    val paymentStatus: String? = null,
    val paymentMethod: String? = null,
    val paidAt: String? = null,
    val createdAt: String? = null,
    val unit: String? = null,
    val quantityUnit: String? = null,
    val billingType: String? = null,
    val actualWeightKg: Double? = null,
    val paymentMethodPreference: String? = null,
    val paymentTiming: String? = null,
    val paypalOrderId: String? = null,
    val paymentLinkId: String? = null,
    val paymentLinkUrl: String? = null,
    val shopImageUrl: String? = null,
    val notes: String? = null
) {
    val effectiveQuantity: Double? get() = quantity ?: kilos
    val effectiveUnit: String? get() = quantityUnit ?: unit
}

@Serializable
data class PayPalOrderRequest(
    val clientRequestId: String
)

@Serializable
data class PayPalOrderResponse(
    val order: CustomerOrderSummary? = null,
    val paypalOrderId: String? = null,
    val approvalUrl: String? = null,
    val paymentLinkId: String? = null,
    val paymentLinkUrl: String? = null
) {
    val effectivePayPalOrderId: String? get() = paypalOrderId ?: paymentLinkId
    val effectiveApprovalUrl: String? get() = approvalUrl ?: paymentLinkUrl
}

@Serializable
data class PayPalCaptureRequest(
    val paypalOrderId: String
)

@Serializable
data class PayPalCaptureResponse(
    val id: String? = null,
    val paymentStatus: String? = null,
    val paymentMethod: String? = null,
    val paidAt: String? = null
)

@Serializable
data class OrderRatingDto(
    val stars: Int? = null,
    val comment: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

@Serializable
data class OrderRatingRequest(
    val stars: Int,
    val comment: String? = null
)

@Serializable
data class PaymentSyncResponse(
    val orderId: String? = null,
    val paymentStatus: String? = null,
    val paypalStatus: String? = null
)

@Serializable
data class CustomerOrdersPageResponse(
    val content: List<CustomerOrderSummary> = emptyList(),
    val number: Int = 0,
    val size: Int = 20,
    val totalElements: Long = 0L,
    val totalPages: Int = 0
)

@Serializable
data class CustomerStageEvent(
    val stage: String? = null,
    val changedAt: String? = null
)

@Serializable
data class CustomerPaymentEvent(
    val status: String? = null,
    val method: String? = null,
    val occurredAt: String? = null
)

@Serializable
data class ServiceSnapshot(
    val id: String? = null,
    val name: String? = null,
    val category: String? = null,
    val billingType: String? = null,
    val unitPrice: Double? = null,
    val capacityKg: Double? = null,
    val minimumKg: Double? = null,
    val notes: String? = null
)

@Serializable
data class OrderAddOnLine(
    val id: String? = null,
    val name: String? = null,
    val unit: String? = null,
    val unitPrice: Double? = null,
    val quantity: Int = 0,
    val lineTotal: Double? = null
)

@Serializable
data class OrderInvoice(
    val shopName: String? = null,
    val shopContactNumber: String? = null,
    val orderCode: String? = null,
    val createdAt: String? = null,
    val customerName: String? = null,
    val service: ServiceSnapshot? = null,
    val quantity: Double? = null,
    val quantityUnit: String? = null,
    val actualWeightKg: Double? = null,
    val billedWeightKg: Double? = null,
    val addOns: List<OrderAddOnLine> = emptyList(),
    val serviceSubtotal: Double? = null,
    val addOnsSubtotal: Double? = null,
    val total: Double? = null,
    val paymentMethod: String? = null,
    val paymentTiming: String? = null,
    val paymentStatus: String? = null,
    val paidAt: String? = null
)

@Serializable
data class CustomerOrderDetailResponse(
    val order: CustomerOrderSummary? = null,
    val history: List<CustomerStageEvent> = emptyList(),
    val paymentHistory: List<CustomerPaymentEvent> = emptyList(),
    val invoice: OrderInvoice? = null
)

@Serializable
data class PublicOrderLookupResponse(
    val orderCode: String? = null,
    val maskedMobile: String? = null,
    val currentStage: String? = null,
    val paymentStatus: String? = null,
    val stageHistory: List<CustomerStageEvent> = emptyList(),
    val quantity: Double? = null,
    val unit: String? = null,
    val quantityUnit: String? = null,
    val billingType: String? = null,
    val paymentMethodPreference: String? = null,
    val paymentTiming: String? = null
) {
    val effectiveUnit: String? get() = quantityUnit ?: unit
}
