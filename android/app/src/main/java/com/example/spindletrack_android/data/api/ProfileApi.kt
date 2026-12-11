package com.example.spindletrack_android.data.api

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT

interface ProfileApi {
    @GET("api/me/profile")
    suspend fun getProfile(): ProfileResponse

    @PUT("api/me/profile")
    suspend fun updateProfile(@Body request: ProfileUpdateRequest): ProfileResponse
}
