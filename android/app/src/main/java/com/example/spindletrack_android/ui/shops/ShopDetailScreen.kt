package com.example.spindletrack_android.ui.shops

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.spindletrack_android.R
import com.example.spindletrack_android.auth.AuthRepository
import com.example.spindletrack_android.data.api.PublicShopDetailDto
import com.example.spindletrack_android.data.api.PublicShopServiceDto
import com.example.spindletrack_android.data.api.ShopReviewDto
import com.example.spindletrack_android.data.shops.ShopCatalog
import com.example.spindletrack_android.data.shops.ShopDirections
import com.example.spindletrack_android.data.shops.ShopDirectionsOrigin
import com.example.spindletrack_android.data.shops.ShopHours
import com.example.spindletrack_android.data.shops.ShopRules
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.BrandNavy

private enum class ShopDetailTab(val labelRes: Int) {
    SERVICES(R.string.shop_detail_tab_services),
    ADDONS(R.string.shop_detail_tab_addons),
    LOCATION(R.string.shop_detail_tab_location),
    REVIEWS(R.string.shop_detail_tab_reviews)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopDetailScreen(
    shopId: String,
    repository: AuthRepository,
    onNavigateBack: () -> Unit,
    onTrackOrder: () -> Unit,
    savedLatitude: Double? = null,
    savedLongitude: Double? = null,
    modifier: Modifier = Modifier,
    viewModel: ShopDetailViewModel = viewModel(
        factory = ShopDetailViewModel.provideFactory(repository, shopId)
    )
) {
    val detailState by viewModel.detail.collectAsState()
    val reviewsState by viewModel.reviews.collectAsState()
    val context = LocalContext.current
    val savedOrigin = remember(savedLatitude, savedLongitude) {
        ShopDirections.savedOrigin(savedLatitude, savedLongitude)
    }
    val directionsLauncher = rememberShopDirectionsLauncher()
    var selectedTab by rememberSaveable { mutableStateOf(ShopDetailTab.SERVICES) }

    LaunchedEffect(selectedTab) {
        if (selectedTab == ShopDetailTab.REVIEWS) viewModel.loadReviews()
    }

    val loadedShop = (detailState as? ShopDetailUiState.Loaded)?.shop

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = loadedShop?.name?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.shop_detail_title),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
        ) {
            when (val state = detailState) {
                ShopDetailUiState.Loading -> DetailLoading()
                ShopDetailUiState.NotFound -> DetailFailure(
                    message = stringResource(R.string.shop_detail_not_found),
                    onBack = onNavigateBack
                )
                is ShopDetailUiState.Error -> DetailFailure(
                    message = state.message,
                    onBack = onNavigateBack,
                    onRetry = viewModel::load
                )
                is ShopDetailUiState.Loaded -> DetailContent(
                    shop = state.shop,
                    selectedTab = selectedTab,
                    onTabSelected = { selectedTab = it },
                    reviewsState = reviewsState,
                    onRetryReviews = { viewModel.loadReviews(force = true) },
                    savedOrigin = savedOrigin,
                    onDirections = {
                        directionsLauncher.open(
                            ShopDirectionsRequest(
                                latitude = state.shop.latitude,
                                longitude = state.shop.longitude,
                                address = ShopRules.fullShopAddress(state.shop),
                                savedOrigin = savedOrigin
                            )
                        )
                    },
                    onCall = { openShopDialer(context, state.shop.contactNumber) },
                    onTrackOrder = onTrackOrder
                )
            }
        }
    }
}

@Composable
private fun DetailContent(
    shop: PublicShopDetailDto,
    selectedTab: ShopDetailTab,
    onTabSelected: (ShopDetailTab) -> Unit,
    reviewsState: ShopReviewsUiState,
    onRetryReviews: () -> Unit,
    savedOrigin: ShopDirectionsOrigin?,
    onDirections: () -> Unit,
    onCall: () -> Unit,
    onTrackOrder: () -> Unit
) {
    val context = LocalContext.current
    val plan = ShopDirections.plan(
        latitude = shop.latitude,
        longitude = shop.longitude,
        address = ShopRules.fullShopAddress(shop)
    )
    val telUri = ShopDirections.telUri(shop.contactNumber)
    val openState = ShopHours.shopOpenNow(shop.openHours)
    val hasHours = ShopHours.hasOpenHours(shop.openHours)
    val schedule = ShopHours.weeklyHours(shop.openHours)
    val municipality = ShopRules.formatMunicipalityProvince(
        com.example.spindletrack_android.data.api.PublicShopSummaryDto(
            municipality = shop.municipality,
            province = shop.province
        )
    )
    val areaLabel = ShopRules.areaFromAddress(
        com.example.spindletrack_android.data.api.PublicShopSummaryDto(
            address = shop.address,
            municipality = shop.municipality,
            province = shop.province
        )
    )
    var hoursExpanded by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        DetailHero(shop = shop, areaLabel = municipality)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onDirections,
                enabled = plan.available,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Navigation,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.shops_get_directions))
            }
            OutlinedButton(
                onClick = onCall,
                enabled = telUri != null,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Phone,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.shop_detail_call_shop))
            }
        }
        if (savedOrigin != null) {
            Text(
                text = stringResource(R.string.shop_directions_using_saved),
                style = MaterialTheme.typography.bodySmall,
                color = BrandBlue
            )
        }
        if (plan.approximate) {
            Text(
                text = stringResource(R.string.shop_detail_approximate_hint),
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFB45309)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatCard(
                label = stringResource(R.string.shop_detail_location_title),
                primary = areaLabel,
                secondary = municipality.ifBlank {
                    stringResource(R.string.shop_detail_municipality_not_set)
                },
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = stringResource(R.string.shop_detail_hours_title),
                primary = ShopHours.todayLabel(shop.openHours),
                secondary = null,
                modifier = Modifier.weight(1f)
            ) {
                OpenStatePill(openState)
                if (hasHours) {
                    TextButton(
                        onClick = { hoursExpanded = !hoursExpanded },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)
                    ) {
                        Text(stringResource(R.string.shop_detail_full_week))
                    }
                }
            }
        }
        if (hasHours && hoursExpanded) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    schedule.orEmpty().forEach { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = row.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = ShopHours.formatScheduleRow(row),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shadowElevation = 2.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShopDetailTab.entries.forEach { tab ->
                        val selected = tab == selectedTab
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) BrandBlue else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clickable { onTabSelected(tab) }
                        ) {
                            Text(
                                text = stringResource(tab.labelRes),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                when (selectedTab) {
                    ShopDetailTab.SERVICES -> ServicesTab(shop)
                    ShopDetailTab.ADDONS -> AddOnsTab(shop)
                    ShopDetailTab.LOCATION -> LocationTab(
                        shop = shop,
                        municipality = municipality,
                        plan = plan,
                        schedule = schedule,
                        onViewOnMap = {
                            if (plan.viewOnMapUrl.isNotEmpty()) {
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent(
                                            android.content.Intent.ACTION_VIEW,
                                            android.net.Uri.parse(plan.viewOnMapUrl)
                                        )
                                    )
                                }
                            }
                        }
                    )
                    ShopDetailTab.REVIEWS -> ReviewsPanel(
                        state = reviewsState,
                        onRetry = onRetryReviews
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = BrandBlueLight
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.shop_detail_track_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = BrandNavy
                )
                Text(
                    text = stringResource(R.string.shop_detail_track_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onTrackOrder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(top = 6.dp),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Text(stringResource(R.string.shop_detail_track_button))
                }
            }
        }
    }
}

@Composable
private fun DetailHero(
    shop: PublicShopDetailDto,
    areaLabel: String
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = BrandNavy
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ShopPhoto(
                    name = shop.name,
                    url = ShopRules.resolveImageUrl(
                        shop.profileImageUrl,
                        com.example.spindletrack_android.BuildConfig.API_BASE_URL
                    ),
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = shop.name?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.default_shop_name),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HeroPill(stringResource(R.string.shop_detail_active), Color(0xFFBAE6FD))
                        if (areaLabel.isNotBlank()) HeroPill(areaLabel, Color.White.copy(alpha = 0.9f))
                        if (shop.ratingCount > 0) {
                            HeroPill(
                                "${ShopRules.formatRatingAverage(shop.ratingAverage)} · " +
                                    ShopRules.reviewCountLabel(shop.ratingCount),
                                Color.White.copy(alpha = 0.9f)
                            )
                        } else {
                            HeroPill(
                                stringResource(R.string.shops_no_ratings),
                                Color.White.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
            Divider(color = Color.White.copy(alpha = 0.15f))
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Storefront,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(15.dp)
                )
                Text(
                    text = ShopRules.fullShopAddress(shop).ifBlank {
                        stringResource(R.string.shop_detail_address_not_provided)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f)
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
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = shop.contactNumber.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroPill(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.White.copy(alpha = 0.14f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun StatCard(
    label: String,
    primary: String,
    secondary: String?,
    modifier: Modifier = Modifier,
    extra: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = primary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (secondary != null) {
                Text(
                    text = secondary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            extra?.invoke()
        }
    }
}

@Composable
private fun ServicesTab(shop: PublicShopDetailDto) {
    val groups = ShopCatalog.groupServicesByCategory(shop.services)
    if (groups.isEmpty()) {
        EmptyTabText(stringResource(R.string.shop_detail_no_services))
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        groups.forEach { group ->
            Text(
                text = group.category.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            group.services.forEachIndexed { index, service ->
                if (index > 0) Divider(color = MaterialTheme.colorScheme.outline)
                ServiceRow(service)
            }
        }
    }
}

@Composable
private fun ServiceRow(service: PublicShopServiceDto) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = service.name?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.default_service_name),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = ShopCatalog.serviceNote(service),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!service.notes.isNullOrBlank()) {
                Text(
                    text = service.notes,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = ShopRules.formatPeso(service.referencePrice),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = ShopCatalog.serviceUnitLabel(service),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AddOnsTab(shop: PublicShopDetailDto) {
    val addOns = ShopCatalog.visibleAddOns(shop.addOns)
    if (addOns.isEmpty()) {
        EmptyTabText(stringResource(R.string.shop_detail_no_addons))
        return
    }
    Column {
        addOns.forEachIndexed { index, addOn ->
            if (index > 0) Divider(color = MaterialTheme.colorScheme.outline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = addOn.name?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.default_addon_name),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ShopCatalog.addOnUnitSuffix(addOn)?.let { suffix ->
                        Text(
                            text = stringResource(R.string.shop_detail_price_unit_addon, suffix.removePrefix("per ")),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = ShopRules.formatPeso(addOn.price),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun LocationTab(
    shop: PublicShopDetailDto,
    municipality: String,
    plan: com.example.spindletrack_android.data.shops.ShopDirectionsPlan,
    schedule: List<com.example.spindletrack_android.data.shops.ShopScheduleDay>?,
    onViewOnMap: () -> Unit
) {
    val hasCoords = ShopRules.isValidPhCoordinate(shop.latitude, shop.longitude)
    val hasAddress = !shop.address.isNullOrBlank() || !shop.municipality.isNullOrBlank()
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LocationInfoCard(
                label = stringResource(R.string.shop_detail_address_label),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = ShopRules.fullShopAddress(shop).ifBlank {
                        stringResource(R.string.shop_detail_address_not_provided)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (municipality.isNotBlank()) {
                    Text(
                        text = municipality,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (plan.viewOnMapUrl.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.shop_detail_view_on_map),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = BrandBlue,
                        modifier = Modifier.clickable(onClick = onViewOnMap)
                    )
                }
                if (!hasCoords && hasAddress) {
                    Text(
                        text = stringResource(R.string.shops_pin_not_set),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFB45309)
                    )
                }
            }
            LocationInfoCard(
                label = stringResource(R.string.shop_detail_contact_label),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = shop.contactNumber?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.shop_detail_not_provided),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (hasCoords) {
                    Text(
                        text = String.format(
                            java.util.Locale.US,
                            "%.5f, %.5f",
                            shop.latitude,
                            shop.longitude
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.shop_detail_weekly_hours),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = BrandNavy
        )
        if (schedule == null) {
            Text(
                text = stringResource(R.string.shops_hours_not_set),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column {
                schedule.forEach { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = row.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (row.closed) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Text(
                            text = ShopHours.formatScheduleRow(row),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (row.closed) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
        }
        if (!hasCoords) {
            Text(
                text = if (hasAddress) {
                    stringResource(R.string.shop_detail_location_unavailable_title)
                } else {
                    stringResource(R.string.shop_detail_location_unknown_title)
                },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (hasAddress) {
                    stringResource(R.string.shop_detail_location_unavailable_body)
                } else {
                    stringResource(R.string.shop_detail_location_unknown_body)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LocationInfoCard(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            content()
        }
    }
}

@Composable
private fun ReviewsPanel(
    state: ShopReviewsUiState,
    onRetry: () -> Unit
) {
    when {
        state.loading -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                Text(
                    text = stringResource(R.string.shop_detail_reviews_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        state.error != null -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.error,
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

        else -> {
            val summary = state.summary
            val reviews = summary?.reviews.orEmpty()
            val count = summary?.count ?: 0
            val average = summary?.average ?: 0.0
            val shown = reviews.size
            val buckets = ShopCatalog.ratingDistribution(reviews)
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (count > 0) ShopRules.formatRatingAverage(average) else "—",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = BrandNavy
                            )
                            StarsRow(value = average, size = 16.dp)
                            Text(
                                text = if (count > 0) {
                                    if (count == 1) {
                                        stringResource(R.string.shop_detail_rating_count_single, count)
                                    } else {
                                        stringResource(R.string.shop_detail_rating_count, count)
                                    }
                                } else {
                                    stringResource(R.string.shops_no_ratings)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            buckets.forEach { bucket ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.shop_detail_review_star, bucket.stars),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(MaterialTheme.colorScheme.outline)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(
                                                    ShopCatalog.distributionPercent(bucket.count, shown)
                                                )
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(Color(0xFFF59E0B))
                                        )
                                    }
                                    Text(
                                        text = bucket.count.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.shop_detail_reviews_breakdown),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (reviews.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = stringResource(R.string.shop_detail_reviews_empty_title),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.shop_detail_reviews_empty_body),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Column {
                        reviews.forEachIndexed { index, review ->
                            if (index > 0) Divider(color = MaterialTheme.colorScheme.outline)
                            ReviewRow(review)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewRow(review: ShopReviewDto) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = BrandBlueLight,
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = ShopRules.shopInitials(review.customerName),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = BrandNavy
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = review.customerName?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.shop_detail_customer),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = ShopHours.formatReviewDate(review.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StarsRow(value = review.stars.toDouble(), size = 13.dp)
            if (!review.comment.isNullOrBlank()) {
                Text(
                    text = review.comment,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun StarsRow(value: Double, size: Dp) {
    val rounded = Math.round(value).coerceIn(0, 5)
    Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        (1..5).forEach { index ->
            Icon(
                imageVector = if (index <= rounded) Icons.Filled.Star else Icons.Outlined.Star,
                contentDescription = null,
                tint = if (index <= rounded) Color(0xFFF59E0B) else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(size)
            )
        }
    }
}

@Composable
private fun EmptyTabText(text: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        )
    }
}

@Composable
private fun DetailLoading() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator()
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.shop_detail_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DetailFailure(
    message: String,
    onBack: () -> Unit,
    onRetry: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.shop_detail_error_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (onRetry != null) {
                    Button(
                        onClick = onRetry,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Text(stringResource(R.string.shops_try_again))
                    }
                }
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Text(stringResource(R.string.shops_back))
                }
            }
        }
    }
}
