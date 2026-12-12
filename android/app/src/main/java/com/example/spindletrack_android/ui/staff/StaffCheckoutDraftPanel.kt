package com.example.spindletrack_android.ui.staff

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.api.CheckoutDraftDto
import com.example.spindletrack_android.data.orders.OrderFormatters
import com.example.spindletrack_android.data.staff.StaffCheckoutDraftView
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandNavy
import com.example.spindletrack_android.ui.theme.StatusPending
import com.example.spindletrack_android.ui.theme.StatusPendingBg
import com.example.spindletrack_android.ui.theme.StatusProgress
import com.example.spindletrack_android.ui.theme.StatusProgressBg
import com.example.spindletrack_android.ui.theme.StatusReady
import com.example.spindletrack_android.ui.theme.StatusReadyBg
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun StaffCheckoutDraftPanel(
    draft: CheckoutDraftDto,
    view: StaffCheckoutDraftView,
    busy: String?,
    errorMessage: String?,
    showCancelDialog: Boolean,
    onRefresh: () -> Unit,
    onCancelRequest: () -> Unit,
    onCancelDismiss: () -> Unit,
    onCancelConfirm: () -> Unit,
    onCreateOrder: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        errorMessage?.let { ErrorBanner(it) }
        SpindleTrackCard(contentPadding = 18.dp) {
            Text(
                text = stringResource(R.string.staff_checkout_confirmed).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = BrandBlue
            )
            Text(
                text = draft.serviceName ?: stringResource(R.string.staff_new_order),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            DraftStatusPill(view = view)
            Text(
                text = view.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Divider(color = MaterialTheme.colorScheme.outline)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = stringResource(R.string.staff_checkout_customer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = draft.customerName.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    draft.customerEmail?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.staff_checkout_payment),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.staff_checkout_payment_value),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.staff_checkout_total),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = OrderFormatters.formatPeso(draft.totalPrice ?: 0.0),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = BrandNavy
                )
            }
            formatDraftTime(draft.expiresAt)?.let { time ->
                Text(
                    text = stringResource(R.string.staff_checkout_pay_by, time),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when {
            view.paid -> Button(
                onClick = onCreateOrder,
                enabled = busy == null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                if (busy == "create") {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.staff_checkout_creating_order))
                } else {
                    Text(stringResource(R.string.staff_checkout_create_order))
                }
            }
            view.cancelled -> Unit
            else -> {
                Button(
                    onClick = onRefresh,
                    enabled = busy == null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    if (busy == "refresh") {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.staff_checkout_refresh))
                    } else {
                        Text(stringResource(R.string.staff_checkout_refresh))
                    }
                }
                OutlinedButton(
                    onClick = onCancelRequest,
                    enabled = view.canCancel && busy == null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Text(
                        stringResource(
                            if (busy == "cancel") R.string.staff_checkout_cancelling
                            else R.string.staff_checkout_cancel
                        )
                    )
                }
            }
        }

        if (view.showStartAnother || view.showCreateAnother) {
            OutlinedButton(
                onClick = onReset,
                enabled = busy == null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(
                    stringResource(
                        if (view.showStartAnother) R.string.staff_checkout_start_another
                        else R.string.staff_checkout_create_another
                    )
                )
            }
        }
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = onCancelDismiss,
            title = { Text(stringResource(R.string.staff_checkout_cancel_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.staff_checkout_cancel_message,
                        draft.customerName.orEmpty()
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = onCancelConfirm) {
                    Text(stringResource(R.string.staff_checkout_cancel_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelDismiss) {
                    Text(stringResource(R.string.staff_checkout_keep_waiting))
                }
            }
        )
    }
}

@Composable
private fun DraftStatusPill(view: StaffCheckoutDraftView) {
    val background: Color
    val foreground: Color
    when {
        view.paid -> {
            background = StatusReadyBg
            foreground = StatusReady
        }
        view.cancelled -> {
            background = MaterialTheme.colorScheme.surfaceVariant
            foreground = MaterialTheme.colorScheme.onSurfaceVariant
        }
        view.status == "PAYMENT_PENDING" -> {
            background = StatusProgressBg
            foreground = StatusProgress
        }
        else -> {
            background = StatusPendingBg
            foreground = StatusPending
        }
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = background,
        border = BorderStroke(1.dp, foreground.copy(alpha = 0.25f))
    ) {
        Text(
            text = view.label,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = foreground
        )
    }
}

private fun formatDraftTime(iso: String?): String? {
    val raw = iso?.takeIf { it.isNotBlank() } ?: return null
    return runCatching {
        DateTimeFormatter.ofPattern("h:mm a", Locale.US)
            .withZone(ZoneId.of("Asia/Manila"))
            .format(Instant.parse(raw))
    }.getOrNull()
}
