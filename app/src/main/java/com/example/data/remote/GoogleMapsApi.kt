package com.example.data.remote

import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.POST
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.concurrent.TimeUnit

// ---- Google Routes API (New) DTOs ----

@JsonClass(generateAdapter = true)
data class ComputeRoutesRequest(
    val origin: WaypointDto,
    val destination: WaypointDto,
    val travelMode: String = "DRIVE",
    val routingPreference: String = "TRAFFIC_UNAWARE", // Lowest-cost Essentials SKU
    val computeAlternativeRoutes: Boolean = true,
    val units: String = "METRIC",
)

@JsonClass(generateAdapter = true)
data class WaypointDto(val location: LocationWrapperDto)

@JsonClass(generateAdapter = true)
data class LocationWrapperDto(val latLng: LatLngDto)

@JsonClass(generateAdapter = true)
data class LatLngDto(val latitude: Double, val longitude: Double)

@JsonClass(generateAdapter = true)
data class ComputeRoutesResponse(
    val routes: List<RouteDto>? = null,
)

@JsonClass(generateAdapter = true)
data class RouteDto(
    val distanceMeters: Int? = null,
    val duration: String? = null,
    val description: String? = null,
    val polyline: PolylineDto? = null,
    val legs: List<RouteLegDto>? = null,
)

@JsonClass(generateAdapter = true)
data class PolylineDto(val encodedPolyline: String? = null)

@JsonClass(generateAdapter = true)
data class RouteLegDto(val steps: List<RouteStepDto>? = null)

@JsonClass(generateAdapter = true)
data class RouteStepDto(
    val distanceMeters: Int? = null,
    val navigationInstruction: NavigationInstructionDto? = null,
)

@JsonClass(generateAdapter = true)
data class NavigationInstructionDto(
    val maneuver: String? = null,
    val instructions: String? = null,
)

interface GoogleRoutesApi {
    @POST("directions/v2:computeRoutes")
    suspend fun computeRoutes(
        @Header("X-Goog-Api-Key") apiKey: String,
        @Header("X-Goog-FieldMask") fieldMask: String =
            "routes.distanceMeters,routes.duration,routes.description,routes.polyline.encodedPolyline,routes.legs.steps.navigationInstruction,routes.legs.steps.distanceMeters",
        @Body request: ComputeRoutesRequest,
    ): ComputeRoutesResponse
}

// ---- Google Places API (New) DTOs ----

@JsonClass(generateAdapter = true)
data class PlacesAutocompleteRequest(
    val input: String,
    val sessionToken: String,
    val includedRegionCodes: List<String> = listOf("in"),
    val locationBias: LocationBiasDto = LocationBiasDto(),
)

@JsonClass(generateAdapter = true)
data class LocationBiasDto(
    val circle: CircleDto = CircleDto(),
)

@JsonClass(generateAdapter = true)
data class CircleDto(
    val center: LatLngDto = LatLngDto(18.5204, 73.8567),
    val radius: Double = 50000.0,
)

@JsonClass(generateAdapter = true)
data class PlacesAutocompleteResponse(
    val suggestions: List<PlaceSuggestionDto>? = null,
)

@JsonClass(generateAdapter = true)
data class PlaceSuggestionDto(
    val placePrediction: PlacePredictionDto? = null,
)

@JsonClass(generateAdapter = true)
data class PlacePredictionDto(
    val placeId: String? = null,
    val structuredFormat: StructuredFormatDto? = null,
)

@JsonClass(generateAdapter = true)
data class StructuredFormatDto(
    val mainText: TextDto? = null,
    val secondaryText: TextDto? = null,
)

@JsonClass(generateAdapter = true)
data class TextDto(val text: String? = null)

@JsonClass(generateAdapter = true)
data class PlaceDetailsResponse(
    val id: String? = null,
    val location: LatLngDto? = null,
)

interface GooglePlacesApi {
    @POST("v1/places:autocomplete")
    suspend fun autocomplete(
        @Header("X-Goog-Api-Key") apiKey: String,
        @Header("X-Goog-FieldMask") fieldMask: String =
            "suggestions.placePrediction.placeId,suggestions.placePrediction.structuredFormat.mainText.text,suggestions.placePrediction.structuredFormat.secondaryText.text",
        @Body request: PlacesAutocompleteRequest,
    ): PlacesAutocompleteResponse

    @GET("v1/places/{placeId}")
    suspend fun getPlaceDetails(
        @Path("placeId") placeId: String,
        @Header("X-Goog-Api-Key") apiKey: String,
        @Header("X-Goog-FieldMask") fieldMask: String = "id,location",
        @Header("X-Goog-Session-Token") sessionToken: String,
    ): PlaceDetailsResponse
}

object MapsNetworkFactory {
    private fun client(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        return OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    fun createRoutesApi(): GoogleRoutesApi = Retrofit.Builder()
        .baseUrl("https://routes.googleapis.com/")
        .client(client())
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GoogleRoutesApi::class.java)

    fun createPlacesApi(): GooglePlacesApi = Retrofit.Builder()
        .baseUrl("https://places.googleapis.com/")
        .client(client())
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GooglePlacesApi::class.java)
}
