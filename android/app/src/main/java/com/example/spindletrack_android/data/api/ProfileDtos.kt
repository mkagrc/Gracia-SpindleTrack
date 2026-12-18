package com.example.spindletrack_android.data.api

import kotlinx.serialization.Serializable

/**
 * Matches backend com.spindletrack.common.dto.ProfileResponse.
 */
@Serializable
data class ProfileResponse(
    val fullName: String,
    val email: String,
    val mobileNumber: String? = null,
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val createdAt: String? = null,
    val role: String,
    val locationPrecision: String? = null
)

/**
 * Matches backend com.spindletrack.common.dto.ProfileUpdateRequest.
 */
@Serializable
data class ProfileUpdateRequest(
    val fullName: String,
    val mobileNumber: String? = null,
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationPrecision: String? = null
)

@Serializable
data class AccountRequestDto(
    val userId: String? = null,
    val type: String? = null,
    val status: String? = null,
    val reason: String? = null,
    val decisionReason: String? = null,
    val fullName: String? = null,
    val email: String? = null,
    val role: String? = null,
    val createdAt: String? = null,
    val decidedAt: String? = null,
    val lastError: String? = null
)

@Serializable
data class AccountRequestCreateRequest(
    val type: String,
    val reason: String? = null
)
