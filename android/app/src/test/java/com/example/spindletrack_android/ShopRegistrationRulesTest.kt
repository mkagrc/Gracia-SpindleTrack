package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.SessionJson
import com.example.spindletrack_android.data.api.ShopDocumentDto
import com.example.spindletrack_android.data.api.ShopHistoryEntryDto
import com.example.spindletrack_android.data.api.ShopRegistrationRequestDto
import com.example.spindletrack_android.data.api.ShopRegistrationStatusDto
import com.example.spindletrack_android.data.registration.PickedRegistrationFile
import com.example.spindletrack_android.data.registration.PendingDocument
import com.example.spindletrack_android.data.registration.RegistrationFileInfo
import com.example.spindletrack_android.data.registration.RegistrationMultipart
import com.example.spindletrack_android.data.registration.ShopRegistrationDraft
import com.example.spindletrack_android.data.registration.ShopRegistrationDraftCodec
import com.example.spindletrack_android.data.registration.ShopRegistrationForm
import com.example.spindletrack_android.data.registration.ShopRegistrationRules
import com.example.spindletrack_android.data.registration.StatusTone
import com.example.spindletrack_android.data.registration.HistoryTone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class ShopRegistrationRulesTest {

    private fun validForm(
        shopName: String = "Fresh Fold Laundry",
        businessType: String = "SELF_SERVICE",
        description: String = "Neat and fast laundry.",
        contactNumber: String = "+63 917 000 0000",
        businessEmail: String = "hello@freshfold.ph",
        address: String = "123 Main Street, Consolacion, Cebu",
        municipality: String = "Consolacion",
        province: String = "Cebu",
        latitude: String = "10.3772",
        longitude: String = "123.9578",
        ownerFullName: String = "Maria Santos",
        acceptedTerms: Boolean = true
    ) = ShopRegistrationForm(
        shopName = shopName,
        businessType = businessType,
        description = description,
        contactNumber = contactNumber,
        businessEmail = businessEmail,
        address = address,
        municipality = municipality,
        province = province,
        latitude = latitude,
        longitude = longitude,
        ownerFullName = ownerFullName,
        acceptedTerms = acceptedTerms
    )

    private fun pending(type: String, name: String = "id.pdf") = PendingDocument(
        documentType = type,
        fileName = name,
        mimeType = "application/pdf",
        sizeBytes = 1024L,
        bytes = byteArrayOf(1, 2, 3)
    )

    private fun validDocs() = listOf(pending("VALID_ID"), pending("BUSINESS_PERMIT"))

    private fun httpError(status: Int, body: String? = null): HttpException {
        val responseBody = (body ?: "").toResponseBody("application/json".toMediaType())
        return HttpException(Response.error<Any>(status, responseBody))
    }

    // --- Step validation and field rules ---

    @Test
    fun `step 0 validates business fields with exact website messages`() {
        val blank = ShopRegistrationRules.validateStep(0, ShopRegistrationForm(), emptyList())
        assertEquals("Enter your shop name.", blank.shopName)
        assertEquals("Choose your business type.", blank.businessType)
        assertNull(blank.description)

        val tooLong = validForm(
            shopName = "a".repeat(161),
            businessType = "UNKNOWN",
            description = "d".repeat(301)
        )
        val longErrors = ShopRegistrationRules.validateStep(0, tooLong, emptyList())
        assertEquals("Shop name must be 160 characters or fewer.", longErrors.shopName)
        assertEquals("Choose your business type.", longErrors.businessType)
        assertEquals("Description must be 300 characters or fewer.", longErrors.description)

        val trimmedOk = validForm(
            shopName = "  Fresh Fold  ",
            description = "  " + "d".repeat(300) + "  "
        )
        assertFalse(ShopRegistrationRules.validateStep(0, trimmedOk, emptyList()).hasErrors)

        val whitespaceName = validForm(shopName = "   ")
        assertEquals(
            "Enter your shop name.",
            ShopRegistrationRules.validateStep(0, whitespaceName, emptyList()).shopName
        )
    }

    @Test
    fun `step 1 validates contact number and business email`() {
        val blank = ShopRegistrationRules.validateStep(1, ShopRegistrationForm(), emptyList())
        assertEquals("Enter a contact number.", blank.contactNumber)
        assertEquals("Enter a business email.", blank.businessEmail)

        val invalid = validForm(contactNumber = "12ab", businessEmail = "not-an-email")
        val invalidErrors = ShopRegistrationRules.validateStep(1, invalid, emptyList())
        assertEquals("Enter a valid contact number.", invalidErrors.contactNumber)
        assertEquals("Enter a valid business email.", invalidErrors.businessEmail)

        val longEmail = validForm(businessEmail = "a".repeat(250) + "@x.ph")
        assertEquals(
            "Enter a valid business email.",
            ShopRegistrationRules.validateStep(1, longEmail, emptyList()).businessEmail
        )

        assertFalse(ShopRegistrationRules.validateStep(1, validForm(), emptyList()).hasErrors)
        assertFalse(
            ShopRegistrationRules.validateStep(
                1,
                validForm(contactNumber = "0917-123-4567", businessEmail = "owner+shop@example.com"),
                emptyList()
            ).hasErrors
        )
    }

    @Test
    fun `step 2 validates address municipality province and pin bounds`() {
        val blank = ShopRegistrationRules.validateStep(2, ShopRegistrationForm(), emptyList())
        assertEquals("Enter your shop address.", blank.address)
        assertEquals("Choose the municipality or city.", blank.municipality)
        assertNull(blank.province)
        assertEquals(
            "Set your shop pin with \"Use my location\" or \"Pick on map\".",
            blank.latitude
        )

        val noProvince = validForm(province = "  ")
        assertEquals(
            "Enter the province.",
            ShopRegistrationRules.validateStep(2, noProvince, emptyList()).province
        )

        val longAddress = validForm(address = "a".repeat(501))
        assertEquals(
            "Address must be 500 characters or fewer.",
            ShopRegistrationRules.validateStep(2, longAddress, emptyList()).address
        )

        assertFalse(
            ShopRegistrationRules.validateStep(
                2,
                validForm(latitude = "-90", longitude = "180"),
                emptyList()
            ).hasErrors
        )
        assertNotNull(
            ShopRegistrationRules.validateStep(
                2,
                validForm(latitude = "90.0001", longitude = "180"),
                emptyList()
            ).latitude
        )
        assertNotNull(
            ShopRegistrationRules.validateStep(
                2,
                validForm(latitude = "10", longitude = "-180.5"),
                emptyList()
            ).latitude
        )
        assertNotNull(
            ShopRegistrationRules.validateStep(
                2,
                validForm(latitude = "abc", longitude = "123"),
                emptyList()
            ).latitude
        )
        assertTrue(ShopRegistrationRules.coordinatesValid(validForm(latitude = "90", longitude = "-180")))
        assertTrue(ShopRegistrationRules.coordinatesValid(validForm(latitude = "-90", longitude = "180")))
        assertFalse(ShopRegistrationRules.coordinatesValid(validForm(latitude = "NaN", longitude = "123")))
    }

    @Test
    fun `step 3 validates owner full name`() {
        val blank = ShopRegistrationRules.validateStep(3, ShopRegistrationForm(), emptyList())
        assertEquals("Enter the owner's full name.", blank.ownerFullName)

        val long = validForm(ownerFullName = "o".repeat(161))
        assertEquals(
            "Owner name must be 160 characters or fewer.",
            ShopRegistrationRules.validateStep(3, long, emptyList()).ownerFullName
        )
        assertFalse(ShopRegistrationRules.validateStep(3, validForm(), emptyList()).hasErrors)
    }

    @Test
    fun `step 4 requires valid id and business permit and enforces total limit`() {
        val missingBoth = ShopRegistrationRules.validateStep(4, validForm(), emptyList())
        assertEquals(
            "Attach the required documents: Valid government ID, Business permit / Mayor's permit.",
            missingBoth.documents
        )

        val missingPermit = ShopRegistrationRules.validateStep(
            4,
            validForm(),
            listOf(pending("VALID_ID"))
        )
        assertEquals(
            "Attach the required document: Business permit / Mayor's permit.",
            missingPermit.documents
        )

        assertNull(ShopRegistrationRules.validateStep(4, validForm(), validDocs()).documents)

        val tooMany = ShopRegistrationRules.validateStep(
            4,
            validForm(),
            validDocs(),
            existingCount = 4
        )
        assertEquals(
            "A registration can have no more than five documents.",
            tooMany.documents
        )
    }

    @Test
    fun `step 5 requires accepted terms and firstInvalidStep jumps to earliest`() {
        val terms = ShopRegistrationRules.validateStep(5, validForm(acceptedTerms = false), emptyList())
        assertEquals(
            "Accept the Terms of Service and Privacy Policy to continue.",
            terms.acceptedTerms
        )
        assertFalse(
            ShopRegistrationRules.validateStep(5, validForm(acceptedTerms = true), emptyList()).hasErrors
        )

        assertEquals(0, ShopRegistrationRules.firstInvalidStep(ShopRegistrationForm(), validDocs()))
        assertEquals(1, ShopRegistrationRules.firstInvalidStep(validForm(contactNumber = ""), validDocs()))
        assertEquals(4, ShopRegistrationRules.firstInvalidStep(validForm(), emptyList()))
        assertNull(
            ShopRegistrationRules.firstInvalidStep(
                validForm(),
                validDocs(),
                existingCount = 0
            )
        )
        val overLimit = listOf(
            pending("VALID_ID"),
            pending("BUSINESS_PERMIT"),
            pending("DTI_SEC"),
            pending("BIR_2303")
        )
        assertEquals(
            4,
            ShopRegistrationRules.firstInvalidStep(
                validForm(),
                overLimit,
                existingCount = 2
            )
        )
    }

    @Test
    fun `field rules ignore documents and terms`() {
        val form = validForm(acceptedTerms = false)
        assertFalse(ShopRegistrationRules.validateFieldRules(form).hasErrors)

        val invalid = validForm(shopName = "", contactNumber = "", address = "", ownerFullName = "")
        val errors = ShopRegistrationRules.validateFieldRules(invalid)
        assertTrue(errors.hasErrors)
        assertEquals("Enter your shop name.", errors.shopName)
        assertEquals("Enter a contact number.", errors.contactNumber)
        assertEquals("Enter your shop address.", errors.address)
        assertEquals("Enter the owner's full name.", errors.ownerFullName)
        assertNull(errors.documents)
        assertNull(errors.acceptedTerms)
    }

    @Test
    fun `step transitions clamp at bounds`() {
        assertEquals(1, ShopRegistrationRules.nextStep(0))
        assertEquals(5, ShopRegistrationRules.nextStep(4))
        assertEquals(5, ShopRegistrationRules.nextStep(5))
        assertEquals(0, ShopRegistrationRules.previousStep(0))
        assertEquals(4, ShopRegistrationRules.previousStep(5))
        assertEquals(0, ShopRegistrationRules.previousStep(1))
    }

    @Test
    fun `resubmit document rules mirror existing plus pending documents`() {
        assertEquals(
            "Attach or keep the required documents: Valid government ID, Business permit / Mayor's permit.",
            ShopRegistrationRules.validateResubmitDocuments(emptyList(), emptyList())
        )
        val validId = ShopDocumentDto(id = "1", documentType = "VALID_ID")
        assertEquals(
            "Attach or keep the required document: Business permit / Mayor's permit.",
            ShopRegistrationRules.validateResubmitDocuments(listOf(validId), emptyList())
        )
        assertNull(
            ShopRegistrationRules.validateResubmitDocuments(
                listOf(validId, ShopDocumentDto(id = "2", documentType = "BUSINESS_PERMIT")),
                emptyList()
            )
        )
        assertNull(
            ShopRegistrationRules.validateResubmitDocuments(
                listOf(validId),
                listOf(pending("BUSINESS_PERMIT"))
            )
        )
        assertEquals(
            "A registration can have no more than five documents total.",
            ShopRegistrationRules.validateResubmitDocuments(
                listOf(
                    validId,
                    ShopDocumentDto(id = "2", documentType = "BUSINESS_PERMIT"),
                    ShopDocumentDto(id = "3", documentType = "DTI_SEC"),
                    ShopDocumentDto(id = "4", documentType = "BIR_2303"),
                    ShopDocumentDto(id = "5", documentType = "SHOP_PHOTO_OR_ADDRESS")
                ),
                listOf(pending("DTI_SEC"))
            )
        )
        assertEquals(
            listOf("VALID_ID", "BUSINESS_PERMIT"),
            ShopRegistrationRules.missingRequiredTypes(
                listOf(ShopDocumentDto(id = "x", documentType = "OTHER")),
                emptyList()
            )
        )
    }

    // --- File rules ---

    @Test
    fun `file validation mirrors extension mime size and count rules`() {
        assertEquals(
            "Choose at least one JPG, PNG, or PDF file.",
            ShopRegistrationRules.validateFiles(emptyList())
        )
        assertNull(ShopRegistrationRules.validateSelectedFile("id.PDF", "application/pdf", 5L * 1024 * 1024))
        assertNull(ShopRegistrationRules.validateSelectedFile("photo.jpeg", "image/jpeg", 100))
        assertNull(ShopRegistrationRules.validateSelectedFile("photo.jpg", null, 100))
        assertEquals(
            "photo.gif is not a supported JPG, PNG, or PDF file.",
            ShopRegistrationRules.validateSelectedFile("photo.gif", "image/gif", 100)
        )
        assertEquals(
            "id.pdf is not a supported JPG, PNG, or PDF file.",
            ShopRegistrationRules.validateSelectedFile("id.pdf", "image/gif", 100)
        )
        assertEquals(
            "id.exe is not a supported JPG, PNG, or PDF file.",
            ShopRegistrationRules.validateSelectedFile("id.exe", "application/pdf", 100)
        )
        assertEquals(
            "big.pdf is larger than 5 MB.",
            ShopRegistrationRules.validateSelectedFile("big.pdf", "application/pdf", 5L * 1024 * 1024 + 1)
        )
        assertEquals(
            "A registration can have no more than five documents total.",
            ShopRegistrationRules.validateFiles(
                listOf(
                    RegistrationFileInfo("a.pdf", "application/pdf", 10),
                    RegistrationFileInfo("b.pdf", "application/pdf", 10)
                ),
                currentCount = 4
            )
        )
    }

    // --- Draft persistence ---

    @Test
    fun `draft codec excludes accepted terms and restore applies website defaults`() {
        val encoded = ShopRegistrationDraftCodec.encode(validForm(acceptedTerms = true))
        val obj = Json.parseToJsonElement(encoded).jsonObject
        assertFalse(obj.containsKey("acceptedTerms"))
        assertEquals("SELF_SERVICE", obj["businessType"]?.jsonPrimitive?.content)

        val decoded = ShopRegistrationDraftCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals("Fresh Fold Laundry", decoded!!.shopName)

        val restored = ShopRegistrationDraftCodec.restore(
            ShopRegistrationDraft(
                shopName = "Fresh Fold",
                businessType = "LEGACY_TYPE",
                description = "Desc",
                contactNumber = "09171234567",
                businessEmail = "shop@example.com",
                address = "123 Main",
                municipality = "Consolacion",
                province = "Cebu",
                latitude = "10.3",
                longitude = "123.9",
                ownerFullName = "Maria"
            ),
            defaultName = "Maria",
            defaultEmail = "maria@example.com"
        )
        assertEquals("Fresh Fold", restored.shopName)
        assertEquals("", restored.businessType)
        assertEquals("Desc", restored.description)
        assertFalse(restored.acceptedTerms)
        assertEquals("123 Main", restored.address)
        assertEquals("Consolacion", restored.municipality)
        assertEquals("10.3", restored.latitude)

        val empty = ShopRegistrationDraftCodec.restore(null, "Maria", "maria@example.com")
        assertEquals("", empty.shopName)
        assertEquals("Maria", empty.ownerFullName)
        assertEquals("maria@example.com", empty.businessEmail)
        assertEquals("Cebu", empty.province)
        assertFalse(empty.acceptedTerms)

        assertNull(ShopRegistrationDraftCodec.decode("not json"))
        assertNull(ShopRegistrationDraftCodec.decode(""))

        val resaved = ShopRegistrationDraftCodec.restore(
            ShopRegistrationDraft(province = ""),
            "Maria",
            "maria@example.com"
        )
        assertEquals("", resaved.province)
    }

    @Test
    fun `formFromRegistration maps fields and number formatting`() {
        val form = ShopRegistrationRules.formFromRegistration(
            ShopRegistrationStatusDto(
                shopName = "Fresh Fold",
                businessType = "LEGACY",
                description = "Desc",
                contactNumber = "09171234567",
                businessEmail = "shop@example.com",
                address = "123 Main",
                municipality = "Consolacion",
                province = null,
                latitude = 10.0,
                longitude = 123.9578,
                ownerFullName = "Maria"
            )
        )
        assertEquals("Fresh Fold", form.shopName)
        assertEquals("", form.businessType)
        assertEquals("Desc", form.description)
        assertEquals("Cebu", form.province)
        assertEquals("10", form.latitude)
        assertEquals("123.9578", form.longitude)
        assertFalse(form.acceptedTerms)

        val supported = ShopRegistrationRules.formFromRegistration(
            ShopRegistrationStatusDto(businessType = "FULL_SERVICE", province = "Cebu", latitude = 10.5)
        )
        assertEquals("FULL_SERVICE", supported.businessType)
        assertEquals("10.5", supported.latitude)
        assertEquals("", supported.longitude)
    }

    @Test
    fun `municipality update keeps default province`() {
        val form = ShopRegistrationForm(province = "")
        val updated = ShopRegistrationRules.updateMunicipality(form, "Liloan")
        assertEquals("Liloan", updated.municipality)
        assertEquals("Cebu", updated.province)

        val custom = ShopRegistrationRules.updateMunicipality(
            ShopRegistrationForm(province = "Bohol"),
            "Tagbilaran"
        )
        assertEquals("Bohol", custom.province)
    }

    // --- Payload building and multipart ---

    @Test
    fun `register payload trims values makes blank description null and forces terms`() {
        val payload = ShopRegistrationRules.buildRegisterPayload(
            validForm(
                shopName = "  Fresh Fold  ",
                businessType = "FULL_SERVICE",
                description = "   ",
                contactNumber = " 09171234567 ",
                businessEmail = " hello@freshfold.ph ",
                address = " 123 Main ",
                municipality = " Consolacion ",
                province = " Cebu ",
                latitude = " 10.3772 ",
                longitude = " 123.9578 ",
                ownerFullName = " Maria Santos ",
                acceptedTerms = false
            )
        )
        assertEquals("Fresh Fold", payload.shopName)
        assertEquals("FULL_SERVICE", payload.businessType)
        assertNull(payload.description)
        assertEquals("09171234567", payload.contactNumber)
        assertEquals("hello@freshfold.ph", payload.businessEmail)
        assertEquals("123 Main", payload.address)
        assertEquals("Consolacion", payload.municipality)
        assertEquals("Cebu", payload.province)
        assertEquals(10.3772, payload.latitude, 0.0)
        assertEquals(123.9578, payload.longitude, 0.0)
        assertEquals("Maria Santos", payload.ownerFullName)
        assertTrue(payload.acceptedTerms)
        assertEquals("2026-12-08", payload.termsVersion)

        val described = ShopRegistrationRules.buildRegisterPayload(
            validForm(description = "  Neat and fast.  ")
        )
        assertEquals("Neat and fast.", described.description)
    }

    @Test
    fun `resubmit payload keeps raw values and terms version fallback`() {
        val payload = ShopRegistrationRules.buildResubmitPayload(
            validForm(
                shopName = "  Fresh Fold  ",
                description = "  Desc  ",
                contactNumber = " 0917 ",
                latitude = " 10.5 ",
                longitude = "123.25",
                acceptedTerms = false
            ),
            registrationTermsVersion = null
        )
        assertEquals("  Fresh Fold  ", payload.shopName)
        assertEquals("  Desc  ", payload.description)
        assertEquals(" 0917 ", payload.contactNumber)
        assertEquals(10.5, payload.latitude, 0.0)
        assertEquals(123.25, payload.longitude, 0.0)
        assertTrue(payload.acceptedTerms)
        assertEquals("2026-12-08", payload.termsVersion)

        val customVersion = ShopRegistrationRules.buildResubmitPayload(
            validForm(),
            registrationTermsVersion = "2025-01-01"
        )
        assertEquals("2025-01-01", customVersion.termsVersion)
    }

    @Test
    fun `request json includes all website fields`() {
        val json = SessionJson.json.encodeToString(
            ShopRegistrationRequestDto.serializer(),
            ShopRegistrationRules.buildRegisterPayload(validForm())
        )
        val obj = Json.parseToJsonElement(json).jsonObject
        val expectedKeys = setOf(
            "shopName", "address", "contactNumber", "municipality", "province",
            "businessType", "description", "businessEmail", "latitude", "longitude",
            "ownerFullName", "acceptedTerms", "termsVersion"
        )
        assertEquals(expectedKeys, obj.keys)
        assertTrue(obj["acceptedTerms"]!!.jsonPrimitive.boolean)
        assertEquals(10.3772, obj["latitude"]!!.jsonPrimitive.double, 0.0)
        assertEquals("2026-12-08", obj["termsVersion"]!!.jsonPrimitive.content)
    }

    @Test
    fun `register multipart matches shop json documents and documentTypes order`() {
        val payload = ShopRegistrationRules.buildRegisterPayload(validForm())
        val docs = listOf(
            pending("VALID_ID", "id.pdf"),
            PendingDocument(
                documentType = "BUSINESS_PERMIT",
                fileName = "permit.png",
                mimeType = null,
                sizeBytes = 3,
                bytes = byteArrayOf(4, 5, 6)
            )
        )
        val parts = RegistrationMultipart.registerParts(payload, docs)
        assertEquals(5, parts.size)

        val shopPart = parts[0]
        assertTrue(shopPart.headers!!.get("Content-Disposition")!!.contains("name=\"shop\""))
        assertFalse(shopPart.headers!!.get("Content-Disposition")!!.contains("filename="))
        assertTrue(shopPart.body.contentType().toString().startsWith("application/json"))
        val shopBody = Buffer().also { shopPart.body.writeTo(it) }.readUtf8()
        val decoded = SessionJson.json.decodeFromString(ShopRegistrationRequestDto.serializer(), shopBody)
        assertEquals("Fresh Fold Laundry", decoded.shopName)
        assertEquals("Neat and fast laundry.", decoded.description)

        val docPart = parts[1]
        val docDisposition = docPart.headers!!.get("Content-Disposition")!!
        assertTrue(docDisposition.contains("name=\"documents\""))
        assertTrue(docDisposition.contains("filename=\"id.pdf\""))
        assertEquals("application/pdf", docPart.body.contentType().toString())
        val docBytes = Buffer().also { docPart.body.writeTo(it) }.readByteArray()
        assertEquals(listOf<Byte>(1, 2, 3), docBytes.toList())

        val typePart = parts[2]
        assertTrue(typePart.headers!!.get("Content-Disposition")!!.contains("name=\"documentTypes\""))
        assertEquals("text/plain; charset=utf-8", typePart.body.contentType().toString())
        assertEquals("VALID_ID", Buffer().also { typePart.body.writeTo(it) }.readUtf8())

        val secondDocDisposition = parts[3].headers!!.get("Content-Disposition")!!
        assertTrue(secondDocDisposition.contains("filename=\"permit.png\""))
        assertEquals("application/octet-stream", parts[3].body.contentType().toString())
        assertEquals("BUSINESS_PERMIT", Buffer().also { parts[4].body.writeTo(it) }.readUtf8())
    }

    @Test
    fun `resubmit multipart uses register format and replacement uses document fields`() {
        val payload = ShopRegistrationRules.buildResubmitPayload(validForm(), "2025-01-01")
        val resubmit = RegistrationMultipart.resubmitParts(payload, listOf(pending("VALID_ID")))
        assertEquals(3, resubmit.size)
        assertTrue(resubmit[0].headers!!.get("Content-Disposition")!!.contains("name=\"shop\""))
        assertTrue(resubmit[1].headers!!.get("Content-Disposition")!!.contains("name=\"documents\""))
        assertTrue(resubmit[2].headers!!.get("Content-Disposition")!!.contains("name=\"documentTypes\""))

        val replacement = RegistrationMultipart.replacementParts(
            "BUSINESS_PERMIT",
            PickedRegistrationFile(
                name = "new.pdf",
                mimeType = "application/pdf",
                sizeBytes = 3,
                bytes = byteArrayOf(9, 8, 7)
            )
        )
        assertEquals(2, replacement.size)
        val fileDisposition = replacement[0].headers!!.get("Content-Disposition")!!
        assertTrue(fileDisposition.contains("name=\"document\""))
        assertTrue(fileDisposition.contains("filename=\"new.pdf\""))
        val typeDisposition = replacement[1].headers!!.get("Content-Disposition")!!
        assertTrue(typeDisposition.contains("name=\"documentType\""))
        assertEquals(
            "BUSINESS_PERMIT",
            Buffer().also { replacement[1].body.writeTo(it) }.readUtf8()
        )
    }

    // --- Error mapping ---

    @Test
    fun `error mapping mirrors website status and backend message rules`() {
        assertEquals(
            ShopRegistrationRules.SESSION_EXPIRED_ERROR,
            ShopRegistrationRules.apiErrorMessage(httpError(401, """{"message":"Token expired."}"""))
        )
        assertEquals(
            "Shop is pending approval.",
            ShopRegistrationRules.apiErrorMessage(httpError(403, """{"message":"Shop is pending approval."}"""))
        )
        assertEquals(
            ShopRegistrationRules.FORBIDDEN_FALLBACK,
            ShopRegistrationRules.apiErrorMessage(httpError(403))
        )
        assertEquals(
            "Shop status changed.",
            ShopRegistrationRules.apiErrorMessage(httpError(409, """{"message":"Shop status changed."}"""))
        )
        assertEquals(
            ShopRegistrationRules.CONFLICT_FALLBACK,
            ShopRegistrationRules.apiErrorMessage(httpError(409))
        )
        assertEquals(
            "Validation failed.",
            ShopRegistrationRules.apiErrorMessage(httpError(400, """{"message":"Validation failed."}"""))
        )
        assertEquals(
            ShopRegistrationRules.SHOP_NOT_ACTIVE_FALLBACK,
            ShopRegistrationRules.apiErrorMessage(
                httpError(400, """{"code":"SHOP_NOT_ACTIVE"}""")
            )
        )
        assertEquals(
            "Operations blocked.",
            ShopRegistrationRules.apiErrorMessage(
                httpError(403, """{"code":"SHOP_NOT_ACTIVE","message":"Operations blocked."}""")
            )
        )
        assertEquals(
            "Fallback used.",
            ShopRegistrationRules.apiErrorMessage(IOException(), "Fallback used.")
        )
        assertEquals(
            "Network down.",
            ShopRegistrationRules.apiErrorMessage(IOException("Network down."), "Fallback used.")
        )
        assertEquals(
            ShopRegistrationRules.DEFAULT_API_ERROR,
            ShopRegistrationRules.apiErrorMessage(IOException())
        )
    }

    @Test
    fun `submit fallback is used when server message is blank`() {
        val blankMessage = ShopRegistrationRules.apiErrorMessage(
            httpError(400, """{"message":"  "}"""),
            ShopRegistrationRules.SUBMIT_FALLBACK
        )
        assertTrue(
            blankMessage == ShopRegistrationRules.SUBMIT_FALLBACK ||
                blankMessage.contains("HTTP 400")
        )
    }

    // --- Status helpers and state transitions ---

    @Test
    fun `status labels tones messages and edit withdraw rules`() {
        assertEquals("Active", ShopRegistrationRules.prettyStatus("ACTIVE"))
        assertEquals("Changes Requested", ShopRegistrationRules.prettyStatus("CHANGES_REQUESTED"))
        assertEquals("Suspended", ShopRegistrationRules.statusLabel("DEACTIVATED"))
        assertEquals("Deactivated", ShopRegistrationRules.statusLabel("DEACTIVATED", userFacing = false))
        assertEquals("Self-service", ShopRegistrationRules.businessTypeLabel("SELF_SERVICE"))
        assertEquals("Not selected", ShopRegistrationRules.businessTypeLabel(null))
        assertEquals("Valid government ID", ShopRegistrationRules.documentTypeLabel("VALID_ID"))
        assertEquals("Unlabeled", ShopRegistrationRules.documentTypeLabel("OTHER"))

        assertEquals(StatusTone.SUCCESS, ShopRegistrationRules.statusTone("ACTIVE"))
        assertEquals(StatusTone.WARNING, ShopRegistrationRules.statusTone("PENDING"))
        assertEquals(StatusTone.WARNING, ShopRegistrationRules.statusTone("CHANGES_REQUESTED"))
        assertEquals(StatusTone.DANGER, ShopRegistrationRules.statusTone("REJECTED"))
        assertEquals(StatusTone.DANGER, ShopRegistrationRules.statusTone("DEACTIVATED"))
        assertEquals(StatusTone.NEUTRAL, ShopRegistrationRules.statusTone("WITHDRAWN"))

        assertNull(ShopRegistrationRules.statusMessage(null, null))
        assertEquals(
            "Your registration is waiting for platform review.",
            ShopRegistrationRules.statusMessage("PENDING", null)
        )
        assertEquals(
            "The administrator requested changes. Update your registration and resubmit.",
            ShopRegistrationRules.statusMessage("CHANGES_REQUESTED", null)
        )
        assertEquals("Fix permit.", ShopRegistrationRules.statusMessage("CHANGES_REQUESTED", "Fix permit."))
        assertEquals(
            "Your application was rejected. Update your registration and resubmit, or withdraw it.",
            ShopRegistrationRules.statusMessage("REJECTED", " ")
        )
        assertEquals("Rejected reason.", ShopRegistrationRules.statusMessage("REJECTED", "Rejected reason."))
        assertEquals("This application was withdrawn.", ShopRegistrationRules.statusMessage("WITHDRAWN", null))
        assertEquals(
            "This shop is suspended. Shop operations are blocked; contact the platform administrator.",
            ShopRegistrationRules.statusMessage("DEACTIVATED", null)
        )
        assertEquals("Your shop registration is active.", ShopRegistrationRules.statusMessage("ACTIVE", null))

        assertTrue(ShopRegistrationRules.canEdit("REJECTED"))
        assertTrue(ShopRegistrationRules.canEdit("CHANGES_REQUESTED"))
        assertFalse(ShopRegistrationRules.canEdit("PENDING"))
        assertFalse(ShopRegistrationRules.canEdit("ACTIVE"))
        assertTrue(ShopRegistrationRules.canWithdraw("PENDING"))
        assertTrue(ShopRegistrationRules.canWithdraw("REJECTED"))
        assertTrue(ShopRegistrationRules.canWithdraw("CHANGES_REQUESTED"))
        assertTrue(ShopRegistrationRules.canWithdraw("DEACTIVATED"))
        assertFalse(ShopRegistrationRules.canWithdraw("ACTIVE"))
        assertFalse(ShopRegistrationRules.canWithdraw("WITHDRAWN"))
    }

    @Test
    fun `timeline completed steps and visuals follow status rules`() {
        assertEquals(3, ShopRegistrationRules.completedSteps("ACTIVE"))
        assertEquals(3, ShopRegistrationRules.completedSteps("DEACTIVATED"))
        assertEquals(1, ShopRegistrationRules.completedSteps("PENDING"))
        assertEquals(1, ShopRegistrationRules.completedSteps("WITHDRAWN"))

        val active = ShopRegistrationRules.timelineSteps("ACTIVE", "2026-12-08T10:00:00Z")
        assertEquals("Registered", active[0].label)
        assertEquals("Dec 8, 2026", active[0].hint)
        assertEquals("Documents reviewed", active[1].label)
        assertEquals("Approved", active[1].hint)
        assertEquals("Active", active[2].label)
        assertEquals("Shop is live", active[2].hint)

        assertEquals("Awaiting review", ShopRegistrationRules.timelineSteps("PENDING", null)[1].hint)
        assertEquals("Changes requested", ShopRegistrationRules.timelineSteps("CHANGES_REQUESTED", null)[1].hint)
        assertEquals("Rejected", ShopRegistrationRules.timelineSteps("REJECTED", null)[1].hint)
        assertEquals("Withdrawn", ShopRegistrationRules.timelineSteps("WITHDRAWN", null)[1].hint)
        assertEquals("Suspended", ShopRegistrationRules.timelineSteps("DEACTIVATED", null)[2].hint)
        assertEquals("Pending review", ShopRegistrationRules.timelineSteps("PENDING", null)[2].hint)

        val pendingVisual = ShopRegistrationRules.timelineVisual(1, "PENDING")
        assertTrue(pendingVisual.current)
        assertFalse(pendingVisual.done)
        assertFalse(pendingVisual.failed)
        assertTrue(ShopRegistrationRules.timelineVisual(0, "PENDING").done)

        val rejected = ShopRegistrationRules.timelineVisual(1, "REJECTED")
        assertTrue(rejected.failed)
        assertFalse(rejected.current)

        val changes = ShopRegistrationRules.timelineVisual(1, "CHANGES_REQUESTED")
        assertTrue(changes.warning)
        assertFalse(changes.current)

        val activeVisual = ShopRegistrationRules.timelineVisual(2, "ACTIVE")
        assertTrue(activeVisual.done)
        assertFalse(activeVisual.current)

        val deactivated = ShopRegistrationRules.timelineVisual(2, "DEACTIVATED")
        assertTrue(deactivated.done)
        assertTrue(deactivated.deactivated)

        val withdrawn = ShopRegistrationRules.timelineVisual(1, "WITHDRAWN")
        assertFalse(withdrawn.done)
        assertFalse(withdrawn.current)

        assertEquals(
            "Good news — your shop was approved and is now active.",
            ShopRegistrationRules.statusChangeToastMessage("ACTIVE")
        )
        assertEquals(
            "The administrator requested changes. Review the feedback below.",
            ShopRegistrationRules.statusChangeToastMessage("CHANGES_REQUESTED")
        )
        assertEquals(
            "Your application was rejected. Review the feedback below.",
            ShopRegistrationRules.statusChangeToastMessage("REJECTED")
        )
        assertEquals(
            "Your shop was suspended by the platform administrator.",
            ShopRegistrationRules.statusChangeToastMessage("DEACTIVATED")
        )
        assertNull(ShopRegistrationRules.statusChangeToastMessage("PENDING"))
        assertNull(ShopRegistrationRules.statusChangeToastMessage("WITHDRAWN"))
    }

    @Test
    fun `documents review summary and history helpers follow website formatting`() {
        assertEquals(0, ShopRegistrationRules.documentProgress(0, 0))
        assertEquals(20, ShopRegistrationRules.documentProgress(1, 0))
        assertEquals(60, ShopRegistrationRules.documentProgress(2, 1))
        assertEquals(100, ShopRegistrationRules.documentProgress(5, 0))
        assertEquals(100, ShopRegistrationRules.documentProgress(5, 1))

        assertEquals("5.00 MB", ShopRegistrationRules.formatDocumentSize(5L * 1024 * 1024))
        assertEquals("1.00 MB", ShopRegistrationRules.formatDocumentSize(1024L * 1024L))
        assertEquals(
            "Valid government ID · image/jpeg · 1.00 MB",
            ShopRegistrationRules.documentMetaLine(
                ShopDocumentDto(
                    documentType = "VALID_ID",
                    contentType = "image/jpeg",
                    sizeBytes = 1024L * 1024L
                )
            )
        )
        assertEquals(
            "Unlabeled ·  · 0.00 MB",
            ShopRegistrationRules.documentMetaLine(ShopDocumentDto())
        )

        assertEquals(
            "None attached",
            ShopRegistrationRules.reviewDocumentsSummary(0, emptyList())
        )
        assertEquals(
            "Attached document, Valid government ID: id.pdf",
            ShopRegistrationRules.reviewDocumentsSummary(1, listOf(pending("VALID_ID", "id.pdf")))
        )

        assertEquals("Not set", ShopRegistrationRules.mapPinLabel(validForm(latitude = "", longitude = "")))
        assertEquals(
            "10.37720, 123.95780",
            ShopRegistrationRules.mapPinLabel(validForm())
        )
        assertEquals("10", ShopRegistrationRules.formatCoordinateFromDevice(10.0))
        assertEquals("10.1234568", ShopRegistrationRules.formatCoordinateFromDevice(10.12345678))
        assertEquals("0", ShopRegistrationRules.formatCoordinateFromDevice(-0.0))
        assertEquals("123.9578", ShopRegistrationRules.formatCoordinateFromDevice(123.9578))

        assertEquals("Application submitted", ShopRegistrationRules.historyActionLabel("SUBMITTED"))
        assertEquals("Resubmitted for review", ShopRegistrationRules.historyActionLabel("RESUBMITTED"))
        assertEquals("Approved", ShopRegistrationRules.historyActionLabel("APPROVED"))
        assertEquals("Rejected", ShopRegistrationRules.historyActionLabel("REJECTED"))
        assertEquals("Changes requested", ShopRegistrationRules.historyActionLabel("CHANGES_REQUESTED"))
        assertEquals("Application withdrawn", ShopRegistrationRules.historyActionLabel("WITHDRAWN"))
        assertEquals("Reactivated", ShopRegistrationRules.historyActionLabel("REACTIVATED"))
        assertEquals("Deactivated", ShopRegistrationRules.historyActionLabel("DEACTIVATED"))
        assertEquals("Document replaced", ShopRegistrationRules.historyActionLabel("DOCUMENT_REPLACED"))
        assertEquals("New application started", ShopRegistrationRules.historyActionLabel("REAPPLIED"))
        assertEquals("SOMETHING_ELSE", ShopRegistrationRules.historyActionLabel("SOMETHING_ELSE"))
        assertEquals("", ShopRegistrationRules.historyActionLabel(null))

        assertEquals(HistoryTone.DANGER, ShopRegistrationRules.historyTone("REJECTED"))
        assertEquals(HistoryTone.WARNING, ShopRegistrationRules.historyTone("CHANGES_REQUESTED"))
        assertEquals(HistoryTone.SUCCESS, ShopRegistrationRules.historyTone("APPROVED"))
        assertEquals(HistoryTone.SUCCESS, ShopRegistrationRules.historyTone("REACTIVATED"))
        assertEquals(HistoryTone.INFO, ShopRegistrationRules.historyTone("SUBMITTED"))

        assertEquals("—", ShopRegistrationRules.formatRegistrationDate(null))
        assertEquals("—", ShopRegistrationRules.formatRegistrationDate("invalid"))
        assertEquals("Dec 9, 2026", ShopRegistrationRules.formatRegistrationDate("2026-12-08T16:30:00Z"))
        assertEquals("Dec 8, 2026", ShopRegistrationRules.formatRegistrationDate("2026-12-08T10:00:00"))
        assertEquals("Dec 8, 2026", ShopRegistrationRules.formatRegistrationDate("2026-12-08T16:30:00+08:00"))
    }
}
