package com.example.spindletrack_android.ui.owner

import android.graphics.Paint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.spindletrack_android.R
import com.example.spindletrack_android.data.owner.OwnerReportDailyPoint
import com.example.spindletrack_android.data.owner.OwnerReportMonthlyPoint
import com.example.spindletrack_android.data.owner.OwnerReportsRules
import com.example.spindletrack_android.ui.theme.CardBorder
import com.example.spindletrack_android.ui.theme.SlateMuted
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

internal val ReportLineColor = Color(0xFF0891B2)
internal val ReportFillColor = Color(0xFF22B8CF)
internal val ReportGridColor = Color(0xFFDCE7F2)
internal val ReportAxisColor = Color(0xFF6B7C93)
internal val ReportNavyColor = Color(0xFF0A1F3C)

private const val DAILY_LEFT_PAD_DP = 58f
private const val DAILY_RIGHT_PAD_DP = 16f

private fun chartYMax(maxIncome: Double): Double =
    if (maxIncome <= 0.0) 100.0 else maxOf(maxIncome * 1.15, 1.0)

@Composable
internal fun ReportDailyChart(
    points: List<OwnerReportDailyPoint>,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return
    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("MMM d", Locale.US) }
    val maxIncome = points.maxOf { it.income }
    val yMax = chartYMax(maxIncome)
    val labelSizePx = with(LocalDensity.current) { 10.sp.toPx() }
    val isDark = isSystemInDarkTheme()
    val gridColor = if (isDark) ReportGridColor.copy(alpha = 0.24f) else ReportGridColor
    val axisColor = if (isDark) Color(0xFFA8B8CB) else ReportAxisColor

    Box(modifier = modifier.fillMaxWidth().height(240.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        val leftPad = DAILY_LEFT_PAD_DP.dp.toPx()
                        val rightPad = DAILY_RIGHT_PAD_DP.dp.toPx()
                        val plotWidth = size.width - leftPad - rightPad
                        if (plotWidth <= 0f) return@detectTapGestures
                        val index = if (points.size > 1) {
                            val stepX = plotWidth / (points.size - 1)
                            ((offset.x - leftPad) / stepX).roundToInt()
                        } else {
                            0
                        }.coerceIn(0, points.lastIndex)
                        selectedIndex = if (selectedIndex == index) null else index
                    }
                }
        ) {
            val leftPad = DAILY_LEFT_PAD_DP.dp.toPx()
            val rightPad = DAILY_RIGHT_PAD_DP.dp.toPx()
            val topPad = 10.dp.toPx()
            val bottomPad = 24.dp.toPx()
            val plotWidth = size.width - leftPad - rightPad
            val plotHeight = size.height - topPad - bottomPad
            if (plotWidth <= 0f || plotHeight <= 0f) return@Canvas

            val labelPaint = Paint().apply {
                isAntiAlias = true
                color = axisColor.toArgb()
                textSize = labelSizePx
                textAlign = Paint.Align.RIGHT
            }
            val gridEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx()))

            repeat(3) { index ->
                val fraction = index / 2f
                val y = topPad + plotHeight * fraction
                drawLine(
                    color = gridColor,
                    start = Offset(leftPad, y),
                    end = Offset(size.width - rightPad, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = gridEffect
                )
                val tickValue = yMax * (1f - fraction)
                drawContext.canvas.nativeCanvas.drawText(
                    OwnerReportsRules.chartTickLabel(tickValue),
                    leftPad - 8.dp.toPx(),
                    y + labelSizePx * 0.35f,
                    labelPaint
                )
            }

            val coordinates = points.mapIndexed { index, point ->
                val x = if (points.size > 1) {
                    leftPad + (plotWidth / (points.size - 1)) * index
                } else {
                    leftPad + plotWidth / 2f
                }
                val ratio = (point.income / yMax).toFloat().coerceIn(0f, 1f)
                val y = topPad + plotHeight * (1f - ratio)
                Offset(x, y)
            }

            if (coordinates.size > 1) {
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
                        colors = listOf(
                            ReportFillColor.copy(alpha = 0.45f),
                            ReportFillColor.copy(alpha = 0.03f)
                        ),
                        startY = topPad,
                        endY = topPad + plotHeight
                    )
                )
                drawPath(
                    path = linePath,
                    color = ReportLineColor,
                    style = Stroke(
                        width = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            val dotIndex = selectedIndex?.takeIf { it in coordinates.indices } ?: coordinates.lastIndex
            val dot = coordinates[dotIndex]
            drawCircle(color = Color.White, radius = 4.5.dp.toPx(), center = dot)
            drawCircle(
                color = ReportLineColor,
                radius = 4.5.dp.toPx(),
                center = dot,
                style = Stroke(width = 2.5.dp.toPx())
            )

            val labelCount = 6
            val step = maxOf(1, ceil(points.size / labelCount.toDouble()).toInt())
            val labelIndexes = buildList {
                var i = 0
                while (i < points.size) {
                    add(i)
                    i += step
                }
                if (lastOrNull() != points.lastIndex) add(points.lastIndex)
            }
            val xPaint = Paint().apply {
                isAntiAlias = true
                color = axisColor.toArgb()
                textSize = labelSizePx
                textAlign = Paint.Align.CENTER
            }
            labelIndexes.forEach { index ->
                val point = points[index]
                val label = OwnerReportsRules.parseDate(point.date)?.format(dateFormatter) ?: point.date
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    coordinates[index].x,
                    size.height - 5.dp.toPx(),
                    xPaint
                )
            }
        }
        selectedIndex?.let { index ->
            points.getOrNull(index)?.let { point ->
                ReportChartTooltip(
                    label = point.date,
                    income = point.income,
                    paidOrderCount = point.paidOrderCount,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = DAILY_LEFT_PAD_DP.dp, top = 4.dp)
                )
            }
        }
    }
}

@Composable
internal fun ReportMonthlyChart(
    points: List<OwnerReportMonthlyPoint>,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) return
    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
    val todayMonth = remember {
        val today = OwnerReportsRules.today()
        OwnerReportsRules.isoMonth(today.year, today.monthValue)
    }
    val maxIncome = points.maxOf { it.income }
    val yMax = chartYMax(maxIncome)
    val labelSizePx = with(LocalDensity.current) { 10.sp.toPx() }
    val isDark = isSystemInDarkTheme()
    val gridColor = if (isDark) ReportGridColor.copy(alpha = 0.24f) else ReportGridColor
    val axisColor = if (isDark) Color(0xFFA8B8CB) else ReportAxisColor
    val currentBarColor = if (isDark) Color(0xFF60A5FA) else ReportNavyColor

    Box(modifier = modifier.fillMaxWidth().height(240.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        val leftPad = DAILY_LEFT_PAD_DP.dp.toPx()
                        val rightPad = DAILY_RIGHT_PAD_DP.dp.toPx()
                        val plotWidth = size.width - leftPad - rightPad
                        if (plotWidth <= 0f) return@detectTapGestures
                        val slotWidth = plotWidth / points.size
                        val index = ((offset.x - leftPad) / slotWidth).toInt().coerceIn(0, points.lastIndex)
                        selectedIndex = if (selectedIndex == index) null else index
                    }
                }
        ) {
            val leftPad = DAILY_LEFT_PAD_DP.dp.toPx()
            val rightPad = DAILY_RIGHT_PAD_DP.dp.toPx()
            val topPad = 10.dp.toPx()
            val bottomPad = 24.dp.toPx()
            val plotWidth = size.width - leftPad - rightPad
            val plotHeight = size.height - topPad - bottomPad
            if (plotWidth <= 0f || plotHeight <= 0f) return@Canvas

            val labelPaint = Paint().apply {
                isAntiAlias = true
                color = axisColor.toArgb()
                textSize = labelSizePx
                textAlign = Paint.Align.RIGHT
            }
            val gridEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx()))

            repeat(3) { index ->
                val fraction = index / 2f
                val y = topPad + plotHeight * fraction
                drawLine(
                    color = gridColor,
                    start = Offset(leftPad, y),
                    end = Offset(size.width - rightPad, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = gridEffect
                )
                val tickValue = yMax * (1f - fraction)
                drawContext.canvas.nativeCanvas.drawText(
                    OwnerReportsRules.chartTickLabel(tickValue),
                    leftPad - 8.dp.toPx(),
                    y + labelSizePx * 0.35f,
                    labelPaint
                )
            }

            val slotWidth = plotWidth / points.size
            val barWidth = slotWidth * 0.55f
            val radius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            val zeroCorner = CornerRadius.Zero
            points.forEachIndexed { index, point ->
                if (point.income <= 0.0) return@forEachIndexed
                val ratio = (point.income / yMax).toFloat().coerceIn(0f, 1f)
                val barHeight = plotHeight * ratio
                val left = leftPad + slotWidth * index + (slotWidth - barWidth) / 2f
                val right = left + barWidth
                val bottom = topPad + plotHeight
                val top = bottom - barHeight
                val path = Path().apply {
                    addRoundRect(
                        RoundRect(
                            Rect(left, top, right, bottom),
                            radius,
                            radius,
                            zeroCorner,
                            zeroCorner
                        )
                    )
                }
                val color = if (point.month == todayMonth) currentBarColor else ReportFillColor
                drawPath(path = path, color = color)
            }

            val xIndexes = if (points.size <= 6) {
                points.indices.toList()
            } else {
                listOf(0, 2, 4, 6, 8, points.lastIndex)
                    .filter { it in points.indices }
                    .distinct()
            }
            val xPaint = Paint().apply {
                isAntiAlias = true
                color = axisColor.toArgb()
                textSize = labelSizePx
                textAlign = Paint.Align.CENTER
            }
            xIndexes.forEach { index ->
                val x = leftPad + slotWidth * (index + 0.5f)
                drawContext.canvas.nativeCanvas.drawText(
                    points[index].month,
                    x,
                    size.height - 5.dp.toPx(),
                    xPaint
                )
            }
        }
        selectedIndex?.let { index ->
            points.getOrNull(index)?.let { point ->
                ReportChartTooltip(
                    label = point.month,
                    income = point.income,
                    paidOrderCount = point.paidOrderCount,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = DAILY_LEFT_PAD_DP.dp, top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ReportChartTooltip(
    label: String,
    income: Double,
    paidOrderCount: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, CardBorder),
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(
                    R.string.owner_reports_tooltip_income,
                    OwnerReportsRules.money(income)
                ),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF047857)
            )
            Text(
                text = pluralStringResource(
                    R.plurals.owner_reports_paid_order_count,
                    paidOrderCount,
                    paidOrderCount
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun ReportEmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.BarChart,
            contentDescription = null,
            tint = SlateMuted,
            modifier = Modifier.size(32.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
