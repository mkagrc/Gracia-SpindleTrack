package com.example.spindletrack_android

import com.example.spindletrack_android.auth.AuthErrorMapper
import com.example.spindletrack_android.auth.EmailNotVerifiedException
import com.example.spindletrack_android.auth.FirebaseErrorKind
import com.example.spindletrack_android.auth.PresenceConfig
import com.example.spindletrack_android.auth.UnsupportedRoleException
import com.example.spindletrack_android.auth.UserRole
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class AuthErrorMapperTest {

    @Test
    fun `maps invalid credential errors to incorrect email or password`() {
        assertEquals(
            AuthErrorMapper.INCORRECT_CREDENTIALS_MESSAGE,
            AuthErrorMapper.mapFirebaseError("ERROR_WRONG_PASSWORD", FirebaseErrorKind.INVALID_CREDENTIALS)
        )
        assertEquals(
            AuthErrorMapper.INCORRECT_CREDENTIALS_MESSAGE,
            AuthErrorMapper.mapFirebaseError("ERROR_INVALID_CREDENTIAL", FirebaseErrorKind.INVALID_CREDENTIALS)
        )
        assertEquals(
            AuthErrorMapper.INCORRECT_CREDENTIALS_MESSAGE,
            AuthErrorMapper.mapFirebaseError("ERROR_USER_NOT_FOUND", FirebaseErrorKind.INVALID_USER)
        )
    }

    @Test
    fun `does not map non-credential firebase or auth errors to incorrect email or password`() {
        val messages = listOf(
            AuthErrorMapper.mapFirebaseError("ERROR_INVALID_EMAIL", FirebaseErrorKind.INVALID_CREDENTIALS),
            AuthErrorMapper.mapFirebaseError("ERROR_USER_DISABLED", FirebaseErrorKind.INVALID_USER),
            AuthErrorMapper.mapFirebaseError("ERROR_USER_TOKEN_EXPIRED", FirebaseErrorKind.INVALID_USER),
            AuthErrorMapper.mapFirebaseError("ERROR_INVALID_USER_TOKEN", FirebaseErrorKind.INVALID_USER),
            AuthErrorMapper.mapFirebaseError(null, FirebaseErrorKind.TOO_MANY_REQUESTS),
            AuthErrorMapper.mapFirebaseError(null, FirebaseErrorKind.NETWORK),
            AuthErrorMapper.mapFirebaseError("ERROR_INTERNAL_ERROR", FirebaseErrorKind.OTHER),
            AuthErrorMapper.toUserMessage(EmailNotVerifiedException()),
            AuthErrorMapper.toUserMessage(UnsupportedRoleException("UNKNOWN")),
            AuthErrorMapper.toUserMessage(UnknownHostException("offline")),
            AuthErrorMapper.toUserMessage(IOException("io"))
        )

        messages.forEach { message ->
            assertNotEquals(AuthErrorMapper.INCORRECT_CREDENTIALS_MESSAGE, message)
        }

        assertEquals(
            "Enter a valid email address.",
            AuthErrorMapper.mapFirebaseError("ERROR_INVALID_EMAIL", FirebaseErrorKind.INVALID_CREDENTIALS)
        )
        assertEquals(
            "This account has been disabled.",
            AuthErrorMapper.mapFirebaseError("ERROR_USER_DISABLED", FirebaseErrorKind.INVALID_USER)
        )
        assertEquals(
            AuthErrorMapper.SESSION_EXPIRED_MESSAGE,
            AuthErrorMapper.mapFirebaseError("ERROR_USER_TOKEN_EXPIRED", FirebaseErrorKind.INVALID_USER)
        )
        assertEquals(
            "Too many attempts. Please wait a moment and try again.",
            AuthErrorMapper.mapFirebaseError(null, FirebaseErrorKind.TOO_MANY_REQUESTS)
        )
        assertEquals(
            "Network error. Check your internet connection and try again.",
            AuthErrorMapper.mapFirebaseError(null, FirebaseErrorKind.NETWORK)
        )
        assertEquals(
            "Please verify your email first.",
            AuthErrorMapper.toUserMessage(EmailNotVerifiedException())
        )
    }

    @Test
    fun `maps backend 401 403 5xx and timeouts to distinct messages`() {
        val http401 = httpException(401, """{"message":"Token expired."}""")
        val http403 = httpException(403, """{"message":"This account is inactive."}""")
        val http500 = httpException(500, "")
        val timeout = SocketTimeoutException("timeout")

        assertTrue(AuthErrorMapper.isUnauthorized(http401))
        assertFalse(AuthErrorMapper.isUnauthorized(http403))
        assertEquals("Token expired.", AuthErrorMapper.toUserMessage(http401))
        assertEquals("This account is inactive.", AuthErrorMapper.toUserMessage(http403))
        assertEquals(
            "The SpindleTrack server is temporarily unavailable. Please try again.",
            AuthErrorMapper.toUserMessage(http500)
        )
        assertEquals(
            "Cannot reach the SpindleTrack server. Make sure the backend is running and try again.",
            AuthErrorMapper.toUserMessage(timeout)
        )
    }

    @Test
    fun `presence config maps groups and restricts shopId to staff`() {
        assertEquals("customers", PresenceConfig.groupForRole(UserRole.CUSTOMER))
        assertEquals("staff", PresenceConfig.groupForRole(UserRole.STAFF))
        assertEquals("owners", PresenceConfig.groupForRole(UserRole.OWNER))
        assertEquals("admin", PresenceConfig.groupForRole(UserRole.PLATFORM_ADMIN))

        val customerPayload = PresenceConfig.buildPayload(
            online = true,
            role = UserRole.CUSTOMER,
            shopId = "shop-1",
            timestampValue = 12345L
        )
        assertEquals(true, customerPayload["online"])
        assertEquals(12345L, customerPayload["lastSeen"])
        assertFalse(customerPayload.containsKey("shopId"))

        val staffPayload = PresenceConfig.buildPayload(
            online = false,
            role = UserRole.STAFF,
            shopId = "shop-1",
            timestampValue = 12345L
        )
        assertEquals(false, staffPayload["online"])
        assertEquals("shop-1", staffPayload["shopId"])
    }

    private fun httpException(code: Int, body: String): HttpException {
        val responseBody = body.toResponseBody("application/json".toMediaType())
        return HttpException(Response.error<String>(code, responseBody))
    }
}
