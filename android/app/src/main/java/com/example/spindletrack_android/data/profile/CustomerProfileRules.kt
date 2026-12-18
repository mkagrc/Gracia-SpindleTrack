package com.example.spindletrack_android.data.profile

import com.example.spindletrack_android.data.api.ForwardGeocodeDto
import com.example.spindletrack_android.data.api.ProfileResponse
import com.example.spindletrack_android.data.api.ProfileUpdateRequest
import com.example.spindletrack_android.data.api.WebsiteApiErrorMapper
import com.example.spindletrack_android.data.shops.CebuMunicipalities
import com.example.spindletrack_android.data.shops.ShopRules
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Date
import java.util.Locale

data class CustomerGps(val latitude: Double, val longitude: Double)

data class CustomerProfileForm(
    val fullName: String = "",
    val mobileNumber: String = "",
    val street: String = "",
    val municipality: String = "",
    val province: String = "Cebu",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val gps: CustomerGps? = null,
    val addressAtGps: String? = null
)

data class ResolvedCoordinates(
    val latitude: Double?,
    val longitude: Double?,
    val locationPrecision: String
)

data class GeocodeAttempt(val query: String, val locationPrecision: String)

/**
 * Pure customer profile/address rules mirrored from
 * frontend/src/shared/utils/{customerAddress,profileDraft,philippineMobile,accountRequest}.js
 * and frontend/src/shared/components/ProfilePage.jsx.
 */
object CustomerProfileRules {
    const val DEFAULT_PROVINCE = "Cebu"
    const val APPROXIMATE_LOCATION_NOTE =
        "We couldn't pin your exact street. Use your current location for better directions."
    const val GPS_DENIED_MESSAGE = "Location permission was denied. Type your address instead."
    const val GPS_FAILED_MESSAGE = "Your location could not be determined. Type your address instead."
    const val GPS_REQUESTING_MESSAGE = "Requesting your location…"
    const val GPS_FILLED_MESSAGE = "Address filled from your location. You can still edit it."
    const val GPS_CAPTURED_MESSAGE =
        "Location captured. Type your address so directions can be found when you save."
    const val PHILIPPINE_MOBILE_MESSAGE =
        "Enter a valid Philippine mobile number (e.g. 09171234567)."

    const val PROFILE_LOAD_FALLBACK = "Your profile could not be loaded."
    const val PROFILE_UPDATE_FALLBACK = "Your profile could not be updated."
    const val FULL_NAME_REQUIRED = "Full name is required."
    const val FULL_NAME_TOO_LONG = "Full name must be 160 characters or fewer."
    const val STREET_REQUIRED = "Street / Barangay is required."
    const val ADDRESS_TOO_LONG = "Address must be 500 characters or fewer."
    const val ACCOUNT_REQUEST_FALLBACK = "The account request could not be submitted."
    const val ACCOUNT_REQUEST_SUCCESS =
        "Deletion request submitted. A platform administrator will review it."
    const val ACCOUNT_REQUEST_MESSAGE =
        "Your account will be permanently deleted. Orders, payments and history are kept but no longer linked to you. This cannot be undone."
    const val ACCOUNT_REQUEST_BLOCKED_MESSAGE =
        "For your security, sign out and sign in again before deleting your account."
    const val ACCOUNT_REQUEST_STALE_NOTICE =
        "You signed in a while ago. Sign out and sign in again, then retry the deletion request."
    const val ACCOUNT_REQUEST_RECENT_NOTICE =
        "You signed in recently, so no password re-entry is needed."
    const val ACCOUNT_REQUEST_PASSWORD_REQUIRED = "Enter your password to continue."
    const val RECENT_LOGIN_WINDOW_MS = 10 * 60 * 1000L
    const val NOT_AVAILABLE = "Not available"
    const val PROFILE_SAVED_MESSAGE = "Profile updated."
    const val PROFILE_SAVED_APPROXIMATE_MESSAGE = "Profile updated. $APPROXIMATE_LOCATION_NOTE"

    const val MAX_FULL_NAME_LENGTH = 160
    const val MAX_MOBILE_LENGTH = 32
    const val MAX_STREET_LENGTH = 160
    const val MAX_PROVINCE_LENGTH = 160
    const val MAX_ADDRESS_LENGTH = 500
    const val MAX_REASON_LENGTH = 500

    private val mobilePattern = Regex("^09\\d{9}$")

    val municipalityOptionsBase: List<String> = CebuMunicipalities.NAMES

    fun initialState(): CustomerProfileForm = CustomerProfileForm()

    fun prettyRole(rawRole: String?): String {
        val source = rawRole?.trim().takeIf { !it.isNullOrEmpty() } ?: "Account"
        return source.replace('_', ' ')
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { it.uppercaseChar() }
            }
            .ifEmpty { "Account" }
    }

    fun roleEyebrow(role: String?): String = when (role?.trim()) {
        "PLATFORM_ADMIN" -> "Platform administration"
        "OWNER" -> "Owner workspace"
        "STAFF" -> "Staff workspace"
        "CUSTOMER" -> "Customer account"
        else -> "Your account"
    }

    fun normalizePhilippineMobile(value: String?): String? {
        var digits = value.orEmpty().filter { it.isDigit() }
        if (digits.startsWith("63") && digits.length == 12) {
            digits = digits.substring(2)
        } else if (digits.startsWith("63") && digits.length == 11) {
            digits = "0" + digits.substring(2)
        }
        if (!digits.startsWith("0") && digits.length == 10) {
            digits = "0$digits"
        }
        return digits.takeIf { mobilePattern.matches(it) }
    }

    fun composeCustomerAddress(
        street: String = "",
        municipality: String = "",
        province: String = ""
    ): String = listOf(street, municipality, province)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString(", ")

    fun composeCustomerAddress(form: CustomerProfileForm): String =
        composeCustomerAddress(form.street, form.municipality, form.province)

    fun splitCustomerAddress(address: String?): Triple<String, String, String> {
        val parts = address.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return Triple("", "", "")
        val province = if (parts.size > 1) parts.last() else ""
        val candidate = if (parts.size > 2) parts[parts.size - 2] else ""
        val municipality = if (candidate in CebuMunicipalities.NAMES) candidate else ""
        val streetCount = parts.size - (if (municipality.isNotEmpty()) 2 else if (province.isNotEmpty()) 1 else 0)
        val street = parts.take(streetCount).joinToString(", ")
        return Triple(street, municipality, province)
    }

    fun formFromProfile(
        profile: ProfileResponse?,
        sessionFullName: String? = null
    ): CustomerProfileForm {
        val address = splitCustomerAddress(profile?.address)
        return CustomerProfileForm(
            fullName = profile?.fullName?.takeIf { it.isNotBlank() }
                ?: sessionFullName.orEmpty(),
            mobileNumber = profile?.mobileNumber.orEmpty(),
            street = address.first,
            municipality = address.second,
            province = address.third,
            latitude = profile?.latitude,
            longitude = profile?.longitude,
            gps = null,
            addressAtGps = null
        )
    }

    fun formAfterSave(
        saved: ProfileResponse,
        fallbackRequest: ProfileUpdateRequest,
        fallbackCoordinates: ResolvedCoordinates
    ): CustomerProfileForm {
        val address = splitCustomerAddress(saved.address ?: fallbackRequest.address)
        return CustomerProfileForm(
            fullName = saved.fullName.takeIf { it.isNotBlank() } ?: fallbackRequest.fullName,
            mobileNumber = saved.mobileNumber ?: fallbackRequest.mobileNumber.orEmpty(),
            street = address.first,
            municipality = address.second,
            province = address.third,
            latitude = saved.latitude ?: fallbackCoordinates.latitude,
            longitude = saved.longitude ?: fallbackCoordinates.longitude,
            gps = null,
            addressAtGps = null
        )
    }

    fun gpsAddressFields(result: Any?): Pair<String, String> {
        val dto = result as? com.example.spindletrack_android.data.api.ReverseGeocodeDto ?: return "" to ""
        return dto.municipality.orEmpty().trim() to dto.province.orEmpty().trim()
    }

    fun gpsFailureMessage(permissionDenied: Boolean): String =
        if (permissionDenied) GPS_DENIED_MESSAGE else GPS_FAILED_MESSAGE

    fun geocodeFallbacks(form: CustomerProfileForm): List<GeocodeAttempt> {
        val street = form.street.trim()
        val full = composeCustomerAddress(form.street, form.municipality, form.province)
        val parts = street.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val barangay = if (parts.size > 1) parts.last() else ""
        val attempts = mutableListOf(GeocodeAttempt(full, "ADDRESS"))
        if (barangay.isNotEmpty()) {
            attempts += GeocodeAttempt(
                composeCustomerAddress(barangay, form.municipality, form.province),
                "BARANGAY"
            )
        }
        attempts += GeocodeAttempt(
            composeCustomerAddress("", form.municipality, form.province),
            "CITY"
        )
        val seen = mutableSetOf<String>()
        return attempts.filter { attempt ->
            val key = attempt.query.lowercase(Locale.ROOT)
            if (attempt.query.isEmpty() || !seen.add(key)) false else true
        }
    }

    fun validateProfileDraft(
        fullName: String,
        mobileNumber: String,
        address: String,
        latitude: Double? = null,
        longitude: Double? = null,
        requireMobile: Boolean = false,
        requireAddress: Boolean = false
    ): String? {
        val name = fullName.trim()
        if (name.isEmpty()) return FULL_NAME_REQUIRED
        if (name.length > MAX_FULL_NAME_LENGTH) return FULL_NAME_TOO_LONG

        val mobile = mobileNumber.trim()
        if (requireMobile && mobile.isEmpty()) return "Mobile number is required."
        if (mobile.isNotEmpty() && normalizePhilippineMobile(mobile) == null) {
            return PHILIPPINE_MOBILE_MESSAGE
        }

        val trimmedAddress = address.trim()
        if (trimmedAddress.length > MAX_ADDRESS_LENGTH) return ADDRESS_TOO_LONG
        if (requireAddress && trimmedAddress.isEmpty()) return "Address is required."

        val hasLat = latitude != null && latitude.isFinite()
        val hasLng = longitude != null && longitude.isFinite()
        if (hasLat != hasLng) return "Choose your location on the map."
        if (hasLat && !ShopRules.isValidPhCoordinate(latitude, longitude)) {
            return "Choose a pin inside the Philippines."
        }
        return null
    }

    fun validateForSave(form: CustomerProfileForm): String? {
        val fullName = form.fullName.trim()
        val address = composeCustomerAddress(form)
        val mobileNumber = if (form.mobileNumber.trim().isNotEmpty()) {
            normalizePhilippineMobile(form.mobileNumber).orEmpty()
        } else {
            ""
        }
        val validation = validateProfileDraft(
            fullName = fullName,
            mobileNumber = mobileNumber,
            address = address
        )
        if (validation != null) return validation
        if (address.isNotEmpty() && form.street.trim().isEmpty()) return STREET_REQUIRED
        return null
    }

    fun buildProfileRequest(
        form: CustomerProfileForm,
        coordinates: ResolvedCoordinates
    ): ProfileUpdateRequest = ProfileUpdateRequest(
        fullName = form.fullName.trim(),
        mobileNumber = if (form.mobileNumber.trim().isNotEmpty()) {
            normalizePhilippineMobile(form.mobileNumber).orEmpty()
        } else {
            ""
        },
        address = composeCustomerAddress(form),
        latitude = coordinates.latitude,
        longitude = coordinates.longitude,
        locationPrecision = coordinates.locationPrecision
    )

    fun usesGpsCoordinates(form: CustomerProfileForm, composedAddress: String): Boolean {
        val composed = composedAddress.trim().ifEmpty { composeCustomerAddress(form) }
        val gps = form.gps ?: return false
        val addressAtGps = form.addressAtGps ?: return false
        return composed.isNotEmpty() && composed == addressAtGps.trim()
    }

    suspend fun resolveProfileCoordinates(
        form: CustomerProfileForm,
        address: String = composeCustomerAddress(form),
        geocode: suspend (String) -> ForwardGeocodeDto?
    ): ResolvedCoordinates {
        val composed = address.trim().ifEmpty { composeCustomerAddress(form) }
        if (usesGpsCoordinates(form.copy(gps = form.gps), composed)) {
            val gps = form.gps!!
            return ResolvedCoordinates(gps.latitude, gps.longitude, "GPS")
        }
        if (composed.isNotEmpty()) {
            for (attempt in geocodeFallbacks(form)) {
                val result = runCatching { geocode(attempt.query) }.getOrNull()
                if (result?.latitude != null && result.longitude != null) {
                    return ResolvedCoordinates(
                        result.latitude,
                        result.longitude,
                        attempt.locationPrecision
                    )
                }
            }
        }
        return ResolvedCoordinates(null, null, "NONE")
    }

    fun approximateSaveMessage(coordinates: ResolvedCoordinates): String =
        if (coordinates.locationPrecision == "CITY" || coordinates.locationPrecision == "NONE") {
            PROFILE_SAVED_APPROXIMATE_MESSAGE
        } else {
            PROFILE_SAVED_MESSAGE
        }

    fun isApproximateLocation(address: String, coordinates: ResolvedCoordinates): Boolean =
        address.isNotEmpty() &&
            (coordinates.locationPrecision == "CITY" || coordinates.locationPrecision == "NONE")

    fun saveToastMessage(address: String, coordinates: ResolvedCoordinates): String =
        if (isApproximateLocation(address, coordinates)) {
            PROFILE_SAVED_APPROXIMATE_MESSAGE
        } else {
            PROFILE_SAVED_MESSAGE
        }

    fun municipalityOptions(current: String): List<String> =
        if (current.isNotEmpty() && current !in CebuMunicipalities.NAMES) {
            listOf(current) + CebuMunicipalities.NAMES
        } else {
            CebuMunicipalities.NAMES
        }

    fun clampReasonInput(value: String): String = value.take(MAX_REASON_LENGTH)

    fun requestTypeLabel(type: String?): String =
        if (type == "DELETE") "Account deletion" else "Account request"

    fun requestStatusLabel(status: String?): String = when (status) {
        "PENDING" -> "Awaiting review"
        "APPROVED" -> "Approved"
        "REJECTED" -> "Rejected"
        else -> status?.takeIf { it.isNotBlank() } ?: "Unknown"
    }

    fun isRecentLogin(lastSignInMs: Long?, nowMs: Long): Boolean {
        if (lastSignInMs == null || lastSignInMs <= 0L) return false
        val age = nowMs - lastSignInMs
        return age in 0..RECENT_LOGIN_WINDOW_MS
    }

    fun formatDisplayDate(raw: String?): String {
        val millis = parseMillis(raw) ?: return NOT_AVAILABLE
        return SimpleDateFormat("MMMM d, yyyy", Locale.US).format(Date(millis))
    }

    fun formatDisplayDateTime(raw: String?): String {
        val millis = parseMillis(raw) ?: return NOT_AVAILABLE
        return SimpleDateFormat("MMM d, yyyy, h:mm a", Locale.US).format(Date(millis))
    }

    fun formatDisplayDateFromMillis(millis: Long?): String {
        val value = millis?.takeIf { it > 0L } ?: return NOT_AVAILABLE
        return SimpleDateFormat("MMMM d, yyyy", Locale.US).format(Date(value))
    }

    fun formatDisplayDateTimeFromMillis(millis: Long?): String {
        val value = millis?.takeIf { it > 0L } ?: return NOT_AVAILABLE
        return SimpleDateFormat("MMM d, yyyy, h:mm a", Locale.US).format(Date(value))
    }

    private fun parseMillis(raw: String?): Long? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { Instant.parse(value).toEpochMilli() }.getOrNull()
            ?: runCatching {
                OffsetDateTime.parse(value).toInstant().toEpochMilli()
            }.getOrNull()
            ?: runCatching {
                LocalDateTime.parse(value)
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli()
            }.getOrNull()
    }

    fun profileErrorMessage(error: Throwable, fallback: String): String =
        WebsiteApiErrorMapper.message(error, fallback)
}
