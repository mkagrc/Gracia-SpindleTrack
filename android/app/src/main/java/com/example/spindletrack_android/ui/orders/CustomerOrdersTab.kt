package com.example.spindletrack_android.ui.orders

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocalLaundryService
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.orders.OrderGrouping
import com.example.spindletrack_android.data.orders.OrderStatusRealtimeListener
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.google.firebase.database.FirebaseDatabase

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun CustomerOrdersTab(
    customerFullName: String,
    viewModel: CustomerOrdersViewModel,
    firebaseDatabase: FirebaseDatabase,
    onOrderClick: (orderId: String) -> Unit,
    onTrackOrderClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val effectiveOrders = remember(state.orders, state.liveStages) {
        state.effectiveOrders
    }
    val grouped = remember(effectiveOrders) {
        OrderGrouping.group(effectiveOrders)
    }
    val orderIdsKey = remember(state.orders) {
        state.orders.map { it.id }
    }

    val realtimeListener = remember(firebaseDatabase, viewModel) {
        OrderStatusRealtimeListener(
            firebaseDatabase = firebaseDatabase,
            tracker = viewModel.realtimeTracker,
            onPermissionError = {}
        )
    }

    DisposableEffect(orderIdsKey) {
        if (orderIdsKey.isNotEmpty()) {
            realtimeListener.subscribe(orderIdsKey)
        }
        onDispose {
            realtimeListener.dispose()
        }
    }

    val listState = rememberLazyListState()
    val shouldLoadMore by remember(state.hasMorePages, state.isLoadingMore) {
        derivedStateOf {
            if (!state.hasMorePages || state.isLoadingMore) return@derivedStateOf false
            val totalItems = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 0 && lastVisible >= totalItems - 3
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            viewModel.loadNextPage()
        }
    }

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
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "greeting_band") {
                OrdersGreetingBand(
                    firstName = OrderGrouping.firstName(customerFullName),
                    activeCount = grouped.counts.active,
                    readyCount = grouped.counts.ready,
                    onTrackOrderClick = onTrackOrderClick
                )
            }

            if (!state.errorMessage.isNullOrBlank()) {
                item(key = "error_card") {
                    SpindleTrackCard {
                        Text(
                            text = stringResource(R.string.orders_error_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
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

            if (state.isInitialLoading) {
                item(key = "loading_orders") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = stringResource(R.string.orders_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (effectiveOrders.isEmpty() && state.errorMessage.isNullOrBlank()) {
                item(key = "empty_orders") {
                    SpindleTrackCard(contentPadding = 28.dp) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                modifier = Modifier.size(64.dp),
                                shape = CircleShape,
                                color = BrandBlueLight
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.LocalLaundryService,
                                        contentDescription = null,
                                        tint = BrandBlue,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.orders_empty_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = stringResource(R.string.orders_empty_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            FilledTonalButton(
                                onClick = onTrackOrderClick,
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(stringResource(R.string.track_an_order))
                            }
                        }
                    }
                }
            } else if (effectiveOrders.isNotEmpty()) {
                grouped.latest?.let { latestOrder ->
                    item(key = "latest_header") {
                        SectionHeading(
                            title = stringResource(R.string.latest_order_heading),
                            count = null
                        )
                    }
                    item(key = "latest_${latestOrder.id}") {
                        CustomerOrderCard(
                            order = latestOrder,
                            highlighted = true,
                            onClick = { onOrderClick(latestOrder.id) }
                        )
                    }
                }

                item(key = "active_header") {
                    SectionHeading(
                        title = stringResource(R.string.active_orders_heading),
                        count = grouped.active.size
                    )
                }

                if (grouped.active.isEmpty()) {
                    item(key = "active_empty") {
                        SpindleTrackCard {
                            Text(
                                text = stringResource(R.string.active_orders_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(
                        items = grouped.active,
                        key = { "active_${it.id}" }
                    ) { order ->
                        CustomerOrderCard(
                            order = order,
                            onClick = { onOrderClick(order.id) }
                        )
                    }
                }

                item(key = "claimed_header") {
                    SectionHeading(
                        title = stringResource(R.string.claimed_orders_heading),
                        count = grouped.claimed.size
                    )
                }

                if (grouped.claimed.isEmpty()) {
                    item(key = "claimed_empty") {
                        SpindleTrackCard {
                            Text(
                                text = stringResource(R.string.claimed_orders_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(
                        items = grouped.claimed,
                        key = { "claimed_${it.id}" }
                    ) { order ->
                        CustomerOrderCard(
                            order = order,
                            showRateShopPrompt = state.ratedOrders[order.id] == false,
                            onClick = { onOrderClick(order.id) }
                        )
                    }
                }

                if (state.hasMorePages || state.isLoadingMore) {
                    item(key = "load_more") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (state.isLoadingMore) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 2.5.dp
                                )
                            } else {
                                OutlinedButton(
                                    onClick = viewModel::loadNextPage,
                                    modifier = Modifier.height(48.dp),
                                    shape = RoundedCornerShape(24.dp)
                                ) {
                                    Text(stringResource(R.string.load_more_orders))
                                }
                            }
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
private fun OrdersGreetingBand(
    firstName: String,
    activeCount: Int,
    readyCount: Int,
    onTrackOrderClick: () -> Unit
) {
    val gradient = Brush.linearGradient(
        colors = listOf(
            Color(0xFF0A2342),
            Color(0xFF0F3358),
            Color(0xFF1593A6)
        )
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(gradient)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.greeting_hi, firstName),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Text(
                    text = stringResource(R.string.orders_greeting_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.82f)
                )
            }
            Surface(
                onClick = onTrackOrderClick,
                shape = RoundedCornerShape(999.dp),
                color = Color.White.copy(alpha = 0.16f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.track_short),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GreetingStatChip(
                label = stringResource(R.string.stat_active_orders),
                count = activeCount,
                modifier = Modifier.weight(1f)
            )
            GreetingStatChip(
                label = stringResource(R.string.stat_ready_orders),
                count = readyCount,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun GreetingStatChip(
    label: String,
    count: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.9f)
            )
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun SectionHeading(
    title: String,
    count: Int?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (count != null) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = BrandBlueLight
            ) {
                Text(
                    text = count.toString(),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = BrandBlue
                )
            }
        }
    }
}
