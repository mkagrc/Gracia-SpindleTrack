package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.DailyMetricDto
import com.example.spindletrack_android.data.api.OpenHoursEntryDto
import com.example.spindletrack_android.data.api.OwnerReportDto
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.api.StaffMemberDto
import com.example.spindletrack_android.data.api.StaffOrderSummaryDto
import com.example.spindletrack_android.data.api.StaffOrdersPageResponse
import com.example.spindletrack_android.data.owner.OwnerDashboardRules
import com.example.spindletrack_android.data.owner.OwnerDashboardSources
import com.example.spindletrack_android.data.owner.OwnerOnboardingStep
import com.example.spindletrack_android.data.owner.OwnerStatSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class OwnerDashboardRulesTest {

    private fun service(id: String, active: Boolean) =
        ShopServiceDto(id = id, name = "Service $id", pricePerUnit = 100.0, active = active)

    private fun addOn(id: String, active: Boolean) =
        ShopAddOnDto(id = id, itemName = "Add-on $id", unit = "kg", addOnPrice = 20.0, active = active)

    private fun staff(id: String) = StaffMemberDto(id = id, name = "Staff $id", active = true)

    private fun order(id: String) = StaffOrderSummaryDto(id = id, orderCode = "ST-$id")

    @Test
    fun `counts mirror website active filters and sources`() {
        val sources = OwnerDashboardSources(
            services = listOf(service("1", true), service("2", false), service("3", true)),
            addOns = listOf(addOn("1", true), addOn("2", false)),
            orders = StaffOrdersPageResponse(content = List(6) { order("$it") }, totalElements = 42L),
            staff = listOf(staff("1"), staff("2")),
            unclaimedCount = 3
        )

        val counts = OwnerDashboardRules.counts(sources)

        assertEquals(2, counts.services)
        assertEquals(1, counts.addOns)
        assertEquals(42L, counts.orders)
        assertEquals(2, counts.staff)
        assertEquals(3, counts.pickup)
        assertTrue(sources.failedSources.isEmpty())
    }

    @Test
    fun `partial failures keep loaded values and report failed sources`() {
        val sources = OwnerDashboardSources(
            services = listOf(service("1", true)),
            addOns = null,
            orders = null,
            staff = emptyList(),
            unclaimedCount = null
        )

        val counts = OwnerDashboardRules.counts(sources)

        assertEquals(1, counts.services)
        assertEquals(0, counts.addOns)
        assertEquals(0L, counts.orders)
        assertEquals(0, counts.staff)
        assertEquals(0, counts.pickup)
        assertEquals(
            listOf(OwnerStatSource.ADD_ONS, OwnerStatSource.ORDERS, OwnerStatSource.PICKUP),
            sources.failedSources
        )
    }

    @Test
    fun `recent orders are the first five of page zero`() {
        val page = StaffOrdersPageResponse(
            content = List(8) { order("$it") },
            totalElements = 8L
        )

        val recent = OwnerDashboardRules.recentOrders(page)

        assertEquals(5, recent.size)
        assertEquals("ST-0", recent.first().orderCode)
        assertTrue(OwnerDashboardRules.recentOrders(null).isEmpty())
    }

    @Test
    fun `report params match website rolling 14 day window`() {
        val params = OwnerDashboardRules.reportParams(LocalDate.of(2026, 12, 12))

        assertEquals("2026-11-29", params.from)
        assertEquals("2026-12-12", params.to)
        assertEquals(2026, params.year)
        assertEquals("Asia/Manila", params.timezone)
    }

    @Test
    fun `daily series fills missing Manila days with zero income`() {
        val today = LocalDate.of(2026, 12, 12)
        val rows = listOf(
            DailyMetricDto(date = "2026-12-12", income = 500.0, paidOrderCount = 2),
            DailyMetricDto(date = "2026-12-10", income = 120.5, paidOrderCount = 1)
        )

        val series = OwnerDashboardRules.dailySeries(rows, today)

        assertEquals(14, series.size)
        assertEquals(LocalDate.of(2026, 11, 29), series.first().date)
        assertEquals(LocalDate.of(2026, 12, 12), series.last().date)
        assertEquals(500.0, series.last().income, 0.0001)
        assertEquals(2, series.last().paidOrderCount)
        assertEquals(120.5, series[11].income, 0.0001)
        assertEquals(0.0, series[12].income, 0.0001)
        assertEquals(0, series[0].paidOrderCount)
    }

    @Test
    fun `chart window keeps only the last seven days`() {
        val today = LocalDate.of(2026, 12, 12)
        val series = OwnerDashboardRules.dailySeries(
            listOf(
                DailyMetricDto(date = "2026-12-06", income = 10.0),
                DailyMetricDto(date = "2026-12-12", income = 700.0)
            ),
            today
        )

        val window = OwnerDashboardRules.chartWindow(series)

        assertEquals(7, window.size)
        assertEquals(LocalDate.of(2026, 12, 6), window.first().date)
        assertEquals(LocalDate.of(2026, 12, 12), window.last().date)
        assertTrue(OwnerDashboardRules.hasPaidIncome(window))
        assertFalse(
            OwnerDashboardRules.hasPaidIncome(
                window.map { it.copy(income = 0.0) }
            )
        )
    }

    @Test
    fun `income summary computes delta only when yesterday earned`() {
        val report = OwnerReportDto(
            today = DailyMetricDto(date = "2026-12-12", orderCount = 4, income = 300.0, paidOrderCount = 2),
            yesterday = DailyMetricDto(date = "2026-12-11", orderCount = 3, income = 200.0, paidOrderCount = 1),
            thisMonth = com.example.spindletrack_android.data.api.MonthlyMetricDto(
                month = "2026-12",
                orderCount = 40,
                income = 2500.0,
                paidOrderCount = 18
            )
        )

        val summary = OwnerDashboardRules.incomeSummary(report)

        assertEquals(300.0, summary.todayIncome, 0.0001)
        assertEquals(50.0, summary.incomeDeltaPercent ?: 0.0, 0.0001)
        assertEquals(4, summary.todayOrderCount)
        assertEquals(2, summary.todayPaidOrderCount)
        assertEquals(2500.0, summary.thisMonthIncome, 0.0001)
        assertEquals(18, summary.thisMonthPaidOrderCount)
        assertEquals("↑ 50.0% vs yesterday", OwnerDashboardRules.deltaLabelText(summary.incomeDeltaPercent))

        val noYesterday = OwnerDashboardRules.incomeSummary(
            OwnerReportDto(today = DailyMetricDto(income = 99.0), yesterday = DailyMetricDto(income = 0.0))
        )
        assertNull(noYesterday.incomeDeltaPercent)
        assertNull(OwnerDashboardRules.deltaLabelText(noYesterday.incomeDeltaPercent))

        val negative = OwnerDashboardRules.incomeSummary(
            OwnerReportDto(today = DailyMetricDto(income = 50.0), yesterday = DailyMetricDto(income = 200.0))
        )
        assertEquals("↓ 75.0% vs yesterday", OwnerDashboardRules.deltaLabelText(negative.incomeDeltaPercent))
    }

    @Test
    fun `onboarding requires pin hours and one active service`() {
        val state = OwnerDashboardRules.onboarding(
            latitude = 10.3,
            longitude = 123.9,
            hasOpenHours = true,
            servicesCount = 2,
            profileImageUrl = null,
            staffCount = 0
        )

        assertEquals(5, state.steps.size)
        assertEquals(3, state.requiredTotal)
        assertEquals(3, state.requiredDone)
        assertEquals(100, state.progressPercent)
        assertTrue(state.allSet)
        assertTrue(state.isOpen)
        assertTrue(state.isVisible("ACTIVE"))
        assertFalse(state.isVisible("PENDING"))
        assertEquals(
            OwnerOnboardingStep.SHOP_IMAGE,
            state.steps.first { it.optional }.step
        )

        val partial = OwnerDashboardRules.onboarding(
            latitude = null,
            longitude = null,
            hasOpenHours = false,
            servicesCount = 0,
            profileImageUrl = "https://example.test/shop.png",
            staffCount = 1
        )
        assertEquals(0, partial.requiredDone)
        assertEquals(0, partial.progressPercent)
        assertFalse(partial.allSet)
        assertTrue(partial.isOpen)

        val oneThird = OwnerDashboardRules.onboarding(
            latitude = 10.3,
            longitude = 123.9,
            hasOpenHours = false,
            servicesCount = 0,
            profileImageUrl = null,
            staffCount = 0
        )
        assertEquals(1, oneThird.requiredDone)
        assertEquals(33, oneThird.progressPercent)
    }

    @Test
    fun `open hours and initials follow website helpers`() {
        assertFalse(OwnerDashboardRules.hasOpenHours(null))
        assertFalse(OwnerDashboardRules.hasOpenHours(emptyList()))
        assertTrue(OwnerDashboardRules.hasOpenHours(listOf(OpenHoursEntryDto(day = 0))))

        assertEquals("JD", OwnerDashboardRules.staffInitials("Jane Doe"))
        assertEquals("JD", OwnerDashboardRules.staffInitials("  Jane   Middle   Doe "))
        assertEquals("JA", OwnerDashboardRules.staffInitials("Jane"))
        assertEquals("ST", OwnerDashboardRules.staffInitials(""))
        assertEquals("ST", OwnerDashboardRules.staffInitials(null))
    }

    @Test
    fun `last seen falls back when no presence recorded`() {
        assertEquals(
            "No presence recorded",
            OwnerDashboardRules.lastSeenLabel(null, formatted = "—")
        )
        assertEquals(
            "No presence recorded",
            OwnerDashboardRules.lastSeenLabel(0L, formatted = "—")
        )
        assertEquals(
            "Dec 12, 2026, 10:00 AM",
            OwnerDashboardRules.lastSeenLabel(1000L, formatted = "Dec 12, 2026, 10:00 AM")
        )
    }
}
