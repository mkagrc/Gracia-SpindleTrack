package com.example.spindletrack_android.ui.staff

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.api.StaffOrderSummaryDto
import com.example.spindletrack_android.data.orders.OrderFormatters
import com.example.spindletrack_android.data.staff.StaffEditAddOnRow
import com.example.spindletrack_android.data.staff.StaffEditForm
import com.example.spindletrack_android.data.staff.StaffEditValidation
import com.example.spindletrack_android.data.staff.StaffOrderRules
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.components.SpindleTrackTextField
import com.example.spindletrack_android.ui.theme.SlateMuted

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffEditOrderDialog(
    order: StaffOrderSummaryDto,
    form: StaffEditForm,
    services: List<ShopServiceDto>,
    addOns: List<ShopAddOnDto>,
    isCatalogLoading: Boolean,
    validation: StaffEditValidation,
    attempted: Boolean,
    isSaving: Boolean,
    serverError: String?,
    showDiscardConfirm: Boolean,
    onFormChange: ((StaffEditForm) -> StaffEditForm) -> Unit,
    onAddRow: () -> Unit,
    onUpdateRow: (Int, StaffEditAddOnRow) -> Unit,
    onRemoveRow: (Int) -> Unit,
    onDismissRequest: () -> Unit,
    onDiscard: () -> Unit,
    onDismissDiscard: () -> Unit,
    onSave: () -> Unit
) {
    val service = services.firstOrNull { it.id == form.serviceId }
    val rule = StaffOrderRules.quantityRule(service)
    val errorMessage = when {
        attempted && !validation.isValid -> validation.errorMessage
        !serverError.isNullOrBlank() -> serverError
        else -> null
    }
    var serviceExpanded by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .heightIn(max = 700.dp)
                .imePadding(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            R.string.staff_edit_title,
                            order.orderCode.ifBlank { stringResource(R.string.order_fallback_code) }
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismissRequest, enabled = !isSaving) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cancel_button)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SpindleTrackTextField(
                        value = form.customerName,
                        onValueChange = { value ->
                            onFormChange { it.copy(customerName = value) }
                        },
                        label = stringResource(R.string.staff_customer_name_label),
                        enabled = !isSaving
                    )

                    SpindleTrackTextField(
                        value = form.mobile,
                        onValueChange = { value ->
                            onFormChange { it.copy(mobile = value) }
                        },
                        label = stringResource(R.string.staff_mobile_label),
                        enabled = !isSaving,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                    )

                    ExposedDropdownMenuBox(
                        expanded = serviceExpanded,
                        onExpandedChange = { if (!isSaving) serviceExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = service?.name
                                ?: stringResource(R.string.staff_select_service),
                            onValueChange = {},
                            readOnly = true,
                            enabled = !isSaving,
                            label = { Text(stringResource(R.string.staff_service_label)) },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = serviceExpanded)
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                        )
                        ExposedDropdownMenu(
                            expanded = serviceExpanded,
                            onDismissRequest = { serviceExpanded = false }
                        ) {
                            services.forEach { option ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = serviceOptionLabel(option),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    },
                                    onClick = {
                                        onFormChange { it.copy(serviceId = option.id) }
                                        serviceExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    if (isCatalogLoading) {
                        Text(
                            text = stringResource(R.string.staff_loading_catalog),
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                    }

                    if (rule.fixedQuantity != null) {
                        SpindleTrackTextField(
                            value = "1",
                            onValueChange = {},
                            label = rule.label,
                            enabled = false
                        )
                        Text(
                            text = stringResource(R.string.staff_fixed_at_one),
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                    } else {
                        SpindleTrackTextField(
                            value = form.quantity,
                            onValueChange = { value ->
                                onFormChange { it.copy(quantity = value) }
                            },
                            label = rule.label,
                            enabled = !isSaving,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = if (rule.billingType == "PER_KG") {
                                    KeyboardType.Decimal
                                } else {
                                    KeyboardType.Number
                                }
                            )
                        )
                    }

                    if (rule.billingType == "PER_LOAD") {
                        SpindleTrackTextField(
                            value = form.actualWeightKg,
                            onValueChange = { value ->
                                onFormChange { it.copy(actualWeightKg = value) }
                            },
                            label = stringResource(R.string.staff_actual_weight_label),
                            placeholder = stringResource(R.string.staff_optional),
                            enabled = !isSaving,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                        if (!validation.capacityExceededMessage.isNullOrBlank()) {
                            Text(
                                text = validation.capacityExceededMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    Divider(color = MaterialTheme.colorScheme.outline)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.staff_addons_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        FilledTonalButton(
                            onClick = onAddRow,
                            enabled = !isSaving,
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp)
                        ) {
                            Text(stringResource(R.string.staff_add_item))
                        }
                    }

                    if (form.addOns.isEmpty()) {
                        Text(
                            text = stringResource(R.string.staff_no_addons),
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                    }

                    form.addOns.forEachIndexed { index, row ->
                        StaffAddOnEditorRow(
                            index = index,
                            row = row,
                            addOns = addOns,
                            enabled = !isSaving,
                            onChange = { updated -> onUpdateRow(index, updated) },
                            onRemove = { onRemoveRow(index) }
                        )
                    }

                    OutlinedTextField(
                        value = form.notes,
                        onValueChange = { value -> onFormChange { it.copy(notes = value) } },
                        label = { Text(stringResource(R.string.staff_notes_label)) },
                        minLines = 2,
                        maxLines = 4,
                        enabled = !isSaving,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (!errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    SpindleTrackCard(contentPadding = 14.dp) {
                        Text(
                            text = stringResource(R.string.staff_recalculated_total),
                            style = MaterialTheme.typography.titleMedium
                        )
                        StaffEstimateRow(
                            label = stringResource(R.string.invoice_service_label),
                            amount = OrderFormatters.formatPeso(validation.estimate.serviceSubtotal)
                        )
                        StaffEstimateRow(
                            label = stringResource(R.string.invoice_addons_label),
                            amount = OrderFormatters.formatPeso(validation.estimate.addOnsSubtotal)
                        )
                        StaffEstimateRow(
                            label = stringResource(R.string.invoice_total),
                            amount = OrderFormatters.formatPeso(validation.estimate.total),
                            bold = true
                        )
                        val minimum = service?.minimumKg?.takeIf { it > 0.0 && rule.billingType == "PER_KG" }
                        Text(
                            text = buildString {
                                append(stringResource(R.string.staff_recalculated_note))
                                if (minimum != null) {
                                    append(stringResource(R.string.staff_minimum_note, OrderFormatters.formatKgValue(minimum)))
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismissRequest,
                        enabled = !isSaving,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(stringResource(R.string.cancel_button))
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Button(
                        onClick = onSave,
                        enabled = !isSaving,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.staff_saving))
                        } else {
                            Text(stringResource(R.string.staff_save_changes))
                        }
                    }
                }
            }
        }
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = onDismissDiscard,
            title = { Text(stringResource(R.string.staff_discard_title)) },
            text = { Text(stringResource(R.string.staff_discard_message)) },
            confirmButton = {
                Button(
                    onClick = onDiscard,
                    modifier = Modifier.height(48.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(stringResource(R.string.staff_discard_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDiscard, modifier = Modifier.height(48.dp)) {
                    Text(stringResource(R.string.staff_keep_editing))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StaffAddOnEditorRow(
    index: Int,
    row: StaffEditAddOnRow,
    addOns: List<ShopAddOnDto>,
    enabled: Boolean,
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
            onExpandedChange = { if (enabled) expanded = it },
            modifier = Modifier.weight(1f)
        ) {
            OutlinedTextField(
                value = selected?.itemName ?: stringResource(R.string.staff_select_addon),
                onValueChange = {},
                readOnly = true,
                enabled = enabled,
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
                                text = addOnOptionLabel(option),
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
        SpindleTrackTextField(
            value = row.quantity,
            onValueChange = { value -> onChange(row.copy(quantity = value)) },
            label = stringResource(R.string.staff_addon_qty_short),
            enabled = enabled,
            modifier = Modifier.width(92.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
        IconButton(
            onClick = onRemove,
            enabled = enabled,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.staff_remove_addon, index + 1)
            )
        }
    }
}

@Composable
private fun StaffEstimateRow(
    label: String,
    amount: String,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = amount,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun serviceOptionLabel(service: ShopServiceDto): String {
    val price = OrderFormatters.formatPeso(service.pricePerUnit)
    val unit = service.unit?.takeIf { it.isNotBlank() } ?: "unit"
    val inactive = if (service.active) "" else " (inactive)"
    return "${service.name} — $price / $unit$inactive"
}

private fun addOnOptionLabel(addOn: ShopAddOnDto): String {
    val price = OrderFormatters.formatPeso(addOn.addOnPrice)
    val unit = addOn.unit.takeIf { it.isNotBlank() } ?: "unit"
    val inactive = if (addOn.active) "" else " (inactive)"
    return "${addOn.itemName} — $price / $unit$inactive"
}
