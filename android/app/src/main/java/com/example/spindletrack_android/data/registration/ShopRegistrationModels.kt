package com.example.spindletrack_android.data.registration

import com.example.spindletrack_android.data.api.ShopDocumentDto
import com.example.spindletrack_android.data.api.ShopRegistrationRequestDto
import com.example.spindletrack_android.data.api.ShopRegistrationStatusDto
import kotlinx.serialization.Serializable

@Serializable
data class ShopRegistrationForm(
    val shopName: String = "",
    val businessType: String = "",
    val description: String = "",
    val contactNumber: String = "",
    val businessEmail: String = "",
    val address: String = "",
    val municipality: String = "",
    val province: String = ShopRegistrationRules.DEFAULT_PROVINCE,
    val latitude: String = "",
    val longitude: String = "",
    val ownerFullName: String = "",
    val acceptedTerms: Boolean = false
)

@Serializable
data class ShopRegistrationDraft(
    val shopName: String = "",
    val businessType: String = "",
    val description: String = "",
    val contactNumber: String = "",
    val businessEmail: String = "",
    val address: String = "",
    val municipality: String = "",
    val province: String = ShopRegistrationRules.DEFAULT_PROVINCE,
    val latitude: String = "",
    val longitude: String = "",
    val ownerFullName: String = ""
)

data class ShopRegistrationFieldErrors(
    val shopName: String? = null,
    val businessType: String? = null,
    val description: String? = null,
    val contactNumber: String? = null,
    val businessEmail: String? = null,
    val address: String? = null,
    val municipality: String? = null,
    val province: String? = null,
    val latitude: String? = null,
    val ownerFullName: String? = null,
    val documents: String? = null,
    val acceptedTerms: String? = null
) {
    val hasErrors: Boolean
        get() = listOf(
            shopName, businessType, description, contactNumber, businessEmail,
            address, municipality, province, latitude, ownerFullName, documents, acceptedTerms
        ).any { !it.isNullOrBlank() }
}

data class RegistrationFileInfo(
    val name: String,
    val mimeType: String?,
    val sizeBytes: Long
)

data class PendingDocument(
    val documentType: String,
    val fileName: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val bytes: ByteArray = ByteArray(0)
)

data class PickedRegistrationFile(
    val name: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val bytes: ByteArray
)

data class ShopDocumentSlot(
    val value: String,
    val label: String,
    val required: Boolean,
    val hint: String
)

data class RegistrationStep(val key: String, val label: String)

data class TimelineStep(val label: String, val hint: String)

data class TimelineStepVisual(
    val done: Boolean,
    val current: Boolean,
    val failed: Boolean,
    val warning: Boolean,
    val deactivated: Boolean
)

data class RegistrationToast(
    val id: Long,
    val type: RegistrationToastType,
    val message: String
)

enum class RegistrationToastType { SUCCESS, ERROR }

enum class StatusTone { SUCCESS, WARNING, DANGER, NEUTRAL }

enum class HistoryTone { DANGER, WARNING, SUCCESS, INFO }

data class DownloadedRegistrationDocument(
    val documentId: String,
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray
)

object ShopRegistrationDraftCodec {
    fun encode(form: ShopRegistrationForm): String =
        com.example.spindletrack_android.data.api.SessionJson.json.encodeToString(
            ShopRegistrationDraft.serializer(),
            ShopRegistrationDraft(
                shopName = form.shopName,
                businessType = form.businessType,
                description = form.description,
                contactNumber = form.contactNumber,
                businessEmail = form.businessEmail,
                address = form.address,
                municipality = form.municipality,
                province = form.province,
                latitude = form.latitude,
                longitude = form.longitude,
                ownerFullName = form.ownerFullName
            )
        )

    fun decode(raw: String?): ShopRegistrationDraft? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            com.example.spindletrack_android.data.api.SessionJson.json.decodeFromString(
                ShopRegistrationDraft.serializer(),
                raw
            )
        }.getOrNull()
    }

    fun restore(
        saved: ShopRegistrationDraft?,
        defaultName: String = "",
        defaultEmail: String = ""
    ): ShopRegistrationForm {
        val base = ShopRegistrationRules.blankForm(defaultName, defaultEmail)
        if (saved == null) return base
        return base.copy(
            shopName = saved.shopName,
            businessType = if (ShopRegistrationRules.isSupportedBusinessType(saved.businessType)) {
                saved.businessType
            } else {
                ""
            },
            description = saved.description,
            contactNumber = saved.contactNumber,
            businessEmail = saved.businessEmail,
            address = saved.address,
            municipality = saved.municipality,
            province = saved.province,
            latitude = saved.latitude,
            longitude = saved.longitude,
            ownerFullName = saved.ownerFullName,
            acceptedTerms = false
        )
    }
}

interface ShopRegistrationDraftStore {
    fun read(): ShopRegistrationDraft?
    fun write(form: ShopRegistrationForm)
    fun clear()
}

object ShopRegistrationRules {
    const val TERMS_VERSION = "2026-12-08"
    const val DEFAULT_PROVINCE = "Cebu"
    const val FILE_LIMIT = 5L * 1024 * 1024
    const val MAX_DOCUMENTS = 5
    const val DEFAULT_API_ERROR = "The request could not be completed. Please try again."
    const val SESSION_EXPIRED_ERROR = "Your sign-in session has expired or is invalid. Sign in again to continue."
    const val FORBIDDEN_FALLBACK = "You do not have permission to do this, or your shop is not active."
    const val CONFLICT_FALLBACK = "The shop status changed before this action completed. Refresh and try again."
    const val SHOP_NOT_ACTIVE_FALLBACK = "This shop is not active yet. Shop operations are currently blocked."

    const val ERROR_SHOP_NAME_REQUIRED = "Enter your shop name."
    const val ERROR_SHOP_NAME_LENGTH = "Shop name must be 160 characters or fewer."
    const val ERROR_BUSINESS_TYPE = "Choose your business type."
    const val ERROR_DESCRIPTION_LENGTH = "Description must be 300 characters or fewer."
    const val ERROR_CONTACT_REQUIRED = "Enter a contact number."
    const val ERROR_CONTACT_INVALID = "Enter a valid contact number."
    const val ERROR_EMAIL_REQUIRED = "Enter a business email."
    const val ERROR_EMAIL_INVALID = "Enter a valid business email."
    const val ERROR_ADDRESS_REQUIRED = "Enter your shop address."
    const val ERROR_ADDRESS_LENGTH = "Address must be 500 characters or fewer."
    const val ERROR_MUNICIPALITY_REQUIRED = "Choose the municipality or city."
    const val ERROR_PROVINCE_REQUIRED = "Enter the province."
    const val ERROR_PIN_REQUIRED = "Set your shop pin with \"Use my location\" or \"Pick on map\"."
    const val ERROR_OWNER_REQUIRED = "Enter the owner's full name."
    const val ERROR_OWNER_LENGTH = "Owner name must be 160 characters or fewer."
    const val ERROR_TERMS_REQUIRED = "Accept the Terms of Service and Privacy Policy to continue."
    const val GEOLOCATION_UNSUPPORTED = "Your browser does not support location access."
    const val GEOLOCATION_REQUESTING = "Requesting location…"
    const val GEOLOCATION_SUCCESS = "Location set from your device."
    const val GEOLOCATION_DENIED =
        "Location permission was denied. Enable it in your browser settings, or pick the pin on the map."
    const val GEOLOCATION_FAILED = "Your location could not be determined. Pick the pin on the map."
    const val SUBMIT_FALLBACK = "Shop registration could not be submitted."
    const val DOCUMENT_OPEN_FALLBACK = "The private document could not be opened."
    const val RESUBMIT_FALLBACK = "The registration could not be resubmitted."
    const val REPLACE_FALLBACK = "The document could not be replaced."
    const val WITHDRAW_FALLBACK = "The application could not be withdrawn."
    const val START_NEW_FALLBACK = "A new application could not be started."
    const val RESUBMIT_SUCCESS = "Your updated registration has been resubmitted for review."
    const val WITHDRAW_SUCCESS = "Your shop application was withdrawn. You can start a new application."
    const val START_NEW_SUCCESS = "Previous application archived. You can start a new application."
    const val FILE_READ_ERROR = "The selected file could not be read."

    private val CONTACT_NUMBER_PATTERN = Regex("^[0-9+() .-]{7,32}$")
    private val EMAIL_PATTERN = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    private val ACCEPTED_EXT = Regex("\\.(jpe?g|png|pdf)$", RegexOption.IGNORE_CASE)
    private val ACCEPTED_MIME = setOf("image/jpeg", "image/png", "application/pdf")

    data class BusinessTypeOption(val value: String, val label: String)

    val BUSINESS_TYPES = listOf(
        BusinessTypeOption("SELF_SERVICE", "Self-service"),
        BusinessTypeOption("FULL_SERVICE", "Full-service")
    )

    val DOCUMENT_SLOTS = listOf(
        ShopDocumentSlot(
            value = "VALID_ID",
            label = "Valid government ID",
            required = true,
            hint = "Passport, driver’s license, UMID, or national ID."
        ),
        ShopDocumentSlot(
            value = "BUSINESS_PERMIT",
            label = "Business permit / Mayor's permit",
            required = true,
            hint = "Current permit for the shop’s registered address."
        ),
        ShopDocumentSlot(
            value = "DTI_SEC",
            label = "DTI or SEC registration",
            required = false,
            hint = "Business name registration for sole proprietors or corporations."
        ),
        ShopDocumentSlot(
            value = "BIR_2303",
            label = "BIR Certificate of Registration 2303",
            required = false,
            hint = "Current BIR Form 2303."
        ),
        ShopDocumentSlot(
            value = "SHOP_PHOTO_OR_ADDRESS",
            label = "Shop photo or proof of address",
            required = false,
            hint = "A clear photo of the storefront or a document showing the address."
        )
    )

    val REQUIRED_DOCUMENT_TYPES: List<String> =
        DOCUMENT_SLOTS.filter { it.required }.map { it.value }

    val STEPS = listOf(
        RegistrationStep("business", "Business"),
        RegistrationStep("contact", "Contact"),
        RegistrationStep("location", "Location"),
        RegistrationStep("owner", "Owner"),
        RegistrationStep("documents", "Documents"),
        RegistrationStep("review", "Review")
    )

    fun isSupportedBusinessType(value: String?): Boolean =
        BUSINESS_TYPES.any { it.value == value }

    fun businessTypeLabel(value: String?): String =
        BUSINESS_TYPES.firstOrNull { it.value == value }?.label ?: "Not selected"

    fun documentTypeLabel(value: String?): String =
        DOCUMENT_SLOTS.firstOrNull { it.value == value }?.label ?: "Unlabeled"

    fun blankForm(name: String = "", email: String = ""): ShopRegistrationForm =
        ShopRegistrationForm(
            businessEmail = email,
            ownerFullName = name,
            province = DEFAULT_PROVINCE,
            acceptedTerms = false
        )

    fun formFromRegistration(registration: ShopRegistrationStatusDto): ShopRegistrationForm =
        ShopRegistrationForm(
            shopName = registration.shopName.orEmpty(),
            businessType = registration.businessType
                ?.takeIf { isSupportedBusinessType(it) }
                .orEmpty(),
            description = registration.description.orEmpty(),
            contactNumber = registration.contactNumber.orEmpty(),
            businessEmail = registration.businessEmail.orEmpty(),
            address = registration.address.orEmpty(),
            municipality = registration.municipality.orEmpty(),
            province = registration.province?.takeIf { it.isNotBlank() } ?: DEFAULT_PROVINCE,
            latitude = registration.latitude?.let(::jsNumberString).orEmpty(),
            longitude = registration.longitude?.let(::jsNumberString).orEmpty(),
            ownerFullName = registration.ownerFullName.orEmpty(),
            acceptedTerms = false
        )

    fun jsNumberString(value: Double): String {
        if (!value.isFinite()) return value.toString()
        return if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()
    }

    fun updateMunicipality(form: ShopRegistrationForm, municipality: String): ShopRegistrationForm =
        form.copy(
            municipality = municipality,
            province = form.province.ifBlank { DEFAULT_PROVINCE }
        )

    fun parseLatitude(form: ShopRegistrationForm): Double? =
        form.latitude.trim().toDoubleOrNull()?.takeIf { it.isFinite() }

    fun parseLongitude(form: ShopRegistrationForm): Double? =
        form.longitude.trim().toDoubleOrNull()?.takeIf { it.isFinite() }

    fun coordinatesValid(form: ShopRegistrationForm): Boolean {
        if (form.latitude.isBlank() || form.longitude.isBlank()) return false
        val lat = parseLatitude(form) ?: return false
        val lng = parseLongitude(form) ?: return false
        return lat in -90.0..90.0 && lng in -180.0..180.0
    }

    fun formatCoordinateFromDevice(value: Double): String {
        val rounded = java.math.BigDecimal.valueOf(value)
            .setScale(7, java.math.RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
        return if (rounded == "-0") "0" else rounded
    }

    fun mapPinLabel(form: ShopRegistrationForm): String {
        if (!coordinatesValid(form)) return "Not set"
        val lat = parseLatitude(form) ?: return "Not set"
        val lng = parseLongitude(form) ?: return "Not set"
        return String.format(java.util.Locale.US, "%.5f, %.5f", lat, lng)
    }

    fun validateFiles(
        files: List<RegistrationFileInfo>,
        currentCount: Int = 0
    ): String? {
        if (files.isEmpty()) return "Choose at least one JPG, PNG, or PDF file."
        if (currentCount + files.size > MAX_DOCUMENTS) {
            return "A registration can have no more than five documents total."
        }
        for (file in files) {
            if (file.sizeBytes > FILE_LIMIT) {
                return "${file.name} is larger than 5 MB."
            }
            val extOk = ACCEPTED_EXT.containsMatchIn(file.name)
            val mimeOk = file.mimeType.isNullOrBlank() || file.mimeType in ACCEPTED_MIME
            if (!extOk || !mimeOk) {
                return "${file.name} is not a supported JPG, PNG, or PDF file."
            }
        }
        return null
    }

    fun validateSelectedFile(name: String, mimeType: String?, sizeBytes: Long): String? =
        validateFiles(listOf(RegistrationFileInfo(name, mimeType, sizeBytes)))

    fun validateStep(
        index: Int,
        form: ShopRegistrationForm,
        documents: List<PendingDocument>,
        existingCount: Int = 0
    ): ShopRegistrationFieldErrors {
        return when (index) {
            0 -> ShopRegistrationFieldErrors(
                shopName = when {
                    form.shopName.trim().isEmpty() -> ERROR_SHOP_NAME_REQUIRED
                    form.shopName.trim().length > 160 -> ERROR_SHOP_NAME_LENGTH
                    else -> null
                },
                businessType = if (!isSupportedBusinessType(form.businessType)) {
                    ERROR_BUSINESS_TYPE
                } else {
                    null
                },
                description = if (form.description.trim().length > 300) {
                    ERROR_DESCRIPTION_LENGTH
                } else {
                    null
                }
            )

            1 -> ShopRegistrationFieldErrors(
                contactNumber = when {
                    form.contactNumber.trim().isEmpty() -> ERROR_CONTACT_REQUIRED
                    !CONTACT_NUMBER_PATTERN.matches(form.contactNumber.trim()) -> ERROR_CONTACT_INVALID
                    else -> null
                },
                businessEmail = when {
                    form.businessEmail.trim().isEmpty() -> ERROR_EMAIL_REQUIRED
                    form.businessEmail.trim().length > 254 ||
                        !EMAIL_PATTERN.matches(form.businessEmail.trim()) -> ERROR_EMAIL_INVALID
                    else -> null
                }
            )

            2 -> ShopRegistrationFieldErrors(
                address = when {
                    form.address.trim().isEmpty() -> ERROR_ADDRESS_REQUIRED
                    form.address.trim().length > 500 -> ERROR_ADDRESS_LENGTH
                    else -> null
                },
                municipality = if (form.municipality.trim().isEmpty()) ERROR_MUNICIPALITY_REQUIRED else null,
                province = if (form.province.trim().isEmpty()) ERROR_PROVINCE_REQUIRED else null,
                latitude = if (!coordinatesValid(form)) ERROR_PIN_REQUIRED else null
            )

            3 -> ShopRegistrationFieldErrors(
                ownerFullName = when {
                    form.ownerFullName.trim().isEmpty() -> ERROR_OWNER_REQUIRED
                    form.ownerFullName.trim().length > 160 -> ERROR_OWNER_LENGTH
                    else -> null
                }
            )

            4 -> {
                val selectedTypes = documents.map { it.documentType }.toSet()
                val missing = REQUIRED_DOCUMENT_TYPES.filter { it !in selectedTypes }
                val documentsError = when {
                    missing.isNotEmpty() -> {
                        val plural = if (missing.size > 1) "s" else ""
                        val labels = missing.joinToString(", ") { documentTypeLabel(it) }
                        "Attach the required document$plural: $labels."
                    }
                    existingCount + documents.size > MAX_DOCUMENTS ->
                        "A registration can have no more than five documents."
                    else -> null
                }
                ShopRegistrationFieldErrors(documents = documentsError)
            }

            5 -> ShopRegistrationFieldErrors(
                acceptedTerms = if (!form.acceptedTerms) ERROR_TERMS_REQUIRED else null
            )

            else -> ShopRegistrationFieldErrors()
        }
    }

    fun validateFieldRules(form: ShopRegistrationForm): ShopRegistrationFieldErrors {
        val business = validateStep(0, form, emptyList())
        val contact = validateStep(1, form, emptyList())
        val location = validateStep(2, form, emptyList())
        val owner = validateStep(3, form, emptyList())
        return ShopRegistrationFieldErrors(
            shopName = business.shopName,
            businessType = business.businessType,
            description = business.description,
            contactNumber = contact.contactNumber,
            businessEmail = contact.businessEmail,
            address = location.address,
            municipality = location.municipality,
            province = location.province,
            latitude = location.latitude,
            ownerFullName = owner.ownerFullName
        )
    }

    fun firstInvalidStep(
        form: ShopRegistrationForm,
        documents: List<PendingDocument>,
        existingCount: Int = 0
    ): Int? {
        for (index in 0..5) {
            if (validateStep(index, form, documents, existingCount).hasErrors) return index
        }
        return null
    }

    fun nextStep(current: Int): Int =
        minOf(STEPS.size - 1, current + 1)

    fun previousStep(current: Int): Int =
        maxOf(0, current - 1)

    fun missingRequiredTypes(
        existing: List<ShopDocumentDto>,
        pending: List<PendingDocument>
    ): List<String> {
        val attached = existing.mapNotNull { it.documentType }.toSet() +
            pending.map { it.documentType }.toSet()
        return REQUIRED_DOCUMENT_TYPES.filter { it !in attached }
    }

    fun validateResubmitDocuments(
        existing: List<ShopDocumentDto>,
        pending: List<PendingDocument>
    ): String? {
        val combinedTypes = (
            existing.mapNotNull { it.documentType }.filter { it != "OTHER" } +
                pending.map { it.documentType }
            ).toSet()
        val missing = REQUIRED_DOCUMENT_TYPES.filter { it !in combinedTypes }
        if (missing.isNotEmpty()) {
            val plural = if (missing.size > 1) "s" else ""
            val labels = missing.joinToString(", ") { documentTypeLabel(it) }
            return "Attach or keep the required document$plural: $labels."
        }
        if (existing.size + pending.size > MAX_DOCUMENTS) {
            return "A registration can have no more than five documents total."
        }
        return null
    }

    fun reviewDocumentsSummary(
        existingCount: Int,
        documents: List<PendingDocument>
    ): String {
        val items = buildList {
            repeat(existingCount) { add("Attached document") }
            documents.forEach { add("${documentTypeLabel(it.documentType)}: ${it.fileName}") }
        }
        return items.joinToString(", ").ifEmpty { "None attached" }
    }

    fun buildRegisterPayload(form: ShopRegistrationForm): ShopRegistrationRequestDto =
        ShopRegistrationRequestDto(
            shopName = form.shopName.trim(),
            address = form.address.trim(),
            contactNumber = form.contactNumber.trim(),
            municipality = form.municipality.trim(),
            province = form.province.trim(),
            businessType = form.businessType,
            description = form.description.trim().ifEmpty { null },
            businessEmail = form.businessEmail.trim(),
            latitude = form.latitude.trim().toDouble(),
            longitude = form.longitude.trim().toDouble(),
            ownerFullName = form.ownerFullName.trim(),
            acceptedTerms = true,
            termsVersion = TERMS_VERSION
        )

    fun buildResubmitPayload(
        form: ShopRegistrationForm,
        registrationTermsVersion: String?
    ): ShopRegistrationRequestDto =
        ShopRegistrationRequestDto(
            shopName = form.shopName,
            address = form.address,
            contactNumber = form.contactNumber,
            municipality = form.municipality,
            province = form.province,
            businessType = form.businessType,
            description = form.description,
            businessEmail = form.businessEmail,
            latitude = form.latitude.trim().toDouble(),
            longitude = form.longitude.trim().toDouble(),
            ownerFullName = form.ownerFullName,
            acceptedTerms = true,
            termsVersion = registrationTermsVersion
                ?.takeIf { it.isNotBlank() }
                ?: TERMS_VERSION
        )

    fun canEdit(status: String?): Boolean =
        status == "REJECTED" || status == "CHANGES_REQUESTED"

    fun canWithdraw(status: String?): Boolean =
        status != "ACTIVE" && status != "WITHDRAWN"

    fun prettyStatus(status: String?): String =
        (status ?: "UNKNOWN")
            .replace('_', ' ')
            .lowercase()
            .replace(Regex("\\b\\w")) { it.value.uppercase() }

    fun statusLabel(status: String?, userFacing: Boolean = true): String =
        if (userFacing && status == "DEACTIVATED") "Suspended" else prettyStatus(status)

    fun statusTone(status: String?): StatusTone = when (status) {
        "ACTIVE" -> StatusTone.SUCCESS
        "PENDING", "CHANGES_REQUESTED" -> StatusTone.WARNING
        "REJECTED", "DEACTIVATED" -> StatusTone.DANGER
        else -> StatusTone.NEUTRAL
    }

    fun statusMessage(status: String?, rejectionReason: String?): String? {
        if (status == null) return null
        return when (status) {
            "PENDING" -> "Your registration is waiting for platform review."
            "CHANGES_REQUESTED" -> rejectionReason?.takeIf { it.isNotBlank() }
                ?: "The administrator requested changes. Update your registration and resubmit."
            "REJECTED" -> rejectionReason?.takeIf { it.isNotBlank() }
                ?: "Your application was rejected. Update your registration and resubmit, or withdraw it."
            "WITHDRAWN" -> "This application was withdrawn."
            "DEACTIVATED" ->
                "This shop is suspended. Shop operations are blocked; contact the platform administrator."
            else -> "Your shop registration is active."
        }
    }

    fun completedSteps(status: String?): Int =
        if (status == "ACTIVE" || status == "DEACTIVATED") 3 else 1

    fun timelineSteps(status: String?, registeredAt: String?): List<TimelineStep> {
        val reviewHint = when (status) {
            "PENDING" -> "Awaiting review"
            "CHANGES_REQUESTED" -> "Changes requested"
            "REJECTED" -> "Rejected"
            "ACTIVE", "DEACTIVATED" -> "Approved"
            "WITHDRAWN" -> "Withdrawn"
            else -> "Not reviewed"
        }
        val activeHint = when (status) {
            "ACTIVE" -> "Shop is live"
            "DEACTIVATED" -> "Suspended"
            else -> "Pending review"
        }
        return listOf(
            TimelineStep("Registered", formatRegistrationDate(registeredAt)),
            TimelineStep("Documents reviewed", reviewHint),
            TimelineStep("Active", activeHint)
        )
    }

    fun timelineVisual(index: Int, status: String?): TimelineStepVisual {
        val done = index < completedSteps(status)
        val failed = status == "REJECTED" && index == 1
        val warning = status == "CHANGES_REQUESTED" && index == 1
        val deactivated = status == "DEACTIVATED" && index == 2
        val current = index == completedSteps(status) &&
            status != "ACTIVE" &&
            status != "DEACTIVATED" &&
            status != "WITHDRAWN" &&
            !failed &&
            !warning
        return TimelineStepVisual(
            done = done,
            current = current,
            failed = failed,
            warning = warning,
            deactivated = deactivated
        )
    }

    fun statusChangeToastMessage(status: String?): String? = when (status) {
        "ACTIVE" -> "Good news — your shop was approved and is now active."
        "CHANGES_REQUESTED" -> "The administrator requested changes. Review the feedback below."
        "REJECTED" -> "Your application was rejected. Review the feedback below."
        "DEACTIVATED" -> "Your shop was suspended by the platform administrator."
        else -> null
    }

    fun documentProgress(existingCount: Int, pendingCount: Int): Int {
        val raw = ((existingCount + pendingCount) / 5.0 * 100.0)
        return minOf(100, kotlin.math.round(raw).toInt())
    }

    fun formatDocumentSize(sizeBytes: Long): String =
        String.format(java.util.Locale.US, "%.2f MB", sizeBytes / (1024.0 * 1024.0))

    fun documentMetaLine(doc: ShopDocumentDto): String =
        "${documentTypeLabel(doc.documentType)} · ${doc.contentType.orEmpty()} · ${formatDocumentSize(doc.sizeBytes)}"

    fun historyActionLabel(action: String?): String = when (action) {
        "SUBMITTED" -> "Application submitted"
        "RESUBMITTED" -> "Resubmitted for review"
        "APPROVED" -> "Approved"
        "REJECTED" -> "Rejected"
        "CHANGES_REQUESTED" -> "Changes requested"
        "WITHDRAWN" -> "Application withdrawn"
        "REACTIVATED" -> "Reactivated"
        "DEACTIVATED" -> "Deactivated"
        "DOCUMENT_REPLACED" -> "Document replaced"
        "REAPPLIED" -> "New application started"
        else -> action.orEmpty()
    }

    fun historyTone(action: String?): HistoryTone = when (action) {
        "REJECTED" -> HistoryTone.DANGER
        "CHANGES_REQUESTED" -> HistoryTone.WARNING
        "APPROVED", "REACTIVATED" -> HistoryTone.SUCCESS
        else -> HistoryTone.INFO
    }

    fun formatRegistrationDate(raw: String?): String {
        if (raw.isNullOrBlank()) return "—"
        val formatter = java.time.format.DateTimeFormatter
            .ofPattern("MMM d, yyyy", java.util.Locale.US)
            .withZone(java.time.ZoneId.of("Asia/Manila"))
        val instant = runCatching { java.time.Instant.parse(raw) }.getOrNull()
            ?: runCatching {
                java.time.LocalDateTime.parse(raw).toInstant(java.time.ZoneOffset.UTC)
            }.getOrNull()
            ?: runCatching {
                java.time.OffsetDateTime.parse(raw).toInstant()
            }.getOrNull()
        return instant?.let { formatter.format(it) } ?: "—"
    }

    fun apiErrorMessage(
        error: Throwable,
        fallback: String = DEFAULT_API_ERROR
    ): String {
        val http = error as? retrofit2.HttpException
        val status = http?.code()
        val rawBody = http?.let { e ->
            runCatching { e.response()?.errorBody()?.string() }.getOrNull()
        }
        val parsed = rawBody?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching {
                com.example.spindletrack_android.data.api.SessionJson.json.decodeFromString(
                    com.example.spindletrack_android.data.api.ApiErrorResponse.serializer(),
                    raw
                )
            }.getOrNull()
        }
        val backendMessage = parsed?.message?.takeIf { it.isNotBlank() }.orEmpty()
        if (parsed?.code == "SHOP_NOT_ACTIVE") {
            return backendMessage.ifEmpty { SHOP_NOT_ACTIVE_FALLBACK }
        }
        return when (status) {
            401 -> SESSION_EXPIRED_ERROR
            403 -> backendMessage.ifEmpty { FORBIDDEN_FALLBACK }
            409 -> backendMessage.ifEmpty { CONFLICT_FALLBACK }
            else -> backendMessage
                .ifEmpty { error.message?.takeIf { it.isNotBlank() }.orEmpty() }
                .ifEmpty { fallback }
        }
    }
}
