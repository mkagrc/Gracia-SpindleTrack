package com.example.spindletrack_android.data.api

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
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

    @POST("api/me/orders/{id}/payments/paypal-order")
    suspend fun createPayPalOrder(
        @Path("id") orderId: String,
        @Body request: PayPalOrderRequest
    ): PayPalOrderResponse

    @POST("api/me/orders/{id}/payments/paypal-capture")
    suspend fun capturePayPalOrder(
        @Path("id") orderId: String,
        @Body request: PayPalCaptureRequest
    ): PayPalCaptureResponse

    @POST("api/me/orders/{id}/payments/paypal-sync")
    suspend fun syncPayPalPayment(
        @Path("id") orderId: String
    ): PaymentSyncResponse
}
