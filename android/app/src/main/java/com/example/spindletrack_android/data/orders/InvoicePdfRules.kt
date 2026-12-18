package com.example.spindletrack_android.data.orders

import com.example.spindletrack_android.data.api.OrderInvoice
import com.example.spindletrack_android.data.api.WebsiteApiErrorMapper
import retrofit2.HttpException
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

class InvoiceActionException(message: String) : Exception(message)

data class InvoicePdfLine(
    val description: List<String>,
    val qty: String,
    val unitPrice: String,
    val amount: String
)

data class InvoicePdfContent(
    val shopName: String,
    val orderCode: String,
    val shopContactNumber: String?,
    val created: String,
    val customerName: String,
    val lines: List<InvoicePdfLine>,
    val serviceSubtotal: String,
    val addOnsSubtotal: String,
    val total: String,
    val paymentMethod: String,
    val paymentStatus: String,
    val timePaid: String,
    val fileName: String
)

object InvoicePdfRules {
    const val WRAP_WIDTH = 46
    const val EM_DASH = "\u2014"
    private const val DEFAULT_PAYMENT_STATUS = "UNPAID"

    private val billingTypes = setOf("PER_KG", "PER_LOAD", "PER_PIECE", "FLAT")
    private val nonAscii = Regex("[^\\u0020-\\u007E]")
    private val invalidFileNameChars = Regex("[^A-Za-z0-9-]+")
    private val whitespace = Regex("\\s+")

    fun isEligible(paymentStatus: String?, invoice: OrderInvoice?): Boolean {
        if (invoice == null) return false
        return paymentStatus?.trim()?.uppercase(Locale.ROOT) == "PAID"
    }

    fun ascii(value: String?): String {
        return (value ?: "")
            .replace("\u20B1", "PHP ")
            .replace("\u2013", "-")
            .replace("\u2014", "-")
            .replace("\u2018", "'")
            .replace("\u2019", "'")
            .replace("\u201C", "\"")
            .replace("\u201D", "\"")
            .replace("\u2026", "...")
            .replace(nonAscii, "")
    }

    fun money(value: Double?): String {
        val number = value ?: 0.0
        if (!number.isFinite()) return "-"
        val format = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US)).apply {
            roundingMode = RoundingMode.HALF_UP
        }
        return "PHP ${format.format(number)}"
    }

    fun normalizeBillingType(billingType: String?): String {
        val configured = (billingType?.takeIf { it.isNotEmpty() } ?: "kg")
            .trim()
            .lowercase(Locale.ROOT)
        val value = when (configured) {
            "kg" -> "PER_KG"
            "load" -> "PER_LOAD"
            "piece" -> "PER_PIECE"
            "flat" -> "FLAT"
            else -> configured.uppercase(Locale.ROOT)
        }
        return if (value in billingTypes) value else "PER_KG"
    }

    fun billingTypeBadgeLabel(type: String): String {
        return when (type) {
            "PER_LOAD" -> "Per load"
            "PER_PIECE" -> "Per piece"
            "FLAT" -> "Flat rate"
            else -> "Per kg"
        }
    }

    fun capacityLabel(capacityKg: Double?): String {
        val value = OrderFormatters.formatKgValue(capacityKg)
        return if (value.isNotEmpty()) "~$value kg / load" else EM_DASH
    }

    fun minimumLabel(minimumKg: Double?): String {
        val value = OrderFormatters.formatKgValue(minimumKg)
        return if (value.isNotEmpty()) "Min. $value kg" else EM_DASH
    }

    fun formatActualWeight(actualWeightKg: Double?): String {
        if (actualWeightKg == null || !actualWeightKg.isFinite() || actualWeightKg <= 0.0) return ""
        return "Actual weight: ${plainDecimal(actualWeightKg)} kg"
    }

    fun formatLineQuantity(type: String, rawQuantity: Double?, rawUnit: String?): String {
        if (type == "FLAT") return "Flat rate"
        if (rawQuantity == null || !rawQuantity.isFinite() || rawQuantity <= 0.0) return "N/A"
        val unit = rawUnit?.takeIf { it.isNotEmpty() } ?: "kg"
        return when (type) {
            "PER_LOAD" -> {
                val qty = if (rawQuantity % 1.0 == 0.0) rawQuantity.toLong().toString() else plainDecimal(rawQuantity)
                "$qty ${if (rawQuantity == 1.0) "load" else "loads"}"
            }
            "PER_PIECE" -> {
                val qty = if (rawQuantity % 1.0 == 0.0) rawQuantity.toLong().toString() else plainDecimal(rawQuantity)
                "$qty ${if (rawQuantity == 1.0) "piece" else "pieces"}"
            }
            else -> "${plainDecimal(rawQuantity)} $unit"
        }
    }

    fun wrap(value: String?, maxChars: Int = WRAP_WIDTH): List<String> {
        val words = ascii(value).split(whitespace).filter { it.isNotEmpty() }
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val next = if (current.isNotEmpty()) "$current $word" else word
            if (next.length > maxChars && current.isNotEmpty()) {
                lines += current
                current = word
            } else {
                current = next
            }
        }
        if (current.isNotEmpty()) lines += current
        return lines.ifEmpty { listOf("") }
    }

    fun fileName(orderCode: String?): String {
        val raw = ascii(orderCode?.takeIf { it.isNotEmpty() } ?: "order")
        val sanitized = raw.replace(invalidFileNameChars, "")
        return "Invoice-${sanitized.ifEmpty { "order" }}.pdf"
    }

    fun buildContent(invoice: OrderInvoice): InvoicePdfContent {
        val service = invoice.service
        val type = normalizeBillingType(service?.billingType)
        val minimumNote = OrderFormatters.billedWeightNote(invoice)
        val billedQuantity = if (minimumNote.isNotEmpty() && invoice.billedWeightKg != null) {
            invoice.billedWeightKg
        } else {
            invoice.quantity
        }
        val lineQty = formatLineQuantity(type, billedQuantity, invoice.quantityUnit)
        val actualWeight = if (minimumNote.isEmpty()) formatActualWeight(invoice.actualWeightKg) else ""
        val serviceInfo = when (type) {
            "PER_LOAD" -> capacityLabel(service?.capacityKg)
            "PER_KG" -> minimumLabel(service?.minimumKg)
            else -> ""
        }

        val serviceDescription = buildList {
            add(service?.name?.takeIf { it.isNotEmpty() } ?: "Laundry service")
            val details = buildList {
                add(service?.category?.takeIf { it.isNotEmpty() } ?: "Other")
                add(billingTypeBadgeLabel(type))
                if (serviceInfo.isNotEmpty() && serviceInfo != EM_DASH) add(serviceInfo)
            }
            add(details.joinToString(" - "))
            if (minimumNote.isNotEmpty()) {
                add(minimumNote)
            } else if (actualWeight.isNotEmpty()) {
                add("$actualWeight (not billed)")
            }
        }.map(::ascii)

        val unitPrice = service?.unitPrice
        val serviceLine = InvoicePdfLine(
            description = serviceDescription,
            qty = ascii(lineQty),
            unitPrice = if (unitPrice == null) "-" else money(unitPrice),
            amount = money(invoice.serviceSubtotal)
        )

        val addOnLines = invoice.addOns.map { item ->
            val unit = item.unit?.takeIf { it.isNotEmpty() }
            InvoicePdfLine(
                description = listOf(
                    ascii(item.name?.takeIf { it.isNotEmpty() } ?: "Add-on"),
                    ascii("Add-on - per ${unit ?: "unit"}")
                ),
                qty = ascii("${item.quantity} ${unit.orEmpty()}".trim()),
                unitPrice = money(item.unitPrice),
                amount = money(item.lineTotal)
            )
        }

        val status = invoice.paymentStatus?.takeIf { it.isNotEmpty() } ?: DEFAULT_PAYMENT_STATUS
        val isPaid = status.trim().uppercase(Locale.ROOT) == "PAID"
        val timePaid = if (isPaid) OrderFormatters.formatPaidAt(invoice.paidAt) else "Not yet paid"

        return InvoicePdfContent(
            shopName = ascii(invoice.shopName?.takeIf { it.isNotEmpty() } ?: "Laundry shop"),
            orderCode = ascii(invoice.orderCode ?: ""),
            shopContactNumber = invoice.shopContactNumber?.takeIf { it.isNotEmpty() }?.let(::ascii),
            created = ascii(OrderFormatters.formatDateTime(invoice.createdAt)),
            customerName = ascii(invoice.customerName?.takeIf { it.isNotEmpty() } ?: "Customer"),
            lines = listOf(serviceLine) + addOnLines,
            serviceSubtotal = money(invoice.serviceSubtotal),
            addOnsSubtotal = money(invoice.addOnsSubtotal),
            total = money(invoice.total),
            paymentMethod = ascii(OrderFormatters.formatPaymentMethod(invoice.paymentMethod)),
            paymentStatus = ascii(OrderFormatters.formatPaymentStatus(status)),
            timePaid = ascii(timePaid),
            fileName = fileName(invoice.orderCode)
        )
    }

    fun errorMessage(error: Throwable, fallback: String): String {
        if (error is InvoiceActionException) {
            return error.message?.takeIf { it.isNotBlank() } ?: fallback
        }
        if (error is HttpException) {
            return WebsiteApiErrorMapper.message(error, fallback)
        }
        return fallback
    }

    private fun plainDecimal(value: Double): String {
        val format = DecimalFormat("0.00", DecimalFormatSymbols(Locale.US)).apply {
            roundingMode = RoundingMode.HALF_UP
        }
        return format.format(value)
    }
}
