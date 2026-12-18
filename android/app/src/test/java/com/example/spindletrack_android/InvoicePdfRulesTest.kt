package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.ApiErrorResponse
import com.example.spindletrack_android.data.api.OrderAddOnLine
import com.example.spindletrack_android.data.api.OrderInvoice
import com.example.spindletrack_android.data.api.ServiceSnapshot
import com.example.spindletrack_android.data.api.SessionJson
import com.example.spindletrack_android.data.api.WebsiteApiErrorMapper
import com.example.spindletrack_android.data.orders.InvoiceActionException
import com.example.spindletrack_android.data.orders.InvoicePdfRules
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class InvoicePdfRulesTest {

    private fun httpError(status: Int, body: String? = null): HttpException {
        val responseBody = (body ?: "").toResponseBody("application/json".toMediaType())
        return HttpException(Response.error<Any>(status, responseBody))
    }

    private fun errorBody(message: String?, code: String? = null): String {
        val payload = ApiErrorResponse(message = message, code = code)
        return SessionJson.json.encodeToString(ApiErrorResponse.serializer(), payload)
    }

    @Test
    fun `eligibility requires a paid order and an invoice like backend`() {
        val invoice = OrderInvoice()
        assertTrue(InvoicePdfRules.isEligible("PAID", invoice))
        assertTrue(InvoicePdfRules.isEligible(" paid ", invoice))
        assertFalse(InvoicePdfRules.isEligible("UNPAID", invoice))
        assertFalse(InvoicePdfRules.isEligible("PENDING", invoice))
        assertFalse(InvoicePdfRules.isEligible(null, invoice))
        assertFalse(InvoicePdfRules.isEligible("PAID", null))
    }

    @Test
    fun `ascii sanitization mirrors website replacements and stripping`() {
        assertEquals(
            "PHP 1,234.50 - test-'x'\"y\"... Caf",
            InvoicePdfRules.ascii("₱1,234.50 – test—‘x’“y”… Café")
        )
        assertEquals("", InvoicePdfRules.ascii(null))
        assertEquals("plain", InvoicePdfRules.ascii("plain"))
    }

    @Test
    fun `money formats PHP amounts and fallbacks like website PDF`() {
        assertEquals("PHP 0.00", InvoicePdfRules.money(null))
        assertEquals("PHP 0.00", InvoicePdfRules.money(0.0))
        assertEquals("PHP 50.00", InvoicePdfRules.money(50.0))
        assertEquals("PHP 1,234.50", InvoicePdfRules.money(1234.5))
        assertEquals("PHP 1,000,000.00", InvoicePdfRules.money(1000000.0))
        assertEquals("-", InvoicePdfRules.money(Double.NaN))
        assertEquals("-", InvoicePdfRules.money(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `filename sanitization matches website download name`() {
        assertEquals("Invoice-O-000123.pdf", InvoicePdfRules.fileName("O-000123"))
        assertEquals("Invoice-INV123.pdf", InvoicePdfRules.fileName(" INV 12/3 "))
        assertEquals("Invoice-abc-123.pdf", InvoicePdfRules.fileName("abc-123"))
        assertEquals("Invoice-AB.pdf", InvoicePdfRules.fileName("A_B"))
        assertEquals("Invoice-order.pdf", InvoicePdfRules.fileName(null))
        assertEquals("Invoice-order.pdf", InvoicePdfRules.fileName(""))
        assertEquals("Invoice-order.pdf", InvoicePdfRules.fileName("é"))
        assertEquals("Invoice-PHP.pdf", InvoicePdfRules.fileName("₱é"))
    }

    @Test
    fun `billing type labels and line quantities match website`() {
        assertEquals("PER_KG", InvoicePdfRules.normalizeBillingType("kg"))
        assertEquals("PER_LOAD", InvoicePdfRules.normalizeBillingType("load"))
        assertEquals("PER_PIECE", InvoicePdfRules.normalizeBillingType("piece"))
        assertEquals("FLAT", InvoicePdfRules.normalizeBillingType("flat"))
        assertEquals("PER_KG", InvoicePdfRules.normalizeBillingType("unknown"))
        assertEquals("PER_KG", InvoicePdfRules.normalizeBillingType(null))
        assertEquals("Per kg", InvoicePdfRules.billingTypeBadgeLabel("PER_KG"))
        assertEquals("Per load", InvoicePdfRules.billingTypeBadgeLabel("PER_LOAD"))
        assertEquals("Per piece", InvoicePdfRules.billingTypeBadgeLabel("PER_PIECE"))
        assertEquals("Flat rate", InvoicePdfRules.billingTypeBadgeLabel("FLAT"))

        assertEquals("Flat rate", InvoicePdfRules.formatLineQuantity("FLAT", null, null))
        assertEquals("N/A", InvoicePdfRules.formatLineQuantity("PER_KG", null, "kg"))
        assertEquals("N/A", InvoicePdfRules.formatLineQuantity("PER_KG", 0.0, "kg"))
        assertEquals("N/A", InvoicePdfRules.formatLineQuantity("PER_KG", -1.0, "kg"))
        assertEquals("2.50 kg", InvoicePdfRules.formatLineQuantity("PER_KG", 2.5, "kg"))
        assertEquals("2.50 kg", InvoicePdfRules.formatLineQuantity("PER_KG", 2.5, null))
        assertEquals("2.50 bag", InvoicePdfRules.formatLineQuantity("PER_KG", 2.5, "bag"))
        assertEquals("1 load", InvoicePdfRules.formatLineQuantity("PER_LOAD", 1.0, "load"))
        assertEquals("2 loads", InvoicePdfRules.formatLineQuantity("PER_LOAD", 2.0, "load"))
        assertEquals("1.50 loads", InvoicePdfRules.formatLineQuantity("PER_LOAD", 1.5, "load"))
        assertEquals("1 piece", InvoicePdfRules.formatLineQuantity("PER_PIECE", 1.0, "piece"))
        assertEquals("2 pieces", InvoicePdfRules.formatLineQuantity("PER_PIECE", 2.0, "piece"))
        assertEquals("2.25 pieces", InvoicePdfRules.formatLineQuantity("PER_PIECE", 2.25, "piece"))
    }

    @Test
    fun `capacity minimum and actual weight labels match website PDF`() {
        assertEquals("~5 kg / load", InvoicePdfRules.capacityLabel(5.0))
        assertEquals("~5.5 kg / load", InvoicePdfRules.capacityLabel(5.5))
        assertEquals("—", InvoicePdfRules.capacityLabel(null))
        assertEquals("—", InvoicePdfRules.capacityLabel(0.0))
        assertEquals("Min. 3 kg", InvoicePdfRules.minimumLabel(3.0))
        assertEquals("Min. 2.5 kg", InvoicePdfRules.minimumLabel(2.5))
        assertEquals("—", InvoicePdfRules.minimumLabel(null))
        assertEquals("Actual weight: 2.00 kg", InvoicePdfRules.formatActualWeight(2.0))
        assertEquals("Actual weight: 4.25 kg", InvoicePdfRules.formatActualWeight(4.25))
        assertEquals("", InvoicePdfRules.formatActualWeight(null))
        assertEquals("", InvoicePdfRules.formatActualWeight(0.0))
    }

    @Test
    fun `wrap applies ascii and wraps words at the website width`() {
        assertEquals(listOf("one two", "three", "four"), InvoicePdfRules.wrap("one two three four", 7))
        assertEquals(listOf("a b"), InvoicePdfRules.wrap("  a   b  ", 10))
        assertEquals(listOf("abcdefghijkl", "mn"), InvoicePdfRules.wrap("abcdefghijkl mn", 5))
        assertEquals(listOf("PHP 1 2"), InvoicePdfRules.wrap("₱1 2", 10))
        assertEquals(listOf(""), InvoicePdfRules.wrap(null, 46))
        assertEquals(listOf(""), InvoicePdfRules.wrap("   ", 46))
    }

    @Test
    fun `full invoice maps to the same PDF content as website generator`() {
        val invoice = OrderInvoice(
            shopName = "Sparkle Laundry",
            shopContactNumber = "09171234567",
            orderCode = "O-000123",
            createdAt = "2026-12-19T02:15:00Z",
            customerName = "Maria Santos",
            service = ServiceSnapshot(
                name = "Wash and fold",
                category = "Washing",
                billingType = "PER_KG",
                unitPrice = 50.0,
                capacityKg = null,
                minimumKg = 3.0
            ),
            quantity = 2.0,
            quantityUnit = "kg",
            actualWeightKg = 2.0,
            billedWeightKg = 3.0,
            addOns = listOf(
                OrderAddOnLine(
                    name = "Extra rinse",
                    unit = "load",
                    unitPrice = 20.0,
                    quantity = 2,
                    lineTotal = 40.0
                )
            ),
            serviceSubtotal = 150.0,
            addOnsSubtotal = 40.0,
            total = 190.0,
            paymentMethod = "PAYPAL",
            paymentStatus = "PAID",
            paidAt = "2026-12-19T02:15:30Z"
        )

        val content = InvoicePdfRules.buildContent(invoice)
        assertEquals("Sparkle Laundry", content.shopName)
        assertEquals("O-000123", content.orderCode)
        assertEquals("09171234567", content.shopContactNumber)
        assertEquals("Dec 19, 2026, 10:15 AM", content.created)
        assertEquals("Maria Santos", content.customerName)
        assertEquals("Invoice-O-000123.pdf", content.fileName)
        assertEquals(2, content.lines.size)

        val serviceLine = content.lines[0]
        assertEquals(
            listOf(
                "Wash and fold",
                "Washing - Per kg - Min. 3 kg",
                "Actual 2 kg, billed as 3 kg (minimum)"
            ),
            serviceLine.description
        )
        assertEquals("3.00 kg", serviceLine.qty)
        assertEquals("PHP 50.00", serviceLine.unitPrice)
        assertEquals("PHP 150.00", serviceLine.amount)

        val addOnLine = content.lines[1]
        assertEquals(listOf("Extra rinse", "Add-on - per load"), addOnLine.description)
        assertEquals("2 load", addOnLine.qty)
        assertEquals("PHP 20.00", addOnLine.unitPrice)
        assertEquals("PHP 40.00", addOnLine.amount)

        assertEquals("PHP 150.00", content.serviceSubtotal)
        assertEquals("PHP 40.00", content.addOnsSubtotal)
        assertEquals("PHP 190.00", content.total)
        assertEquals("Online payment (PayPal)", content.paymentMethod)
        assertEquals("Paid", content.paymentStatus)
        assertEquals("Dec 19, 2026, 10:15:30 AM", content.timePaid)
    }

    @Test
    fun `minimal invoice falls back like website PDF`() {
        val content = InvoicePdfRules.buildContent(
            OrderInvoice(
                shopName = null,
                shopContactNumber = null,
                orderCode = null,
                createdAt = null,
                customerName = "",
                service = null,
                quantity = 2.5,
                quantityUnit = null,
                actualWeightKg = null,
                billedWeightKg = null,
                addOns = emptyList(),
                serviceSubtotal = null,
                addOnsSubtotal = null,
                total = null,
                paymentMethod = null,
                paymentStatus = null,
                paidAt = null
            )
        )

        assertEquals("Laundry shop", content.shopName)
        assertEquals("", content.orderCode)
        assertNull(content.shopContactNumber)
        assertEquals("-", content.created)
        assertEquals("Customer", content.customerName)
        assertEquals("Invoice-order.pdf", content.fileName)
        assertEquals(1, content.lines.size)
        assertEquals(listOf("Laundry service", "Other - Per kg"), content.lines[0].description)
        assertEquals("2.50 kg", content.lines[0].qty)
        assertEquals("-", content.lines[0].unitPrice)
        assertEquals("PHP 0.00", content.lines[0].amount)
        assertEquals("PHP 0.00", content.serviceSubtotal)
        assertEquals("PHP 0.00", content.addOnsSubtotal)
        assertEquals("PHP 0.00", content.total)
        assertEquals("Not specified", content.paymentMethod)
        assertEquals("Unpaid", content.paymentStatus)
        assertEquals("Not yet paid", content.timePaid)
    }

    @Test
    fun `per load invoice maps capacity actual weight and pending status`() {
        val content = InvoicePdfRules.buildContent(
            OrderInvoice(
                shopName = "Café Wash",
                shopContactNumber = "",
                orderCode = "O-000200",
                createdAt = "2026-12-19T02:15:00Z",
                customerName = "Juan",
                service = ServiceSnapshot(
                    name = "",
                    category = "",
                    billingType = "PER_LOAD",
                    unitPrice = null,
                    capacityKg = 5.5,
                    minimumKg = null
                ),
                quantity = 2.0,
                quantityUnit = "load",
                actualWeightKg = 4.25,
                billedWeightKg = null,
                addOns = emptyList(),
                serviceSubtotal = 100.0,
                addOnsSubtotal = 0.0,
                total = 100.0,
                paymentMethod = "CASH",
                paymentStatus = "PENDING",
                paidAt = "2026-12-19T02:15:30Z"
            )
        )

        assertEquals("Caf Wash", content.shopName)
        assertNull(content.shopContactNumber)
        assertEquals(
            listOf(
                "Laundry service",
                "Other - Per load - ~5.5 kg / load",
                "Actual weight: 4.25 kg (not billed)"
            ),
            content.lines[0].description
        )
        assertEquals("2 loads", content.lines[0].qty)
        assertEquals("-", content.lines[0].unitPrice)
        assertEquals("Cash", content.paymentMethod)
        assertEquals("Pending online", content.paymentStatus)
        assertEquals("Not yet paid", content.timePaid)
    }

    @Test
    fun `paid invoice with invalid paidAt falls back to not yet paid`() {
        val content = InvoicePdfRules.buildContent(
            OrderInvoice(
                paymentStatus = "PAID",
                paidAt = null,
                service = ServiceSnapshot(billingType = "FLAT", unitPrice = 80.0),
                quantity = 1.0,
                serviceSubtotal = 80.0,
                addOnsSubtotal = 0.0,
                total = 80.0
            )
        )
        assertEquals("Flat rate", content.lines[0].qty)
        assertEquals("Per kg", InvoicePdfRules.billingTypeBadgeLabel("PER_KG"))
        assertEquals(listOf("Laundry service", "Other - Flat rate"), content.lines[0].description)
        assertEquals("Paid", content.paymentStatus)
        assertEquals("Not yet paid", content.timePaid)
    }

    @Test
    fun `invoice errors keep action messages and map website api errors`() {
        val fallback = "The invoice PDF could not be saved."
        assertEquals(
            "Custom invoice message.",
            InvoicePdfRules.errorMessage(InvoiceActionException("Custom invoice message."), fallback)
        )
        assertEquals(
            fallback,
            InvoicePdfRules.errorMessage(InvoiceActionException(""), fallback)
        )
        assertEquals(
            fallback,
            InvoicePdfRules.errorMessage(IOException("disk full"), fallback)
        )
        assertEquals(
            WebsiteApiErrorMapper.SIGN_IN_REQUIRED,
            InvoicePdfRules.errorMessage(httpError(401, errorBody("Unauthorized")), fallback)
        )
        assertEquals(
            "Choose between 1 and 5 stars.",
            InvoicePdfRules.errorMessage(httpError(400, errorBody("Choose between 1 and 5 stars.")), fallback)
        )
        assertEquals(
            "The shop status changed before this action completed. Refresh and try again.",
            InvoicePdfRules.errorMessage(httpError(409), fallback)
        )
        assertEquals(
            fallback,
            InvoicePdfRules.errorMessage(httpError(500), fallback)
        )
    }
}
