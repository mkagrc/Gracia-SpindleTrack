package com.example.spindletrack_android.data.api

import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

interface ShopOperationsApi {
    @GET("api/shops/services")
    suspend fun listServices(): List<ShopServiceDto>

    @POST("api/shops/services")
    suspend fun createService(
        @Body request: ShopServiceRequest
    ): ShopServiceDto

    @PUT("api/shops/services/{serviceId}")
    suspend fun updateService(
        @Path("serviceId") serviceId: String,
        @Body request: ShopServiceRequest
    ): ShopServiceDto

    @POST("api/shops/services/{serviceId}/activate")
    suspend fun activateService(
        @Path("serviceId") serviceId: String
    ): ShopServiceDto

    @POST("api/shops/services/{serviceId}/deactivate")
    suspend fun deactivateService(
        @Path("serviceId") serviceId: String
    ): ShopServiceDto

    @GET("api/shops/add-ons")
    suspend fun listAddOns(): List<ShopAddOnDto>

    @POST("api/shops/add-ons")
    suspend fun createAddOn(
        @Body request: ShopAddOnRequest
    ): ShopAddOnDto

    @PUT("api/shops/add-ons/{addOnId}")
    suspend fun updateAddOn(
        @Path("addOnId") addOnId: String,
        @Body request: ShopAddOnRequest
    ): ShopAddOnDto

    @POST("api/shops/add-ons/{addOnId}/activate")
    suspend fun activateAddOn(
        @Path("addOnId") addOnId: String
    ): ShopAddOnDto

    @POST("api/shops/add-ons/{addOnId}/deactivate")
    suspend fun deactivateAddOn(
        @Path("addOnId") addOnId: String
    ): ShopAddOnDto

    @GET("api/shops/orders")
    suspend fun listOrders(
        @Query("stage") stage: String?,
        @Query("search") search: String?,
        @Query("page") page: Int
    ): StaffOrdersPageResponse

    @GET("api/shops/orders/{orderId}")
    suspend fun getOrder(
        @Path("orderId") orderId: String
    ): StaffOrderDetailResponse

    @GET("api/shops/mine/ready-orders")
    suspend fun listReadyOrders(): ReadyOrdersResponse

    @GET("api/shops/mine/registration")
    suspend fun getShopRegistration(): ShopRegistrationStatusDto

    @Multipart
    @POST("api/shops/register")
    suspend fun registerShop(
        @Part parts: List<MultipartBody.Part>
    ): ShopRegistrationResultDto

    @Multipart
    @PUT("api/shops/mine/registration")
    suspend fun resubmitShopRegistration(
        @Part parts: List<MultipartBody.Part>
    ): ShopRegistrationResultDto

    @GET("api/shops/mine/registration/history")
    suspend fun getShopRegistrationHistory(): List<ShopHistoryEntryDto>

    @POST("api/shops/mine/registration/withdraw")
    suspend fun withdrawShopRegistration()

    @POST("api/shops/mine/registration/start-new")
    suspend fun startNewShopApplication()

    @Multipart
    @PUT("api/shops/mine/registration/documents/{documentId}")
    suspend fun replaceShopRegistrationDocument(
        @Path("documentId") documentId: String,
        @Part parts: List<MultipartBody.Part>
    ): ShopDocumentDto

    @DELETE("api/shops/mine/registration/documents/{documentId}")
    suspend fun deleteShopRegistrationDocument(
        @Path("documentId") documentId: String
    )

    @Streaming
    @GET("api/shops/documents/{documentId}")
    suspend fun downloadShopDocument(
        @Path("documentId") documentId: String
    ): ResponseBody

    @GET("api/shops/mine")
    suspend fun getShopProfile(): ShopProfileDto

    @PUT("api/shops/mine")
    suspend fun updateShopProfile(
        @Body request: ShopProfileUpdateRequest
    ): ShopProfileDto

    @GET("api/shops/mine/geocode")
    suspend fun geocodeShopAddress(
        @Query("q") query: String
    ): ShopGeocodeDto

    @Multipart
    @POST("api/shops/mine/profile-image")
    suspend fun uploadShopProfileImage(
        @Part image: MultipartBody.Part
    ): ShopProfileDto

    @DELETE("api/shops/mine/profile-image")
    suspend fun deleteShopProfileImage(): ShopProfileDto

    @GET("api/shops/mine/staff")
    suspend fun listShopStaff(): List<StaffMemberDto>

    @POST("api/shops/mine/staff/{staffUserId}/deactivate")
    suspend fun deactivateStaff(
        @Path("staffUserId") staffUserId: String
    ): StaffMemberDto

    @POST("api/shops/mine/staff/{staffUserId}/remove")
    suspend fun removeStaff(
        @Path("staffUserId") staffUserId: String
    ): StaffMemberDto

    @GET("api/shops/mine/staff/invitations")
    suspend fun listStaffInvitations(): List<StaffInvitationDto>

    @POST("api/shops/mine/staff/invitations")
    suspend fun inviteStaff(
        @Body request: StaffInviteRequest
    ): StaffInvitationLinkDto

    @POST("api/shops/mine/staff/invitations/{invitationId}/revoke")
    suspend fun revokeStaffInvitation(
        @Path("invitationId") invitationId: String
    ): StaffInvitationDto

    @POST("api/shops/mine/staff/invitations/{invitationId}/resend")
    suspend fun resendStaffInvitation(
        @Path("invitationId") invitationId: String
    ): StaffInvitationLinkDto

    @POST("api/staff/invitations/accept")
    suspend fun acceptStaffInvitation(
        @Body request: AcceptInvitationRequest
    ): AcceptInvitationResultDto

    @GET("api/me/invitations")
    suspend fun listMyInvitations(): List<InboxInvitationDto>

    @POST("api/me/invitations/{invitationId}/accept")
    suspend fun acceptMyInvitation(
        @Path("invitationId") invitationId: String
    ): InvitationActionResultDto

    @POST("api/me/invitations/{invitationId}/decline")
    suspend fun declineMyInvitation(
        @Path("invitationId") invitationId: String
    ): InvitationActionResultDto

    @GET("api/shops/mine/staff-presence")
    suspend fun listStaffPresence(): List<StaffPresenceDto>

    @GET("api/shops/mine/reports")
    suspend fun getOwnerReport(
        @Query("from") from: String?,
        @Query("to") to: String?,
        @Query("year") year: Int,
        @Query("timezone") timezone: String
    ): OwnerReportDto

    @GET("api/shops/orders/customer-match")
    suspend fun customerMatch(
        @Query("email") email: String
    ): CustomerMatchResponse

    @POST("api/shops/orders")
    suspend fun createOrder(
        @Body request: CreateShopOrderRequest
    ): StaffOrderSummaryDto

    @POST("api/shops/orders/{orderId}/advance")
    suspend fun advanceStage(
        @Path("orderId") orderId: String,
        @Body request: AdvanceStageRequest
    ): StaffOrderSummaryDto

    @POST("api/shops/orders/{orderId}/payments/cash")
    suspend fun recordCashPayment(
        @Path("orderId") orderId: String
    ): StaffOrderSummaryDto

    @PATCH("api/shops/orders/{orderId}")
    suspend fun updateOrder(
        @Path("orderId") orderId: String,
        @Body request: UpdateShopOrderRequest
    ): StaffOrderSummaryDto

    @HTTP(method = "DELETE", path = "api/shops/orders/{orderId}", hasBody = true)
    suspend fun deleteOrder(
        @Path("orderId") orderId: String,
        @Body request: DeleteShopOrderRequest
    ): StaffOrderSummaryDto

    @POST("api/shops/checkout-drafts")
    suspend fun createCheckoutDraft(
        @Body request: CreateShopOrderRequest
    ): CheckoutDraftDto

    @GET("api/shops/checkout-drafts/{draftId}")
    suspend fun getCheckoutDraft(
        @Path("draftId") draftId: String
    ): CheckoutDraftDto

    @POST("api/shops/checkout-drafts/{draftId}/cancel")
    suspend fun cancelCheckoutDraft(
        @Path("draftId") draftId: String
    ): CheckoutDraftDto

    @POST("api/shops/checkout-drafts/{draftId}/create-order")
    suspend fun createOrderFromCheckoutDraft(
        @Path("draftId") draftId: String
    ): StaffOrderSummaryDto
}
