package com.example.spindletrack_android.data.api

import com.example.spindletrack_android.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

class ApiServices(
    val authApi: AuthApi,
    val profileApi: ProfileApi,
    val customerOrdersApi: CustomerOrdersApi,
    val checkoutDraftsApi: CheckoutDraftsApi,
    val publicOrdersApi: PublicOrdersApi,
    val publicShopsApi: PublicShopsApi,
    val shopOperationsApi: ShopOperationsApi,
    private val tokenInterceptor: AuthTokenInterceptor,
    private val okHttpClient: OkHttpClient
) {
    fun clearAuthState() {
        tokenInterceptor.reset()
        okHttpClient.connectionPool.evictAll()
    }
}

object ApiClient {
    fun createServices(firebaseAuth: FirebaseAuth): ApiServices {
        val tokenInterceptor = AuthTokenInterceptor(firebaseAuth)
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(tokenInterceptor)
            .addInterceptor(logging)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(ApiConfig.baseUrl)
            .client(client)
            .addConverterFactory(SessionJson.json.asConverterFactory("application/json".toMediaType()))
            .build()

        return ApiServices(
            authApi = retrofit.create(AuthApi::class.java),
            profileApi = retrofit.create(ProfileApi::class.java),
            customerOrdersApi = retrofit.create(CustomerOrdersApi::class.java),
            checkoutDraftsApi = retrofit.create(CheckoutDraftsApi::class.java),
            publicOrdersApi = retrofit.create(PublicOrdersApi::class.java),
            publicShopsApi = retrofit.create(PublicShopsApi::class.java),
            shopOperationsApi = retrofit.create(ShopOperationsApi::class.java),
            tokenInterceptor = tokenInterceptor,
            okHttpClient = client
        )
    }

    fun createPublicOrdersApi(): PublicOrdersApi {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
        return Retrofit.Builder()
            .baseUrl(ApiConfig.baseUrl)
            .client(client)
            .addConverterFactory(SessionJson.json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(PublicOrdersApi::class.java)
    }
}
