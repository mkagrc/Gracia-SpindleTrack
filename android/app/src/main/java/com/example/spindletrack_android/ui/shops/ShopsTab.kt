package com.example.spindletrack_android.ui.shops

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.spindletrack_android.BuildConfig
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.api.PublicShopDetailDto
import com.example.spindletrack_android.data.api.PublicShopSummaryDto
import com.example.spindletrack_android.data.shops.CebuMunicipalities
import com.example.spindletrack_android.data.shops.ShopDirections
import com.example.spindletrack_android.data.shops.ShopDirectionsOrigin
import com.example.spindletrack_android.data.shops.ShopHours
import com.example.spindletrack_android.data.shops.ShopRules
import com.example.spindletrack_android.ui.components.StatusPill
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.BrandNavy
import com.example.spindletrack_android.ui.theme.StatusClaimed
import com.example.spindletrack_android.ui.theme.StatusClaimedBg
import com.example.spindletrack_android.ui.theme.StatusReady
import com.example.spindletrack_android.ui.theme.StatusReadyBg

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun ShopsTab(
    viewModel: ShopsViewModel,
    onShopClick: (String) -> Unit,
    savedLatitude: Double? = null,
    savedLongitude: Double? = null,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val savedOrigin = remember(savedLatitude, savedLongitude) {
        ShopDirections.savedOrigin(savedLatitude, savedLongitude)
    }
    val directionsLauncher = rememberShopDirectionsLauncher()
    val pullRefreshState = rememberPullRefreshState(
        refreshing = state.refreshing,
        onRefresh = viewModel::refresh
    )
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            requestDeviceLocation(context, viewModel)
        } else {
            viewModel.onGeoPermissionDenied()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pullRefresh(pullRefreshState)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "directory-hero") {
                DirectoryHeader(
                    state = state,
                    onQueryChanged = viewModel::onQueryChanged,
                    onSubmit = viewModel::submitSearch,
                    onNearMe = {
                        when {
                            state.nearMeActive -> viewModel.clearNearMe()
                            ShopLocationProvider.hasPermission(context) ->
                                requestDeviceLocation(context, viewModel)
                            else -> {
                                viewModel.onGeoRequestStarted()
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        }
                    }
                )
            }

            state.geoStatus?.let { status ->
                item(key = "geo-status") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandBlue,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            if (state.showMunicipalityPicker || state.nearByGroupsVisible) {
                item(key = "municipality-picker") {
                    MunicipalityPicker(
                        selected = state.selectedMunicipality,
                        onSelected = viewModel::onMunicipalitySelected
                    )
                }
            }

            state.error?.let { message ->
                item(key = "error") {
                    ErrorCard(message = message, onRetry = viewModel::retry)
                }
            }

            when {
                state.isBusy && state.shops.isEmpty() &&
                    state.nearMeList.isEmpty() && state.nearby == null -> {
                    item(key = "loading") { LoadingShops() }
                }

                state.nearByGroupsVisible -> {
                    val nearby = state.nearby
                    val ownShops = nearby?.ownMunicipalityShops.orEmpty()
                        .filter { ShopRules.matchesQuery(it, state.query) }
                    val groups = nearby?.nearbyGroups.orEmpty().mapNotNull { group ->
                        val shops = group.shops.filter { ShopRules.matchesQuery(it, state.query) }
                        if (shops.isEmpty()) null else (group.municipality ?: "Other nearby") to shops
                    }
                    item(key = "active-heading") {
                        SectionHeading(
                            title = stringResource(R.string.shops_active_heading),
                            count = ownShops.size + groups.sumOf { it.second.size }
                        )
                    }
                    if (ownShops.isEmpty() && groups.isEmpty()) {
                        item(key = "nearby-empty") {
                            EmptyCard(stringResource(R.string.shops_nearby_empty_search))
                        }
                    }
                    if (ownShops.isNotEmpty()) {
                        item(key = "nearby-own-heading") {
                            val municipality = nearby?.customerMunicipality
                                ?.trim()
                                ?.takeIf { it.isNotEmpty() }
                            GroupHeading(
                                if (municipality != null) {
                                    stringResource(R.string.shops_near_me_heading, municipality)
                                } else {
                                    stringResource(R.string.shops_near_you_heading)
                                }
                            )
                        }
                        items(ownShops, key = { it.shopId ?: it.hashCode().toString() }) { shop ->
                            DirectoryShopCard(
                                shop = shop,
                                details = state.details[shop.shopId.orEmpty()],
                                savedOrigin = savedOrigin,
                                directionsLauncher = directionsLauncher,
                                onClick = { shop.shopId?.let(onShopClick) }
                            )
                        }
                    }
                    groups.forEachIndexed { index, (municipality, shops) ->
                        item(key = "group-heading-$municipality-$index") {
                            GroupHeading(stringResource(R.string.shops_in_municipality, municipality))
                        }
                        items(shops, key = { it.shopId ?: "$municipality-${it.hashCode()}" }) { shop ->
                            DirectoryShopCard(
                                shop = shop,
                                details = state.details[shop.shopId.orEmpty()],
                                savedOrigin = savedOrigin,
                                directionsLauncher = directionsLauncher,
                                onClick = { shop.shopId?.let(onShopClick) }
                            )
                        }
                    }
                }

                state.nearMeListMode -> {
                    val shops = state.nearMeList.filter { ShopRules.matchesQuery(it, state.query) }
                    item(key = "active-heading") {
                        SectionHeading(
                            title = stringResource(R.string.shops_active_heading),
                            count = shops.size
                        )
                    }
                    if (shops.isEmpty() && !state.isBusy && state.error == null) {
                        item(key = "near-me-empty") {
                            EmptyCard(stringResource(R.string.shops_nearby_empty_search))
                        }
                    }
                    items(shops, key = { it.shopId ?: it.hashCode().toString() }) { shop ->
                        DirectoryShopCard(
                            shop = shop,
                            details = state.details[shop.shopId.orEmpty()],
                            savedOrigin = savedOrigin,
                            directionsLauncher = directionsLauncher,
                            onClick = { shop.shopId?.let(onShopClick) }
                        )
                    }
                }

                else -> {
                    val shops = state.shops.filter { ShopRules.matchesQuery(it, state.query) }
                    item(key = "active-heading") {
                        SectionHeading(
                            title = stringResource(R.string.shops_active_heading),
                            count = shops.size
                        )
                    }
                    if (state.shops.isEmpty() && !state.loading) {
                        item(key = "empty") {
                            EmptyCard(
                                title = stringResource(R.string.shops_empty_title),
                                body = if (state.submittedQuery.isNotBlank()) {
                                    stringResource(R.string.shops_empty_search, state.submittedQuery)
                                } else {
                                    stringResource(R.string.shops_empty_listed)
                                }
                            )
                        }
                    } else if (shops.isEmpty() && !state.loading) {
                        item(key = "empty-filter") {
                            EmptyCard(stringResource(R.string.shops_empty_page_filter, state.query))
                        }
                    }
                    items(shops, key = { it.shopId ?: it.hashCode().toString() }) { shop ->
                        DirectoryShopCard(
                            shop = shop,
                            details = state.details[shop.shopId.orEmpty()],
                            savedOrigin = savedOrigin,
                            directionsLauncher = directionsLauncher,
                            onClick = { shop.shopId?.let(onShopClick) }
                        )
                    }
                    if (state.shops.isNotEmpty() || state.page > 0) {
                        item(key = "paging") {
                            PagingRow(
                                page = state.page,
                                isFirstPage = state.page == 0,
                                isLastPage = state.isLastPage,
                                enabled = !state.loading,
                                onPrevious = viewModel::previousPage,
                                onNext = viewModel::nextPage
                            )
                        }
                    }
                }
            }
        }

        PullRefreshIndicator(
            refreshing = state.refreshing,
            state = pullRefreshState,
            modifier = Modifier.align(Alignment.TopCenter),
            contentColor = MaterialTheme.colorScheme.primary
        )
    }
}

private fun requestDeviceLocation(context: Context, viewModel: ShopsViewModel) {
    viewModel.onGeoRequestStarted()
    ShopLocationProvider.request(context) { outcome ->
        when (outcome) {
            is ShopLocationOutcome.Success ->
                viewModel.onLocationResolved(outcome.latitude, outcome.longitude)
            ShopLocationOutcome.TimedOut -> viewModel.onGeoUnavailable(timedOut = true)
            ShopLocationOutcome.Unavailable -> viewModel.onGeoUnavailable(timedOut = false)
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun DirectoryHeader(
    state: ShopsUiState,
    onQueryChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onNearMe: () -> Unit
) {
    val keyboard = LocalSoftwareKeyboardController.current

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = stringResource(R.string.shops_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = BrandNavy
        )
        Text(
            text = stringResource(R.string.shops_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChanged,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.shops_search_placeholder)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    keyboard?.hide()
                    onSubmit()
                }
            )
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onNearMe,
                enabled = !state.geoBusy,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, BrandBlue.copy(alpha = 0.35f))
            ) {
                if (state.geoBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = stringResource(
                        if (state.nearMeActive) R.string.shops_clear_near_me else R.string.shops_near_me
                    ),
                    color = BrandBlue
                )
            }
            Button(
                onClick = {
                    keyboard?.hide()
                    onSubmit()
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.shops_search_button))
            }
        }
    }
}

@Composable
private fun MunicipalityPicker(
    selected: String,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.shops_municipality_label),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Box {
                OutlinedButton(
                    onClick = { expanded = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = selected.ifBlank {
                            stringResource(R.string.shops_municipality_placeholder)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Text("▾")
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    CebuMunicipalities.NAMES.forEach { name ->
                        DropdownMenuItem(
                            text = { Text(name) },
                            onClick = {
                                expanded = false
                                onSelected(name)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(title: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = BrandNavy
        )
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Text(
                text = stringResource(R.string.shops_count, count),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun GroupHeading(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = BrandBlue,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun DirectoryShopCard(
    shop: PublicShopSummaryDto,
    details: PublicShopDetailDto?,
    savedOrigin: ShopDirectionsOrigin?,
    directionsLauncher: ShopDirectionsLauncher,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    val plan = remember(shop) {
        ShopDirections.plan(
            latitude = shop.latitude,
            longitude = shop.longitude,
            address = ShopRules.fullShopAddress(shop)
        )
    }
    val openState = ShopHours.shopOpenNow(details?.openHours)
    val price = ShopRules.startingPrice(details?.services)
    val pinIssue = ShopRules.phCoordinateIssue(shop.latitude, shop.longitude) != null
    val area = ShopRules.formatMunicipalityProvince(shop)
    val distance = ShopRules.distanceLabel(shop.distanceKm)
    val ratingCount = shop.ratingCount

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 2.dp
    ) {
        Column {
            ShopPhoto(
                name = shop.name,
                url = ShopRules.resolveImageUrl(shop.profileImageUrl, BuildConfig.API_BASE_URL),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            )
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = shop.name?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.default_shop_name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OpenStatePill(openState)
                    if (area.isNotEmpty()) {
                        StatusPill(
                            text = area,
                            backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (pinIssue) {
                        StatusPill(
                            text = stringResource(R.string.shops_location_not_set),
                            backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (distance != null) {
                    Text(
                        text = distance,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = BrandBlue
                    )
                }
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(15.dp)
                    )
                    Text(
                        text = ShopRules.fullShopAddress(shop).ifBlank { "—" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (pinIssue && (!shop.address.isNullOrBlank() || !shop.municipality.isNullOrBlank())) {
                    Text(
                        text = stringResource(R.string.shops_pin_not_set),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFB45309)
                    )
                }
                if (!shop.contactNumber.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Phone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = shop.contactNumber.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                ShopRatingRow(
                    average = shop.ratingAverage,
                    count = ratingCount
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (price != null) {
                        Text(
                            text = stringResource(
                                R.string.shops_starting_at,
                                ShopRules.formatPeso(price)
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.shops_view_shop),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = BrandBlue
                        )
                        Icon(
                            imageVector = Icons.Filled.ArrowForward,
                            contentDescription = null,
                            tint = BrandBlue,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                if (plan.available) {
                    Divider(color = MaterialTheme.colorScheme.outline)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                directionsLauncher.open(
                                    ShopDirectionsRequest(
                                        latitude = shop.latitude,
                                        longitude = shop.longitude,
                                        address = ShopRules.fullShopAddress(shop),
                                        savedOrigin = savedOrigin
                                    )
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Navigation,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.shops_get_directions))
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End) {
                            if (savedOrigin != null) {
                                Text(
                                    text = stringResource(R.string.shop_directions_using_saved),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BrandBlue
                                )
                            }
                            if (plan.approximate) {
                                Text(
                                    text = stringResource(R.string.shops_approximate_location),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFB45309)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ShopPhoto(
    name: String?,
    url: String?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.background(BrandBlueLight),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Storefront,
            contentDescription = null,
            tint = BrandBlue,
            modifier = Modifier.size(34.dp)
        )
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = stringResource(
                    R.string.shop_detail_shop_photo,
                    name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.default_shop_name)
                ),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun OpenStatePill(openState: Boolean?) {
    when (openState) {
        true -> StatusPill(
            text = stringResource(R.string.shops_open_now),
            backgroundColor = StatusReadyBg,
            contentColor = StatusReady
        )
        false -> StatusPill(
            text = stringResource(R.string.shops_closed),
            backgroundColor = StatusClaimedBg,
            contentColor = StatusClaimed
        )
        null -> StatusPill(
            text = stringResource(R.string.shops_hours_not_set),
            backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun ShopRatingRow(average: Double?, count: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (count > 0) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = null,
                tint = Color(0xFFF59E0B),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = ShopRules.formatRatingAverage(average),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "(${ShopRules.reviewCountLabel(count)})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = stringResource(R.string.shops_no_ratings),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EmptyCard(
    body: String,
    title: String? = null
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = BrandBlueLight
            ) {
                Icon(
                    imageVector = Icons.Outlined.Storefront,
                    contentDescription = null,
                    tint = BrandBlue,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(24.dp)
                )
            }
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.shops_try_again))
            }
        }
    }
}

@Composable
private fun LoadingShops() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator()
        Text(
            text = stringResource(R.string.shops_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PagingRow(
    page: Int,
    isFirstPage: Boolean,
    isLastPage: Boolean,
    enabled: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        OutlinedButton(
            onClick = onPrevious,
            enabled = enabled && !isFirstPage,
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(stringResource(R.string.shops_previous))
        }
        Text(
            text = stringResource(R.string.shops_page, page + 1),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(
            onClick = onNext,
            enabled = enabled && !isLastPage,
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(stringResource(R.string.shops_next))
        }
    }
}
