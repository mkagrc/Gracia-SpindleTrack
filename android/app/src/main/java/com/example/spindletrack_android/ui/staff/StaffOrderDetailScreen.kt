package com.example.spindletrack_android.ui.staff

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.spindletrack_android.R
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.OrderInvoice
import com.example.spindletrack_android.data.api.StaffAuditChangeDto
import com.example.spindletrack_android.data.api.StaffAuditEntryDto
import com.example.spindletrack_android.data.api.StaffOrderSummaryDto
import com.example.spindletrack_android.data.api.StaffPriceLogDto
import com.example.spindletrack_android.data.orders.LaundryStage
import com.example.spindletrack_android.data.orders.OrderFormatters
import com.example.spindletrack_android.data.orders.OrderStatusRealtimeListener
import com.example.spindletrack_android.data.staff.StaffAdvanceAction
import com.example.spindletrack_android.data.staff.StaffOrderRules
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.components.StatusPill
import com.example.spindletrack_android.ui.orders.PaymentPill
import com.example.spindletrack_android.ui.orders.StagePill
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.CardBorder
import com.example.spindletrack_android.ui.theme.SlateMuted
import com.example.spindletrack_android.ui.theme.StatusReadyBg
import com.google.firebase.database.FirebaseDatabase
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterialApi::class)
@Composable
fun StaffOrderDetailScreen(
    orderId: String,
    repository: AuthRepository,
    firebaseDatabase: FirebaseDatabase,
    onNavigateBack: () -> Unit,
    onSessionExpired: () -> Unit,
    onOrderChanged: () -> Unit,
    startNotice: String? = null,
    onStartNoticeShown: () -> Unit = {},
    readOnly: Boolean = false,
    modifier: Modifier = Modifier,
    detailViewModel: StaffOrderDetailViewModel = viewModel(
        key = "staff_order_detail_$orderId",
        factory = StaffOrderDetailViewModel.provideFactory(
            orderId = orderId,
            repository = repository,
            onUnauthorized = onSessionExpired
        )
    )
) {
    val state by detailViewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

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

    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        detailViewModel.consumeNotice()
        snackbarHostState.showSnackbar(notice)
    }

    LaunchedEffect(startNotice) {
        val notice = startNotice ?: return@LaunchedEffect
        onStartNoticeShown()
        snackbarHostState.showSnackbar(notice)
    }

    LaunchedEffect(state.actionSuccessVersion) {
        if (state.actionSuccessVersion > 0) {
            onOrderChanged()
        }
    }

    LaunchedEffect(state.isDeleted) {
        if (state.isDeleted) {
            onNavigateBack()
        }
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
                            text = state.order?.orderCode?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.staff_order_details_title),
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
                            text = stringResource(R.string.staff_loading_order),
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
                                text = stringResource(R.string.staff_order_error_title),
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
                    val order = state.detail!!.order!!
                    val availability = StaffOrderRules.actionAvailability(order)
                    StaffOrderDetailContent(
                        state = state,
                        order = order,
                        availability = availability,
                        readOnly = readOnly,
                        onAdvance = detailViewModel::advanceStage,
                        onRecordCash = detailViewModel::showCashDialog,
                        onEdit = detailViewModel::openEditDialog,
                        onDelete = detailViewModel::showDeleteDialog,
                        onShareInvoice = { invoice ->
                            val text = OrderFormatters.buildShareInvoiceText(
                                invoice = invoice,
                                fallbackOrderCode = order.orderCode
                            ) { amount -> OrderFormatters.formatPeso(amount) }
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_SUBJECT,
                                    context.getString(R.string.invoice_share_subject, order.orderCode)
                                )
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

    val order = state.order
    if (state.showCashDialog && order != null) {
        AlertDialog(
            onDismissRequest = detailViewModel::dismissCashDialog,
            title = { Text(stringResource(R.string.staff_cash_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(StaffOrderRules.cashConfirmationMessage(order))
                    if (!state.cashError.isNullOrBlank()) {
                        Text(
                            text = state.cashError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = detailViewModel::confirmCashPayment,
                    enabled = !state.isRecordingCash,
                    modifier = Modifier.height(48.dp)
                ) {
                    if (state.isRecordingCash) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(stringResource(R.string.staff_cash_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = detailViewModel::dismissCashDialog,
                    enabled = !state.isRecordingCash,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }

    if (state.showDeleteDialog && order != null) {
        AlertDialog(
            onDismissRequest = detailViewModel::dismissDeleteDialog,
            title = {
                Text(
                    stringResource(
                        R.string.staff_delete_title,
                        order.orderCode.ifBlank { stringResource(R.string.order_fallback_code) }
                    )
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(StaffOrderRules.deleteOrderMessage(order.orderCode))
                    OutlinedTextField(
                        value = state.deleteReason,
                        onValueChange = detailViewModel::onDeleteReasonChanged,
                        label = { Text(stringResource(R.string.staff_delete_reason_label)) },
                        placeholder = { Text(stringResource(R.string.staff_delete_reason_placeholder)) },
                        minLines = 2,
                        maxLines = 3,
                        enabled = !state.isDeleting,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = stringResource(
                            R.string.staff_delete_reason_counter,
                            state.deleteReason.length
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateMuted,
                        textAlign = TextAlign.End
                    )
                    if (!state.deleteError.isNullOrBlank()) {
                        Text(
                            text = state.deleteError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = detailViewModel::confirmDelete,
                    enabled = !state.isDeleting,
                    modifier = Modifier.height(48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    if (state.isDeleting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onError
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.staff_deleting))
                    } else {
                        Text(stringResource(R.string.staff_delete_confirm))
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = detailViewModel::dismissDeleteDialog,
                    enabled = !state.isDeleting,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(stringResource(R.string.staff_delete_keep))
                }
            }
        )
    }

    val editForm = state.editForm
    if (state.showEditDialog && editForm != null && order != null) {
        val service = state.services.firstOrNull { it.id == editForm.serviceId }
        val validation = StaffOrderRules.validateEdit(
            form = editForm,
            service = service,
            order = order,
            addOnCatalog = state.addOns
        )
        StaffEditOrderDialog(
            order = order,
            form = editForm,
            services = state.services,
            addOns = state.addOns,
            isCatalogLoading = state.isCatalogLoading,
            validation = validation,
            attempted = state.editAttempted,
            isSaving = state.isSavingEdit,
            serverError = state.editServerError,
            showDiscardConfirm = state.showDiscardConfirm,
            onFormChange = detailViewModel::updateEditForm,
            onAddRow = detailViewModel::addEditAddOnRow,
            onUpdateRow = detailViewModel::updateEditAddOnRow,
            onRemoveRow = detailViewModel::removeEditAddOnRow,
            onDismissRequest = detailViewModel::requestCloseEditDialog,
            onDiscard = detailViewModel::discardEdit,
            onDismissDiscard = detailViewModel::dismissDiscardConfirm,
            onSave = detailViewModel::saveEdit
        )
    }
}

@Composable
private fun StaffOrderDetailContent(
    state: StaffOrderDetailUiState,
    order: StaffOrderSummaryDto,
    availability: com.example.spindletrack_android.data.staff.StaffActionAvailability,
    readOnly: Boolean,
    onAdvance: () -> Unit,
    onRecordCash: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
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
            }
        }

        StaffOrderHeaderCard(order = order, currentStage = state.effectiveStage)
        StaffPaymentCard(order = order)
        StaffStatusActionsCard(
            state = state,
            order = order,
            availability = availability,
            readOnly = readOnly,
            onAdvance = onAdvance,
            onRecordCash = onRecordCash,
            onEdit = onEdit,
            onDelete = onDelete
        )

        val invoice = state.detail?.invoice
        if (invoice != null) {
            StaffInvoiceCard(
                invoice = invoice,
                fallbackOrderCode = order.orderCode,
                onShare = { onShareInvoice(invoice) }
            )
        }

        val priceLog = state.detail?.priceLog.orEmpty()
        if (priceLog.isNotEmpty()) {
            StaffPriceLogCard(entries = priceLog)
        }

        val audit = state.detail?.audit.orEmpty()
        if (audit.isNotEmpty()) {
            StaffAuditCard(entries = audit)
        }
    }
}

@Composable
private fun StaffOrderHeaderCard(
    order: StaffOrderSummaryDto,
    currentStage: String?
) {
    val quantityText = OrderFormatters.formatOrderQuantity(
        quantity = order.effectiveQuantity,
        unit = order.effectiveUnit,
        billingType = order.billingType
    )
    SpindleTrackCard {
        Text(
            text = stringResource(R.string.staff_order_eyebrow).uppercase(Locale.ROOT),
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
                        text = order.customerName.trim().take(1).uppercase(Locale.ROOT).ifBlank { "?" },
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
                    text = order.customerName.ifBlank { "—" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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

        if (!order.customerUserId.isNullOrBlank()) {
            Surface(shape = RoundedCornerShape(999.dp), color = StatusReadyBg) {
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
                        text = stringResource(R.string.staff_linked_account),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF047857)
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.staff_order_created, OrderFormatters.formatDateTime(order.createdAt)),
            style = MaterialTheme.typography.bodySmall,
            color = SlateMuted
        )

        Divider(color = CardBorder)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StaffInfoField(
                label = stringResource(R.string.order_summary_service),
                value = order.serviceName?.takeIf { it.isNotBlank() } ?: "—",
                modifier = Modifier.weight(1f)
            )
            StaffInfoField(
                label = stringResource(R.string.order_summary_quantity),
                value = quantityText,
                modifier = Modifier.weight(1f)
            )
        }

        if (order.actualWeightKg != null && order.actualWeightKg > 0.0) {
            StaffInfoField(
                label = stringResource(R.string.order_info_actual_weight),
                value = "${OrderFormatters.formatKgValue(order.actualWeightKg)} kg"
            )
        }

        if (!order.mobile.isNullOrBlank()) {
            StaffInfoField(
                label = stringResource(R.string.staff_mobile_label),
                value = order.mobile
            )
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
    }
}

@Composable
private fun StaffPaymentCard(order: StaffOrderSummaryDto) {
    val status = order.paymentStatus?.trim()?.uppercase(Locale.ROOT)
    val paid = status == "PAID"
    val pending = status == "PENDING"
    val methodLine = when {
        paid -> stringResource(
            R.string.payment_paid_via,
            OrderFormatters.formatPaymentMethod(order.paymentMethod)
        ) + if (!order.paidAt.isNullOrBlank()) {
            " · ${OrderFormatters.formatPaidAt(order.paidAt)}"
        } else {
            ""
        }
        pending -> stringResource(R.string.staff_payment_pending_note)
        else -> stringResource(
            R.string.payment_preference_line,
            OrderFormatters.formatChosenPaymentMethod(order.paymentMethodPreference),
            OrderFormatters.formatPaymentTiming(order.paymentTiming)
        )
    }
    SpindleTrackCard {
        Text(
            text = stringResource(if (paid) R.string.staff_amount_paid else R.string.staff_amount_due),
            style = MaterialTheme.typography.labelSmall,
            color = SlateMuted
        )
        Text(
            text = OrderFormatters.formatPeso(order.totalPrice),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = methodLine,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (paid && !order.paidByName.isNullOrBlank()) {
            Text(
                text = stringResource(R.string.staff_paid_by, order.paidByName.orEmpty()),
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
        }
    }
}

@Composable
private fun StaffStatusActionsCard(
    state: StaffOrderDetailUiState,
    order: StaffOrderSummaryDto,
    availability: com.example.spindletrack_android.data.staff.StaffActionAvailability,
    readOnly: Boolean,
    onAdvance: () -> Unit,
    onRecordCash: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val currentStage = state.effectiveStage
    val advance: StaffAdvanceAction? = StaffOrderRules.advanceAction(
        order = order,
        isBusy = state.isAdvancing,
        isCooldown = state.advanceCooldown,
        liveStageOverride = state.liveStageOverride
    )
    SpindleTrackCard {
        Text(
            text = stringResource(R.string.staff_order_status_title),
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = stringResource(
                R.string.staff_current_stage,
                LaundryStage.displayLabel(currentStage)
            ),
            style = MaterialTheme.typography.bodySmall,
            color = SlateMuted
        )
        StaffStageStepper(
            currentStage = currentStage,
            history = state.detail?.history.orEmpty()
        )

        Divider(color = CardBorder)

        if (readOnly) {
            Text(
                text = stringResource(R.string.owner_order_read_only),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            if (advance != null) {
                Button(
                    onClick = onAdvance,
                    enabled = advance.enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    if (state.isAdvancing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(advance.label)
                }
            } else {
                Text(
                    text = stringResource(R.string.staff_claimed_final),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (StaffOrderRules.mayRecordCashPayment(order)) {
                OutlinedButton(
                    onClick = onRecordCash,
                    enabled = !state.isRecordingCash,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(StaffOrderRules.cashActionLabel(order))
                }
            }

            if (!availability.lockReason.isBlank()) {
                StaffLockNote(text = availability.lockReason)
            } else if (availability.canEdit || availability.canDelete) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (availability.canEdit) {
                        OutlinedButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(stringResource(R.string.staff_edit_order))
                        }
                    }
                    if (availability.canDelete) {
                        OutlinedButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text(stringResource(R.string.staff_delete_order))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StaffPriceLogCard(entries: List<StaffPriceLogDto>) {
    SpindleTrackCard {
        Text(
            text = stringResource(R.string.staff_price_log),
            style = MaterialTheme.typography.titleLarge
        )
        entries.forEachIndexed { index, entry ->
            if (index > 0) {
                Divider(color = CardBorder)
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "${OrderFormatters.formatPeso(entry.previousPrice)} → ${OrderFormatters.formatPeso(entry.newPrice)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = buildString {
                        append(entry.changedByName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.staff_staff_fallback))
                        if (!entry.changedAt.isNullOrBlank()) {
                            append(" · ")
                            append(OrderFormatters.formatDateTime(entry.changedAt))
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
        }
    }
}

@Composable
private fun StaffAuditCard(entries: List<StaffAuditEntryDto>) {
    SpindleTrackCard {
        Text(
            text = stringResource(R.string.staff_edit_history),
            style = MaterialTheme.typography.titleLarge
        )
        entries.forEachIndexed { index, entry ->
            if (index > 0) {
                Divider(color = CardBorder)
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = formatAuditAction(entry.action),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (entry.changes.isNotEmpty()) {
                    entry.changes.forEach { change ->
                        Text(
                            text = formatAuditChange(change),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!entry.reason.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.staff_reason_prefix, entry.reason),
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                }
                Text(
                    text = buildString {
                        append(entry.changedByName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.staff_staff_fallback))
                        if (!entry.changedAt.isNullOrBlank()) {
                            append(" · ")
                            append(OrderFormatters.formatDateTime(entry.changedAt))
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
        }
    }
}

private fun formatAuditAction(action: String?): String {
    val raw = action?.trim()?.replace('_', ' ')?.lowercase(Locale.ROOT).orEmpty()
    if (raw.isBlank()) return "Update"
    return raw.replaceFirstChar { it.uppercase(Locale.ROOT) }
}

private fun formatAuditChange(change: StaffAuditChangeDto): String {
    val field = change.field?.trim()?.replace('_', ' ')?.replaceFirstChar { it.uppercase(Locale.ROOT) }
        ?: "Field"
    val previous = change.previousValue?.takeIf { it.isNotBlank() } ?: "—"
    val next = change.newValue?.takeIf { it.isNotBlank() } ?: "—"
    return "$field: $previous → $next"
}
