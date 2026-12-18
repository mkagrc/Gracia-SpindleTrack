package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.ApiErrorResponse
import com.example.spindletrack_android.data.api.ProfileResponse
import com.example.spindletrack_android.data.api.ProfileUpdateRequest
import com.example.spindletrack_android.data.api.SessionJson
import com.example.spindletrack_android.data.api.WebsiteApiErrorMapper
import com.example.spindletrack_android.data.profile.CustomerGps
import com.example.spindletrack_android.data.profile.CustomerPasswordRules
import com.example.spindletrack_android.data.profile.CustomerProfileForm
import com.example.spindletrack_android.data.profile.CustomerProfileRules
import com.example.spindletrack_android.data.profile.ResolvedCoordinates
import com.example.spindletrack_android.data.api.ForwardGeocodeDto
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class CustomerProfileRulesTest {

    private fun httpError(status: Int, body: String? = null): HttpException {
        val responseBody = (body ?: "").toResponseBody("application/json".toMediaType())
        return HttpException(Response.error<Any>(status, responseBody))
    }

    private fun errorBody(message: String?, code: String? = null): String {
        val payload = ApiErrorResponse(message = message, code = code)
        return SessionJson.json.encodeToString(ApiErrorResponse.serializer(), payload)
    }

    @Test
    fun `normalizes Philippine mobile numbers like the website`() {
        assertEquals("09171234567", CustomerProfileRules.normalizePhilippineMobile("09171234567"))
        assertEquals("09171234567", CustomerProfileRules.normalizePhilippineMobile("+63 917 123 4567"))
        assertEquals("09171234567", CustomerProfileRules.normalizePhilippineMobile("639171234567"))
        assertEquals("09171234567", CustomerProfileRules.normalizePhilippineMobile("9171234567"))
        assertEquals("09171234567", CustomerProfileRules.normalizePhilippineMobile("0917-123-4567"))
        assertNull(CustomerProfileRules.normalizePhilippineMobile("0917123456"))
        assertNull(CustomerProfileRules.normalizePhilippineMobile("08171234567"))
        assertNull(CustomerProfileRules.normalizePhilippineMobile("not a number"))
        assertNull(CustomerProfileRules.normalizePhilippineMobile(null))
    }

    @Test
    fun `composes and splits customer addresses like the website`() {
        assertEquals(
            "12 Mabini St, Consolacion, Cebu",
            CustomerProfileRules.composeCustomerAddress(" 12 Mabini St ", " Consolacion ", " Cebu ")
        )
        assertEquals(
            "Consolacion, Cebu",
            CustomerProfileRules.composeCustomerAddress("", "Consolacion", "Cebu")
        )
        assertEquals("", CustomerProfileRules.composeCustomerAddress("  ", "", ""))

        assertEquals(
            Triple("12 Mabini St", "Consolacion", "Cebu"),
            CustomerProfileRules.splitCustomerAddress("12 Mabini St, Consolacion, Cebu")
        )
        assertEquals(
            Triple("12 Mabini St, Barangay Poblacion", "", "Cebu"),
            CustomerProfileRules.splitCustomerAddress("12 Mabini St, Barangay Poblacion, Cebu")
        )
        assertEquals(
            Triple("Only Street", "", ""),
            CustomerProfileRules.splitCustomerAddress("Only Street")
        )
        assertEquals(
            Triple("", "", ""),
            CustomerProfileRules.splitCustomerAddress(null)
        )
    }

    @Test
    fun `loads form from profile with session fallback and resets gps fields`() {
        val profile = ProfileResponse(
            fullName = "",
            email = "maria@example.com",
            mobileNumber = "09171234567",
            address = "12 Mabini St, Consolacion, Cebu",
            latitude = 10.3772,
            longitude = 123.9578,
            createdAt = "2026-01-02T03:04:05Z",
            role = "CUSTOMER",
            locationPrecision = "ADDRESS"
        )
        val form = CustomerProfileRules.formFromProfile(profile, "Maria Santos")
        assertEquals("Maria Santos", form.fullName)
        assertEquals("09171234567", form.mobileNumber)
        assertEquals("12 Mabini St", form.street)
        assertEquals("Consolacion", form.municipality)
        assertEquals("Cebu", form.province)
        assertEquals(10.3772, form.latitude!!, 0.0)
        assertEquals(123.9578, form.longitude!!, 0.0)
        assertNull(form.gps)
        assertNull(form.addressAtGps)
    }

    @Test
    fun `formAfterSave falls back to request values when server omits fields`() {
        val request = ProfileUpdateRequest(
            fullName = "Maria Santos",
            mobileNumber = "09171234567",
            address = "12 Mabini St, Consolacion, Cebu",
            latitude = 10.3772,
            longitude = 123.9578,
            locationPrecision = "GPS"
        )
        val coordinates = ResolvedCoordinates(10.3772, 123.9578, "GPS")
        val saved = ProfileResponse(
            fullName = "Maria Santos",
            email = "maria@example.com",
            mobileNumber = null,
            address = null,
            latitude = null,
            longitude = null,
            role = "CUSTOMER"
        )
        val form = CustomerProfileRules.formAfterSave(saved, request, coordinates)
        assertEquals("Maria Santos", form.fullName)
        assertEquals("09171234567", form.mobileNumber)
        assertEquals("12 Mabini St", form.street)
        assertEquals("Consolacion", form.municipality)
        assertEquals("Cebu", form.province)
        assertEquals(10.3772, form.latitude!!, 0.0)
        assertEquals(123.9578, form.longitude!!, 0.0)
        assertNull(form.gps)
        assertNull(form.addressAtGps)
    }

    @Test
    fun `validates profile draft with exact website messages`() {
        assertEquals(
            "Full name is required.",
            CustomerProfileRules.validateProfileDraft("   ", "", "")
        )
        assertEquals(
            "Full name must be 160 characters or fewer.",
            CustomerProfileRules.validateProfileDraft("a".repeat(161), "", "")
        )
        assertEquals(
            "Mobile number is required.",
            CustomerProfileRules.validateProfileDraft("Maria", "", "", requireMobile = true)
        )
        assertEquals(
            "Enter a valid Philippine mobile number (e.g. 09171234567).",
            CustomerProfileRules.validateProfileDraft("Maria", "12345", "")
        )
        assertEquals(
            "Address must be 500 characters or fewer.",
            CustomerProfileRules.validateProfileDraft("Maria", "", "a".repeat(501))
        )
        assertEquals(
            "Address is required.",
            CustomerProfileRules.validateProfileDraft("Maria", "", "", requireAddress = true)
        )
        assertEquals(
            "Choose your location on the map.",
            CustomerProfileRules.validateProfileDraft("Maria", "", "", latitude = 10.0)
        )
        assertEquals(
            "Choose a pin inside the Philippines.",
            CustomerProfileRules.validateProfileDraft(
                "Maria", "", "", latitude = 60.0, longitude = 10.0
            )
        )
        assertNull(
            CustomerProfileRules.validateProfileDraft(
                "Maria", "09171234567", "12 Mabini St, Consolacion, Cebu"
            )
        )
    }

    @Test
    fun `save validation requires street when address fields are filled`() {
        val form = CustomerProfileForm(
            fullName = "Maria Santos",
            mobileNumber = "",
            street = "  ",
            municipality = "Consolacion",
            province = "Cebu"
        )
        assertEquals(
            "Street / Barangay is required.",
            CustomerProfileRules.validateForSave(form)
        )
        assertNull(
            CustomerProfileRules.validateForSave(
                form.copy(street = "12 Mabini St")
            )
        )
    }

    @Test
    fun `builds profile update request with normalized mobile and coordinates`() {
        val form = CustomerProfileForm(
            fullName = "  Maria Santos ",
            mobileNumber = "+63 917 123 4567",
            street = "12 Mabini St",
            municipality = "Consolacion",
            province = "Cebu"
        )
        val request = CustomerProfileRules.buildProfileRequest(
            form,
            ResolvedCoordinates(10.3772, 123.9578, "ADDRESS")
        )
        assertEquals("Maria Santos", request.fullName)
        assertEquals("09171234567", request.mobileNumber)
        assertEquals("12 Mabini St, Consolacion, Cebu", request.address)
        assertEquals(10.3772, request.latitude!!, 0.0)
        assertEquals(123.9578, request.longitude!!, 0.0)
        assertEquals("ADDRESS", request.locationPrecision)
    }

    @Test
    fun `geocode fallbacks match website order and deduplicate queries`() {
        val form = CustomerProfileForm(
            street = "12 Mabini St, Barangay Poblacion",
            municipality = "Consolacion",
            province = "Cebu"
        )
        val attempts = CustomerProfileRules.geocodeFallbacks(form)
        assertEquals(
            listOf("ADDRESS", "BARANGAY", "CITY"),
            attempts.map { it.locationPrecision }
        )
        assertEquals("12 Mabini St, Barangay Poblacion, Consolacion, Cebu", attempts[0].query)
        assertEquals("Barangay Poblacion, Consolacion, Cebu", attempts[1].query)
        assertEquals("Consolacion, Cebu", attempts[2].query)

        val noStreet = CustomerProfileForm(
            street = "",
            municipality = "Consolacion",
            province = "Cebu"
        )
        val deduped = CustomerProfileRules.geocodeFallbacks(noStreet)
        assertEquals(1, deduped.size)
        assertEquals("Consolacion, Cebu", deduped[0].query)
        assertEquals("ADDRESS", deduped[0].locationPrecision)
    }

    @Test
    fun `resolves coordinates using gps first then geocode fallbacks`() = runTest {
        val gpsForm = CustomerProfileForm(
            street = "12 Mabini St",
            municipality = "Consolacion",
            province = "Cebu",
            gps = CustomerGps(10.1234567, 123.7654321),
            addressAtGps = "12 Mabini St, Consolacion, Cebu"
        )
        var geocodeCalls = 0
        val gpsResult = CustomerProfileRules.resolveProfileCoordinates(
            gpsForm,
            "12 Mabini St, Consolacion, Cebu"
        ) {
            geocodeCalls++
            ForwardGeocodeDto(latitude = 1.0, longitude = 2.0, displayName = "ignored")
        }
        assertEquals(0, geocodeCalls)
        assertEquals(ResolvedCoordinates(10.1234567, 123.7654321, "GPS"), gpsResult)

        val editedForm = gpsForm.copy(street = "99 New St")
        val editedResult = CustomerProfileRules.resolveProfileCoordinates(
            editedForm,
            "99 New St, Consolacion, Cebu"
        ) { query ->
            if (query.startsWith("99 New St")) {
                ForwardGeocodeDto(latitude = 10.4, longitude = 123.9, displayName = "address")
            } else {
                null
            }
        }
        assertEquals(ResolvedCoordinates(10.4, 123.9, "ADDRESS"), editedResult)

        val barangayForm = CustomerProfileForm(
            street = "12 Mabini St, Barangay Poblacion",
            municipality = "Consolacion",
            province = "Cebu"
        )
        val barangayResult = CustomerProfileRules.resolveProfileCoordinates(barangayForm) { query ->
            if (query.startsWith("Barangay Poblacion")) {
                ForwardGeocodeDto(latitude = 10.5, longitude = 124.0, displayName = "brgy")
            } else {
                null
            }
        }
        assertEquals(ResolvedCoordinates(10.5, 124.0, "BARANGAY"), barangayResult)

        var cityCalls = 0
        val noneResult = CustomerProfileRules.resolveProfileCoordinates(barangayForm) {
            cityCalls++
            throw IllegalStateException("network")
        }
        assertEquals(3, cityCalls)
        assertEquals(ResolvedCoordinates(null, null, "NONE"), noneResult)

        val emptyResult = CustomerProfileRules.resolveProfileCoordinates(
            CustomerProfileForm(street = "", municipality = "", province = "")
        ) {
            throw AssertionError("should not geocode an empty address")
        }
        assertEquals(ResolvedCoordinates(null, null, "NONE"), emptyResult)
    }

    @Test
    fun `save toast uses approximate note only for city or none with an address`() {
        assertEquals(
            CustomerProfileRules.PROFILE_SAVED_APPROXIMATE_MESSAGE,
            CustomerProfileRules.saveToastMessage("12 Mabini St, Consolacion, Cebu", ResolvedCoordinates(1.0, 2.0, "CITY"))
        )
        assertEquals(
            CustomerProfileRules.PROFILE_SAVED_APPROXIMATE_MESSAGE,
            CustomerProfileRules.saveToastMessage("12 Mabini St, Consolacion, Cebu", ResolvedCoordinates(null, null, "NONE"))
        )
        assertEquals(
            CustomerProfileRules.PROFILE_SAVED_MESSAGE,
            CustomerProfileRules.saveToastMessage("12 Mabini St, Consolacion, Cebu", ResolvedCoordinates(1.0, 2.0, "ADDRESS"))
        )
        assertEquals(
            CustomerProfileRules.PROFILE_SAVED_MESSAGE,
            CustomerProfileRules.saveToastMessage("", ResolvedCoordinates(null, null, "NONE"))
        )
    }

    @Test
    fun `account request labels and recent login window match website`() {
        assertEquals("Account deletion", CustomerProfileRules.requestTypeLabel("DELETE"))
        assertEquals("Account request", CustomerProfileRules.requestTypeLabel("OTHER"))
        assertEquals("Awaiting review", CustomerProfileRules.requestStatusLabel("PENDING"))
        assertEquals("Approved", CustomerProfileRules.requestStatusLabel("APPROVED"))
        assertEquals("Rejected", CustomerProfileRules.requestStatusLabel("REJECTED"))
        assertEquals("Unknown", CustomerProfileRules.requestStatusLabel(null))
        assertEquals("MANUAL", CustomerProfileRules.requestStatusLabel("MANUAL"))

        val now = 1_000_000L
        val window = CustomerProfileRules.RECENT_LOGIN_WINDOW_MS
        assertTrue(CustomerProfileRules.isRecentLogin(now - window, now))
        assertFalse(CustomerProfileRules.isRecentLogin(now - window - 1, now))
        assertFalse(CustomerProfileRules.isRecentLogin(null, now))
        assertFalse(CustomerProfileRules.isRecentLogin(now + 1, now))
    }

    @Test
    fun `display date formatters match website patterns and fallback`() {
        assertEquals(
            "December 19, 2026",
            CustomerProfileRules.formatDisplayDate("2026-12-19T10:00:00")
        )
        assertEquals(
            "Dec 19, 2026, 10:15 AM",
            CustomerProfileRules.formatDisplayDateTime("2026-12-19T10:15:00")
        )
        assertEquals("Not available", CustomerProfileRules.formatDisplayDate(null))
        assertEquals("Not available", CustomerProfileRules.formatDisplayDateTime("not-a-date"))
    }

    @Test
    fun `profile error messages mirror website apiErrorMessage and auth fallbacks`() {
        assertEquals(
            "Enter a valid Philippine mobile number (e.g. 09171234567).",
            CustomerProfileRules.profileErrorMessage(
                httpError(400, errorBody("Enter a valid Philippine mobile number (e.g. 09171234567).")),
                CustomerProfileRules.PROFILE_UPDATE_FALLBACK
            )
        )
        assertEquals(
            WebsiteApiErrorMapper.SIGN_IN_REQUIRED,
            CustomerProfileRules.profileErrorMessage(
                httpError(401, errorBody("Unauthorized")),
                CustomerProfileRules.PROFILE_UPDATE_FALLBACK
            )
        )
        assertEquals(
            CustomerProfileRules.PROFILE_LOAD_FALLBACK,
            CustomerProfileRules.profileErrorMessage(
                httpError(500),
                CustomerProfileRules.PROFILE_LOAD_FALLBACK
            )
        )
        assertEquals(
            "This shop is not active yet. Shop operations are currently blocked.",
            WebsiteApiErrorMapper.serverErrorMessage(
                status = 409,
                backendMessage = null,
                code = "SHOP_NOT_ACTIVE"
            )
        )
        assertEquals(
            "You do not have permission to do this, or your shop is not active.",
            WebsiteApiErrorMapper.serverErrorMessage(403, null, null)
        )
        assertEquals(
            "The shop status changed before this action completed. Refresh and try again.",
            WebsiteApiErrorMapper.serverErrorMessage(409, null, null)
        )
        assertEquals(
            CustomerPasswordRules.PASSWORD_UPDATED_MESSAGE,
            "Your password was updated."
        )
    }
}
