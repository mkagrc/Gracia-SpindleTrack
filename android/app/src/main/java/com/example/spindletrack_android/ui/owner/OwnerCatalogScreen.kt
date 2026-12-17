package com.example.spindletrack_android.ui.owner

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.orders.OrderFormatters
import com.example.spindletrack_android.data.owner.OwnerCatalogKind
import com.example.spindletrack_android.data.owner.OwnerCatalogRules
import com.example.spindletrack_android.data.owner.OwnerCatalogStatus
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.components.StatusPill
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.CardBorder
import com.example.spindletrack_android.ui.theme.SlateMuted
import com.example.spindletrack_android.ui.theme.StatusClaimed
import com.example.spindletrack_android.ui.theme.StatusClaimedBg
import com.example.spindletrack_android.ui.theme.StatusReady
import com.example.spindletrack_android.ui.theme.StatusReadyBg

@OptIn(
    ExperimentalMaterialApi::class,
    ExperimentalComposeUiApi::class,
    ExperimentalMaterial3Api::class
)
@Composable
fun OwnerCatalogScreen(
    viewModel: OwnerCatalogViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val isServices = state.section == OwnerCatalogKind.SERVICES
    val categories = remember(state.services, state.addOns, isServices) {
        if (isServices) {
            OwnerCatalogRules.serviceCategories(state.services)
        } else {
            OwnerCatalogRules.addOnCategories(state.addOns)
        }
    }
    val visibleServices = remember(
        state.services,
        state.searchQuery,
        state.status,
        state.selectedCategory
    ) {
        OwnerCatalogRules.filterServices(
            services = state.services,
            query = state.searchQuery,
            status = state.status,
            category = state.selectedCategory
        )
    }
    val visibleAddOns = remember(
        state.addOns,
        state.searchQuery,
        state.status,
        state.selectedCategory
    ) {
        OwnerCatalogRules.filterAddOns(
            addOns = state.addOns,
            query = state.searchQuery,
            status = state.status,
            category = state.selectedCategory
        )
    }
    val visibleCount = if (isServices) visibleServices.size else visibleAddOns.size
    val pullRefreshState = rememberPullRefreshState(
        refreshing = state.isRefreshing,
        onRefresh = viewModel::refresh
    )

    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        viewModel.clearNotice()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pullRefresh(pullRefreshState)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.navigate_back),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.owner_catalog_eyebrow),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BrandBlue
                        )
                        Text(
                            text = stringResource(R.string.owner_catalog_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.owner_catalog_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!state.errorMessage.isNullOrBlank()) {
                item(key = "error") {
                    SpindleTrackCard {
                        Text(
                            text = state.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Button(
                            onClick = viewModel::loadInitial,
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

            if (state.isLoading && state.services.isEmpty() && state.addOns.isEmpty()) {
                item(key = "loading") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = stringResource(R.string.owner_catalog_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                item(key = "tabs") {
                    TabRow(
                        selectedTabIndex = if (isServices) 0 else 1,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = BrandBlue
                    ) {
                        Tab(
                            selected = isServices,
                            onClick = { viewModel.selectSection(OwnerCatalogKind.SERVICES) },
                            text = {
                                Text(
                                    text = stringResource(
                                        R.string.staff_queue_tab_count,
                                        stringResource(R.string.staff_services_tab_services),
                                        state.services.size
                                    ),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        )
                        Tab(
                            selected = !isServices,
                            onClick = { viewModel.selectSection(OwnerCatalogKind.ADD_ONS) },
                            text = {
                                Text(
                                    text = stringResource(
                                        R.string.staff_queue_tab_count,
                                        stringResource(R.string.staff_services_tab_addons),
                                        state.addOns.size
                                    ),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        )
                    }
                }

                item(key = "toolbar") {
                    CatalogToolbar(
                        isServices = isServices,
                        searchQuery = state.searchQuery,
                        status = state.status,
                        selectedCategory = state.selectedCategory,
                        categories = categories,
                        onSearchChanged = viewModel::onSearchChanged,
                        onClearSearch = { viewModel.onSearchChanged("") },
                        onStatusSelected = viewModel::selectStatus,
                        onCategorySelected = viewModel::selectCategory,
                        onAdd = {
                            if (isServices) viewModel.openAddService() else viewModel.openAddAddOn()
                        },
                        onSearchIme = { keyboardController?.hide() }
                    )
                }

                when {
                    visibleCount == 0 -> {
                        item(key = "empty") {
                            CatalogEmptyState(
                                title = stringResource(
                                    if (isServices) {
                                        R.string.owner_catalog_empty_services
                                    } else {
                                        R.string.owner_catalog_empty_addons
                                    }
                                ),
                                isServices = isServices,
                                onAdd = {
                                    if (isServices) viewModel.openAddService() else viewModel.openAddAddOn()
                                }
                            )
                        }
                    }

                    else -> {
                        if (isServices) {
                            items(items = visibleServices, key = { it.id }) { service ->
                                ServiceCatalogCard(
                                    service = service,
                                    onEdit = { viewModel.openEditService(service) },
                                    onToggle = { viewModel.requestToggleService(service) }
                                )
                            }
                        } else {
                            items(items = visibleAddOns, key = { it.id }) { addOn ->
                                AddOnCatalogCard(
                                    addOn = addOn,
                                    onEdit = { viewModel.openEditAddOn(addOn) },
                                    onToggle = { viewModel.requestToggleAddOn(addOn) }
                                )
                            }
                        }
                        item(key = "total") {
                            Text(
                                text = stringResource(
                                    R.string.owner_catalog_total,
                                    visibleCount
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                    }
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

    state.serviceForm?.let { form ->
        OwnerServiceFormDialog(
            form = form,
            isEditing = state.isEditing,
            isSaving = state.isSaving,
            capacityError = state.serviceCapacityError,
            minimumError = state.serviceMinimumError,
            formError = state.formError,
            onFormChange = viewModel::onServiceFormChanged,
            onDismissRequest = viewModel::requestCloseForm,
            onSave = viewModel::submitServiceForm
        )
    }

    state.addOnForm?.let { form ->
        OwnerAddOnFormDialog(
            form = form,
            isEditing = state.isEditing,
            isSaving = state.isSaving,
            formError = state.formError,
            onFormChange = viewModel::onAddOnFormChanged,
            onDismissRequest = viewModel::requestCloseForm,
            onSave = viewModel::submitAddOnForm
        )
    }

    if (state.showDiscardConfirm) {
        OwnerDiscardDialog(
            onDismiss = viewModel::dismissDiscardConfirm,
            onDiscard = viewModel::discardAndCloseForm
        )
    }

    state.toggleTarget?.let { target ->
        OwnerToggleDialog(
            copy = OwnerCatalogRules.toggleCopy(target),
            isToggling = state.isToggling,
            errorMessage = state.toggleError,
            onDismiss = viewModel::dismissToggleDialog,
            onConfirm = viewModel::confirmToggle
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogToolbar(
    isServices: Boolean,
    searchQuery: String,
    status: OwnerCatalogStatus,
    selectedCategory: String,
    categories: List<String>,
    onSearchChanged: (String) -> Unit,
    onClearSearch: () -> Unit,
    onStatusSelected: (OwnerCatalogStatus) -> Unit,
    onCategorySelected: (String) -> Unit,
    onAdd: () -> Unit,
    onSearchIme: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChanged,
            placeholder = {
                Text(
                    stringResource(
                        if (isServices) {
                            R.string.owner_catalog_search_services
                        } else {
                            R.string.owner_catalog_search_addons
                        }
                    )
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(onClick = onClearSearch) {
                        Icon(
                            imageVector = Icons.Filled.Clear,
                            contentDescription = stringResource(R.string.owner_catalog_clear_search)
                        )
                    }
                }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearchIme() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryFilterSelect(
                selected = selectedCategory,
                categories = categories,
                onSelect = onCategorySelected,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onAdd,
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    stringResource(
                        if (isServices) {
                            R.string.owner_catalog_add_service
                        } else {
                            R.string.owner_catalog_add_addon
                        }
                    )
                )
            }
        }

        Text(
            text = stringResource(R.string.owner_catalog_status),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = SlateMuted
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OwnerCatalogStatus.entries.forEach { option ->
                val label = stringResource(
                    when (option) {
                        OwnerCatalogStatus.ALL -> R.string.owner_catalog_status_all
                        OwnerCatalogStatus.ACTIVE -> R.string.owner_catalog_status_active
                        OwnerCatalogStatus.INACTIVE -> R.string.owner_catalog_status_inactive
                    }
                )
                FilterChip(
                    selected = status == option,
                    onClick = { onStatusSelected(option) },
                    label = { Text(label) },
                    shape = RoundedCornerShape(999.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = BrandBlueLight,
                        selectedLabelColor = BrandBlue
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryFilterSelect(
    selected: String,
    categories: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val allLabel = stringResource(R.string.owner_catalog_all_categories)
    val display = if (selected == OwnerCatalogRules.ALL_CATEGORY) allLabel else selected
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = display,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.owner_catalog_field_category)) },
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
            DropdownMenuItem(
                text = { Text(allLabel) },
                onClick = {
                    onSelect(OwnerCatalogRules.ALL_CATEGORY)
                    expanded = false
                }
            )
            categories.forEach { category ->
                DropdownMenuItem(
                    text = { Text(category) },
                    onClick = {
                        onSelect(category)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun ServiceCatalogCard(
    service: ShopServiceDto,
    onEdit: () -> Unit,
    onToggle: () -> Unit
) {
    val dash = stringResource(R.string.owner_catalog_dash)
    val billingType = OwnerCatalogRules.normalizeBillingType(service.billingType, service.unit)
    val priceText = if (billingType == "FLAT") {
        OrderFormatters.formatPeso(service.pricePerUnit)
    } else {
        stringResource(
            R.string.owner_catalog_price_per_unit,
            OrderFormatters.formatPeso(service.pricePerUnit),
            OwnerCatalogRules.billingUnit(billingType)
        )
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, CardBorder),
        shadowElevation = 1.dp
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
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = service.name.ifBlank { dash },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = service.notes?.takeIf { it.isNotBlank() } ?: dash,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                CatalogStatusPill(active = service.active)
            }
            Divider(color = CardBorder)
            CatalogDetailRow(
                label = stringResource(R.string.owner_catalog_field_category),
                value = service.category?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.owner_catalog_category_other)
            )
            CatalogDetailRow(
                label = stringResource(R.string.owner_catalog_field_billing),
                value = OwnerCatalogRules.billingLabel(billingType)
            )
            CatalogDetailRow(
                label = stringResource(R.string.owner_catalog_field_price),
                value = priceText
            )
            CatalogDetailRow(
                label = stringResource(R.string.owner_catalog_field_weight),
                value = OwnerCatalogRules.serviceWeightLabel(service)
            )
            CatalogRowActions(
                active = service.active,
                onEdit = onEdit,
                onToggle = onToggle
            )
        }
    }
}

@Composable
private fun AddOnCatalogCard(
    addOn: ShopAddOnDto,
    onEdit: () -> Unit,
    onToggle: () -> Unit
) {
    val dash = stringResource(R.string.owner_catalog_dash)
    val unit = addOn.unit.ifBlank { stringResource(R.string.owner_catalog_unit_fallback) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, CardBorder),
        shadowElevation = 1.dp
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
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = addOn.itemName.ifBlank { dash },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = addOn.notes?.takeIf { it.isNotBlank() } ?: dash,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                CatalogStatusPill(active = addOn.active)
            }
            Divider(color = CardBorder)
            CatalogDetailRow(
                label = stringResource(R.string.owner_catalog_field_category),
                value = addOn.category?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.owner_catalog_category_other)
            )
            CatalogDetailRow(
                label = stringResource(R.string.owner_catalog_field_unit),
                value = unit
            )
            CatalogDetailRow(
                label = stringResource(R.string.owner_catalog_field_price),
                value = stringResource(
                    R.string.owner_catalog_price_per_unit,
                    OrderFormatters.formatPeso(addOn.addOnPrice),
                    unit
                )
            )
            CatalogDetailRow(
                label = stringResource(R.string.owner_catalog_field_stock),
                value = OwnerCatalogRules.formatStock(addOn)
            )
            CatalogRowActions(
                active = addOn.active,
                onEdit = onEdit,
                onToggle = onToggle
            )
        }
    }
}

@Composable
private fun CatalogDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = SlateMuted,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.15f)
        )
    }
}

@Composable
private fun CatalogRowActions(
    active: Boolean,
    onEdit: () -> Unit,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(
            onClick = onEdit,
            modifier = Modifier.height(48.dp)
        ) {
            Text(stringResource(R.string.owner_catalog_edit))
        }
        Spacer(modifier = Modifier.width(4.dp))
        TextButton(
            onClick = onToggle,
            modifier = Modifier.height(48.dp)
        ) {
            Text(
                text = stringResource(
                    if (active) {
                        R.string.owner_catalog_deactivate
                    } else {
                        R.string.owner_catalog_activate
                    }
                ),
                color = if (active) MaterialTheme.colorScheme.error else BrandBlue
            )
        }
    }
}

@Composable
private fun CatalogStatusPill(active: Boolean) {
    if (active) {
        StatusPill(
            text = stringResource(R.string.owner_status_active),
            backgroundColor = StatusReadyBg,
            contentColor = StatusReady
        )
    } else {
        StatusPill(
            text = stringResource(R.string.owner_catalog_status_inactive),
            backgroundColor = StatusClaimedBg,
            contentColor = StatusClaimed
        )
    }
}

@Composable
private fun CatalogEmptyState(
    title: String,
    isServices: Boolean,
    onAdd: () -> Unit
) {
    SpindleTrackCard(contentPadding = 24.dp) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(BrandBlueLight),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isServices) Icons.Outlined.Build else Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = BrandBlue,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Button(
            onClick = onAdd,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(24.dp)
        ) {
            Text(
                stringResource(
                    if (isServices) {
                        R.string.owner_catalog_add_service
                    } else {
                        R.string.owner_catalog_add_addon
                    }
                )
            )
        }
    }
}
