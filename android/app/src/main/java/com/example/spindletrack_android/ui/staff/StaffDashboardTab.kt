package com.example.spindletrack_android.ui.staff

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.orders.OrderFormatters
import com.example.spindletrack_android.data.orders.OrderGrouping
import com.example.spindletrack_android.data.staff.StaffDashboardStats
import com.example.spindletrack_android.data.staff.StaffOrderRules
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.CardBorder
import com.example.spindletrack_android.ui.theme.SlateMuted

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun StaffDashboardTab(
    staffFullName: String,
    viewModel: StaffDashboardViewModel,
    onOrderClick: (orderId: String) -> Unit,
    onNewOrderClick: () -> Unit,
    onOpenQueueClick: () -> Unit,
    onOpenOrdersClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val stats = state.stats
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.staff_tab_dashboard),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        IconButton(
                            onClick = viewModel::refresh,
                            enabled = !state.isRefreshing && !state.isLoading,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.staff_refresh),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StaffWelcomeBand(
                        firstName = OrderGrouping.firstName(staffFullName),
                        onNewOrderClick = onNewOrderClick,
                        onOpenQueueClick = onOpenQueueClick
                    )
                }
            }

            if (state.partialError) {
                item(key = "partial_error") {
                    SpindleTrackCard {
                        Text(
                            text = StaffOrderRules.PARTIAL_DASHBOARD_ERROR,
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

            if (!state.errorMessage.isNullOrBlank() && stats == null) {
                item(key = "error") {
                    SpindleTrackCard {
                        Text(
                            text = stringResource(R.string.staff_dashboard_error_title),
                            style = MaterialTheme.typography.titleLarge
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

            if (state.isLoading && stats == null) {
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
                            text = stringResource(R.string.staff_loading_dashboard),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            stats?.let { dashboard ->
                item(key = "stats") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StaffStatCard(
                                label = stringResource(R.string.staff_stat_services),
                                value = dashboard.activeServices.toString(),
                                caption = stringResource(R.string.staff_stat_active_services),
                                modifier = Modifier.weight(1f)
                            )
                            StaffStatCard(
                                label = stringResource(R.string.staff_stat_addons),
                                value = dashboard.activeAddOns.toString(),
                                caption = stringResource(R.string.staff_stat_active_addons),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StaffStatCard(
                                label = stringResource(R.string.staff_stat_orders),
                                value = dashboard.orderCount.toString(),
                                caption = stringResource(R.string.staff_stat_shop_orders),
                                modifier = Modifier.weight(1f)
                            )
                            StaffStatCard(
                                label = stringResource(R.string.staff_stat_pickup_queue),
                                value = dashboard.awaitingPickup.toString(),
                                caption = stringResource(R.string.staff_stat_awaiting_short),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                item(key = "queue_snapshot") {
                    SpindleTrackCard(contentPadding = 16.dp) {
                        Text(
                            text = stringResource(R.string.staff_pickup_queue_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CompactStat(
                                label = stringResource(R.string.staff_stat_awaiting_short),
                                value = dashboard.awaitingPickup.toString(),
                                modifier = Modifier.weight(1f)
                            )
                            CompactStat(
                                label = stringResource(R.string.staff_stat_overdue),
                                value = dashboard.overdueCount.toString(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CompactStat(
                                label = stringResource(R.string.staff_stat_value_in_queue),
                                value = OrderFormatters.formatPeso(dashboard.queueValue),
                                modifier = Modifier.weight(1f)
                            )
                            CompactStat(
                                label = stringResource(R.string.staff_stat_claimed),
                                value = dashboard.claimedCount.toString(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                item(key = "recent_header") {
                    StaffSectionHeader(
                        title = stringResource(R.string.staff_recent_orders_title),
                        actionLabel = if (dashboard.recentOrders.isNotEmpty()) {
                            stringResource(R.string.staff_view_all)
                        } else {
                            null
                        },
                        onAction = onOpenOrdersClick
                    )
                }

                if (dashboard.recentOrders.isEmpty()) {
                    item(key = "recent_empty") {
                        EmptyPanel(
                            title = stringResource(R.string.staff_recent_orders_empty_title),
                            body = stringResource(R.string.staff_recent_orders_empty_body)
                        )
                    }
                } else {
                    dashboard.recentOrders.forEach { order ->
                        item(key = "recent_${order.id}") {
                            StaffOrderCard(
                                order = order,
                                onClick = { onOrderClick(order.id) }
                            )
                        }
                    }
                }

                item(key = "pickup_header") {
                    StaffSectionHeader(
                        title = stringResource(R.string.staff_pickup_queue_title),
                        actionLabel = if (dashboard.pickupQueue.isNotEmpty()) {
                            stringResource(R.string.staff_view_all)
                        } else {
                            null
                        },
                        onAction = onOpenQueueClick
                    )
                }

                if (dashboard.pickupQueue.isEmpty()) {
                    item(key = "pickup_empty") {
                        EmptyPanel(
                            title = stringResource(R.string.staff_pickup_queue_empty_title),
                            body = stringResource(R.string.staff_pickup_queue_empty_body)
                        )
                    }
                } else {
                    item(key = "pickup_list") {
                        SpindleTrackCard(contentPadding = 14.dp) {
                            dashboard.pickupQueue.forEachIndexed { index, ready ->
                                if (index > 0) {
                                    Divider(color = CardBorder)
                                }
                                StaffQueueRow(
                                    orderCode = ready.orderCode,
                                    customerName = ready.customerName,
                                    totalPrice = ready.totalPrice,
                                    readyAt = ready.readyAt,
                                    overdue = ready.overdue,
                                    onClick = { onOrderClick(ready.id) },
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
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
private fun StaffWelcomeBand(
    firstName: String,
    onNewOrderClick: () -> Unit,
    onOpenQueueClick: () -> Unit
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
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(R.string.staff_workspace_eyebrow).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            color = Color.White.copy(alpha = 0.75f)
        )
        Text(
            text = stringResource(R.string.staff_welcome, firstName),
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White
        )
        Text(
            text = stringResource(R.string.staff_dashboard_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.82f)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onNewOrderClick,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color(0xFF0A2342)
                )
            ) {
                Text(
                    text = stringResource(R.string.staff_new_order),
                    fontWeight = FontWeight.SemiBold
                )
            }
            FilledTonalButton(
                onClick = onOpenQueueClick,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = Color.White.copy(alpha = 0.16f),
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = stringResource(R.string.staff_open_queue),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun CompactStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFF8FBFD),
        border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
        }
    }
}

@Composable
private fun EmptyPanel(title: String, body: String) {
    SpindleTrackCard(contentPadding = 22.dp) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(BrandBlueLight),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.ReceiptLong,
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
    }
}
