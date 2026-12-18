package com.example.spindletrack_android.ui.orders

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.api.CustomerOrderSummary
import com.example.spindletrack_android.data.api.CustomerStageEvent
import com.example.spindletrack_android.data.orders.LaundryStage
import com.example.spindletrack_android.data.orders.OrderFormatters
import com.example.spindletrack_android.data.orders.OrderStepperMapper
import com.example.spindletrack_android.data.orders.StageStepUi
import com.example.spindletrack_android.data.orders.StepperStepState
import com.example.spindletrack_android.ui.components.StatusPill
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.CardBorder
import com.example.spindletrack_android.ui.theme.ErrorContainerLight
import com.example.spindletrack_android.ui.theme.ErrorRed
import com.example.spindletrack_android.ui.theme.SlateMuted
import com.example.spindletrack_android.ui.theme.StatusClaimed
import com.example.spindletrack_android.ui.theme.StatusClaimedBg
import com.example.spindletrack_android.ui.theme.StatusPending
import com.example.spindletrack_android.ui.theme.StatusPendingBg
import com.example.spindletrack_android.ui.theme.StatusProgress
import com.example.spindletrack_android.ui.theme.StatusProgressBg
import com.example.spindletrack_android.ui.theme.StatusReady
import com.example.spindletrack_android.ui.theme.StatusReadyBg
import java.util.Locale

@Composable
fun StagePill(
    stage: String?,
    modifier: Modifier = Modifier
) {
    val normalized = stage?.trim()?.uppercase(Locale.ROOT)
    val label = LaundryStage.displayLabel(stage)
    val (bg, fg) = when (normalized) {
        "RECEIVED", "PENDING", null, "" -> StatusPendingBg to Color(0xFFB45309)
        "WASHING", "DRYING", "FOLDING" -> StatusProgressBg to StatusProgress
        "READY" -> StatusReadyBg to Color(0xFF047857)
        "CLAIMED" -> StatusClaimedBg to StatusClaimed
        "CANCELLED" -> ErrorContainerLight to ErrorRed
        else -> StatusPendingBg to StatusPending
    }
    StatusPill(
        text = label,
        backgroundColor = bg,
        contentColor = fg,
        modifier = modifier
    )
}

@Composable
fun PaymentPill(
    paymentStatus: String?,
    modifier: Modifier = Modifier
) {
    val normalized = paymentStatus?.trim()?.uppercase(Locale.ROOT)
    val label = OrderFormatters.formatPaymentStatus(paymentStatus)
    val (bg, fg) = when (normalized) {
        "PAID" -> StatusReadyBg to Color(0xFF047857)
        "PENDING" -> StatusProgressBg to StatusProgress
        else -> StatusPendingBg to Color(0xFFB45309)
    }
    StatusPill(
        text = label,
        backgroundColor = bg,
        contentColor = fg,
        modifier = modifier
    )
}

@Composable
fun CustomerOrderCard(
    order: CustomerOrderSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    showRateShopPrompt: Boolean = false
) {
    val borderColor = if (highlighted) BrandBlue.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (highlighted) 1.5.dp else 1.dp, borderColor),
        shadowElevation = if (highlighted) 3.dp else 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = order.orderCode.ifBlank { stringResource(R.string.order_fallback_code) },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = order.shopName?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.default_shop_name),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = stringResource(R.string.open_order_details),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!order.serviceName.isNullOrBlank()) {
                val qtyText = OrderFormatters.formatQuantity(
                    quantity = order.effectiveQuantity,
                    unit = order.effectiveUnit,
                    billingType = order.billingType
                )
                val serviceLine = if (qtyText != "N/A") {
                    "${order.serviceName} · $qtyText"
                } else {
                    order.serviceName
                }
                Text(
                    text = serviceLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StagePill(stage = order.stage)
                PaymentPill(paymentStatus = order.paymentStatus)
                if (showRateShopPrompt) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = StatusPendingBg
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = StatusPending,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = stringResource(R.string.rating_rate_shop_prompt),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = StatusPending
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = OrderFormatters.formatDate(order.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = OrderFormatters.formatPhp(order.totalPrice),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun OrderStageStepper(
    currentStage: String?,
    history: List<CustomerStageEvent>,
    modifier: Modifier = Modifier
) {
    val steps = OrderStepperMapper.buildSteps(currentStage, history)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        steps.forEachIndexed { index, step ->
            StepperRow(
                step = step,
                isLast = index == steps.lastIndex
            )
        }
    }
}

@Composable
private fun StepperRow(
    step: StageStepUi,
    isLast: Boolean
) {
    val dotColor = when (step.state) {
        StepperStepState.COMPLETED -> StatusReady
        StepperStepState.CURRENT -> BrandBlue
        StepperStepState.UPCOMING -> CardBorder
    }
    val lineColor = when (step.state) {
        StepperStepState.COMPLETED -> StatusReady.copy(alpha = 0.5f)
        StepperStepState.CURRENT, StepperStepState.UPCOMING -> CardBorder
    }
    val labelColor = when (step.state) {
        StepperStepState.COMPLETED -> MaterialTheme.colorScheme.onSurface
        StepperStepState.CURRENT -> BrandBlue
        StepperStepState.UPCOMING -> SlateMuted
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                modifier = Modifier.size(26.dp),
                shape = CircleShape,
                color = when (step.state) {
                    StepperStepState.COMPLETED -> StatusReady
                    StepperStepState.CURRENT -> BrandBlueLight
                    StepperStepState.UPCOMING -> Color(0xFFF1F5F9)
                },
                border = if (step.state == StepperStepState.CURRENT) {
                    BorderStroke(2.dp, BrandBlue)
                } else {
                    null
                }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    when (step.state) {
                        StepperStepState.COMPLETED -> Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        StepperStepState.CURRENT -> Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(dotColor, CircleShape)
                        )
                        StepperStepState.UPCOMING -> Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(SlateMuted.copy(alpha = 0.35f), CircleShape)
                        )
                    }
                }
            }
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(26.dp)
                        .background(lineColor)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Row(
            modifier = Modifier
                .weight(1f)
                .padding(top = 2.dp, bottom = if (isLast) 0.dp else 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = step.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (step.state == StepperStepState.CURRENT || step.state == StepperStepState.COMPLETED) {
                    FontWeight.SemiBold
                } else {
                    FontWeight.Normal
                },
                color = labelColor
            )
            if (!step.changedAt.isNullOrBlank()) {
                Text(
                    text = OrderFormatters.formatDateTime(step.changedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
