package com.example.spindletrack_android.ui.staff

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.orders.OrderFormatters
import com.example.spindletrack_android.data.staff.StaffEditAddOnRow
import com.example.spindletrack_android.data.staff.StaffNewOrderForm
import com.example.spindletrack_android.data.staff.StaffNewOrderRules
import com.example.spindletrack_android.data.staff.StaffOrderEstimate
import com.example.spindletrack_android.data.staff.StaffOrderRules
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.components.SpindleTrackTextField
import com.example.spindletrack_android.ui.components.StatusPill
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.BrandNavy
import com.example.spindletrack_android.ui.theme.ErrorContainerLight
import com.example.spindletrack_android.ui.theme.ErrorOnContainerLight
import com.example.spindletrack_android.ui.theme.StatusPending
import com.example.spindletrack_android.ui.theme.StatusPendingBg
import com.example.spindletrack_android.ui.theme.StatusProgress
import com.example.spindletrack_android.ui.theme.StatusProgressBg
import com.example.spindletrack_android.ui.theme.StatusReady
import com.example.spindletrack_android.ui.theme.StatusReadyBg

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffNewOrderTab(
    viewModel: StaffNewOrderViewModel,
    onOpenOrders: () -> Unit,
    onOrderCreated: (orderId: String, message: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val draft = state.draft

    LaunchedEffect(state.createdOrderId) {
        val orderId = state.createdOrderId ?: return@LaunchedEffect
        val code = state.createdOrderCode.orEmpty()
        val message = context.getString(
            if (state.createdOrderFromDraft) R.string.staff_new_order_order_created_paid
            else R.string.staff_new_order_order_created,
            code
        )
        onOrderCreated(orderId, message)
        viewModel.consumeCreatedOrder()
    }

    BackHandler(enabled = state.step > 1 && state.draft == null && !state.isSubmitting) {
        viewModel.goBack()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.staff_workspace_eyebrow).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = BrandBlue
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.staff_new_order),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                OutlinedButton(
                    onClick = onOpenOrders,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.staff_new_order_orders_link))
                }
            }
            Text(
                text = stringResource(R.string.staff_new_order_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        when {
            state.isCatalogLoading -> CatalogLoading()
            state.services.isEmpty() -> CatalogUnavailable(
                errorMessage = state.catalogError,
                onRetry = viewModel::loadCatalogs
            )
            draft != null -> StaffCheckoutDraftPanel(
                draft = draft,
                view = state.draftView,
                busy = state.draftBusy,
                errorMessage = state.errorMessage,
                showCancelDialog = state.showCancelDraftDialog,
                onRefresh = viewModel::refreshDraft,
                onCancelRequest = viewModel::requestCancelDraft,
                onCancelDismiss = viewModel::dismissCancelDraft,
                onCancelConfirm = viewModel::cancelDraft,
                onCreateOrder = viewModel::createOrderFromDraft,
                onReset = viewModel::resetForAnotherOrder,
                modifier = Modifier.weight(1f)
            )
            else -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    StepProgress(current = state.step)
                    state.errorMessage?.let { ErrorBanner(it) }
                    when (state.step) {
                        1 -> CustomerStep(state = state, viewModel = viewModel)
                        2 -> ServiceStep(state = state, viewModel = viewModel)
                        3 -> AddOnsStep(state = state, viewModel = viewModel)
                        else -> PaymentStep(state = state, viewModel = viewModel)
                    }
                    EstimateCard(
                        service = state.service,
                        estimate = state.estimate,
                        form = state.form,
                        addOnCatalog = state.addOns
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                SelectionActionBar(state = state, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun CatalogLoading() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Text(
                text = stringResource(R.string.staff_new_order_loading_catalogs),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CatalogUnavailable(errorMessage: String?, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StatusPendingBg,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.staff_new_order_no_services),
                modifier = Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = StatusPending
            )
        }
        if (!errorMessage.isNullOrBlank()) {
            ErrorBanner(errorMessage)
            OutlinedButton(
                onClick = onRetry,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(stringResource(R.string.staff_new_order_retry))
            }
        }
    }
}

@Composable
private fun StepProgress(current: Int) {
    val steps = listOf(
        R.string.staff_new_order_step_customer,
        R.string.staff_new_order_step_service,
        R.string.staff_new_order_step_addons,
        R.string.staff_new_order_step_payment
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        steps.forEachIndexed { index, labelRes ->
            val number = index + 1
            val active = number == current
            val complete = number < current
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp),
                shape = RoundedCornerShape(12.dp),
                color = when {
                    active -> MaterialTheme.colorScheme.primary
                    complete -> BrandBlueLight
                    else -> MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .background(
                                    color = when {
                                        active -> Color.White.copy(alpha = 0.2f)
                                        complete -> BrandBlue
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (complete) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                            } else {
                                Text(
                                    text = number.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.staff_new_order_step, number),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) Color.White.copy(alpha = 0.85f)
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = when {
                            active -> Color.White
                            complete -> BrandNavy
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomerStep(state: StaffNewOrderUiState, viewModel: StaffNewOrderViewModel) {
    SpindleTrackCard(contentPadding = 18.dp) {
        Text(
            text = stringResource(R.string.staff_new_order_step_customer_title),
            style = MaterialTheme.typography.titleLarge
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.staff_new_order_link_optional),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.staff_new_order_link_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (state.form.attachedEmail.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StatusReadyBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.staff_new_order_linked_customer,
                                    state.form.customerName
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = StatusReady
                            )
                            OutlinedButton(
                                onClick = viewModel::clearAttachedCustomer,
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.staff_new_order_walk_in_order))
                            }
                        }
                    }
                } else {
                    SpindleTrackTextField(
                        value = state.form.lookupEmail,
                        onValueChange = viewModel::onLookupEmailChanged,
                        label = stringResource(R.string.staff_new_order_email_label),
                        placeholder = stringResource(R.string.staff_new_order_email_placeholder),
                        enabled = !state.lookupBusy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                    )
                    OutlinedButton(
                        onClick = viewModel::findCustomer,
                        enabled = !state.lookupBusy && state.form.lookupEmail.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (state.lookupBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            stringResource(
                                if (state.lookupBusy) R.string.staff_new_order_searching
                                else R.string.staff_new_order_find_email
                            )
                        )
                    }
                    state.lookupError?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    val candidate = state.candidateName
                    if (candidate != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BrandBlueLight,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.staff_new_order_candidate_found, candidate),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = BrandNavy
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = viewModel::attachCandidate,
                                        modifier = Modifier.height(48.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(stringResource(R.string.staff_new_order_attach))
                                    }
                                    OutlinedButton(
                                        onClick = viewModel::dismissCandidate,
                                        modifier = Modifier.height(48.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(stringResource(R.string.staff_new_order_walk_in_instead))
                                    }
                                }
                            }
                        }
                    } else if (state.form.lookupEmail.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.staff_new_order_link_how),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        SpindleTrackTextField(
            value = state.form.customerName,
            onValueChange = { value ->
                viewModel.updateForm { it.copy(customerName = value.take(120)) }
            },
            label = stringResource(R.string.staff_customer_name_label),
            enabled = state.form.attachedEmail.isBlank()
        )
        SpindleTrackTextField(
            value = state.form.mobile,
            onValueChange = { value ->
                viewModel.updateForm { it.copy(mobile = value.take(32)) }
            },
            label = stringResource(R.string.staff_mobile_label),
            placeholder = stringResource(R.string.staff_new_order_mobile_placeholder),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
        )
    }
}

@Composable
private fun ServiceStep(state: StaffNewOrderUiState, viewModel: StaffNewOrderViewModel) {
    val selectedService = state.service
    SpindleTrackCard(contentPadding = 18.dp) {
        Text(
            text = stringResource(R.string.staff_new_order_step_service_title),
            style = MaterialTheme.typography.titleLarge
        )
        state.services.forEach { service ->
            ServiceOptionCard(
                service = service,
                selected = service.id == state.form.serviceId,
                onClick = { viewModel.selectService(service.id) }
            )
        }
        state.service?.let { service ->
            val rule = StaffOrderRules.quantityRule(service)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = BrandBlueLight.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.staff_new_order_service_meta,
                            service.category ?: "Other",
                            rule.billingType.replace('_', ' ')
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = BrandNavy
                    )
                    Text(
                        text = stringResource(
                            R.string.staff_service_option,
                            service.name,
                            OrderFormatters.formatPeso(service.pricePerUnit),
                            billingUnit(rule.billingType)
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = BrandNavy
                    )
                    service.capacityKg?.takeIf { it > 0.0 }?.let {
                        Text(
                            text = stringResource(R.string.staff_new_order_capacity_note, OrderFormatters.formatKgValue(it)),
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandNavy
                        )
                    }
                    service.minimumKg?.takeIf { it > 0.0 }?.let {
                        Text(
                            text = stringResource(R.string.staff_new_order_minimum_note, OrderFormatters.formatKgValue(it)),
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandNavy
                        )
                    }
                    if (!service.notes.isNullOrBlank()) {
                        Text(
                            text = service.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        if (state.form.serviceId.isBlank()) {
            Text(
                text = stringResource(R.string.staff_new_order_select_service),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (selectedService != null) {
            val rule = StaffOrderRules.quantityRule(selectedService)
            if (rule.fixedQuantity != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = stringResource(R.string.staff_flat_rate_quantity),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.staff_fixed_at_one),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                SpindleTrackTextField(
                    value = state.form.quantity,
                    onValueChange = { value ->
                        viewModel.updateForm { it.copy(quantity = value.take(7)) }
                    },
                    label = rule.label,
                    placeholder = if (rule.billingType == "PER_KG") "e.g. 2.35" else "Enter a whole number",
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (rule.billingType == "PER_KG") KeyboardType.Decimal else KeyboardType.Number
                    )
                )
                when {
                    rule.billingType == "PER_KG" && (selectedService.minimumKg ?: 0.0) > 0.0 ->
                        Text(
                            text = stringResource(
                                R.string.staff_new_order_minimum_note,
                                OrderFormatters.formatKgValue(selectedService.minimumKg)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    rule.billingType == "PER_LOAD" && (selectedService.capacityKg ?: 0.0) > 0.0 ->
                        Text(
                            text = stringResource(
                                R.string.staff_new_order_capacity_note,
                                OrderFormatters.formatKgValue(selectedService.capacityKg)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                }
            }
            if (rule.billingType == "PER_LOAD") {
                SpindleTrackTextField(
                    value = state.form.actualWeightKg,
                    onValueChange = { value ->
                        viewModel.updateForm { it.copy(actualWeightKg = value.take(7)) }
                    },
                    label = stringResource(R.string.staff_new_order_actual_weight_label),
                    placeholder = stringResource(R.string.staff_new_order_actual_weight_hint),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            }
            if (StaffNewOrderRules.billedAsMinimum(state.form, selectedService, state.estimate)) {
                val minimum = selectedService.minimumKg
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = BrandBlueLight.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(
                            R.string.staff_new_order_billed_minimum,
                            OrderFormatters.formatKgValue(state.estimate.billedQuantity)
                        ) + if (minimum != null && minimum > 0.0) {
                            " " + stringResource(
                                R.string.staff_new_order_billed_sidebar,
                                OrderFormatters.formatKgValue(state.estimate.billedQuantity),
                                OrderFormatters.formatKgValue(minimum)
                            )
                        } else {
                            ""
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandNavy
                    )
                }
            }
            StaffNewOrderRules.capacityMessage(state.service, state.form)?.let { message ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StatusPendingBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = message,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusPending
                    )
                }
            }
        }
    }
}

@Composable
private fun ServiceOptionCard(
    service: ShopServiceDto,
    selected: Boolean,
    onClick: () -> Unit
) {
    val rule = StaffOrderRules.quantityRule(service)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) BrandBlueLight.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) BrandBlue else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = service.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .background(
                            color = if (selected) BrandBlue else Color.Transparent,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
            Text(
                text = stringResource(
                    R.string.staff_new_order_service_meta,
                    service.category ?: "Other",
                    rule.billingType.replace('_', ' ')
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = OrderFormatters.formatPeso(service.pricePerUnit),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = BrandNavy
                )
                Text(
                    text = stringResource(
                        R.string.staff_new_order_per_unit,
                        billingUnit(rule.billingType)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val extras = buildList {
                service.capacityKg?.takeIf { it > 0.0 }?.let {
                    add(stringResource(R.string.staff_new_order_capacity_note, OrderFormatters.formatKgValue(it)))
                }
                service.minimumKg?.takeIf { it > 0.0 }?.let {
                    add(stringResource(R.string.staff_new_order_minimum_note, OrderFormatters.formatKgValue(it)))
                }
            }
            if (extras.isNotEmpty()) {
                Text(
                    text = extras.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AddOnsStep(state: StaffNewOrderUiState, viewModel: StaffNewOrderViewModel) {
    SpindleTrackCard(contentPadding = 18.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.staff_new_order_step_addons_title),
                style = MaterialTheme.typography.titleLarge
            )
            OutlinedButton(
                onClick = viewModel::addAddOnRow,
                enabled = state.addOns.isNotEmpty() &&
                    state.form.addOns.size < StaffNewOrderViewModel.MAX_ADD_ON_ROWS,
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.staff_add_item))
            }
        }
        when {
            state.addOns.isEmpty() -> Text(
                text = stringResource(R.string.staff_new_order_no_active_addons),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            state.form.addOns.isEmpty() -> Text(
                text = stringResource(R.string.staff_new_order_addons_prompt),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            else -> state.form.addOns.forEachIndexed { index, row ->
                NewOrderAddOnRow(
                    index = index,
                    row = row,
                    addOns = state.addOns,
                    onChange = { updated -> viewModel.updateAddOnRow(index, updated) },
                    onRemove = { viewModel.removeAddOnRow(index) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewOrderAddOnRow(
    index: Int,
    row: StaffEditAddOnRow,
    addOns: List<ShopAddOnDto>,
    onChange: (StaffEditAddOnRow) -> Unit,
    onRemove: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = addOns.firstOrNull { it.id == row.addOnId }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier = Modifier.weight(1f)
        ) {
            OutlinedTextField(
                value = selected?.itemName ?: stringResource(R.string.staff_select_addon),
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.staff_addon_label)) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor()
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                addOns.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(
                                    R.string.staff_addon_option,
                                    option.itemName,
                                    OrderFormatters.formatPeso(option.addOnPrice),
                                    option.unit
                                ),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        onClick = {
                            onChange(row.copy(addOnId = option.id))
                            expanded = false
                        }
                    )
                }
            }
        }
        OutlinedTextField(
            value = row.quantity,
            onValueChange = { value -> onChange(row.copy(quantity = value.take(3))) },
            label = { Text(stringResource(R.string.staff_addon_qty_short)) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.width(88.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
        IconButton(
            onClick = onRemove,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.staff_new_order_remove_addon, index + 1)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaymentStep(state: StaffNewOrderUiState, viewModel: StaffNewOrderViewModel) {
    SpindleTrackCard(contentPadding = 18.dp) {
        Text(
            text = stringResource(R.string.staff_new_order_step_payment_title),
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = stringResource(R.string.staff_new_order_payment_method),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        PaymentMethodOption(
            label = stringResource(R.string.staff_new_order_payment_cash),
            selected = state.form.paymentMethodPreference == "CASH",
            onClick = { viewModel.selectPaymentMethod("CASH") }
        )
        PaymentMethodOption(
            label = stringResource(R.string.staff_new_order_payment_online),
            selected = state.form.paymentMethodPreference == "ONLINE",
            onClick = { viewModel.selectPaymentMethod("ONLINE") }
        )
        state.paymentError?.let { message ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ErrorContainerLight,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = message,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = ErrorOnContainerLight
                )
            }
        }
        PaymentTimingField(
            timing = state.form.paymentTiming,
            onSelect = viewModel::selectPaymentTiming
        )
        OutlinedTextField(
            value = state.form.notes,
            onValueChange = { value ->
                viewModel.updateForm { it.copy(notes = value.take(1000)) }
            },
            label = { Text(stringResource(R.string.staff_notes_label)) },
            minLines = 3,
            maxLines = 5,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier.fillMaxWidth()
        )
        if (state.form.draftFlow) {
            val ready = state.form.attachedEmail.isNotBlank()
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (ready) StatusProgressBg else StatusPendingBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(
                        if (ready) R.string.staff_new_order_draft_ready
                        else R.string.staff_new_order_draft_needs_customer
                    ),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ready) StatusProgress else StatusPending
                )
            }
        }
    }
}

@Composable
private fun PaymentMethodOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) BrandBlueLight.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) BrandBlue else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = onClick)
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaymentTimingField(
    timing: String,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val options = listOf("PAY_NOW" to R.string.staff_new_order_pay_now, "PAY_AT_CLAIM" to R.string.staff_new_order_pay_at_claim)
    val label = options.firstOrNull { it.first == timing }?.second
        ?: R.string.staff_new_order_pay_at_claim
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.staff_new_order_payment_timing),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = stringResource(label),
                onValueChange = {},
                readOnly = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor()
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { (value, textRes) ->
                    DropdownMenuItem(
                        text = { Text(stringResource(textRes)) },
                        onClick = {
                            onSelect(value)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EstimateCard(
    service: ShopServiceDto?,
    estimate: StaffOrderEstimate,
    form: StaffNewOrderForm,
    addOnCatalog: List<ShopAddOnDto>
) {
    SpindleTrackCard(contentPadding = 18.dp) {
        Text(
            text = stringResource(R.string.staff_new_order_estimated_total).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = BrandBlue
        )
        Text(
            text = OrderFormatters.formatPeso(estimate.total),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = BrandNavy
        )
        Text(
            text = stringResource(R.string.staff_new_order_server_total_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Divider(color = MaterialTheme.colorScheme.outline)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (service != null) {
                    val type = StaffOrderRules.quantityRule(service).billingType.replace('_', ' ')
                    "${service.name} · $type"
                } else {
                    stringResource(R.string.staff_new_order_select_service)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = OrderFormatters.formatPeso(estimate.serviceSubtotal),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
        if (StaffNewOrderRules.billedAsMinimum(form, service, estimate) && service?.minimumKg != null) {
            Text(
                text = stringResource(
                    R.string.staff_new_order_billed_sidebar,
                    OrderFormatters.formatKgValue(estimate.billedQuantity),
                    OrderFormatters.formatKgValue(service.minimumKg)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        estimate.addOnLines.forEach { line ->
            val name = addOnCatalog.firstOrNull { it.id == line.addOnId }?.itemName ?: "Add-on"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.staff_new_order_addon_line, name, line.quantity),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = OrderFormatters.formatPeso(line.lineTotal),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Text(
            text = stringResource(R.string.staff_new_order_preview_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SelectionActionBar(state: StaffNewOrderUiState, viewModel: StaffNewOrderViewModel) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp
    ) {
        Divider(color = MaterialTheme.colorScheme.outline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = viewModel::goBack,
                enabled = state.step > 1 && !state.isSubmitting,
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(stringResource(R.string.staff_new_order_back))
            }
            Button(
                onClick = {
                    if (state.step < StaffNewOrderViewModel.LAST_STEP) viewModel.goNext()
                    else viewModel.submit()
                },
                enabled = if (state.step < StaffNewOrderViewModel.LAST_STEP) !state.isSubmitting
                else state.canSubmit,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                when {
                    state.isSubmitting -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            stringResource(
                                if (state.form.draftFlow) R.string.staff_new_order_confirming
                                else R.string.staff_new_order_creating
                            )
                        )
                    }
                    state.step < StaffNewOrderViewModel.LAST_STEP -> Text(
                        stringResource(R.string.staff_new_order_next)
                    )
                    state.form.draftFlow -> Text(stringResource(R.string.staff_new_order_confirm))
                    else -> Text(stringResource(R.string.staff_new_order_create))
                }
            }
        }
    }
}

@Composable
fun ErrorBanner(message: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ErrorContainerLight,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodySmall,
            color = ErrorOnContainerLight,
            textAlign = TextAlign.Start
        )
    }
}

private fun billingUnit(billingType: String): String = when (billingType) {
    "PER_LOAD" -> "load"
    "PER_PIECE" -> "piece"
    "FLAT" -> "flat"
    else -> "kg"
}
