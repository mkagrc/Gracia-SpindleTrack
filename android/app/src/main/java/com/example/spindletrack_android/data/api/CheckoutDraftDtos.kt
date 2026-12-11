package com.example.spindletrack_android.data.api

import kotlinx.serialization.Serializable

@Serializable
data class CheckoutDraftAddOn(
    val id: String? = null,
    val name: String? = null,
    val unit: String? = null,
    val unitPrice: Double? = null,
    val quantity: Int = 0,
    val lineTotal: Double? = null
)

@Serializable
data class CheckoutDraftDto(
    val id: String,
    val shopId: String? = null,
    val shopName: String? = null,
    val status: String? = null,
    val expired: Boolean = false,
    val customerName: String? = null,
    val customerEmail: String? = null,
    val serviceId: String? = null,
    val serviceName: String? = null,
    val billingType: String? = null,
    val quantity: Double? = null,
    val unit: String? = null,
    val quantityUnit: String? = null,
    val serviceSubtotal: Double? = null,
    val addOnsSubtotal: Double? = null,
    val addOns: List<CheckoutDraftAddOn> = emptyList(),
    val totalPrice: Double? = null,
    val currency: String? = null,
    val notes: String? = null,
    val expiresAt: String? = null,
    val createdAt: String? = null,
    val createdByName: String? = null,
    val paypalOrderId: String? = null,
    val approvalUrl: String? = null,
    val paidAt: String? = null,
    val orderId: String? = null,
    val orderCode: String? = null
) {
    val effectiveUnit: String? get() = quantityUnit ?: unit
}

@Serializable
data class CheckoutDraftPayPalResponse(
    val draft: CheckoutDraftDto? = null,
    val paypalOrderId: String? = null,
    val approvalUrl: String? = null,
    val paymentLinkId: String? = null,
    val paymentLinkUrl: String? = null
) {
    val effectivePayPalOrderId: String? get() = paypalOrderId ?: paymentLinkId
    val effectiveApprovalUrl: String? get() = approvalUrl ?: paymentLinkUrl
}

@Serializable
data class CheckoutDraftSyncResponse(
    val draftId: String? = null,
    val status: String? = null,
    val paypalStatus: String? = null
)
