package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.OpenHoursEntryDto
import com.example.spindletrack_android.data.api.SessionJson
import com.example.spindletrack_android.data.api.ShopProfileDto
import com.example.spindletrack_android.data.owner.OwnerProfileDiscardAction
import com.example.spindletrack_android.data.owner.OwnerProfileFieldErrors
import com.example.spindletrack_android.data.owner.OwnerProfileRules
import com.example.spindletrack_android.data.owner.ShopProfileForm
import com.example.spindletrack_android.data.owner.WeekdayHours
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class OwnerProfileRulesTest {

    private fun validForm(
        name: String = "Sunrise Laundry",
        address: String = "123 Main Street",
        municipality: String = "Consolacion",
        province: String = "Cebu",
        contactNumber: String = "09171234567",
        latitude: String = "10.3772",
        longitude: String = "123.9578"
    ) = ShopProfileForm(
        name = name,
        address = address,
        municipality = municipality,
        province = province,
        contactNumber = contactNumber,
        latitude = latitude,
        longitude = longitude
    )

    private fun profile(
        name: String? = "Sunrise Laundry",
        address: String? = "123 Main Street, Consolacion, Cebu",
        contactNumber: String? = "09171234567",
        status: String? = "ACTIVE",
        latitude: Double? = 10.3772,
        longitude: Double? = 123.9578,
        municipality: String? = null,
        province: String? = null,
        profileImageUrl: String? = null,
        openHours: List<OpenHoursEntryDto>? = null
    ) = ShopProfileDto(
        id = "shop-1",
        name = name,
        address = address,
        contactNumber = contactNumber,
        status = status,
        latitude = latitude,
        longitude = longitude,
        municipality = municipality,
        province = province,
        profileImageUrl = profileImageUrl,
        openHours = openHours
    )

    private fun httpError(status: Int, body: String? = null): HttpException {
        val responseBody = (body ?: "").toResponseBody("application/json".toMediaType())
        return HttpException(Response.error<Any>(status, responseBody))
    }

    @Test
    fun `form mapping mirrors website load and save reset behavior`() {
        val loaded = OwnerProfileRules.formFromProfile(
            profile(
                name = null,
                address = "Blk 4, Consolacion, Cebu",
                contactNumber = null,
                latitude = 10.3772,
                longitude = 123.9578,
                municipality = null,
                province = null
            )
        )
        assertEquals("", loaded.name)
        assertEquals("Blk 4, Consolacion, Cebu", loaded.address)
        assertEquals("Consolacion", loaded.municipality)
        assertEquals("Cebu", loaded.province)
        assertEquals("", loaded.contactNumber)
        assertEquals("10.3772", loaded.latitude)
        assertEquals("123.9578", loaded.longitude)

        val explicit = OwnerProfileRules.formFromProfile(
            profile(municipality = "Liloan", province = "Cebu", latitude = null, longitude = null)
        )
        assertEquals("Liloan", explicit.municipality)
        assertEquals("Cebu", explicit.province)
        assertEquals("", explicit.latitude)
        assertEquals("", explicit.longitude)

        val saved = OwnerProfileRules.formFromSavedProfile(
            profile(municipality = null, province = null, latitude = null, longitude = null)
        )
        assertEquals("", saved.municipality)
        assertEquals("Cebu", saved.province)
    }

    @Test
    fun `municipality inference and dropdown options match website helpers`() {
        assertEquals("Consolacion", OwnerProfileRules.municipalityFromAddress("123 Main, consolacion"))
        assertEquals("Cebu City", OwnerProfileRules.municipalityFromAddress("Fuente, Cebu City"))
        assertEquals("", OwnerProfileRules.municipalityFromAddress(null))

        val known = OwnerProfileRules.municipalityOptions("Consolacion")
        assertEquals(OwnerProfileRules.CEBU_MUNICIPALITIES, known)

        val custom = OwnerProfileRules.municipalityOptions("Talisay City")
        assertEquals("Talisay City", custom.first())
        assertEquals(OwnerProfileRules.CEBU_MUNICIPALITIES.size + 1, custom.size)
    }

    @Test
    fun `default schedule and normalization fill missing days and defaults`() {
        val defaults = OwnerProfileRules.defaultSchedule()
        assertEquals(7, defaults.size)
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6), defaults.map { it.day })
        assertTrue(defaults.all { it.closed && it.open == "08:00" && it.close == "17:00" })

        val normalized = OwnerProfileRules.normalizeSchedule(
            listOf(
                OpenHoursEntryDto(day = 1, closed = false, open = "09:00", close = "18:00"),
                OpenHoursEntryDto(day = 9, closed = false, open = "00:00", close = "01:00"),
                OpenHoursEntryDto(day = null, closed = false),
                OpenHoursEntryDto(day = 3, closed = true, open = null, close = "")
            )
        )
        assertEquals(7, normalized.size)
        assertFalse(normalized[1].closed)
        assertEquals("09:00", normalized[1].open)
        assertEquals("18:00", normalized[1].close)
        assertTrue(normalized[0].closed)
        assertEquals("08:00", normalized[0].open)
        assertTrue(normalized[3].closed)
        assertEquals("08:00", normalized[3].open)
        assertEquals("17:00", normalized[3].close)
        assertEquals(7, OwnerProfileRules.normalizeSchedule(null).size)
    }

    @Test
    fun `open hours editor actions mirror website buttons`() {
        val base = OwnerProfileRules.defaultSchedule()

        val toggled = OwnerProfileRules.toggleDay(base, 2)
        assertFalse(toggled[2].closed)
        assertTrue(toggled[0].closed)
        assertEquals(7, toggled.size)

        val timed = OwnerProfileRules.setTime(
            OwnerProfileRules.setTime(toggled, 2, opening = true, value = "07:30"),
            day = 2,
            opening = false,
            value = "19:15"
        )
        assertEquals("07:30", timed[2].open)
        assertEquals("19:15", timed[2].close)
        assertFalse(timed[2].closed)
        assertTrue(timed[0].closed)
        assertEquals("08:00", timed[1].open)

        val copied = OwnerProfileRules.copyToAllDays(timed)
        assertTrue(copied.all { !it.closed && it.open == "07:30" && it.close == "19:15" })

        val copiedFromFirstWhenAllClosed = OwnerProfileRules.copyToAllDays(
            listOf(
                WeekdayHours(day = 0, label = "Monday", closed = true, open = "06:00", close = "12:00"),
                WeekdayHours(day = 1, label = "Tuesday", closed = true, open = "08:00", close = "17:00")
            )
        )
        assertTrue(copiedFromFirstWhenAllClosed.all { !it.closed && it.open == "06:00" && it.close == "12:00" })

        val allDay = OwnerProfileRules.openAllDay(base)
        assertTrue(allDay.all { !it.closed && it.open == "00:00" && it.close == "23:59" })

        val cleared = OwnerProfileRules.clearHours()
        assertTrue(cleared.all { it.closed && it.open == "08:00" && it.close == "17:00" })
    }

    @Test
    fun `row validation and save hours error match website wording`() {
        val row = WeekdayHours(day = 0, label = "Monday", closed = false, open = "17:00", close = "08:00")
        assertEquals(
            OwnerProfileRules.HOURS_ROW_INVALID_MESSAGE,
            OwnerProfileRules.rowErrorMessage(row, hoursConfigured = true)
        )
        assertTrue(OwnerProfileRules.isRowInvalid(row, hoursConfigured = true))
        assertEquals("On Monday, the closing time must be after the opening time.",
            OwnerProfileRules.hoursSaveError(listOf(row), hoursConfigured = true))

        assertNull(OwnerProfileRules.rowErrorMessage(row, hoursConfigured = false))
        assertNull(OwnerProfileRules.rowErrorMessage(row.copy(closed = true), hoursConfigured = true))
        assertNull(OwnerProfileRules.hoursSaveError(listOf(row), hoursConfigured = false))

        val emptyClose = row.copy(open = "08:00", close = "")
        assertNull(OwnerProfileRules.rowErrorMessage(emptyClose, hoursConfigured = true))
        val missingSave = OwnerProfileRules.hoursSaveError(listOf(emptyClose), hoursConfigured = true)
        assertEquals("On Monday, the closing time must be after the opening time.", missingSave)

        val badFormat = row.copy(open = "8:00", close = "17:00")
        assertEquals(OwnerProfileRules.HOURS_ROW_INVALID_MESSAGE,
            OwnerProfileRules.rowErrorMessage(badFormat, hoursConfigured = true))
        assertTrue(OwnerProfileRules.isValidTime("00:00"))
        assertTrue(OwnerProfileRules.isValidTime("23:59"))
        assertFalse(OwnerProfileRules.isValidTime("24:00"))

        val schedule = OwnerProfileRules.openAllDay(OwnerProfileRules.defaultSchedule()).toMutableList()
        schedule[2] = schedule[2].copy(open = "18:00", close = "09:00")
        assertEquals("On Wednesday, the closing time must be after the opening time.",
            OwnerProfileRules.hoursSaveError(schedule, hoursConfigured = true))
        assertEquals(2, OwnerProfileRules.invalidHourRow(schedule, hoursConfigured = true)?.day)

        val validRow = row.copy(open = "08:00", close = "17:00")
        assertNull(OwnerProfileRules.rowErrorMessage(validRow, hoursConfigured = true))
        assertNull(OwnerProfileRules.invalidHourRow(listOf(validRow), hoursConfigured = true))
    }

    @Test
    fun `save validation rejects invalid identity address and municipality fields`() {
        val form = validForm(
            name = " ",
            address = "",
            contactNumber = "123456",
            municipality = ""
        )
        val result = OwnerProfileRules.validateForSave(
            form = form,
            hours = OwnerProfileRules.defaultSchedule(),
            hoursConfigured = false
        )
        assertFalse(result.isValid)
        assertNull(result.payload)
        assertEquals("Shop name is required.", result.fieldErrors.name)
        assertEquals("Shop address is required.", result.fieldErrors.address)
        assertEquals(
            "Contact number must be between 7 and 32 characters.",
            result.fieldErrors.contactNumber
        )
        assertEquals(OwnerProfileRules.MUNICIPALITY_REQUIRED_MESSAGE, result.fieldErrors.municipality)

        val tooLong = OwnerProfileRules.validateForSave(
            form = validForm(
                name = "a".repeat(161),
                address = "b".repeat(501),
                contactNumber = "1".repeat(33),
                province = "c".repeat(161)
            ),
            hours = OwnerProfileRules.defaultSchedule(),
            hoursConfigured = false
        )
        assertFalse(tooLong.isValid)
        assertEquals("Shop name must be 160 characters or fewer.", tooLong.fieldErrors.name)
        assertEquals("Shop address must be 500 characters or fewer.", tooLong.fieldErrors.address)
        assertEquals(
            "Contact number must be between 7 and 32 characters.",
            tooLong.fieldErrors.contactNumber
        )
        assertEquals("Province must be 160 characters or fewer.", tooLong.fieldErrors.province)

        val emptyContact = OwnerProfileRules.validateForSave(
            form = validForm(contactNumber = ""),
            hours = OwnerProfileRules.defaultSchedule(),
            hoursConfigured = false
        )
        assertEquals("Contact number is required.", emptyContact.fieldErrors.contactNumber)

        val boundary = OwnerProfileRules.validateForSave(
            form = validForm(
                name = "a".repeat(160),
                address = "b".repeat(500),
                contactNumber = "1".repeat(32),
                province = "c".repeat(160)
            ),
            hours = OwnerProfileRules.defaultSchedule(),
            hoursConfigured = false
        )
        assertTrue(boundary.isValid)
        assertFalse(boundary.fieldErrors.hasErrors)
    }

    @Test
    fun `coordinate validation and preview messages match website wording`() {
        val previewSwapped = validForm(latitude = "123.9578", longitude = "10.3772")
        assertEquals(OwnerProfileRules.PREVIEW_SWAPPED_MESSAGE, OwnerProfileRules.coordinateMessage(previewSwapped))
        assertFalse(OwnerProfileRules.coordsValid(previewSwapped))

        val previewOutside = validForm(latitude = "10.3772", longitude = "100.0")
        assertEquals(OwnerProfileRules.PREVIEW_OUTSIDE_PH_MESSAGE, OwnerProfileRules.coordinateMessage(previewOutside))

        val pair = validForm(latitude = "10.3772", longitude = "")
        assertEquals(OwnerProfileRules.COORDINATE_PAIR_MESSAGE, OwnerProfileRules.coordinateMessage(pair))
        assertEquals(OwnerProfileRules.COORDINATE_PAIR_MESSAGE, OwnerProfileRules.coordinateMessage(
            validForm(latitude = "", longitude = "123.9578")
        ))
        assertEquals("", OwnerProfileRules.coordinateMessage(validForm(latitude = "", longitude = "")))

        val valid = validForm()
        assertTrue(OwnerProfileRules.coordsValid(valid))
        assertEquals("", OwnerProfileRules.coordinateMessage(valid))
        assertTrue(OwnerProfileRules.bothCoordinatesTyped(valid))
        assertEquals(10.3772, OwnerProfileRules.previewLatitude(valid)!!, 0.0000001)
        assertEquals(123.9578, OwnerProfileRules.previewLongitude(valid)!!, 0.0000001)

        val savePair = OwnerProfileRules.validateForSave(
            form = pair,
            hours = OwnerProfileRules.defaultSchedule(),
            hoursConfigured = false
        )
        assertEquals(OwnerProfileRules.COORDINATE_PAIR_MESSAGE, savePair.fieldErrors.coordinates)
        assertFalse(savePair.isValid)

        val saveSwapped = OwnerProfileRules.validateForSave(
            form = previewSwapped,
            hours = OwnerProfileRules.defaultSchedule(),
            hoursConfigured = false
        )
        assertEquals(OwnerProfileRules.SWAPPED_COORDINATES_MESSAGE, saveSwapped.fieldErrors.coordinates)

        val saveOutside = OwnerProfileRules.validateForSave(
            form = previewOutside,
            hours = OwnerProfileRules.defaultSchedule(),
            hoursConfigured = false
        )
        assertEquals(OwnerProfileRules.SAVE_OUTSIDE_PH_MESSAGE, saveOutside.fieldErrors.coordinates)
    }

    @Test
    fun `hours save validation blocks invalid configured rows`() {
        val schedule = OwnerProfileRules.openAllDay(OwnerProfileRules.defaultSchedule()).toMutableList()
        schedule[0] = schedule[0].copy(open = "17:00", close = "08:00")
        val result = OwnerProfileRules.validateForSave(
            form = validForm(),
            hours = schedule,
            hoursConfigured = true
        )
        assertFalse(result.isValid)
        assertNull(result.payload)
        assertEquals(
            "On Monday, the closing time must be after the opening time.",
            result.fieldErrors.hours
        )

        val unconfigured = OwnerProfileRules.validateForSave(
            form = validForm(),
            hours = schedule,
            hoursConfigured = false
        )
        assertTrue(unconfigured.isValid)
        assertTrue(unconfigured.payload!!.openHours!!.isEmpty())
    }

    @Test
    fun `payload mapping mirrors website save request`() {
        val form = validForm(name = "  Sunrise Laundry  ", address = " 123 Main ")
        val unconfigured = OwnerProfileRules.validateForSave(
            form = form,
            hours = OwnerProfileRules.openAllDay(OwnerProfileRules.defaultSchedule()),
            hoursConfigured = false
        )
        assertTrue(unconfigured.isValid)
        val payload = unconfigured.payload!!
        assertEquals("  Sunrise Laundry  ", payload.name)
        assertEquals(" 123 Main ", payload.address)
        assertEquals("09171234567", payload.contactNumber)
        assertEquals("Consolacion", payload.municipality)
        assertEquals("Cebu", payload.province)
        assertEquals(10.3772, payload.latitude!!, 0.0)
        assertEquals(123.9578, payload.longitude!!, 0.0)
        assertTrue(payload.openHours!!.isEmpty())

        val configured = OwnerProfileRules.validateForSave(
            form = validForm(latitude = "", longitude = "", province = ""),
            hours = OwnerProfileRules.openAllDay(OwnerProfileRules.defaultSchedule()),
            hoursConfigured = true
        )
        assertTrue(configured.isValid)
        val configuredPayload = configured.payload!!
        assertNull(configuredPayload.latitude)
        assertNull(configuredPayload.longitude)
        assertEquals("Consolacion", configuredPayload.municipality)
        assertNull(configuredPayload.province)
        assertEquals(7, configuredPayload.openHours!!.size)
        val monday = configuredPayload.openHours!![0]
        assertEquals(0, monday.day)
        assertEquals(false, monday.closed)
        assertEquals("00:00", monday.open)
        assertEquals("23:59", monday.close)

        val encoded = Json.parseToJsonElement(
            SessionJson.json.encodeToString(
                com.example.spindletrack_android.data.api.ShopProfileUpdateRequest.serializer(),
                configuredPayload
            )
        ).jsonObject
        assertEquals("Sunrise Laundry", encoded["name"]?.jsonPrimitive?.content)
        assertEquals("09171234567", encoded["contactNumber"]?.jsonPrimitive?.content)
        assertEquals(7, encoded["openHours"]?.jsonArray?.size)
    }

    @Test
    fun `dirty state tracks form hours configuration and pending image`() {
        val form = validForm()
        val hours = OwnerProfileRules.openAllDay(OwnerProfileRules.defaultSchedule())
        val baseline = OwnerProfileRules.snapshot(form, hours, hoursConfigured = true)

        assertFalse(
            OwnerProfileRules.isDirty(
                form = form,
                hours = hours,
                hoursConfigured = true,
                hasPendingImage = false,
                baseline = baseline
            )
        )
        assertTrue(
            OwnerProfileRules.isDirty(
                form = form.copy(name = "Changed"),
                hours = hours,
                hoursConfigured = true,
                hasPendingImage = false,
                baseline = baseline
            )
        )
        assertTrue(
            OwnerProfileRules.isDirty(
                form = form,
                hours = OwnerProfileRules.toggleDay(hours, 0),
                hoursConfigured = true,
                hasPendingImage = false,
                baseline = baseline
            )
        )
        assertTrue(
            OwnerProfileRules.isDirty(
                form = form,
                hours = hours,
                hoursConfigured = false,
                hasPendingImage = false,
                baseline = baseline
            )
        )
        assertTrue(
            OwnerProfileRules.isDirty(
                form = form,
                hours = hours,
                hoursConfigured = true,
                hasPendingImage = true,
                baseline = baseline
            )
        )
        assertFalse(
            OwnerProfileRules.isDirty(
                form = form.copy(name = "Changed").copy(name = form.name),
                hours = hours,
                hoursConfigured = true,
                hasPendingImage = false,
                baseline = baseline
            )
        )
    }

    @Test
    fun `image validation mirrors website size and type checks`() {
        assertEquals(
            OwnerProfileRules.IMAGE_TOO_LARGE_MESSAGE,
            OwnerProfileRules.imageValidationError("photo.png", "image/png", OwnerProfileRules.MAX_IMAGE_BYTES + 1L)
        )
        assertEquals(
            OwnerProfileRules.IMAGE_TOO_LARGE_MESSAGE,
            OwnerProfileRules.imageValidationError("photo.gif", "image/gif", OwnerProfileRules.MAX_IMAGE_BYTES + 1L)
        )
        assertNull(
            OwnerProfileRules.imageValidationError("photo.png", "image/png", OwnerProfileRules.MAX_IMAGE_BYTES.toLong())
        )
        assertNull(OwnerProfileRules.imageValidationError("photo.jpg", "image/jpeg", 1024))
        assertNull(OwnerProfileRules.imageValidationError("photo.JPEG", "image/jpeg", 1024))
        assertNull(OwnerProfileRules.imageValidationError("photo.webp", null, 1024))
        assertEquals(
            OwnerProfileRules.IMAGE_TYPE_MESSAGE,
            OwnerProfileRules.imageValidationError("photo.gif", "image/gif", 1024)
        )
        assertEquals(
            OwnerProfileRules.IMAGE_TYPE_MESSAGE,
            OwnerProfileRules.imageValidationError("photo.png", "image/gif", 1024)
        )
        assertEquals(
            OwnerProfileRules.IMAGE_TYPE_MESSAGE,
            OwnerProfileRules.imageValidationError("photo", "image/png", 1024)
        )
    }

    @Test
    fun `geocode query pin and coordinate helpers mirror website text`() {
        assertEquals(
            "123 Main Street, Consolacion, Cebu, Philippines",
            OwnerProfileRules.geocodeQuery(validForm())
        )
        assertEquals(
            "Consolacion, Cebu, Philippines",
            OwnerProfileRules.geocodeQuery(validForm(address = "", province = ""))
        )
        assertEquals(
            "Pin set at 10.37720, 123.95780. Pinned near Liloan.",
            OwnerProfileRules.pinMessage(validForm(), "Liloan")
        )
        assertEquals(
            "Pin set at 10.37720, 123.95780.",
            OwnerProfileRules.pinMessage(validForm(), "  ")
        )
        assertEquals(
            "This pin looks far from Consolacion. Please confirm the location.",
            OwnerProfileRules.pinWarning("Consolacion", "Liloan")
        )
        assertEquals("", OwnerProfileRules.pinWarning("Consolacion", "consolacion"))
        assertEquals("", OwnerProfileRules.pinWarning("", "Liloan"))
        assertEquals(
            "Saved coordinates: 10.37720, 123.95780",
            OwnerProfileRules.savedCoordinatesMessage(profile())
        )
        assertNull(OwnerProfileRules.savedCoordinatesMessage(profile(latitude = null)))
        assertEquals(10.1234568, OwnerProfileRules.roundTo7(10.12345678), 0.0)
        assertEquals("10.3772", OwnerProfileRules.formatFixedTrimmed(10.3772, 7))
        assertEquals("10.3772000", OwnerProfileRules.formatFixed(10.3772, 7))
    }

    @Test
    fun `coordinate crop math keeps square crop inside rotated image`() {
        val bounds = OwnerProfileRules.rotatedBounds(400, 200, 90)
        assertEquals(200.0, bounds.width, 0.0)
        assertEquals(400.0, bounds.height, 0.0)

        val crop = OwnerProfileRules.computePixelCrop(
            imageWidth = 400,
            imageHeight = 200,
            rotation = 0,
            zoom = 1f,
            offsetX = 0f,
            offsetY = 0f,
            viewport = 200f
        )
        assertEquals(100.0, crop.x, 0.0)
        assertEquals(0.0, crop.y, 0.0)
        assertEquals(200.0, crop.width, 0.0)
        assertEquals(200.0, crop.height, 0.0)

        val clamped = OwnerProfileRules.clampOffset(
            offsetX = 500f,
            offsetY = -500f,
            zoom = 1f,
            rotation = 0,
            width = 400,
            height = 200,
            viewport = 200f
        )
        assertEquals(0f, clamped.second, 0.0f)
        assertEquals(100f, clamped.first, 0.0f)

        val scaled = OwnerProfileRules.computePixelCrop(
            imageWidth = 400,
            imageHeight = 200,
            rotation = 0,
            zoom = 2f,
            offsetX = 0f,
            offsetY = 0f,
            viewport = 200f
        )
        assertEquals(100.0, scaled.width, 0.0)
        assertEquals(100.0, scaled.height, 0.0)
        assertEquals(150.0, scaled.x, 0.0)
        assertEquals(50.0, scaled.y, 0.0)
    }

    @Test
    fun `server and http error mapping mirrors website apiErrorMessage`() {
        assertEquals(
            OwnerProfileRules.SIGN_IN_REQUIRED,
            OwnerProfileRules.serverErrorMessage(401, "backend message", null)
        )
        assertEquals(
            "You do not have permission to do this, or your shop is not active.",
            OwnerProfileRules.serverErrorMessage(403, "", null)
        )
        assertEquals(
            "Custom forbidden",
            OwnerProfileRules.serverErrorMessage(403, "Custom forbidden", null)
        )
        assertEquals(
            "The shop status changed before this action completed. Refresh and try again.",
            OwnerProfileRules.serverErrorMessage(409, null, null)
        )
        assertEquals(
            "Shop status moved",
            OwnerProfileRules.serverErrorMessage(409, "Shop status moved", null)
        )
        assertEquals(
            "This shop is not active yet. Shop operations are currently blocked.",
            OwnerProfileRules.serverErrorMessage(400, null, "SHOP_NOT_ACTIVE")
        )
        assertEquals(
            "Waiting for review",
            OwnerProfileRules.serverErrorMessage(400, "Waiting for review", "SHOP_NOT_ACTIVE")
        )
        assertEquals(
            "The shop image could not be removed.",
            OwnerProfileRules.serverErrorMessage(500, null, null, "The shop image could not be removed.")
        )
        assertEquals(
            "Backend detail",
            OwnerProfileRules.serverErrorMessage(500, "Backend detail", null, "Fallback")
        )
    }

    @Test
    fun `http 400 field mapping surfaces inline field and coordinate hours errors`() {
        val fieldsMessage =
            "Invalid field(s): name, contactNumber. must not be blank"
        val mapped = OwnerProfileRules.mapServerError(400, fieldsMessage, null)
        assertEquals(fieldsMessage, mapped.fieldErrors.name)
        assertEquals(fieldsMessage, mapped.fieldErrors.contactNumber)
        assertNull(mapped.fieldErrors.address)
        assertNull(mapped.generalError)

        val coords = OwnerProfileRules.mapServerError(
            400,
            "Invalid field(s): latitude, longitude. Latitude must be between -90 and 90.",
            null
        )
        assertEquals(
            "Invalid field(s): latitude, longitude. Latitude must be between -90 and 90.",
            coords.fieldErrors.coordinates
        )
        assertNull(coords.generalError)

        val hours = OwnerProfileRules.mapServerError(
            400,
            "Invalid field(s): openHours. Close time must be after open time.",
            null
        )
        assertEquals(
            "Invalid field(s): openHours. Close time must be after open time.",
            hours.fieldErrors.hours
        )

        val inferredCoords = OwnerProfileRules.mapServerError(
            400,
            "Longitude must be between -180 and 180.",
            null
        )
        assertEquals("Longitude must be between -180 and 180.", inferredCoords.fieldErrors.coordinates)
        assertNull(inferredCoords.generalError)

        val inferredHours = OwnerProfileRules.mapServerError(
            400,
            "Close time must be after open time.",
            null
        )
        assertEquals("Close time must be after open time.", inferredHours.fieldErrors.hours)
        assertNull(inferredHours.generalError)

        val unknown = OwnerProfileRules.mapServerError(400, "Something else is wrong.", null)
        assertEquals("Something else is wrong.", unknown.generalError)
        assertFalse(unknown.fieldErrors.hasErrors)

        val conflict = OwnerProfileRules.mapServerError(409, null, null)
        assertEquals(
            "The shop status changed before this action completed. Refresh and try again.",
            conflict.generalError
        )
        assertEquals(OwnerProfileFieldErrors(), conflict.fieldErrors)
    }

    @Test
    fun `http exception body parsing feeds error and field mapping`() {
        val body = """{"message":"Invalid field(s): address. Shop address must be valid.","code":"VALIDATION_ERROR"}"""
        val http = httpError(400, body)

        val mapped = OwnerProfileRules.mapError(http)
        assertEquals("Invalid field(s): address. Shop address must be valid.", mapped.fieldErrors.address)
        assertNull(mapped.generalError)

        val message = OwnerProfileRules.errorMessage(httpError(400, body), "Fallback")
        assertEquals("Invalid field(s): address. Shop address must be valid.", message)

        val unauthorized = OwnerProfileRules.errorMessage(httpError(401, """{"message":"expired"}"""))
        assertEquals(OwnerProfileRules.SIGN_IN_REQUIRED, unauthorized)

        val fallback = OwnerProfileRules.errorMessage(httpError(503, null), "Image fallback")
        assertEquals("Image fallback", fallback)

        val notActive = OwnerProfileRules.errorMessage(
            httpError(403, """{"message":"Shop suspended","code":"SHOP_NOT_ACTIVE"}""")
        )
        assertEquals("Shop suspended", notActive)

        val nonActiveFallback = OwnerProfileRules.errorMessage(
            httpError(403, """{"code":"SHOP_NOT_ACTIVE"}""")
        )
        assertEquals(OwnerProfileRules.SHOP_NOT_ACTIVE_FALLBACK, nonActiveFallback)
    }

    @Test
    fun `discard actions enumerate leave and refresh`() {
        assertEquals(
            setOf(OwnerProfileDiscardAction.LEAVE, OwnerProfileDiscardAction.REFRESH),
            OwnerProfileDiscardAction.entries.toSet()
        )
    }

    @Test
    fun `field errors report whether any field has an error`() {
        assertFalse(OwnerProfileFieldErrors().hasErrors)
        assertFalse(OwnerProfileFieldErrors(name = "", address = "  ").hasErrors)
        assertTrue(OwnerProfileFieldErrors(coordinates = "bad").hasErrors)
        assertNotNull(OwnerProfileFieldErrors(hours = "bad").hours)
    }
}
