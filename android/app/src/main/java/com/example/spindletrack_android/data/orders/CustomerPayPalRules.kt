package com.example.spindletrack_android.data.orders

import com.example.spindletrack_android.data.api.CustomerOrderSummary
import java.net.URI
import java.net.URLDecoder
import java.util.Locale

object CustomerPayPalRules {
    private val closedStages = setOf("CLAIMED", "CANCELLED")

    fun canPay(order: CustomerOrderSummary?): Boolean {
        if (order == null) return false
        val status = order.paymentStatus.orEmpty().trim().uppercase(Locale.ROOT)
            .ifBlank { "UNPAID" }
        if (status == "PAID" || status == "CANCELLED") return false
        val stage = order.stage.orEmpty().trim().uppercase(Locale.ROOT)
        if (stage != "READY") return false
        val method = order.paymentMethod.orEmpty().trim().uppercase(Locale.ROOT)
        val preference = order.paymentMethodPreference.orEmpty().trim().uppercase(Locale.ROOT)
        if (method == "PAYMONGO") return false
        return method == "PAYPAL" || method == "ONLINE" || (method.isBlank() && preference == "ONLINE")
    }

    fun sharedLinkUrl(order: CustomerOrderSummary?): String? {
        if (order == null) return null
        if (order.paymentStatus?.trim()?.uppercase(Locale.ROOT) != "PENDING") return null
        if (order.paymentMethod?.trim()?.uppercase(Locale.ROOT) == "PAYMONGO") return null
        val stage = order.stage.orEmpty().trim().uppercase(Locale.ROOT)
        if (stage in closedStages) return null
        val url = order.paymentLinkUrl?.trim().orEmpty()
        return url.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
    }

    fun payAtClaimWaiting(order: CustomerOrderSummary?): Boolean {
        if (order == null) return false
        if (order.paymentStatus?.trim()?.uppercase(Locale.ROOT) == "PAID") return false
        val preference = order.paymentMethodPreference.orEmpty().trim().uppercase(Locale.ROOT)
        val timing = order.paymentTiming.orEmpty().trim().uppercase(Locale.ROOT)
        val stage = order.stage.orEmpty().trim().uppercase(Locale.ROOT)
        return preference == "ONLINE" && timing == "PAY_AT_CLAIM" && stage != "READY" && stage != "CLAIMED"
    }

    fun shouldSyncPayment(order: CustomerOrderSummary?): Boolean {
        if (order == null) return false
        if (order.paymentStatus?.trim()?.uppercase(Locale.ROOT) != "PENDING") return false
        val method = order.paymentMethod.orEmpty().trim().uppercase(Locale.ROOT)
        if (method.isNotBlank() && method != "PAYPAL" && method != "ONLINE") return false
        return !order.paypalOrderId.isNullOrBlank() || !order.paymentLinkUrl.isNullOrBlank()
    }

    fun isOnlineOrder(order: CustomerOrderSummary?): Boolean {
        if (order == null) return false
        val method = order.paymentMethod.orEmpty().trim().uppercase(Locale.ROOT)
        if (method == "PAYMONGO") return false
        if (method == "PAYPAL" || method == "ONLINE") return true
        return method.isBlank() &&
            order.paymentMethodPreference.orEmpty().trim().uppercase(Locale.ROOT) == "ONLINE"
    }
}

enum class PayPalRedirectKind {
    RETURN,
    CANCEL
}

data class PayPalRedirect(
    val kind: PayPalRedirectKind,
    val orderId: String?,
    val token: String?
)

object PayPalReturnParser {
    fun parse(rawUrl: String?): PayPalRedirect? {
        val raw = rawUrl?.trim().orEmpty()
        if (raw.isBlank()) return null
        val uri = runCatching { URI(raw) }.getOrNull() ?: return null
        val path = uri.path?.trimEnd('/')?.lowercase(Locale.ROOT) ?: return null
        val kind = when {
            path.endsWith("/paypal/return") -> PayPalRedirectKind.RETURN
            path.endsWith("/paypal/cancel") -> PayPalRedirectKind.CANCEL
            else -> return null
        }
        val params = parseQuery(uri.rawQuery)
        return PayPalRedirect(
            kind = kind,
            orderId = params["orderId"],
            token = params["token"]
        )
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        return rawQuery.split('&')
            .mapNotNull { part ->
                val separator = part.indexOf('=')
                if (separator <= 0) return@mapNotNull null
                val key = decode(part.substring(0, separator))
                val value = decode(part.substring(separator + 1))
                key to value
            }
            .toMap()
    }

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
}
