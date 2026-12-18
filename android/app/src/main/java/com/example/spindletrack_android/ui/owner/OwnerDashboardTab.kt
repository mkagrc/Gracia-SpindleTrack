package com.example.spindletrack_android.ui.owner

import android.graphics.Paint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.api.StaffOrderSummaryDto
import com.example.spindletrack_android.data.orders.OrderFormatters
import com.example.spindletrack_android.data.orders.OrderStatusChangeTracker
import com.example.spindletrack_android.data.orders.OrderStatusRealtimeListener
import com.example.spindletrack_android.data.owner.OwnerChartPoint
import com.example.spindletrack_android.data.owner.OwnerDashboardCounts
import com.example.spindletrack_android.data.owner.OwnerDashboardRules
import com.example.spindletrack_android.data.owner.OwnerIncomeSummary
import com.example.spindletrack_android.data.owner.OwnerOnboardingStep
import com.example.spindletrack_android.data.owner.OwnerOnboardingStepState
import com.example.spindletrack_android.ui.components.SpindleTrackCard
import com.example.spindletrack_android.ui.components.StatusPill
import com.example.spindletrack_android.ui.orders.PaymentPill
import com.example.spindletrack_android.ui.orders.StagePill
import com.example.spindletrack_android.ui.staff.StaffStatCard
import com.example.spindletrack_android.ui.theme.BrandAccent
import com.example.spindletrack_android.ui.theme.BrandBlue
import com.example.spindletrack_android.ui.theme.BrandBlueLight
import com.example.spindletrack_android.ui.theme.BrandNavy
import com.example.spindletrack_android.ui.theme.BrandNavyDark
import com.example.spindletrack_android.ui.theme.CardBorder
import com.example.spindletrack_android.ui.theme.ErrorContainerLight
import com.example.spindletrack_android.ui.theme.ErrorOnContainerLight
import com.example.spindletrack_android.ui.theme.SlateMuted
import com.example.spindletrack_android.ui.theme.StatusPendingBg
import com.example.spindletrack_android.ui.theme.StatusReadyBg
import com.google.firebase.database.FirebaseDatabase
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max

private val AmberBg = Color(0xFFFFFBEB)
private val AmberBorder = Color(0xFFFDE68A)
private val AmberText = Color(0xFF92400E)
private val EmeraldText = Color(0xFF047857)
private val EmeraldBg = Color(0xFFD1FAE5)
private val ChartGrid = Color(0x24FFFFFF)
private val ChartLabel = Color(0xFFBAE6FD)
private val ChartLine = Color(0xFF67E8F9)
private val ChartDotBorder = Color(0xFF22B8CF)

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun OwnerDashboardTab(
    viewModel: OwnerDashboardViewModel,
    firebaseDatabase: FirebaseDatabase,
    onOrderClick: (orderId: String) -> Unit,
    onOpenOrders: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenServices: () -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val counts = OwnerDashboardRules.counts(state.sources)
    val recentOrders = OwnerDashboardRules.recentOrders(state.orders)

    val liveStages = remember { mutableStateMapOf<String, String>() }
    val coroutineScope = rememberCoroutineScope()
    val tracker = remember(viewModel) {
        OrderStatusChangeTracker(
            scope = coroutineScope,
            onStageChange = { orderId, stage -> liveStages[orderId] = stage },
            onPaymentRefresh = { viewModel.refreshAfterRealtime() }
        )
    }
    val realtimeListener = remember(firebaseDatabase, tracker) {
        OrderStatusRealtimeListener(
            firebaseDatabase = firebaseDatabase,
            tracker = tracker,
            onPermissionError = {}
        )
    }
    val recentOrderIds = remember(recentOrders) { recentOrders.map { it.id } }
    LaunchedEffect(recentOrderIds) {
        if (recentOrderIds.isEmpty()) {
            realtimeListener.dispose()
        } else {
            realtimeListener.subscribe(recentOrderIds)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            realtimeListener.dispose()
            tracker.dispose()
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
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                OwnerDashboardHeader(status = state.shopStatus)
            }

            if (state.registration == null) {
                when {
                    state.isLoading -> item(key = "loading") {
                        OwnerDashboardLoading()
                    }

                    state.registrationError != null -> item(key = "registration_error") {
                        OwnerErrorCard(
                            title = state.registrationError.orEmpty(),
                            message = null,
                            onRetry = viewModel::retryRegistration
                        )
                    }
                    else -> item(key = "no_registration") {
                        SpindleTrackCard(contentPadding = 24.dp) {
                            Text(
                                text = stringResource(R.string.owner_no_registration_title),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = stringResource(R.string.owner_no_registration_body),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                if (!state.shopIsActive) {
                    item(key = "status_banner") {
                        OwnerShopStatusBanner(
                            status = state.shopStatus,
                            rejectionReason = state.registration?.rejectionReason
                        )
                    }
                }

                if (!state.reportError.isNullOrBlank()) {
                    item(key = "metrics_error") {
                        OwnerInlineError(
                            message = state.reportError.orEmpty(),
                            actionLabel = stringResource(R.string.retry_button),
                            onAction = viewModel::retryReport
                        )
                    }
                }

                if (state.shopIsActive && !state.isLoading && counts.services == 0) {
                    item(key = "not_visible") {
                        OwnerNotVisibleBanner(onAddService = onOpenServices)
                    }
                }

                item(key = "hero") {
                    OwnerIncomeHero(
                        reportLoaded = state.report != null,
                        summary = OwnerDashboardRules.incomeSummary(state.report),
                        points = OwnerDashboardRules.chartWindow(
                            OwnerDashboardRules.dailySeries(state.report?.daily)
                        )
                    )
                }

                item(key = "stats") {
                    OwnerStatsSection(
                        counts = counts,
                        hasFailures = !state.isLoading && state.sources.failedSources.isNotEmpty(),
                        onRetry = viewModel::retryStats,
                        onOpenOrders = onOpenOrders,
                        onOpenMore = onOpenMore,
                        onOpenServices = onOpenServices,
                        onOpenQueue = onOpenQueue
                    )
                }

                val onboarding = OwnerDashboardRules.onboarding(
                    latitude = state.registration?.latitude,
                    longitude = state.registration?.longitude,
                    hasOpenHours = OwnerDashboardRules.hasOpenHours(state.profile?.openHours),
                    servicesCount = counts.services,
                    profileImageUrl = state.profile?.profileImageUrl,
                    staffCount = counts.staff
                )
                if (onboarding.isVisible(state.shopStatus) && !state.isLoading) {
                    item(key = "onboarding") {
                        OwnerOnboardingCard(
                            state = onboarding,
                            profileError = state.profileError,
                            onRetryProfile = viewModel::retryProfile,
                            onOpenMore = onOpenMore,
                            onOpenServices = onOpenServices,
                            onOpenProfile = onOpenProfile
                        )
                    }
                }

                item(key = "recent_orders") {
                    OwnerRecentOrdersCard(
                        orders = state.orders,
                        recentOrders = recentOrders,
                        liveStages = liveStages,
                        isLoading = state.isLoading,
                        onRetry = viewModel::retryOrders,
                        onRefresh = viewModel::refresh,
                        onViewAll = onOpenOrders,
                        onOrderClick = onOrderClick
                    )
                }

                if (state.shopIsActive) {
                    item(key = "presence") {
                        OwnerStaffPresenceCard(
                            presence = state.presence,
                            isLoading = state.presenceLoading,
                            errorMessage = state.presenceError,
                            onRetry = viewModel::retryPresence
                        )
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
private fun OwnerDashboardHeader(status: String?) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.owner_dashboard_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = stringResource(R.string.owner_dashboard_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (status != null) {
            Spacer(modifier = Modifier.width(12.dp))
            OwnerStatusPill(status = status)
        }
    }
}

@Composable
private fun OwnerStatusPill(status: String) {
    val text = when (status) {
        "ACTIVE" -> stringResource(R.string.owner_status_active)
        "PENDING" -> stringResource(R.string.owner_status_pending)
        "REJECTED" -> stringResource(R.string.owner_status_rejected)
        "DEACTIVATED" -> stringResource(R.string.owner_status_deactivated)
        else -> stringResource(R.string.owner_status_unknown)
    }
    when (status) {
        "ACTIVE" -> StatusPill(text, StatusReadyBg, EmeraldText)
        "PENDING" -> StatusPill(text, StatusPendingBg, AmberText)
        "REJECTED", "DEACTIVATED" -> StatusPill(text, ErrorContainerLight, ErrorOnContainerLight)
        else -> StatusPill(
            text,
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun OwnerDashboardLoading() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Text(
            text = stringResource(R.string.owner_loading_dashboard),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun OwnerErrorCard(title: String, message: String?, onRetry: () -> Unit) {
    SpindleTrackCard {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
        if (!message.isNullOrBlank()) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedButton(
            onClick = onRetry,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(24.dp)
        ) {
            Text(stringResource(R.string.retry_button))
        }
    }
}

@Composable
private fun OwnerInlineError(
    message: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = AmberBg,
        border = BorderStroke(1.dp, AmberBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = AmberText
            )
            TextButton(onClick = onAction, modifier = Modifier.height(48.dp)) {
                Text(actionLabel, color = AmberText, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun OwnerShopStatusBanner(status: String?, rejectionReason: String?) {
    val title: String
    val body: String
    val background: Color
    val border: Color
    val content: Color
    when (status) {
        "PENDING" -> {
            title = stringResource(R.string.owner_status_pending_title)
            body = stringResource(R.string.owner_status_pending_body)
            background = AmberBg
            border = AmberBorder
            content = AmberText
        }
        "REJECTED" -> {
            title = stringResource(R.string.owner_status_rejected_title)
            body = rejectionReason?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.owner_status_rejected_fallback)
            background = ErrorContainerLight
            border = ErrorOnContainerLight.copy(alpha = 0.3f)
            content = ErrorOnContainerLight
        }
        "DEACTIVATED" -> {
            title = stringResource(R.string.owner_status_deactivated_title)
            body = stringResource(R.string.owner_status_deactivated_body)
            background = ErrorContainerLight
            border = ErrorOnContainerLight.copy(alpha = 0.3f)
            content = ErrorOnContainerLight
        }
        "ACTIVE" -> {
            title = stringResource(R.string.owner_status_active_title)
            body = stringResource(R.string.owner_status_active_body)
            background = StatusReadyBg
            border = EmeraldText.copy(alpha = 0.25f)
            content = EmeraldText
        }
        else -> {
            title = stringResource(R.string.owner_status_fallback_title)
            body = stringResource(R.string.owner_status_fallback_body)
            background = MaterialTheme.colorScheme.surfaceVariant
            border = MaterialTheme.colorScheme.outline
            content = MaterialTheme.colorScheme.onSurfaceVariant
        }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = background,
        border = BorderStroke(1.dp, border)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = content
            )
        }
    }
}

@Composable
private fun OwnerNotVisibleBanner(onAddService: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = AmberBg,
        border = BorderStroke(1.dp, AmberBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.owner_not_visible_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = AmberText
            )
            Text(
                text = stringResource(R.string.owner_not_visible_body),
                style = MaterialTheme.typography.bodySmall,
                color = AmberText
            )
            OutlinedButton(
                onClick = onAddService,
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(stringResource(R.string.owner_add_service_cta))
            }
        }
    }
}

@Composable
private fun OwnerIncomeHero(
    reportLoaded: Boolean,
    summary: OwnerIncomeSummary,
    points: List<OwnerChartPoint>
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = BrandNavy
    ) {
        Box(
            modifier = Modifier.background(
                Brush.linearGradient(listOf(BrandNavy, BrandNavyDark))
            )
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.owner_income_today).uppercase(Locale.ROOT),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = ChartLabel
                )
                Text(
                    text = if (reportLoaded) {
                        OrderFormatters.formatPeso(summary.todayIncome)
                    } else {
                        "—"
                    },
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = if (reportLoaded) {
                        "${OwnerDashboardRules.orderCountText(summary.todayOrderCount)} created today · " +
                            OwnerDashboardRules.paidOrderCountText(summary.todayPaidOrderCount)
                    } else {
                        stringResource(R.string.owner_income_loading)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = ChartLabel
                )

                if (!reportLoaded) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .height(176.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.10f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.owner_chart_loading),
                            style = MaterialTheme.typography.bodySmall,
                            color = ChartLabel.copy(alpha = 0.7f)
                        )
                    }
                } else {
                    val deltaText = OwnerDashboardRules.deltaLabelText(summary.incomeDeltaPercent)
                    if (deltaText != null) {
                        val positive = (summary.incomeDeltaPercent ?: 0.0) >= 0
                        Surface(
                            modifier = Modifier.padding(top = 6.dp),
                            shape = RoundedCornerShape(999.dp),
                            color = if (positive) Color(0x2610B981) else Color(0x26F43F5E)
                        ) {
                            Text(
                                text = deltaText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (positive) Color(0xFFA7F3D0) else Color(0xFFFECDD3)
                            )
                        }
                    }
                    OwnerIncomeChart(
                        points = points,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .height(176.dp)
                    )
                    if (!OwnerDashboardRules.hasPaidIncome(points)) {
                        Text(
                            text = stringResource(R.string.owner_no_paid_income),
                            style = MaterialTheme.typography.bodySmall,
                            color = ChartLabel
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = stringResource(R.string.owner_this_month).uppercase(Locale.ROOT),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.1.sp,
                                color = ChartLabel
                            )
                            Text(
                                text = OrderFormatters.formatPeso(summary.thisMonthIncome),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = OwnerDashboardRules.paidOrderCountText(summary.thisMonthPaidOrderCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = ChartLabel
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.owner_income_source_note),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = ChartLabel.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

@Composable
private fun OwnerIncomeChart(
    points: List<OwnerChartPoint>,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return
    val dateFormatter = remember { DateTimeFormatter.ofPattern("MMM d", Locale.US) }
    val amountFormat = remember {
        DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US))
    }
    val maxIncome = points.maxOf { it.income }
    val yMax = if (maxIncome <= 0.0) 100.0 else max(maxIncome * 1.15, 1.0)
    val labelSizePx = with(androidx.compose.ui.platform.LocalDensity.current) { 10.sp.toPx() }

    Canvas(modifier = modifier) {
        val leftPad = 50.dp.toPx()
        val bottomPad = 20.dp.toPx()
        val topPad = 8.dp.toPx()
        val rightPad = 6.dp.toPx()
        val plotWidth = size.width - leftPad - rightPad
        val plotHeight = size.height - topPad - bottomPad
        if (plotWidth <= 0f || plotHeight <= 0f) return@Canvas

        val labelPaint = Paint().apply {
            isAntiAlias = true
            color = ChartLabel.toArgb()
            textSize = labelSizePx
            textAlign = Paint.Align.RIGHT
        }
        val gridEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 6.dp.toPx()))

        repeat(3) { index ->
            val fraction = index / 2f
            val y = topPad + plotHeight * fraction
            drawLine(
                color = ChartGrid,
                start = Offset(leftPad, y),
                end = Offset(size.width - rightPad, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = gridEffect
            )
            val tickValue = yMax * (1f - fraction)
            drawContext.canvas.nativeCanvas.drawText(
                "₱${amountFormat.format(tickValue)}",
                leftPad - 6.dp.toPx(),
                y + labelSizePx * 0.35f,
                labelPaint
            )
        }

        val stepX = if (points.size > 1) plotWidth / (points.size - 1) else 0f
        val coordinates = points.mapIndexed { index, point ->
            val x = leftPad + stepX * index
            val y = topPad + plotHeight * (1f - (point.income / yMax).toFloat())
            Offset(x, y)
        }

        val linePath = Path().apply {
            coordinates.forEachIndexed { index, offset ->
                if (index == 0) moveTo(offset.x, offset.y) else lineTo(offset.x, offset.y)
            }
        }
        val areaPath = Path().apply {
            addPath(linePath)
            lineTo(coordinates.last().x, topPad + plotHeight)
            lineTo(coordinates.first().x, topPad + plotHeight)
            close()
        }
        drawPath(
            path = areaPath,
            brush = Brush.verticalGradient(
                colors = listOf(ChartLine.copy(alpha = 0.55f), ChartLine.copy(alpha = 0.02f)),
                startY = topPad,
                endY = topPad + plotHeight
            )
        )
        drawPath(
            path = linePath,
            color = ChartLine,
            style = Stroke(
                width = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        val last = coordinates.last()
        drawCircle(color = Color.White, radius = 4.dp.toPx(), center = last)
        drawCircle(
            color = ChartDotBorder,
            radius = 4.dp.toPx(),
            center = last,
            style = Stroke(width = 2.dp.toPx())
        )

        val datePaint = Paint().apply {
            isAntiAlias = true
            color = ChartLabel.toArgb()
            textSize = labelSizePx
            textAlign = Paint.Align.CENTER
        }
        points.forEachIndexed { index, point ->
            drawContext.canvas.nativeCanvas.drawText(
                point.date.format(dateFormatter),
                coordinates[index].x,
                size.height - 4.dp.toPx(),
                datePaint
            )
        }
    }
}

@Composable
private fun OwnerStatsSection(
    counts: OwnerDashboardCounts,
    hasFailures: Boolean,
    onRetry: () -> Unit,
    onOpenOrders: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenServices: () -> Unit,
    onOpenQueue: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (hasFailures) {
            OwnerInlineError(
                message = stringResource(R.string.owner_stats_error),
                actionLabel = stringResource(R.string.retry_button),
                onAction = onRetry
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.owner_stat_orders),
                value = counts.orders.toString(),
                caption = stringResource(R.string.owner_stat_orders_caption),
                onClick = onOpenOrders
            )
            StatTile(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.owner_stat_services),
                value = (counts.services + counts.addOns).toString(),
                caption = stringResource(
                    R.string.owner_stat_services_caption,
                    counts.services,
                    counts.addOns
                ),
                onClick = onOpenServices
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.owner_stat_staff),
                value = counts.staff.toString(),
                caption = stringResource(R.string.owner_stat_staff_caption),
                onClick = onOpenMore
            )
            StatTile(
                modifier = Modifier.weight(1f),
                label = stringResource(R.string.owner_stat_pickup),
                value = counts.pickup.toString(),
                caption = stringResource(R.string.owner_stat_pickup_caption),
                onClick = onOpenQueue
            )
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    caption: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    StaffStatCard(
        label = label,
        value = value,
        caption = caption,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    )
}

@Composable
private fun OwnerOnboardingCard(
    state: com.example.spindletrack_android.data.owner.OwnerOnboardingState,
    profileError: String?,
    onRetryProfile: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenServices: () -> Unit,
    onOpenProfile: () -> Unit
) {
    SpindleTrackCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.owner_getting_started),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = if (state.allSet) {
                    stringResource(R.string.owner_onboarding_all_set)
                } else {
                    stringResource(
                        R.string.owner_onboarding_required_progress,
                        state.requiredDone,
                        state.requiredTotal
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = if (state.allSet) EmeraldText else SlateMuted
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            val fraction = if (state.requiredTotal == 0) 0f
            else state.requiredDone.toFloat() / state.requiredTotal
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(BrandAccent)
            )
        }

        if (!profileError.isNullOrBlank()) {
            OwnerInlineError(
                message = stringResource(R.string.owner_profile_error),
                actionLabel = stringResource(R.string.retry_button),
                onAction = onRetryProfile
            )
        }

        state.steps.forEachIndexed { index, step ->
            if (index > 0) {
                Divider(color = CardBorder)
            }
            OnboardingStepRow(
                step = step,
                onAction = when (step.step) {
                    OwnerOnboardingStep.ACTIVE_SERVICE -> onOpenServices
                    OwnerOnboardingStep.LOCATION_PIN,
                    OwnerOnboardingStep.OPEN_HOURS,
                    OwnerOnboardingStep.SHOP_IMAGE -> onOpenProfile
                    OwnerOnboardingStep.STAFF -> onOpenMore
                }
            )
        }
    }
}

@Composable
private fun OnboardingStepRow(
    step: OwnerOnboardingStepState,
    onAction: () -> Unit
) {
    val label: String
    val detail: String
    val action: String
    when (step.step) {
        OwnerOnboardingStep.LOCATION_PIN -> {
            label = stringResource(R.string.owner_step_location)
            detail = stringResource(
                if (step.done) R.string.owner_step_location_done else R.string.owner_step_location_todo
            )
            action = stringResource(R.string.owner_step_location_action)
        }
        OwnerOnboardingStep.OPEN_HOURS -> {
            label = stringResource(R.string.owner_step_hours)
            detail = stringResource(R.string.owner_step_hours_detail)
            action = stringResource(R.string.owner_step_hours_action)
        }
        OwnerOnboardingStep.ACTIVE_SERVICE -> {
            label = stringResource(R.string.owner_step_service)
            detail = stringResource(R.string.owner_step_service_detail)
            action = stringResource(R.string.owner_step_service_action)
        }
        OwnerOnboardingStep.SHOP_IMAGE -> {
            label = stringResource(R.string.owner_step_image)
            detail = stringResource(R.string.owner_step_image_detail)
            action = stringResource(R.string.owner_step_image_action)
        }
        OwnerOnboardingStep.STAFF -> {
            label = stringResource(R.string.owner_step_staff)
            detail = stringResource(R.string.owner_step_staff_detail)
            action = stringResource(R.string.owner_step_staff_action)
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(24.dp),
            shape = CircleShape,
            color = if (step.done) EmeraldBg else MaterialTheme.colorScheme.surfaceVariant
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (step.done) Icons.Filled.Check else Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = if (step.done) EmeraldText else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (step.done) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                if (step.optional) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.owner_optional),
                        style = MaterialTheme.typography.labelSmall,
                        color = SlateMuted
                    )
                }
            }
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!step.done) {
            OutlinedButton(
                onClick = onAction,
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(24.dp)
            ) {
                Text(action, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun OwnerRecentOrdersCard(
    orders: com.example.spindletrack_android.data.api.StaffOrdersPageResponse?,
    recentOrders: List<StaffOrderSummaryDto>,
    liveStages: Map<String, String>,
    isLoading: Boolean,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onViewAll: () -> Unit,
    onOrderClick: (String) -> Unit
) {
    SpindleTrackCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.owner_recent_orders),
                style = MaterialTheme.typography.titleLarge
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onRefresh,
                    enabled = !isLoading,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.staff_refresh),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onViewAll, modifier = Modifier.height(48.dp)) {
                    Text(stringResource(R.string.owner_view_all))
                }
            }
        }

        when {
            isLoading -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = stringResource(R.string.staff_loading_orders),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            orders == null -> {
                OwnerInlineError(
                    message = stringResource(R.string.owner_recent_orders_error),
                    actionLabel = stringResource(R.string.retry_button),
                    onAction = onRetry
                )
            }

            recentOrders.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.owner_no_orders_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.owner_no_orders_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            else -> {
                recentOrders.forEachIndexed { index, order ->
                    if (index > 0) {
                        Divider(color = CardBorder)
                    }
                    RecentOrderRow(
                        order = order,
                        stage = liveStages[order.id] ?: order.stage,
                        onClick = { onOrderClick(order.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentOrderRow(
    order: StaffOrderSummaryDto,
    stage: String?,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "${order.orderCode.ifBlank { stringResource(R.string.order_fallback_code) }} · " +
                        order.customerName.takeIf { it.isNotBlank() }
                        .orEmpty()
                        .ifBlank { stringResource(R.string.owner_customer_fallback) },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = buildString {
                        append(
                            order.serviceName?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.owner_service_fallback)
                        )
                        if (!order.createdAt.isNullOrBlank()) {
                            append(" · ")
                            append(OrderFormatters.formatDateTime(order.createdAt))
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = OrderFormatters.formatPeso(order.totalPrice),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StagePill(stage = stage)
            PaymentPill(paymentStatus = order.paymentStatus)
            Spacer(modifier = Modifier.weight(1f))
            val quantity = OrderFormatters.formatQuantity(
                quantity = order.effectiveQuantity,
                unit = order.effectiveUnit,
                billingType = order.billingType
            )
            if (quantity != "N/A") {
                Text(
                    text = quantity,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun OwnerStaffPresenceCard(
    presence: List<OwnerStaffPresenceRow>?,
    isLoading: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit
) {
    SpindleTrackCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.owner_staff_title),
                style = MaterialTheme.typography.titleLarge
            )
            TextButton(
                onClick = onRetry,
                enabled = !isLoading,
                modifier = Modifier.height(48.dp)
            ) {
                Text(stringResource(R.string.staff_refresh))
            }
        }

        when {
            isLoading || (presence == null && errorMessage.isNullOrBlank()) -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = stringResource(R.string.owner_staff_loading),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            !errorMessage.isNullOrBlank() -> {
                OwnerInlineError(
                    message = errorMessage,
                    actionLabel = stringResource(R.string.retry_button),
                    onAction = onRetry
                )
            }

            presence.isNullOrEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.owner_staff_empty_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.owner_staff_empty_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            else -> {
                presence.forEachIndexed { index, person ->
                    if (index > 0) {
                        Divider(color = CardBorder)
                    }
                    StaffPresenceRow(person)
                }
            }
        }
    }
}

@Composable
private fun StaffPresenceRow(person: OwnerStaffPresenceRow) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(32.dp),
            shape = CircleShape,
            color = BrandBlueLight
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = person.initials,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = BrandBlue
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = person.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.owner_last_seen, person.lastSeenLabel),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val online = person.online
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (online) StatusReadyBg else MaterialTheme.colorScheme.surfaceVariant
        ) {
            Text(
                text = stringResource(if (online) R.string.owner_online else R.string.owner_offline),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (online) EmeraldText else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
