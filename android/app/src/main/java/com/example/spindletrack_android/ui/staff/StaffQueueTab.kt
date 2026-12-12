package com.example.spindletrack_android.ui.staff

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.api.ClaimedOrderDto
import com.example.spindletrack_android.data.api.ReadyOrderDto
import com.example.spindletrack_android.data.orders.OrderFormatters
import com.example.spindletrack_android.data.staff.StaffQueueStats
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.components.StatusPill
import com.example.spindletrack_android.ui.orders.PaymentPill
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.CardBorder
import com.example.spindletrack_android.ui.theme.SlateMuted
import com.example.spindletrack_android.ui.theme.StatusPendingBg
import com.example.spindletrack_android.ui.theme.StatusReadyBg

private val OverdueRowBackground = Color(0xFFFFFBEB)
private val OverdueBorder = Color(0xFFF59E0B)
private val OverdueContent = Color(0xFFB45309)
private val CompletedContent = Color(0xFF047857)

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun StaffQueueTab(
    viewModel: StaffQueueViewModel,
    onOrderClick: (orderId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    var showClaimed by rememberSaveable { mutableStateOf(false) }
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.staff_queue_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        IconButton(
                            onClick = viewModel::refresh,
                            enabled = !state.isLoading && !state.isRefreshing,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.staff_refresh),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.staff_queue_subtitle),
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
            } else if (state.isLoading && state.readyOrders == null) {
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
                            text = stringResource(R.string.staff_queue_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                val readyOrders = state.readyOrders
                val stats = state.stats ?: StaffQueueStats()
                item(key = "tabs") {
                    TabRow(
                        selectedTabIndex = if (showClaimed) 1 else 0,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = BrandBlue
                    ) {
                        Tab(
                            selected = !showClaimed,
                            onClick = { showClaimed = false },
                            text = {
                                Text(
                                    text = stringResource(
                                        R.string.staff_queue_tab_count,
                                        stringResource(R.string.staff_queue_tab_ready),
                                        stats.awaitingPickup
                                    ),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        )
                        Tab(
                            selected = showClaimed,
                            onClick = { showClaimed = true },
                            text = {
                                Text(
                                    text = stringResource(
                                        R.string.staff_queue_tab_count,
                                        stringResource(R.string.staff_queue_tab_claimed),
                                        stats.claimedCount
                                    ),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        )
                    }
                }

                item(key = "stats") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (showClaimed) {
                            StaffStatCard(
                                label = stringResource(R.string.staff_queue_stat_claimed),
                                value = stats.claimedCount.toString(),
                                caption = stringResource(R.string.staff_queue_stat_claimed_caption),
                                modifier = Modifier.fillMaxWidth()
                            )
                            StaffStatCard(
                                label = stringResource(R.string.staff_queue_stat_claimed_value),
                                value = OrderFormatters.formatPeso(stats.claimedValue),
                                caption = stringResource(R.string.staff_queue_stat_claimed_value_caption),
                                modifier = Modifier.fillMaxWidth()
                            )
                            StaffStatCard(
                                label = stringResource(R.string.staff_queue_stat_paid),
                                value = stats.paidClaimedCount.toString(),
                                caption = stringResource(R.string.staff_queue_stat_paid_caption),
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            StaffStatCard(
                                label = stringResource(R.string.staff_queue_stat_awaiting_pickup),
                                value = stats.awaitingPickup.toString(),
                                caption = stringResource(R.string.staff_queue_stat_awaiting_caption),
                                modifier = Modifier.fillMaxWidth()
                            )
                            StaffStatCard(
                                label = stringResource(R.string.staff_queue_stat_overdue),
                                value = stats.overdueCount.toString(),
                                caption = stringResource(R.string.staff_queue_stat_overdue_caption),
                                modifier = Modifier.fillMaxWidth()
                            )
                            StaffStatCard(
                                label = stringResource(R.string.staff_queue_stat_queue_value),
                                value = OrderFormatters.formatPeso(stats.queueValue),
                                caption = stringResource(R.string.staff_queue_stat_queue_value_caption),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                if (showClaimed) {
                    val claimed = readyOrders?.claimed.orEmpty()
                    if (claimed.isEmpty()) {
                        item(key = "empty_claimed") {
                            QueueEmptyState(
                                title = stringResource(R.string.staff_queue_empty_claimed_title),
                                body = stringResource(R.string.staff_queue_empty_claimed_body)
                            )
                        }
                    } else {
                        items(items = claimed, key = { it.id }) { order ->
                            ClaimedOrderRow(order = order, onClick = { onOrderClick(order.id) })
                        }
                    }
                } else {
                    val unclaimed = readyOrders?.unclaimed.orEmpty()
                    if (unclaimed.isEmpty()) {
                        item(key = "empty_ready") {
                            QueueEmptyState(
                                title = stringResource(R.string.staff_queue_empty_ready_title),
                                body = stringResource(R.string.staff_queue_empty_ready_body)
                            )
                        }
                    } else {
                        items(items = unclaimed, key = { it.id }) { order ->
                            ReadyOrderRow(order = order, onClick = { onOrderClick(order.id) })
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
private fun ReadyOrderRow(
    order: ReadyOrderDto,
    onClick: () -> Unit
) {
    QueueOrderCard(
        orderCode = order.orderCode,
        customerName = order.customerName,
        quantity = OrderFormatters.formatOrderQuantity(
            quantity = order.effectiveQuantity,
            unit = order.effectiveUnit,
            billingType = order.billingType
        ),
        totalPrice = order.totalPrice,
        paymentStatus = order.paymentStatus,
        timestamp = stringResource(
            R.string.staff_ready_since,
            OrderFormatters.formatDateTime(order.readyAt)
        ),
        overdue = order.overdue,
        claimed = false,
        onClick = onClick
    )
}

@Composable
private fun ClaimedOrderRow(
    order: ClaimedOrderDto,
    onClick: () -> Unit
) {
    QueueOrderCard(
        orderCode = order.orderCode,
        customerName = order.customerName,
        quantity = OrderFormatters.formatOrderQuantity(
            quantity = order.effectiveQuantity,
            unit = order.effectiveUnit,
            billingType = order.billingType
        ),
        totalPrice = order.totalPrice,
        paymentStatus = order.paymentStatus,
        timestamp = stringResource(
            R.string.staff_queue_claimed_at,
            OrderFormatters.formatDateTime(order.claimedAt)
        ),
        overdue = false,
        claimed = true,
        onClick = onClick
    )
}

@Composable
private fun QueueOrderCard(
    orderCode: String,
    customerName: String?,
    quantity: String,
    totalPrice: Double?,
    paymentStatus: String?,
    timestamp: String,
    overdue: Boolean,
    claimed: Boolean,
    onClick: () -> Unit
) {
    val background = if (overdue) OverdueRowBackground else MaterialTheme.colorScheme.surface
    val border = if (overdue) OverdueBorder else MaterialTheme.colorScheme.outline
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = background,
        border = BorderStroke(if (overdue) 1.5.dp else 1.dp, border),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = orderCode.ifBlank { stringResource(R.string.order_fallback_code) },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                PaymentPill(paymentStatus = paymentStatus)
            }
            Text(
                text = customerName?.takeIf { it.isNotBlank() } ?: "—",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.staff_order_quantity_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                    Text(
                        text = quantity,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.staff_order_total_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                    Text(
                        text = OrderFormatters.formatPeso(totalPrice),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = timestamp,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                when {
                    claimed -> StatusPill(
                        text = stringResource(R.string.staff_queue_completed),
                        backgroundColor = StatusReadyBg,
                        contentColor = CompletedContent
                    )
                    overdue -> StatusPill(
                        text = stringResource(R.string.staff_overdue_badge),
                        backgroundColor = StatusPendingBg,
                        contentColor = OverdueContent
                    )
                    else -> StatusPill(
                        text = stringResource(R.string.staff_queue_on_time),
                        backgroundColor = BrandBlueLight,
                        contentColor = BrandBlue
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueEmptyState(title: String, body: String) {
    SpindleTrackCard(contentPadding = 24.dp) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(BrandBlueLight),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Inbox,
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
