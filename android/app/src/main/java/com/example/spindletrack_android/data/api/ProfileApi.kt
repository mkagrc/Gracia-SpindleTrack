package com.example.spindletrack_android.data.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT

interface ProfileApi {
    @GET("api/me/profile")
    suspend fun getProfile(): ProfileResponse

    @PUT("api/me/profile")
    suspend fun updateProfile(@Body request: ProfileUpdateRequest): ProfileResponse

    @GET("api/me/account-requests")
    suspend fun getMyAccountRequest(): Response<AccountRequestDto>

    @POST("api/me/account-requests")
    suspend fun createAccountRequest(
        @Body request: AccountRequestCreateRequest
    ): AccountRequestDto
}
