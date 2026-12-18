package com.example.spindletrack_android.ui.orders

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.spindletrack_android.R
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.CustomerOrderDetailResponse
import com.example.spindletrack_android.data.api.CustomerOrderSummary
import com.example.spindletrack_android.data.api.CustomerPaymentEvent
import com.example.spindletrack_android.data.api.OrderInvoice
import com.example.spindletrack_android.data.api.OrderRatingDto
import com.example.spindletrack_android.data.api.ProfileResponse
import com.example.spindletrack_android.data.orders.CustomerPayPalRules
import com.example.spindletrack_android.data.orders.InvoicePdfRules
import com.example.spindletrack_android.data.orders.LaundryStage
import com.example.spindletrack_android.data.orders.OrderFormatters
import com.example.spindletrack_android.data.orders.OrderRatingRules
import com.example.spindletrack_android.data.orders.OrderStatusRealtimeListener
import com.example.spindletrack_android.data.orders.RatingEditState
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.components.StatusPill
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.CardBorder
import com.example.spindletrack_android.ui.theme.ErrorContainerLight
import com.example.spindletrack_android.ui.theme.ErrorOnContainerLight
import com.example.spindletrack_android.ui.theme.SlateMuted
import com.example.spindletrack_android.ui.theme.StatusPendingBg
import com.example.spindletrack_android.ui.theme.StatusProgress
import com.example.spindletrack_android.ui.theme.StatusProgressBg
import com.example.spindletrack_android.ui.theme.StatusReadyBg
import com.google.firebase.database.FirebaseDatabase
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterialApi::class)
@Composable
fun OrderDetailScreen(
    orderId: String,
    repository: AuthRepository,
    firebaseDatabase: FirebaseDatabase,
    onNavigateBack: () -> Unit,
    onSessionExpired: () -> Unit,
    modifier: Modifier = Modifier,
    customerFullName: String = "",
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
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.ratingNotice) {
        val notice = state.ratingNotice ?: return@LaunchedEffect
        detailViewModel.consumeRatingNotice()
        snackbarHostState.showSnackbar(notice)
    }

    LaunchedEffect(state.invoiceNotice) {
        val notice = state.invoiceNotice ?: return@LaunchedEffect
        detailViewModel.consumeInvoiceNotice()
        snackbarHostState.showSnackbar(notice)
    }

    val invoiceSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            val detail = detailViewModel.uiState.value.detail
            val invoice = detail?.invoice
            if (invoice != null && InvoicePdfRules.isEligible(detail.order?.paymentStatus, invoice)) {
                detailViewModel.runInvoiceAction(context.getString(R.string.invoice_save_failed)) {
                    InvoicePdfActions.savePdf(context.contentResolver, uri, invoice)
                    context.getString(R.string.invoice_saved_message)
                }
            }
        }
    }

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

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                detailViewModel.onScreenResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val pullRefreshState = rememberPullRefreshState(
        refreshing = state.isRefreshing,
        onRefresh = detailViewModel::refresh
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
                        state = state,
                        customerFullName = customerFullName,
                        currentStage = currentStage,
                        onRetry = detailViewModel::load,
                        onRefreshStatus = detailViewModel::refresh,
                        onStartPayPal = detailViewModel::startPayPalPayment,
                        onSyncPayment = { detailViewModel.syncPayment(manual = true) },
                        onStartRatingEdit = detailViewModel::startRatingEdit,
                        onSelectRatingStars = detailViewModel::selectRatingStars,
                        onHoverRatingStars = detailViewModel::hoverRatingStars,
                        onRatingCommentChange = detailViewModel::onRatingCommentChange,
                        onCancelRatingEdit = detailViewModel::cancelRatingEdit,
                        onSubmitRating = detailViewModel::submitRating,
                        onDownloadInvoice = { invoice ->
                            try {
                                invoiceSaveLauncher.launch(InvoicePdfRules.fileName(invoice.orderCode))
                            } catch (error: Exception) {
                                detailViewModel.reportInvoiceNotice(
                                    context.getString(R.string.invoice_save_unavailable)
                                )
                            }
                        },
                        onPrintInvoice = { invoice ->
                            detailViewModel.runInvoiceAction(
                                context.getString(R.string.invoice_print_failed)
                            ) {
                                InvoicePdfActions.printPdf(
                                    context = context,
                                    invoice = invoice,
                                    unavailableMessage = context.getString(R.string.invoice_print_unavailable),
                                    failedMessage = context.getString(R.string.invoice_print_failed)
                                )
                                null
                            }
                        },
                        onShareInvoice = { invoice ->
                            val code = invoice.orderCode?.takeIf { it.isNotBlank() } ?: order.orderCode
                            detailViewModel.runInvoiceAction(
                                context.getString(R.string.invoice_share_failed)
                            ) {
                                InvoicePdfActions.sharePdf(
                                    context = context,
                                    invoice = invoice,
                                    subject = context.getString(R.string.invoice_share_subject, code),
                                    unavailableMessage = context.getString(R.string.invoice_share_unavailable)
                                )
                                null
                            }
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

    state.paypalCheckoutUrl?.let { checkoutUrl ->
        PayPalCheckoutDialog(
            url = checkoutUrl,
            onRedirect = detailViewModel::handlePayPalRedirect,
            onDismiss = detailViewModel::closePayPalCheckout
        )
    }
}

@Composable
private fun OrderDetailContent(
    detail: CustomerOrderDetailResponse,
    order: CustomerOrderSummary,
    state: OrderDetailUiState,
    customerFullName: String,
    currentStage: String?,
    onRetry: () -> Unit,
    onRefreshStatus: () -> Unit,
    onStartPayPal: () -> Unit,
    onSyncPayment: () -> Unit,
    onStartRatingEdit: () -> Unit,
    onSelectRatingStars: (Int) -> Unit,
    onHoverRatingStars: (Int) -> Unit,
    onRatingCommentChange: (String) -> Unit,
    onCancelRatingEdit: () -> Unit,
    onSubmitRating: () -> Unit,
    onDownloadInvoice: (OrderInvoice) -> Unit,
    onPrintInvoice: (OrderInvoice) -> Unit,
    onShareInvoice: (OrderInvoice) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!state.errorMessage.isNullOrBlank()) {
            SpindleTrackCard {
                Text(
                    text = state.errorMessage,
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

        OrderHeaderCard(order = order, currentStage = currentStage)

        OrderCustomerCard(
            profile = state.profile,
            fallbackName = customerFullName,
            createdAt = order.createdAt
        )

        OrderStatusCard(
            currentStage = currentStage,
            history = detail.history,
            isRefreshing = state.isRefreshing,
            onRefreshStatus = onRefreshStatus
        )

        OrderSummaryCard(
            detail = detail,
            order = order,
            state = state,
            onStartPayPal = onStartPayPal,
            onSyncPayment = onSyncPayment,
            onStartRatingEdit = onStartRatingEdit,
            onSelectRatingStars = onSelectRatingStars,
            onHoverRatingStars = onHoverRatingStars,
            onRatingCommentChange = onRatingCommentChange,
            onCancelRatingEdit = onCancelRatingEdit,
            onSubmitRating = onSubmitRating
        )

        if (detail.paymentHistory.isNotEmpty()) {
            PaymentHistoryCard(events = detail.paymentHistory)
        }

        val invoice = detail.invoice
        if (invoice != null) {
            InvoiceCard(
                invoice = invoice,
                order = order,
                customerName = state.profile?.fullName?.takeIf { it.isNotBlank() }
                    ?: customerFullName.takeIf { it.isNotBlank() },
                busy = state.invoiceActionBusy,
                actionsEnabled = InvoicePdfRules.isEligible(order.paymentStatus, invoice),
                onDownloadPdfClick = { onDownloadInvoice(invoice) },
                onPrintClick = { onPrintInvoice(invoice) },
                onShareClick = { onShareInvoice(invoice) }
            )
        } else {
            InvoiceEmptyCard()
        }
    }
}

@Composable
private fun OrderHeaderCard(order: CustomerOrderSummary, currentStage: String?) {
    val shopName = order.shopName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.default_shop_name)
    val created = OrderFormatters.formatDateTime(order.createdAt)
    val subtitle = if (created != "—") {
        stringResource(R.string.order_subtitle_with_date, shopName, created)
    } else {
        stringResource(R.string.order_subtitle, shopName)
    }
    SpindleTrackCard {
        Text(
            text = stringResource(R.string.order_detail_eyebrow).uppercase(Locale.ROOT),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            color = SlateMuted
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                modifier = Modifier.size(46.dp),
                shape = CircleShape,
                color = BrandBlueLight
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = shopName.trim().take(1).uppercase(Locale.ROOT),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = BrandBlue
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = order.orderCode.ifBlank { stringResource(R.string.order_fallback_code) },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StagePill(stage = currentStage)
            PaymentPill(paymentStatus = order.paymentStatus)
        }
    }
}

@Composable
private fun OrderCustomerCard(
    profile: ProfileResponse?,
    fallbackName: String,
    createdAt: String?
) {
    val name = profile?.fullName?.takeIf { it.isNotBlank() }
        ?: fallbackName.takeIf { it.isNotBlank() }
        ?: "—"
    val mobile = profile?.mobileNumber?.takeIf { it.isNotBlank() } ?: "—"
    SpindleTrackCard {
        CardTitle(stringResource(R.string.order_customer_title))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                InfoField(label = stringResource(R.string.order_customer_name), value = name)
            }
            Box(modifier = Modifier.weight(1f)) {
                InfoField(label = stringResource(R.string.order_customer_contact), value = mobile)
            }
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = StatusReadyBg
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Verified,
                    contentDescription = null,
                    tint = Color(0xFF047857),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(R.string.order_linked_account),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF047857)
                )
            }
        }
        Text(
            text = stringResource(
                R.string.order_created,
                OrderFormatters.formatDateTime(createdAt)
            ),
            style = MaterialTheme.typography.bodySmall,
            color = SlateMuted
        )
    }
}

@Composable
private fun OrderStatusCard(
    currentStage: String?,
    history: List<com.example.spindletrack_android.data.api.CustomerStageEvent>,
    isRefreshing: Boolean,
    onRefreshStatus: () -> Unit
) {
    SpindleTrackCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CardTitle(stringResource(R.string.order_progress_title))
            OutlinedButton(
                onClick = onRefreshStatus,
                enabled = !isRefreshing,
                modifier = Modifier.height(40.dp),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.order_refresh_status),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
        Text(
            text = stringResource(
                R.string.order_current_stage,
                LaundryStage.displayLabel(currentStage)
            ),
            style = MaterialTheme.typography.bodySmall,
            color = SlateMuted
        )
        OrderStageStepper(
            currentStage = currentStage,
            history = history
        )
    }
}

@Composable
private fun OrderSummaryCard(
    detail: CustomerOrderDetailResponse,
    order: CustomerOrderSummary,
    state: OrderDetailUiState,
    onStartPayPal: () -> Unit,
    onSyncPayment: () -> Unit,
    onStartRatingEdit: () -> Unit,
    onSelectRatingStars: (Int) -> Unit,
    onHoverRatingStars: (Int) -> Unit,
    onRatingCommentChange: (String) -> Unit,
    onCancelRatingEdit: () -> Unit,
    onSubmitRating: () -> Unit
) {
    val quantity = OrderFormatters.quantityDisplay(order, detail.invoice)
    val total = detail.invoice?.total ?: order.totalPrice
    val actualWeight = detail.invoice?.actualWeightKg ?: order.actualWeightKg
    val addOns = detail.invoice?.addOns.orEmpty()
    val defaultAddOnName = stringResource(R.string.default_addon_name)

    SpindleTrackCard {
        CardTitle(stringResource(R.string.order_summary_title))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                InfoField(
                    label = stringResource(R.string.order_summary_service),
                    value = order.serviceName?.takeIf { it.isNotBlank() } ?: "—"
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                InfoField(
                    label = stringResource(R.string.order_summary_total_price),
                    value = OrderFormatters.formatPhp(total),
                    emphasize = true
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.order_summary_quantity),
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!quantity.badge.isNullOrBlank()) {
                    Surface(shape = RoundedCornerShape(6.dp), color = BrandBlueLight) {
                        Text(
                            text = quantity.badge,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BrandBlue
                        )
                    }
                }
                Text(
                    text = quantity.text,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (quantity.note.isNotBlank()) {
                Text(
                    text = quantity.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
            if (actualWeight != null && actualWeight > 0.0) {
                Text(
                    text = "${stringResource(R.string.order_info_actual_weight)}: ${OrderFormatters.formatKgValue(actualWeight)} kg",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
        }

        if (addOns.isNotEmpty()) {
            Text(
                text = stringResource(R.string.order_addons_title).uppercase(Locale.ROOT),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = SlateMuted
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Column {
                    addOns.forEachIndexed { index, addOn ->
                        if (index > 0) {
                            Divider(color = CardBorder)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = buildString {
                                    append(addOn.name ?: defaultAddOnName)
                                    append("  × ")
                                    append(addOn.quantity)
                                    addOn.unit?.takeIf { it.isNotBlank() }?.let {
                                        append(' ')
                                        append(it)
                                    }
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = OrderFormatters.formatPhp(addOn.lineTotal),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        if (!order.notes.isNullOrBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.order_info_notes).uppercase(Locale.ROOT),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = SlateMuted
                )
                Text(
                    text = order.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        PaymentPanel(
            detail = detail,
            order = order,
            state = state,
            onStartPayPal = onStartPayPal,
            onSyncPayment = onSyncPayment
        )

        if (state.ratingEligible && state.ratingLoaded) {
            Divider(color = CardBorder)
            RatingSection(
                shopName = order.shopName,
                rating = state.rating,
                edit = state.ratingEdit,
                saving = state.ratingSaving,
                onStartEdit = onStartRatingEdit,
                onSelectStars = onSelectRatingStars,
                onHoverStars = onHoverRatingStars,
                onCommentChange = onRatingCommentChange,
                onCancelEdit = onCancelRatingEdit,
                onSubmit = onSubmitRating
            )
        }
    }
}

@Composable
private fun RatingSection(
    shopName: String?,
    rating: OrderRatingDto?,
    edit: RatingEditState,
    saving: Boolean,
    onStartEdit: () -> Unit,
    onSelectStars: (Int) -> Unit,
    onHoverStars: (Int) -> Unit,
    onCommentChange: (String) -> Unit,
    onCancelEdit: () -> Unit,
    onSubmit: () -> Unit
) {
    val shopLabel = shopName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.rating_this_shop)
    val showSaved = rating != null && !edit.editing

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.rating_eyebrow).uppercase(Locale.ROOT),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            color = BrandBlue
        )
        Text(
            text = stringResource(R.string.rating_title, shopLabel),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )

        if (showSaved && rating != null) {
            Text(
                text = stringResource(R.string.rating_thanks_rated),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            RatingStarRow(stars = rating.stars ?: 0)
            Text(
                text = stringResource(R.string.rating_out_of_five, rating.stars ?: 0),
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
            if (!rating.comment.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF8FBFD),
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Text(
                        text = rating.comment,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            OutlinedButton(
                onClick = onStartEdit,
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.rating_edit_button))
            }
        } else {
            Text(
                text = stringResource(R.string.rating_description, shopLabel),
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
            RatingStarsInput(
                stars = edit.stars,
                hover = edit.hover,
                enabled = !saving,
                onSelect = onSelectStars,
                onHover = onHoverStars
            )
            val activeStars = if (edit.hover > 0) edit.hover else edit.stars
            if (activeStars in 1..5) {
                Text(
                    text = OrderRatingRules.ratingWord(activeStars),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.rating_comment_label),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.rating_comment_optional),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
            OutlinedTextField(
                value = edit.comment,
                onValueChange = onCommentChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = !saving,
                minLines = 3,
                maxLines = 6,
                placeholder = {
                    Text(stringResource(R.string.rating_comment_placeholder))
                },
                supportingText = {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(
                                R.string.rating_comment_counter,
                                edit.comment.length,
                                OrderRatingRules.MAX_COMMENT_LENGTH
                            ),
                            modifier = Modifier.align(Alignment.CenterEnd),
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp)
            )
            if (!edit.error.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = ErrorContainerLight
                ) {
                    Text(
                        text = edit.error,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorOnContainerLight
                    )
                }
            }
            Button(
                onClick = onSubmit,
                enabled = !saving && edit.stars in 1..5,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                if (saving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.rating_saving))
                } else {
                    Text(
                        stringResource(
                            if (rating != null) {
                                R.string.rating_update_button
                            } else {
                                R.string.rating_submit_button
                            }
                        )
                    )
                }
            }
            if (rating != null && edit.editing) {
                OutlinedButton(
                    onClick = onCancelEdit,
                    enabled = !saving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
            Text(
                text = stringResource(R.string.rating_footnote),
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
        }
    }
}

@Composable
private fun RatingStarRow(stars: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (index in 1..5) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = null,
                tint = if (index <= stars) Color(0xFFF59E0B) else CardBorder,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
private fun RatingStarsInput(
    stars: Int,
    hover: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
    onHover: (Int) -> Unit
) {
    val active = if (hover > 0) hover else stars
    Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
        for (index in 1..5) {
            IconButton(
                onClick = { onSelect(index) },
                enabled = enabled,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = stringResource(
                        if (index > 1) R.string.rating_star_plural else R.string.rating_star_single,
                        index
                    ),
                    tint = if (index <= active) Color(0xFFF59E0B) else CardBorder,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
    }
}

@Composable
private fun PaymentPanel(
    detail: CustomerOrderDetailResponse,
    order: CustomerOrderSummary,
    state: OrderDetailUiState,
    onStartPayPal: () -> Unit,
    onSyncPayment: () -> Unit
) {
    val status = order.paymentStatus?.trim()?.uppercase(Locale.ROOT)
    val paid = status == "PAID"
    val pending = status == "PENDING"
    val method = detail.invoice?.paymentMethod ?: order.paymentMethod
    val methodLabel = if (!method.isNullOrBlank()) {
        OrderFormatters.formatPaymentMethod(method)
    } else {
        ""
    }
    val paidAt = detail.invoice?.paidAt ?: order.paidAt
    val shopName = order.shopName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.default_shop_name)
    val total = detail.invoice?.total ?: order.totalPrice

    val paidViaText = if (methodLabel.isNotBlank()) {
        stringResource(R.string.payment_paid_via, methodLabel)
    } else {
        stringResource(R.string.payment_status_paid)
    }
    val paidAtText = if (!paidAt.isNullOrBlank()) {
        " · ${OrderFormatters.formatDateTime(paidAt)}"
    } else {
        ""
    }
    val onlineDefault = stringResource(R.string.payment_online_default)
    val methodLine = when {
        paid -> paidViaText + paidAtText
        pending -> stringResource(
            R.string.payment_pending_line,
            methodLabel.ifBlank { onlineDefault }
        )
        else -> stringResource(
            R.string.payment_preference_line,
            OrderFormatters.formatChosenPaymentMethod(order.paymentMethodPreference),
            OrderFormatters.formatPaymentTiming(order.paymentTiming)
        )
    }

    val canPay = CustomerPayPalRules.canPay(order)
    val payAtClaimWaiting = CustomerPayPalRules.payAtClaimWaiting(order)
    val sharedLink = CustomerPayPalRules.sharedLinkUrl(order) != null
    val isOnline = CustomerPayPalRules.isOnlineOrder(order)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFFF8FBFD),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(
                            if (paid) R.string.payment_amount_paid else R.string.payment_amount_due
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateMuted
                    )
                    Text(
                        text = OrderFormatters.formatPhp(total),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                PaymentPanelPill(paid = paid, pending = pending)
            }

            Text(
                text = methodLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            state.paypalMessage?.let { message ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = if (state.paypalMessageIsError) ErrorContainerLight else BrandBlueLight
                ) {
                    Text(
                        text = message,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.paypalMessageIsError) ErrorOnContainerLight else BrandBlue
                    )
                }
            }

            if (canPay && !state.isConfirmingPayPal) {
                Button(
                    onClick = onStartPayPal,
                    enabled = !state.isStartingPayPal,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF0070BA),
                        contentColor = Color.White
                    )
                ) {
                    if (state.isStartingPayPal) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.paypal_opening))
                    } else {
                        Text(stringResource(R.string.pay_with_paypal))
                    }
                }
            }

            if (payAtClaimWaiting) {
                SecondaryNote(stringResource(R.string.paypal_pay_at_claim_note))
            }

            if (!sharedLink && pending && !paid) {
                SecondaryNote(stringResource(R.string.paypal_auto_note))
            }

            if (isOnline && !paid) {
                OutlinedButton(
                    onClick = onSyncPayment,
                    enabled = !state.isSyncingPayment && !state.isConfirmingPayPal,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    if (state.isSyncingPayment || state.isConfirmingPayPal) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (state.isSyncingPayment || state.isConfirmingPayPal) {
                            stringResource(R.string.paypal_refreshing)
                        } else {
                            stringResource(R.string.paypal_refresh_button)
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Text(
                text = stringResource(R.string.payment_contact_note, shopName),
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PaymentPanelPill(paid: Boolean, pending: Boolean) {
    val (background, foreground, label) = when {
        paid -> Triple(StatusReadyBg, Color(0xFF047857), stringResource(R.string.payment_status_paid))
        pending -> Triple(StatusProgressBg, StatusProgress, stringResource(R.string.payment_status_pending))
        else -> Triple(StatusPendingBg, Color(0xFFB45309), stringResource(R.string.payment_status_unpaid))
    }
    StatusPill(
        text = label,
        backgroundColor = background,
        contentColor = foreground
    )
}

@Composable
private fun SecondaryNote(text: String) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodySmall,
        color = SlateMuted,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun PaymentHistoryCard(events: List<CustomerPaymentEvent>) {
    SpindleTrackCard {
        CardTitle(stringResource(R.string.payment_history_title))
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
    order: CustomerOrderSummary,
    customerName: String?,
    busy: Boolean,
    actionsEnabled: Boolean,
    onDownloadPdfClick: () -> Unit,
    onPrintClick: () -> Unit,
    onShareClick: () -> Unit
) {
    val service = invoice.service
    val billingType = service?.billingType ?: order.billingType
    val unit = invoice.quantityUnit ?: order.effectiveUnit
    val type = OrderFormatters.normalizeBillingType(billingType, unit)
    val billedQuantity = invoice.billedWeightKg ?: invoice.quantity ?: order.effectiveQuantity
    val minimumNote = OrderFormatters.billedWeightNote(invoice)
    val lineQty = OrderFormatters.formatQuantity(
        quantity = billedQuantity,
        unit = unit,
        billingType = billingType
    )
    val badge = OrderFormatters.billingTypeBadge(billingType, unit)
    val serviceInfo = when (type) {
        "PER_LOAD" -> OrderFormatters.capacityNote(service?.capacityKg)
        "PER_KG" -> OrderFormatters.minimumNote(service?.minimumKg)
        else -> ""
    }
    val actualWeight = if (!minimumNote.isNullOrBlank()) {
        ""
    } else {
        OrderFormatters.formatActualWeight(invoice.actualWeightKg ?: order.actualWeightKg)
    }
    val status = invoice.paymentStatus ?: order.paymentStatus
    val method = invoice.paymentMethod ?: order.paymentMethod
    val paidAt = invoice.paidAt ?: order.paidAt
    val isPaid = status?.trim()?.uppercase(Locale.ROOT) == "PAID"
    val shopName = invoice.shopName?.takeIf { it.isNotBlank() }
        ?: order.shopName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.default_shop_name)
    val fallbackCode = order.orderCode.ifBlank { stringResource(R.string.order_fallback_code) }
    val addOnUnitDefault = stringResource(R.string.invoice_unit_default)

    SpindleTrackCard {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.invoice_receipt_eyebrow).uppercase(Locale.ROOT),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                color = BrandBlue
            )
            Text(
                text = stringResource(R.string.invoice_title),
                style = MaterialTheme.typography.titleLarge
            )
        }

        if (actionsEnabled) {
            FilledTonalButton(
                onClick = onPrintClick,
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Print,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.invoice_print_save_pdf))
            }
            OutlinedButton(
                onClick = onDownloadPdfClick,
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.invoice_download_pdf))
            }
            OutlinedButton(
                onClick = onShareClick,
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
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
            if (busy) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = stringResource(R.string.invoice_preparing),
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                }
            }
        }

        Divider(color = CardBorder)

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = shopName.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = SlateMuted
            )
            Text(
                text = invoice.orderCode ?: fallbackCode,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            if (!invoice.shopContactNumber.isNullOrBlank()) {
                Text(
                    text = invoice.shopContactNumber,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
            Text(
                text = stringResource(
                    R.string.invoice_created,
                    OrderFormatters.formatDateTime(invoice.createdAt)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
        }

        Divider(color = CardBorder)

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = stringResource(R.string.invoice_billed_to).uppercase(Locale.ROOT),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = SlateMuted
            )
            Text(
                text = invoice.customerName?.takeIf { it.isNotBlank() }
                    ?: customerName
                    ?: stringResource(R.string.order_customer_title),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        Divider(color = CardBorder)

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = service?.name?.takeIf { it.isNotBlank() }
                    ?: order.serviceName?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.default_service_name),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = service?.category?.takeIf { it.isNotBlank() } ?: "Other",
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
                if (!badge.isNullOrBlank()) {
                    Surface(shape = RoundedCornerShape(6.dp), color = BrandBlueLight) {
                        Text(
                            text = badge,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BrandBlue
                        )
                    }
                }
                if (serviceInfo.isNotBlank()) {
                    Text(
                        text = serviceInfo,
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                }
            }
            if (!minimumNote.isNullOrBlank()) {
                Text(
                    text = minimumNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            } else if (actualWeight.isNotBlank()) {
                Text(
                    text = stringResource(R.string.invoice_actual_not_billed, actualWeight),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
            InvoiceAmountsRow(
                qty = lineQty,
                unitPrice = service?.unitPrice?.let { OrderFormatters.formatPhp(it) } ?: "—",
                amount = OrderFormatters.formatPhp(invoice.serviceSubtotal)
            )
        }

        invoice.addOns.forEach { addOn ->
            Divider(color = CardBorder)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = addOn.name ?: stringResource(R.string.default_addon_name),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(
                        R.string.invoice_addon_meta,
                        addOn.unit?.takeIf { it.isNotBlank() } ?: addOnUnitDefault
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
                InvoiceAmountsRow(
                    qty = buildString {
                        append(addOn.quantity)
                        addOn.unit?.takeIf { it.isNotBlank() }?.let {
                            append(' ')
                            append(it)
                        }
                    },
                    unitPrice = addOn.unitPrice?.let { OrderFormatters.formatPhp(it) } ?: "—",
                    amount = OrderFormatters.formatPhp(addOn.lineTotal)
                )
            }
        }

        Divider(color = CardBorder)

        InvoiceTotalRow(
            label = stringResource(R.string.invoice_service_label),
            amount = OrderFormatters.formatPhp(invoice.serviceSubtotal),
            bold = false
        )
        InvoiceTotalRow(
            label = stringResource(R.string.invoice_addons_label),
            amount = OrderFormatters.formatPhp(invoice.addOnsSubtotal),
            bold = false
        )
        InvoiceTotalRow(
            label = stringResource(R.string.invoice_total),
            amount = OrderFormatters.formatPhp(invoice.total),
            bold = true
        )

        Divider(color = CardBorder)

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(
                    R.string.invoice_payment_method_line,
                    OrderFormatters.formatPaymentMethod(method)
                ),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = stringResource(
                    R.string.invoice_time_paid,
                    if (isPaid) {
                        OrderFormatters.formatDateTime(paidAt)
                    } else {
                        stringResource(R.string.invoice_not_paid)
                    }
                ),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = stringResource(
                    R.string.invoice_payment_status_line,
                    OrderFormatters.formatPaymentStatus(status)
                ),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun InvoiceEmptyCard() {
    SpindleTrackCard {
        Text(
            text = stringResource(R.string.invoice_title),
            style = MaterialTheme.typography.titleLarge
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFFF8FBFD),
            border = BorderStroke(1.dp, CardBorder)
        ) {
            Column(
                modifier = Modifier.padding(vertical = 26.dp, horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.ReceiptLong,
                            contentDescription = null,
                            tint = SlateMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.invoice_empty_title),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.invoice_empty_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun CardTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
private fun InfoField(
    label: String,
    value: String,
    emphasize: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = SlateMuted
        )
        Text(
            text = value,
            style = if (emphasize) {
                MaterialTheme.typography.titleMedium
            } else {
                MaterialTheme.typography.bodyMedium
            },
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun InvoiceAmountsRow(
    qty: String,
    unitPrice: String,
    amount: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFF8FBFD), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        InvoiceMeasureColumn(
            label = stringResource(R.string.invoice_qty),
            value = qty,
            modifier = Modifier.weight(1f)
        )
        InvoiceMeasureColumn(
            label = stringResource(R.string.invoice_unit_price),
            value = unitPrice,
            modifier = Modifier.weight(1f),
            alignEnd = true
        )
        InvoiceMeasureColumn(
            label = stringResource(R.string.invoice_amount),
            value = amount,
            modifier = Modifier.weight(1f),
            alignEnd = true
        )
    }
}

@Composable
private fun InvoiceMeasureColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    alignEnd: Boolean = false
) {
    Column(
        modifier = modifier,
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SlateMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = if (alignEnd) TextAlign.End else TextAlign.Start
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
