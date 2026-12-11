package com.example.spindletrack_android.data.api

import com.example.spindletrack_android.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {
    fun createRetrofit(firebaseAuth: FirebaseAuth): Retrofit {
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
                HttpLoggingInterceptor.Level.BASIC
            } else {
                HttpLoggingInterceptor.Level.NONE
            }
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(AuthTokenInterceptor(firebaseAuth))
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
    }

    fun createAuthApi(firebaseAuth: FirebaseAuth): AuthApi =
        createRetrofit(firebaseAuth).create(AuthApi::class.java)

    fun createProfileApi(firebaseAuth: FirebaseAuth): ProfileApi =
        createRetrofit(firebaseAuth).create(ProfileApi::class.java)
}
