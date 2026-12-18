package com.example.spindletrack_android.ui.owner

import com.example.spindletrack_android.data.api.DailyMetricDto
import com.example.spindletrack_android.data.api.OwnerReportDto
import com.example.spindletrack_android.data.api.PaymentMethodTotalDto
import com.example.spindletrack_android.data.api.ReportTransactionDto
import com.example.spindletrack_android.data.owner.OwnerReportDailyPoint
import com.example.spindletrack_android.data.owner.OwnerReportMonthlyPoint
import com.example.spindletrack_android.data.owner.OwnerReportPeriod
import com.example.spindletrack_android.data.owner.OwnerReportPreset
import com.example.spindletrack_android.data.owner.OwnerReportsRules
import java.time.LocalDate

data class OwnerReportsUiState(
    val preset: OwnerReportPreset = OwnerReportPreset.LAST_30_DAYS,
    val from: String = "",
    val to: String = "",
    val year: Int = 0,
    val yearText: String = "",
    val data: OwnerReportDto? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
) {
    val daily: List<OwnerReportDailyPoint>
        get() = OwnerReportsRules.rangeRows(data?.daily, from, to)

    val monthly: List<OwnerReportMonthlyPoint>
        get() = OwnerReportsRules.monthlyRows(data?.monthly, year)

    val hasMonthlyIncome: Boolean
        get() = OwnerReportsRules.hasMonthlyIncome(monthly)

    val paymentMethods: List<PaymentMethodTotalDto>
        get() = data?.paymentMethods.orEmpty()

    val transactions: List<ReportTransactionDto>
        get() = data?.transactions.orEmpty()

    val busiestDays: List<DailyMetricDto>
        get() = data?.busiestDays.orEmpty()

    val rangeIncome: Double
        get() = OwnerReportsRules.rangeIncome(data)

    val rangePaidOrders: Int
        get() = OwnerReportsRules.rangePaidOrders(data)

    val averageOrderValue: Double
        get() = OwnerReportsRules.averageOrderValue(data)

    val isBusy: Boolean
        get() = isLoading || isRefreshing

    val showInitialLoading: Boolean
        get() = isLoading && data == null
}

object OwnerReportsStateRules {
    fun initial(today: LocalDate = OwnerReportsRules.today()): OwnerReportsUiState {
        val period = OwnerReportsRules.defaultPeriod(today)
        return OwnerReportsUiState(
            preset = period.preset,
            from = period.from,
            to = period.to,
            year = period.year,
            yearText = period.year.toString()
        )
    }

    fun periodApplied(
        state: OwnerReportsUiState,
        period: OwnerReportPeriod
    ): OwnerReportsUiState = state.copy(
        preset = period.preset,
        from = period.from,
        to = period.to,
        year = period.year,
        yearText = period.year.toString()
    )

    fun fromChanged(state: OwnerReportsUiState, from: String): OwnerReportsUiState =
        state.copy(preset = OwnerReportPreset.CUSTOM, from = from)

    fun toChanged(state: OwnerReportsUiState, to: String): OwnerReportsUiState =
        state.copy(preset = OwnerReportPreset.CUSTOM, to = to)

    fun yearTextChanged(state: OwnerReportsUiState, text: String): OwnerReportsUiState =
        state.copy(yearText = text, year = text.toIntOrNull() ?: 0)

    fun loadStarted(
        state: OwnerReportsUiState,
        refreshing: Boolean
    ): OwnerReportsUiState = state.copy(
        isLoading = !refreshing,
        isRefreshing = refreshing,
        errorMessage = null
    )

    fun loadSucceeded(
        state: OwnerReportsUiState,
        data: OwnerReportDto
    ): OwnerReportsUiState = state.copy(
        data = data,
        isLoading = false,
        isRefreshing = false,
        errorMessage = null
    )

    fun loadFailed(
        state: OwnerReportsUiState,
        message: String
    ): OwnerReportsUiState = state.copy(
        isLoading = false,
        isRefreshing = false,
        errorMessage = message
    )

    fun unauthorizedReset(state: OwnerReportsUiState): OwnerReportsUiState =
        state.copy(isLoading = false, isRefreshing = false)
}
