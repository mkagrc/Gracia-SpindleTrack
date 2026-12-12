package com.example.spindletrack_android.data.orders

import com.example.spindletrack_android.data.api.CustomerOrderSummary
import com.example.spindletrack_android.data.api.CustomerStageEvent
import com.example.spindletrack_android.data.api.OrderInvoice
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class LaundryStage(val apiValue: String, val label: String) {
    RECEIVED("RECEIVED", "Pending"),
    WASHING("WASHING", "Washing"),
    DRYING("DRYING", "Drying"),
    FOLDING("FOLDING", "Folding"),
    READY("READY", "Ready"),
    CLAIMED("CLAIMED", "Claimed");

    companion object {
        val ORDERED: List<LaundryStage> = entries

        fun fromApiValue(raw: String?): LaundryStage? {
            val normalized = raw?.trim()?.uppercase(Locale.ROOT) ?: return null
            if (normalized == "PENDING") return RECEIVED
            return entries.firstOrNull { it.apiValue == normalized }
        }

        fun displayLabel(raw: String?): String {
            val normalized = raw?.trim()?.uppercase(Locale.ROOT)
            if (normalized == "CANCELLED") return "Cancelled"
            return fromApiValue(normalized)?.label ?: "Pending"
        }

        fun indexOf(raw: String?): Int {
            val normalized = raw?.trim()?.uppercase(Locale.ROOT)
            if (normalized == "CANCELLED") return -1
            val stage = fromApiValue(normalized) ?: return -1
            return ORDERED.indexOf(stage)
        }
    }
}

enum class StepperStepState {
    COMPLETED,
    CURRENT,
    UPCOMING
}

data class StageStepUi(
    val stage: LaundryStage,
    val label: String,
    val state: StepperStepState,
    val changedAt: String?
)

object OrderStepperMapper {
    fun buildSteps(
        currentStage: String?,
        history: List<CustomerStageEvent>
    ): List<StageStepUi> {
        val activeIndex = LaundryStage.indexOf(currentStage)
        val historyMap = linkedMapOf<LaundryStage, String?>()
        for (event in history) {
            val stage = LaundryStage.fromApiValue(event.stage) ?: continue
            if (!event.changedAt.isNullOrBlank() || !historyMap.containsKey(stage)) {
                historyMap[stage] = event.changedAt
            }
        }

        val lastIndex = LaundryStage.ORDERED.lastIndex
        return LaundryStage.ORDERED.mapIndexed { index, stage ->
            val state = when {
                activeIndex < 0 -> StepperStepState.UPCOMING
                activeIndex >= lastIndex -> StepperStepState.COMPLETED
                index < activeIndex -> StepperStepState.COMPLETED
                index == activeIndex -> StepperStepState.CURRENT
                else -> StepperStepState.UPCOMING
            }
            StageStepUi(
                stage = stage,
                label = stage.label,
                state = state,
                changedAt = historyMap[stage]
            )
        }
    }
}

data class OrderCounts(
    val active: Int,
    val ready: Int
)

data class GroupedOrders(
    val latest: CustomerOrderSummary?,
    val active: List<CustomerOrderSummary>,
    val claimed: List<CustomerOrderSummary>,
    val counts: OrderCounts
)

object OrderGrouping {
    fun isClaimed(order: CustomerOrderSummary): Boolean =
        order.stage?.trim()?.uppercase(Locale.ROOT) == LaundryStage.CLAIMED.apiValue

    fun isCancelled(order: CustomerOrderSummary): Boolean =
        order.stage?.trim()?.uppercase(Locale.ROOT) == "CANCELLED"

    fun isReady(order: CustomerOrderSummary): Boolean =
        order.stage?.trim()?.uppercase(Locale.ROOT) == LaundryStage.READY.apiValue

    fun isActiveForCount(order: CustomerOrderSummary): Boolean =
        !order.stage.isNullOrBlank() && !isClaimed(order) && !isCancelled(order)

    fun group(orders: List<CustomerOrderSummary>): GroupedOrders {
        val active = orders.filter { !isClaimed(it) }
        val claimed = orders.filter { isClaimed(it) }
        val counts = OrderCounts(
            active = orders.count { isActiveForCount(it) },
            ready = orders.count { isReady(it) }
        )
        val latest = pickLatestOrder(orders)
        return GroupedOrders(
            latest = latest,
            active = active,
            claimed = claimed,
            counts = counts
        )
    }

    fun pickLatestOrder(orders: List<CustomerOrderSummary>): CustomerOrderSummary? {
        if (orders.isEmpty()) return null
        val open = orders.filter { !isClaimed(it) }
        val pool = if (open.isNotEmpty()) open else orders
        return pool.maxByOrNull { createdMillis(it.createdAt) }
    }

    fun firstName(fullName: String?): String {
        val token = fullName?.trim()?.split(Regex("\\s+"))?.firstOrNull { it.isNotBlank() }
        return token ?: "there"
    }

    private fun createdMillis(iso: String?): Long {
        if (iso.isNullOrBlank()) return Long.MIN_VALUE
        return runCatching { Instant.parse(iso).toEpochMilli() }.getOrDefault(Long.MIN_VALUE)
    }
}

object OrderFormatters {
    private val manilaZone: ZoneId = ZoneId.of("Asia/Manila")
    private val dateTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm a", Locale.US).withZone(manilaZone)
    private val dateTimeSecondsFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm:ss a", Locale.US).withZone(manilaZone)
    private val dateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US).withZone(manilaZone)

    private fun phpDecimalFormat(): DecimalFormat =
        DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))

    private fun plainDecimalFormat(): DecimalFormat =
        DecimalFormat("0.00", DecimalFormatSymbols(Locale.US))

    fun formatPhp(amount: Double?): String {
        val safe = if (amount != null && amount.isFinite()) amount else 0.0
        return "PHP ${phpDecimalFormat().format(safe)}"
    }

    /** Matches the website's Intl en-PH PHP currency formatting. */
    fun formatPeso(amount: Double?): String {
        val safe = if (amount != null && amount.isFinite()) amount else 0.0
        return "₱${phpDecimalFormat().format(safe)}"
    }

    /** Payment timestamps show date, time and seconds in Asia/Manila. */
    fun formatPaidAt(iso: String?): String {
        if (iso.isNullOrBlank()) return "Not yet paid"
        return runCatching { dateTimeSecondsFormatter.format(Instant.parse(iso)) }.getOrDefault("Not yet paid")
    }

    /** Website formatOrderQuantity: "Weight: 8.00 kg", "Loads: 2 loads", "Pieces: 1 piece". */
    fun formatOrderQuantity(
        quantity: Double?,
        unit: String?,
        billingType: String?
    ): String {
        val type = normalizeBillingType(billingType, unit)
        if (type == "FLAT") return "Flat rate"
        if (quantity == null || !quantity.isFinite() || quantity <= 0.0) return "N/A"
        val amount = plainDecimalFormat().format(quantity)
        return when (type) {
            "PER_LOAD" -> "Loads: $amount ${if (quantity == 1.0) "load" else "loads"}"
            "PER_PIECE" -> "Pieces: $amount ${if (quantity == 1.0) "piece" else "pieces"}"
            else -> "Weight: $amount kg"
        }
    }

    fun formatQuantity(
        quantity: Double?,
        unit: String?,
        billingType: String?
    ): String {
        val type = normalizeBillingType(billingType, unit)
        if (type == "FLAT") return "Flat rate"
        if (quantity == null || !quantity.isFinite() || quantity <= 0.0) return "N/A"
        return when (type) {
            "PER_LOAD" -> {
                val qtyStr = if (quantity % 1.0 == 0.0) quantity.toInt().toString() else plainDecimalFormat().format(quantity)
                val noun = if (quantity == 1.0) "load" else "loads"
                "$qtyStr $noun"
            }
            "PER_PIECE" -> {
                val qtyStr = if (quantity % 1.0 == 0.0) quantity.toInt().toString() else plainDecimalFormat().format(quantity)
                val noun = if (quantity == 1.0) "piece" else "pieces"
                "$qtyStr $noun"
            }
            else -> {
                val unitLabel = unit?.takeIf { it.isNotBlank() } ?: "kg"
                "${plainDecimalFormat().format(quantity)} $unitLabel"
            }
        }
    }

    fun normalizeBillingType(billingType: String?, unit: String?): String {
        val raw = (billingType?.takeIf { it.isNotBlank() } ?: unit ?: "kg")
            .trim()
            .lowercase(Locale.ROOT)
        return when (raw) {
            "kg", "per_kg" -> "PER_KG"
            "load", "per_load" -> "PER_LOAD"
            "piece", "per_piece" -> "PER_PIECE"
            "flat" -> "FLAT"
            else -> raw.uppercase(Locale.ROOT)
        }
    }

    fun formatDateTime(iso: String?): String {
        if (iso.isNullOrBlank()) return "—"
        return runCatching { dateTimeFormatter.format(Instant.parse(iso)) }.getOrDefault("—")
    }

    fun formatDate(iso: String?): String {
        if (iso.isNullOrBlank()) return "—"
        return runCatching { dateFormatter.format(Instant.parse(iso)) }.getOrDefault("—")
    }

    fun formatPaymentStatus(status: String?): String {
        return when (status?.trim()?.uppercase(Locale.ROOT)) {
            "PAID" -> "Paid"
            "PENDING" -> "Pending online"
            else -> "Unpaid"
        }
    }

    fun formatPaymentMethod(method: String?): String {
        return when (method?.trim()?.uppercase(Locale.ROOT)) {
            "CASH" -> "Cash"
            "ONLINE", "PAYPAL" -> "Online payment (PayPal)"
            "PAYMONGO" -> "Online payment (PayMongo, legacy)"
            else -> "Not specified"
        }
    }

    fun formatPaymentPreference(preference: String?): String {
        return when (preference?.trim()?.uppercase(Locale.ROOT)) {
            "ONLINE" -> "Online payment (PayPal)"
            "CASH" -> "Cash"
            else -> "Not specified"
        }
    }

    fun formatChosenPaymentMethod(preference: String?): String {
        return when (preference?.trim()?.uppercase(Locale.ROOT)) {
            "ONLINE" -> "Online payment (PayPal)"
            "CASH" -> "Cash"
            else -> "Not specified (both available)"
        }
    }

    fun formatPaymentTiming(timing: String?): String {
        return when (timing?.trim()?.uppercase(Locale.ROOT)) {
            "PAY_AT_CLAIM" -> "Pay when claiming the laundry"
            "PAY_NOW" -> "Pay now"
            else -> "Pay now"
        }
    }

    fun billingTypeBadge(billingType: String?, unit: String?): String? {
        return when (normalizeBillingType(billingType, unit)) {
            "PER_KG" -> "Per kg"
            "PER_LOAD" -> "Per load"
            "PER_PIECE" -> "Per piece"
            "FLAT" -> "Flat rate"
            else -> null
        }
    }

    fun formatKgValue(value: Double?): String {
        if (value == null || !value.isFinite() || value <= 0.0) return ""
        val rounded = Math.round(value * 100.0) / 100.0
        return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
    }

    fun capacityNote(capacityKg: Double?): String {
        val value = formatKgValue(capacityKg)
        return if (value.isNotBlank()) "Fits about $value kg per load" else ""
    }

    fun minimumNote(minimumKg: Double?): String {
        val value = formatKgValue(minimumKg)
        return if (value.isNotBlank()) "Minimum $value kg" else ""
    }

    fun billedWeightNote(invoice: OrderInvoice?): String {
        val billed = invoice?.billedWeightKg
        val actual = invoice?.actualWeightKg ?: invoice?.quantity
        if (billed == null || actual == null || billed <= actual) return ""
        return "Actual ${formatKgValue(actual)} kg, billed as ${formatKgValue(billed)} kg (minimum)"
    }

    fun formatActualWeight(actualWeightKg: Double?): String {
        if (actualWeightKg == null || !actualWeightKg.isFinite() || actualWeightKg <= 0.0) return ""
        return "Actual weight: ${plainDecimalFormat().format(actualWeightKg)} kg"
    }

    data class QuantityDisplay(
        val text: String,
        val badge: String?,
        val note: String
    )

    fun quantityDisplay(order: CustomerOrderSummary, invoice: OrderInvoice?): QuantityDisplay {
        val type = normalizeBillingType(
            order.billingType ?: invoice?.service?.billingType,
            order.effectiveUnit ?: invoice?.quantityUnit
        )
        val billed = invoice?.billedWeightKg
        val actual = invoice?.actualWeightKg ?: invoice?.quantity ?: order.effectiveQuantity
        val raised = type == "PER_KG" && billed != null && actual != null && billed > actual
        val text = if (raised) {
            formatQuantity(billed, invoice?.quantityUnit ?: order.effectiveUnit, "PER_KG")
        } else {
            formatQuantity(order.effectiveQuantity, order.effectiveUnit, type)
        }
        val note = when {
            raised -> billedWeightNote(invoice)
            type == "PER_LOAD" -> capacityNote(invoice?.service?.capacityKg)
            type == "PER_KG" -> minimumNote(invoice?.service?.minimumKg)
            else -> ""
        }
        return QuantityDisplay(
            text = text,
            badge = billingTypeBadge(order.billingType ?: invoice?.service?.billingType, order.effectiveUnit),
            note = note
        )
    }

    fun buildShareInvoiceText(
        invoice: OrderInvoice,
        fallbackOrderCode: String? = null,
        formatAmount: (Double?) -> String = { formatPhp(it) }
    ): String {
        val code = invoice.orderCode ?: fallbackOrderCode ?: "Order"
        val shop = invoice.shopName ?: "SpindleTrack Laundry Shop"
        val serviceName = invoice.service?.name ?: "Laundry service"
        val billedQty = invoice.billedWeightKg ?: invoice.quantity
        val qtyText = formatQuantity(billedQty, invoice.quantityUnit, invoice.service?.billingType)
        val lines = mutableListOf<String>()
        lines += "$shop — Invoice"
        lines += "Order: $code"
        if (!invoice.shopContactNumber.isNullOrBlank()) lines += "Shop contact: ${invoice.shopContactNumber}"
        if (!invoice.customerName.isNullOrBlank()) lines += "Customer: ${invoice.customerName}"
        lines += "Created: ${formatDateTime(invoice.createdAt)}"
        lines += ""
        lines += "Items:"
        val unitPrice = invoice.service?.unitPrice
        lines += "- $serviceName ($qtyText)" +
            (unitPrice?.let { " @ ${formatAmount(it)}" } ?: "") +
            ": ${formatAmount(invoice.serviceSubtotal)}"
        invoice.addOns.forEach { addOn ->
            val name = addOn.name ?: "Add-on"
            val unitText = addOn.unit?.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""
            val priceText = addOn.unitPrice?.let { " @ ${formatAmount(it)}" } ?: ""
            lines += "- $name (x${addOn.quantity}$unitText)$priceText: ${formatAmount(addOn.lineTotal)}"
        }
        lines += ""
        lines += "Service subtotal: ${formatAmount(invoice.serviceSubtotal)}"
        lines += "Add-ons subtotal: ${formatAmount(invoice.addOnsSubtotal)}"
        lines += "Total: ${formatAmount(invoice.total)}"
        lines += "Payment: ${formatPaymentStatus(invoice.paymentStatus)} via ${formatPaymentMethod(invoice.paymentMethod)}"
        if (!invoice.paidAt.isNullOrBlank()) {
            lines += "Paid at: ${formatDateTime(invoice.paidAt)}"
        }
        return lines.joinToString("\n")
    }
}
