package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.CustomerOrderDetailResponse
import com.example.spindletrack_android.data.api.CustomerOrderSummary
import com.example.spindletrack_android.data.api.CustomerOrdersPageResponse
import com.example.spindletrack_android.data.api.CustomerStageEvent
import com.example.spindletrack_android.data.api.PublicOrderLookupResponse
import com.example.spindletrack_android.data.api.SessionJson
import com.example.spindletrack_android.data.orders.LaundryStage
import com.example.spindletrack_android.data.orders.OrderFormatters
import com.example.spindletrack_android.data.orders.OrderGrouping
import com.example.spindletrack_android.data.orders.OrderStatusChangeTracker
import com.example.spindletrack_android.data.orders.OrderStepperMapper
import com.example.spindletrack_android.data.orders.StepperStepState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OrderLogicAndParsingTest {

    @Test
    fun `stage mapping preserves backend order and website labels`() {
        assertEquals(
            listOf(
                LaundryStage.RECEIVED,
                LaundryStage.WASHING,
                LaundryStage.DRYING,
                LaundryStage.FOLDING,
                LaundryStage.READY,
                LaundryStage.CLAIMED
            ),
            LaundryStage.ORDERED
        )
        assertEquals("Pending", LaundryStage.displayLabel("RECEIVED"))
        assertEquals("Pending", LaundryStage.displayLabel("PENDING"))
        assertEquals("Washing", LaundryStage.displayLabel("WASHING"))
        assertEquals("Drying", LaundryStage.displayLabel("DRYING"))
        assertEquals("Folding", LaundryStage.displayLabel("FOLDING"))
        assertEquals("Ready", LaundryStage.displayLabel("READY"))
        assertEquals("Claimed", LaundryStage.displayLabel("CLAIMED"))
        assertEquals("Cancelled", LaundryStage.displayLabel("CANCELLED"))
    }

    @Test
    fun `stepper maps completed current and upcoming states with timestamps`() {
        val history = listOf(
            CustomerStageEvent(stage = "RECEIVED", changedAt = "2026-12-10T01:00:00Z"),
            CustomerStageEvent(stage = "WASHING", changedAt = "2026-12-10T02:00:00Z"),
            CustomerStageEvent(stage = "DRYING", changedAt = "2026-12-10T03:00:00Z")
        )

        val dryingSteps = OrderStepperMapper.buildSteps("DRYING", history)
        assertEquals(6, dryingSteps.size)
        assertEquals(StepperStepState.COMPLETED, dryingSteps[0].state)
        assertEquals(StepperStepState.COMPLETED, dryingSteps[1].state)
        assertEquals(StepperStepState.CURRENT, dryingSteps[2].state)
        assertEquals(StepperStepState.UPCOMING, dryingSteps[3].state)
        assertEquals(StepperStepState.UPCOMING, dryingSteps[4].state)
        assertEquals(StepperStepState.UPCOMING, dryingSteps[5].state)
        assertEquals("2026-12-10T01:00:00Z", dryingSteps[0].changedAt)
        assertEquals("2026-12-10T03:00:00Z", dryingSteps[2].changedAt)
        assertNull(dryingSteps[3].changedAt)

        val claimedSteps = OrderStepperMapper.buildSteps("CLAIMED", history)
        claimedSteps.forEach { step ->
            assertEquals(StepperStepState.COMPLETED, step.state)
        }

        val cancelledSteps = OrderStepperMapper.buildSteps("CANCELLED", history)
        cancelledSteps.forEach { step ->
            assertEquals(StepperStepState.UPCOMING, step.state)
        }
    }

    @Test
    fun `formats php money and quantities consistently`() {
        assertEquals("PHP 250.00", OrderFormatters.formatPhp(250.0))
        assertEquals("PHP 1,250.50", OrderFormatters.formatPhp(1250.5))
        assertEquals("PHP 0.00", OrderFormatters.formatPhp(null))

        assertEquals("5.50 kg", OrderFormatters.formatQuantity(5.5, "kg", "PER_KG"))
        assertEquals("2 loads", OrderFormatters.formatQuantity(2.0, "load", "PER_LOAD"))
        assertEquals("1 piece", OrderFormatters.formatQuantity(1.0, "piece", "PER_PIECE"))
        assertEquals("Flat rate", OrderFormatters.formatQuantity(1.0, "flat", "FLAT"))
    }

    @Test
    fun `groups active vs claimed orders and picks latest open order`() {
        val claimedNewest = CustomerOrderSummary(
            id = "o1",
            orderCode = "O-001",
            stage = "CLAIMED",
            createdAt = "2026-12-11T10:00:00Z"
        )
        val washingOlder = CustomerOrderSummary(
            id = "o2",
            orderCode = "O-002",
            stage = "WASHING",
            createdAt = "2026-12-10T08:00:00Z"
        )
        val readyNewer = CustomerOrderSummary(
            id = "o3",
            orderCode = "O-003",
            stage = "READY",
            createdAt = "2026-12-10T12:00:00Z"
        )

        val grouped = OrderGrouping.group(listOf(claimedNewest, washingOlder, readyNewer))

        assertEquals("o3", grouped.latest?.id)
        assertEquals(2, grouped.active.size)
        assertEquals(1, grouped.claimed.size)
        assertEquals(2, grouped.counts.active)
        assertEquals(1, grouped.counts.ready)

        val onlyClaimed = OrderGrouping.group(listOf(claimedNewest))
        assertEquals("o1", onlyClaimed.latest?.id)
        assertEquals(0, onlyClaimed.counts.active)
        assertEquals(0, onlyClaimed.counts.ready)
        assertEquals("Maria", OrderGrouping.firstName("  Maria   Santos "))
        assertEquals("there", OrderGrouping.firstName("   "))
    }

    @Test
    fun `realtime tracker debounces payment status changes by 1 second`() = runTest {
        val stageEvents = mutableListOf<Pair<String, String>>()
        val paymentRefreshes = mutableListOf<String>()

        val tracker = OrderStatusChangeTracker(
            scope = this,
            paymentDebounceMs = 1000L,
            onStageChange = { id, stage -> stageEvents += id to stage },
            onPaymentRefresh = { id -> paymentRefreshes += id }
        )

        // Initial seed snapshot: sets stage, does NOT trigger payment refresh.
        tracker.observe("order-1", stage = "WASHING", status = "UNPAID")
        runCurrent()
        assertEquals(listOf("order-1" to "WASHING"), stageEvents)
        assertEquals(0, paymentRefreshes.size)

        // Stage change updates UI immediately.
        tracker.observe("order-1", stage = "READY", status = "UNPAID")
        runCurrent()
        assertEquals(listOf("order-1" to "WASHING", "order-1" to "READY"), stageEvents)
        assertEquals(0, paymentRefreshes.size)

        // Rapid payment status changes coalesce into one debounced refresh after 1000 ms.
        tracker.observe("order-1", stage = "READY", status = "PENDING")
        advanceTimeBy(400L)
        runCurrent()
        assertEquals(0, paymentRefreshes.size)

        tracker.observe("order-1", stage = "READY", status = "PAID")
        advanceTimeBy(900L)
        runCurrent()
        assertEquals(0, paymentRefreshes.size)

        advanceTimeBy(150L)
        runCurrent()
        assertEquals(listOf("order-1"), paymentRefreshes)

        tracker.dispose()
    }

    @Test
    fun `parses public order lookup and customer order responses tolerating nulls and unknown keys`() {
        val lookupJson = """
            {
              "orderCode": "O-000123",
              "maskedMobile": "0917***4567",
              "currentStage": "DRYING",
              "paymentStatus": null,
              "stageHistory": [
                { "stage": "RECEIVED", "changedAt": "2026-12-10T01:00:00Z", "extra": 1 }
              ],
              "quantity": 4.5,
              "unit": null,
              "quantityUnit": "kg",
              "billingType": "PER_KG",
              "paymentMethodPreference": null,
              "paymentTiming": "PAY_AT_CLAIM",
              "futurePublicField": "ignored"
            }
        """.trimIndent()

        val lookup = SessionJson.json.decodeFromString(
            PublicOrderLookupResponse.serializer(),
            lookupJson
        )
        assertEquals("O-000123", lookup.orderCode)
        assertEquals("0917***4567", lookup.maskedMobile)
        assertEquals("DRYING", lookup.currentStage)
        assertNull(lookup.paymentStatus)
        assertEquals(1, lookup.stageHistory.size)
        assertEquals("kg", lookup.effectiveUnit)
        assertEquals("PAY_AT_CLAIM", lookup.paymentTiming)

        val pageJson = """
            {
              "content": [
                {
                  "id": "ord-1",
                  "orderCode": "O-000123",
                  "shopName": "SpinClean",
                  "serviceName": "Wash & Fold",
                  "kilos": 5.0,
                  "quantity": 5.0,
                  "totalPrice": 250.0,
                  "stage": "READY",
                  "paymentStatus": "UNPAID",
                  "unit": "kg",
                  "quantityUnit": "kg",
                  "unknownSummaryKey": true
                }
              ],
              "number": 0,
              "size": 20,
              "totalElements": 1,
              "totalPages": 1
            }
        """.trimIndent()

        val page = SessionJson.json.decodeFromString(
            CustomerOrdersPageResponse.serializer(),
            pageJson
        )
        assertEquals(1, page.content.size)
        assertEquals(250.0, page.content[0].totalPrice!!, 0.001)

        val detailJson = """
            {
              "order": { "id": "ord-1", "orderCode": "O-000123", "stage": "CLAIMED", "paymentStatus": "PAID" },
              "history": [],
              "paymentHistory": [{ "status": "PAID", "method": "CASH", "occurredAt": "2026-12-11T05:00:00Z" }],
              "invoice": {
                "shopName": "SpinClean",
                "orderCode": "O-000123",
                "service": { "name": "Wash & Fold", "billingType": "PER_KG", "unitPrice": 50.0 },
                "quantity": 5.0,
                "quantityUnit": "kg",
                "addOns": [],
                "serviceSubtotal": 250.0,
                "addOnsSubtotal": 0.0,
                "total": 250.0,
                "paymentMethod": "CASH",
                "paymentStatus": "PAID"
              }
            }
        """.trimIndent()

        val detail = SessionJson.json.decodeFromString(
            CustomerOrderDetailResponse.serializer(),
            detailJson
        )
        assertNotNull(detail.invoice)
        assertEquals(250.0, detail.invoice?.total!!, 0.001)
    }
}
