package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.ClaimedOrderDto
import com.example.spindletrack_android.data.api.ReadyOrderDto
import com.example.spindletrack_android.data.api.ReadyOrdersResponse
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.api.StaffOrderSummaryDto
import com.example.spindletrack_android.data.api.StaffOrdersPageResponse
import com.example.spindletrack_android.data.orders.LaundryStage
import com.example.spindletrack_android.data.orders.OrderFormatters
import com.example.spindletrack_android.data.staff.StaffEditAddOnRow
import com.example.spindletrack_android.data.staff.StaffEditForm
import com.example.spindletrack_android.data.staff.StaffOrderRules
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class StaffOrderRulesTest {

    private fun order(
        code: String = "O-1001",
        stage: String = "WASHING",
        paymentStatus: String = "UNPAID",
        paymentTiming: String? = "PAY_NOW",
        preference: String? = null,
        serviceId: String = "svc-1",
        quantity: Double = 2.0
    ) = StaffOrderSummaryDto(
        id = code,
        orderCode = code,
        customerName = "Maria Santos",
        mobile = "09171234567",
        serviceId = serviceId,
        serviceName = "Wash and Fold",
        quantity = quantity,
        totalPrice = 150.0,
        stage = stage,
        paymentStatus = paymentStatus,
        paymentTiming = paymentTiming,
        paymentMethodPreference = preference,
        billingType = "PER_KG",
        unit = "kg",
        quantityUnit = "kg"
    )

    private fun service(
        id: String = "svc-1",
        active: Boolean = true,
        billingType: String = "PER_KG",
        price: Double = 25.0,
        capacityKg: Double? = null,
        minimumKg: Double? = null,
        unit: String = "kg"
    ) = ShopServiceDto(
        id = id,
        name = "Wash and Fold",
        pricePerUnit = price,
        unit = unit,
        active = active,
        billingType = billingType,
        capacityKg = capacityKg,
        minimumKg = minimumKg
    )

    @Test
    fun `money formatting matches en-PH PHP currency`() {
        assertEquals("₱1,234.50", OrderFormatters.formatPeso(1234.5))
        assertEquals("₱0.00", OrderFormatters.formatPeso(null))
        assertEquals("₱999,999.99", OrderFormatters.formatPeso(999999.99))
        assertEquals("Not yet paid", OrderFormatters.formatPaidAt(null))
        assertEquals(
            "Jan 2, 2026, 11:04:05 AM",
            OrderFormatters.formatPaidAt("2026-01-02T03:04:05Z")
        )
    }

    @Test
    fun `order quantity text mirrors website`() {
        assertEquals("Weight: 8.00 kg", OrderFormatters.formatOrderQuantity(8.0, "kg", "PER_KG"))
        assertEquals("Loads: 2.00 loads", OrderFormatters.formatOrderQuantity(2.0, "load", "PER_LOAD"))
        assertEquals("Loads: 1.00 load", OrderFormatters.formatOrderQuantity(1.0, "load", "PER_LOAD"))
        assertEquals("Pieces: 3.00 pieces", OrderFormatters.formatOrderQuantity(3.0, "piece", "PER_PIECE"))
        assertEquals("Flat rate", OrderFormatters.formatOrderQuantity(1.0, "flat", "FLAT"))
        assertEquals("N/A", OrderFormatters.formatOrderQuantity(null, "kg", "PER_KG"))
    }

    @Test
    fun `dashboard stats mirror website dashboard`() {
        val services = listOf(
            service(id = "s1", active = true),
            service(id = "s2", active = false),
            service(id = "s3", active = true)
        )
        val addOns = listOf(
            ShopAddOnDto(id = "a1", itemName = "Soap", active = true),
            ShopAddOnDto(id = "a2", itemName = "Fabcon", active = false)
        )
        val page = StaffOrdersPageResponse(
            content = (1..6).map { order(code = "O-$it") },
            totalElements = 17
        )
        val ready = ReadyOrdersResponse(
            unclaimed = listOf(
                ReadyOrderDto(id = "r1", orderCode = "O-1", totalPrice = 100.0),
                ReadyOrderDto(id = "r2", orderCode = "O-2", totalPrice = 200.0),
                ReadyOrderDto(id = "r3", orderCode = "O-3", totalPrice = 50.5, overdue = true)
            ),
            claimed = listOf(
                ClaimedOrderDto(id = "c1", orderCode = "O-4"),
                ClaimedOrderDto(id = "c2", orderCode = "O-5")
            )
        )

        val stats = StaffOrderRules.dashboardStats(services, addOns, page, ready)

        assertEquals(2, stats.activeServices)
        assertEquals(1, stats.activeAddOns)
        assertEquals(17L, stats.orderCount)
        assertEquals(3, stats.awaitingPickup)
        assertEquals(1, stats.overdueCount)
        assertEquals(2, stats.claimedCount)
        assertEquals(350.5, stats.queueValue, 0.0001)
        assertEquals(5, stats.recentOrders.size)
        assertEquals("O-1", stats.recentOrders.first().orderCode)
        assertEquals(3, stats.pickupQueue.size)
    }

    @Test
    fun `stage chips include all stages and sum only when every count is known`() {
        val known = StaffOrderRules.stageChips(
            mapOf(
                "RECEIVED" to 1L,
                "WASHING" to 2L,
                "DRYING" to 3L,
                "FOLDING" to 4L,
                "READY" to 5L,
                "CLAIMED" to 6L
            )
        )
        assertEquals(7, known.size)
        assertEquals("All", known.first().label)
        assertEquals(21L, known.first().count)
        assertEquals("Pending", known[1].label)
        assertEquals(LaundryStage.RECEIVED, known[1].stage)
        assertEquals("Claimed", known.last().label)

        val partial = StaffOrderRules.stageChips(mapOf("RECEIVED" to 1L, "WASHING" to null))
        assertNull(partial.first().count)
        assertEquals(1L, partial[1].count)
        assertNull(partial[2].count)
    }

    @Test
    fun `stage advance follows backend order and stops at claimed`() {
        assertEquals(LaundryStage.WASHING, StaffOrderRules.nextStage("RECEIVED"))
        assertEquals(LaundryStage.DRYING, StaffOrderRules.nextStage("WASHING"))
        assertEquals(LaundryStage.FOLDING, StaffOrderRules.nextStage("DRYING"))
        assertEquals(LaundryStage.READY, StaffOrderRules.nextStage("FOLDING"))
        assertEquals(LaundryStage.CLAIMED, StaffOrderRules.nextStage("READY"))
        assertNull(StaffOrderRules.nextStage("CLAIMED"))
        assertNull(StaffOrderRules.nextStage("CANCELLED"))
        assertNull(StaffOrderRules.nextStage(null))
    }

    @Test
    fun `effective stage prefers live override when present and falls back to REST`() {
        val restOrder = order(stage = "WASHING")

        assertEquals(
            "DRYING",
            StaffOrderRules.effectiveStage(restOrder, "DRYING")
        )
        assertEquals(
            "WASHING",
            StaffOrderRules.effectiveStage(restOrder, null)
        )
        assertEquals(
            "WASHING",
            StaffOrderRules.effectiveStage(restOrder, "   ")
        )
        assertEquals(
            "DRYING",
            StaffOrderRules.effectiveStage(order(stage = "WASHING"), " drying ")
        )
        assertEquals(
            "CLAIMED",
            StaffOrderRules.effectiveStage(order(stage = "CLAIMED"), null)
        )
        assertEquals("", StaffOrderRules.effectiveStage(null, null))
    }

    @Test
    fun `advance action uses live stage when it differs from REST`() {
        val restWashing = order(stage = "WASHING")
        assertEquals(
            LaundryStage.DRYING,
            StaffOrderRules.advanceAction(restWashing, false, false)!!.nextStage
        )
        assertEquals(
            LaundryStage.FOLDING,
            StaffOrderRules.advanceAction(restWashing, false, false, "DRYING")!!.nextStage
        )
        assertEquals(
            LaundryStage.CLAIMED,
            StaffOrderRules.advanceAction(
                order(stage = "WASHING", paymentStatus = "PAID"),
                false,
                false,
                "READY"
            )!!.nextStage
        )
    }

    @Test
    fun `advance label and payment requirement mirror website`() {
        val unpaidReady = order(stage = "READY", paymentStatus = "UNPAID")
        val blocked = StaffOrderRules.advanceAction(unpaidReady, isBusy = false, isCooldown = false)
        assertNotNull(blocked)
        assertEquals(LaundryStage.CLAIMED, blocked!!.nextStage)
        assertEquals("Payment required before claim", blocked.label)
        assertFalse(blocked.enabled)

        val paidReady = order(stage = "READY", paymentStatus = "PAID")
        val allowed = StaffOrderRules.advanceAction(paidReady, isBusy = false, isCooldown = false)
        assertEquals("Move to Claimed", allowed!!.label)
        assertTrue(allowed.enabled)

        val saving = StaffOrderRules.advanceAction(
            order(stage = "WASHING"),
            isBusy = true,
            isCooldown = false
        )
        assertEquals("Saving…", saving!!.label)
        assertFalse(saving.enabled)

        val cooling = StaffOrderRules.advanceAction(
            order(stage = "WASHING"),
            isBusy = false,
            isCooldown = true
        )
        assertFalse(cooling!!.enabled)

        assertNull(StaffOrderRules.advanceAction(order(stage = "CLAIMED"), false, false))
    }

    @Test
    fun `advance conflicts detect 409 stage changed`() {
        val conflict = HttpException(
            Response.error<Any>(
                409,
                "{\"message\":\"The order stage changed. Refresh before advancing it.\"}"
                    .toResponseBody("application/json".toMediaType())
            )
        )
        val badRequest = HttpException(
            Response.error<Any>(400, "{}".toResponseBody("application/json".toMediaType()))
        )
        assertTrue(StaffOrderRules.isStageConflict(conflict))
        assertFalse(StaffOrderRules.isStageConflict(badRequest))
        assertEquals(
            StaffOrderRules.ADVANCE_STAGE_CHANGED_MESSAGE,
            "The order stage changed. Refresh before advancing it."
        )
    }

    @Test
    fun `cash rules mirror website visibility`() {
        assertTrue(
            StaffOrderRules.mayRecordCashPayment(
                order(stage = "WASHING", paymentStatus = "UNPAID", paymentTiming = "PAY_NOW")
            )
        )
        assertFalse(
            StaffOrderRules.mayRecordCashPayment(
                order(stage = "WASHING", paymentStatus = "UNPAID", paymentTiming = "PAY_AT_CLAIM")
            )
        )
        assertTrue(
            StaffOrderRules.mayRecordCashPayment(
                order(stage = "READY", paymentStatus = "UNPAID", paymentTiming = "PAY_AT_CLAIM")
            )
        )
        assertFalse(
            StaffOrderRules.mayRecordCashPayment(
                order(stage = "READY", paymentStatus = "PAID", paymentTiming = "PAY_AT_CLAIM")
            )
        )
        assertFalse(
            StaffOrderRules.mayRecordCashPayment(
                order(stage = "CLAIMED", paymentStatus = "UNPAID", paymentTiming = "PAY_NOW")
            )
        )
        assertFalse(
            StaffOrderRules.mayRecordCashPayment(
                order(
                    stage = "READY",
                    paymentStatus = "UNPAID",
                    paymentTiming = "PAY_NOW",
                    preference = "ONLINE"
                )
            )
        )
        assertTrue(
            StaffOrderRules.mayRecordCashPayment(
                order(
                    stage = "READY",
                    paymentStatus = "UNPAID",
                    paymentTiming = "PAY_NOW",
                    preference = "CASH"
                )
            )
        )
        assertEquals(
            "Record cash payment instead",
            StaffOrderRules.cashActionLabel(order(paymentStatus = "PENDING"))
        )
        assertEquals(
            "Mark order O-1001 as paid in cash? This will archive and supersede the pending online link. This cannot be undone.",
            StaffOrderRules.cashConfirmationMessage(order(paymentStatus = "PENDING"))
        )
        assertEquals(
            "Mark order O-1001 as paid in cash? This cannot be undone.",
            StaffOrderRules.cashConfirmationMessage(order())
        )
    }

    @Test
    fun `edit and delete locks mirror website messages`() {
        assertEquals(
            StaffOrderRules.LOCK_CLAIMED,
            StaffOrderRules.lockReason(order(stage = "CLAIMED"))
        )
        assertEquals(
            StaffOrderRules.LOCK_PENDING,
            StaffOrderRules.lockReason(order(paymentStatus = "PENDING"))
        )
        assertEquals(
            StaffOrderRules.LOCK_PAID,
            StaffOrderRules.lockReason(order(paymentStatus = "PAID"))
        )
        assertEquals("", StaffOrderRules.lockReason(order()))

        val availability = StaffOrderRules.actionAvailability(order(paymentStatus = "PAID"))
        assertFalse(availability.canEdit)
        assertFalse(availability.canDelete)
        assertEquals(StaffOrderRules.LOCK_PAID, availability.lockReason)

        val open = StaffOrderRules.actionAvailability(order())
        assertTrue(open.canEdit)
        assertTrue(open.canDelete)
        assertEquals("", open.lockReason)

        assertEquals(
            "Order O-1001 will be hidden from staff, owner, customer lists and reports. " +
                "Its payment and history records are kept. This cannot be undone.",
            StaffOrderRules.deleteOrderMessage("O-1001")
        )
        assertEquals("also hidden", StaffOrderRules.buildDeleteReason("  also hidden  "))
        assertNull(StaffOrderRules.buildDeleteReason("   "))
        assertEquals(300, StaffOrderRules.buildDeleteReason("x".repeat(350))!!.length)
    }

    @Test
    fun `edit validation enforces backend quantity and mobile rules`() {
        val svc = service()
        val base = StaffEditForm(
            customerName = "Maria Santos",
            mobile = "0917 123 4567",
            serviceId = "svc-1",
            quantity = "2.5",
            notes = "  gentle  "
        )
        val valid = StaffOrderRules.validateEdit(base, svc, order())
        assertTrue(valid.errorMessage, valid.isValid)
        assertEquals(62.5, valid.estimate.serviceSubtotal, 0.0001)
        assertEquals(2.5, valid.estimate.billedQuantity, 0.0001)
        val payload = valid.payload!!
        assertEquals("gentle", payload.notes)
        assertEquals("0917 123 4567", payload.mobile)
        assertEquals(2.5, payload.quantity, 0.0001)
        assertNull(payload.actualWeightKg)

        val blankName = StaffOrderRules.validateEdit(base.copy(customerName = "  "), svc, order())
        assertFalse(blankName.isValid)
        assertEquals("Customer name is required.", blankName.errorMessage)

        val shortMobile = StaffOrderRules.validateEdit(base.copy(mobile = "12345"), svc, order())
        assertFalse(shortMobile.isValid)
        assertEquals("Enter a valid mobile number with 7 to 15 digits.", shortMobile.errorMessage)

        val tooManyDecimals = StaffOrderRules.validateEdit(base.copy(quantity = "2.555"), svc, order())
        assertFalse(tooManyDecimals.isValid)
        assertEquals(
            "Kilos must be greater than 0 and no more than 999.99, with at most 2 decimal places.",
            tooManyDecimals.errorMessage
        )

        val missingService = StaffOrderRules.validateEdit(base, null, order())
        assertFalse(missingService.isValid)
        assertEquals("Select a service.", missingService.errorMessage)
    }

    @Test
    fun `edit validation applies minimum weight and add-on estimate`() {
        val svc = service(minimumKg = 3.0, price = 25.0)
        val addOn = ShopAddOnDto(id = "a1", itemName = "Soap", addOnPrice = 10.5, active = true)
        val form = StaffEditForm(
            customerName = "Maria Santos",
            mobile = "09171234567",
            serviceId = "svc-1",
            quantity = "2",
            addOns = listOf(StaffEditAddOnRow("a1", "2"), StaffEditAddOnRow("", "1"))
        )
        val result = StaffOrderRules.validateEdit(form, svc, order(), listOf(addOn))
        assertTrue(result.errorMessage, result.isValid)
        assertEquals(3.0, result.estimate.billedQuantity, 0.0001)
        assertEquals(75.0, result.estimate.serviceSubtotal, 0.0001)
        assertEquals(21.0, result.estimate.addOnsSubtotal, 0.0001)
        assertEquals(96.0, result.estimate.total, 0.0001)
        val addedPayload = result.payload!!
        assertEquals(1, addedPayload.addOns.size)
        assertEquals("a1", addedPayload.addOns.first().addOnId)
        assertEquals(2, addedPayload.addOns.first().quantity)
    }

    @Test
    fun `flat rate always submits fixed quantity one`() {
        val svc = service(billingType = "FLAT", price = 150.0, unit = "flat")
        val form = StaffEditForm(
            customerName = "Maria Santos",
            mobile = "09171234567",
            serviceId = "svc-1",
            quantity = "5"
        )
        val result = StaffOrderRules.validateEdit(form, svc, order())
        assertTrue(result.errorMessage, result.isValid)
        assertEquals(1.0, result.payload!!.quantity, 0.0001)
        assertEquals(150.0, result.estimate.total, 0.0001)
    }

    @Test
    fun `per load capacity and actual weight`() {
        val svc = service(billingType = "PER_LOAD", price = 120.0, capacityKg = 8.0)
        val form = StaffEditForm(
            customerName = "Maria Santos",
            mobile = "09171234567",
            serviceId = "svc-1",
            quantity = "2",
            actualWeightKg = "17"
        )
        val exceeded = StaffOrderRules.validateEdit(form, svc, order())
        assertFalse(exceeded.isValid)
        assertEquals(16, exceeded.capacityExceededMessage?.let {
            Regex("\\((\\d+) kg\\)").find(it)?.groupValues?.get(1)?.toInt()
        })
        assertEquals(
            "Actual weight exceeds the selected service's combined load capacity.",
            exceeded.errorMessage
        )

        val ok = StaffOrderRules.validateEdit(form.copy(actualWeightKg = "15.5"), svc, order())
        assertTrue(ok.errorMessage, ok.isValid)
        assertEquals(15.5, ok.payload!!.actualWeightKg!!, 0.0001)
        assertEquals(240.0, ok.estimate.total, 0.0001)

        val fractionalLoads = StaffOrderRules.validateEdit(
            StaffEditForm(
                customerName = "Maria Santos",
                mobile = "09171234567",
                serviceId = "svc-1",
                quantity = "2.5"
            ),
            svc,
            order()
        )
        assertFalse(fractionalLoads.isValid)
        assertEquals("Number of loads and pieces must be a whole number.", fractionalLoads.errorMessage)
    }

    @Test
    fun `inactive service and bad add-on quantity block submit`() {
        val inactive = service(active = false)
        val form = StaffEditForm(
            customerName = "Maria Santos",
            mobile = "09171234567",
            serviceId = "svc-1",
            quantity = "2"
        )
        val blocked = StaffOrderRules.validateEdit(form, inactive, order())
        assertFalse(blocked.isValid)
        assertTrue(blocked.serviceInactive)
        assertEquals("The current service is inactive. Choose an active service to save.", blocked.errorMessage)

        val badAddOn = StaffOrderRules.validateEdit(
            form.copy(addOns = listOf(StaffEditAddOnRow("a1", "0"))),
            service(),
            order()
        )
        assertFalse(badAddOn.isValid)
        assertEquals("Each add-on needs a valid ID and quantity from 1 to 999.", badAddOn.errorMessage)
    }

    @Test
    fun `quantity rules match website labels`() {
        assertEquals("Number of loads", StaffOrderRules.quantityRule(service(billingType = "PER_LOAD")).label)
        assertEquals("Number of pieces", StaffOrderRules.quantityRule(service(billingType = "PER_PIECE")).label)
        assertEquals("Weight (kg)", StaffOrderRules.quantityRule(service(billingType = "PER_KG")).label)
        assertEquals("Flat rate", StaffOrderRules.quantityRule(service(billingType = "FLAT")).label)
        assertEquals(1.0, StaffOrderRules.quantityRule(service(billingType = "FLAT")).fixedQuantity!!, 0.0)
    }
}
