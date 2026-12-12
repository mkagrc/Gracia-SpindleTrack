package com.example.spindletrack_android.data.staff

import com.example.spindletrack_android.data.api.CheckoutDraftDto
import com.example.spindletrack_android.data.api.CreateShopOrderAddOnRequest
import com.example.spindletrack_android.data.api.CreateShopOrderRequest
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import java.util.Locale
import java.util.UUID

data class StaffNewOrderForm(
    val customerName: String = "",
    val mobile: String = "",
    val lookupEmail: String = "",
    val attachedEmail: String = "",
    val serviceId: String = "",
    val quantity: String = "",
    val actualWeightKg: String = "",
    val addOns: List<StaffEditAddOnRow> = emptyList(),
    val notes: String = "",
    val paymentMethodPreference: String = "",
    val paymentTiming: String = "PAY_AT_CLAIM"
) {
    val draftFlow: Boolean
        get() = paymentMethodPreference.trim().uppercase(Locale.ROOT) == "ONLINE" &&
            paymentTiming.trim().uppercase(Locale.ROOT) == "PAY_NOW"

    /** Mirrors the website's onDirtyChange inputs. */
    val isDirty: Boolean
        get() = customerName.isNotBlank() ||
            mobile.isNotBlank() ||
            serviceId.isNotBlank() ||
            quantity.isNotBlank() ||
            actualWeightKg.isNotBlank() ||
            addOns.isNotEmpty() ||
            notes.isNotBlank() ||
            lookupEmail.isNotBlank() ||
            attachedEmail.isNotBlank()
}

data class StaffCheckoutDraftView(
    val status: String,
    val label: String,
    val message: String,
    val paid: Boolean,
    val cancelled: Boolean
) {
    val canRefresh: Boolean get() = !cancelled
    val canCancel: Boolean get() = !paid && !cancelled
    val showCreateAnother: Boolean get() = cancelled
    val showStartAnother: Boolean get() = paid
}

class StaffRequestIdHolder(
    private val generator: () -> String = { UUID.randomUUID().toString() }
) {
    private var fingerprint: String? = null
    private var id: String? = null

    fun idFor(fingerprint: String): String {
        if (id == null || this.fingerprint != fingerprint) {
            this.fingerprint = fingerprint
            id = generator()
        }
        return id.orEmpty()
    }

    fun reset() {
        fingerprint = null
        id = null
    }
}

object StaffNewOrderRules {
    const val STEP1_ERROR = "Enter the customer name and mobile number before continuing."
    const val STEP1_ATTACH_ERROR = "Attach the verified customer or choose walk-in before continuing."
    const val STEP2_ERROR = "Select a service and enter a valid quantity before continuing."
    const val STEP3_ERROR = "Check each add-on quantity before continuing."
    const val PAYMENT_ERROR = "Choose a payment method: Cash or Online payment."
    const val SUBMIT_ATTACH_ERROR =
        "Click \"Attach to order\" to link the verified customer, or dismiss to create a walk-in order."
    const val DRAFT_NEEDS_CUSTOMER_ERROR =
        "Link a verified customer account before confirming an online \u201cpay now\u201d checkout."

    private val decimalPattern = Regex("^\\d+(\\.\\d{1,2})?$")
    private val wholeNumberPattern = Regex("^\\d+$")

    fun isActiveStatus(status: String?): Boolean =
        status?.trim()?.uppercase(Locale.ROOT) in setOf("AWAITING_PAYMENT", "PAYMENT_PENDING", "PAID")

    fun stepError(
        step: Int,
        form: StaffNewOrderForm,
        service: ShopServiceDto?,
        hasCandidate: Boolean
    ): String? {
        return when (step) {
            1 -> when {
                form.customerName.trim().isEmpty() || form.mobile.trim().isEmpty() ->
                    if (hasCandidate && form.attachedEmail.isBlank()) STEP1_ATTACH_ERROR else STEP1_ERROR
                hasCandidate && form.attachedEmail.isBlank() -> STEP1_ATTACH_ERROR
                else -> null
            }
            2 -> if (
                form.serviceId.isBlank() ||
                !quantityValid(service, form) ||
                !actualWeightValid(form) ||
                capacityExceeded(service, form)
            ) {
                STEP2_ERROR
            } else {
                null
            }
            3 -> if (!addOnsValid(form.addOns)) STEP3_ERROR else null
            else -> null
        }
    }

    fun paymentError(form: StaffNewOrderForm): String? {
        val normalized = form.paymentMethodPreference.trim().uppercase(Locale.ROOT)
        return if (normalized == "CASH" || normalized == "ONLINE") null else PAYMENT_ERROR
    }

    fun submissionError(
        form: StaffNewOrderForm,
        service: ShopServiceDto?,
        hasCandidate: Boolean
    ): String? {
        if (hasCandidate && form.attachedEmail.isBlank()) return SUBMIT_ATTACH_ERROR
        paymentError(form)?.let { return it }
        if (form.draftFlow && form.attachedEmail.isBlank()) return DRAFT_NEEDS_CUSTOMER_ERROR
        if (service == null || form.serviceId.isBlank()) return STEP2_ERROR
        if (!quantityValid(service, form)) return STEP2_ERROR
        if (!actualWeightValid(form)) {
            return "Actual weight must be greater than 0 and no more than 999.99 kg, with at most 2 decimal places."
        }
        if (capacityExceeded(service, form)) {
            return "Actual weight exceeds the selected service's combined load capacity."
        }
        if (!addOnsValid(form.addOns)) return "Each add-on needs a valid ID and quantity from 1 to 999."
        if (form.customerName.trim().isEmpty()) return STEP1_ERROR
        if (!isMobileValid(form.mobile)) return "Enter a valid mobile number with 7 to 15 digits."
        return null
    }

    fun quantityValid(service: ShopServiceDto?, form: StaffNewOrderForm): Boolean {
        val rule = StaffOrderRules.quantityRule(service)
        if (rule.fixedQuantity != null) return true
        return when (rule.billingType) {
            "PER_KG" -> decimalPattern.matches(form.quantity) &&
                parseDecimal(form.quantity)?.let { it > 0.0 && it <= 999.99 } == true
            "PER_LOAD", "PER_PIECE" -> wholeNumberPattern.matches(form.quantity) &&
                form.quantity.toIntOrNull()?.let { it in 1..999 } == true
            else -> false
        }
    }

    fun actualWeightValid(form: StaffNewOrderForm): Boolean {
        if (form.actualWeightKg.isBlank()) return true
        return decimalPattern.matches(form.actualWeightKg) &&
            parseDecimal(form.actualWeightKg)?.let { it > 0.0 && it <= 999.99 } == true
    }

    fun addOnsValid(rows: List<StaffEditAddOnRow>): Boolean = rows.all { row ->
        row.addOnId.isBlank() ||
            (wholeNumberPattern.matches(row.quantity) && row.quantity.toIntOrNull()?.let { it in 1..999 } == true)
    }

    fun capacityExceeded(service: ShopServiceDto?, form: StaffNewOrderForm): Boolean {
        val capacity = service?.capacityKg ?: return false
        if (capacity <= 0.0) return false
        val weight = parseDecimal(form.actualWeightKg) ?: return false
        val quantity = parseDecimal(form.quantity) ?: 0.0
        return weight > quantity * capacity
    }

    fun capacityMessage(service: ShopServiceDto?, form: StaffNewOrderForm): String? {
        if (!capacityExceeded(service, form)) return null
        val capacity = service?.capacityKg ?: return null
        val quantity = parseDecimal(form.quantity) ?: 0.0
        return "Actual weight is above the selected service capacity (${formatKg(quantity * capacity)} kg). " +
            "Check the load count or service selection."
    }

    fun isMobileValid(mobile: String): Boolean =
        StaffOrderRules.normalizeMobileDigits(mobile).length in 7..15

    fun estimate(
        form: StaffNewOrderForm,
        service: ShopServiceDto?,
        addOnCatalog: List<ShopAddOnDto>
    ): StaffOrderEstimate = StaffOrderRules.previewOrderTotal(
        service = service,
        quantity = form.quantity,
        addOnRows = cleanRows(form),
        addOnCatalog = addOnCatalog
    )

    fun billedAsMinimum(form: StaffNewOrderForm, service: ShopServiceDto?, estimate: StaffOrderEstimate): Boolean {
        val minimum = service?.minimumKg ?: return false
        if (minimum <= 0.0) return false
        if (StaffOrderRules.quantityRule(service).billingType != "PER_KG") return false
        val quantity = parseDecimal(form.quantity) ?: return false
        return estimate.billedQuantity > quantity
    }

    fun buildPayload(
        form: StaffNewOrderForm,
        service: ShopServiceDto?,
        clientRequestId: String
    ): CreateShopOrderRequest? {
        if (service == null) return null
        val rule = StaffOrderRules.quantityRule(service)
        val quantity = rule.fixedQuantity ?: parseDecimal(form.quantity) ?: return null
        val actualWeight = if (rule.billingType == "PER_LOAD" && form.actualWeightKg.isNotBlank()) {
            parseDecimal(form.actualWeightKg)
        } else {
            null
        }
        val email = form.attachedEmail.trim().takeIf { it.isNotEmpty() }
        return CreateShopOrderRequest(
            customerName = form.customerName.trim(),
            mobile = form.mobile.trim(),
            serviceId = form.serviceId,
            quantity = quantity,
            actualWeightKg = actualWeight,
            addOns = cleanRows(form).map { row ->
                CreateShopOrderAddOnRequest(
                    addOnId = row.addOnId,
                    quantity = row.quantity.trim().toIntOrNull() ?: 0
                )
            },
            notes = form.notes.trim(),
            customerEmail = email,
            paymentMethodPreference = form.paymentMethodPreference.trim().uppercase(Locale.ROOT),
            paymentTiming = form.paymentTiming.trim().uppercase(Locale.ROOT),
            clientRequestId = clientRequestId
        )
    }

    fun fingerprint(form: StaffNewOrderForm, service: ShopServiceDto?): String {
        val rule = StaffOrderRules.quantityRule(service)
        val quantity = rule.fixedQuantity ?: parseDecimal(form.quantity)
        val actualWeight =
            if (rule.billingType == "PER_LOAD" && form.actualWeightKg.isNotBlank()) {
                parseDecimal(form.actualWeightKg)
            } else {
                null
            }
        val addOns = cleanRows(form).joinToString(",") { "${it.addOnId}:${it.quantity.trim().toIntOrNull() ?: 0}" }
        return listOf(
            form.customerName.trim(),
            form.mobile,
            form.serviceId,
            quantity?.toString().orEmpty(),
            actualWeight?.toString().orEmpty(),
            addOns,
            form.notes.trim(),
            form.attachedEmail.trim(),
            form.paymentMethodPreference.trim().uppercase(Locale.ROOT),
            form.paymentTiming.trim().uppercase(Locale.ROOT)
        ).joinToString("|")
    }

    fun checkoutDraftView(draft: CheckoutDraftDto?): StaffCheckoutDraftView {
        val status = draft?.status?.trim()?.takeIf { it.isNotEmpty() } ?: "AWAITING_PAYMENT"
        val paid = status == "PAID"
        val cancelled = status == "CANCELLED" || status == "EXPIRED"
        val label = when {
            paid -> "Paid"
            status == "PAYMENT_PENDING" -> "Customer is paying"
            status == "EXPIRED" -> "Expired"
            status == "CANCELLED" -> "Cancelled"
            else -> "Waiting for payment"
        }
        val message = when {
            paid ->
                "The customer paid this checkout. Create the order now to record it as paid with the PayPal transaction."
            cancelled ->
                "No payment will be collected for this checkout. Create a new checkout with the customer if they still want to order."
            status == "PAYMENT_PENDING" ->
                "The customer opened PayPal. This screen updates automatically once the payment is captured."
            else ->
                "The customer was sent a realtime payment request. The real order is created only after you press Create order."
        }
        return StaffCheckoutDraftView(
            status = status,
            label = label,
            message = message,
            paid = paid,
            cancelled = cancelled
        )
    }

    private fun cleanRows(form: StaffNewOrderForm): List<StaffEditAddOnRow> =
        form.addOns.filter { it.addOnId.isNotBlank() && it.quantity.isNotBlank() }

    private fun parseDecimal(value: String?): Double? =
        value?.trim()?.takeIf { it.isNotEmpty() }?.toDoubleOrNull()

    private fun formatKg(value: Double): String {
        val rounded = Math.round(value * 100.0) / 100.0
        return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
    }
}
