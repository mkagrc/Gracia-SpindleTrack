package com.example.spindletrack_android.ui.owner

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.api.PaymentMethodTotalDto
import com.example.spindletrack_android.data.api.ReportTransactionDto
import com.example.spindletrack_android.data.owner.OwnerReportPreset
import com.example.spindletrack_android.data.owner.OwnerReportsRules
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.CardBorder
import com.example.spindletrack_android.ui.theme.SlateMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneOffset

private val ReportIconBg = Color(0xFFE0F7FA)
private val ReportIconTint = Color(0xFF0E7490)
private val ReportNavyMid = Color(0xFF0F2A52)
private val ReportNavyEnd = Color(0xFF123A78)
private val ReportCyanLight = Color(0xFFA5F3FC)
private val ReportCyanIcon = Color(0xFF67E8F9)
private val ReportNeutralChipBg = Color(0xFFF1F5F9)
private val ReportNeutralChipText = Color(0xFF475569)

@OptIn(ExperimentalMaterialApi::class, ExperimentalMaterial3Api::class)
@Composable
fun OwnerReportsScreen(
    viewModel: OwnerReportsViewModel,
    shopName: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val pullRefreshState = rememberPullRefreshState(
        refreshing = state.isRefreshing,
        onRefresh = viewModel::refresh
    )
    var showFromPicker by rememberSaveable { mutableStateOf(false) }
    var showToPicker by rememberSaveable { mutableStateOf(false) }

    val resolvedShop = OwnerReportsRules.nonEmptyOr(
        shopName,
        stringResource(R.string.owner_reports_shop_fallback)
    )
    val today = OwnerReportsRules.today()
    val fromLabel = OwnerReportsRules.nonEmptyOr(state.data?.from, state.from)
    val toLabel = OwnerReportsRules.nonEmptyOr(state.data?.to, state.to)

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val snapshot = viewModel.uiState.value
            val content = OwnerReportsRules.csvContent(
                shopName = resolvedShop,
                from = snapshot.from,
                to = snapshot.to,
                rangeIncome = snapshot.rangeIncome,
                transactions = snapshot.transactions
            )
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
                        output.write(content.toByteArray(Charsets.UTF_8))
                    } ?: error("No output stream")
                }.isSuccess
            }
            snackbarHostState.showSnackbar(
                context.getString(
                    if (saved) R.string.owner_reports_csv_saved else R.string.owner_reports_csv_failed
                )
            )
        }
    }

    BackHandler { onBack() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pullRefresh(pullRefreshState)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                ReportHeader(
                    onBack = onBack,
                    onPrint = {
                        val current = viewModel.uiState.value
                        printOwnerReport(
                            context = context,
                            model = buildOwnerReportPrintModel(
                                context = context,
                                state = current,
                                shopName = resolvedShop,
                                fromLabel = OwnerReportsRules.nonEmptyOr(current.data?.from, current.from),
                                toLabel = OwnerReportsRules.nonEmptyOr(current.data?.to, current.to)
                            ),
                            jobTitle = context.getString(R.string.owner_reports_print_job)
                        )
                    },
                    onExportCsv = {
                        csvLauncher.launch(OwnerReportsRules.csvFilename(state.from, state.to))
                    },
                    csvEnabled = state.transactions.isNotEmpty(),
                    onRefresh = viewModel::refresh,
                    refreshEnabled = !state.isBusy
                )
            }

            item(key = "filters") {
                ReportFiltersCard(
                    state = state,
                    onSelectPreset = viewModel::selectPreset,
                    onPickFrom = { showFromPicker = true },
                    onPickTo = { showToPicker = true },
                    onYearChange = viewModel::setYearText
                )
            }

            state.errorMessage?.takeIf { it.isNotBlank() }?.let { message ->
                item(key = "error") {
                    ReportErrorCard(message = message, onRetry = viewModel::retry)
                }
            }

            if (state.showInitialLoading) {
                item(key = "loading") {
                    ReportInitialLoading()
                }
            } else if (state.data != null) {
                val daily = state.daily
                val monthly = state.monthly
                val paymentMethods = state.paymentMethods
                val transactions = state.transactions
                val busiestDays = state.busiestDays

                item(key = "summary_top") {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ReportStatCard(
                            title = stringResource(R.string.owner_reports_total_paid_income),
                            value = OwnerReportsRules.money(state.rangeIncome),
                            caption = stringResource(
                                R.string.owner_reports_range_caption,
                                fromLabel,
                                toLabel
                            ),
                            icon = Icons.Filled.AccountBalanceWallet,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        ReportStatCard(
                            title = stringResource(R.string.owner_reports_paid_orders),
                            value = state.rangePaidOrders.toString(),
                            caption = stringResource(R.string.owner_reports_paid_orders_caption),
                            icon = Icons.Filled.CheckCircle,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }

                item(key = "summary_bottom") {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ReportStatCard(
                            title = stringResource(R.string.owner_reports_average_order_value),
                            value = OwnerReportsRules.money(state.averageOrderValue),
                            caption = stringResource(R.string.owner_reports_average_order_caption),
                            icon = Icons.Filled.BarChart,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        ReportPaymentMethodsCard(
                            rows = paymentMethods,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }

                item(key = "today_card") {
                    ReportPeriodMetricCard(
                        label = stringResource(
                            R.string.owner_reports_today_label,
                            OwnerReportsRules.nonEmptyOr(state.data?.today?.date, today.toString())
                        ),
                        income = state.data?.today?.income ?: 0.0,
                        orderCount = state.data?.today?.orderCount ?: 0,
                        paidOrderCount = state.data?.today?.paidOrderCount ?: 0,
                        icon = Icons.Filled.AccountBalanceWallet,
                        navy = false
                    )
                }

                item(key = "month_card") {
                    ReportPeriodMetricCard(
                        label = stringResource(
                            R.string.owner_reports_this_month_label,
                            OwnerReportsRules.nonEmptyOr(
                                state.data?.thisMonth?.month,
                                today.toString().take(7)
                            )
                        ),
                        income = state.data?.thisMonth?.income ?: 0.0,
                        orderCount = state.data?.thisMonth?.orderCount ?: 0,
                        paidOrderCount = state.data?.thisMonth?.paidOrderCount ?: 0,
                        icon = Icons.Filled.BarChart,
                        navy = true
                    )
                }

                item(key = "daily_chart") {
                    SpindleTrackCard(contentPadding = 16.dp) {
                        Text(
                            text = stringResource(R.string.owner_reports_daily_chart_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (state.rangePaidOrders > 0) {
                            ReportDailyChart(points = daily)
                        } else {
                            ReportEmptyState(
                                title = stringResource(R.string.owner_reports_daily_empty_title),
                                body = stringResource(R.string.owner_reports_daily_empty_body)
                            )
                        }
                    }
                }

                item(key = "monthly_chart") {
                    SpindleTrackCard(contentPadding = 16.dp) {
                        Text(
                            text = stringResource(
                                R.string.owner_reports_monthly_chart_title,
                                state.year
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (state.hasMonthlyIncome) {
                            ReportMonthlyChart(points = monthly)
                        } else {
                            ReportEmptyState(
                                title = stringResource(
                                    R.string.owner_reports_monthly_empty_title,
                                    state.year
                                ),
                                body = stringResource(R.string.owner_reports_monthly_empty_body)
                            )
                        }
                    }
                }

                if (transactions.isEmpty()) {
                    item(key = "transactions_empty") {
                        SpindleTrackCard(contentPadding = 16.dp) {
                            ReportSectionHeader(count = 0)
                            ReportEmptyState(
                                title = stringResource(R.string.owner_reports_transactions_empty_title),
                                body = stringResource(R.string.owner_reports_transactions_empty_body)
                            )
                        }
                    }
                } else {
                    item(key = "transactions_header") {
                        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                            ReportSectionHeader(count = transactions.size)
                        }
                    }
                    itemsIndexed(
                        items = transactions,
                        key = { index, row ->
                            "transaction_${index}_${row.orderCode.orEmpty()}_${row.paidAt.orEmpty()}"
                        }
                    ) { _, row ->
                        ReportTransactionCard(row = row)
                    }
                    item(key = "transactions_footer") {
                        ReportTransactionFooter(
                            rangeIncome = state.rangeIncome,
                            rangePaidOrders = state.rangePaidOrders
                        )
                    }
                }

                item(key = "busiest") {
                    ReportBusiestCard(rows = busiestDays)
                }
            }
        }

        PullRefreshIndicator(
            refreshing = state.isRefreshing,
            state = pullRefreshState,
            modifier = Modifier.align(Alignment.TopCenter),
            contentColor = BrandBlue
        )
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }

    if (showFromPicker) {
        ReportDatePickerDialog(
            title = stringResource(R.string.owner_reports_from),
            initial = state.from,
            onConfirm = viewModel::setFrom,
            onDismiss = { showFromPicker = false }
        )
    }
    if (showToPicker) {
        ReportDatePickerDialog(
            title = stringResource(R.string.owner_reports_to),
            initial = state.to,
            onConfirm = viewModel::setTo,
            onDismiss = { showToPicker = false }
        )
    }
}

@Composable
private fun ReportHeader(
    onBack: () -> Unit,
    onPrint: () -> Unit,
    onExportCsv: () -> Unit,
    csvEnabled: Boolean,
    onRefresh: () -> Unit,
    refreshEnabled: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.navigate_back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.owner_reports_eyebrow),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = BrandBlue
                )
                Text(
                    text = stringResource(R.string.owner_reports_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }
        Text(
            text = stringResource(R.string.owner_reports_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReportActionButton(
                label = stringResource(R.string.owner_reports_print_report),
                icon = Icons.Filled.Print,
                onClick = onPrint,
                enabled = true
            )
            ReportActionButton(
                label = stringResource(R.string.owner_reports_export_csv),
                icon = Icons.Filled.FileDownload,
                onClick = onExportCsv,
                enabled = csvEnabled
            )
            ReportActionButton(
                label = stringResource(R.string.owner_reports_refresh),
                icon = Icons.Filled.Refresh,
                onClick = onRefresh,
                enabled = refreshEnabled
            )
        }
    }
}

@Composable
private fun ReportActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.height(48.dp),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun ReportFiltersCard(
    state: OwnerReportsUiState,
    onSelectPreset: (OwnerReportPreset) -> Unit,
    onPickFrom: () -> Unit,
    onPickTo: () -> Unit,
    onYearChange: (String) -> Unit
) {
    SpindleTrackCard(contentPadding = 16.dp) {
        ReportPresetSelector(
            selected = state.preset,
            onSelect = onSelectPreset
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ReportDateField(
                label = stringResource(R.string.owner_reports_from),
                value = state.from,
                onClick = onPickFrom,
                modifier = Modifier.weight(1f)
            )
            ReportDateField(
                label = stringResource(R.string.owner_reports_to),
                value = state.to,
                onClick = onPickTo,
                modifier = Modifier.weight(1f)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.owner_reports_year),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = state.yearText,
                onValueChange = onYearChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                )
            )
        }
        Text(
            text = stringResource(R.string.owner_reports_helper),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ReportPresetSelector(
    selected: OwnerReportPreset,
    onSelect: (OwnerReportPreset) -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val containerColor = if (isDark) MaterialTheme.colorScheme.surfaceVariant else Color(0xFFEEF3F9)
    val selectedTextColor = Color.White
    val unselectedTextColor = if (isDark) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF475569)
    val periodDescription = stringResource(R.string.owner_reports_period)
    val options = listOf(
        OwnerReportPreset.TODAY to R.string.owner_reports_preset_today,
        OwnerReportPreset.LAST_7_DAYS to R.string.owner_reports_preset_7,
        OwnerReportPreset.THIS_MONTH to R.string.owner_reports_preset_month,
        OwnerReportPreset.LAST_30_DAYS to R.string.owner_reports_preset_30
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = periodDescription },
        shape = RoundedCornerShape(999.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            options.forEach { (preset, labelRes) ->
                val isSelected = selected == preset
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (isSelected) ReportNavyColor else Color.Transparent
                        )
                        .selectable(
                            selected = isSelected,
                            onClick = { onSelect(preset) },
                            role = Role.Tab
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(labelRes),
                        modifier = Modifier.padding(horizontal = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) selectedTextColor else unselectedTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun ReportDateField(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = onClick),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = OwnerReportsRules.nonEmptyOr(value, OwnerReportsRules.NOT_RECORDED),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Filled.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportDatePickerDialog(
    title: String,
    initial: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val initialMillis = OwnerReportsRules.parseDate(initial)
        ?.atStartOfDay(ZoneOffset.UTC)
        ?.toInstant()
        ?.toEpochMilli()
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = datePickerState.selectedDateMillis
                    if (millis != null) {
                        val date = Instant.ofEpochMilli(millis)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                            .toString()
                        onConfirm(date)
                    }
                    onDismiss()
                },
                modifier = Modifier.height(48.dp)
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    ) {
        DatePicker(
            state = datePickerState,
            title = {
                Text(
                    text = title,
                    modifier = Modifier.padding(start = 24.dp, top = 16.dp),
                    style = MaterialTheme.typography.titleLarge
                )
            }
        )
    }
}

@Composable
private fun ReportStatCard(
    title: String,
    value: String,
    caption: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ReportIconBg
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = ReportIconTint,
                        modifier = Modifier
                            .padding(7.dp)
                            .size(16.dp)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ReportPaymentMethodsCard(
    rows: List<PaymentMethodTotalDto>,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.owner_reports_payment_methods),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ReportIconBg
                ) {
                    Icon(
                        imageVector = Icons.Filled.Payments,
                        contentDescription = null,
                        tint = ReportIconTint,
                        modifier = Modifier
                            .padding(7.dp)
                            .size(16.dp)
                    )
                }
            }
            if (rows.isEmpty()) {
                Text(
                    text = stringResource(R.string.owner_reports_no_paid_payments_range),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.owner_reports_payment_method_count,
                                    OwnerReportsRules.paymentMethodLabel(row.method),
                                    row.count
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = OwnerReportsRules.money(row.amount),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportPeriodMetricCard(
    label: String,
    income: Double,
    orderCount: Int,
    paidOrderCount: Int,
    icon: ImageVector,
    navy: Boolean,
    modifier: Modifier = Modifier
) {
    val createdText = pluralStringResource(
        R.plurals.owner_reports_order_created_count,
        orderCount,
        orderCount
    )
    val paidText = pluralStringResource(
        R.plurals.owner_reports_paid_order_count,
        paidOrderCount,
        paidOrderCount
    )
    val subText = stringResource(
        R.string.owner_reports_period_counts,
        createdText,
        paidText
    )
    if (navy) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(ReportNavyColor, ReportNavyMid, ReportNavyEnd)
                    )
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ReportCyanLight
                    )
                    Text(
                        text = OwnerReportsRules.money(income),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        text = subText,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.68f)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.12f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = ReportCyanIcon,
                        modifier = Modifier
                            .padding(9.dp)
                            .size(20.dp)
                    )
                }
            }
        }
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shadowElevation = 2.dp
        ) {
            Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .background(ReportFillColor)
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(18.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = OwnerReportsRules.money(income),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = subText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ReportIconBg
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = ReportIconTint,
                            modifier = Modifier
                                .padding(9.dp)
                                .size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportSectionHeader(count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.owner_reports_transactions_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = pluralStringResource(
                R.plurals.owner_reports_paid_payment_count,
                count,
                count
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ReportTransactionCard(row: ReportTransactionDto) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = OwnerReportsRules.transactionOrderCode(row),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = OwnerReportsRules.money(row.amount),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            ReportField(
                label = stringResource(R.string.owner_reports_col_customer),
                value = OwnerReportsRules.transactionCustomer(row)
            )
            ReportField(
                label = stringResource(R.string.owner_reports_col_service),
                value = OwnerReportsRules.transactionService(row)
            )
            ReportField(
                label = stringResource(R.string.owner_reports_col_payment_method),
                value = OwnerReportsRules.paymentMethodLabel(row.paymentMethod)
            )
            ReportField(
                label = stringResource(R.string.owner_reports_col_paid_at),
                value = OwnerReportsRules.paidStamp(row.paidAt)
            )
        }
    }
}

@Composable
private fun ReportField(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ReportTransactionFooter(
    rangeIncome: Double,
    rangePaidOrders: Int
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.owner_reports_total_paid_income),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = pluralStringResource(
                        R.plurals.owner_reports_paid_order_count,
                        rangePaidOrders,
                        rangePaidOrders
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = OwnerReportsRules.money(rangeIncome),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun ReportBusiestCard(rows: List<com.example.spindletrack_android.data.api.DailyMetricDto>) {
    SpindleTrackCard(contentPadding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.owner_reports_busiest_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.owner_reports_busiest_action),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(
                imageVector = Icons.Filled.BarChart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
        if (rows.isEmpty()) {
            Text(
                text = stringResource(R.string.owner_reports_busiest_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            val maxCount = rows.maxOf { it.orderCount ?: it.orders ?: 0 }.coerceAtLeast(1)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEachIndexed { index, row ->
                    val count = row.orderCount ?: row.orders ?: 0
                    val fraction = (count.toFloat() / maxCount).coerceIn(0.06f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (index == 0) ReportNavyColor else ReportNeutralChipBg
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = (index + 1).toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (index == 0) Color.White else ReportNeutralChipText
                                )
                            }
                            Text(
                                text = OwnerReportsRules.busiestDateLabel(row.date),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = stringResource(
                                    R.string.owner_reports_busiest_orders,
                                    count
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 36.dp)
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(ReportFillColor, ReportLineColor)
                                        )
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportErrorCard(
    message: String,
    onRetry: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f)
                )
            }
            TextButton(
                onClick = onRetry,
                modifier = Modifier.height(48.dp),
                contentPadding = PaddingValues(horizontal = 0.dp)
            ) {
                Text(
                    text = stringResource(R.string.owner_reports_try_again),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = TextDecoration.Underline,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

@Composable
private fun ReportInitialLoading() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(color = BrandBlue)
        Text(
            text = stringResource(R.string.owner_reports_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun buildOwnerReportPrintModel(
    context: Context,
    state: OwnerReportsUiState,
    shopName: String,
    fromLabel: String,
    toLabel: String
): OwnerReportPrintModel {
    val today = OwnerReportsRules.today()
    val summaryRows = listOf(
        listOf(
            context.getString(R.string.owner_reports_total_paid_income),
            OwnerReportsRules.money(state.rangeIncome)
        ),
        listOf(
            context.getString(R.string.owner_reports_paid_orders),
            state.rangePaidOrders.toString()
        ),
        listOf(
            context.getString(R.string.owner_reports_average_order_value),
            OwnerReportsRules.money(state.averageOrderValue)
        ),
        listOf(
            context.getString(
                R.string.owner_reports_today_label,
                OwnerReportsRules.nonEmptyOr(state.data?.today?.date, today.toString())
            ),
            OwnerReportsRules.money(state.data?.today?.income ?: 0.0)
        ),
        listOf(
            context.getString(
                R.string.owner_reports_this_month_label,
                OwnerReportsRules.nonEmptyOr(
                    state.data?.thisMonth?.month,
                    today.toString().take(7)
                )
            ),
            OwnerReportsRules.money(state.data?.thisMonth?.income ?: 0.0)
        )
    )
    val paymentMethodRows = state.paymentMethods.map { row ->
        listOf(
            context.getString(
                R.string.owner_reports_payment_method_count,
                OwnerReportsRules.paymentMethodLabel(row.method),
                row.count
            ),
            OwnerReportsRules.money(row.amount)
        )
    }
    val dailyHeaders = listOf(
        context.getString(R.string.owner_reports_col_date),
        context.getString(R.string.owner_reports_col_paid_income),
        context.getString(R.string.owner_reports_col_orders_created),
        context.getString(R.string.owner_reports_col_paid_orders)
    )
    val dailyRows = if (state.rangePaidOrders > 0) {
        state.daily.map { point ->
            listOf(
                point.date,
                OwnerReportsRules.money(point.income),
                point.orderCount.toString(),
                point.paidOrderCount.toString()
            )
        }
    } else {
        emptyList()
    }
    val monthlyHeaders = listOf(
        context.getString(R.string.owner_reports_col_month),
        context.getString(R.string.owner_reports_col_paid_income),
        context.getString(R.string.owner_reports_col_orders_created),
        context.getString(R.string.owner_reports_col_paid_orders)
    )
    val monthlyRows = if (state.hasMonthlyIncome) {
        state.monthly.map { point ->
            listOf(
                point.month,
                OwnerReportsRules.money(point.income),
                point.orderCount.toString(),
                point.paidOrderCount.toString()
            )
        }
    } else {
        emptyList()
    }
    val transactionRows = state.transactions.map { row ->
        listOf(
            OwnerReportsRules.transactionOrderCode(row),
            OwnerReportsRules.transactionCustomer(row),
            OwnerReportsRules.transactionService(row),
            OwnerReportsRules.paymentMethodLabel(row.paymentMethod),
            OwnerReportsRules.money(row.amount),
            OwnerReportsRules.paidStamp(row.paidAt)
        )
    }
    val transactionFooter = if (transactionRows.isNotEmpty()) {
        listOf(
            context.getString(R.string.owner_reports_total_paid_income),
            "",
            "",
            "",
            OwnerReportsRules.money(state.rangeIncome),
            context.resources.getQuantityString(
                R.plurals.owner_reports_paid_order_count,
                state.rangePaidOrders,
                state.rangePaidOrders
            )
        )
    } else {
        emptyList()
    }
    val busiestRows = state.busiestDays.map { row ->
        val count = row.orderCount ?: row.orders ?: 0
        listOf(
            OwnerReportsRules.busiestDateLabel(row.date),
            context.getString(R.string.owner_reports_busiest_orders, count)
        )
    }
    return OwnerReportPrintModel(
        shopName = shopName,
        subtitle = context.getString(R.string.owner_reports_print_subtitle, fromLabel, toLabel),
        generated = context.getString(
            R.string.owner_reports_print_generated,
            OwnerReportsRules.paidStamp(Instant.now().toString())
        ),
        sections = listOf(
            OwnerReportPrintSection(
                title = "",
                rows = summaryRows
            ),
            OwnerReportPrintSection(
                title = context.getString(R.string.owner_reports_payment_methods),
                emptyMessage = context.getString(R.string.owner_reports_no_paid_payments_range),
                rows = paymentMethodRows
            ),
            OwnerReportPrintSection(
                title = context.getString(R.string.owner_reports_daily_chart_title),
                emptyMessage = context.getString(
                    R.string.owner_reports_empty_message,
                    context.getString(R.string.owner_reports_daily_empty_title),
                    context.getString(R.string.owner_reports_daily_empty_body)
                ),
                headers = dailyHeaders,
                rows = dailyRows
            ),
            OwnerReportPrintSection(
                title = context.getString(
                    R.string.owner_reports_monthly_chart_title,
                    state.year
                ),
                emptyMessage = context.getString(
                    R.string.owner_reports_empty_message,
                    context.getString(
                        R.string.owner_reports_monthly_empty_title,
                        state.year
                    ),
                    context.getString(R.string.owner_reports_monthly_empty_body)
                ),
                headers = monthlyHeaders,
                rows = monthlyRows
            ),
            OwnerReportPrintSection(
                title = context.getString(R.string.owner_reports_transactions_title),
                emptyMessage = context.getString(
                    R.string.owner_reports_empty_message,
                    context.getString(R.string.owner_reports_transactions_empty_title),
                    context.getString(R.string.owner_reports_transactions_empty_body)
                ),
                headers = listOf(
                    context.getString(R.string.owner_reports_col_order_code),
                    context.getString(R.string.owner_reports_col_customer),
                    context.getString(R.string.owner_reports_col_service),
                    context.getString(R.string.owner_reports_col_payment_method),
                    context.getString(R.string.owner_reports_col_amount),
                    context.getString(R.string.owner_reports_col_paid_at)
                ),
                rows = transactionRows,
                footer = transactionFooter
            ),
            OwnerReportPrintSection(
                title = context.getString(R.string.owner_reports_busiest_title),
                emptyMessage = context.getString(R.string.owner_reports_busiest_empty),
                rows = busiestRows
            )
        )
    )
}
