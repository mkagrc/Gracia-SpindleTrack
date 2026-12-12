package com.example.spindletrack_android.ui.staff

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Divider
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.api.CustomerStageEvent
import com.example.spindletrack_android.data.api.OrderInvoice
import com.example.spindletrack_android.data.api.StaffOrderSummaryDto
import com.example.spindletrack_android.data.api.StaffStageHistoryDto
import com.example.spindletrack_android.data.orders.OrderFormatters
import com.example.spindletrack_android.data.orders.OrderStepperMapper
import com.example.spindletrack_android.data.orders.StepperStepState
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.components.StatusPill
import com.example.spindletrack_android.ui.orders.PaymentPill
import com.example.spindletrack_android.ui.orders.StagePill
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.CardBorder
import com.example.spindletrack_android.ui.theme.SlateMuted
import com.example.spindletrack_android.ui.theme.StatusClaimedBg
import com.example.spindletrack_android.ui.theme.StatusPendingBg
import com.example.spindletrack_android.ui.theme.StatusReady
import com.example.spindletrack_android.ui.theme.StatusReadyBg
import java.util.Locale

@Composable
fun StaffOrderCard(
    order: StaffOrderSummaryDto,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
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
                        text = order.customerName.ifBlank { "—" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = stringResource(R.string.open_order_details),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val quantity = OrderFormatters.formatOrderQuantity(
                quantity = order.effectiveQuantity,
                unit = order.effectiveUnit,
                billingType = order.billingType
            )
            val serviceLine = buildString {
                append(order.serviceName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.default_service_name))
                if (quantity != "N/A" && quantity != "Flat rate") {
                    append(" · ")
                    append(quantity)
                }
            }
            Text(
                text = serviceLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StagePill(stage = order.stage)
                PaymentPill(paymentStatus = order.paymentStatus)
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
                    text = OrderFormatters.formatPeso(order.totalPrice),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun StaffStatCard(
    label: String,
    value: String,
    caption: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StaffQueueRow(
    orderCode: String,
    customerName: String?,
    totalPrice: Double?,
    readyAt: String?,
    overdue: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val interactive = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFF8FBFD))
            .then(interactive)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = orderCode.ifBlank { stringResource(R.string.order_fallback_code) },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = OrderFormatters.formatPeso(totalPrice),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = customerName?.takeIf { it.isNotBlank() } ?: "—",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!readyAt.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.staff_ready_since, OrderFormatters.formatDateTime(readyAt)),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
            if (overdue) {
                StatusPill(
                    text = stringResource(R.string.staff_overdue_badge),
                    backgroundColor = StatusPendingBg,
                    contentColor = Color(0xFFB45309)
                )
            }
        }
    }
}

@Composable
fun StaffInfoField(
    label: String,
    value: String,
    emphasize: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = SlateMuted
        )
        Text(
            text = value,
            style = if (emphasize) {
                MaterialTheme.typography.titleMedium
            } else {
                MaterialTheme.typography.bodyMedium
            },
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun StaffStageStepper(
    currentStage: String?,
    history: List<StaffStageHistoryDto>,
    modifier: Modifier = Modifier
) {
    val events = history.map { CustomerStageEvent(stage = it.stage, changedAt = it.changedAt) }
    val steps = OrderStepperMapper.buildSteps(currentStage, events)
    val byStage = history
        .sortedBy { it.changedAt.orEmpty() }
        .associateBy { it.stage?.trim()?.uppercase(Locale.ROOT) }
    Column(modifier = modifier.fillMaxWidth()) {
        steps.forEachIndexed { index, step ->
            val row = byStage[step.stage.apiValue]
            StaffStepperRow(
                label = step.label,
                state = step.state,
                changedAt = step.changedAt,
                changedByName = row?.changedByName,
                isLast = index == steps.lastIndex
            )
        }
    }
}

@Composable
private fun StaffStepperRow(
    label: String,
    state: StepperStepState,
    changedAt: String?,
    changedByName: String?,
    isLast: Boolean
) {
    val labelColor = when (state) {
        StepperStepState.COMPLETED -> MaterialTheme.colorScheme.onSurface
        StepperStepState.CURRENT -> BrandBlue
        StepperStepState.UPCOMING -> SlateMuted
    }
    val lineColor = when (state) {
        StepperStepState.COMPLETED -> StatusReady.copy(alpha = 0.5f)
        else -> CardBorder
    }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                modifier = Modifier.size(26.dp),
                shape = CircleShape,
                color = when (state) {
                    StepperStepState.COMPLETED -> StatusReady
                    StepperStepState.CURRENT -> BrandBlueLight
                    StepperStepState.UPCOMING -> Color(0xFFF1F5F9)
                },
                border = if (state == StepperStepState.CURRENT) {
                    BorderStroke(2.dp, BrandBlue)
                } else {
                    null
                }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    when (state) {
                        StepperStepState.COMPLETED -> Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        StepperStepState.CURRENT -> Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(BrandBlue, CircleShape)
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
                        .height(30.dp)
                        .background(lineColor)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = 2.dp, bottom = if (isLast) 0.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (state == StepperStepState.UPCOMING) FontWeight.Normal else FontWeight.SemiBold,
                    color = labelColor
                )
                if (!changedAt.isNullOrBlank()) {
                    Text(
                        text = OrderFormatters.formatDateTime(changedAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            val staffName = changedByName?.takeIf { it.isNotBlank() }
            if (staffName != null && state != StepperStepState.UPCOMING) {
                Text(
                    text = staffName,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
        }
    }
}

@Composable
fun StaffInvoiceCard(
    invoice: OrderInvoice,
    fallbackOrderCode: String?,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val service = invoice.service
    val billingType = service?.billingType
    val unit = invoice.quantityUnit
    val billedQuantity = invoice.billedWeightKg ?: invoice.quantity
    val quantityText = OrderFormatters.formatQuantity(billedQuantity, unit, billingType)
    val shopName = invoice.shopName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.default_shop_name)
    val code = invoice.orderCode ?: fallbackOrderCode ?: stringResource(R.string.order_fallback_code)

    SpindleTrackCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.invoice_receipt_eyebrow).uppercase(Locale.ROOT),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = BrandBlue
                )
                Text(
                    text = stringResource(R.string.invoice_title),
                    style = MaterialTheme.typography.titleLarge
                )
            }
            FilledTonalButton(
                onClick = onShare,
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.share_invoice))
            }
        }

        Divider(color = CardBorder)

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = shopName.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = SlateMuted
            )
            Text(
                text = code,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            if (!invoice.shopContactNumber.isNullOrBlank()) {
                Text(
                    text = invoice.shopContactNumber,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
            Text(
                text = stringResource(
                    R.string.invoice_created,
                    OrderFormatters.formatDateTime(invoice.createdAt)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = SlateMuted
            )
            if (!invoice.customerName.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.invoice_billed_to) + ": " + invoice.customerName,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
        }

        Divider(color = CardBorder)

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = service?.name?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.default_service_name),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = quantityText,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
                Text(
                    text = OrderFormatters.formatPeso(invoice.serviceSubtotal),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            val minimumNote = OrderFormatters.billedWeightNote(invoice)
            if (minimumNote.isNotBlank()) {
                Text(
                    text = minimumNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted
                )
            }
        }

        invoice.addOns.forEach { addOn ->
            Divider(color = CardBorder)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = addOn.name ?: stringResource(R.string.default_addon_name),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = buildString {
                            append('×')
                            append(addOn.quantity)
                            addOn.unit?.takeIf { it.isNotBlank() }?.let {
                                append(' ')
                                append(it)
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                }
                Text(
                    text = OrderFormatters.formatPeso(addOn.lineTotal),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Divider(color = CardBorder)

        InvoiceSummaryRow(
            label = stringResource(R.string.invoice_service_label),
            amount = OrderFormatters.formatPeso(invoice.serviceSubtotal)
        )
        InvoiceSummaryRow(
            label = stringResource(R.string.invoice_addons_label),
            amount = OrderFormatters.formatPeso(invoice.addOnsSubtotal)
        )
        InvoiceSummaryRow(
            label = stringResource(R.string.invoice_total),
            amount = OrderFormatters.formatPeso(invoice.total),
            bold = true
        )

        Divider(color = CardBorder)

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(
                    R.string.invoice_payment_method_line,
                    OrderFormatters.formatPaymentMethod(invoice.paymentMethod)
                ),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = stringResource(
                    R.string.invoice_time_paid,
                    if (invoice.paymentStatus?.trim()?.uppercase(Locale.ROOT) == "PAID") {
                        OrderFormatters.formatDateTime(invoice.paidAt)
                    } else {
                        stringResource(R.string.invoice_not_paid)
                    }
                ),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = stringResource(
                    R.string.invoice_payment_status_line,
                    OrderFormatters.formatPaymentStatus(invoice.paymentStatus)
                ),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun InvoiceSummaryRow(
    label: String,
    amount: String,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = amount,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun StaffLockNote(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = StatusClaimedBg
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun StaffSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (actionLabel != null && onAction != null) {
            Surface(
                onClick = onAction,
                shape = RoundedCornerShape(999.dp),
                color = StatusReadyBg
            ) {
                Text(
                    text = actionLabel,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF047857)
                )
            }
        }
    }
}
