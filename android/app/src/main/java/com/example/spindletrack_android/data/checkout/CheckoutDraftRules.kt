package com.example.spindletrack_android.data.checkout

import com.example.spindletrack_android.data.api.CheckoutDraftDto
import com.example.spindletrack_android.data.orders.PayPalRedirect
import com.example.spindletrack_android.data.orders.PayPalRedirectKind
import java.util.Locale

object CheckoutDraftRules {
    const val AWAITING_PAYMENT = "AWAITING_PAYMENT"
    const val PAYMENT_PENDING = "PAYMENT_PENDING"
    const val PAID = "PAID"
    const val COMPLETED = "COMPLETED"
    const val CANCELLED = "CANCELLED"
    const val EXPIRED = "EXPIRED"

    private val visibleStatuses = setOf(AWAITING_PAYMENT, PAYMENT_PENDING, PAID)
    private val payStatuses = setOf(PAID, COMPLETED)
    private val terminalStatuses = setOf(COMPLETED, CANCELLED, EXPIRED)

    fun status(draft: CheckoutDraftDto?): String {
        if (draft == null) return AWAITING_PAYMENT
        val raw = draft.status.orEmpty().trim().uppercase(Locale.ROOT)
        if (raw.isNotEmpty()) return raw
        return if (draft.expired) EXPIRED else AWAITING_PAYMENT
    }

    fun isVisible(draft: CheckoutDraftDto?): Boolean =
        draft != null && status(draft) in visibleStatuses && !draft.expired

    fun isPaid(draft: CheckoutDraftDto?): Boolean =
        draft != null && status(draft) in payStatuses

    fun isTerminal(draft: CheckoutDraftDto?): Boolean =
        draft != null && status(draft) in terminalStatuses

    fun canPay(draft: CheckoutDraftDto?): Boolean =
        draft != null && isVisible(draft) && (status(draft) == AWAITING_PAYMENT || status(draft) == PAYMENT_PENDING)

    fun canSync(draft: CheckoutDraftDto?): Boolean =
        draft != null && (status(draft) == PAYMENT_PENDING || (status(draft) == PAID && finalOrderId(draft) == null))

    fun finalOrderId(draft: CheckoutDraftDto?): String? =
        draft?.orderId?.trim()?.takeIf { it.isNotEmpty() }

    fun awaitingFinalOrder(draft: CheckoutDraftDto?): Boolean =
        draft != null && isPaid(draft) && finalOrderId(draft) == null && status(draft) != CANCELLED

    sealed interface RedirectDecision {
        data object Ignore : RedirectDecision
        data class Rejected(val message: String) : RedirectDecision
        data object Cancelled : RedirectDecision
        data class Capture(val token: String) : RedirectDecision
    }

    fun redirectDecision(
        draftId: String?,
        pendingPayPalOrderId: String?,
        redirect: PayPalRedirect?
    ): RedirectDecision {
        if (redirect == null) return RedirectDecision.Ignore
        val expectedDraftId = draftId?.trim().orEmpty()
        val returnedDraftId = redirect.orderId?.trim().orEmpty()
        if (expectedDraftId.isNotEmpty() && returnedDraftId.isNotEmpty() && returnedDraftId != expectedDraftId) {
            return RedirectDecision.Rejected("This PayPal result belongs to a different checkout.")
        }
        if (redirect.kind == PayPalRedirectKind.CANCEL) return RedirectDecision.Cancelled
        val token = redirect.token?.trim().orEmpty()
        if (token.isEmpty()) {
            return RedirectDecision.Rejected(
                "PayPal did not return a payment reference. Refresh the payment status instead."
            )
        }
        val expectedToken = pendingPayPalOrderId?.trim().orEmpty()
        if (expectedToken.isNotEmpty() && token != expectedToken) {
            return RedirectDecision.Rejected("PayPal returned an unexpected payment reference.")
        }
        return RedirectDecision.Capture(token)
    }
}
