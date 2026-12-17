package com.example.spindletrack_android.data.staff

import com.example.spindletrack_android.data.api.ReadyOrderDto
import com.example.spindletrack_android.data.api.ReadyOrdersResponse
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.api.StaffOrderSummaryDto
import com.example.spindletrack_android.data.api.StaffOrdersPageResponse
import com.example.spindletrack_android.data.api.UpdateShopOrderAddOnRequest
import com.example.spindletrack_android.data.api.UpdateShopOrderRequest
import com.example.spindletrack_android.data.orders.LaundryStage
import com.example.spindletrack_android.data.orders.OrderFormatters
import retrofit2.HttpException
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToLong

data class StaffActionAvailability(
    val canEdit: Boolean,
    val canDelete: Boolean,
    val lockReason: String
)

data class StaffStageChip(
    val stage: LaundryStage?,
    val label: String,
    val count: Long?
)

data class StaffAdvanceAction(
    val nextStage: LaundryStage,
    val label: String,
    val enabled: Boolean
)

data class StaffDashboardStats(
    val activeServices: Int,
    val activeAddOns: Int,
    val orderCount: Long,
    val awaitingPickup: Int,
    val overdueCount: Int,
    val claimedCount: Int,
    val queueValue: Double,
    val recentOrders: List<StaffOrderSummaryDto>,
    val pickupQueue: List<ReadyOrderDto>
)

data class StaffQuantityRule(
    val billingType: String,
    val label: String,
    val min: Double,
    val max: Double,
    val step: Double,
    val fixedQuantity: Double?
)

data class StaffEditAddOnRow(
    val addOnId: String = "",
    val quantity: String = "1"
)

data class StaffEditForm(
    val customerName: String = "",
    val mobile: String = "",
    val serviceId: String = "",
    val quantity: String = "",
    val actualWeightKg: String = "",
    val addOns: List<StaffEditAddOnRow> = emptyList(),
    val notes: String = ""
)

data class StaffEstimateLine(
    val addOnId: String,
    val quantity: Int,
    val lineTotal: Double
)

data class StaffOrderEstimate(
    val serviceSubtotal: Double = 0.0,
    val addOnsSubtotal: Double = 0.0,
    val total: Double = 0.0,
    val billedQuantity: Double = 0.0,
    val addOnLines: List<StaffEstimateLine> = emptyList()
)

data class StaffEditValidation(
    val isValid: Boolean,
    val errorMessage: String?,
    val serviceInactive: Boolean,
    val capacityExceededMessage: String?,
    val estimate: StaffOrderEstimate,
    val payload: UpdateShopOrderRequest?
)

object StaffOrderRules {
    const val LOCK_CLAIMED = "Claimed orders cannot be edited or deleted."
    const val LOCK_PENDING =
        "This order has a PayPal payment in progress. Cancel the payment link before editing or deleting it."
    const val LOCK_PAID = "Paid orders cannot be edited or deleted."
    const val LOCK_UNAVAILABLE = "Order actions are unavailable."

    const val ADVANCE_STAGE_CHANGED_MESSAGE = "The order stage changed. Refresh before advancing it."
    const val PARTIAL_DASHBOARD_ERROR =
        "Some dashboard details could not be loaded. Refresh to try again."

    private val decimalPattern = Regex("^\\d+(\\.\\d{1,2})?$")
    private val wholeNumberPattern = Regex("^\\d+$")

    fun paymentStatus(order: StaffOrderSummaryDto?): String =
        order?.paymentStatus?.trim()?.uppercase(Locale.ROOT)
            ?.takeIf { it == "PAID" || it == "PENDING" } ?: "UNPAID"

    fun isPaid(order: StaffOrderSummaryDto?): Boolean = paymentStatus(order) == "PAID"

    fun isPendingPayment(order: StaffOrderSummaryDto?): Boolean = paymentStatus(order) == "PENDING"

    fun stageValue(order: StaffOrderSummaryDto?): String =
        order?.stage?.trim()?.uppercase(Locale.ROOT).orEmpty()

    fun lockReason(order: StaffOrderSummaryDto?): String {
        if (order == null) return LOCK_UNAVAILABLE
        return when {
            stageValue(order) == LaundryStage.CLAIMED.apiValue -> LOCK_CLAIMED
            paymentStatus(order) == "PENDING" -> LOCK_PENDING
            paymentStatus(order) == "PAID" -> LOCK_PAID
            else -> ""
        }
    }

    fun actionAvailability(order: StaffOrderSummaryDto?): StaffActionAvailability {
        val reason = lockReason(order)
        return StaffActionAvailability(
            canEdit = reason.isEmpty(),
            canDelete = reason.isEmpty(),
            lockReason = reason
        )
    }

    fun nextStage(stage: String?): LaundryStage? {
        val index = LaundryStage.indexOf(stage)
        if (index < 0 || index >= LaundryStage.ORDERED.lastIndex) return null
        return LaundryStage.ORDERED[index + 1]
    }

    /** Website liveStageOrApi: live RTDB stage wins when present and non-blank, else REST stage. */
    fun effectiveStage(order: StaffOrderSummaryDto?, liveStageOverride: String?): String {
        val live = liveStageOverride?.trim()?.uppercase(Locale.ROOT).orEmpty()
        return live.ifBlank { stageValue(order) }
    }

    fun advanceAction(
        order: StaffOrderSummaryDto?,
        isBusy: Boolean,
        isCooldown: Boolean,
        liveStageOverride: String? = null
    ): StaffAdvanceAction? {
        val stage = effectiveStage(order, liveStageOverride)
        val next = nextStage(stage) ?: return null
        val paymentRequired = next == LaundryStage.CLAIMED && !isPaid(order)
        val enabled = !isBusy && !isCooldown && !paymentRequired
        val label = when {
            paymentRequired -> "Payment required before claim"
            isBusy && !isCooldown -> "Saving…"
            else -> "Move to ${next.label}"
        }
        return StaffAdvanceAction(nextStage = next, label = label, enabled = enabled)
    }

    fun mayRecordCashPayment(order: StaffOrderSummaryDto?): Boolean {
        if (order == null) return false
        if (isPaid(order)) return false
        if (stageValue(order) == LaundryStage.CLAIMED.apiValue) return false
        val timing = order.paymentTiming?.trim()?.uppercase(Locale.ROOT)
            ?.takeIf { it == "PAY_NOW" || it == "PAY_AT_CLAIM" } ?: "PAY_AT_CLAIM"
        val dueNow = timing == "PAY_NOW" || stageValue(order) == LaundryStage.READY.apiValue
        if (!dueNow) return false
        val preference = order.paymentMethodPreference?.trim()?.uppercase(Locale.ROOT)
        return preference == null || preference.isBlank() || preference == "CASH"
    }

    fun cashActionLabel(order: StaffOrderSummaryDto?): String =
        if (isPendingPayment(order)) "Record cash payment instead" else "Record cash payment"

    fun cashConfirmationMessage(order: StaffOrderSummaryDto?): String {
        val code = order?.orderCode?.takeIf { it.isNotBlank() } ?: "this order"
        val pendingSuffix = if (isPendingPayment(order)) {
            " This will archive and supersede the pending online link."
        } else {
            ""
        }
        return "Mark order $code as paid in cash?$pendingSuffix This cannot be undone."
    }

    fun stageChips(counts: Map<String, Long?>): List<StaffStageChip> {
        val values = LaundryStage.ORDERED.map { counts[it.apiValue] }
        val allCount = if (values.all { it != null }) values.sumOf { it ?: 0L } else null
        return listOf(StaffStageChip(stage = null, label = "All", count = allCount)) +
            LaundryStage.ORDERED.map { stage ->
                StaffStageChip(
                    stage = stage,
                    label = stage.label,
                    count = counts[stage.apiValue]
                )
            }
    }

    fun dashboardStats(
        services: List<ShopServiceDto>,
        addOns: List<ShopAddOnDto>,
        ordersPage: StaffOrdersPageResponse?,
        readyOrders: ReadyOrdersResponse?
    ): StaffDashboardStats {
        val unclaimed = readyOrders?.unclaimed.orEmpty()
        return StaffDashboardStats(
            activeServices = services.count { it.active },
            activeAddOns = addOns.count { it.active },
            orderCount = ordersPage?.totalElements ?: 0L,
            awaitingPickup = unclaimed.size,
            overdueCount = unclaimed.count { it.overdue },
            claimedCount = readyOrders?.claimed.orEmpty().size,
            queueValue = unclaimed.sumOf { it.totalPrice ?: 0.0 },
            recentOrders = ordersPage?.content.orEmpty().take(5),
            pickupQueue = unclaimed.take(5)
        )
    }

    fun deleteOrderMessage(orderCode: String?): String {
        val code = orderCode?.takeIf { it.isNotBlank() } ?: "this order"
        return "Order $code will be hidden from staff, owner, customer lists and reports. " +
            "Its payment and history records are kept. This cannot be undone."
    }

    fun buildDeleteReason(reason: String?): String? {
        val trimmed = reason?.trim().orEmpty()
        return trimmed.takeIf { it.isNotEmpty() }?.take(300)
    }

    fun isStageConflict(error: Throwable): Boolean =
        error is HttpException && error.code() == 409

    fun quantityRule(service: ShopServiceDto?): StaffQuantityRule {
        val type = OrderFormatters.normalizeBillingType(service?.billingType, service?.unit)
        return when (type) {
            "FLAT" -> StaffQuantityRule(
                billingType = type,
                label = "Flat rate",
                min = 1.0,
                max = 1.0,
                step = 1.0,
                fixedQuantity = 1.0
            )
            "PER_LOAD" -> StaffQuantityRule(
                billingType = type,
                label = "Number of loads",
                min = 1.0,
                max = 999.0,
                step = 1.0,
                fixedQuantity = null
            )
            "PER_PIECE" -> StaffQuantityRule(
                billingType = type,
                label = "Number of pieces",
                min = 1.0,
                max = 999.0,
                step = 1.0,
                fixedQuantity = null
            )
            else -> StaffQuantityRule(
                billingType = "PER_KG",
                label = "Weight (kg)",
                min = 0.01,
                max = 999.99,
                step = 0.01,
                fixedQuantity = null
            )
        }
    }

    fun serviceInactive(order: StaffOrderSummaryDto?, serviceId: String, service: ShopServiceDto?): Boolean =
        order?.serviceId != null && order.serviceId == serviceId && service != null && !service.active

    fun validateEdit(
        form: StaffEditForm,
        service: ShopServiceDto?,
        order: StaffOrderSummaryDto?,
        addOnCatalog: List<ShopAddOnDto> = emptyList()
    ): StaffEditValidation {
        val rule = quantityRule(service)
        val estimate = previewOrderTotal(
            service,
            rule.fixedQuantity?.toString() ?: form.quantity,
            cleanRows(form),
            addOnCatalog
        )
        val inactive = serviceInactive(order, form.serviceId, service)
        val capacity = service?.capacityKg ?: 0.0
        val capacityExceeded = rule.billingType == "PER_LOAD" &&
            service != null &&
            capacity > 0.0 &&
            parseDecimal(form.actualWeightKg) != null &&
            parseDecimal(form.actualWeightKg)!! > (parseDecimal(form.quantity) ?: 0.0) * capacity
        val capacityMessage = if (capacityExceeded) {
            "Actual weight is above the selected service capacity (${formatKg(form.quantity, capacity)} kg)."
        } else {
            null
        }

        var error: String? = null
        if (form.customerName.trim().isEmpty()) {
            error = "Customer name is required."
        } else if (normalizeMobileDigits(form.mobile).length !in 7..15) {
            error = "Enter a valid mobile number with 7 to 15 digits."
        } else if (service == null) {
            error = "Select a service."
        } else if (rule.fixedQuantity == null && !quantityValid(rule, form.quantity)) {
            error = if (rule.billingType == "PER_KG") {
                "Kilos must be greater than 0 and no more than 999.99, with at most 2 decimal places."
            } else if (!wholeNumberPattern.matches(form.quantity) && form.quantity.isNotBlank()) {
                "Number of loads and pieces must be a whole number."
            } else {
                "Quantity must be greater than zero, no more than 999, and must be a whole number."
            }
        } else if (form.actualWeightKg.isNotBlank() && !validDecimal(form.actualWeightKg, 999.99)) {
            error = "Actual weight must be greater than 0 and no more than 999.99 kg, with at most 2 decimal places."
        } else if (capacityExceeded) {
            error = "Actual weight exceeds the selected service's combined load capacity."
        } else if (!addOnsValid(form.addOns)) {
            error = "Each add-on needs a valid ID and quantity from 1 to 999."
        } else if (inactive) {
            error = "The current service is inactive. Choose an active service to save."
        }

        val isValid = error == null
        val quantity = rule.fixedQuantity ?: parseDecimal(form.quantity)
        val payload = if (isValid && quantity != null) {
            val actualWeight = if (rule.billingType == "PER_LOAD" && form.actualWeightKg.isNotBlank()) {
                parseDecimal(form.actualWeightKg)
            } else {
                null
            }
            UpdateShopOrderRequest(
                customerName = form.customerName.trim(),
                mobile = form.mobile.trim(),
                serviceId = form.serviceId,
                quantity = quantity,
                actualWeightKg = actualWeight,
                addOns = cleanRows(form).map { row ->
                    UpdateShopOrderAddOnRequest(
                        addOnId = row.addOnId,
                        quantity = row.quantity.trim().toIntOrNull() ?: 0
                    )
                },
                notes = form.notes.trim()
            )
        } else {
            null
        }
        return StaffEditValidation(
            isValid = isValid,
            errorMessage = error,
            serviceInactive = inactive,
            capacityExceededMessage = capacityMessage,
            estimate = estimate,
            payload = payload
        )
    }

    fun previewOrderTotal(
        service: ShopServiceDto?,
        quantity: String,
        addOnRows: List<StaffEditAddOnRow>,
        addOnCatalog: List<ShopAddOnDto>
    ): StaffOrderEstimate {
        if (service == null) return StaffOrderEstimate()
        val rule = quantityRule(service)
        val quantityNumber = if (rule.billingType == "FLAT") 1.0 else parseDecimal(quantity) ?: return StaffOrderEstimate()
        if (quantityNumber <= 0.0) return StaffOrderEstimate()
        var billed = quantityNumber
        val minimum = service.minimumKg?.takeIf { it > 0.0 }
        if (rule.billingType == "PER_KG" && minimum != null && minimum > billed) billed = minimum
        val quantityHundredths = if (rule.billingType == "FLAT") 100L else (billed * 100).roundToLong()
        val unitPriceCents = cents(service.pricePerUnit)
        val serviceSubtotalCents = scaledCents(unitPriceCents, quantityHundredths)
        val lines = addOnRows
            .filter { it.addOnId.isNotBlank() }
            .map { row ->
                val item = addOnCatalog.firstOrNull { it.id == row.addOnId }
                val count = row.quantity.trim().toIntOrNull()
                val lineCents = if (item != null && count != null && count > 0) {
                    cents(item.addOnPrice) * count
                } else {
                    0L
                }
                StaffEstimateLine(
                    addOnId = row.addOnId,
                    quantity = count?.takeIf { it > 0 } ?: 0,
                    lineTotal = lineCents / 100.0
                )
            }
        val addOnsSubtotalCents = lines.sumOf { (it.lineTotal * 100).roundToLong() }
        return StaffOrderEstimate(
            serviceSubtotal = serviceSubtotalCents / 100.0,
            addOnsSubtotal = addOnsSubtotalCents / 100.0,
            total = (serviceSubtotalCents + addOnsSubtotalCents) / 100.0,
            billedQuantity = billed,
            addOnLines = lines
        )
    }

    private fun cleanRows(form: StaffEditForm): List<StaffEditAddOnRow> =
        form.addOns.filter { it.addOnId.isNotBlank() && it.quantity.isNotBlank() }

    private fun quantityValid(rule: StaffQuantityRule, raw: String): Boolean {
        return when (rule.billingType) {
            "PER_KG" -> validDecimal(raw, 999.99)
            "PER_LOAD", "PER_PIECE" -> wholeNumberPattern.matches(raw) &&
                raw.toIntOrNull()?.let { it in 1..999 } == true
            else -> true
        }
    }

    private fun addOnsValid(rows: List<StaffEditAddOnRow>): Boolean = rows.all { row ->
        row.addOnId.isBlank() ||
            (wholeNumberPattern.matches(row.quantity) && row.quantity.toIntOrNull()?.let { it in 1..999 } == true)
    }

    private fun validDecimal(value: String, max: Double): Boolean =
        decimalPattern.matches(value) && parseDecimal(value)?.let { it > 0.0 && it <= max } == true

    private fun parseDecimal(value: String?): Double? =
        value?.trim()?.takeIf { it.isNotEmpty() }?.toDoubleOrNull()

    fun normalizeMobileDigits(value: String?): String =
        value?.replace(Regex("\\D"), "").orEmpty()

    private fun cents(value: Double?): Long {
        if (value == null || !value.isFinite() || value < 0.0) return 0L
        return (value * 100).roundToLong()
    }

    private fun scaledCents(unitPriceCents: Long, quantityHundredths: Long): Long =
        floor((unitPriceCents * quantityHundredths + 50) / 100.0).toLong()

    private fun formatKg(quantity: String, capacity: Double): String {
        val qty = parseDecimal(quantity) ?: 0.0
        val product = qty * capacity
        return if (product % 1.0 == 0.0) product.toInt().toString() else product.toString()
    }
}
