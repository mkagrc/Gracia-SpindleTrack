package com.example.spindletrack_android.data.shops

import com.example.spindletrack_android.data.api.PublicShopOpenHoursDto
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.util.Locale

data class ShopScheduleDay(
    val day: Int,
    val label: String,
    val shortLabel: String,
    val closed: Boolean,
    val open: String,
    val close: String
)

/** Mirrors frontend/src/shared/utils/openHours.js (0 = Monday ... 6 = Sunday). */
object ShopHours {

    val DAY_LABELS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    val DAY_SHORT = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    private val clockRegex = Regex("^([01]\\d|2[0-3]):([0-5]\\d)$")

    fun scheduleDayIndex(dateTime: LocalDateTime): Int =
        dateTime.dayOfWeek.value - DayOfWeek.MONDAY.value

    fun hasOpenHours(openHours: List<PublicShopOpenHoursDto>?): Boolean =
        !openHours.isNullOrEmpty()

    fun formatClock(value: String?): String {
        val match = clockRegex.matchEntire(value.orEmpty()) ?: return ""
        val hours = match.groupValues[1].toInt()
        val minutes = match.groupValues[2]
        val suffix = if (hours >= 12) "PM" else "AM"
        val hour12 = if (hours % 12 == 0) 12 else hours % 12
        return "$hour12:$minutes $suffix"
    }

    fun minutesOfDay(value: String?): Int? {
        val match = clockRegex.matchEntire(value.orEmpty()) ?: return null
        return match.groupValues[1].toInt() * 60 + match.groupValues[2].toInt()
    }

    fun normalizeSchedule(openHours: List<PublicShopOpenHoursDto>?): List<ShopScheduleDay> {
        val byDay = openHours.orEmpty().associateBy { it.day }
        return DAY_LABELS.mapIndexed { day, label ->
            val row = byDay[day]
            ShopScheduleDay(
                day = day,
                label = label,
                shortLabel = DAY_SHORT[day],
                closed = row?.closed == true,
                open = row?.open?.takeIf { it.isNotBlank() } ?: "08:00",
                close = row?.close?.takeIf { it.isNotBlank() } ?: "17:00"
            )
        }
    }

    fun weeklyHours(openHours: List<PublicShopOpenHoursDto>?): List<ShopScheduleDay>? =
        if (hasOpenHours(openHours)) normalizeSchedule(openHours) else null

    fun todayHours(openHours: List<PublicShopOpenHoursDto>?, now: LocalDateTime = LocalDateTime.now()): ShopScheduleDay? {
        if (!hasOpenHours(openHours)) return null
        return normalizeSchedule(openHours)[scheduleDayIndex(now)]
    }

    /** Open / closed right now; null when the shop has not published hours. */
    fun shopOpenNow(openHours: List<PublicShopOpenHoursDto>?, now: LocalDateTime = LocalDateTime.now()): Boolean? {
        val row = todayHours(openHours, now) ?: return null
        if (row.closed) return false
        val minutesNow = now.hour * 60 + now.minute
        val open = minutesOfDay(row.open) ?: return null
        val close = minutesOfDay(row.close) ?: return null
        return minutesNow in open until close
    }

    fun todayLabel(openHours: List<PublicShopOpenHoursDto>?, now: LocalDateTime = LocalDateTime.now()): String {
        val row = todayHours(openHours, now) ?: return "Hours not set"
        if (row.closed) return "Closed today"
        return "${formatClock(row.open)} – ${formatClock(row.close)}"
    }

    fun formatScheduleRow(row: ShopScheduleDay): String =
        if (row.closed) "Closed" else "${formatClock(row.open)} – ${formatClock(row.close)}"

    fun formatReviewDate(startIso: String?): String {
        if (startIso.isNullOrBlank()) return ""
        return runCatching {
            java.time.Instant.parse(startIso)
                .atZone(java.time.ZoneId.of("Asia/Manila"))
                .format(java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US))
        }.getOrDefault("")
    }
}
