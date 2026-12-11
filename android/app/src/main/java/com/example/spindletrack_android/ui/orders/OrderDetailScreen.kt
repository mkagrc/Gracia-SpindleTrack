package com.example.spindletrack_android.ui.orders

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.spindletrack_android.R
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.CustomerOrderDetailResponse
import com.example.spindletrack_android.data.api.CustomerOrderSummary
import com.example.spindletrack_android.data.api.CustomerPaymentEvent
import com.example.spindletrack_android.data.api.OrderInvoice
import com.example.spindletrack_android.data.orders.LaundryStage
import com.example.spindletrack_android.data.orders.OrderFormatters
import com.example.spindletrack_android.data.orders.OrderStatusRealtimeListener
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.google.firebase.database.FirebaseDatabase

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterialApi::class)
@Composable
fun OrderDetailScreen(
    orderId: String,
    repository: AuthRepository,
    firebaseDatabase: FirebaseDatabase,
    onNavigateBack: () -> Unit,
    onSessionExpired: () -> Unit,
    modifier: Modifier = Modifier,
    detailViewModel: OrderDetailViewModel = viewModel(
        key = "order_detail_$orderId",
        factory = OrderDetailViewModel.provideFactory(
            orderId = orderId,
            repository = repository,
            onUnauthorized = onSessionExpired
        )
    )
) {
    val state by detailViewModel.uiState.collectAsState()
    val context = LocalContext.current

    val realtimeListener = remember(firebaseDatabase, detailViewModel) {
        OrderStatusRealtimeListener(
            firebaseDatabase = firebaseDatabase,
            tracker = detailViewModel.realtimeTracker,
            onPermissionError = { detailViewModel.enablePollingFallback() }
        )
    }

    DisposableEffect(orderId) {
        realtimeListener.subscribe(listOf(orderId))
        onDispose {
            realtimeListener.dispose()
            detailViewModel.stopPollingFallback()
        }
    }

    val pullRefreshState = rememberPullRefreshState(
        refreshing = state.isRefreshing,
        onRefresh = detailViewModel::refresh
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = state.detail?.order?.orderCode?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.order_detail_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.navigate_back)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
                Divider(color = MaterialTheme.colorScheme.outline)
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .pullRefresh(pullRefreshState)
        ) {
            when {
                state.isLoading && state.detail == null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.order_detail_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                state.detail == null && !state.errorMessage.isNullOrBlank() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        SpindleTrackCard {
                            Text(
                                text = stringResource(R.string.order_detail_error_title),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = state.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Button(
                                onClick = detailViewModel::load,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(24.dp)
                            ) {
                                Text(stringResource(R.string.retry_button))
                            }
                        }
                    }
                }

                state.detail?.order != null -> {
                    val detail = state.detail!!
                    val order = detail.order!!
                    val currentStage = state.effectiveStage ?: order.stage
                    OrderDetailContent(
                        detail = detail,
                        order = order,
                        currentStage = currentStage,
                        errorMessage = state.errorMessage,
                        onRetry = detailViewModel::load,
                        onShareInvoice = { invoice ->
                            val text = OrderFormatters.buildShareInvoiceText(invoice, order.orderCode)
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.invoice_share_subject, order.orderCode))
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(
                                Intent.createChooser(sendIntent, context.getString(R.string.share_invoice))
                            )
                        }
                    )
                }
            }

            PullRefreshIndicator(
                refreshing = state.isRefreshing,
                state = pullRefreshState,
                modifier = Modifier.align(Alignment.TopCenter),
                contentColor = BrandBlue
            )
        }
    }
}

@Composable
private fun OrderDetailContent(
    detail: CustomerOrderDetailResponse,
    order: CustomerOrderSummary,
    currentStage: String?,
    errorMessage: String?,
    onRetry: () -> Unit,
    onShareInvoice: (OrderInvoice) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!errorMessage.isNullOrBlank()) {
            SpindleTrackCard {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                Button(
                    onClick = onRetry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Text(stringResource(R.string.retry_button))
                }
            }
        }

        // 1. Header Card
        SpindleTrackCard {
            Text(
                text = order.orderCode.ifBlank { stringResource(R.string.order_fallback_code) },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = order.shopName?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.default_shop_name),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StagePill(stage = currentStage)
                PaymentPill(paymentStatus = order.paymentStatus)
            }
        }

        // 2. Stage Stepper Card
        SpindleTrackCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.order_progress_title),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = LaundryStage.displayLabel(currentStage),
                    style = MaterialTheme.typography.labelLarge,
                    color = BrandBlue
                )
            }
            OrderStageStepper(
                currentStage = currentStage,
                history = detail.history
            )
        }

        // 3. Order Info Card
        SpindleTrackCard {
            Text(
                text = stringResource(R.string.order_info_title),
                style = MaterialTheme.typography.titleLarge
            )
            DetailKeyValueRow(
                label = stringResource(R.string.order_info_service),
                value = order.serviceName?.takeIf { it.isNotBlank() } ?: "—"
            )
            DetailKeyValueRow(
                label = stringResource(R.string.order_info_quantity),
                value = OrderFormatters.formatQuantity(
                    quantity = order.effectiveQuantity,
                    unit = order.effectiveUnit,
                    billingType = order.billingType
                )
            )
            if (order.actualWeightKg != null && order.actualWeightKg > 0.0) {
                DetailKeyValueRow(
                    label = stringResource(R.string.order_info_actual_weight),
                    value = OrderFormatters.formatQuantity(order.actualWeightKg, "kg", "PER_KG")
                )
            }
            if (!order.notes.isNullOrBlank()) {
                DetailKeyValueRow(
                    label = stringResource(R.string.order_info_notes),
                    value = order.notes
                )
            }
            DetailKeyValueRow(
                label = stringResource(R.string.order_info_payment_pref),
                value = "${OrderFormatters.formatPaymentPreference(order.paymentMethodPreference)} · ${
                    OrderFormatters.formatPaymentTiming(order.paymentTiming)
                }"
            )
            DetailKeyValueRow(
                label = stringResource(R.string.order_info_created),
                value = OrderFormatters.formatDateTime(order.createdAt)
            )
        }

        // 4. Payment Card (with separated slot for future PayPal action)
        SpindleTrackCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.payment_card_title),
                    style = MaterialTheme.typography.titleLarge
                )
                PaymentPill(paymentStatus = order.paymentStatus)
            }
            DetailKeyValueRow(
                label = stringResource(R.string.payment_total),
                value = OrderFormatters.formatPhp(detail.invoice?.total ?: order.totalPrice)
            )
            DetailKeyValueRow(
                label = stringResource(R.string.payment_method_label),
                value = OrderFormatters.formatPaymentMethod(detail.invoice?.paymentMethod ?: order.paymentMethod)
            )
            val paidAt = detail.invoice?.paidAt ?: order.paidAt
            if (!paidAt.isNullOrBlank()) {
                DetailKeyValueRow(
                    label = stringResource(R.string.payment_paid_at),
                    value = OrderFormatters.formatDateTime(paidAt)
                )
            }
            FuturePayWithPayPalSlot(order = order)
        }

        // 5. Payment History Card (when present)
        if (detail.paymentHistory.isNotEmpty()) {
            PaymentHistoryCard(events = detail.paymentHistory)
        }

        // 6. Invoice Card (only when invoice exists / PAID)
        detail.invoice?.let { invoice ->
            InvoiceCard(
                invoice = invoice,
                fallbackOrderCode = order.orderCode,
                onShareClick = { onShareInvoice(invoice) }
            )
        }
    }
}

/**
 * Separated slot reserved for the future "Pay with PayPal" button.
 * Intentionally renders nothing until PayPal checkout is implemented in a later phase.
 */
@Composable
fun FuturePayWithPayPalSlot(
    @Suppress("UNUSED_PARAMETER") order: CustomerOrderSummary,
    modifier: Modifier = Modifier
) {
    // Reserved slot for future PayPal button integration.
    Box(modifier = modifier)
}

@Composable
private fun PaymentHistoryCard(events: List<CustomerPaymentEvent>) {
    SpindleTrackCard {
        Text(
            text = stringResource(R.string.payment_history_title),
            style = MaterialTheme.typography.titleLarge
        )
        events.forEachIndexed { index, event ->
            if (index > 0) {
                Divider(color = MaterialTheme.colorScheme.outline)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = OrderFormatters.formatPaymentMethod(event.method),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = OrderFormatters.formatDateTime(event.occurredAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                PaymentPill(paymentStatus = event.status)
            }
        }
    }
}

@Composable
private fun InvoiceCard(
    invoice: OrderInvoice,
    fallbackOrderCode: String,
    onShareClick: () -> Unit
) {
    SpindleTrackCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.invoice_title),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = invoice.orderCode ?: fallbackOrderCode,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onShareClick,
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.share_invoice))
            }
        }

        Divider(color = MaterialTheme.colorScheme.outline)

        if (!invoice.shopName.isNullOrBlank()) {
            DetailKeyValueRow(label = stringResource(R.string.invoice_shop), value = invoice.shopName)
        }
        if (!invoice.shopContactNumber.isNullOrBlank()) {
            DetailKeyValueRow(label = stringResource(R.string.invoice_shop_contact), value = invoice.shopContactNumber)
        }
        if (!invoice.customerName.isNullOrBlank()) {
            DetailKeyValueRow(label = stringResource(R.string.invoice_billed_to), value = invoice.customerName)
        }

        Divider(color = MaterialTheme.colorScheme.outline)

        val service = invoice.service
        val qty = invoice.billedWeightKg ?: invoice.quantity
        val qtyLabel = OrderFormatters.formatQuantity(qty, invoice.quantityUnit, service?.billingType)
        InvoiceLineRow(
            title = service?.name ?: stringResource(R.string.default_service_name),
            subtitle = qtyLabel,
            amount = OrderFormatters.formatPhp(invoice.serviceSubtotal)
        )

        invoice.addOns.forEach { addOn ->
            val unitSuffix = addOn.unit?.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""
            InvoiceLineRow(
                title = addOn.name ?: stringResource(R.string.default_addon_name),
                subtitle = "x${addOn.quantity}$unitSuffix",
                amount = OrderFormatters.formatPhp(addOn.lineTotal)
            )
        }

        Divider(color = MaterialTheme.colorScheme.outline)

        InvoiceTotalRow(
            label = stringResource(R.string.invoice_service_subtotal),
            amount = OrderFormatters.formatPhp(invoice.serviceSubtotal),
            bold = false
        )
        InvoiceTotalRow(
            label = stringResource(R.string.invoice_addons_subtotal),
            amount = OrderFormatters.formatPhp(invoice.addOnsSubtotal),
            bold = false
        )
        InvoiceTotalRow(
            label = stringResource(R.string.invoice_total),
            amount = OrderFormatters.formatPhp(invoice.total),
            bold = true
        )
    }
}

@Composable
private fun DetailKeyValueRow(
    label: String,
    value: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun InvoiceLineRow(
    title: String,
    subtitle: String,
    amount: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = amount,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun InvoiceTotalRow(
    label: String,
    amount: String,
    bold: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = amount,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
