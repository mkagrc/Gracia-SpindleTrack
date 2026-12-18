package com.example.spindletrack_android.data.owner

import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.data.api.ApiErrorResponse
import com.example.spindletrack_android.data.api.OpenHoursEntryDto
import com.example.spindletrack_android.data.api.SessionJson
import com.example.spindletrack_android.data.api.ShopProfileDto
import com.example.spindletrack_android.data.api.ShopProfileUpdateRequest
import com.example.spindletrack_android.data.shops.ShopRules
import retrofit2.HttpException
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class ShopProfileForm(
    val name: String = "",
    val address: String = "",
    val municipality: String = "",
    val province: String = "Cebu",
    val contactNumber: String = "",
    val latitude: String = "",
    val longitude: String = ""
)

data class WeekdayHours(
    val day: Int,
    val label: String,
    val closed: Boolean = true,
    val open: String = "08:00",
    val close: String = "17:00"
)

data class OwnerProfileSnapshot(
    val form: ShopProfileForm = ShopProfileForm(),
    val hours: List<WeekdayHours> = OwnerProfileRules.defaultSchedule(),
    val hoursConfigured: Boolean = false
)

data class OwnerProfileFieldErrors(
    val name: String? = null,
    val address: String? = null,
    val contactNumber: String? = null,
    val municipality: String? = null,
    val province: String? = null,
    val coordinates: String? = null,
    val hours: String? = null
) {
    val hasErrors: Boolean
        get() = listOf(name, address, contactNumber, municipality, province, coordinates, hours)
            .any { !it.isNullOrBlank() }
}

data class OwnerProfileSaveValidation(
    val payload: ShopProfileUpdateRequest? = null,
    val fieldErrors: OwnerProfileFieldErrors = OwnerProfileFieldErrors()
) {
    val isValid: Boolean get() = payload != null && !fieldErrors.hasErrors
}

data class OwnerProfileErrorMapping(
    val fieldErrors: OwnerProfileFieldErrors = OwnerProfileFieldErrors(),
    val generalError: String? = null
)

enum class OwnerProfileDiscardAction {
    LEAVE,
    REFRESH
}

data class OwnerProfilePendingImage(
    val bytes: ByteArray,
    val name: String,
    val mimeType: String
)

data class OwnerProfileCropSource(
    val bytes: ByteArray,
    val name: String
)

data class RotatedBounds(val width: Double, val height: Double)

data class CropRect(val x: Double, val y: Double, val width: Double, val height: Double)

object OwnerProfileRules {

    const val DEFAULT_PROVINCE = "Cebu"
    const val MAX_IMAGE_BYTES = 2 * 1024 * 1024
    const val MAX_NAME_LENGTH = 160
    const val MAX_ADDRESS_LENGTH = 500
    const val MIN_CONTACT_LENGTH = 7
    const val MAX_CONTACT_LENGTH = 32
    const val MAX_PROVINCE_LENGTH = 160
    const val MIN_LAT = 4.5
    const val MAX_LAT = 21.5
    const val MIN_LNG = 116.0
    const val MAX_LNG = 127.0
    const val VIEWPORT_DP = 260f
    const val CROP_OUTPUT_SIZE = 512

    const val DEFAULT_ACTION_ERROR = "The request could not be completed. Please try again."
    const val SIGN_IN_REQUIRED = "Your sign-in session has expired or is invalid. Sign in again to continue."
    const val FORBIDDEN_FALLBACK = "You do not have permission to do this, or your shop is not active."
    const val CONFLICT_FALLBACK = "The shop status changed before this action completed. Refresh and try again."
    const val SHOP_NOT_ACTIVE_FALLBACK = "This shop is not active yet. Shop operations are currently blocked."

    const val COORDINATE_PAIR_MESSAGE = "Enter both latitude and longitude, or leave both empty."
    const val SWAPPED_COORDINATES_MESSAGE =
        "Latitude and longitude look swapped. Latitude must be between 4.5 and 21.5, longitude between 116 and 127."
    const val PREVIEW_SWAPPED_MESSAGE =
        "Latitude and longitude look swapped. Latitude must be 4.5 to 21.5 and longitude 116 to 127."
    const val SAVE_OUTSIDE_PH_MESSAGE =
        "Shop coordinates must be inside the Philippines (latitude 4.5 to 21.5, longitude 116 to 127)."
    const val PREVIEW_OUTSIDE_PH_MESSAGE =
        "These coordinates are outside the Philippines (latitude 4.5 to 21.5, longitude 116 to 127)."

    const val IMAGE_TOO_LARGE_MESSAGE = "The shop image must be 2 MB or smaller."
    const val IMAGE_TYPE_MESSAGE = "Choose a JPG, PNG, or WebP image."
    const val IMAGE_LOAD_ERROR = "The image could not be loaded."
    const val IMAGE_CROP_ERROR = "The image could not be cropped."
    const val IMAGE_CROP_TOO_LARGE_MESSAGE = "The cropped image is still too large. Try a smaller photo."
    const val CURRENT_IMAGE_NAME = "Current shop image"
    const val IMAGE_REMOVE_ERROR = "The shop image could not be removed."
    const val IMAGE_UPLOAD_ERROR = "The shop profile was saved, but the shop image could not be uploaded."
    const val IMAGE_REMOVED_NOTICE = "Shop image removed."
    const val PROFILE_SAVED_NOTICE = "Shop profile updated."

    const val MUNICIPALITY_REQUIRED_MESSAGE = "Choose a municipality or city."
    const val HOURS_ROW_INVALID_MESSAGE = "Closing time must be after opening time."

    val DAY_LABELS = listOf(
        "Monday",
        "Tuesday",
        "Wednesday",
        "Thursday",
        "Friday",
        "Saturday",
        "Sunday"
    )

    val CEBU_MUNICIPALITIES = listOf(
        "Consolacion",
        "Liloan",
        "Mandaue",
        "Lapu-Lapu",
        "Cebu City",
        "Talisay",
        "Compostela",
        "Danao",
        "Alcantara",
        "Alcoy",
        "Alegria",
        "Aloguinsan",
        "Argao",
        "Asturias",
        "Badian",
        "Balamban",
        "Bantayan",
        "Barili",
        "Bogo",
        "Boljoon",
        "Borbon",
        "Carcar",
        "Carmen",
        "Catmon",
        "Cordova",
        "Daanbantayan",
        "Dumanjug",
        "Ginatilan",
        "Madridejos",
        "Malabuyoc",
        "Medellin",
        "Minglanilla",
        "Moalboal",
        "Naga",
        "Oslob",
        "Pilar",
        "Pinamungahan",
        "Poro",
        "Ronda",
        "Samboan",
        "San Fernando",
        "San Francisco",
        "San Remigio",
        "Santa Fe",
        "Santander",
        "Sibonga",
        "Sogod",
        "Tabogon",
        "Tabuelan",
        "Tuburan",
        "Tudela"
    )

    private val supportedImageTypes = setOf("image/jpeg", "image/png", "image/webp")
    private val supportedImageName = Regex("(?i)\\.(jpe?g|png|webp)$")
    private val timePattern = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")

    fun defaultSchedule(): List<WeekdayHours> = normalizeSchedule(null)

    fun normalizeSchedule(openHours: List<OpenHoursEntryDto>?): List<WeekdayHours> {
        val rows = openHours.orEmpty()
        val byDay = rows.mapNotNull { row ->
            val day = row.day ?: return@mapNotNull null
            if (day !in 0..6) return@mapNotNull null
            day to row
        }.toMap()
        return DAY_LABELS.mapIndexed { day, label ->
            val row = byDay[day]
            if (row == null) {
                WeekdayHours(day = day, label = label)
            } else {
                WeekdayHours(
                    day = day,
                    label = label,
                    closed = row.closed == true,
                    open = row.open?.takeIf { it.isNotEmpty() } ?: "08:00",
                    close = row.close?.takeIf { it.isNotEmpty() } ?: "17:00"
                )
            }
        }
    }

    fun municipalityFromAddress(address: String?): String {
        val haystack = address.orEmpty().lowercase(Locale.ROOT)
        if (haystack.isEmpty()) return ""
        return CEBU_MUNICIPALITIES.firstOrNull { name ->
            haystack.contains(name.lowercase(Locale.ROOT))
        }.orEmpty()
    }

    fun formFromProfile(profile: ShopProfileDto): ShopProfileForm = ShopProfileForm(
        name = profile.name.orEmpty(),
        address = profile.address.orEmpty(),
        municipality = profile.municipality?.takeIf { it.isNotEmpty() }
            ?: municipalityFromAddress(profile.address),
        province = profile.province?.takeIf { it.isNotEmpty() } ?: DEFAULT_PROVINCE,
        contactNumber = profile.contactNumber.orEmpty(),
        latitude = profile.latitude?.let(ShopRules::plainCoordinate).orEmpty(),
        longitude = profile.longitude?.let(ShopRules::plainCoordinate).orEmpty()
    )

    /** Website save handler does not infer municipality from the address. */
    fun formFromSavedProfile(profile: ShopProfileDto): ShopProfileForm = ShopProfileForm(
        name = profile.name.orEmpty(),
        address = profile.address.orEmpty(),
        municipality = profile.municipality.orEmpty(),
        province = profile.province?.takeIf { it.isNotEmpty() } ?: DEFAULT_PROVINCE,
        contactNumber = profile.contactNumber.orEmpty(),
        latitude = profile.latitude?.let(ShopRules::plainCoordinate).orEmpty(),
        longitude = profile.longitude?.let(ShopRules::plainCoordinate).orEmpty()
    )

    fun snapshot(
        form: ShopProfileForm,
        hours: List<WeekdayHours>,
        hoursConfigured: Boolean
    ): OwnerProfileSnapshot = OwnerProfileSnapshot(form, hours, hoursConfigured)

    fun isDirty(
        form: ShopProfileForm,
        hours: List<WeekdayHours>,
        hoursConfigured: Boolean,
        hasPendingImage: Boolean,
        baseline: OwnerProfileSnapshot
    ): Boolean = hasPendingImage ||
        form != baseline.form ||
        hours != baseline.hours ||
        hoursConfigured != baseline.hoursConfigured

    fun municipalityOptions(current: String): List<String> =
        if (current.isNotEmpty() && current !in CEBU_MUNICIPALITIES) {
            listOf(current) + CEBU_MUNICIPALITIES
        } else {
            CEBU_MUNICIPALITIES
        }

    fun toggleDay(hours: List<WeekdayHours>, day: Int): List<WeekdayHours> =
        hours.map { row -> if (row.day == day) row.copy(closed = !row.closed) else row }

    fun setTime(
        hours: List<WeekdayHours>,
        day: Int,
        opening: Boolean,
        value: String
    ): List<WeekdayHours> = hours.map { row ->
        if (row.day != day) row
        else if (opening) row.copy(open = value) else row.copy(close = value)
    }

    fun copyToAllDays(hours: List<WeekdayHours>): List<WeekdayHours> {
        val template = hours.firstOrNull { !it.closed } ?: hours.first()
        return hours.map {
            it.copy(closed = false, open = template.open, close = template.close)
        }
    }

    fun openAllDay(hours: List<WeekdayHours>): List<WeekdayHours> =
        hours.map { it.copy(closed = false, open = "00:00", close = "23:59") }

    fun clearHours(): List<WeekdayHours> = normalizeSchedule(null)

    fun isValidTime(value: String): Boolean = timePattern.matches(value)

    fun isRowInvalid(row: WeekdayHours, hoursConfigured: Boolean): Boolean =
        rowErrorMessage(row, hoursConfigured) != null

    fun rowErrorMessage(row: WeekdayHours, hoursConfigured: Boolean): String? {
        if (!hoursConfigured || row.closed) return null
        if (row.open.isEmpty() || row.close.isEmpty()) return null
        return if (!isValidTime(row.open) || !isValidTime(row.close) || row.close <= row.open) {
            HOURS_ROW_INVALID_MESSAGE
        } else {
            null
        }
    }

    fun invalidHourRow(hours: List<WeekdayHours>, hoursConfigured: Boolean): WeekdayHours? {
        if (!hoursConfigured) return null
        return hours.firstOrNull { row ->
            !row.closed && (
                row.open.isEmpty() ||
                    row.close.isEmpty() ||
                    !isValidTime(row.open) ||
                    !isValidTime(row.close) ||
                    row.close <= row.open
                )
        }
    }

    fun hoursSaveError(hours: List<WeekdayHours>, hoursConfigured: Boolean): String? {
        val invalid = invalidHourRow(hours, hoursConfigured) ?: return null
        return "On ${invalid.label}, the closing time must be after the opening time."
    }

    fun parseCoordinate(raw: String): Double? = raw.trim().toDoubleOrNull()

    fun previewLatitude(form: ShopProfileForm): Double? = parseCoordinate(form.latitude)

    fun previewLongitude(form: ShopProfileForm): Double? = parseCoordinate(form.longitude)

    fun bothCoordinatesTyped(form: ShopProfileForm): Boolean =
        form.latitude.trim().isNotEmpty() && form.longitude.trim().isNotEmpty()

    fun coordsValid(form: ShopProfileForm): Boolean =
        bothCoordinatesTyped(form) &&
            ShopRules.isValidPhCoordinate(previewLatitude(form), previewLongitude(form))

    fun coordinateMessage(form: ShopProfileForm): String {
        val latText = form.latitude.trim()
        val lngText = form.longitude.trim()
        val bothTyped = latText.isNotEmpty() && lngText.isNotEmpty()
        val lat = latText.toDoubleOrNull()
        val lng = lngText.toDoubleOrNull()
        val valid = bothTyped && ShopRules.isValidPhCoordinate(lat, lng)
        val issue = if (bothTyped && !valid) ShopRules.phCoordinateIssue(lat, lng) else null
        return when {
            issue == "swapped" -> PREVIEW_SWAPPED_MESSAGE
            issue != null -> PREVIEW_OUTSIDE_PH_MESSAGE
            (latText.isEmpty()) != (lngText.isEmpty()) -> COORDINATE_PAIR_MESSAGE
            else -> ""
        }
    }

    fun pinMessage(form: ShopProfileForm, pinPlace: String): String {
        val lat = previewLatitude(form) ?: return ""
        val lng = previewLongitude(form) ?: return ""
        val place = pinPlace.trim()
        val base = "Pin set at ${formatFixed(lat, 5)}, ${formatFixed(lng, 5)}."
        return if (place.isNotEmpty()) "$base Pinned near $place." else base
    }

    fun pinWarning(municipality: String, detected: String): String {
        val typed = municipality.trim()
        val actual = detected.trim()
        return if (typed.isNotEmpty() && actual.isNotEmpty() && !typed.equals(actual, ignoreCase = true)) {
            "This pin looks far from $typed. Please confirm the location."
        } else {
            ""
        }
    }

    fun savedCoordinatesMessage(profile: ShopProfileDto?): String? {
        val lat = profile?.latitude ?: return null
        val lng = profile.longitude ?: 0.0
        return "Saved coordinates: ${formatFixed(lat, 5)}, ${formatFixed(lng, 5)}"
    }

    fun validateForSave(
        form: ShopProfileForm,
        hours: List<WeekdayHours>,
        hoursConfigured: Boolean
    ): OwnerProfileSaveValidation {
        var errors = OwnerProfileFieldErrors()

        if (form.name.isBlank()) {
            errors = errors.copy(name = "Shop name is required.")
        } else if (form.name.length > MAX_NAME_LENGTH) {
            errors = errors.copy(name = "Shop name must be $MAX_NAME_LENGTH characters or fewer.")
        }

        if (form.contactNumber.isBlank()) {
            errors = errors.copy(contactNumber = "Contact number is required.")
        } else if (form.contactNumber.length !in MIN_CONTACT_LENGTH..MAX_CONTACT_LENGTH) {
            errors = errors.copy(
                contactNumber = "Contact number must be between $MIN_CONTACT_LENGTH and $MAX_CONTACT_LENGTH characters."
            )
        }

        if (form.address.isBlank()) {
            errors = errors.copy(address = "Shop address is required.")
        } else if (form.address.length > MAX_ADDRESS_LENGTH) {
            errors = errors.copy(address = "Shop address must be $MAX_ADDRESS_LENGTH characters or fewer.")
        }

        if (form.municipality.isBlank()) {
            errors = errors.copy(municipality = MUNICIPALITY_REQUIRED_MESSAGE)
        }

        if (form.province.length > MAX_PROVINCE_LENGTH) {
            errors = errors.copy(province = "Province must be $MAX_PROVINCE_LENGTH characters or fewer.")
        }

        val latText = form.latitude.trim()
        val lngText = form.longitude.trim()
        val hasLat = latText.isNotEmpty()
        val hasLng = lngText.isNotEmpty()
        val coordinateError = when {
            hasLat != hasLng -> COORDINATE_PAIR_MESSAGE
            hasLat -> {
                val lat = latText.toDoubleOrNull()
                val lng = lngText.toDoubleOrNull()
                if (ShopRules.isValidPhCoordinate(lat, lng)) {
                    null
                } else if (ShopRules.phCoordinateIssue(lat, lng) == "swapped") {
                    SWAPPED_COORDINATES_MESSAGE
                } else {
                    SAVE_OUTSIDE_PH_MESSAGE
                }
            }
            else -> null
        }
        if (coordinateError != null) {
            errors = errors.copy(coordinates = coordinateError)
        }

        val hoursError = hoursSaveError(hours, hoursConfigured)
        if (hoursError != null) {
            errors = errors.copy(hours = hoursError)
        }

        if (errors.hasErrors) return OwnerProfileSaveValidation(fieldErrors = errors)

        val request = ShopProfileUpdateRequest(
            name = form.name,
            address = form.address,
            contactNumber = form.contactNumber,
            latitude = if (hasLat) latText.toDoubleOrNull() else null,
            longitude = if (hasLng) lngText.toDoubleOrNull() else null,
            municipality = form.municipality.ifEmpty { null },
            province = form.province.ifEmpty { null },
            openHours = if (hoursConfigured) {
                hours.map { row ->
                    OpenHoursEntryDto(
                        day = row.day,
                        closed = row.closed,
                        open = row.open,
                        close = row.close
                    )
                }
            } else {
                emptyList()
            }
        )
        return OwnerProfileSaveValidation(payload = request)
    }

    fun geocodeQuery(form: ShopProfileForm): String = geocodeQueryParts(form).joinToString(", ")

    private fun geocodeQueryParts(form: ShopProfileForm): List<String> =
        listOf(
            form.address,
            form.municipality,
            form.province.ifEmpty { DEFAULT_PROVINCE },
            "Philippines"
        ).filter { it.isNotEmpty() }

    fun imageValidationError(name: String, mimeType: String?, size: Long): String? {
        if (size > MAX_IMAGE_BYTES) return IMAGE_TOO_LARGE_MESSAGE
        val supportedName = supportedImageName.containsMatchIn(name)
        val unsupportedMime = !mimeType.isNullOrEmpty() && mimeType !in supportedImageTypes
        if (!supportedName || unsupportedMime) return IMAGE_TYPE_MESSAGE
        return null
    }

    fun roundTo7(value: Double): Double =
        BigDecimal.valueOf(value).setScale(7, RoundingMode.HALF_UP).toDouble()

    fun formatFixedTrimmed(value: Double, decimals: Int): String {
        if (!value.isFinite()) return ""
        val rounded = BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP)
        val plain = rounded.stripTrailingZeros().toPlainString()
        return if (plain == "-0") "0" else plain
    }

    fun formatFixed(value: Double, decimals: Int): String =
        String.format(Locale.US, "%.${decimals}f", value)

    fun serverErrorMessage(
        status: Int?,
        backendMessage: String?,
        code: String?,
        fallback: String = DEFAULT_ACTION_ERROR
    ): String {
        val message = backendMessage?.takeIf { it.isNotBlank() }.orEmpty()
        if (code == "SHOP_NOT_ACTIVE") {
            return message.ifEmpty { SHOP_NOT_ACTIVE_FALLBACK }
        }
        return when (status) {
            401 -> SIGN_IN_REQUIRED
            403 -> message.ifEmpty { FORBIDDEN_FALLBACK }
            409 -> message.ifEmpty { CONFLICT_FALLBACK }
            else -> message.ifEmpty { fallback }
        }
    }

    fun errorMessage(
        error: Throwable,
        fallback: String = DEFAULT_ACTION_ERROR
    ): String {
        if (error is HttpException) {
            val parsed = parseErrorBody(error)
            return serverErrorMessage(error.code(), parsed?.message, parsed?.code, fallback)
        }
        return AuthErrorMapper.toUserMessage(error)
    }

    fun mapError(
        error: Throwable,
        fallback: String = DEFAULT_ACTION_ERROR
    ): OwnerProfileErrorMapping {
        if (error is HttpException) {
            val parsed = parseErrorBody(error)
            return mapServerError(error.code(), parsed?.message, parsed?.code, fallback)
        }
        return OwnerProfileErrorMapping(generalError = AuthErrorMapper.toUserMessage(error))
    }

    fun mapServerError(
        status: Int?,
        backendMessage: String?,
        code: String?,
        fallback: String = DEFAULT_ACTION_ERROR
    ): OwnerProfileErrorMapping {
        val message = backendMessage?.takeIf { it.isNotBlank() }.orEmpty()
        if (code != "SHOP_NOT_ACTIVE" && status == 400 && message.isNotEmpty()) {
            val fields = parseInvalidFields(message)
            if (fields.isNotEmpty()) {
                var mapped = OwnerProfileFieldErrors()
                var recognized = false
                fields.forEach { field ->
                    mapped = when (field) {
                        "name" -> { recognized = true; mapped.copy(name = message) }
                        "address" -> { recognized = true; mapped.copy(address = message) }
                        "contactNumber" -> { recognized = true; mapped.copy(contactNumber = message) }
                        "municipality" -> { recognized = true; mapped.copy(municipality = message) }
                        "province" -> { recognized = true; mapped.copy(province = message) }
                        "latitude", "longitude" -> { recognized = true; mapped.copy(coordinates = message) }
                        "openHours" -> { recognized = true; mapped.copy(hours = message) }
                        else -> mapped
                    }
                }
                if (recognized) return OwnerProfileErrorMapping(fieldErrors = mapped)
            }
            val inferred = inferField(message)
            if (inferred != null) {
                val fieldErrors = when (inferred) {
                    OwnerProfileErrorField.NAME -> OwnerProfileFieldErrors(name = message)
                    OwnerProfileErrorField.ADDRESS -> OwnerProfileFieldErrors(address = message)
                    OwnerProfileErrorField.CONTACT -> OwnerProfileFieldErrors(contactNumber = message)
                    OwnerProfileErrorField.MUNICIPALITY -> OwnerProfileFieldErrors(municipality = message)
                    OwnerProfileErrorField.PROVINCE -> OwnerProfileFieldErrors(province = message)
                    OwnerProfileErrorField.COORDINATES -> OwnerProfileFieldErrors(coordinates = message)
                    OwnerProfileErrorField.HOURS -> OwnerProfileFieldErrors(hours = message)
                }
                return OwnerProfileErrorMapping(fieldErrors = fieldErrors)
            }
        }
        return OwnerProfileErrorMapping(
            generalError = serverErrorMessage(status, backendMessage, code, fallback)
        )
    }

    private fun parseErrorBody(error: HttpException): ApiErrorResponse? {
        val raw = runCatching { error.response()?.errorBody()?.string() }.getOrNull()
        if (raw.isNullOrBlank()) return null
        return runCatching {
            SessionJson.json.decodeFromString(ApiErrorResponse.serializer(), raw)
        }.getOrNull()
    }

    private fun parseInvalidFields(message: String): List<String> {
        val prefix = "Invalid field(s): "
        if (!message.startsWith(prefix)) return emptyList()
        val rest = message.removePrefix(prefix)
        val fields = rest.substringBefore(". ").trim()
        if (fields.isEmpty()) return emptyList()
        return fields.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    private enum class OwnerProfileErrorField {
        NAME, ADDRESS, CONTACT, MUNICIPALITY, PROVINCE, COORDINATES, HOURS
    }

    private fun inferField(message: String): OwnerProfileErrorField? {
        val lower = message.lowercase(Locale.ROOT)
        return when {
            "latitude" in lower || "longitude" in lower || "coordinates" in lower ->
                OwnerProfileErrorField.COORDINATES
            "open hours" in lower || "open time" in lower || "close time" in lower ||
                "opening time" in lower || "closing time" in lower || "open and close" in lower ->
                OwnerProfileErrorField.HOURS
            else -> null
        }
    }

    fun rotatedBounds(width: Int, height: Int, rotation: Int): RotatedBounds {
        val quarterTurn = ((rotation % 360) + 360) % 360 % 180 == 90
        return if (quarterTurn) {
            RotatedBounds(height.toDouble(), width.toDouble())
        } else {
            RotatedBounds(width.toDouble(), height.toDouble())
        }
    }

    fun cropScale(width: Int, height: Int, rotation: Int, zoom: Float, viewport: Float): Double {
        val bounds = rotatedBounds(width, height, rotation)
        return (viewport.toDouble() / min(bounds.width, bounds.height)) * zoom.toDouble()
    }

    fun clampOffset(
        offsetX: Float,
        offsetY: Float,
        zoom: Float,
        rotation: Int,
        width: Int,
        height: Int,
        viewport: Float
    ): Pair<Float, Float> {
        val bounds = rotatedBounds(width, height, rotation)
        val scale = cropScale(width, height, rotation, zoom, viewport)
        val maxX = max(0.0, (bounds.width * scale - viewport.toDouble()) / 2.0)
        val maxY = max(0.0, (bounds.height * scale - viewport.toDouble()) / 2.0)
        val clampedX = offsetX.toDouble().coerceIn(-maxX, maxX)
        val clampedY = offsetY.toDouble().coerceIn(-maxY, maxY)
        return clampedX.toFloat() to clampedY.toFloat()
    }

    fun computePixelCrop(
        imageWidth: Int,
        imageHeight: Int,
        rotation: Int,
        zoom: Float,
        offsetX: Float,
        offsetY: Float,
        viewport: Float
    ): CropRect {
        val width = imageWidth.toDouble()
        val height = imageHeight.toDouble()
        val rad = Math.toRadians(rotation.toDouble())
        val cosValue = cos(rad)
        val sinValue = sin(rad)
        val bounds = rotatedBounds(imageWidth, imageHeight, rotation)
        val scale = (viewport.toDouble() / min(bounds.width, bounds.height)) * zoom.toDouble()
        val cropSize = viewport.toDouble() / scale
        val sourceX = (-offsetX.toDouble() * cosValue - offsetY.toDouble() * sinValue) / scale
        val sourceY = (offsetX.toDouble() * sinValue - offsetY.toDouble() * cosValue) / scale
        val x = (width / 2.0 + sourceX - cropSize / 2.0).coerceIn(0.0, max(0.0, width - cropSize))
        val y = (height / 2.0 + sourceY - cropSize / 2.0).coerceIn(0.0, max(0.0, height - cropSize))
        return CropRect(
            x = x,
            y = y,
            width = min(cropSize, width),
            height = min(cropSize, height)
        )
    }
}
