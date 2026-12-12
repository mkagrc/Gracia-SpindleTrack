package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.NearbyResultDto
import com.example.spindletrack_android.data.api.PublicShopDetailDto
import com.example.spindletrack_android.data.api.PublicShopSummaryDto
import com.example.spindletrack_android.data.api.ReverseGeocodeDto
import com.example.spindletrack_android.data.api.SessionJson
import com.example.spindletrack_android.data.api.ShopRatingSummaryDto
import com.example.spindletrack_android.data.shops.ShopCatalog
import com.example.spindletrack_android.data.shops.ShopDirections
import com.example.spindletrack_android.data.shops.ShopDirectionsOrigin
import com.example.spindletrack_android.data.shops.ShopHours
import com.example.spindletrack_android.data.shops.ShopRules
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class ShopDirectoryTest {

    // ----- Parsing -----

    @Test
    fun `shop summary list parses the backend array shape`() {
        val payload = """
            [
              {
                "shopId": "shop-1",
                "name": "Clean Laundry",
                "address": "12 Mabini St, Consolacion",
                "contactNumber": "09171234567",
                "latitude": 10.38,
                "longitude": 123.96,
                "municipality": "Consolacion",
                "province": "Cebu",
                "distanceKm": 0.42,
                "profileImageUrl": "/api/shops/profile-image/shop-1",
                "ratingAverage": 4.5,
                "ratingCount": 12
              }
            ]
        """.trimIndent()
        val shops = SessionJson.json.decodeFromString(
            ListSerializer(PublicShopSummaryDto.serializer()),
            payload
        )
        assertEquals(1, shops.size)
        val shop = shops.first()
        assertEquals("shop-1", shop.shopId)
        assertEquals(0.42, shop.distanceKm!!, 0.0001)
        assertEquals(4.5, shop.ratingAverage!!, 0.0001)
        assertEquals(12, shop.ratingCount)
        assertEquals("/api/shops/profile-image/shop-1", shop.profileImageUrl)
    }

    @Test
    fun `detail parses services add-ons and hours`() {
        val payload = """
            {
              "shopId": "shop-1",
              "name": "Clean Laundry",
              "municipality": "Consolacion",
              "services": [
                {
                  "name": "Wash & Fold",
                  "unit": "kg",
                  "referencePrice": 85.0,
                  "category": "Wash",
                  "billingType": "PER_KG",
                  "minimumKg": 3.0,
                  "active": true
                }
              ],
              "addOns": [
                { "name": "Fabric conditioner", "unit": "load", "price": 20.0, "active": true }
              ],
              "openHours": [
                { "day": 0, "closed": false, "open": "08:00", "close": "17:00" }
              ],
              "ratingAverage": 4.25,
              "ratingCount": 8
            }
        """.trimIndent()
        val shop = SessionJson.json.decodeFromString(PublicShopDetailDto.serializer(), payload)
        assertEquals("Wash & Fold", shop.services.single().name)
        assertEquals(3.0, shop.services.single().minimumKg!!, 0.0001)
        assertEquals("load", shop.addOns.single().unit)
        assertEquals("08:00", shop.openHours.single().open)
        assertEquals(8, shop.ratingCount)
    }

    @Test
    fun `nearby response flattens own shops then groups`() {
        val payload = """
            {
              "customerMunicipality": "Liloan",
              "ownMunicipalityShops": [ { "shopId": "own-1", "name": "Own" } ],
              "hasOwnMunicipalityShops": true,
              "nearbyGroups": [
                {
                  "municipality": "Consolacion",
                  "shops": [ { "shopId": "near-1", "name": "Near" } ]
                }
              ]
            }
        """.trimIndent()
        val result = SessionJson.json.decodeFromString(NearbyResultDto.serializer(), payload)
        assertEquals("Liloan", result.customerMunicipality)
        assertTrue(result.hasOwnMunicipalityShops)
        assertEquals(listOf("own-1", "near-1"), result.allShops.map { it.shopId })
    }

    @Test
    fun `ratings and reverse geocode parse`() {
        val ratings = SessionJson.json.decodeFromString(
            ShopRatingSummaryDto.serializer(),
            """
                {
                  "average": 4.0,
                  "count": 2,
                  "reviews": [
                    { "customerName": "Maria", "stars": 5, "comment": "Great", "createdAt": "2026-01-02T03:04:05Z" },
                    { "customerName": "Jose", "stars": 3, "comment": null, "createdAt": "2026-01-03T03:04:05Z" }
                  ]
                }
            """.trimIndent()
        )
        assertEquals(2, ratings.reviews.size)
        assertEquals(5, ratings.reviews.first().stars)
        val geocode = SessionJson.json.decodeFromString(
            ReverseGeocodeDto.serializer(),
            """{ "municipality": "Consolacion", "province": "Cebu" }"""
        )
        assertEquals("Consolacion", geocode.municipality)
    }

    // ----- Open status -----

    private fun hours(
        day: Int,
        closed: Boolean = false,
        open: String = "08:00",
        close: String = "17:00"
    ) = com.example.spindletrack_android.data.api.PublicShopOpenHoursDto(
        day = day,
        closed = closed,
        open = open,
        close = close
    )

    @Test
    fun `open status follows monday-first schedule and local time`() {
        // 2026-12-14 is a Monday.
        val monday = LocalDateTime.of(2026, 12, 14, 10, 30)
        val day = hours(day = 0)
        assertTrue(ShopHours.shopOpenNow(listOf(day), monday) == true)
        assertFalse(ShopHours.shopOpenNow(listOf(day), monday.withHour(7)) == true)
        assertFalse(ShopHours.shopOpenNow(listOf(day), monday.withHour(17)) == true)
        assertFalse(ShopHours.shopOpenNow(listOf(hours(0, closed = true)), monday) == true)
    }

    @Test
    fun `open status is null without published hours`() {
        assertNull(ShopHours.shopOpenNow(null))
        assertNull(ShopHours.shopOpenNow(emptyList()))
        assertEquals("Hours not set", ShopHours.todayLabel(emptyList()))
    }

    @Test
    fun `schedule maps weekday rows and formats clocks`() {
        val schedule = ShopHours.normalizeSchedule(
            listOf(hours(day = 0, open = "00:00", close = "12:00"), hours(day = 1, closed = true))
        )
        assertEquals(7, schedule.size)
        assertEquals("Monday", schedule[0].label)
        assertEquals("12:00 AM – 12:00 PM", ShopHours.formatScheduleRow(schedule[0]))
        assertEquals("Closed", ShopHours.formatScheduleRow(schedule[1]))
        assertEquals("1:05 PM", ShopHours.formatClock("13:05"))
    }

    // ----- Directions -----

    @Test
    fun `directions include the saved pin as origin`() {
        val origin = ShopDirections.savedOrigin(10.3157, 123.8854)
        assertNotNull(origin)
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&origin=10.3157,123.8854&destination=10.3772,123.9578&travelmode=driving",
            ShopDirections.buildDirectionsUrl(
                10.3772,
                123.9578,
                "Poblacion, Consolacion, Cebu",
                origin
            )
        )
    }

    @Test
    fun `directions omit origin when there is no saved pin or gps fix`() {
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&destination=10.3772,123.9578&travelmode=driving",
            ShopDirections.buildDirectionsUrl(
                10.3772,
                123.9578,
                "Poblacion, Consolacion, Cebu",
                null
            )
        )
    }

    @Test
    fun `saved origin is preferred and invalid origins fall back to gps`() {
        val saved = ShopDirectionsOrigin(10.3157, 123.8854)
        val gps = ShopDirectionsOrigin(10.4, 123.9)
        assertEquals(saved, ShopDirections.preferredOrigin(saved, gps))

        val invalidSaved = ShopDirectionsOrigin(0.0, 0.0)
        assertEquals(gps, ShopDirections.preferredOrigin(invalidSaved, gps))
        assertNull(
            ShopDirections.preferredOrigin(
                invalidSaved,
                ShopDirectionsOrigin(51.5, -0.12)
            )
        )
        assertNull(ShopDirections.savedOrigin(null, 123.8854))
        assertNull(ShopDirections.savedOrigin(0.0, 0.0))
        assertNull(ShopDirections.savedOrigin(51.5, -0.12))
    }

    @Test
    fun `invalid origin is ignored in the directions url`() {
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&destination=10.3772,123.9578&travelmode=driving",
            ShopDirections.buildDirectionsUrl(
                10.3772,
                123.9578,
                "Poblacion",
                ShopDirectionsOrigin(51.5, -0.12)
            )
        )
    }

    @Test
    fun `missing shop coordinates use the address with the saved origin`() {
        val origin = ShopDirectionsOrigin(10.3157, 123.8854)
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&origin=10.3157,123.8854&destination=Poblacion%2C%20Consolacion%2C%20Cebu&travelmode=driving",
            ShopDirections.buildDirectionsUrl(null, null, "Poblacion, Consolacion, Cebu", origin)
        )
        val plan = ShopDirections.plan(null, null, "Poblacion, Consolacion, Cebu")
        assertTrue(plan.available)
        assertTrue(plan.approximate)
        assertFalse(plan.hasShopPin)
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&destination=Poblacion%2C%20Consolacion%2C%20Cebu&travelmode=driving",
            plan.directionsUrl
        )
    }

    @Test
    fun `shop without pin or address has no directions link`() {
        assertEquals(
            "",
            ShopDirections.buildDirectionsUrl(
                null,
                null,
                null,
                ShopDirectionsOrigin(10.3157, 123.8854)
            )
        )
        assertFalse(ShopDirections.plan(null, null, "").available)
    }

    @Test
    fun `tel uri keeps digits and plus only`() {
        assertEquals("tel:09171234567", ShopDirections.telUri("0917 123 4567"))
        assertEquals("tel:+639171234567", ShopDirections.telUri("+63 (917) 123-4567"))
        assertNull(ShopDirections.telUri(null))
        assertNull(ShopDirections.telUri("call the shop"))
    }

    // ----- Rules -----

    @Test
    fun `address dedupe matches website behaviour`() {
        val shop = PublicShopSummaryDto(
            address = "12 Mabini St, Consolacion",
            municipality = "Consolacion",
            province = "Cebu"
        )
        assertEquals("12 Mabini St, Consolacion, Cebu", ShopRules.fullShopAddress(shop))
        assertEquals("12 Mabini St", ShopRules.areaFromAddress(shop))
        assertEquals("Consolacion, Cebu", ShopRules.formatMunicipalityProvince(shop))
    }

    @Test
    fun `distance and price labels match website`() {
        assertEquals("420 m away", ShopRules.distanceLabel(0.42))
        assertEquals("1.0 km away", ShopRules.distanceLabel(1.0))
        assertEquals("3.5 km away", ShopRules.distanceLabel(3.46))
        assertNull(ShopRules.distanceLabel(null))
        assertEquals(
            "₱50.00",
            ShopRules.formatPeso(
                ShopRules.startingPrice(
                    listOf(
                        com.example.spindletrack_android.data.api.PublicShopServiceDto(referencePrice = 85.0),
                        com.example.spindletrack_android.data.api.PublicShopServiceDto(referencePrice = 50.0)
                    )
                )
            )
        )
        assertEquals("₱0.00", ShopRules.formatPeso(null))
    }

    @Test
    fun `ph coordinate guard rejects origin and out of bounds`() {
        assertTrue(ShopRules.isValidPhCoordinate(10.38, 123.96))
        assertFalse(ShopRules.isValidPhCoordinate(0.0, 0.0))
        assertFalse(ShopRules.isValidPhCoordinate(51.5, -0.12))
        assertFalse(ShopRules.isValidPhCoordinate(null, 123.96))
        assertEquals("swapped", ShopRules.phCoordinateIssue(123.96, 10.38))
    }

    @Test
    fun `municipality normalization mirrors backend`() {
        assertEquals("Consolacion", ShopRules.normalizeMunicipality("Municipality of Consolacion"))
        assertEquals("Cebu City", ShopRules.normalizeMunicipality("Cebu"))
        assertEquals("Cebu City", ShopRules.normalizeMunicipality("Cebu City"))
        assertEquals("Carcar", ShopRules.normalizeMunicipality("Carcar City"))
        assertTrue(ShopRules.sameMunicipality("Cebu", "City of Cebu"))
    }

    @Test
    fun `services group with other last and hide inactive`() {
        val groups = ShopCatalog.groupServicesByCategory(
            listOf(
                com.example.spindletrack_android.data.api.PublicShopServiceDto(name = "A", category = null),
                com.example.spindletrack_android.data.api.PublicShopServiceDto(name = "B", category = "Wash"),
                com.example.spindletrack_android.data.api.PublicShopServiceDto(name = "C", category = "Wash"),
                com.example.spindletrack_android.data.api.PublicShopServiceDto(name = "D", category = "Dry", active = false)
            )
        )
        assertEquals(listOf("Wash", "Other"), groups.map { it.category })
        assertEquals(listOf("B", "C"), groups[0].services.map { it.name })
    }

    @Test
    fun `rating distribution counts returned reviews only`() {
        val buckets = ShopCatalog.ratingDistribution(
            listOf(
                com.example.spindletrack_android.data.api.ShopReviewDto(stars = 5),
                com.example.spindletrack_android.data.api.ShopReviewDto(stars = 5),
                com.example.spindletrack_android.data.api.ShopReviewDto(stars = 3)
            )
        )
        assertEquals(listOf(5, 4, 3, 2, 1), buckets.map { it.stars })
        assertEquals(2, buckets[0].count)
        assertEquals(1, buckets[2].count)
        assertEquals(2f / 3f, ShopCatalog.distributionPercent(2, 3), 0.0001f)
    }

    @Test
    fun `relative image paths resolve against the api host`() {
        assertEquals(
            "https://example.test/api/shops/profile-image/1",
            ShopRules.resolveImageUrl("/api/shops/profile-image/1", "https://example.test/")
        )
        assertEquals(
            "https://cdn.test/a.png",
            ShopRules.resolveImageUrl("https://cdn.test/a.png", "https://example.test")
        )
        assertNull(ShopRules.resolveImageUrl("  ", "https://example.test"))
    }
}
