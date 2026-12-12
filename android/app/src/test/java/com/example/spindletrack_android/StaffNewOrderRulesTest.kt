package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.CheckoutDraftDto
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.staff.StaffCheckoutDraftView
import com.example.spindletrack_android.data.staff.StaffEditAddOnRow
import com.example.spindletrack_android.data.staff.StaffNewOrderForm
import com.example.spindletrack_android.data.staff.StaffNewOrderRules
import com.example.spindletrack_android.data.staff.StaffOrderRules
import com.example.spindletrack_android.data.staff.StaffRequestIdHolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StaffNewOrderRulesTest {

    private fun service(
        id: String = "svc-kg",
        billingType: String = "PER_KG",
        price: Double = 25.0,
        capacityKg: Double? = null,
        minimumKg: Double? = null,
        active: Boolean = true
    ) = ShopServiceDto(
        id = id,
        name = "Wash and Fold",
        pricePerUnit = price,
        unit = "kg",
        active = active,
        billingType = billingType,
        capacityKg = capacityKg,
        minimumKg = minimumKg
    )

    private fun addOn(id: String = "add-1", price: Double = 10.0) = ShopAddOnDto(
        id = id,
        itemName = "Detergent",
        unit = "pcs",
        addOnPrice = price,
        active = true
    )

    private fun form(
        name: String = "Maria Santos",
        mobile: String = "09171234567",
        serviceId: String = "svc-kg",
        quantity: String = "2",
        actualWeight: String = "",
        addOns: List<StaffEditAddOnRow> = emptyList(),
        notes: String = "",
        lookupEmail: String = "",
        attachedEmail: String = "",
        method: String = "CASH",
        timing: String = "PAY_AT_CLAIM"
    ) = StaffNewOrderForm(
        customerName = name,
        mobile = mobile,
        serviceId = serviceId,
        quantity = quantity,
        actualWeightKg = actualWeight,
        addOns = addOns,
        notes = notes,
        lookupEmail = lookupEmail,
        attachedEmail = attachedEmail,
        paymentMethodPreference = method,
        paymentTiming = timing
    )

    @Test
    fun `step one requires name and mobile and attachment when a verified customer was found`() {
        assertEquals(
            StaffNewOrderRules.STEP1_ERROR,
            StaffNewOrderRules.stepError(1, form(name = ""), service(), hasCandidate = false)
        )
        assertEquals(
            StaffNewOrderRules.STEP1_ERROR,
            StaffNewOrderRules.stepError(1, form(mobile = ""), service(), hasCandidate = false)
        )
        assertEquals(
            StaffNewOrderRules.STEP1_ATTACH_ERROR,
            StaffNewOrderRules.stepError(1, form(lookupEmail = "a@b.co"), service(), hasCandidate = true)
        )
        assertNull(
            StaffNewOrderRules.stepError(
                1,
                form(attachedEmail = "a@b.co"),
                service(),
                hasCandidate = false
            )
        )
    }

    @Test
    fun `step two validates the quantity by billing type`() {
        assertNull(StaffNewOrderRules.stepError(2, form(), service(), false))
        assertEquals(
            StaffNewOrderRules.STEP2_ERROR,
            StaffNewOrderRules.stepError(2, form(quantity = ""), service(), false)
        )
        assertEquals(
            StaffNewOrderRules.STEP2_ERROR,
            StaffNewOrderRules.stepError(2, form(quantity = "0"), service(), false)
        )
        assertEquals(
            StaffNewOrderRules.STEP2_ERROR,
            StaffNewOrderRules.stepError(2, form(quantity = "1.234"), service(), false)
        )
        assertEquals(
            StaffNewOrderRules.STEP2_ERROR,
            StaffNewOrderRules.stepError(2, form(quantity = "1.5"), service(billingType = "PER_LOAD"), false)
        )
        assertNull(
            StaffNewOrderRules.stepError(
                2,
                form(serviceId = "svc-flat", quantity = ""),
                service(id = "svc-flat", billingType = "FLAT"),
                false
            )
        )
    }

    @Test
    fun `step three validates add-on quantities between 1 and 999`() {
        assertNull(StaffNewOrderRules.stepError(3, form(), service(), false))
        assertEquals(
            StaffNewOrderRules.STEP3_ERROR,
            StaffNewOrderRules.stepError(
                3,
                form(addOns = listOf(StaffEditAddOnRow("add-1", "0"))),
                service(),
                false
            )
        )
        assertEquals(
            StaffNewOrderRules.STEP3_ERROR,
            StaffNewOrderRules.stepError(
                3,
                form(addOns = listOf(StaffEditAddOnRow("add-1", "1000"))),
                service(),
                false
            )
        )
        assertNull(
            StaffNewOrderRules.stepError(
                3,
                form(addOns = listOf(StaffEditAddOnRow("add-1", "999"))),
                service(),
                false
            )
        )
    }

    @Test
    fun `submission requires a payment method and a linked customer for online pay now`() {
        assertEquals(
            StaffNewOrderRules.PAYMENT_ERROR,
            StaffNewOrderRules.submissionError(form(method = ""), service(), false)
        )
        assertEquals(
            StaffNewOrderRules.DRAFT_NEEDS_CUSTOMER_ERROR,
            StaffNewOrderRules.submissionError(
                form(method = "ONLINE", timing = "PAY_NOW"),
                service(),
                false
            )
        )
        assertNull(
            StaffNewOrderRules.submissionError(
                form(method = "ONLINE", timing = "PAY_NOW", attachedEmail = "a@b.co"),
                service(),
                false
            )
        )
        assertNull(
            StaffNewOrderRules.submissionError(
                form(method = "ONLINE", timing = "PAY_AT_CLAIM"),
                service(),
                false
            )
        )
        assertEquals(
            StaffNewOrderRules.PAYMENT_ERROR,
            StaffNewOrderRules.submissionError(form(method = "PAYPAL"), service(), false)
        )
    }

    @Test
    fun `submission rejects short and long mobile numbers`() {
        assertEquals(
            "Enter a valid mobile number with 7 to 15 digits.",
            StaffNewOrderRules.submissionError(form(mobile = "123456"), service(), false)
        )
        assertEquals(
            "Enter a valid mobile number with 7 to 15 digits.",
            StaffNewOrderRules.submissionError(form(mobile = "+63 (917) 123-4567-8901"), service(), false)
        )
        assertNull(
            StaffNewOrderRules.submissionError(form(mobile = "+63 917 123 4567"), service(), false)
        )
    }

    @Test
    fun `estimate matches the server pricing rules`() {
        val estimate = StaffNewOrderRules.estimate(
            form(quantity = "2.35", addOns = listOf(StaffEditAddOnRow("add-1", "2"))),
            service(price = 30.0),
            listOf(addOn("add-1", 10.0))
        )
        assertEquals(70.5, estimate.serviceSubtotal, 0.001)
        assertEquals(20.0, estimate.addOnsSubtotal, 0.001)
        assertEquals(90.5, estimate.total, 0.001)
        assertEquals(2.35, estimate.billedQuantity, 0.001)
        assertEquals(1, estimate.addOnLines.size)
        assertEquals(20.0, estimate.addOnLines.first().lineTotal, 0.001)
    }

    @Test
    fun `minimum kilograms raise the billed quantity for per kilogram services`() {
        val form = form(quantity = "1")
        val estimate = StaffNewOrderRules.estimate(form, service(price = 20.0, minimumKg = 3.0), emptyList())
        assertEquals(3.0, estimate.billedQuantity, 0.001)
        assertEquals(60.0, estimate.total, 0.001)
        assertTrue(
            StaffNewOrderRules.billedAsMinimum(form, service(price = 20.0, minimumKg = 3.0), estimate)
        )
        assertFalse(
            StaffNewOrderRules.billedAsMinimum(form, service(price = 20.0), estimate)
        )
    }

    @Test
    fun `flat rate services always bill a single unit`() {
        val estimate = StaffNewOrderRules.estimate(
            form(serviceId = "svc-flat", quantity = ""),
            service(id = "svc-flat", billingType = "FLAT", price = 150.0),
            emptyList()
        )
        assertEquals(150.0, estimate.total, 0.001)
        assertEquals(1.0, estimate.billedQuantity, 0.001)
    }

    @Test
    fun `actual weight above the combined load capacity is rejected`() {
        val loadService = service(billingType = "PER_LOAD", capacityKg = 8.0)
        val exceeded = form(quantity = "2", actualWeight = "17")
        assertTrue(StaffNewOrderRules.capacityExceeded(loadService, exceeded))
        assertNotNull(StaffNewOrderRules.capacityMessage(loadService, exceeded))
        assertFalse(
            StaffNewOrderRules.capacityExceeded(loadService, form(quantity = "2", actualWeight = "16"))
        )
        assertEquals(
            "Actual weight exceeds the selected service's combined load capacity.",
            StaffNewOrderRules.submissionError(exceeded, loadService, false)
        )
    }

    @Test
    fun `draft state mapping mirrors the website copy and flags`() {
        val awaiting = StaffNewOrderRules.checkoutDraftView(CheckoutDraftDto(id = "d1"))
        assertEquals("AWAITING_PAYMENT", awaiting.status)
        assertEquals("Waiting for payment", awaiting.label)
        assertFalse(awaiting.paid)
        assertFalse(awaiting.cancelled)
        assertTrue(awaiting.canRefresh)
        assertTrue(awaiting.canCancel)
        assertFalse(awaiting.showStartAnother)
        assertFalse(awaiting.showCreateAnother)

        val paying = StaffNewOrderRules.checkoutDraftView(
            CheckoutDraftDto(id = "d1", status = "PAYMENT_PENDING")
        )
        assertEquals("Customer is paying", paying.label)

        val paid = StaffNewOrderRules.checkoutDraftView(CheckoutDraftDto(id = "d1", status = "PAID"))
        assertTrue(paid.paid)
        assertTrue(paid.canRefresh)
        assertFalse(paid.canCancel)
        assertTrue(paid.showStartAnother)
        assertEquals("Paid", paid.label)

        val cancelled = StaffNewOrderRules.checkoutDraftView(
            CheckoutDraftDto(id = "d1", status = "CANCELLED")
        )
        assertTrue(cancelled.cancelled)
        assertFalse(cancelled.canRefresh)
        assertTrue(cancelled.showCreateAnother)
        assertEquals("Cancelled", cancelled.label)

        val expired = StaffNewOrderRules.checkoutDraftView(
            CheckoutDraftDto(id = "d1", status = "EXPIRED")
        )
        assertTrue(expired.cancelled)
        assertEquals("Expired", expired.label)
    }

    @Test
    fun `only awaiting payment pending and paid drafts stay live`() {
        assertTrue(StaffNewOrderRules.isActiveStatus("AWAITING_PAYMENT"))
        assertTrue(StaffNewOrderRules.isActiveStatus("payment_pending"))
        assertTrue(StaffNewOrderRules.isActiveStatus("PAID"))
        assertFalse(StaffNewOrderRules.isActiveStatus("CANCELLED"))
        assertFalse(StaffNewOrderRules.isActiveStatus("EXPIRED"))
        assertFalse(StaffNewOrderRules.isActiveStatus(null))
    }

    @Test
    fun `client request id is reused until the fingerprint changes`() {
        var generated = 0
        val holder = StaffRequestIdHolder { "id-${++generated}" }
        val first = holder.idFor("fingerprint-a")
        assertEquals("id-1", first)
        assertEquals(first, holder.idFor("fingerprint-a"))
        val second = holder.idFor("fingerprint-b")
        assertEquals("id-2", second)
        assertNotEquals(first, second)
        holder.reset()
        assertEquals("id-3", holder.idFor("fingerprint-a"))
    }

    @Test
    fun `fingerprint changes with order details`() {
        val base = StaffNewOrderRules.fingerprint(form(), service())
        assertEquals(base, StaffNewOrderRules.fingerprint(form(), service()))
        assertNotEquals(base, StaffNewOrderRules.fingerprint(form(quantity = "3"), service()))
        assertNotEquals(base, StaffNewOrderRules.fingerprint(form(notes = "Ring bell"), service()))
        assertNotEquals(
            base,
            StaffNewOrderRules.fingerprint(form(method = "ONLINE", timing = "PAY_NOW"), service())
        )
    }

    @Test
    fun `payload resolves flat quantities and only sends actual weight for load billing`() {
        val flat = StaffNewOrderRules.buildPayload(
            form(serviceId = "svc-flat", quantity = "", method = "cash", timing = "pay_at_claim"),
            service(id = "svc-flat", billingType = "FLAT", price = 150.0),
            "request-1"
        )
        assertNotNull(flat)
        assertEquals(1.0, flat!!.quantity, 0.001)
        assertEquals("CASH", flat.paymentMethodPreference)
        assertEquals("PAY_AT_CLAIM", flat.paymentTiming)
        assertNull(flat.actualWeightKg)
        assertNull(flat.customerEmail)
        assertEquals("request-1", flat.clientRequestId)

        val load = StaffNewOrderRules.buildPayload(
            form(serviceId = "svc-load", quantity = "2", actualWeight = "14.5"),
            service(id = "svc-load", billingType = "PER_LOAD", capacityKg = 8.0),
            "request-2"
        )
        assertEquals(14.5, load!!.actualWeightKg!!, 0.001)

        val linked = StaffNewOrderRules.buildPayload(
            form(attachedEmail = "maria@example.com"),
            service(),
            "request-3"
        )
        assertEquals("maria@example.com", linked!!.customerEmail)

        assertNull(StaffNewOrderRules.buildPayload(form(), null, "request-4"))
    }

    @Test
    fun `add-on rows without an item are ignored in pricing and payloads`() {
        val empty = StaffEditAddOnRow()
        val estimate = StaffNewOrderRules.estimate(
            form(addOns = listOf(empty)),
            service(),
            listOf(addOn())
        )
        assertTrue(estimate.addOnLines.isEmpty())
        val payload = StaffNewOrderRules.buildPayload(
            form(addOns = listOf(empty)),
            service(),
            "request-5"
        )
        assertTrue(payload!!.addOns.isEmpty())
    }

    @Test
    fun `form dirtiness ignores the payment selection`() {
        assertFalse(StaffNewOrderForm().isDirty)
        assertFalse(StaffNewOrderForm(paymentMethodPreference = "ONLINE").isDirty)
        assertTrue(StaffNewOrderForm(customerName = "Maria").isDirty)
        assertTrue(StaffNewOrderForm(attachedEmail = "a@b.co").isDirty)
    }

    @Test
    fun `online pay now is the only checkout draft flow`() {
        assertTrue(form(method = "ONLINE", timing = "PAY_NOW").draftFlow)
        assertTrue(form(method = "online", timing = "pay_now").draftFlow)
        assertFalse(form(method = "ONLINE", timing = "PAY_AT_CLAIM").draftFlow)
        assertFalse(form(method = "CASH", timing = "PAY_NOW").draftFlow)
    }

    @Test
    fun `quantity rules resolve aliases through the shared order rules`() {
        assertEquals("PER_KG", StaffOrderRules.quantityRule(service()).billingType)
        assertEquals("PER_LOAD", StaffOrderRules.quantityRule(service(billingType = "load")).billingType)
        assertEquals("FLAT", StaffOrderRules.quantityRule(service(billingType = "FLAT")).billingType)
        assertEquals("PER_PIECE", StaffOrderRules.quantityRule(service(billingType = "piece")).billingType)
    }
}
