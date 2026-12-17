package com.example.spindletrack_android.data.owner

import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.data.api.ApiErrorResponse
import com.example.spindletrack_android.data.api.SessionJson
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopAddOnRequest
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.api.ShopServiceRequest
import com.example.spindletrack_android.data.orders.OrderFormatters
import retrofit2.HttpException
import java.math.BigDecimal
import java.util.Locale

enum class OwnerCatalogKind {
    SERVICES,
    ADD_ONS
}

enum class OwnerCatalogStatus {
    ALL,
    ACTIVE,
    INACTIVE
}

enum class OwnerServiceErrorField {
    CAPACITY,
    MINIMUM
}

data class OwnerServiceForm(
    val name: String = "",
    val category: String = "Wash",
    val billingType: String = "PER_KG",
    val pricePerUnit: String = "",
    val capacityKg: String = "",
    val minimumKg: String = "",
    val notes: String = "",
    val active: Boolean = true
)

data class OwnerAddOnForm(
    val itemName: String = "",
    val category: String = "Detergent",
    val unit: String = "piece",
    val addOnPrice: String = "",
    val stockOnHand: String = "",
    val stockDeductionPerUnit: String = "1",
    val trackStock: Boolean = false,
    val active: Boolean = true,
    val notes: String = ""
)

data class OwnerServiceValidation(
    val isValid: Boolean,
    val capacityError: String? = null,
    val minimumError: String? = null,
    val formError: String? = null,
    val payload: ShopServiceRequest? = null
)

data class OwnerAddOnValidation(
    val isValid: Boolean,
    val formError: String? = null,
    val payload: ShopAddOnRequest? = null
)

data class OwnerToggleTarget(
    val kind: OwnerCatalogKind,
    val id: String,
    val name: String,
    val active: Boolean
)

data class OwnerToggleCopy(
    val title: String,
    val message: String,
    val confirmLabel: String,
    val danger: Boolean,
    val successMessage: String
)

object OwnerCatalogRules {
    const val ALL_CATEGORY = "ALL"
    const val CATALOG_LOAD_ERROR = "Catalog could not be loaded."
    const val DEFAULT_ACTION_ERROR = "The request could not be completed. Please try again."

    val SERVICE_CATEGORIES = listOf(
        "Wash",
        "Dry",
        "Fold",
        "Wash-Dry-Fold",
        "Full service",
        "Heavy items",
        "Self-service",
        "Other"
    )
    val SERVICE_BILLING_TYPES = listOf("PER_KG", "PER_LOAD", "PER_PIECE", "FLAT")
    val ADD_ON_CATEGORIES = listOf("Detergent", "Fabric conditioner", "Bleach", "Other")
    val ADD_ON_UNITS = listOf("piece", "sachet", "scoop", "ml")

    private val decimalPattern = Regex("^\\d+(\\.\\d{1,2})?$")

    fun normalizeBillingType(billingType: String?, unit: String?): String {
        val configured = (billingType?.takeIf { it.isNotEmpty() }
            ?: unit?.takeIf { it.isNotEmpty() }
            ?: "kg").trim().lowercase(Locale.ROOT)
        val type = when (configured) {
            "kg" -> "PER_KG"
            "load" -> "PER_LOAD"
            "piece" -> "PER_PIECE"
            "flat" -> "FLAT"
            else -> configured.uppercase(Locale.ROOT)
        }
        return type.takeIf { it in SERVICE_BILLING_TYPES } ?: "PER_KG"
    }

    fun billingUnit(billingType: String?): String = when (normalizeBillingType(billingType, null)) {
        "PER_LOAD" -> "load"
        "PER_PIECE" -> "piece"
        "FLAT" -> "flat"
        else -> "kg"
    }

    fun billingLabel(billingType: String?): String {
        val type = billingType?.trim()?.uppercase(Locale.ROOT).orEmpty()
        return when (type) {
            "PER_KG" -> "Per kg"
            "PER_LOAD" -> "Per load"
            "PER_PIECE" -> "Per piece"
            "FLAT" -> "Flat"
            else -> if (type.isEmpty()) "Per kg" else type
        }
    }

    fun capacityLabel(capacityKg: Double?): String {
        val value = OrderFormatters.formatKgValue(capacityKg)
        return if (value.isNotBlank()) "~$value kg / load" else "—"
    }

    fun minimumLabel(minimumKg: Double?): String {
        val value = OrderFormatters.formatKgValue(minimumKg)
        return if (value.isNotBlank()) "Min. $value kg" else "—"
    }

    fun serviceWeightLabel(service: ShopServiceDto): String =
        when (normalizeBillingType(service.billingType, service.unit)) {
            "PER_KG" -> minimumLabel(service.minimumKg)
            "PER_LOAD" -> capacityLabel(service.capacityKg)
            else -> "—"
        }

    fun formatStock(addOn: ShopAddOnDto): String {
        if (!addOn.trackStock) return "Not tracked"
        val stock = addOn.stockOnHand?.toString() ?: "—"
        val deduction = addOn.stockDeductionPerUnit
        return if (deduction != null && deduction != 0) {
            "$stock · −$deduction/unit"
        } else {
            stock
        }
    }

    fun blankServiceForm(): OwnerServiceForm = OwnerServiceForm()

    fun blankAddOnForm(): OwnerAddOnForm = OwnerAddOnForm()

    fun serviceFormFrom(service: ShopServiceDto): OwnerServiceForm =
        OwnerServiceForm(
            name = service.name,
            category = service.category?.takeIf { it.isNotEmpty() } ?: "Other",
            billingType = normalizeBillingType(service.billingType, service.unit),
            pricePerUnit = formatInputNumber(service.pricePerUnit ?: 0.0),
            capacityKg = service.capacityKg?.let(::formatInputNumber).orEmpty(),
            minimumKg = service.minimumKg?.let(::formatInputNumber).orEmpty(),
            notes = service.notes.orEmpty(),
            active = service.active
        )

    fun addOnFormFrom(addOn: ShopAddOnDto): OwnerAddOnForm =
        OwnerAddOnForm(
            itemName = addOn.itemName,
            category = addOn.category?.takeIf { it.isNotEmpty() } ?: "Other",
            unit = addOn.unit.takeIf { it.isNotEmpty() } ?: "piece",
            addOnPrice = formatInputNumber(addOn.addOnPrice ?: 0.0),
            stockOnHand = addOn.stockOnHand?.toString().orEmpty(),
            stockDeductionPerUnit = (addOn.stockDeductionPerUnit ?: 1).toString(),
            trackStock = addOn.trackStock,
            active = addOn.active,
            notes = addOn.notes.orEmpty()
        )

    fun serviceCategories(services: List<ShopServiceDto>): List<String> =
        services.mapNotNull { it.category?.takeIf { value -> value.isNotEmpty() } }
            .distinct()
            .sorted()

    fun addOnCategories(addOns: List<ShopAddOnDto>): List<String> =
        addOns.mapNotNull { it.category?.takeIf { value -> value.isNotEmpty() } }
            .distinct()
            .sorted()

    fun filterServices(
        services: List<ShopServiceDto>,
        query: String,
        status: OwnerCatalogStatus,
        category: String
    ): List<ShopServiceDto> {
        val needle = query.trim().lowercase(Locale.ROOT)
        return services.filter { row ->
            val matchesQuery = needle.isEmpty() ||
                "${row.name} ${row.notes.orEmpty()} ${row.category.orEmpty()}"
                    .lowercase(Locale.ROOT)
                    .contains(needle)
            val matchesStatus = when (status) {
                OwnerCatalogStatus.ALL -> true
                OwnerCatalogStatus.ACTIVE -> row.active
                OwnerCatalogStatus.INACTIVE -> !row.active
            }
            val matchesCategory = category == ALL_CATEGORY || row.category == category
            matchesQuery && matchesStatus && matchesCategory
        }
    }

    fun filterAddOns(
        addOns: List<ShopAddOnDto>,
        query: String,
        status: OwnerCatalogStatus,
        category: String
    ): List<ShopAddOnDto> {
        val needle = query.trim().lowercase(Locale.ROOT)
        return addOns.filter { row ->
            val matchesQuery = needle.isEmpty() ||
                "${row.itemName} ${row.notes.orEmpty()} ${row.category.orEmpty()}"
                    .lowercase(Locale.ROOT)
                    .contains(needle)
            val matchesStatus = when (status) {
                OwnerCatalogStatus.ALL -> true
                OwnerCatalogStatus.ACTIVE -> row.active
                OwnerCatalogStatus.INACTIVE -> !row.active
            }
            val matchesCategory = category == ALL_CATEGORY || row.category == category
            matchesQuery && matchesStatus && matchesCategory
        }
    }

    fun hasAtMostTwoDecimals(raw: String): Boolean = decimalPattern.matches(raw.trim())

    fun validateServiceForm(form: OwnerServiceForm): OwnerServiceValidation {
        val formError: String? = if (form.name.trim().isEmpty()) {
            "Service name is required."
        } else if (form.name.length > 80) {
            "Service name must be 80 characters or fewer."
        } else if (form.category.isBlank()) {
            "Choose a service category."
        } else if (form.category !in SERVICE_CATEGORIES) {
            "Choose a valid service category."
        } else if (form.billingType !in SERVICE_BILLING_TYPES) {
            "Choose a valid billing type."
        } else {
            val priceRaw = form.pricePerUnit.trim()
            val price = priceRaw.toDoubleOrNull()
            when {
                form.pricePerUnit.isEmpty() -> "Price is required."
                price == null || !price.isFinite() ->
                    "Price must be from 0.00 to 100000.00 and have at most 2 decimal places."
                price < 0.0 -> "Price cannot be negative."
                price > 100000.0 -> "Price must be no more than 100000.00."
                !hasAtMostTwoDecimalsNumber(price) -> "Price must have at most 2 decimal places."
                form.notes.length > 300 -> "Service notes must be 300 characters or fewer."
                else -> null
            }
        }
        var capacityError: String? = null
        var minimumError: String? = null

        if (form.billingType == "PER_LOAD") {
            val raw = form.capacityKg.trim()
            val value = raw.toDoubleOrNull()
            capacityError = when {
                form.capacityKg.isEmpty() || value == null || !value.isFinite() || value <= 0.0 ->
                    "Capacity per load (kg) is required and must be greater than 0."
                value > 100.0 || !hasAtMostTwoDecimals(form.capacityKg) ->
                    "Capacity per load (kg) must be greater than 0, no more than 100, and have at most 2 decimal places."
                else -> null
            }
        }
        if (form.billingType == "PER_KG") {
            val raw = form.minimumKg.trim()
            val value = raw.toDoubleOrNull()
            minimumError = when {
                form.minimumKg.isEmpty() || value == null || !value.isFinite() || value <= 0.0 ->
                    "Minimum chargeable weight (kg) is required and must be greater than 0."
                value > 999.99 || !hasAtMostTwoDecimals(form.minimumKg) ->
                    "Minimum chargeable weight (kg) must be greater than 0, no more than 999.99, and have at most 2 decimal places."
                else -> null
            }
        }

        val isValid = formError == null && capacityError == null && minimumError == null
        val payload = if (isValid) {
            ShopServiceRequest(
                name = form.name.trim(),
                category = form.category,
                billingType = form.billingType,
                pricePerUnit = form.pricePerUnit.trim().toDouble(),
                capacityKg = if (form.billingType == "PER_LOAD" && form.capacityKg.isNotEmpty()) {
                    form.capacityKg.trim().toDouble()
                } else {
                    null
                },
                minimumKg = if (form.billingType == "PER_KG" && form.minimumKg.isNotEmpty()) {
                    form.minimumKg.trim().toDouble()
                } else {
                    null
                },
                notes = form.notes.trim(),
                active = form.active
            )
        } else {
            null
        }
        return OwnerServiceValidation(
            isValid = isValid,
            capacityError = capacityError,
            minimumError = minimumError,
            formError = formError,
            payload = payload
        )
    }

    fun validateAddOnForm(form: OwnerAddOnForm): OwnerAddOnValidation {
        val priceRaw = form.addOnPrice.trim()
        val price = priceRaw.toDoubleOrNull()
        val error: String? = when {
            form.itemName.trim().isEmpty() -> "Add-on name is required."
            form.itemName.length > 80 -> "Add-on name must be 80 characters or fewer."
            form.category.isBlank() -> "Choose an add-on category."
            form.category !in ADD_ON_CATEGORIES -> "Unknown add-on category."
            form.unit.isBlank() -> "Choose an add-on unit."
            form.unit !in ADD_ON_UNITS -> "Unit must be piece, sachet, scoop, or ml."
            form.addOnPrice.isEmpty() || price == null || !price.isFinite() ->
                "Add-on price is required."
            price < 0.0 -> "Add-on price cannot be negative."
            price > 100000.0 -> "Add-on price must be no more than 100000.00."
            !hasAtMostTwoDecimalsNumber(price) ->
                "Add-on price must have at most 2 decimal places."
            form.trackStock && form.stockOnHand.isBlank() ->
                "Stock on hand is required when stock tracking is enabled."
            form.trackStock && stockError(form.stockOnHand, 0, 999999) != null ->
                stockError(form.stockOnHand, 0, 999999)
            form.trackStock && stockError(form.stockDeductionPerUnit, 1, 999999) != null ->
                stockError(form.stockDeductionPerUnit, 1, 999999)
            form.notes.length > 300 -> "Add-on notes must be 300 characters or fewer."
            else -> null
        }

        val isValid = error == null
        val payload = if (isValid) {
            ShopAddOnRequest(
                itemName = form.itemName.trim(),
                category = form.category,
                unit = form.unit,
                addOnPrice = price!!,
                stockOnHand = if (form.stockOnHand.isEmpty()) {
                    null
                } else {
                    form.stockOnHand.trim().toIntOrNull() ?: 0
                },
                stockDeductionPerUnit = form.stockDeductionPerUnit.trim()
                    .takeIf { it.isNotEmpty() }
                    ?.toIntOrNull() ?: 1,
                trackStock = form.trackStock,
                active = form.active,
                notes = form.notes.trim()
            )
        } else {
            null
        }
        return OwnerAddOnValidation(
            isValid = isValid,
            formError = error,
            payload = payload
        )
    }

    fun serviceErrorField(message: String): OwnerServiceErrorField? = when {
        message.contains("Capacity per load", ignoreCase = true) ->
            OwnerServiceErrorField.CAPACITY
        message.contains("Minimum chargeable weight", ignoreCase = true) ->
            OwnerServiceErrorField.MINIMUM
        else -> null
    }

    fun toggleTarget(kind: OwnerCatalogKind, service: ShopServiceDto): OwnerToggleTarget =
        OwnerToggleTarget(
            kind = kind,
            id = service.id,
            name = service.name,
            active = service.active
        )

    fun toggleTarget(kind: OwnerCatalogKind, addOn: ShopAddOnDto): OwnerToggleTarget =
        OwnerToggleTarget(
            kind = kind,
            id = addOn.id,
            name = addOn.itemName,
            active = addOn.active
        )

    fun toggleCopy(target: OwnerToggleTarget): OwnerToggleCopy {
        val noun = if (target.kind == OwnerCatalogKind.SERVICES) "service" else "add-on"
        val capitalized = if (target.kind == OwnerCatalogKind.SERVICES) "Service" else "Add-on"
        val title = "${if (target.active) "Deactivate" else "Activate"} $noun?"
        val message = "${if (target.active) "Hide" else "Make available"} ${target.name} " +
            "${if (target.active) "from" else "to"} order selection?"
        val success = "$capitalized ${if (target.active) "deactivated" else "activated"}."
        return OwnerToggleCopy(
            title = title,
            message = message,
            confirmLabel = if (target.active) "Deactivate" else "Activate",
            danger = target.active,
            successMessage = success
        )
    }

    fun replaceService(
        services: List<ShopServiceDto>,
        updated: ShopServiceDto
    ): List<ShopServiceDto> = services.map { if (it.id == updated.id) updated else it }

    fun replaceAddOn(
        addOns: List<ShopAddOnDto>,
        updated: ShopAddOnDto
    ): List<ShopAddOnDto> = addOns.map { if (it.id == updated.id) updated else it }

    fun serverErrorMessage(
        status: Int?,
        backendMessage: String?,
        code: String?,
        fallback: String = DEFAULT_ACTION_ERROR
    ): String {
        val message = backendMessage?.takeIf { it.isNotBlank() }.orEmpty()
        if (code == "SHOP_NOT_ACTIVE") {
            return message.ifEmpty {
                "This shop is not active yet. Shop operations are currently blocked."
            }
        }
        return when (status) {
            401 -> "Your sign-in session has expired or is invalid. Sign in again to continue."
            403 -> message.ifEmpty {
                "You do not have permission to do this, or your shop is not active."
            }
            409 -> message.ifEmpty {
                "The shop status changed before this action completed. Refresh and try again."
            }
            else -> message.ifEmpty { fallback }
        }
    }

    fun errorMessage(
        error: Throwable,
        fallback: String = DEFAULT_ACTION_ERROR
    ): String {
        if (error is HttpException) {
            val raw = runCatching { error.response()?.errorBody()?.string() }.getOrNull()
            val parsed = raw?.takeIf { it.isNotBlank() }?.let { body ->
                runCatching {
                    SessionJson.json.decodeFromString(ApiErrorResponse.serializer(), body)
                }.getOrNull()
            }
            return serverErrorMessage(error.code(), parsed?.message, parsed?.code, fallback)
        }
        return AuthErrorMapper.toUserMessage(error)
    }

    private fun stockError(raw: String, min: Int, max: Int): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return if (min == 0) {
                "Stock on hand is required when stock tracking is enabled."
            } else {
                "Stock deduction must be at least 1."
            }
        }
        val value = trimmed.toIntOrNull()
        if (value == null) {
            return if (min == 0) {
                "Stock on hand must be a whole number."
            } else {
                "Stock deduction must be a whole number."
            }
        }
        if (value < min) {
            return if (min == 0) "Stock cannot be negative." else "Stock deduction must be at least 1."
        }
        if (value > max) {
            return if (min == 0) {
                "Stock on hand must be no more than $max."
            } else {
                "Stock deduction must be no more than $max."
            }
        }
        return null
    }

    private fun hasAtMostTwoDecimalsNumber(value: Double): Boolean {
        if (!value.isFinite()) return false
        return BigDecimal.valueOf(value).stripTrailingZeros().scale() <= 2
    }

    private fun formatInputNumber(value: Double): String {
        if (!value.isFinite()) return ""
        return if (value % 1.0 == 0.0 && kotlin.math.abs(value) < 1e15) {
            value.toLong().toString()
        } else {
            value.toString()
        }
    }
}
