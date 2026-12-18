package com.example.spindletrack_android.data.owner

import com.example.spindletrack_android.data.api.DailyMetricDto
import com.example.spindletrack_android.data.api.MonthlyMetricDto
import com.example.spindletrack_android.data.api.OwnerReportDto
import com.example.spindletrack_android.data.api.ReportTransactionDto
import com.example.spindletrack_android.data.invitations.InvitationRules
import com.example.spindletrack_android.data.orders.OrderFormatters
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** Website OwnerReportsPage preset values (`today`, `7`, `month`, `30`, plus manual `custom`). */
enum class OwnerReportPreset(val value: String) {
    TODAY("today"),
    LAST_7_DAYS("7"),
    THIS_MONTH("month"),
    LAST_30_DAYS("30"),
    CUSTOM("custom")
}

data class OwnerReportPeriod(
    val preset: OwnerReportPreset,
    val from: String,
    val to: String,
    val year: Int
)

data class OwnerReportDailyPoint(
    val date: String,
    val income: Double,
    val orderCount: Int,
    val paidOrderCount: Int
)

data class OwnerReportMonthlyPoint(
    val month: String,
    val income: Double,
    val orderCount: Int,
    val paidOrderCount: Int
)

object OwnerReportsRules {
    const val TIMEZONE = OwnerDashboardRules.TIMEZONE
    const val FALLBACK_ERROR = "Reports could not be loaded."
    const val SHOP_FALLBACK = "Your shop"
    const val NOT_RECORDED = "—"
    const val CUSTOMER_FALLBACK = "Customer"
    const val SERVICE_FALLBACK = "Laundry service"
    const val REPORT_TITLE_FALLBACK = "Paid income"

    private val manilaZone: ZoneId = ZoneId.of(TIMEZONE)
    private val csvAmountFormat = DecimalFormat("0.00", DecimalFormatSymbols(Locale.US))
    private val chartTickFormat = DecimalFormat("#,##0.###", DecimalFormatSymbols(Locale.US))
    private val busiestDateFormatter = java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

    fun today(): LocalDate = LocalDate.now(manilaZone)

    /** Website state defaults: preset 30, from = today - 29, to = today, year from today. */
    fun defaultPeriod(today: LocalDate = today()): OwnerReportPeriod = OwnerReportPeriod(
        preset = OwnerReportPreset.LAST_30_DAYS,
        from = today.minusDays(29).toString(),
        to = today.toString(),
        year = today.year
    )

    fun applyPreset(
        preset: OwnerReportPreset,
        today: LocalDate = today()
    ): OwnerReportPeriod {
        val end = today
        val start = when (preset) {
            OwnerReportPreset.TODAY -> end
            OwnerReportPreset.LAST_7_DAYS -> end.minusDays(6)
            OwnerReportPreset.THIS_MONTH -> end.withDayOfMonth(1)
            OwnerReportPreset.LAST_30_DAYS, OwnerReportPreset.CUSTOM -> end.minusDays(29)
        }
        return OwnerReportPeriod(
            preset = preset,
            from = start.toString(),
            to = end.toString(),
            year = end.year
        )
    }

    fun parseDate(value: String?): LocalDate? =
        value?.takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun isoMonth(year: Int, month: Int): String =
        "$year-${month.toString().padStart(2, '0')}"

    fun nonEmptyOr(value: String?, fallback: String): String =
        value?.takeIf { it.isNotEmpty() } ?: fallback

    /** Website rangeRows: every day from..to, missing days zero-filled, legacy keys supported. */
    fun rangeRows(
        rows: List<DailyMetricDto>?,
        from: String,
        to: String
    ): List<OwnerReportDailyPoint> {
        val start = parseDate(from) ?: return emptyList()
        val end = parseDate(to) ?: return emptyList()
        val byDate = rows.orEmpty()
            .mapNotNull { row ->
                val key = row.date?.takeIf { it.isNotEmpty() }
                    ?: row.day?.takeIf { it.isNotEmpty() }
                    ?: row.period?.takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                key to row
            }
            .toMap()
        val output = mutableListOf<OwnerReportDailyPoint>()
        var cursor = start
        while (!cursor.isAfter(end)) {
            val date = cursor.toString()
            val row = byDate[date]
            output += OwnerReportDailyPoint(
                date = date,
                income = row?.let { incomeOf(it.income, it.sales, it.amount) } ?: 0.0,
                orderCount = row?.let { orderCountOf(it.orderCount, it.orders) } ?: 0,
                paidOrderCount = row?.paidOrderCount ?: 0
            )
            cursor = cursor.plusDays(1)
        }
        return output
    }

    /** Website monthly memo: always 12 months of the selected year, missing months zero-filled. */
    fun monthlyRows(
        rows: List<MonthlyMetricDto>?,
        year: Int
    ): List<OwnerReportMonthlyPoint> {
        val byMonth = rows.orEmpty()
            .mapNotNull { row ->
                val key = row.month?.takeIf { it.isNotEmpty() }
                    ?: row.period?.takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                key to row
            }
            .toMap()
        return (1..12).map { month ->
            val key = isoMonth(year, month)
            val row = byMonth[key]
            OwnerReportMonthlyPoint(
                month = key,
                income = row?.let { incomeOf(it.income, it.sales, it.amount) } ?: 0.0,
                orderCount = row?.let { orderCountOf(it.orderCount, it.orders) } ?: 0,
                paidOrderCount = row?.paidOrderCount ?: 0
            )
        }
    }

    fun hasMonthlyIncome(monthly: List<OwnerReportMonthlyPoint>): Boolean =
        monthly.any { it.income != 0.0 }

    fun incomeOf(income: Double?, sales: Double?, amount: Double?): Double {
        val value = income ?: sales ?: amount ?: 0.0
        return if (value.isFinite()) value else 0.0
    }

    fun orderCountOf(orderCount: Int?, orders: Int?): Int = orderCount ?: orders ?: 0

    fun rangeIncome(report: OwnerReportDto?): Double = report?.rangeIncome ?: 0.0

    fun rangePaidOrders(report: OwnerReportDto?): Int = report?.rangePaidOrders ?: 0

    fun averageOrderValue(report: OwnerReportDto?): Double = report?.averageOrderValue ?: 0.0

    fun isTodayIncomeVisible(report: OwnerReportDto?): Boolean = rangePaidOrders(report) > 0

    fun paymentMethodLabel(value: String?): String = when (value) {
        "CASH" -> "Cash"
        "PAYPAL" -> "PayPal"
        "PAYMONGO" -> "PayMongo"
        "OTHER" -> "Other"
        else -> if (value.isNullOrEmpty()) "Other" else value
    }

    fun money(value: Double?): String = OrderFormatters.formatPeso(value ?: 0.0)

    fun pesoTooltip(value: Double?): String = money(value)

    fun chartTickLabel(value: Double): String = "₱${chartTickFormat.format(value)}"

    fun paidStamp(raw: String?): String =
        if (raw.isNullOrEmpty()) NOT_RECORDED else OrderFormatters.formatPaidAt(raw)

    /** Website en-PH medium date for busiest day rows ("Dec 18, 2026"). */
    fun busiestDateLabel(raw: String?): String {
        val parsed = parseDate(raw) ?: return raw?.takeIf { it.isNotEmpty() } ?: NOT_RECORDED
        return parsed.format(busiestDateFormatter)
    }

    fun orderCountText(count: Int, suffix: String = ""): String =
        "$count order${if (count == 1) "" else "s"}$suffix"

    fun paidOrderText(count: Int): String =
        "$count paid order${if (count == 1) "" else "s"}"

    fun transactionCountLabel(count: Int): String =
        "$count PAID payment${if (count == 1) "" else "s"}"

    fun paidOrdersFooterLabel(count: Int): String =
        "$count paid order${if (count == 1) "" else "s"}"

    fun transactionOrderCode(row: ReportTransactionDto): String =
        row.orderCode?.takeIf { it.isNotEmpty() } ?: NOT_RECORDED

    fun transactionCustomer(row: ReportTransactionDto): String =
        row.customerName?.takeIf { it.isNotEmpty() } ?: CUSTOMER_FALLBACK

    fun transactionService(row: ReportTransactionDto): String =
        row.serviceName?.takeIf { it.isNotEmpty() } ?: SERVICE_FALLBACK

    fun csvAmount(value: Double?): String {
        val safe = value?.takeIf { it.isFinite() } ?: 0.0
        return csvAmountFormat.format(safe)
    }

    fun csvCell(value: String?): String =
        "\"${value.orEmpty().replace("\"", "\"\"")}\""

    fun csvRows(
        shopName: String,
        from: String,
        to: String,
        rangeIncome: Double?,
        transactions: List<ReportTransactionDto>
    ): List<List<String>> = buildList {
        add(listOf("Shop", shopName))
        add(listOf("Report", REPORT_TITLE_FALLBACK))
        add(listOf("From", from))
        add(listOf("To", to))
        add(emptyList())
        add(listOf("Order code", "Customer", "Service", "Payment method", "Amount (PHP)", "Paid date/time"))
        transactions.forEach { row ->
            add(
                listOf(
                    row.orderCode.orEmpty(),
                    row.customerName.orEmpty(),
                    row.serviceName.orEmpty(),
                    paymentMethodLabel(row.paymentMethod),
                    csvAmount(row.amount),
                    paidStamp(row.paidAt)
                )
            )
        }
        add(listOf("Total", "", "", "", csvAmount(rangeIncome), ""))
    }

    fun csvContent(
        shopName: String,
        from: String,
        to: String,
        rangeIncome: Double?,
        transactions: List<ReportTransactionDto>
    ): String {
        val rows = csvRows(shopName, from, to, rangeIncome, transactions)
        return "\uFEFF" + rows.joinToString("\r\n") { row ->
            row.joinToString(",") { cell -> csvCell(cell) }
        }
    }

    fun csvFilename(from: String, to: String): String =
        "spindletrack-paid-income-$from-to-$to.csv"

    fun errorMessage(error: Throwable): String =
        InvitationRules.apiErrorMessage(error, FALLBACK_ERROR)

    fun csvDecimalForTest(value: Double): String =
        BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toPlainString()
}
