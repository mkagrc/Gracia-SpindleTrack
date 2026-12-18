package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.ProfileResponse
import com.example.spindletrack_android.data.api.ProfileUpdateRequest
import com.example.spindletrack_android.data.api.SessionJson
import com.example.spindletrack_android.data.profile.PendingProfileApplier
import com.example.spindletrack_android.data.profile.PendingProfileDraft
import com.example.spindletrack_android.data.profile.PendingProfileStorage
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class PendingProfileApplierTest {

    private class FakePendingProfileStorage : PendingProfileStorage {
        private val map = mutableMapOf<String, PendingProfileDraft>()

        override fun save(uid: String, draft: PendingProfileDraft) {
            map[uid] = draft
        }

        override fun read(uid: String): PendingProfileDraft? = map[uid]

        override fun clear(uid: String) {
            map.remove(uid)
        }

        override fun clearAll() {
            map.clear()
        }
    }

    @Test
    fun `returns null and skips api call when no pending draft exists`() = runTest {
        val storage = FakePendingProfileStorage()
        var apiCalls = 0
        val applier = PendingProfileApplier(storage) {
            apiCalls += 1
            error("Should not be called")
        }

        val result = applier.applyIfPresent("uid-1")

        assertNull(result)
        assertEquals(0, apiCalls)
    }

    @Test
    fun `applies pending draft via updateProfile and clears draft on success`() = runTest {
        val storage = FakePendingProfileStorage()
        val draft = PendingProfileDraft(
            fullName = "Maria Santos",
            mobileNumber = "09171234567",
            address = "12 Mabini St, Consolacion, Cebu"
        )
        storage.save("uid-1", draft)

        var capturedRequest: ProfileUpdateRequest? = null
        val applier = PendingProfileApplier(storage) { request ->
            capturedRequest = request
            ProfileResponse(
                fullName = request.fullName,
                email = "maria@example.com",
                mobileNumber = request.mobileNumber,
                address = request.address,
                role = "CUSTOMER"
            )
        }

        val result = applier.applyIfPresent("uid-1")

        assertNotNull(result)
        assertEquals("Maria Santos", result?.fullName)
        assertEquals("Maria Santos", capturedRequest?.fullName)
        assertEquals("09171234567", capturedRequest?.mobileNumber)
        assertEquals("12 Mabini St, Consolacion, Cebu", capturedRequest?.address)
        assertNull(storage.read("uid-1"))
    }

    @Test
    fun `keeps pending draft when updateProfile fails so next sign in retries`() = runTest {
        val storage = FakePendingProfileStorage()
        val draft = PendingProfileDraft(
            fullName = "Maria Santos",
            mobileNumber = "09171234567",
            address = "12 Mabini St, Consolacion, Cebu"
        )
        storage.save("uid-1", draft)

        var attempt = 0
        val applier = PendingProfileApplier(storage) { request ->
            attempt += 1
            if (attempt == 1) throw IOException("Network unavailable")
            ProfileResponse(
                fullName = request.fullName,
                email = "maria@example.com",
                mobileNumber = request.mobileNumber,
                address = request.address,
                role = "CUSTOMER"
            )
        }

        val firstAttempt = applier.applyIfPresent("uid-1")
        assertNull(firstAttempt)
        assertEquals(draft, storage.read("uid-1"))

        val secondAttempt = applier.applyIfPresent("uid-1")
        assertNotNull(secondAttempt)
        assertNull(storage.read("uid-1"))
    }

    @Test
    fun `clearAll removes stored drafts on sign out`() {
        val storage = FakePendingProfileStorage()
        val applier = PendingProfileApplier(storage) { error("unused") }
        applier.saveDraft(
            "uid-1",
            PendingProfileDraft("Maria", "09171234567", "Consolacion, Cebu")
        )
        assertNotNull(storage.read("uid-1"))

        applier.clearAll()
        assertNull(storage.read("uid-1"))
    }

    @Test
    fun `parses profile response json with nullable fields`() {
        val raw = """
            {
              "fullName": "Juan Dela Cruz",
              "email": "juan@example.com",
              "mobileNumber": null,
              "address": "Cebu City, Cebu",
              "latitude": null,
              "longitude": null,
              "createdAt": "2026-12-10T01:00:00Z",
              "role": "CUSTOMER",
              "locationPrecision": "NONE"
            }
        """.trimIndent()

        val profile = SessionJson.json.decodeFromString(ProfileResponse.serializer(), raw)
        assertEquals("Juan Dela Cruz", profile.fullName)
        assertEquals("juan@example.com", profile.email)
        assertNull(profile.mobileNumber)
        assertEquals("Cebu City, Cebu", profile.address)
        assertEquals("CUSTOMER", profile.role)
    }
}
