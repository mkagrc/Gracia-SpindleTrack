package com.example.spindletrack_android.ui.owner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.example.spindletrack_android.data.owner.OwnerAddOnForm
import com.example.spindletrack_android.data.owner.OwnerCatalogRules
import com.example.spindletrack_android.data.owner.OwnerServiceForm
import com.example.spindletrack_android.data.owner.OwnerToggleCopy

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerServiceFormDialog(
    form: OwnerServiceForm,
    isEditing: Boolean,
    isSaving: Boolean,
    capacityError: String?,
    minimumError: String?,
    formError: String?,
    onFormChange: (OwnerServiceForm) -> Unit,
    onDismissRequest: () -> Unit,
    onSave: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                DialogHeader(
                    title = stringResource(
                        if (isEditing) {
                            R.string.owner_catalog_service_form_edit_title
                        } else {
                            R.string.owner_catalog_service_form_add_title
                        }
                    ),
                    description = stringResource(R.string.owner_catalog_service_form_desc),
                    enabled = !isSaving,
                    onClose = onDismissRequest
                )
                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FormHelperBanner()
                    FormTextField(
                        value = form.name,
                        onValueChange = { value ->
                            if (value.length <= 80) onFormChange(form.copy(name = value))
                        },
                        label = stringResource(R.string.owner_catalog_field_name),
                        enabled = !isSaving
                    )
                    FormSelect(
                        label = stringResource(R.string.owner_catalog_field_category),
                        value = form.category,
                        options = OwnerCatalogRules.SERVICE_CATEGORIES.map { it to it },
                        enabled = !isSaving,
                        onSelect = { value ->
                            onFormChange(form.copy(category = value))
                        }
                    )
                    FormSelect(
                        label = stringResource(R.string.owner_catalog_field_billing_type),
                        value = form.billingType,
                        options = OwnerCatalogRules.SERVICE_BILLING_TYPES.map {
                            it to OwnerCatalogRules.billingLabel(it)
                        },
                        enabled = !isSaving,
                        onSelect = { value ->
                            onFormChange(
                                form.copy(
                                    billingType = value,
                                    capacityKg = if (value == "PER_LOAD") form.capacityKg else "",
                                    minimumKg = if (value == "PER_KG") form.minimumKg else ""
                                )
                            )
                        }
                    )
                    val priceLabel = stringResource(
                        R.string.owner_catalog_price_label,
                        if (form.billingType == "FLAT") {
                            stringResource(R.string.owner_catalog_flat_rate)
                        } else {
                            stringResource(
                                R.string.owner_catalog_per_unit,
                                OwnerCatalogRules.billingUnit(form.billingType)
                            )
                        }
                    )
                    FormTextField(
                        value = form.pricePerUnit,
                        onValueChange = { value ->
                            onFormChange(form.copy(pricePerUnit = value))
                        },
                        label = priceLabel,
                        enabled = !isSaving,
                        keyboardType = KeyboardType.Decimal
                    )
                    if (form.billingType == "PER_LOAD") {
                        FormTextField(
                            value = form.capacityKg,
                            onValueChange = { value ->
                                onFormChange(form.copy(capacityKg = value))
                            },
                            label = stringResource(R.string.owner_catalog_capacity_label),
                            enabled = !isSaving,
                            error = capacityError,
                            help = stringResource(R.string.owner_catalog_capacity_help),
                            keyboardType = KeyboardType.Decimal
                        )
                    }
                    if (form.billingType == "PER_KG") {
                        FormTextField(
                            value = form.minimumKg,
                            onValueChange = { value ->
                                onFormChange(form.copy(minimumKg = value))
                            },
                            label = stringResource(R.string.owner_catalog_minimum_label),
                            enabled = !isSaving,
                            error = minimumError,
                            help = stringResource(R.string.owner_catalog_minimum_help),
                            keyboardType = KeyboardType.Decimal
                        )
                    }
                    FormTextField(
                        value = form.notes,
                        onValueChange = { value ->
                            if (value.length <= 300) onFormChange(form.copy(notes = value))
                        },
                        label = stringResource(R.string.owner_catalog_field_notes),
                        enabled = !isSaving,
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4
                    )
                    if (isEditing) {
                        ActiveCheckbox(
                            checked = form.active,
                            enabled = !isSaving,
                            onCheckedChange = { checked -> onFormChange(form.copy(active = checked)) }
                        )
                    }
                }

                FormErrorText(formError)
                FormActions(
                    isEditing = isEditing,
                    isSaving = isSaving,
                    onCancel = onDismissRequest,
                    onSave = onSave
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerAddOnFormDialog(
    form: OwnerAddOnForm,
    isEditing: Boolean,
    isSaving: Boolean,
    formError: String?,
    onFormChange: (OwnerAddOnForm) -> Unit,
    onDismissRequest: () -> Unit,
    onSave: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                DialogHeader(
                    title = stringResource(
                        if (isEditing) {
                            R.string.owner_catalog_addon_form_edit_title
                        } else {
                            R.string.owner_catalog_addon_form_add_title
                        }
                    ),
                    description = stringResource(R.string.owner_catalog_addon_form_desc),
                    enabled = !isSaving,
                    onClose = onDismissRequest
                )
                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FormHelperBanner()
                    FormTextField(
                        value = form.itemName,
                        onValueChange = { value ->
                            if (value.length <= 80) onFormChange(form.copy(itemName = value))
                        },
                        label = stringResource(R.string.owner_catalog_field_name),
                        enabled = !isSaving
                    )
                    FormSelect(
                        label = stringResource(R.string.owner_catalog_field_category),
                        value = form.category,
                        options = OwnerCatalogRules.ADD_ON_CATEGORIES.map { it to it },
                        enabled = !isSaving,
                        onSelect = { value -> onFormChange(form.copy(category = value)) }
                    )
                    FormSelect(
                        label = stringResource(R.string.owner_catalog_field_unit),
                        value = form.unit,
                        options = OwnerCatalogRules.ADD_ON_UNITS.map { it to it },
                        enabled = !isSaving,
                        onSelect = { value -> onFormChange(form.copy(unit = value)) }
                    )
                    FormTextField(
                        value = form.addOnPrice,
                        onValueChange = { value ->
                            onFormChange(form.copy(addOnPrice = value))
                        },
                        label = stringResource(R.string.owner_catalog_price_addon_label),
                        enabled = !isSaving,
                        keyboardType = KeyboardType.Decimal
                    )
                    ActiveCheckbox(
                        checked = form.trackStock,
                        enabled = !isSaving,
                        label = stringResource(R.string.owner_catalog_track_stock),
                        onCheckedChange = { checked -> onFormChange(form.copy(trackStock = checked)) }
                    )
                    if (form.trackStock) {
                        FormTextField(
                            value = form.stockOnHand,
                            onValueChange = { value ->
                                if (value.length <= 6 && value.all { it.isDigit() }) {
                                    onFormChange(form.copy(stockOnHand = value))
                                }
                            },
                            label = stringResource(R.string.owner_catalog_stock_on_hand),
                            enabled = !isSaving,
                            keyboardType = KeyboardType.Number
                        )
                        FormTextField(
                            value = form.stockDeductionPerUnit,
                            onValueChange = { value ->
                                if (value.length <= 6 && value.all { it.isDigit() }) {
                                    onFormChange(form.copy(stockDeductionPerUnit = value))
                                }
                            },
                            label = stringResource(R.string.owner_catalog_stock_deduction),
                            enabled = !isSaving,
                            keyboardType = KeyboardType.Number
                        )
                    }
                    FormTextField(
                        value = form.notes,
                        onValueChange = { value ->
                            if (value.length <= 300) onFormChange(form.copy(notes = value))
                        },
                        label = stringResource(R.string.owner_catalog_field_notes),
                        enabled = !isSaving,
                        singleLine = false,
                        minLines = 2,
                        maxLines = 4
                    )
                    if (isEditing) {
                        ActiveCheckbox(
                            checked = form.active,
                            enabled = !isSaving,
                            onCheckedChange = { checked -> onFormChange(form.copy(active = checked)) }
                        )
                    }
                }

                FormErrorText(formError)
                FormActions(
                    isEditing = isEditing,
                    isSaving = isSaving,
                    onCancel = onDismissRequest,
                    onSave = onSave
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DialogHeader(
    title: String,
    description: String,
    enabled: Boolean,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(
            onClick = onClose,
            enabled = enabled,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.owner_catalog_close)
            )
        }
    }
}

@Composable
private fun FormHelperBanner() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = stringResource(R.string.owner_catalog_form_helper),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    error: String? = null,
    help: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = 1
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        enabled = enabled,
        isError = !error.isNullOrBlank(),
        supportingText = when {
            !error.isNullOrBlank() -> {
                {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            !help.isNullOrBlank() -> {
                {
                    Text(
                        text = help,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> null
        },
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            errorBorderColor = MaterialTheme.colorScheme.error
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormSelect(
    label: String,
    value: String,
    options: List<Pair<String, String>>,
    enabled: Boolean,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.first == value }?.second ?: value
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { if (enabled) expanded = it }
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { (optionValue, optionLabel) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = optionLabel,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    onClick = {
                        onSelect(optionValue)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun ActiveCheckbox(
    checked: Boolean,
    enabled: Boolean,
    label: String = stringResource(R.string.owner_catalog_field_active),
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun FormErrorText(error: String?) {
    if (!error.isNullOrBlank()) {
        Text(
            text = error,
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
    }
}

@Composable
private fun FormActions(
    isEditing: Boolean,
    isSaving: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(
            onClick = onCancel,
            enabled = !isSaving,
            modifier = Modifier.height(48.dp)
        ) {
            Text(stringResource(R.string.cancel_button))
        }
        Spacer(modifier = Modifier.width(8.dp))
        Button(
            onClick = onSave,
            enabled = !isSaving,
            modifier = Modifier.height(48.dp),
            shape = RoundedCornerShape(24.dp)
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = LocalContentColor.current
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                stringResource(
                    if (isEditing) {
                        R.string.owner_catalog_save_changes
                    } else {
                        R.string.owner_catalog_add_submit
                    }
                )
            )
        }
    }
}

@Composable
fun OwnerDiscardDialog(
    onDismiss: () -> Unit,
    onDiscard: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.owner_catalog_discard_title)) },
        text = { Text(stringResource(R.string.owner_catalog_discard_message)) },
        confirmButton = {
            Button(
                onClick = onDiscard,
                modifier = Modifier.height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(stringResource(R.string.owner_catalog_discard_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text(stringResource(R.string.owner_catalog_keep_editing))
            }
        }
    )
}

@Composable
fun OwnerToggleDialog(
    copy: OwnerToggleCopy,
    isToggling: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isToggling) onDismiss() },
        title = { Text(copy.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(copy.message)
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isToggling,
                modifier = Modifier.height(48.dp),
                colors = if (copy.danger) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(
                    if (isToggling) {
                        stringResource(R.string.owner_catalog_please_wait)
                    } else {
                        copy.confirmLabel
                    }
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isToggling,
                modifier = Modifier.height(48.dp)
            ) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}
