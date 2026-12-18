package com.example.spindletrack_android.data.staff

import com.example.spindletrack_android.data.api.ReadyOrdersResponse
import com.example.spindletrack_android.data.api.ClaimedOrderDto
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import java.util.Locale

data class StaffQueueStats(
    val awaitingPickup: Int = 0,
    val overdueCount: Int = 0,
    val queueValue: Double = 0.0,
    val claimedCount: Int = 0,
    val claimedValue: Double = 0.0,
    val paidClaimedCount: Int = 0
)

enum class StaffCatalogSection { SERVICES, ADD_ONS }

data class StaffCatalogEntry(
    val id: String,
    val name: String,
    val category: String,
    val notes: String?,
    val price: Double?,
    val unit: String?
)

object StaffQueueCatalogRules {
    const val OTHER_CATEGORY = "Other"

    fun queueStats(readyOrders: ReadyOrdersResponse?): StaffQueueStats {
        val unclaimed = readyOrders?.unclaimed.orEmpty()
        val claimed = readyOrders?.claimed.orEmpty()
        return StaffQueueStats(
            awaitingPickup = unclaimed.size,
            overdueCount = unclaimed.count { it.overdue },
            queueValue = unclaimed.sumOf { it.totalPrice ?: 0.0 },
            claimedCount = claimed.size,
            claimedValue = claimed.sumOf { it.totalPrice ?: 0.0 },
            paidClaimedCount = claimed.count { isPaid(it) }
        )
    }

    fun catalogEntries(
        section: StaffCatalogSection,
        services: List<ShopServiceDto>,
        addOns: List<ShopAddOnDto>
    ): List<StaffCatalogEntry> = when (section) {
        StaffCatalogSection.SERVICES -> services
            .filter { it.active }
            .map { service ->
                StaffCatalogEntry(
                    id = service.id,
                    name = service.name,
                    category = categoryOf(service.category),
                    notes = service.notes?.takeIf { it.isNotBlank() },
                    price = service.pricePerUnit,
                    unit = service.unit?.takeIf { it.isNotBlank() }
                )
            }

        StaffCatalogSection.ADD_ONS -> addOns
            .filter { it.active }
            .map { addOn ->
                StaffCatalogEntry(
                    id = addOn.id,
                    name = addOn.itemName,
                    category = categoryOf(addOn.category),
                    notes = addOn.notes?.takeIf { it.isNotBlank() },
                    price = addOn.addOnPrice,
                    unit = addOn.unit.takeIf { it.isNotBlank() }
                )
            }
    }

    fun categories(entries: List<StaffCatalogEntry>): List<String> =
        entries.map { it.category }.distinct()

    fun visibleEntries(
        entries: List<StaffCatalogEntry>,
        search: String,
        category: String
    ): List<StaffCatalogEntry> {
        val needle = search.trim().lowercase(Locale.ROOT)
        return entries.filter { entry ->
            val matchesSearch = needle.isEmpty() ||
                entry.name.lowercase(Locale.ROOT).contains(needle) ||
                entry.category.lowercase(Locale.ROOT).contains(needle)
            matchesSearch && (category.isBlank() || entry.category == category)
        }
    }

    private fun categoryOf(raw: String?): String =
        raw?.takeIf { it.isNotBlank() } ?: OTHER_CATEGORY

    private fun isPaid(order: ClaimedOrderDto): Boolean =
        order.paymentStatus?.trim()?.uppercase(Locale.ROOT) == "PAID"
}
