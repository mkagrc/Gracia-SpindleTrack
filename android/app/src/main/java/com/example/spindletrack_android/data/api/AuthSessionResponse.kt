package com.example.spindletrack_android.data.api

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Matches backend com.spindletrack.common.dto.AuthSessionResponse.
 */
@Serializable
data class AuthSessionResponse(
    val userId: String,
    val fullName: String,
    val email: String,
    val role: String,
    val shopId: String? = null,
    val shopStatus: String? = null,
    val shop: ShopInfo? = null,
    val pendingShopId: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null
) {
    @Serializable
    data class ShopInfo(
        val id: String,
        val name: String,
        val status: String,
        val profileImageUrl: String? = null
    )
}

@Serializable
data class ApiErrorResponse(
    val message: String? = null,
    val code: String? = null
)

object SessionJson {
    val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    fun parseSession(rawJson: String): AuthSessionResponse =
        json.decodeFromString(AuthSessionResponse.serializer(), rawJson)

    fun parseErrorMessage(rawJson: String?): String? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching {
            json.decodeFromString(ApiErrorResponse.serializer(), rawJson).message?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }
}
