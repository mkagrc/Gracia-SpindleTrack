package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.DailyMetricDto
import com.example.spindletrack_android.data.api.MonthlyMetricDto
import com.example.spindletrack_android.data.api.OwnerReportDto
import com.example.spindletrack_android.data.api.PaymentMethodTotalDto
import com.example.spindletrack_android.data.api.ReportTransactionDto
import com.example.spindletrack_android.data.api.SessionJson
import com.example.spindletrack_android.data.owner.OwnerReportPreset
import com.example.spindletrack_android.data.owner.OwnerReportsRules
import com.example.spindletrack_android.ui.owner.OwnerReportPrintHtml
import com.example.spindletrack_android.ui.owner.OwnerReportPrintModel
import com.example.spindletrack_android.ui.owner.OwnerReportPrintSection
import com.example.spindletrack_android.ui.owner.OwnerReportsStateRules
import kotlinx.serialization.decodeFromString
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
import java.time.LocalDate

class OwnerReportsRulesTest {

    @Test
    fun `default period and presets mirror website Manila date rules`() {
        val today = LocalDate.of(2026, 12, 18)
        val defaults = OwnerReportsRules.defaultPeriod(today)
        assertEquals(OwnerReportPreset.LAST_30_DAYS, defaults.preset)
        assertEquals("2026-11-19", defaults.from)
        assertEquals("2026-12-18", defaults.to)
        assertEquals(2026, defaults.year)

        assertEquals("2026-12-18", OwnerReportsRules.applyPreset(OwnerReportPreset.TODAY, today).from)
        assertEquals("2026-12-18", OwnerReportsRules.applyPreset(OwnerReportPreset.TODAY, today).to)
        assertEquals("2026-12-12", OwnerReportsRules.applyPreset(OwnerReportPreset.LAST_7_DAYS, today).from)
        assertEquals("2026-12-01", OwnerReportsRules.applyPreset(OwnerReportPreset.THIS_MONTH, today).from)
        assertEquals("2026-11-19", OwnerReportsRules.applyPreset(OwnerReportPreset.LAST_30_DAYS, today).from)

        val newYear = LocalDate.of(2026, 1, 3)
        val rolling = OwnerReportsRules.applyPreset(OwnerReportPreset.LAST_30_DAYS, newYear)
        assertEquals("2025-12-05", rolling.from)
        assertEquals("2026-01-03", rolling.to)
        assertEquals(2026, rolling.year)
        assertEquals("2025-12-28", OwnerReportsRules.applyPreset(OwnerReportPreset.LAST_7_DAYS, newYear).from)
        assertEquals("2026-01-01", OwnerReportsRules.applyPreset(OwnerReportPreset.THIS_MONTH, newYear).from)
        assertEquals("Asia/Manila", OwnerReportsRules.TIMEZONE)
    }

    @Test
    fun `range rows zero fill every day and support legacy keys and fallbacks`() {
        val rows = listOf(
            DailyMetricDto(date = "2026-12-02", income = 100.0, orderCount = 2, paidOrderCount = 1),
            DailyMetricDto(day = "2026-12-03", income = null, sales = 200.0, orderCount = null, orders = 3, paidOrderCount = 2),
            DailyMetricDto(period = "2026-12-04", income = null, sales = null, amount = 50.0, orders = 4),
            DailyMetricDto(date = "2026-12-02", income = 300.0, orderCount = 5, paidOrderCount = 3),
            DailyMetricDto(date = "2026-12-10", income = 999.0)
        )

        val output = OwnerReportsRules.rangeRows(rows, "2026-12-01", "2026-12-05")

        assertEquals(5, output.size)
        assertEquals("2026-12-01", output[0].date)
        assertEquals(0.0, output[0].income, 0.0001)
        assertEquals(0, output[0].orderCount)
        assertEquals(0, output[0].paidOrderCount)

        val second = output[1]
        assertEquals("2026-12-02", second.date)
        assertEquals(300.0, second.income, 0.0001)
        assertEquals(5, second.orderCount)
        assertEquals(3, second.paidOrderCount)

        assertEquals(200.0, output[2].income, 0.0001)
        assertEquals(3, output[2].orderCount)
        assertEquals(2, output[2].paidOrderCount)

        assertEquals(50.0, output[3].income, 0.0001)
        assertEquals(4, output[3].orderCount)
        assertEquals(0, output[3].paidOrderCount)

        assertEquals(0.0, output[4].income, 0.0001)
        assertEquals("2026-12-05", output[4].date)

        assertTrue(OwnerReportsRules.rangeRows(rows, "2026-12-05", "2026-12-01").isEmpty())
        assertTrue(OwnerReportsRules.rangeRows(rows, "bad", "2026-12-05").isEmpty())
        assertEquals(2, OwnerReportsRules.rangeRows(null, "2026-12-01", "2026-12-02").size)
    }

    @Test
    fun `monthly rows always produce twelve zero filled months with legacy fallbacks`() {
        val rows = listOf(
            MonthlyMetricDto(month = "2026-01", income = 10.0, orderCount = 1, paidOrderCount = 1),
            MonthlyMetricDto(period = "2026-02", sales = 20.0, orders = 2, paidOrderCount = 2),
            MonthlyMetricDto(month = "2026-03", amount = 30.0, orders = 3),
            MonthlyMetricDto(month = "2026-01", income = 99.0, orderCount = 9, paidOrderCount = 4),
            MonthlyMetricDto(month = "2025-12", income = 500.0)
        )

        val monthly = OwnerReportsRules.monthlyRows(rows, 2026)
        assertEquals(12, monthly.size)
        assertEquals("2026-01", monthly.first().month)
        assertEquals("2026-12", monthly.last().month)
        assertEquals(99.0, monthly[0].income, 0.0001)
        assertEquals(9, monthly[0].orderCount)
        assertEquals(4, monthly[0].paidOrderCount)
        assertEquals(20.0, monthly[1].income, 0.0001)
        assertEquals(2, monthly[1].orderCount)
        assertEquals(30.0, monthly[2].income, 0.0001)
        assertEquals(3, monthly[2].orderCount)
        assertEquals(0, monthly[2].paidOrderCount)
        assertEquals(0.0, monthly[3].income, 0.0001)
        assertTrue(OwnerReportsRules.hasMonthlyIncome(monthly))

        val otherYear = OwnerReportsRules.monthlyRows(rows, 2025)
        assertEquals(500.0, otherYear[11].income, 0.0001)
        assertTrue(OwnerReportsRules.hasMonthlyIncome(otherYear))

        val emptyYear = OwnerReportsRules.monthlyRows(rows, 2024)
        assertFalse(OwnerReportsRules.hasMonthlyIncome(emptyYear))
        assertFalse(OwnerReportsRules.hasMonthlyIncome(OwnerReportsRules.monthlyRows(null, 2026)))
    }

    @Test
    fun `income and count fallbacks use null coalescing like the website`() {
        assertEquals(0.0, OwnerReportsRules.incomeOf(null, null, null), 0.0001)
        assertEquals(5.0, OwnerReportsRules.incomeOf(null, 5.0, 9.0), 0.0001)
        assertEquals(9.0, OwnerReportsRules.incomeOf(null, null, 9.0), 0.0001)
        assertEquals(0.0, OwnerReportsRules.incomeOf(0.0, 5.0, null), 0.0001)
        assertEquals(0.0, OwnerReportsRules.incomeOf(Double.NaN, 5.0, null), 0.0001)
        assertEquals(4, OwnerReportsRules.orderCountOf(null, 4))
        assertEquals(3, OwnerReportsRules.orderCountOf(3, 4))
        assertEquals(0, OwnerReportsRules.orderCountOf(null, null))
    }

    @Test
    fun `labels formatting and transaction fallbacks match website copy`() {
        assertEquals("Cash", OwnerReportsRules.paymentMethodLabel("CASH"))
        assertEquals("PayPal", OwnerReportsRules.paymentMethodLabel("PAYPAL"))
        assertEquals("PayMongo", OwnerReportsRules.paymentMethodLabel("PAYMONGO"))
        assertEquals("Other", OwnerReportsRules.paymentMethodLabel("OTHER"))
        assertEquals("Other", OwnerReportsRules.paymentMethodLabel(null))
        assertEquals("Other", OwnerReportsRules.paymentMethodLabel(""))
        assertEquals("GCASH", OwnerReportsRules.paymentMethodLabel("GCASH"))

        assertEquals("₱1,234.50", OwnerReportsRules.money(1234.5))
        assertEquals("₱0.00", OwnerReportsRules.money(null))
        assertEquals("₱1,234.50", OwnerReportsRules.pesoTooltip(1234.5))
        assertEquals("₱1,500", OwnerReportsRules.chartTickLabel(1500.0))
        assertEquals("₱1,234.5", OwnerReportsRules.chartTickLabel(1234.5))

        assertEquals("—", OwnerReportsRules.paidStamp(null))
        assertEquals("—", OwnerReportsRules.paidStamp(""))
        assertEquals("Dec 18, 2026, 10:03:04 AM", OwnerReportsRules.paidStamp("2026-12-18T02:03:04Z"))
        assertEquals("Not yet paid", OwnerReportsRules.paidStamp("not-a-date"))
        assertEquals("Dec 18, 2026", OwnerReportsRules.busiestDateLabel("2026-12-18"))
        assertEquals("—", OwnerReportsRules.busiestDateLabel(null))

        assertEquals("1 order created", OwnerReportsRules.orderCountText(1, " created"))
        assertEquals("2 orders created", OwnerReportsRules.orderCountText(2, " created"))
        assertEquals("1 paid order", OwnerReportsRules.paidOrderText(1))
        assertEquals("3 paid orders", OwnerReportsRules.paidOrderText(3))
        assertEquals("1 PAID payment", OwnerReportsRules.transactionCountLabel(1))
        assertEquals("2 PAID payments", OwnerReportsRules.transactionCountLabel(2))
        assertEquals("1 paid order", OwnerReportsRules.paidOrdersFooterLabel(1))
        assertEquals("0 paid orders", OwnerReportsRules.paidOrdersFooterLabel(0))

        val row = ReportTransactionDto()
        assertEquals("—", OwnerReportsRules.transactionOrderCode(row))
        assertEquals("Customer", OwnerReportsRules.transactionCustomer(row))
        assertEquals("Laundry service", OwnerReportsRules.transactionService(row))
        val named = ReportTransactionDto(
            orderCode = "ST-1",
            customerName = "Maria",
            serviceName = "Wash"
        )
        assertEquals("ST-1", OwnerReportsRules.transactionOrderCode(named))
        assertEquals("Maria", OwnerReportsRules.transactionCustomer(named))
        assertEquals("Wash", OwnerReportsRules.transactionService(named))
    }

    @Test
    fun `csv rows content and filename match the website download exactly`() {
        val transactions = listOf(
            ReportTransactionDto(
                orderCode = "ST-001",
                customerName = "Maria \"Mia\" Santos",
                serviceName = "Wash & Fold",
                paymentMethod = "CASH",
                amount = 150.5,
                paidAt = "2026-12-18T02:03:04Z"
            ),
            ReportTransactionDto(
                orderCode = null,
                customerName = "",
                serviceName = null,
                paymentMethod = null,
                amount = null,
                paidAt = null
            )
        )

        val rows = OwnerReportsRules.csvRows(
            shopName = "Acme Wash",
            from = "2026-12-01",
            to = "2026-12-18",
            rangeIncome = 150.5,
            transactions = transactions
        )
        assertEquals(listOf("Shop", "Acme Wash"), rows[0])
        assertEquals(listOf("Report", "Paid income"), rows[1])
        assertEquals(listOf("From", "2026-12-01"), rows[2])
        assertEquals(listOf("To", "2026-12-18"), rows[3])
        assertTrue(rows[4].isEmpty())
        assertEquals(
            listOf("Order code", "Customer", "Service", "Payment method", "Amount (PHP)", "Paid date/time"),
            rows[5]
        )
        assertEquals(
            listOf(
                "ST-001",
                "Maria \"Mia\" Santos",
                "Wash & Fold",
                "Cash",
                "150.50",
                "Dec 18, 2026, 10:03:04 AM"
            ),
            rows[6]
        )
        assertEquals(listOf("", "", "", "Other", "0.00", "—"), rows[7])
        assertEquals(listOf("Total", "", "", "", "150.50", ""), rows[8])

        val expected = listOf(
            "\"Shop\",\"Acme Wash\"",
            "\"Report\",\"Paid income\"",
            "\"From\",\"2026-12-01\"",
            "\"To\",\"2026-12-18\"",
            "",
            "\"Order code\",\"Customer\",\"Service\",\"Payment method\",\"Amount (PHP)\",\"Paid date/time\"",
            "\"ST-001\",\"Maria \"\"Mia\"\" Santos\",\"Wash & Fold\",\"Cash\",\"150.50\",\"Dec 18, 2026, 10:03:04 AM\"",
            "\"\",\"\",\"\",\"Other\",\"0.00\",\"—\"",
            "\"Total\",\"\",\"\",\"\",\"150.50\",\"\""
        ).joinToString("\r\n")
        assertEquals("\uFEFF$expected", OwnerReportsRules.csvContent(
            shopName = "Acme Wash",
            from = "2026-12-01",
            to = "2026-12-18",
            rangeIncome = 150.5,
            transactions = transactions
        ))
        assertEquals(
            "spindletrack-paid-income-2026-12-01-to-2026-12-18.csv",
            OwnerReportsRules.csvFilename("2026-12-01", "2026-12-18")
        )
        assertEquals("\"a\"\"b\"", OwnerReportsRules.csvCell("a\"b"))
        assertEquals("\"\"", OwnerReportsRules.csvCell(null))
        assertEquals("1234.50", OwnerReportsRules.csvDecimalForTest(1234.5))
    }

    @Test
    fun `api error messages read backend messages and use reports fallback`() {
        assertEquals(
            "The start date must not be after the end date.",
            OwnerReportsRules.errorMessage(
                httpException(400, """{"message":"The start date must not be after the end date."}""")
            )
        )
        assertEquals(
            "Year is out of range.",
            OwnerReportsRules.errorMessage(
                httpException(400, """{"message":"Year is out of range."}""")
            )
        )
        assertEquals(
            "Reports could not be loaded.",
            OwnerReportsRules.errorMessage(IOException())
        )
        assertEquals("offline", OwnerReportsRules.errorMessage(IOException("offline")))
    }

    @Test
    fun `report dto decodes every backend field and ignores unknown keys`() {
        val json = """
            {
              "today": {"date":"2026-12-18","orderCount":4,"income":500.0,"paidOrderCount":2},
              "thisMonth": {"month":"2026-12","orderCount":40,"income":3000.0,"paidOrderCount":12},
              "busiestDays": [{"date":"2026-12-12","orderCount":6,"income":800.0,"paidOrderCount":4}],
              "daily": [{"date":"2026-12-18","orderCount":4,"income":500.0,"paidOrderCount":2}],
              "monthly": [{"month":"2026-12","orderCount":40,"income":3000.0,"paidOrderCount":12}],
              "from": "2026-11-19",
              "to": "2026-12-18",
              "year": 2026,
              "timezone": "Asia/Manila",
              "yesterday": {"date":"2026-12-17","orderCount":3,"income":400.0,"paidOrderCount":1},
              "rangeIncome": 1234.5,
              "rangePaidOrders": 5,
              "averageOrderValue": 246.9,
              "paymentMethods": [{"method":"CASH","count":3,"amount":700.0}],
              "transactions": [
                {"orderCode":"ST-1","customerName":"Maria","serviceName":"Wash","paymentMethod":"CASH","amount":150.5,"paidAt":"2026-12-18T02:03:04Z"}
              ],
              "unexpected":"ignored"
            }
        """.trimIndent()

        val report = SessionJson.json.decodeFromString<OwnerReportDto>(json)

        assertEquals("2026-11-19", report.from)
        assertEquals("2026-12-18", report.to)
        assertEquals(2026, report.year)
        assertEquals("Asia/Manila", report.timezone)
        assertEquals(1234.5, report.rangeIncome ?: 0.0, 0.0001)
        assertEquals(5, report.rangePaidOrders)
        assertEquals(246.9, report.averageOrderValue ?: 0.0, 0.0001)
        assertEquals(2, report.today?.paidOrderCount)
        assertEquals(40, report.thisMonth?.orderCount)
        assertEquals(1, report.busiestDays.size)
        assertEquals(6, report.busiestDays.first().orderCount)
        assertEquals(1, report.monthly.size)
        assertEquals("2026-12", report.monthly.first().month)
        assertEquals(1, report.paymentMethods.size)
        assertEquals("CASH", report.paymentMethods.first().method)
        assertEquals(3, report.paymentMethods.first().count)
        assertEquals(1, report.transactions.size)
        assertEquals("ST-1", report.transactions.first().orderCode)
    }

    @Test
    fun `state rules mirror website filters transitions and data retention`() {
        val initial = OwnerReportsStateRules.initial(LocalDate.of(2026, 12, 18))
        assertEquals(OwnerReportPreset.LAST_30_DAYS, initial.preset)
        assertEquals("2026-11-19", initial.from)
        assertEquals("2026-12-18", initial.to)
        assertEquals(2026, initial.year)
        assertEquals("2026", initial.yearText)
        assertTrue(initial.isLoading)
        assertTrue(initial.showInitialLoading)
        assertFalse(initial.isRefreshing)
        assertTrue(initial.transactions.isEmpty())
        assertEquals(0.0, initial.rangeIncome, 0.0001)

        val todayPreset = OwnerReportsStateRules.periodApplied(
            initial,
            OwnerReportsRules.applyPreset(OwnerReportPreset.TODAY, LocalDate.of(2026, 12, 18))
        )
        assertEquals(OwnerReportPreset.TODAY, todayPreset.preset)
        assertEquals("2026-12-18", todayPreset.from)
        assertEquals("2026-12-18", todayPreset.to)
        assertEquals(2026, todayPreset.year)
        assertEquals("2026", todayPreset.yearText)

        val customFrom = OwnerReportsStateRules.fromChanged(todayPreset, "2026-12-01")
        assertEquals(OwnerReportPreset.CUSTOM, customFrom.preset)
        assertEquals("2026-12-01", customFrom.from)
        val customTo = OwnerReportsStateRules.toChanged(customFrom, "2026-12-15")
        assertEquals(OwnerReportPreset.CUSTOM, customTo.preset)
        assertEquals("2026-12-15", customTo.to)

        val yearChanged = OwnerReportsStateRules.yearTextChanged(customTo, "2027")
        assertEquals("2027", yearChanged.yearText)
        assertEquals(2027, yearChanged.year)
        assertEquals(0, OwnerReportsStateRules.yearTextChanged(customTo, "").year)

        val started = OwnerReportsStateRules.loadStarted(
            customTo.copy(errorMessage = "old"),
            refreshing = false
        )
        assertTrue(started.isLoading)
        assertFalse(started.isRefreshing)
        assertNull(started.errorMessage)
        assertTrue(started.showInitialLoading)

        val report = OwnerReportDto(
            daily = listOf(DailyMetricDto(date = "2026-12-02", income = 100.0, orderCount = 2, paidOrderCount = 1)),
            monthly = listOf(MonthlyMetricDto(month = "2026-12", income = 500.0, orderCount = 4, paidOrderCount = 2)),
            paymentMethods = listOf(PaymentMethodTotalDto(method = "CASH", count = 1, amount = 100.0)),
            transactions = listOf(ReportTransactionDto(orderCode = "ST-1", amount = 100.0)),
            busiestDays = listOf(DailyMetricDto(date = "2026-12-02", orderCount = 2)),
            rangeIncome = 100.0,
            rangePaidOrders = 1,
            averageOrderValue = 100.0
        )
        val succeeded = OwnerReportsStateRules.loadSucceeded(started, report)
        assertFalse(succeeded.isLoading)
        assertFalse(succeeded.isRefreshing)
        assertFalse(succeeded.showInitialLoading)
        assertNull(succeeded.errorMessage)
        assertEquals(1, succeeded.rangePaidOrders)
        assertEquals(100.0, succeeded.rangeIncome, 0.0001)
        assertEquals(100.0, succeeded.averageOrderValue, 0.0001)
        assertEquals(1, succeeded.transactions.size)
        assertEquals(1, succeeded.paymentMethods.size)
        assertEquals(1, succeeded.busiestDays.size)
        assertEquals(15, succeeded.daily.size)
        assertEquals(0.0, succeeded.daily.first().income, 0.0001)
        assertEquals(100.0, succeeded.daily[1].income, 0.0001)
        assertEquals(0.0, succeeded.daily.last().income, 0.0001)
        assertEquals(12, succeeded.monthly.size)
        assertEquals(500.0, succeeded.monthly.last().income, 0.0001)
        assertTrue(succeeded.hasMonthlyIncome)

        val refreshing = OwnerReportsStateRules.loadStarted(succeeded, refreshing = true)
        assertFalse(refreshing.isLoading)
        assertTrue(refreshing.isRefreshing)
        assertTrue(refreshing.isBusy)
        assertFalse(refreshing.showInitialLoading)

        val failed = OwnerReportsStateRules.loadFailed(refreshing, "network")
        assertFalse(failed.isLoading)
        assertFalse(failed.isRefreshing)
        assertEquals("network", failed.errorMessage)
        assertEquals(100.0, failed.rangeIncome, 0.0001)
        assertEquals(1, failed.transactions.size)

        val unauthorized = OwnerReportsStateRules.unauthorizedReset(
            failed.copy(isLoading = true, isRefreshing = true)
        )
        assertFalse(unauthorized.isLoading)
        assertFalse(unauthorized.isRefreshing)
        assertEquals("network", unauthorized.errorMessage)
    }

    @Test
    fun `print html escapes content and includes report sections`() {
        val html = OwnerReportPrintHtml.build(
            OwnerReportPrintModel(
                shopName = "<Acme & \"Co\">",
                subtitle = "Paid income report · 2026-12-01 to 2026-12-18",
                generated = "Income counts recorded PAID payments only. Generated Dec 18, 2026, 10:00:00 AM (Asia/Manila).",
                sections = listOf(
                    OwnerReportPrintSection(
                        title = "Transaction records",
                        headers = listOf("Order code", "Amount"),
                        rows = listOf(listOf("ST-1", "₱150.50")),
                        footer = listOf("Total paid income", "₱150.50")
                    ),
                    OwnerReportPrintSection(
                        title = "Daily Paid Income",
                        emptyMessage = "No paid income for this period."
                    )
                )
            )
        )

        assertTrue(html.startsWith("<!DOCTYPE html>"))
        assertTrue(html.contains("&lt;Acme &amp; &quot;Co&quot;&gt;"))
        assertTrue(html.contains("Transaction records"))
        assertTrue(html.contains("<tfoot><tr>"))
        assertTrue(html.contains("₱150.50"))
        assertTrue(html.contains("No paid income for this period."))
        assertTrue(html.contains("class=\"num\""))
        assertFalse(html.contains("<Acme"))
        assertEquals("a &lt;b&gt; &amp; &quot;c&quot; &#39;d&#39;", OwnerReportPrintHtml.escape("a <b> & \"c\" 'd'"))
    }

    private fun httpException(code: Int, body: String): HttpException {
        val responseBody = body.toResponseBody("application/json".toMediaType())
        return HttpException(Response.error<String>(code, responseBody))
    }
}
