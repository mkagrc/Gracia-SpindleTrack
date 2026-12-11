package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.CheckoutDraftDto
import com.example.spindletrack_android.data.api.CheckoutDraftPayPalResponse
import com.example.spindletrack_android.data.checkout.CheckoutDraftRules
import com.example.spindletrack_android.data.orders.PayPalReturnParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckoutDraftRulesTest {

    private fun draft(status: String?, expired: Boolean = false, orderId: String? = null) =
        CheckoutDraftDto(id = "draft-1", status = status, expired = expired, orderId = orderId)

    @Test
    fun statusDefaultsToAwaitingPaymentAndIsCaseInsensitive() {
        assertEquals(CheckoutDraftRules.AWAITING_PAYMENT, CheckoutDraftRules.status(draft(null)))
        assertEquals(CheckoutDraftRules.AWAITING_PAYMENT, CheckoutDraftRules.status(draft("  ")))
        assertEquals(CheckoutDraftRules.PAYMENT_PENDING, CheckoutDraftRules.status(draft(" payment_pending ")))
        assertEquals(CheckoutDraftRules.EXPIRED, CheckoutDraftRules.status(draft(null, expired = true)))
        assertEquals(CheckoutDraftRules.AWAITING_PAYMENT, CheckoutDraftRules.status(null))
    }

    @Test
    fun onlyAwaitingPendingAndPaidDraftsAreVisible() {
        assertTrue(CheckoutDraftRules.isVisible(draft("AWAITING_PAYMENT")))
        assertTrue(CheckoutDraftRules.isVisible(draft("PAYMENT_PENDING")))
        assertTrue(CheckoutDraftRules.isVisible(draft("PAID")))
        assertFalse(CheckoutDraftRules.isVisible(draft("PAID", expired = true)))
        assertFalse(CheckoutDraftRules.isVisible(draft("COMPLETED")))
        assertFalse(CheckoutDraftRules.isVisible(draft("CANCELLED")))
        assertFalse(CheckoutDraftRules.isVisible(draft("EXPIRED")))
        assertFalse(CheckoutDraftRules.isVisible(null))
    }

    @Test
    fun payAndSyncActionsFollowTheDraftStatus() {
        assertTrue(CheckoutDraftRules.canPay(draft("AWAITING_PAYMENT")))
        assertTrue(CheckoutDraftRules.canPay(draft("PAYMENT_PENDING")))
        assertFalse(CheckoutDraftRules.canPay(draft("PAID")))
        assertFalse(CheckoutDraftRules.canPay(draft("EXPIRED")))

        assertTrue(CheckoutDraftRules.canSync(draft("PAYMENT_PENDING")))
        assertTrue(CheckoutDraftRules.canSync(draft("PAID")))
        assertFalse(CheckoutDraftRules.canSync(draft("AWAITING_PAYMENT")))
    }

    @Test
    fun paidDraftWaitsForTheFinalOrderId() {
        val awaitingOrder = draft("PAID")
        assertTrue(CheckoutDraftRules.isPaid(awaitingOrder))
        assertNull(CheckoutDraftRules.finalOrderId(awaitingOrder))
        assertTrue(CheckoutDraftRules.awaitingFinalOrder(awaitingOrder))

        val finalized = draft("COMPLETED", orderId = "order-9")
        assertTrue(CheckoutDraftRules.isPaid(finalized))
        assertEquals("order-9", CheckoutDraftRules.finalOrderId(finalized))
        assertFalse(CheckoutDraftRules.awaitingFinalOrder(finalized))
    }

    @Test
    fun matchingPayPalReturnProducesCaptureWithToken() {
        val redirect = PayPalReturnParser.parse(
            "https://api.example.com/paypal/return?orderId=draft-1&token=PAYPAL-TOKEN"
        )
        assertEquals(
            CheckoutDraftRules.RedirectDecision.Capture("PAYPAL-TOKEN"),
            CheckoutDraftRules.redirectDecision("draft-1", "PAYPAL-TOKEN", redirect)
        )
    }

    @Test
    fun mismatchedDraftReferenceIsRejected() {
        val redirect = PayPalReturnParser.parse(
            "https://api.example.com/paypal/return?orderId=draft-2&token=PAYPAL-TOKEN"
        )
        val decision = CheckoutDraftRules.redirectDecision("draft-1", null, redirect)
        assertTrue(decision is CheckoutDraftRules.RedirectDecision.Rejected)
        assertTrue((decision as CheckoutDraftRules.RedirectDecision.Rejected).message.contains("different checkout"))
    }

    @Test
    fun missingOrMismatchedTokenIsRejected() {
        val missingToken = PayPalReturnParser.parse(
            "https://api.example.com/paypal/return?orderId=draft-1"
        )
        val missingDecision = CheckoutDraftRules.redirectDecision("draft-1", null, missingToken)
        assertTrue(missingDecision is CheckoutDraftRules.RedirectDecision.Rejected)
        assertTrue(
            (missingDecision as CheckoutDraftRules.RedirectDecision.Rejected)
                .message.contains("payment reference")
        )

        val mismatchedToken = PayPalReturnParser.parse(
            "https://api.example.com/paypal/return?orderId=draft-1&token=OTHER"
        )
        val mismatchedDecision = CheckoutDraftRules.redirectDecision("draft-1", "EXPECTED", mismatchedToken)
        assertTrue(mismatchedDecision is CheckoutDraftRules.RedirectDecision.Rejected)
        assertTrue(
            (mismatchedDecision as CheckoutDraftRules.RedirectDecision.Rejected)
                .message.contains("unexpected payment reference")
        )
    }

    @Test
    fun cancelRedirectIsAcceptedWithoutAToken() {
        val redirect = PayPalReturnParser.parse(
            "https://api.example.com/paypal/cancel?orderId=draft-1&token=PAYPAL-TOKEN"
        )
        assertEquals(
            CheckoutDraftRules.RedirectDecision.Cancelled,
            CheckoutDraftRules.redirectDecision("draft-1", "PAYPAL-TOKEN", redirect)
        )
    }

    @Test
    fun nonPayPalUrlsAreIgnored() {
        assertNull(PayPalReturnParser.parse("https://www.paypal.com/checkoutnow?token=abc"))
        assertEquals(
            CheckoutDraftRules.RedirectDecision.Ignore,
            CheckoutDraftRules.redirectDecision("draft-1", null, null)
        )
    }

    @Test
    fun draftDtoExposesEffectiveUnitAndPayPalLinks() {
        val parsed = CheckoutDraftDto(id = "draft-1", unit = "kg", quantityUnit = "load")
        assertEquals("load", parsed.effectiveUnit)
        assertEquals("kg", CheckoutDraftDto(id = "draft-2", unit = "kg").effectiveUnit)

        val response = CheckoutDraftPayPalResponse(
            paymentLinkId = "PAYPAL-1",
            paymentLinkUrl = "https://paypal.example/approve"
        )
        assertEquals("PAYPAL-1", response.effectivePayPalOrderId)
        assertEquals("https://paypal.example/approve", response.effectiveApprovalUrl)
    }
}
