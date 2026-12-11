package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.SessionJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AuthSessionResponseTest {

    @Test
    fun `parses full owner session response with shop info`() {
        val rawJson = """
            {
              "userId": "user-123",
              "fullName": "Maria Santos",
              "email": "maria@example.com",
              "role": "OWNER",
              "shopId": "shop-9",
              "shopStatus": "ACTIVE",
              "shop": {
                "id": "shop-9",
                "name": "SpinClean Cebu",
                "status": "ACTIVE",
                "profileImageUrl": "https://example.com/logo.png"
              },
              "pendingShopId": null,
              "latitude": 10.3157,
              "longitude": 123.8854
            }
        """.trimIndent()

        val session = SessionJson.parseSession(rawJson)

        assertEquals("user-123", session.userId)
        assertEquals("Maria Santos", session.fullName)
        assertEquals("maria@example.com", session.email)
        assertEquals("OWNER", session.role)
        assertEquals("shop-9", session.shopId)
        assertEquals("ACTIVE", session.shopStatus)
        assertNotNull(session.shop)
        assertEquals("shop-9", session.shop?.id)
        assertEquals("SpinClean Cebu", session.shop?.name)
        assertEquals("ACTIVE", session.shop?.status)
        assertEquals("https://example.com/logo.png", session.shop?.profileImageUrl)
        assertNull(session.pendingShopId)
        assertEquals(10.3157, session.latitude!!, 0.0001)
        assertEquals(123.8854, session.longitude!!, 0.0001)
    }

    @Test
    fun `parses minimal customer session response with nullable fields and unknown keys`() {
        val rawJson = """
            {
              "userId": "user-456",
              "fullName": "Juan Dela Cruz",
              "email": "juan@example.com",
              "role": "CUSTOMER",
              "shopId": null,
              "shopStatus": null,
              "shop": null,
              "pendingShopId": null,
              "latitude": null,
              "longitude": null,
              "extraFutureField": "ignored"
            }
        """.trimIndent()

        val session = SessionJson.parseSession(rawJson)

        assertEquals("user-456", session.userId)
        assertEquals("Juan Dela Cruz", session.fullName)
        assertEquals("juan@example.com", session.email)
        assertEquals("CUSTOMER", session.role)
        assertNull(session.shopId)
        assertNull(session.shopStatus)
        assertNull(session.shop)
        assertNull(session.pendingShopId)
        assertNull(session.latitude)
        assertNull(session.longitude)
    }

    @Test
    fun `parses backend error payload message`() {
        val rawError = """{"message":"Please verify your email before signing in."}"""
        assertEquals(
            "Please verify your email before signing in.",
            SessionJson.parseErrorMessage(rawError)
        )
        assertNull(SessionJson.parseErrorMessage(null))
        assertNull(SessionJson.parseErrorMessage("not-json"))
    }
}
