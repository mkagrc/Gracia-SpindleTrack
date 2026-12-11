package com.example.spindletrack_android.data.api

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface CustomerOrdersApi {
    @GET("api/me/orders")
    suspend fun listMyOrders(
        @Query("page") page: Int = 0
    ): CustomerOrdersPageResponse

    @GET("api/me/orders/{id}")
    suspend fun getMyOrder(
        @Path("id") orderId: String
    ): CustomerOrderDetailResponse
}
