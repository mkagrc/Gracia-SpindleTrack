package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.ClaimedOrderDto
import com.example.spindletrack_android.data.api.ReadyOrderDto
import com.example.spindletrack_android.data.api.ReadyOrdersResponse
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.staff.StaffCatalogSection
import com.example.spindletrack_android.data.staff.StaffQueueCatalogRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StaffQueueCatalogRulesTest {

    private fun ready(
        id: String,
        total: Double?,
        overdue: Boolean = false,
        paymentStatus: String? = "UNPAID"
    ) = ReadyOrderDto(
        id = id,
        orderCode = "R-$id",
        customerName = "Customer $id",
        totalPrice = total,
        overdue = overdue,
        paymentStatus = paymentStatus,
        readyAt = "2026-12-01T02:00:00Z"
    )

    private fun claimed(
        id: String,
        total: Double?,
        paymentStatus: String?
    ) = ClaimedOrderDto(
        id = id,
        orderCode = "C-$id",
        customerName = "Customer $id",
        totalPrice = total,
        paymentStatus = paymentStatus,
        claimedAt = "2026-12-02T02:00:00Z"
    )

    @Test
    fun `queue stats match website summary`() {
        val stats = StaffQueueCatalogRules.queueStats(
            ReadyOrdersResponse(
                unclaimed = listOf(
                    ready("1", 120.5, overdue = true),
                    ready("2", 300.0),
                    ready("3", null, overdue = true)
                ),
                claimed = listOf(
                    claimed("4", 80.0, "PAID"),
                    claimed("5", 25.0, "UNPAID"),
                    claimed("6", null, "PENDING")
                )
            )
        )

        assertEquals(3, stats.awaitingPickup)
        assertEquals(2, stats.overdueCount)
        assertEquals(420.5, stats.queueValue, 0.0001)
        assertEquals(3, stats.claimedCount)
        assertEquals(105.0, stats.claimedValue, 0.0001)
        assertEquals(1, stats.paidClaimedCount)
    }

    @Test
    fun `queue stats are zero without data`() {
        val stats = StaffQueueCatalogRules.queueStats(null)
        assertEquals(0, stats.awaitingPickup)
        assertEquals(0, stats.overdueCount)
        assertEquals(0.0, stats.queueValue, 0.0001)
        assertEquals(0, stats.claimedCount)
        assertEquals(0.0, stats.claimedValue, 0.0001)
        assertEquals(0, stats.paidClaimedCount)
    }

    @Test
    fun `service entries keep only active items and map website fields`() {
        val entries = StaffQueueCatalogRules.catalogEntries(
            section = StaffCatalogSection.SERVICES,
            services = listOf(
                ShopServiceDto(
                    id = "s1",
                    name = "Wash and Fold",
                    pricePerUnit = 35.0,
                    unit = "kg",
                    active = true,
                    category = "Wash",
                    notes = "Cold wash"
                ),
                ShopServiceDto(
                    id = "s2",
                    name = "Dry Clean",
                    pricePerUnit = 150.0,
                    unit = "piece",
                    active = false,
                    category = "Dry"
                ),
                ShopServiceDto(
                    id = "s3",
                    name = "Ironing",
                    pricePerUnit = 20.0,
                    unit = null,
                    active = true,
                    category = null,
                    notes = " "
                )
            ),
            addOns = emptyList()
        )

        assertEquals(2, entries.size)
        assertEquals("Wash and Fold", entries[0].name)
        assertEquals("Wash", entries[0].category)
        assertEquals("Cold wash", entries[0].notes)
        assertEquals(35.0, entries[0].price ?: 0.0, 0.0001)
        assertEquals("Ironing", entries[1].name)
        assertEquals(StaffQueueCatalogRules.OTHER_CATEGORY, entries[1].category)
        assertNull(entries[1].unit)
        assertNull(entries[1].notes)
    }

    @Test
    fun `add-on entries use item name and add-on price and hide stock`() {
        val entries = StaffQueueCatalogRules.catalogEntries(
            section = StaffCatalogSection.ADD_ONS,
            services = emptyList(),
            addOns = listOf(
                ShopAddOnDto(
                    id = "a1",
                    itemName = "Fabric Softener",
                    category = "Extras",
                    unit = "sachet",
                    addOnPrice = 15.0,
                    stockOnHand = 4,
                    trackStock = true,
                    active = true
                ),
                ShopAddOnDto(
                    id = "a2",
                    itemName = "Old Item",
                    unit = "piece",
                    addOnPrice = 5.0,
                    active = false
                )
            )
        )

        assertEquals(1, entries.size)
        assertEquals("Fabric Softener", entries[0].name)
        assertEquals("Extras", entries[0].category)
        assertEquals(15.0, entries[0].price ?: 0.0, 0.0001)
        assertEquals("sachet", entries[0].unit)
    }

    @Test
    fun `categories keep first-seen order and search matches name or category`() {
        val entries = StaffQueueCatalogRules.catalogEntries(
            section = StaffCatalogSection.SERVICES,
            services = listOf(
                ShopServiceDto(id = "1", name = "Wash and Fold", active = true, category = "Wash"),
                ShopServiceDto(id = "2", name = "Spin Dry", active = true, category = "Dry"),
                ShopServiceDto(id = "3", name = "Hand Wash", active = true, category = "Wash"),
                ShopServiceDto(id = "4", name = "Mystery Item", active = true, category = null)
            ),
            addOns = emptyList()
        )

        assertEquals(listOf("Wash", "Dry", "Other"), StaffQueueCatalogRules.categories(entries))
        assertEquals(4, StaffQueueCatalogRules.visibleEntries(entries, "", "").size)
        assertEquals(
            listOf("Wash and Fold", "Hand Wash"),
            StaffQueueCatalogRules.visibleEntries(entries, "WASH", "").map { it.name }
        )
        assertEquals(
            listOf("Wash and Fold", "Hand Wash"),
            StaffQueueCatalogRules.visibleEntries(entries, "", "Wash").map { it.name }
        )
        assertEquals(
            listOf("Hand Wash"),
            StaffQueueCatalogRules.visibleEntries(entries, "hand", "Wash").map { it.name }
        )
        assertTrue(StaffQueueCatalogRules.visibleEntries(entries, "soap", "").isEmpty())
        assertEquals(
            listOf("Mystery Item"),
            StaffQueueCatalogRules.visibleEntries(entries, "other", "").map { it.name }
        )
    }
}
