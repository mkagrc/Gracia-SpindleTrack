package com.example.spindletrack_android.data.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface CheckoutDraftsApi {
    @GET("api/me/checkout-drafts/active")
    suspend fun getActiveDraft(): Response<CheckoutDraftDto>

    @GET("api/me/checkout-drafts/{id}")
    suspend fun getDraft(
        @Path("id") draftId: String
    ): CheckoutDraftDto

    @POST("api/me/checkout-drafts/{id}/paypal-order")
    suspend fun createPayPalOrder(
        @Path("id") draftId: String,
        @Body request: PayPalOrderRequest
    ): CheckoutDraftPayPalResponse

    @POST("api/me/checkout-drafts/{id}/paypal-capture")
    suspend fun capturePayPalOrder(
        @Path("id") draftId: String,
        @Body request: PayPalCaptureRequest
    ): CheckoutDraftDto

    @POST("api/me/checkout-drafts/{id}/paypal-sync")
    suspend fun syncPayPalPayment(
        @Path("id") draftId: String
    ): CheckoutDraftSyncResponse

    @POST("api/me/checkout-drafts/{id}/decline")
    suspend fun declineDraft(
        @Path("id") draftId: String
    ): CheckoutDraftDto
}
