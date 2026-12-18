package com.example.spindletrack_android.data.api

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/** Public shop directory endpoints; no authentication is required. */
interface PublicShopsApi {
    @GET("api/public/shops")
    suspend fun searchShops(
        @Query("search") search: String = "",
        @Query("lat") lat: Double? = null,
        @Query("lng") lng: Double? = null,
        @Query("page") page: Int = 0
    ): List<PublicShopSummaryDto>

    @GET("api/public/shops/nearby")
    suspend fun nearbyShops(
        @Query("lat") lat: Double? = null,
        @Query("lng") lng: Double? = null,
        @Query("municipality") municipality: String = "",
        @Query("radiusKm") radiusKm: Double? = null
    ): NearbyResultDto

    @GET("api/public/shops/reverse-geocode")
    suspend fun reverseGeocode(
        @Query("lat") lat: Double,
        @Query("lng") lng: Double
    ): ReverseGeocodeDto

    @GET("api/public/shops/geocode")
    suspend fun forwardGeocode(
        @Query("q") query: String
    ): ForwardGeocodeDto

    @GET("api/public/shops/{shopId}")
    suspend fun getShopDetail(@Path("shopId") shopId: String): PublicShopDetailDto

    @GET("api/public/shops/{shopId}/ratings")
    suspend fun getShopRatings(@Path("shopId") shopId: String): ShopRatingSummaryDto
}
