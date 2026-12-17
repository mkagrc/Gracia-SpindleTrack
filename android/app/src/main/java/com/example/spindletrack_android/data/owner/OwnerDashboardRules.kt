package com.example.spindletrack_android.data.owner

import com.example.spindletrack_android.data.api.DailyMetricDto
import com.example.spindletrack_android.data.api.OwnerReportDto
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.api.StaffMemberDto
import com.example.spindletrack_android.data.api.StaffOrderSummaryDto
import com.example.spindletrack_android.data.api.StaffOrdersPageResponse
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

data class OwnerDashboardCounts(
    val services: Int = 0,
    val addOns: Int = 0,
    val orders: Long = 0L,
    val staff: Int = 0,
    val pickup: Int = 0
)

/** Which owner dashboard stat sources failed; each can be retried independently. */
enum class OwnerStatSource { SERVICES, ADD_ONS, ORDERS, STAFF, PICKUP }

data class OwnerDashboardSources(
    val services: List<ShopServiceDto>? = null,
    val addOns: List<ShopAddOnDto>? = null,
    val orders: StaffOrdersPageResponse? = null,
    val staff: List<StaffMemberDto>? = null,
    val unclaimedCount: Int? = null
) {
    val failedSources: List<OwnerStatSource>
        get() = buildList {
            if (services == null) add(OwnerStatSource.SERVICES)
            if (addOns == null) add(OwnerStatSource.ADD_ONS)
            if (orders == null) add(OwnerStatSource.ORDERS)
            if (staff == null) add(OwnerStatSource.STAFF)
            if (unclaimedCount == null) add(OwnerStatSource.PICKUP)
        }
}

data class OwnerChartPoint(
    val date: LocalDate,
    val income: Double,
    val paidOrderCount: Int
)

data class OwnerReportParams(
    val from: String,
    val to: String,
    val year: Int,
    val timezone: String
)

data class OwnerIncomeSummary(
    val todayIncome: Double,
    val yesterdayIncome: Double,
    val incomeDeltaPercent: Double?,
    val todayOrderCount: Int,
    val todayPaidOrderCount: Int,
    val thisMonthIncome: Double,
    val thisMonthPaidOrderCount: Int
)

enum class OwnerOnboardingStep { LOCATION_PIN, OPEN_HOURS, ACTIVE_SERVICE, SHOP_IMAGE, STAFF }

data class OwnerOnboardingStepState(
    val step: OwnerOnboardingStep,
    val done: Boolean,
    val optional: Boolean
)

data class OwnerOnboardingState(
    val steps: List<OwnerOnboardingStepState>
) {
    val requiredDone: Int get() = steps.count { !it.optional && it.done }
    val requiredTotal: Int get() = steps.count { !it.optional }
    val allSet: Boolean get() = requiredDone == requiredTotal
    val isOpen: Boolean get() = steps.any { !it.done }

    /** Website Math.round(requiredDone / requiredTotal * 100). */
    val progressPercent: Int
        get() = if (requiredTotal == 0) 0
        else ((requiredDone.toDouble() / requiredTotal) * 100).roundToInt()

    fun isVisible(shopStatus: String?): Boolean = shopStatus == "ACTIVE" && isOpen
}

object OwnerDashboardRules {
    const val TIMEZONE = "Asia/Manila"
    private val manilaZone: ZoneId = ZoneId.of(TIMEZONE)

    fun today(): LocalDate = LocalDate.now(manilaZone)

    /** Website sends from = today - 13, to = today, year from `to`, timezone Asia/Manila. */
    fun reportParams(today: LocalDate = today()): OwnerReportParams {
        val from = today.minusDays(13).toString()
        val to = today.toString()
        val year = to.substringBefore('-').toIntOrNull() ?: today.year
        return OwnerReportParams(from = from, to = to, year = year, timezone = TIMEZONE)
    }

    fun counts(sources: OwnerDashboardSources): OwnerDashboardCounts = OwnerDashboardCounts(
        services = sources.services?.count { it.active } ?: 0,
        addOns = sources.addOns?.count { it.active } ?: 0,
        orders = sources.orders?.totalElements ?: 0L,
        staff = sources.staff?.size ?: 0,
        pickup = sources.unclaimedCount ?: 0
    )

    fun recentOrders(page: StaffOrdersPageResponse?): List<StaffOrderSummaryDto> =
        page?.content?.take(5) ?: emptyList()

    /**
     * Website dashboardDailySeries: 14 Manila days ending today, looked up by
     * row.date || row.day || row.period, missing days filled with zero income.
     */
    fun dailySeries(
        rows: List<DailyMetricDto>?,
        today: LocalDate = today(),
        days: Int = 14
    ): List<OwnerChartPoint> {
        val byDate = rows.orEmpty()
            .mapNotNull { row ->
                val key = row.date?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                key to row
            }
            .toMap()
        return (days - 1 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            val row = byDate[date.toString()]
            OwnerChartPoint(
                date = date,
                income = row?.income ?: 0.0,
                paidOrderCount = row?.paidOrderCount ?: 0
            )
        }
    }

    /** Website chartRows = daily.slice(-7). */
    fun chartWindow(series: List<OwnerChartPoint>): List<OwnerChartPoint> =
        series.takeLast(7)

    fun hasPaidIncome(points: List<OwnerChartPoint>): Boolean =
        points.any { it.income > 0.0 }

    fun incomeSummary(report: OwnerReportDto?): OwnerIncomeSummary {
        val todayIncome = report?.today?.income ?: 0.0
        val yesterdayIncome = report?.yesterday?.income ?: 0.0
        val delta = if (yesterdayIncome > 0.0) {
            ((todayIncome - yesterdayIncome) / yesterdayIncome) * 100
        } else {
            null
        }
        return OwnerIncomeSummary(
            todayIncome = todayIncome,
            yesterdayIncome = yesterdayIncome,
            incomeDeltaPercent = delta,
            todayOrderCount = report?.today?.orderCount ?: 0,
            todayPaidOrderCount = report?.today?.paidOrderCount ?: 0,
            thisMonthIncome = report?.thisMonth?.income ?: 0.0,
            thisMonthPaidOrderCount = report?.thisMonth?.paidOrderCount ?: 0
        )
    }

    /** Website layout: "↑ 12.3% vs yesterday" / "↓ 4.0% vs yesterday". */
    fun deltaLabelText(deltaPercent: Double?): String? {
        if (deltaPercent == null) return null
        val arrow = if (deltaPercent >= 0) "↑" else "↓"
        return "$arrow ${"%.1f".format(java.util.Locale.US, abs(deltaPercent))}% vs yesterday"
    }

    /** Website dashboardOrderCount: "1 order" / "3 orders". */
    fun orderCountText(count: Int): String = "$count order${if (count == 1) "" else "s"}"

    /** Website paidOrderCount: "1 paid order" / "3 paid orders". */
    fun paidOrderCountText(count: Int): String = "$count paid order${if (count == 1) "" else "s"}"

    fun onboarding(
        latitude: Double?,
        longitude: Double?,
        hasOpenHours: Boolean,
        servicesCount: Int,
        profileImageUrl: String?,
        staffCount: Int
    ): OwnerOnboardingState = OwnerOnboardingState(
        steps = listOf(
            OwnerOnboardingStepState(
                step = OwnerOnboardingStep.LOCATION_PIN,
                done = latitude != null && longitude != null,
                optional = false
            ),
            OwnerOnboardingStepState(
                step = OwnerOnboardingStep.OPEN_HOURS,
                done = hasOpenHours,
                optional = false
            ),
            OwnerOnboardingStepState(
                step = OwnerOnboardingStep.ACTIVE_SERVICE,
                done = servicesCount > 0,
                optional = false
            ),
            OwnerOnboardingStepState(
                step = OwnerOnboardingStep.SHOP_IMAGE,
                done = !profileImageUrl.isNullOrBlank(),
                optional = true
            ),
            OwnerOnboardingStepState(
                step = OwnerOnboardingStep.STAFF,
                done = staffCount > 0,
                optional = true
            )
        )
    )

    /** Website hasOpenHours: a non-empty array. */
    fun hasOpenHours(entries: List<com.example.spindletrack_android.data.api.OpenHoursEntryDto>?): Boolean =
        !entries.isNullOrEmpty()

    /** Website staffInitials: first two initials, fallback "ST". */
    fun staffInitials(name: String?): String {
        val parts = (name ?: "Staff").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return "ST"
        if (parts.size < 2) return parts[0].take(2).uppercase(java.util.Locale.US)
        return "${parts.first()[0]}${parts.last()[0]}".uppercase(java.util.Locale.US)
    }

    /** Website lastSeenLabel: "No presence recorded" when there is no timestamp. */
    fun lastSeenLabel(lastSeen: Long?, formatted: String): String =
        if (lastSeen == null || lastSeen <= 0L || formatted == "—") "No presence recorded" else formatted
}
