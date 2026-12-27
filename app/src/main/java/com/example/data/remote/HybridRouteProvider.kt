package com.example.data.remote

import android.util.Log
import com.example.BuildConfig
import com.example.data.local.CacheDao
import com.example.data.local.PlaceCacheEntity
import com.example.data.local.RouteCacheEntity
import com.example.data.local.decodeRawRoute
import com.example.data.local.encodeCompact
import com.example.data.local.toDomain
import com.example.domain.engine.EvRouteEngine
import com.example.domain.model.GeoPoint
import com.example.domain.model.PlaceSuggestion
import com.example.domain.model.RawRoute
import com.example.domain.model.TurnInstruction
import com.example.domain.provider.PlaceSearchProvider
import com.example.domain.provider.RouteFetchResult
import com.example.domain.provider.RouteProvider
import kotlinx.coroutines.CancellationException
import kotlin.math.roundToInt

object MapsKeyConfig {
    private val GOOGLE_API_KEY_REGEX = Regex("^AIza[0-9A-Za-z_-]{30,}$")

    fun apiKey(): String = BuildConfig.MAPS_API_KEY.trim()

    fun isConfigured(): Boolean {
        val k = apiKey()
        return GOOGLE_API_KEY_REGEX.matches(k)
    }
}

class HybridRouteProvider(
    private val routesApi: GoogleRoutesApi,
    private val cacheDao: CacheDao,
) : RouteProvider {

    companion object {
        private const val CACHE_TTL_MS = 30 * 60 * 1000L // 30 minutes
    }

    override suspend fun computeRoutes(
        origin: GeoPoint,
        destination: GeoPoint,
        originLabel: String,
        destinationLabel: String,
    ): RouteFetchResult {
        val cacheKey = "${roundCoord(origin.latitude)},${roundCoord(origin.longitude)}_" +
            "${roundCoord(destination.latitude)},${roundCoord(destination.longitude)}"

        // 1. Check Room cache first for live routes only
        val cached = cacheDao.getRouteCache(cacheKey)
        if (cached != null && cached.isLiveApi && (System.currentTimeMillis() - cached.savedAtMs) < CACHE_TTL_MS) {
            val decoded = cached.routesJson.split("\n---\n").mapNotNull { decodeRawRoute(it) }
            if (decoded.isNotEmpty()) {
                return RouteFetchResult(
                    routes = decoded,
                    isLiveApi = true,
                    statusNotice = null,
                )
            }
        }

        // 2. Call Google Routes API (New) if key is configured
        if (MapsKeyConfig.isConfigured()) {
            try {
                val response = routesApi.computeRoutes(
                    apiKey = MapsKeyConfig.apiKey(),
                    request = ComputeRoutesRequest(
                        origin = WaypointDto(LocationWrapperDto(LatLngDto(origin.latitude, origin.longitude))),
                        destination = WaypointDto(LocationWrapperDto(LatLngDto(destination.latitude, destination.longitude))),
                        travelMode = "DRIVE",
                        routingPreference = "TRAFFIC_UNAWARE",
                        computeAlternativeRoutes = true,
                    ),
                )
                val apiRoutes = response.routes.orEmpty().mapIndexedNotNull { idx, dto ->
                    val enc = dto.polyline?.encodedPolyline ?: return@mapIndexedNotNull null
                    val pts = EvRouteEngine.decodePolyline(enc)
                    if (pts.size < 2) return@mapIndexedNotNull null
                    val distKm = (dto.distanceMeters ?: 0) / 1000.0
                    val durSec = dto.duration?.removeSuffix("s")?.toDoubleOrNull() ?: 0.0
                    val steps = dto.legs.orEmpty().flatMap { it.steps.orEmpty() }.take(18).mapNotNull { s ->
                        val text = s.navigationInstruction?.instructions?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        val stepKm = (s.distanceMeters ?: 0) / 1000.0
                        val dText = if (stepKm >= 1.0) "%.1f km".format(stepKm) else "${s.distanceMeters ?: 0} m"
                        TurnInstruction(text, dText, s.navigationInstruction.maneuver ?: "STRAIGHT")
                    }
                    RawRoute(
                        id = "live_route_$idx",
                        label = if (idx == 0) "Recommended" else "Alternative $idx",
                        summary = dto.description?.takeIf { it.isNotBlank() } ?: "$originLabel → $destinationLabel",
                        distanceKm = distKm,
                        durationMinutes = (durSec / 60.0).roundToInt().coerceAtLeast(1),
                        points = pts,
                        instructions = steps,
                        fromLiveApi = true,
                    )
                }

                if (apiRoutes.isNotEmpty()) {
                    cacheDao.saveRouteCache(
                        RouteCacheEntity(
                            cacheKey = cacheKey,
                            routesJson = apiRoutes.joinToString("\n---\n") { it.encodeCompact() },
                            isLiveApi = true,
                            savedAtMs = System.currentTimeMillis(),
                        )
                    )
                    return RouteFetchResult(routes = apiRoutes, isLiveApi = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("HybridRouteProvider", "Routes API failed, falling back to offline corridor: ${e.message}")
                val fallback = buildOfflinePreviewRoutes(origin, destination, originLabel, destinationLabel)
                return RouteFetchResult(
                    routes = fallback,
                    isLiveApi = false,
                    statusNotice = "Routes API unavailable — showing offline corridor preview",
                )
            }
        }

        // 3. Real worldwide road routing via OSRM (no API key required)
        val osrmRoutes = RealOsmDataService.fetchOsrmRoutes(origin, destination, originLabel, destinationLabel)
        if (osrmRoutes.isNotEmpty()) {
            cacheDao.saveRouteCache(
                RouteCacheEntity(
                    cacheKey = cacheKey,
                    routesJson = osrmRoutes.joinToString("\n---\n") { it.encodeCompact() },
                    isLiveApi = true,
                    savedAtMs = System.currentTimeMillis(),
                )
            )
            return RouteFetchResult(
                routes = osrmRoutes,
                isLiveApi = true,
                statusNotice = null,
            )
        }

        // 4. Straight-line offline fallback only when both APIs fail (e.g., no internet)
        val fallback = buildOfflinePreviewRoutes(origin, destination, originLabel, destinationLabel)
        return RouteFetchResult(
            routes = fallback,
            isLiveApi = false,
            statusNotice = "Offline · Estimated path",
        )
    }

    private fun buildOfflinePreviewRoutes(
        origin: GeoPoint,
        destination: GeoPoint,
        originLabel: String,
        destinationLabel: String,
    ): List<RawRoute> {
        val straightKm = EvRouteEngine.haversineKm(origin, destination).coerceAtLeast(1.5)
        val primaryKm = (straightKm * 1.24)
        val fastKm = (straightKm * 1.33)
        val ecoKm = (straightKm * 1.20)
        val avgCityKmh = if (straightKm > 40) 58.0 else 30.0

        val primaryPts = EvRouteEngine.buildIntermediatePoints(origin, destination, curveOffset = 0.008)
        val fastPts = EvRouteEngine.buildIntermediatePoints(origin, destination, curveOffset = -0.019)
        val ecoPts = EvRouteEngine.buildIntermediatePoints(origin, destination, curveOffset = 0.025)

        val baseSteps = listOf(
            TurnInstruction("Head out from $originLabel toward main road", "%.1f km".format(primaryKm * 0.2), "DEPART"),
            TurnInstruction("Continue along primary corridor", "%.1f km".format(primaryKm * 0.45), "STRAIGHT"),
            TurnInstruction("Keep left near recommended fast-charging junction", "%.1f km".format(primaryKm * 0.25), "TURN_SLIGHT_LEFT"),
            TurnInstruction("Arrive at $destinationLabel", "%.1f km".format(primaryKm * 0.1), "ARRIVE"),
        )

        return listOf(
            RawRoute(
                id = "preview_primary",
                label = "Balanced Route",
                summary = "Via primary corridor · Est.",
                distanceKm = primaryKm,
                durationMinutes = ((primaryKm / avgCityKmh) * 60).roundToInt().coerceAtLeast(6),
                points = primaryPts,
                instructions = baseSteps,
                fromLiveApi = false,
            ),
            RawRoute(
                id = "preview_express",
                label = "Fastest Estimate",
                summary = "Via highway / bypass · Est.",
                distanceKm = fastKm,
                durationMinutes = ((fastKm / (avgCityKmh * 1.18)) * 60).roundToInt().coerceAtLeast(5),
                points = fastPts,
                instructions = baseSteps,
                fromLiveApi = false,
            ),
            RawRoute(
                id = "preview_eco",
                label = "Eco Estimate",
                summary = "Shortest energy distance · Est.",
                distanceKm = ecoKm,
                durationMinutes = ((ecoKm / (avgCityKmh * 0.90)) * 60).roundToInt().coerceAtLeast(8),
                points = ecoPts,
                instructions = baseSteps,
                fromLiveApi = false,
            ),
        )
    }

    private fun roundCoord(v: Double): String = "%.3f".format(v)
}

class HybridPlaceSearchProvider(
    private val placesApi: GooglePlacesApi,
    private val cacheDao: CacheDao,
) : PlaceSearchProvider {

    @Volatile
    var biasLocation: GeoPoint? = null

    override suspend fun searchPlaces(query: String, sessionToken: String): List<PlaceSuggestion> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()

        val key = clean.lowercase()

        // Check Room cache first for live geocoded results
        val cached = cacheDao.getPlaceCache(key)
        if (cached.isNotEmpty()) {
            return cached.map { it.toDomain() }.take(8)
        }

        // 1. Try Google Places API (New) when valid AIza key is configured
        if (MapsKeyConfig.isConfigured() && clean.length >= 3) {
            try {
                val center = biasLocation
                val bias = if (center != null) {
                    LocationBiasDto(CircleDto(LatLngDto(center.latitude, center.longitude), 50000.0))
                } else {
                    LocationBiasDto()
                }
                val res = placesApi.autocomplete(
                    apiKey = MapsKeyConfig.apiKey(),
                    request = PlacesAutocompleteRequest(
                        input = clean,
                        sessionToken = sessionToken,
                        locationBias = bias,
                        includedRegionCodes = emptyList(),
                    ),
                )
                val remote = res.suggestions.orEmpty().mapNotNull { s ->
                    val pred = s.placePrediction ?: return@mapNotNull null
                    val id = pred.placeId ?: return@mapNotNull null
                    PlaceSuggestion(
                        placeId = id,
                        primaryText = pred.structuredFormat?.mainText?.text ?: return@mapNotNull null,
                        secondaryText = pred.structuredFormat?.secondaryText?.text ?: "",
                        location = null,
                        fromOfflineCatalog = false,
                    )
                }
                if (remote.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    cacheDao.savePlaces(
                        remote.map {
                            PlaceCacheEntity(
                                queryKey = key,
                                placeId = it.placeId,
                                primaryText = it.primaryText,
                                secondaryText = it.secondaryText,
                                lat = it.location?.latitude,
                                lng = it.location?.longitude,
                                savedAtMs = now,
                            )
                        }
                    )
                    return remote.take(8)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("HybridPlaces", "Places API autocomplete failed: ${e.message}")
            }
        }

        // 2. Real worldwide search via OpenStreetMap Nominatim (zero API key required)
        val osmResults = RealOsmDataService.searchPlaces(clean, biasLocation)
        if (osmResults.isNotEmpty()) {
            val now = System.currentTimeMillis()
            cacheDao.savePlaces(
                osmResults.map {
                    PlaceCacheEntity(
                        queryKey = key,
                        placeId = it.placeId,
                        primaryText = it.primaryText,
                        secondaryText = it.secondaryText,
                        lat = it.location?.latitude,
                        lng = it.location?.longitude,
                        savedAtMs = now,
                    )
                }
            )
            return osmResults
        }

        return emptyList()
    }

    override suspend fun resolvePlace(suggestion: PlaceSuggestion, sessionToken: String): GeoPoint? {
        if (suggestion.location != null) return suggestion.location
        if (!MapsKeyConfig.isConfigured()) return null
        return try {
            val details = placesApi.getPlaceDetails(
                placeId = suggestion.placeId,
                apiKey = MapsKeyConfig.apiKey(),
                sessionToken = sessionToken,
            )
            details.location?.let { GeoPoint(it.latitude, it.longitude) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("HybridPlaces", "Places details failed: ${e.message}")
            null
        }
    }
}
