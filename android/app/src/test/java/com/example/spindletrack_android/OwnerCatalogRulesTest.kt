package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.owner.OwnerAddOnForm
import com.example.spindletrack_android.data.owner.OwnerCatalogKind
import com.example.spindletrack_android.data.owner.OwnerCatalogRules
import com.example.spindletrack_android.data.owner.OwnerCatalogStatus
import com.example.spindletrack_android.data.owner.OwnerServiceErrorField
import com.example.spindletrack_android.data.owner.OwnerServiceForm
import com.example.spindletrack_android.ui.owner.OwnerCatalogUiState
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

class OwnerCatalogRulesTest {

    private fun service(
        id: String = "svc-1",
        name: String = "Wash and Fold",
        category: String? = "Wash",
        billingType: String? = "PER_KG",
        unit: String? = "kg",
        price: Double? = 25.0,
        capacityKg: Double? = null,
        minimumKg: Double? = 3.0,
        notes: String? = null,
        active: Boolean = true
    ) = ShopServiceDto(
        id = id,
        name = name,
        pricePerUnit = price,
        unit = unit,
        active = active,
        category = category,
        billingType = billingType,
        capacityKg = capacityKg,
        minimumKg = minimumKg,
        notes = notes
    )

    private fun addOn(
        id: String = "add-1",
        itemName: String = "Fabric Softener",
        category: String? = "Fabric conditioner",
        unit: String = "sachet",
        price: Double? = 10.0,
        stockOnHand: Int? = 20,
        deduction: Int? = 1,
        trackStock: Boolean = true,
        notes: String? = null,
        active: Boolean = true
    ) = ShopAddOnDto(
        id = id,
        itemName = itemName,
        category = category,
        unit = unit,
        addOnPrice = price,
        stockOnHand = stockOnHand,
        stockDeductionPerUnit = deduction,
        trackStock = trackStock,
        active = active,
        notes = notes
    )

    private fun validServiceForm() = OwnerServiceForm(
        name = "Wash and Fold",
        category = "Wash",
        billingType = "PER_KG",
        pricePerUnit = "25.50",
        minimumKg = "3",
        notes = " Gentle cycle ",
        active = true
    )

    private fun validAddOnForm() = OwnerAddOnForm(
        itemName = " Fabric Softener ",
        category = "Fabric conditioner",
        unit = "sachet",
        addOnPrice = "12.50",
        stockOnHand = "5",
        stockDeductionPerUnit = "2",
        trackStock = true,
        active = true,
        notes = " Fresh scent "
    )

    @Test
    fun `billing labels units and weight labels mirror website helpers`() {
        assertEquals("PER_KG", OwnerCatalogRules.normalizeBillingType(null, "kg"))
        assertEquals("PER_LOAD", OwnerCatalogRules.normalizeBillingType("load", null))
        assertEquals("PER_PIECE", OwnerCatalogRules.normalizeBillingType("piece", null))
        assertEquals("FLAT", OwnerCatalogRules.normalizeBillingType("flat", null))
        assertEquals("PER_KG", OwnerCatalogRules.normalizeBillingType("unexpected", null))
        assertEquals("PER_LOAD", OwnerCatalogRules.normalizeBillingType(" per_load ", null))

        assertEquals("kg", OwnerCatalogRules.billingUnit("PER_KG"))
        assertEquals("load", OwnerCatalogRules.billingUnit("PER_LOAD"))
        assertEquals("piece", OwnerCatalogRules.billingUnit("PER_PIECE"))
        assertEquals("flat", OwnerCatalogRules.billingUnit("FLAT"))

        assertEquals("Per kg", OwnerCatalogRules.billingLabel("PER_KG"))
        assertEquals("Per load", OwnerCatalogRules.billingLabel("PER_LOAD"))
        assertEquals("Per piece", OwnerCatalogRules.billingLabel("PER_PIECE"))
        assertEquals("Flat", OwnerCatalogRules.billingLabel("FLAT"))

        assertEquals("~10 kg / load", OwnerCatalogRules.capacityLabel(10.0))
        assertEquals("~12.5 kg / load", OwnerCatalogRules.capacityLabel(12.5))
        assertEquals("—", OwnerCatalogRules.capacityLabel(null))
        assertEquals("Min. 3 kg", OwnerCatalogRules.minimumLabel(3.0))
        assertEquals("Min. 4.25 kg", OwnerCatalogRules.minimumLabel(4.25))
        assertEquals("—", OwnerCatalogRules.minimumLabel(null))

        assertEquals(
            "~10 kg / load",
            OwnerCatalogRules.serviceWeightLabel(service(billingType = "PER_LOAD", capacityKg = 10.0))
        )
        assertEquals(
            "Min. 3 kg",
            OwnerCatalogRules.serviceWeightLabel(service(billingType = "PER_KG", minimumKg = 3.0))
        )
        assertEquals(
            "—",
            OwnerCatalogRules.serviceWeightLabel(service(billingType = "PER_PIECE"))
        )

        assertEquals("Not tracked", OwnerCatalogRules.formatStock(addOn(trackStock = false)))
        assertEquals("20 · −2/unit", OwnerCatalogRules.formatStock(addOn(deduction = 2)))
        assertEquals("— · −1/unit", OwnerCatalogRules.formatStock(addOn(stockOnHand = null)))
        assertEquals("20", OwnerCatalogRules.formatStock(addOn(deduction = 0)))
    }

    @Test
    fun `edit forms map catalog rows like website openEdit`() {
        val serviceForm = OwnerCatalogRules.serviceFormFrom(
            service(
                name = "Family Load",
                category = null,
                billingType = "load",
                price = 120.0,
                capacityKg = 12.5,
                minimumKg = 3.0,
                notes = null,
                active = false
            )
        )
        assertEquals("Family Load", serviceForm.name)
        assertEquals("Other", serviceForm.category)
        assertEquals("PER_LOAD", serviceForm.billingType)
        assertEquals("120", serviceForm.pricePerUnit)
        assertEquals("12.5", serviceForm.capacityKg)
        assertEquals("3", serviceForm.minimumKg)
        assertEquals("", serviceForm.notes)
        assertFalse(serviceForm.active)

        val blankService = OwnerCatalogRules.serviceFormFrom(
            service(price = null, capacityKg = null, minimumKg = null, billingType = null, unit = null)
        )
        assertEquals("PER_KG", blankService.billingType)
        assertEquals("0", blankService.pricePerUnit)
        assertEquals("", blankService.minimumKg)

        val addOnForm = OwnerCatalogRules.addOnFormFrom(
            addOn(
                itemName = "Bleach",
                category = "",
                unit = "",
                price = null,
                stockOnHand = null,
                deduction = null,
                trackStock = false,
                notes = null
            )
        )
        assertEquals("Bleach", addOnForm.itemName)
        assertEquals("Other", addOnForm.category)
        assertEquals("piece", addOnForm.unit)
        assertEquals("0", addOnForm.addOnPrice)
        assertEquals("", addOnForm.stockOnHand)
        assertEquals("1", addOnForm.stockDeductionPerUnit)
        assertFalse(addOnForm.trackStock)
        assertEquals("", addOnForm.notes)
    }

    @Test
    fun `service filtering matches name notes category status and trims query`() {
        val services = listOf(
            service(id = "1", name = "Gentle Wash", category = "Wash", notes = "Cold water", active = true),
            service(id = "2", name = "Quick Dry", category = "Dry", notes = null, active = false),
            service(id = "3", name = "Express Wash", category = "Wash", notes = "Hot water", active = true)
        )

        assertEquals(
            listOf("1"),
            OwnerCatalogRules.filterServices(
                services,
                query = "  cold  ",
                status = OwnerCatalogStatus.ALL,
                category = OwnerCatalogRules.ALL_CATEGORY
            ).map { it.id }
        )
        assertEquals(
            listOf("1", "3"),
            OwnerCatalogRules.filterServices(
                services,
                query = "wash",
                status = OwnerCatalogStatus.ALL,
                category = OwnerCatalogRules.ALL_CATEGORY
            ).map { it.id }
        )
        assertEquals(
            listOf("2"),
            OwnerCatalogRules.filterServices(
                services,
                query = "",
                status = OwnerCatalogStatus.INACTIVE,
                category = OwnerCatalogRules.ALL_CATEGORY
            ).map { it.id }
        )
        assertEquals(
            listOf("3"),
            OwnerCatalogRules.filterServices(
                services,
                query = "hot",
                status = OwnerCatalogStatus.ACTIVE,
                category = "Wash"
            ).map { it.id }
        )
        assertTrue(
            OwnerCatalogRules.filterServices(
                services,
                query = "dry",
                status = OwnerCatalogStatus.ACTIVE,
                category = "Dry"
            ).isEmpty()
        )
        assertEquals(
            listOf("Dry", "Wash"),
            OwnerCatalogRules.serviceCategories(
                services + service(id = "4", category = null) + service(id = "5", category = "")
            )
        )
    }

    @Test
    fun `add-on filtering matches item name notes category status and trims query`() {
        val addOns = listOf(
            addOn(id = "1", itemName = "Soap Powder", category = "Detergent", notes = "Lavender", active = true),
            addOn(id = "2", itemName = "Fabcon", category = "Fabric conditioner", notes = "Soft", active = false),
            addOn(id = "3", itemName = "Bleach", category = "Bleach", notes = null, active = true)
        )

        assertEquals(
            listOf("1"),
            OwnerCatalogRules.filterAddOns(
                addOns,
                query = "lavender",
                status = OwnerCatalogStatus.ALL,
                category = OwnerCatalogRules.ALL_CATEGORY
            ).map { it.id }
        )
        assertEquals(
            listOf("2"),
            OwnerCatalogRules.filterAddOns(
                addOns,
                query = "soft",
                status = OwnerCatalogStatus.ALL,
                category = OwnerCatalogRules.ALL_CATEGORY
            ).map { it.id }
        )
        assertEquals(
            listOf("3"),
            OwnerCatalogRules.filterAddOns(
                addOns,
                query = "bleach",
                status = OwnerCatalogStatus.ACTIVE,
                category = "Bleach"
            ).map { it.id }
        )
        assertEquals(
            listOf("2"),
            OwnerCatalogRules.filterAddOns(
                addOns,
                query = "",
                status = OwnerCatalogStatus.INACTIVE,
                category = OwnerCatalogRules.ALL_CATEGORY
            ).map { it.id }
        )
        assertEquals(
            listOf("Bleach", "Detergent", "Fabric conditioner"),
            OwnerCatalogRules.addOnCategories(addOns + addOn(id = "4", category = null))
        )
    }

    @Test
    fun `service validation mirrors website capacity minimum and field errors`() {
        val valid = OwnerCatalogRules.validateServiceForm(validServiceForm())
        assertTrue(valid.isValid)
        assertNull(valid.formError)
        assertNull(valid.capacityError)
        assertNull(valid.minimumError)
        val payload = valid.payload!!
        assertEquals("Wash and Fold", payload.name)
        assertEquals("Wash", payload.category)
        assertEquals("PER_KG", payload.billingType)
        assertEquals(25.5, payload.pricePerUnit, 0.0001)
        assertEquals(3.0, payload.minimumKg ?: 0.0, 0.0001)
        assertNull(payload.capacityKg)
        assertEquals("Gentle cycle", payload.notes)
        assertTrue(payload.active)

        val missingMinimum = OwnerCatalogRules.validateServiceForm(validServiceForm().copy(minimumKg = ""))
        assertFalse(missingMinimum.isValid)
        assertNull(missingMinimum.formError)
        assertEquals(
            "Minimum chargeable weight (kg) is required and must be greater than 0.",
            missingMinimum.minimumError
        )

        val zeroMinimum = OwnerCatalogRules.validateServiceForm(validServiceForm().copy(minimumKg = "0"))
        assertFalse(zeroMinimum.isValid)
        assertEquals(
            "Minimum chargeable weight (kg) is required and must be greater than 0.",
            zeroMinimum.minimumError
        )

        val tooLargeMinimum = OwnerCatalogRules.validateServiceForm(validServiceForm().copy(minimumKg = "1000"))
        assertFalse(tooLargeMinimum.isValid)
        assertEquals(
            "Minimum chargeable weight (kg) must be greater than 0, no more than 999.99, and have at most 2 decimal places.",
            tooLargeMinimum.minimumError
        )

        val decimalMinimum = OwnerCatalogRules.validateServiceForm(validServiceForm().copy(minimumKg = "3.123"))
        assertFalse(decimalMinimum.isValid)
        assertEquals(
            "Minimum chargeable weight (kg) must be greater than 0, no more than 999.99, and have at most 2 decimal places.",
            decimalMinimum.minimumError
        )

        val perLoad = validServiceForm().copy(
            billingType = "PER_LOAD",
            capacityKg = "12.5",
            minimumKg = "garbage"
        )
        val perLoadValid = OwnerCatalogRules.validateServiceForm(perLoad)
        assertTrue(perLoadValid.isValid)
        assertEquals(12.5, perLoadValid.payload!!.capacityKg ?: 0.0, 0.0001)
        assertNull(perLoadValid.payload!!.minimumKg)

        val missingCapacity = OwnerCatalogRules.validateServiceForm(
            perLoad.copy(capacityKg = "")
        )
        assertFalse(missingCapacity.isValid)
        assertNull(missingCapacity.formError)
        assertEquals(
            "Capacity per load (kg) is required and must be greater than 0.",
            missingCapacity.capacityError
        )

        val largeCapacity = OwnerCatalogRules.validateServiceForm(
            perLoad.copy(capacityKg = "100.01")
        )
        assertFalse(largeCapacity.isValid)
        assertEquals(
            "Capacity per load (kg) must be greater than 0, no more than 100, and have at most 2 decimal places.",
            largeCapacity.capacityError
        )

        val decimalCapacity = OwnerCatalogRules.validateServiceForm(
            perLoad.copy(capacityKg = "12.345")
        )
        assertFalse(decimalCapacity.isValid)
        assertEquals(
            "Capacity per load (kg) must be greater than 0, no more than 100, and have at most 2 decimal places.",
            decimalCapacity.capacityError
        )

        assertEquals(
            OwnerServiceErrorField.CAPACITY,
            OwnerCatalogRules.serviceErrorField("Capacity per load (kg) is required and must be greater than 0.")
        )
        assertEquals(
            OwnerServiceErrorField.MINIMUM,
            OwnerCatalogRules.serviceErrorField("minimum chargeable weight is invalid")
        )
        assertNull(OwnerCatalogRules.serviceErrorField("Price cannot be negative."))
    }

    @Test
    fun `service validation enforces required fields lengths and price rules`() {
        assertEquals(
            "Service name is required.",
            OwnerCatalogRules.validateServiceForm(validServiceForm().copy(name = "  ")).formError
        )
        assertEquals(
            "Service name must be 80 characters or fewer.",
            OwnerCatalogRules.validateServiceForm(validServiceForm().copy(name = "x".repeat(81))).formError
        )
        assertEquals(
            "Price is required.",
            OwnerCatalogRules.validateServiceForm(validServiceForm().copy(pricePerUnit = "")).formError
        )
        assertEquals(
            "Price cannot be negative.",
            OwnerCatalogRules.validateServiceForm(validServiceForm().copy(pricePerUnit = "-1")).formError
        )
        assertEquals(
            "Price must be no more than 100000.00.",
            OwnerCatalogRules.validateServiceForm(validServiceForm().copy(pricePerUnit = "100000.01")).formError
        )
        assertEquals(
            "Price must have at most 2 decimal places.",
            OwnerCatalogRules.validateServiceForm(validServiceForm().copy(pricePerUnit = "10.005")).formError
        )
        assertEquals(
            "Service notes must be 300 characters or fewer.",
            OwnerCatalogRules.validateServiceForm(validServiceForm().copy(notes = "n".repeat(301))).formError
        )
        assertEquals(
            "Choose a valid service category.",
            OwnerCatalogRules.validateServiceForm(validServiceForm().copy(category = "Unknown")).formError
        )
        assertEquals(
            "Choose a valid billing type.",
            OwnerCatalogRules.validateServiceForm(validServiceForm().copy(billingType = "OTHER")).formError
        )

        val freePrice = OwnerCatalogRules.validateServiceForm(
            validServiceForm().copy(pricePerUnit = "0", active = false)
        )
        assertTrue(freePrice.isValid)
        assertEquals(0.0, freePrice.payload!!.pricePerUnit, 0.0001)
        assertFalse(freePrice.payload!!.active)
    }

    @Test
    fun `add-on validation and payload mapping mirror website`() {
        val valid = OwnerCatalogRules.validateAddOnForm(validAddOnForm())
        assertTrue(valid.isValid)
        assertNull(valid.formError)
        val payload = valid.payload!!
        assertEquals("Fabric Softener", payload.itemName)
        assertEquals("Fabric conditioner", payload.category)
        assertEquals("sachet", payload.unit)
        assertEquals(12.5, payload.addOnPrice, 0.0001)
        assertEquals(5, payload.stockOnHand)
        assertEquals(2, payload.stockDeductionPerUnit)
        assertTrue(payload.trackStock)
        assertTrue(payload.active)
        assertEquals("Fresh scent", payload.notes)

        val untracked = OwnerCatalogRules.validateAddOnForm(
            OwnerAddOnForm(
                itemName = "Soap",
                category = "Detergent",
                unit = "piece",
                addOnPrice = "0",
                stockOnHand = "",
                stockDeductionPerUnit = "",
                trackStock = false,
                active = true,
                notes = ""
            )
        )
        assertTrue(untracked.isValid)
        assertNull(untracked.payload!!.stockOnHand)
        assertEquals(1, untracked.payload!!.stockDeductionPerUnit)
        assertEquals(0.0, untracked.payload!!.addOnPrice, 0.0001)

        val untrackedWithStock = OwnerCatalogRules.validateAddOnForm(
            validAddOnForm().copy(trackStock = false)
        )
        assertTrue(untrackedWithStock.isValid)
        assertEquals(5, untrackedWithStock.payload!!.stockOnHand)
        assertEquals(2, untrackedWithStock.payload!!.stockDeductionPerUnit)

        val missingStock = OwnerCatalogRules.validateAddOnForm(
            validAddOnForm().copy(stockOnHand = "")
        )
        assertFalse(missingStock.isValid)
        assertEquals(
            "Stock on hand is required when stock tracking is enabled.",
            missingStock.formError
        )

        assertEquals(
            "Stock cannot be negative.",
            OwnerCatalogRules.validateAddOnForm(validAddOnForm().copy(stockOnHand = "-1")).formError
        )
        assertEquals(
            "Stock deduction must be at least 1.",
            OwnerCatalogRules.validateAddOnForm(validAddOnForm().copy(stockDeductionPerUnit = "0")).formError
        )
        assertEquals(
            "Stock deduction must be at least 1.",
            OwnerCatalogRules.validateAddOnForm(validAddOnForm().copy(stockDeductionPerUnit = "")).formError
        )
    }

    @Test
    fun `add-on validation enforces required fields lengths units and price rules`() {
        assertEquals(
            "Add-on name is required.",
            OwnerCatalogRules.validateAddOnForm(validAddOnForm().copy(itemName = " ")).formError
        )
        assertEquals(
            "Add-on name must be 80 characters or fewer.",
            OwnerCatalogRules.validateAddOnForm(validAddOnForm().copy(itemName = "x".repeat(81))).formError
        )
        assertEquals(
            "Choose an add-on category.",
            OwnerCatalogRules.validateAddOnForm(validAddOnForm().copy(category = "")).formError
        )
        assertEquals(
            "Unknown add-on category.",
            OwnerCatalogRules.validateAddOnForm(validAddOnForm().copy(category = "Snack")).formError
        )
        assertEquals(
            "Choose an add-on unit.",
            OwnerCatalogRules.validateAddOnForm(validAddOnForm().copy(unit = "")).formError
        )
        assertEquals(
            "Unit must be piece, sachet, scoop, or ml.",
            OwnerCatalogRules.validateAddOnForm(validAddOnForm().copy(unit = "kg")).formError
        )
        assertEquals(
            "Add-on price is required.",
            OwnerCatalogRules.validateAddOnForm(validAddOnForm().copy(addOnPrice = "")).formError
        )
        assertEquals(
            "Add-on price cannot be negative.",
            OwnerCatalogRules.validateAddOnForm(validAddOnForm().copy(addOnPrice = "-1")).formError
        )
        assertEquals(
            "Add-on price must be no more than 100000.00.",
            OwnerCatalogRules.validateAddOnForm(validAddOnForm().copy(addOnPrice = "100000.01")).formError
        )
        assertEquals(
            "Add-on price must have at most 2 decimal places.",
            OwnerCatalogRules.validateAddOnForm(validAddOnForm().copy(addOnPrice = "1.234")).formError
        )
        assertEquals(
            "Add-on notes must be 300 characters or fewer.",
            OwnerCatalogRules.validateAddOnForm(validAddOnForm().copy(notes = "n".repeat(301))).formError
        )
    }

    @Test
    fun `activate and deactivate copy state and list replacement mirror website`() {
        val activeService = service(id = "s1", name = "Wash and Fold", active = true)
        val target = OwnerCatalogRules.toggleTarget(OwnerCatalogKind.SERVICES, activeService)
        val deactivate = OwnerCatalogRules.toggleCopy(target)
        assertEquals("Deactivate service?", deactivate.title)
        assertEquals("Hide Wash and Fold from order selection?", deactivate.message)
        assertEquals("Deactivate", deactivate.confirmLabel)
        assertTrue(deactivate.danger)
        assertEquals("Service deactivated.", deactivate.successMessage)

        val inactiveAddOn = addOn(id = "a1", itemName = "Fabric Softener", active = false)
        val activateTarget = OwnerCatalogRules.toggleTarget(OwnerCatalogKind.ADD_ONS, inactiveAddOn)
        val activate = OwnerCatalogRules.toggleCopy(activateTarget)
        assertEquals("Activate add-on?", activate.title)
        assertEquals("Make available Fabric Softener to order selection?", activate.message)
        assertEquals("Activate", activate.confirmLabel)
        assertFalse(activate.danger)
        assertEquals("Add-on activated.", activate.successMessage)

        val serviceList = listOf(activeService, service(id = "s2", active = false))
        val updatedService = activeService.copy(active = false)
        val replacedServices = OwnerCatalogRules.replaceService(serviceList, updatedService)
        assertFalse(replacedServices.first { it.id == "s1" }.active)
        assertFalse(replacedServices.first { it.id == "s2" }.active)
        assertEquals(2, replacedServices.size)

        val addOnList = listOf(inactiveAddOn, addOn(id = "a2", active = true))
        val updatedAddOn = inactiveAddOn.copy(active = true)
        val replacedAddOns = OwnerCatalogRules.replaceAddOn(addOnList, updatedAddOn)
        assertTrue(replacedAddOns.first { it.id == "a1" }.active)
        assertTrue(replacedAddOns.first { it.id == "a2" }.active)
    }

    @Test
    fun `form dirty tracking compares current form with opened origin`() {
        val blank = OwnerCatalogRules.blankServiceForm()
        val clean = OwnerCatalogUiState(serviceForm = blank, serviceOrigin = blank)
        assertFalse(clean.isDirty)
        val dirty = clean.copy(serviceForm = blank.copy(name = "Wash"))
        assertTrue(dirty.isDirty)
        assertTrue(dirty.isFormOpen)
        assertFalse(dirty.isEditing)

        val editing = OwnerCatalogUiState(
            serviceForm = blank,
            serviceOrigin = blank,
            editingId = "svc-1"
        )
        assertTrue(editing.isEditing)
        assertFalse(editing.isDirty)
    }

    @Test
    fun `server errors mirror website apiErrorMessage`() {
        assertEquals(
            "The shop stage changed before advancing.",
            OwnerCatalogRules.serverErrorMessage(409, "The shop stage changed before advancing.", null)
        )
        assertEquals(
            "The shop status changed before this action completed. Refresh and try again.",
            OwnerCatalogRules.serverErrorMessage(409, null, null)
        )
        assertEquals(
            "You do not have permission to do this, or your shop is not active.",
            OwnerCatalogRules.serverErrorMessage(403, "", null)
        )
        assertEquals(
            "Your sign-in session has expired or is invalid. Sign in again to continue.",
            OwnerCatalogRules.serverErrorMessage(401, null, null)
        )
        assertEquals(
            "This shop is not active yet. Shop operations are currently blocked.",
            OwnerCatalogRules.serverErrorMessage(403, null, "SHOP_NOT_ACTIVE")
        )
        assertEquals(
            "Shop is suspended.",
            OwnerCatalogRules.serverErrorMessage(403, "Shop is suspended.", "SHOP_NOT_ACTIVE")
        )
        assertEquals(
            "Price cannot be negative.",
            OwnerCatalogRules.serverErrorMessage(400, "Price cannot be negative.", null)
        )
        assertEquals(
            OwnerCatalogRules.DEFAULT_ACTION_ERROR,
            OwnerCatalogRules.serverErrorMessage(400, null, null)
        )
        assertEquals(
            "Catalog could not be loaded.",
            OwnerCatalogRules.serverErrorMessage(500, null, null, fallback = "Catalog could not be loaded.")
        )

        val conflict = HttpException(
            Response.error<Any>(
                409,
                "{\"message\":\"Shop status changed.\"}"
                    .toResponseBody("application/json".toMediaType())
            )
        )
        assertEquals("Shop status changed.", OwnerCatalogRules.errorMessage(conflict))

        val conflictWithoutBody = HttpException(
            Response.error<Any>(
                409,
                "".toResponseBody("application/json".toMediaType())
            )
        )
        assertEquals(
            "The shop status changed before this action completed. Refresh and try again.",
            OwnerCatalogRules.errorMessage(conflictWithoutBody)
        )

        val validation = HttpException(
            Response.error<Any>(
                400,
                "{\"message\":\"Minimum chargeable weight (kg) is required and must be greater than 0.\"}"
                    .toResponseBody("application/json".toMediaType())
            )
        )
        val validationMessage = OwnerCatalogRules.errorMessage(validation)
        assertEquals(
            "Minimum chargeable weight (kg) is required and must be greater than 0.",
            validationMessage
        )
        assertNotNull(OwnerCatalogRules.serviceErrorField(validationMessage))
    }
}
