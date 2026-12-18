package com.example.spindletrack_android.ui.registration

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.api.ShopDocumentDto
import com.example.spindletrack_android.data.registration.PendingDocument
import com.example.spindletrack_android.data.registration.ShopDocumentSlot
import com.example.spindletrack_android.data.registration.ShopRegistrationRules
import com.example.spindletrack_android.data.shops.CebuMunicipalities
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.components.StatusPill
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.BrandTeal
import com.example.spindletrack_android.ui.theme.BrandTealTint
import com.example.spindletrack_android.ui.theme.ErrorContainerLight
import com.example.spindletrack_android.ui.theme.ErrorOnContainerLight
import com.example.spindletrack_android.ui.theme.SlateMuted
import com.example.spindletrack_android.ui.theme.StatusPending
import com.example.spindletrack_android.ui.theme.StatusPendingBg
import com.example.spindletrack_android.ui.theme.StatusReady
import com.example.spindletrack_android.ui.theme.StatusReadyBg
import com.example.spindletrack_android.ui.theme.SurfaceWhite

private val DocSlotBg = Color(0xFFF0FDF4)
private val DocSlotBorder = Color(0xFFBBF7D0)

@Composable
fun RegistrationTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    error: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 5,
    counter: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            label = { Text(label) },
            placeholder = placeholder?.let {
                { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)) }
            },
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            isError = !error.isNullOrBlank(),
            supportingText = if (!error.isNullOrBlank()) {
                {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                null
            },
            keyboardOptions = keyboardOptions,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                errorBorderColor = MaterialTheme.colorScheme.error
            )
        )
        if (!counter.isNullOrBlank()) {
            Text(
                text = counter,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted,
                textAlign = androidx.compose.ui.text.style.TextAlign.End
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistrationSelectField(
    label: String,
    selectedValue: String,
    options: List<Pair<String, String>>,
    placeholder: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.first == selectedValue }?.second.orEmpty()
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { if (enabled) expanded = it },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            placeholder = {
                Text(
                    text = placeholder,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            isError = !error.isNullOrBlank(),
            supportingText = if (!error.isNullOrBlank()) {
                {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                null
            },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                errorBorderColor = MaterialTheme.colorScheme.error
            ),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { (value, optionLabel) ->
                DropdownMenuItem(
                    text = { Text(optionLabel, style = MaterialTheme.typography.bodyMedium) },
                    onClick = {
                        onSelect(value)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun BusinessTypeSelectField(
    value: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true
) {
    val options = listOf(
        "SELF_SERVICE" to stringResource(R.string.registration_business_type_self_service),
        "FULL_SERVICE" to stringResource(R.string.registration_business_type_full_service)
    )
    RegistrationSelectField(
        label = stringResource(R.string.registration_business_type_label),
        selectedValue = value,
        options = options,
        placeholder = stringResource(R.string.registration_business_type_placeholder),
        onSelect = onSelect,
        modifier = modifier,
        error = error,
        enabled = enabled
    )
}

@Composable
fun MunicipalityFields(
    municipality: String,
    province: String,
    municipalityError: String?,
    provinceError: String?,
    enabled: Boolean,
    onMunicipalityChange: (String) -> Unit,
    onProvinceChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val options = remember(municipality) {
        val values = if (
            municipality.isNotBlank() && municipality !in CebuMunicipalities.NAMES
        ) {
            listOf(municipality) + CebuMunicipalities.NAMES
        } else {
            CebuMunicipalities.NAMES
        }
        values.map { it to it }
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RegistrationSelectField(
            label = stringResource(R.string.registration_municipality_label),
            selectedValue = municipality,
            options = options,
            placeholder = stringResource(R.string.registration_municipality_placeholder),
            onSelect = onMunicipalityChange,
            error = municipalityError,
            enabled = enabled
        )
        RegistrationTextField(
            value = province,
            onValueChange = onProvinceChange,
            label = stringResource(R.string.registration_province_label),
            placeholder = stringResource(R.string.registration_province_placeholder),
            error = provinceError,
            enabled = enabled
        )
    }
}

@Composable
fun RegistrationHelperNote(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodySmall,
            color = SlateMuted
        )
    }
}

@Composable
fun RegistrationErrorBanner(
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = ErrorContainerLight,
        border = BorderStroke(1.dp, ErrorOnContainerLight.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = ErrorOnContainerLight,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = ErrorOnContainerLight
            )
            if (onRetry != null) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.registration_try_again),
                        color = ErrorOnContainerLight,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun RegistrationNoticeCard(
    message: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = StatusReadyBg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = StatusReady,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF065F46)
            )
        }
    }
}

@Composable
fun RegistrationInfoCard(
    title: String,
    body: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = BrandTealTint,
        border = BorderStroke(1.dp, BrandTeal.copy(alpha = 0.2f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = BrandBlue,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun documentSlotLabel(slot: ShopDocumentSlot): String = when (slot.value) {
    "VALID_ID" -> stringResource(R.string.registration_document_valid_id_label)
    "BUSINESS_PERMIT" -> stringResource(R.string.registration_document_business_permit_label)
    "DTI_SEC" -> stringResource(R.string.registration_document_dti_sec_label)
    "BIR_2303" -> stringResource(R.string.registration_document_bir_2303_label)
    "SHOP_PHOTO_OR_ADDRESS" -> stringResource(R.string.registration_document_shop_photo_label)
    else -> slot.label
}

@Composable
fun documentSlotHint(slot: ShopDocumentSlot): String = when (slot.value) {
    "VALID_ID" -> stringResource(R.string.registration_document_valid_id_hint)
    "BUSINESS_PERMIT" -> stringResource(R.string.registration_document_business_permit_hint)
    "DTI_SEC" -> stringResource(R.string.registration_document_dti_sec_hint)
    "BIR_2303" -> stringResource(R.string.registration_document_bir_2303_hint)
    "SHOP_PHOTO_OR_ADDRESS" -> stringResource(R.string.registration_document_shop_photo_hint)
    else -> slot.hint
}

@Composable
fun DocumentSlotsSection(
    documents: List<PendingDocument>,
    existingDocuments: List<ShopDocumentDto>,
    onChoose: (String) -> Unit,
    onClear: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val existingTypes = existingDocuments.mapNotNull { it.documentType }.toSet()
    val attached = documents.associateBy { it.documentType }
    val total = existingDocuments.size + documents.size
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ShopRegistrationRules.DOCUMENT_SLOTS.forEach { slot ->
            val file = attached[slot.value]
            val onFile = slot.value in existingTypes
            val slotLabel = documentSlotLabel(slot)
            val slotHint = documentSlotHint(slot)
            val hasFile = onFile || file != null
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = if (hasFile) DocSlotBg else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (hasFile) DocSlotBorder else MaterialTheme.colorScheme.outline
                )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = slotLabel + if (slot.required) {
                                    stringResource(R.string.registration_required_marker)
                                } else {
                                    ""
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = slotHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                        val statusText = when {
                            onFile -> stringResource(R.string.registration_document_status_on_file)
                            file != null -> stringResource(R.string.registration_document_status_ready)
                            slot.required -> stringResource(R.string.registration_document_status_required)
                            else -> stringResource(R.string.registration_document_status_optional)
                        }
                        StatusPill(
                            text = statusText,
                            backgroundColor = when {
                                onFile -> StatusReadyBg
                                file != null -> BrandTealTint
                                else -> StatusPendingBg
                            },
                            contentColor = when {
                                onFile -> StatusReady
                                file != null -> BrandBlue
                                else -> StatusPending
                            }
                        )
                    }
                    if (onFile) {
                        Text(
                            text = stringResource(R.string.registration_document_on_file_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onChoose(slot.value) },
                                modifier = Modifier.heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                    horizontal = 12.dp,
                                    vertical = 8.dp
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandBlue)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Upload,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(
                                        if (file != null) R.string.registration_choose_another_file
                                        else R.string.registration_choose_file
                                    ),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            if (file != null) {
                                Text(
                                    text = file.fileName,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                TextButton(
                                    onClick = { onClear(slot.value) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.registration_remove),
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                    if (hasFile) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .background(SurfaceWhite, RoundedCornerShape(999.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .background(BrandTeal, RoundedCornerShape(999.dp))
                            )
                        }
                    }
                }
            }
        }
        Text(
            text = stringResource(R.string.registration_documents_summary, total),
            style = MaterialTheme.typography.bodySmall,
            color = SlateMuted
        )
    }
}
