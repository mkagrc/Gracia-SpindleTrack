package com.example.spindletrack_android.auth

import android.util.Log
import com.example.spindletrack_android.BuildConfig
import com.example.spindletrack_android.data.api.AuthApi
import com.example.spindletrack_android.data.api.AuthSessionResponse
import com.example.spindletrack_android.data.api.CheckoutDraftDto
import com.example.spindletrack_android.data.api.CheckoutDraftPayPalResponse
import com.example.spindletrack_android.data.api.CheckoutDraftSyncResponse
import com.example.spindletrack_android.data.api.CheckoutDraftsApi
import com.example.spindletrack_android.data.api.CustomerOrderDetailResponse
import com.example.spindletrack_android.data.api.CustomerOrdersApi
import com.example.spindletrack_android.data.api.CustomerOrdersPageResponse
import com.example.spindletrack_android.data.api.ForwardGeocodeDto
import com.example.spindletrack_android.data.api.OrderRatingDto
import com.example.spindletrack_android.data.api.OrderRatingRequest
import com.example.spindletrack_android.data.api.PaymentSyncResponse
import com.example.spindletrack_android.data.api.PayPalCaptureRequest
import com.example.spindletrack_android.data.api.PayPalCaptureResponse
import com.example.spindletrack_android.data.api.PayPalOrderRequest
import com.example.spindletrack_android.data.api.PayPalOrderResponse
import com.example.spindletrack_android.data.api.ProfileApi
import com.example.spindletrack_android.data.api.ProfileResponse
import com.example.spindletrack_android.data.api.ProfileUpdateRequest
import com.example.spindletrack_android.data.api.PublicShopDetailDto
import com.example.spindletrack_android.data.api.PublicShopSummaryDto
import com.example.spindletrack_android.data.api.PublicShopsApi
import com.example.spindletrack_android.data.api.AdvanceStageRequest
import com.example.spindletrack_android.data.api.AcceptInvitationRequest
import com.example.spindletrack_android.data.api.AccountRequestCreateRequest
import com.example.spindletrack_android.data.api.AccountRequestDto
import com.example.spindletrack_android.data.api.AcceptInvitationResultDto
import com.example.spindletrack_android.data.api.CreateShopOrderRequest
import com.example.spindletrack_android.data.api.CustomerMatchResponse
import com.example.spindletrack_android.data.api.DeleteShopOrderRequest
import com.example.spindletrack_android.data.api.InboxInvitationDto
import com.example.spindletrack_android.data.api.InvitationActionResultDto
import com.example.spindletrack_android.data.api.OwnerReportDto
import com.example.spindletrack_android.data.api.ReadyOrdersResponse
import com.example.spindletrack_android.data.api.ShopAddOnDto
import com.example.spindletrack_android.data.api.ShopAddOnRequest
import com.example.spindletrack_android.data.api.ShopGeocodeDto
import com.example.spindletrack_android.data.api.ShopOperationsApi
import com.example.spindletrack_android.data.api.ShopProfileDto
import com.example.spindletrack_android.data.api.ShopProfileUpdateRequest
import com.example.spindletrack_android.data.api.ShopRegistrationStatusDto
import com.example.spindletrack_android.data.api.ShopDocumentDto
import com.example.spindletrack_android.data.api.ShopHistoryEntryDto
import com.example.spindletrack_android.data.api.ShopRegistrationResultDto
import com.example.spindletrack_android.data.api.ShopServiceDto
import com.example.spindletrack_android.data.api.ShopServiceRequest
import com.example.spindletrack_android.data.api.StaffInvitationDto
import com.example.spindletrack_android.data.api.StaffInvitationLinkDto
import com.example.spindletrack_android.data.api.StaffInviteRequest
import com.example.spindletrack_android.data.api.StaffMemberDto
import com.example.spindletrack_android.data.api.StaffOrderDetailResponse
import com.example.spindletrack_android.data.api.StaffOrderSummaryDto
import com.example.spindletrack_android.data.api.StaffOrdersPageResponse
import com.example.spindletrack_android.data.api.StaffPresenceDto
import com.example.spindletrack_android.data.api.UpdateShopOrderRequest
import com.example.spindletrack_android.data.api.NearbyResultDto
import com.example.spindletrack_android.data.api.ReverseGeocodeDto
import com.example.spindletrack_android.data.api.ShopRatingSummaryDto
import com.example.spindletrack_android.data.profile.PendingProfileApplier
import com.example.spindletrack_android.data.profile.PendingProfileDraft
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.userProfileChangeRequest
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException

fun interface AuthDebugLogger {
    fun log(message: String)
}

class AuthRepository(
    private val firebaseAuth: FirebaseAuth,
    private val authApi: AuthApi,
    private val profileApi: ProfileApi,
    private val customerOrdersApi: CustomerOrdersApi,
    private val checkoutDraftsApi: CheckoutDraftsApi,
    private val publicShopsApi: PublicShopsApi,
    private val shopOperationsApi: ShopOperationsApi,
    private val pendingProfileApplier: PendingProfileApplier,
    @Suppress("unused") private val firebaseDatabase: FirebaseDatabase,
    private val onClearNetworkAuth: () -> Unit = {},
    private val debugLogger: AuthDebugLogger = AuthDebugLogger { message ->
        if (BuildConfig.DEBUG) Log.d("SpindleAuth", message)
    }
) {
    fun hasSignedInUser(): Boolean = firebaseAuth.currentUser != null

    fun currentUserEmail(): String? = firebaseAuth.currentUser?.email

    fun currentUserEmailVerified(): Boolean = firebaseAuth.currentUser?.isEmailVerified == true

    fun currentUserCreatedAtMs(): Long? =
        firebaseAuth.currentUser?.metadata?.creationTimestamp?.takeIf { it > 0L }

    fun currentUserLastSignInMs(): Long? =
        firebaseAuth.currentUser?.metadata?.lastSignInTimestamp?.takeIf { it > 0L }

    fun isEmailPasswordUser(): Boolean =
        firebaseAuth.currentUser?.providerData?.any { it.providerId == "password" } == true

    suspend fun signIn(email: String, password: String): AuthSessionResponse {
        val trimmedEmail = email.trim()
        if (firebaseAuth.currentUser != null) {
            debugLogger.log("signIn: clearing stale firebaseAuth.currentUser before signInWithEmailAndPassword")
            firebaseAuth.signOut()
        }

        val user = try {
            debugLogger.log("signIn: step=signInWithEmailAndPassword")
            val result = firebaseAuth
                .signInWithEmailAndPassword(trimmedEmail, password)
                .await()
            result.user ?: throw IllegalStateException("Firebase sign-in succeeded without a user.")
        } catch (ce: CancellationException) {
            throw ce
        } catch (error: Throwable) {
            logStepFailure("signInWithEmailAndPassword", error)
            throw error
        }

        return establishSession(user)
    }

    suspend fun createAccount(
        email: String,
        password: String,
        draft: PendingProfileDraft
    ) {
        val result = firebaseAuth
            .createUserWithEmailAndPassword(email.trim(), password)
            .await()
        val user = result.user
            ?: throw IllegalStateException("Firebase account creation succeeded without a user.")
        try {
            pendingProfileApplier.saveDraft(user.uid, draft)
            runCatching {
                user.updateProfile(userProfileChangeRequest { displayName = draft.fullName }).await()
            }
            user.sendEmailVerification().await()
        } finally {
            firebaseAuth.signOut()
        }
    }

    /**
     * Signs in temporarily to reload and resend the verification email, then signs out.
     * Returns true if the account is already verified, false if a new verification email was sent.
     */
    suspend fun resendVerificationEmail(email: String, password: String): Boolean {
        val result = firebaseAuth
            .signInWithEmailAndPassword(email.trim(), password)
            .await()
        val user = result.user
            ?: throw IllegalStateException("Firebase sign-in succeeded without a user.")
        try {
            user.reload().await()
            if (user.isEmailVerified) {
                return true
            }
            user.sendEmailVerification().await()
            return false
        } finally {
            firebaseAuth.signOut()
        }
    }

    suspend fun sendPasswordReset(email: String) {
        try {
            firebaseAuth.sendPasswordResetEmail(email.trim()).await()
        } catch (_: FirebaseAuthInvalidUserException) {
            // Treat unknown emails identically to avoid disclosing account existence.
        }
    }

    suspend fun getProfile(): ProfileResponse = profileApi.getProfile()

    suspend fun updateProfile(request: ProfileUpdateRequest): ProfileResponse =
        profileApi.updateProfile(request)

    suspend fun getMyAccountRequest(): AccountRequestDto? {
        val response = profileApi.getMyAccountRequest()
        if (!response.isSuccessful) throw HttpException(response)
        if (response.code() == 204) return null
        return response.body()
    }

    suspend fun submitAccountRequest(type: String, reason: String?): AccountRequestDto =
        profileApi.createAccountRequest(AccountRequestCreateRequest(type = type, reason = reason))

    suspend fun reauthenticateWithPassword(password: String) {
        val user = firebaseAuth.currentUser
            ?: throw IllegalStateException("Sign in before continuing.")
        val email = user.email?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("No email address is available for this account.")
        user.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
    }

    suspend fun changePassword(currentPassword: String, newPassword: String) {
        reauthenticateWithPassword(currentPassword)
        val user = firebaseAuth.currentUser
            ?: throw IllegalStateException("Sign in before continuing.")
        user.updatePassword(newPassword).await()
    }

    suspend fun listMyOrders(page: Int): CustomerOrdersPageResponse =
        customerOrdersApi.listMyOrders(page)

    suspend fun getMyOrder(orderId: String): CustomerOrderDetailResponse =
        customerOrdersApi.getMyOrder(orderId)

    suspend fun getOrderRating(orderId: String): OrderRatingDto? {
        val response = customerOrdersApi.getOrderRating(orderId)
        if (!response.isSuccessful) throw HttpException(response)
        if (response.code() == 204) return null
        return response.body()
    }

    suspend fun putOrderRating(orderId: String, request: OrderRatingRequest): OrderRatingDto =
        customerOrdersApi.putOrderRating(orderId, request)

    suspend fun createPayPalOrder(orderId: String, clientRequestId: String): PayPalOrderResponse =
        customerOrdersApi.createPayPalOrder(orderId, PayPalOrderRequest(clientRequestId))

    suspend fun capturePayPalOrder(orderId: String, paypalOrderId: String): PayPalCaptureResponse =
        customerOrdersApi.capturePayPalOrder(orderId, PayPalCaptureRequest(paypalOrderId))

    suspend fun syncPayPalPayment(orderId: String): PaymentSyncResponse =
        customerOrdersApi.syncPayPalPayment(orderId)

    suspend fun getActiveCheckoutDraft(): CheckoutDraftDto? {
        val response = checkoutDraftsApi.getActiveDraft()
        if (!response.isSuccessful) throw HttpException(response)
        if (response.code() == 204) return null
        return response.body()
    }

    suspend fun getCheckoutDraft(draftId: String): CheckoutDraftDto =
        checkoutDraftsApi.getDraft(draftId)

    suspend fun createCheckoutDraftPayPalOrder(draftId: String, clientRequestId: String): CheckoutDraftPayPalResponse =
        checkoutDraftsApi.createPayPalOrder(draftId, PayPalOrderRequest(clientRequestId))

    suspend fun captureCheckoutDraftPayPalOrder(draftId: String, paypalOrderId: String): CheckoutDraftDto =
        checkoutDraftsApi.capturePayPalOrder(draftId, PayPalCaptureRequest(paypalOrderId))

    suspend fun syncCheckoutDraftPayment(draftId: String): CheckoutDraftSyncResponse =
        checkoutDraftsApi.syncPayPalPayment(draftId)

    suspend fun declineCheckoutDraft(draftId: String): CheckoutDraftDto =
        checkoutDraftsApi.declineDraft(draftId)

    suspend fun searchPublicShops(
        search: String,
        lat: Double?,
        lng: Double?,
        page: Int
    ): List<PublicShopSummaryDto> =
        publicShopsApi.searchShops(search = search, lat = lat, lng = lng, page = page)

    suspend fun getNearbyShops(
        lat: Double?,
        lng: Double?,
        municipality: String
    ): NearbyResultDto =
        publicShopsApi.nearbyShops(lat = lat, lng = lng, municipality = municipality)

    suspend fun reverseGeocode(lat: Double, lng: Double): ReverseGeocodeDto =
        publicShopsApi.reverseGeocode(lat = lat, lng = lng)

    suspend fun forwardGeocode(query: String): ForwardGeocodeDto =
        publicShopsApi.forwardGeocode(query)

    suspend fun getPublicShop(shopId: String): PublicShopDetailDto =
        publicShopsApi.getShopDetail(shopId)

    suspend fun getPublicShopRatings(shopId: String): ShopRatingSummaryDto =
        publicShopsApi.getShopRatings(shopId)

    suspend fun listShopServices(): List<ShopServiceDto> =
        shopOperationsApi.listServices()

    suspend fun createShopService(request: ShopServiceRequest): ShopServiceDto =
        shopOperationsApi.createService(request)

    suspend fun updateShopService(serviceId: String, request: ShopServiceRequest): ShopServiceDto =
        shopOperationsApi.updateService(serviceId, request)

    suspend fun activateShopService(serviceId: String): ShopServiceDto =
        shopOperationsApi.activateService(serviceId)

    suspend fun deactivateShopService(serviceId: String): ShopServiceDto =
        shopOperationsApi.deactivateService(serviceId)

    suspend fun listShopAddOns(): List<ShopAddOnDto> =
        shopOperationsApi.listAddOns()

    suspend fun createShopAddOn(request: ShopAddOnRequest): ShopAddOnDto =
        shopOperationsApi.createAddOn(request)

    suspend fun updateShopAddOn(addOnId: String, request: ShopAddOnRequest): ShopAddOnDto =
        shopOperationsApi.updateAddOn(addOnId, request)

    suspend fun activateShopAddOn(addOnId: String): ShopAddOnDto =
        shopOperationsApi.activateAddOn(addOnId)

    suspend fun deactivateShopAddOn(addOnId: String): ShopAddOnDto =
        shopOperationsApi.deactivateAddOn(addOnId)

    suspend fun listShopOrders(
        stage: String?,
        search: String?,
        page: Int
    ): StaffOrdersPageResponse =
        shopOperationsApi.listOrders(
            stage = stage?.takeIf { it.isNotBlank() },
            search = search?.takeIf { it.isNotBlank() },
            page = page
        )

    suspend fun getShopOrder(orderId: String): StaffOrderDetailResponse =
        shopOperationsApi.getOrder(orderId)

    suspend fun listReadyOrders(): ReadyOrdersResponse =
        shopOperationsApi.listReadyOrders()

    suspend fun getShopRegistration(): ShopRegistrationStatusDto =
        shopOperationsApi.getShopRegistration()

    suspend fun registerShop(parts: List<MultipartBody.Part>): ShopRegistrationResultDto =
        shopOperationsApi.registerShop(parts)

    suspend fun resubmitShopRegistration(parts: List<MultipartBody.Part>): ShopRegistrationResultDto =
        shopOperationsApi.resubmitShopRegistration(parts)

    suspend fun getShopRegistrationHistory(): List<ShopHistoryEntryDto> =
        shopOperationsApi.getShopRegistrationHistory()

    suspend fun withdrawShopRegistration() {
        shopOperationsApi.withdrawShopRegistration()
    }

    suspend fun startNewShopApplication() {
        shopOperationsApi.startNewShopApplication()
    }

    suspend fun replaceShopRegistrationDocument(
        documentId: String,
        parts: List<MultipartBody.Part>
    ): ShopDocumentDto =
        shopOperationsApi.replaceShopRegistrationDocument(documentId, parts)

    suspend fun deleteShopRegistrationDocument(documentId: String) {
        shopOperationsApi.deleteShopRegistrationDocument(documentId)
    }

    suspend fun downloadShopDocument(documentId: String): ByteArray =
        shopOperationsApi.downloadShopDocument(documentId).use { body -> body.bytes() }

    suspend fun getShopProfile(): ShopProfileDto =
        shopOperationsApi.getShopProfile()

    suspend fun updateShopProfile(request: ShopProfileUpdateRequest): ShopProfileDto =
        shopOperationsApi.updateShopProfile(request)

    suspend fun geocodeShopAddress(query: String): ShopGeocodeDto =
        shopOperationsApi.geocodeShopAddress(query)

    suspend fun uploadShopProfileImage(
        bytes: ByteArray,
        fileName: String,
        contentType: String
    ): ShopProfileDto {
        val body = bytes.toRequestBody(contentType.toMediaTypeOrNull())
        val part = MultipartBody.Part.createFormData("image", fileName, body)
        return shopOperationsApi.uploadShopProfileImage(part)
    }

    suspend fun deleteShopProfileImage(): ShopProfileDto =
        shopOperationsApi.deleteShopProfileImage()

    suspend fun listShopStaff(): List<StaffMemberDto> =
        shopOperationsApi.listShopStaff()

    suspend fun deactivateStaff(staffUserId: String): StaffMemberDto =
        shopOperationsApi.deactivateStaff(staffUserId)

    suspend fun removeStaff(staffUserId: String): StaffMemberDto =
        shopOperationsApi.removeStaff(staffUserId)

    suspend fun listStaffInvitations(): List<StaffInvitationDto> =
        shopOperationsApi.listStaffInvitations()

    suspend fun inviteStaff(request: StaffInviteRequest): StaffInvitationLinkDto =
        shopOperationsApi.inviteStaff(request)

    suspend fun revokeStaffInvitation(invitationId: String): StaffInvitationDto =
        shopOperationsApi.revokeStaffInvitation(invitationId)

    suspend fun resendStaffInvitation(invitationId: String): StaffInvitationLinkDto =
        shopOperationsApi.resendStaffInvitation(invitationId)

    suspend fun acceptStaffInvitation(token: String): AcceptInvitationResultDto =
        shopOperationsApi.acceptStaffInvitation(AcceptInvitationRequest(token))

    suspend fun listMyInvitations(): List<InboxInvitationDto> =
        shopOperationsApi.listMyInvitations()

    suspend fun acceptMyInvitation(invitationId: String): InvitationActionResultDto =
        shopOperationsApi.acceptMyInvitation(invitationId)

    suspend fun declineMyInvitation(invitationId: String): InvitationActionResultDto =
        shopOperationsApi.declineMyInvitation(invitationId)

    suspend fun refreshCurrentSession(): AuthSessionResponse {
        val user = firebaseAuth.currentUser
            ?: throw IllegalStateException("Sign in with a verified account before continuing.")
        return establishSession(user)
    }

    suspend fun listStaffPresence(): List<StaffPresenceDto> =
        shopOperationsApi.listStaffPresence()

    suspend fun getOwnerReport(
        from: String?,
        to: String?,
        year: Int,
        timezone: String
    ): OwnerReportDto =
        shopOperationsApi.getOwnerReport(from, to, year, timezone)

    suspend fun advanceShopOrder(
        orderId: String,
        expectedStage: String,
        clientRequestId: String
    ): StaffOrderSummaryDto =
        shopOperationsApi.advanceStage(orderId, AdvanceStageRequest(expectedStage, clientRequestId))

    suspend fun recordShopCashPayment(orderId: String): StaffOrderSummaryDto =
        shopOperationsApi.recordCashPayment(orderId)

    suspend fun updateShopOrder(
        orderId: String,
        request: UpdateShopOrderRequest
    ): StaffOrderSummaryDto =
        shopOperationsApi.updateOrder(orderId, request)

    suspend fun deleteShopOrder(
        orderId: String,
        reason: String?
    ): StaffOrderSummaryDto =
        shopOperationsApi.deleteOrder(orderId, DeleteShopOrderRequest(reason))

    suspend fun findStaffCustomerMatch(email: String): CustomerMatchResponse =
        shopOperationsApi.customerMatch(email.trim())

    suspend fun createShopOrder(request: CreateShopOrderRequest): StaffOrderSummaryDto =
        shopOperationsApi.createOrder(request)

    suspend fun createStaffCheckoutDraft(request: CreateShopOrderRequest): CheckoutDraftDto =
        shopOperationsApi.createCheckoutDraft(request)

    suspend fun getStaffCheckoutDraft(draftId: String): CheckoutDraftDto =
        shopOperationsApi.getCheckoutDraft(draftId)

    suspend fun cancelStaffCheckoutDraft(draftId: String): CheckoutDraftDto =
        shopOperationsApi.cancelCheckoutDraft(draftId)

    suspend fun createOrderFromStaffCheckoutDraft(draftId: String): StaffOrderSummaryDto =
        shopOperationsApi.createOrderFromCheckoutDraft(draftId)

    suspend fun restoreSession(): AuthSessionResponse? {
        val user = firebaseAuth.currentUser ?: return null
        return try {
            debugLogger.log("restoreSession: step=reload")
            user.reload().await()
            establishSession(user)
        } catch (error: EmailNotVerifiedException) {
            throw error
        } catch (error: HttpException) {
            logStepFailure("restoreSession", error)
            if (error.code() == 401 || error.code() == 403) {
                firebaseAuth.signOut()
                onClearNetworkAuth()
            }
            throw error
        } catch (ce: CancellationException) {
            throw ce
        } catch (error: Throwable) {
            logStepFailure("restoreSession", error)
            throw error
        }
    }

    fun signOut(clearDrafts: Boolean = true) {
        debugLogger.log("signOut: clearing FirebaseAuth and network cache (clearDrafts=$clearDrafts)")
        firebaseAuth.signOut()
        onClearNetworkAuth()
        if (clearDrafts) {
            pendingProfileApplier.clearAll()
        }
    }

    private suspend fun establishSession(user: FirebaseUser): AuthSessionResponse {
        debugLogger.log("establishSession: step=emailVerifiedCheck verified=${user.isEmailVerified}")
        if (!user.isEmailVerified) {
            firebaseAuth.signOut()
            onClearNetworkAuth()
            throw EmailNotVerifiedException()
        }

        val idToken = try {
            debugLogger.log("establishSession: step=getIdToken(true)")
            user.getIdToken(true).await().token
                ?: throw IllegalStateException("Could not obtain a Firebase ID token.")
        } catch (ce: CancellationException) {
            throw ce
        } catch (error: Throwable) {
            logStepFailure("getIdToken(true)", error)
            throw error
        }

        val session = try {
            debugLogger.log("establishSession: step=POST /api/auth/session")
            authApi.createSession("Bearer $idToken")
        } catch (ce: CancellationException) {
            throw ce
        } catch (error: Throwable) {
            logStepFailure("POST /api/auth/session", error)
            throw error
        }

        if (UserRole.fromApiValue(session.role) == null) {
            debugLogger.log("establishSession: unsupported role=${session.role}")
            firebaseAuth.signOut()
            onClearNetworkAuth()
            throw UnsupportedRoleException(session.role)
        }

        val savedProfile = pendingProfileApplier.applyIfPresent(user.uid)
        return if (savedProfile != null) {
            session.copy(
                fullName = savedProfile.fullName.ifBlank { session.fullName },
                latitude = savedProfile.latitude ?: session.latitude,
                longitude = savedProfile.longitude ?: session.longitude
            )
        } else {
            session
        }
    }

    private fun logStepFailure(step: String, error: Throwable) {
        val code = (error as? FirebaseAuthException)?.errorCode
        val httpCode = (error as? HttpException)?.code()
        val safeBody = if (error is HttpException) {
            runCatching { error.response()?.errorBody()?.string()?.take(200) }.getOrNull()
        } else {
            null
        }
        debugLogger.log(
            "Step $step failed: ${error::class.java.simpleName} firebaseCode=${code ?: "none"} httpCode=${httpCode ?: "none"} body=${safeBody ?: "none"}"
        )
    }
}
