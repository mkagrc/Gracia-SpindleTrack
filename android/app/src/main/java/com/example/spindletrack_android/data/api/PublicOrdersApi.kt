package com.example.spindletrack_android.data.api

import retrofit2.http.GET
import retrofit2.http.Query

interface PublicOrdersApi {
    @GET("api/public/orders/lookup")
    suspend fun lookupOrder(
        @Query("orderCode") orderCode: String,
        @Query("mobile") mobile: String
    ): PublicOrderLookupResponse
}
