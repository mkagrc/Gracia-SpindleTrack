package com.example.spindletrack_android.data.api

import retrofit2.http.Header
import retrofit2.http.POST

interface AuthApi {
    @POST("api/auth/session")
    suspend fun createSession(
        @Header("Authorization") authorization: String
    ): AuthSessionResponse
}
