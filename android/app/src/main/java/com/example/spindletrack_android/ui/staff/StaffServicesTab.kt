package com.example.spindletrack_android.ui.staff

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.example.spindletrack_android.data.orders.OrderFormatters
import com.example.spindletrack_android.data.staff.StaffCatalogEntry
import com.example.spindletrack_android.data.staff.StaffCatalogSection
import com.example.spindletrack_android.data.staff.StaffQueueCatalogRules
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.SlateMuted
import java.util.Locale

@OptIn(
    ExperimentalMaterialApi::class,
    ExperimentalComposeUiApi::class,
    ExperimentalMaterial3Api::class
)
@Composable
fun StaffServicesTab(
    viewModel: StaffServicesViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val entries = remember(state.services, state.addOns, state.section) {
        StaffQueueCatalogRules.catalogEntries(
            section = state.section,
            services = state.services,
            addOns = state.addOns
        )
    }
    val categories = remember(entries) { StaffQueueCatalogRules.categories(entries) }
    val visibleEntries = remember(entries, state.searchQuery, state.selectedCategory) {
        StaffQueueCatalogRules.visibleEntries(
            entries = entries,
            search = state.searchQuery,
            category = state.selectedCategory
        )
    }
    val serviceCount = state.services.count { it.active }
    val addOnCount = state.addOns.count { it.active }
    val isServices = state.section == StaffCatalogSection.SERVICES
    val pullRefreshState = rememberPullRefreshState(
        refreshing = state.isRefreshing,
        onRefresh = viewModel::refresh
    )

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
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.staff_services_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.staff_services_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
            } else {
                item(key = "tabs") {
                    TabRow(
                        selectedTabIndex = if (isServices) 0 else 1,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = BrandBlue
                    ) {
                        Tab(
                            selected = isServices,
                            onClick = { viewModel.selectSection(StaffCatalogSection.SERVICES) },
                            text = {
                                Text(
                                    text = stringResource(
                                        R.string.staff_queue_tab_count,
                                        stringResource(R.string.staff_services_tab_services),
                                        serviceCount
                                    ),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        )
                        Tab(
                            selected = !isServices,
                            onClick = { viewModel.selectSection(StaffCatalogSection.ADD_ONS) },
                            text = {
                                Text(
                                    text = stringResource(
                                        R.string.staff_queue_tab_count,
                                        stringResource(R.string.staff_services_tab_addons),
                                        addOnCount
                                    ),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        )
                    }
                }

                item(key = "search") {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::onSearchChanged,
                        placeholder = {
                            Text(
                                stringResource(
                                    if (isServices) {
                                        R.string.staff_services_search_services
                                    } else {
                                        R.string.staff_services_search_addons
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
                        trailingIcon = if (state.searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { viewModel.onSearchChanged("") }) {
                                    Icon(
                                        imageVector = Icons.Filled.Clear,
                                        contentDescription = stringResource(R.string.staff_services_clear_search)
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = { keyboardController?.hide() }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (categories.size > 1) {
                    item(key = "chips") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            item(key = "ALL") {
                                FilterChip(
                                    selected = state.selectedCategory.isBlank(),
                                    onClick = { viewModel.selectCategory("") },
                                    label = {
                                        Text(
                                            text = stringResource(
                                                R.string.staff_queue_tab_count,
                                                stringResource(R.string.staff_services_all),
                                                entries.size
                                            )
                                        )
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = BrandBlueLight,
                                        selectedLabelColor = BrandBlue
                                    )
                                )
                            }
                            items(items = categories, key = { it }) { category ->
                                FilterChip(
                                    selected = state.selectedCategory == category,
                                    onClick = { viewModel.selectCategory(category) },
                                    label = {
                                        Text(
                                            text = stringResource(
                                                R.string.staff_queue_tab_count,
                                                category,
                                                entries.count { it.category == category }
                                            )
                                        )
                                    },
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

                when {
                    state.isLoading && entries.isEmpty() && state.services.isEmpty() && state.addOns.isEmpty() -> {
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
                                    text = stringResource(R.string.staff_services_loading),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    entries.isEmpty() -> {
                        item(key = "empty") {
                            CatalogEmptyState(
                                title = stringResource(
                                    if (isServices) {
                                        R.string.staff_services_empty_services_title
                                    } else {
                                        R.string.staff_services_empty_addons_title
                                    }
                                ),
                                body = stringResource(
                                    if (isServices) {
                                        R.string.staff_services_empty_services_body
                                    } else {
                                        R.string.staff_services_empty_addons_body
                                    }
                                ),
                                icon = isServices
                            )
                        }
                    }

                    visibleEntries.isEmpty() -> {
                        item(key = "no_matches") {
                            CatalogEmptyState(
                                title = stringResource(R.string.staff_services_no_matches_title),
                                body = stringResource(R.string.staff_services_no_matches_body),
                                icon = false
                            ) {
                                OutlinedButton(
                                    onClick = viewModel::clearFilters,
                                    modifier = Modifier.height(48.dp),
                                    shape = RoundedCornerShape(24.dp)
                                ) {
                                    Text(stringResource(R.string.staff_clear_filters))
                                }
                            }
                        }
                    }

                    else -> {
                        items(items = visibleEntries, key = { it.id }) { entry ->
                            CatalogRow(entry = entry, isServices = isServices)
                        }
                        item(key = "total") {
                            Text(
                                text = stringResource(
                                    R.string.staff_services_total,
                                    visibleEntries.size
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
    }
}

@Composable
private fun CatalogRow(entry: StaffCatalogEntry, isServices: Boolean) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BrandBlueLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isServices) Icons.Outlined.Build else Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = BrandBlue,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(entry.category)
                        entry.notes?.let {
                            append(" · ")
                            append(it)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = OrderFormatters.formatPeso(entry.price),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(
                        R.string.staff_services_per_unit,
                        entry.unit ?: stringResource(R.string.staff_services_unit_fallback)
                    ).uppercase(Locale.ROOT),
                    style = MaterialTheme.typography.labelSmall,
                    color = SlateMuted
                )
            }
        }
    }
}

@Composable
private fun CatalogEmptyState(
    title: String,
    body: String,
    icon: Boolean,
    action: (@Composable () -> Unit)? = null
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
                imageVector = if (icon) Icons.Outlined.Build else Icons.Outlined.Search,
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
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Start
        )
        action?.invoke()
    }
}
