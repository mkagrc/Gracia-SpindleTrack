package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.CustomerOrderSummary
import com.example.spindletrack_android.data.orders.CustomerPayPalRules
import com.example.spindletrack_android.data.orders.OrderStageProgression
import com.example.spindletrack_android.data.orders.PayPalRedirectKind
import com.example.spindletrack_android.data.orders.PayPalReturnParser
import com.example.spindletrack_android.ui.orders.CustomerOrdersUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderPaymentRulesTest {

    private fun order(
        id: String = "order-1",
        stage: String? = "READY",
        paymentStatus: String? = "UNPAID",
        paymentMethod: String? = "PAYPAL",
        preference: String? = "ONLINE",
        timing: String? = "PAY_NOW",
        paypalOrderId: String? = null,
        paymentLinkUrl: String? = null
    ) = CustomerOrderSummary(
        id = id,
        orderCode = "O-000001",
        stage = stage,
        paymentStatus = paymentStatus,
        paymentMethod = paymentMethod,
        paymentMethodPreference = preference,
        paymentTiming = timing,
        paypalOrderId = paypalOrderId,
        paymentLinkUrl = paymentLinkUrl
    )

    @Test
    fun `pay with paypal requires ready stage and unpaid online order`() {
        assertTrue(CustomerPayPalRules.canPay(order()))
        assertTrue(
            CustomerPayPalRules.canPay(
                order(paymentStatus = null, paymentMethod = null, preference = "ONLINE")
            )
        )
        assertFalse(CustomerPayPalRules.canPay(order(stage = "WASHING")))
        assertFalse(CustomerPayPalRules.canPay(order(paymentStatus = "PAID")))
        assertFalse(CustomerPayPalRules.canPay(order(paymentStatus = "CANCELLED")))
        assertFalse(CustomerPayPalRules.canPay(order(paymentMethod = "PAYMONGO")))
        assertFalse(CustomerPayPalRules.canPay(order(paymentMethod = "CASH", preference = "CASH")))
        assertFalse(CustomerPayPalRules.canPay(null))
    }

    @Test
    fun `shared paypal link only applies to pending open orders with http url`() {
        val shared = order(paymentStatus = "PENDING", paymentLinkUrl = " https://www.paypal.com/checkoutnow?token=abc ")
        assertEquals(
            "https://www.paypal.com/checkoutnow?token=abc",
            CustomerPayPalRules.sharedLinkUrl(shared)
        )
        assertNull(CustomerPayPalRules.sharedLinkUrl(shared.copy(paymentStatus = "PAID")))
        assertNull(CustomerPayPalRules.sharedLinkUrl(shared.copy(stage = "CLAIMED")))
        assertNull(CustomerPayPalRules.sharedLinkUrl(shared.copy(paymentMethod = "PAYMONGO")))
        assertNull(CustomerPayPalRules.sharedLinkUrl(shared.copy(paymentLinkUrl = "ftp://paypal.com")))
        assertNull(CustomerPayPalRules.sharedLinkUrl(shared.copy(paymentLinkUrl = null)))
    }

    @Test
    fun `pay at claim waiting hides once ready or paid`() {
        val waiting = order(stage = "WASHING", paymentStatus = "UNPAID", timing = "PAY_AT_CLAIM")
        assertTrue(CustomerPayPalRules.payAtClaimWaiting(waiting))
        assertFalse(CustomerPayPalRules.payAtClaimWaiting(waiting.copy(stage = "READY")))
        assertFalse(CustomerPayPalRules.payAtClaimWaiting(waiting.copy(stage = "CLAIMED")))
        assertFalse(CustomerPayPalRules.payAtClaimWaiting(waiting.copy(paymentStatus = "PAID")))
        assertFalse(CustomerPayPalRules.payAtClaimWaiting(waiting.copy(paymentTiming = "PAY_NOW")))
    }

    @Test
    fun `payment sync only applies to pending paypal orders with a reference`() {
        assertTrue(
            CustomerPayPalRules.shouldSyncPayment(
                order(paymentStatus = "PENDING", paypalOrderId = "PAYPAL-1")
            )
        )
        assertTrue(
            CustomerPayPalRules.shouldSyncPayment(
                order(paymentStatus = "PENDING", paypalOrderId = null, paymentLinkUrl = "https://paypal.com/x")
            )
        )
        assertFalse(CustomerPayPalRules.shouldSyncPayment(order()))
        assertFalse(
            CustomerPayPalRules.shouldSyncPayment(
                order(paymentStatus = "PENDING", paymentMethod = "PAYMONGO", paypalOrderId = "x")
            )
        )
        assertFalse(
            CustomerPayPalRules.shouldSyncPayment(
                order(paymentStatus = "PENDING", paymentMethod = "CASH", paypalOrderId = "x")
            )
        )
        assertFalse(
            CustomerPayPalRules.shouldSyncPayment(
                order(paymentStatus = "PAID", paypalOrderId = "x")
            )
        )
    }

    @Test
    fun `paypal return parser handles return cancel and unrelated urls`() {
        val returned = PayPalReturnParser.parse(
            "https://spindletrack.app/paypal/return?orderId=order-1&token=PAYPAL%2D1"
        )
        assertEquals(PayPalRedirectKind.RETURN, returned?.kind)
        assertEquals("order-1", returned?.orderId)
        assertEquals("PAYPAL-1", returned?.token)

        val cancelled = PayPalReturnParser.parse(
            "https://spindletrack.app/paypal/cancel/?orderId=order-1"
        )
        assertEquals(PayPalRedirectKind.CANCEL, cancelled?.kind)
        assertEquals("order-1", cancelled?.orderId)

        assertNull(PayPalReturnParser.parse("https://spindletrack.app/customer/orders/order-1"))
        assertNull(PayPalReturnParser.parse("not a url"))
        assertNull(PayPalReturnParser.parse(null))
    }

    @Test
    fun `stage override only keeps live stages ahead of rest state`() {
        assertEquals("READY", OrderStageProgression.retainOverride("WASHING", "READY"))
        assertNull(OrderStageProgression.retainOverride("READY", "WASHING"))
        assertNull(OrderStageProgression.retainOverride("READY", "READY"))
        assertNull(OrderStageProgression.retainOverride("CANCELLED", "READY"))
        assertEquals("READY", OrderStageProgression.retainOverride(null, "READY"))
        assertNull(OrderStageProgression.retainOverride("READY", null))
    }

    @Test
    fun `order list overlays live stages without mutating fetched orders`() {
        val washing = order(id = "a", stage = "WASHING")
        val ready = order(id = "b", stage = "READY")
        val state = CustomerOrdersUiState(
            orders = listOf(washing, ready),
            liveStages = mapOf("a" to "READY")
        )

        val effective = state.effectiveOrders
        assertEquals("READY", effective[0].stage)
        assertEquals("READY", effective[1].stage)
        assertEquals("WASHING", state.orders[0].stage)
    }
}
