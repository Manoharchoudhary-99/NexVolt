package com.example.data.remote

import android.content.Context
import android.location.Geocoder
import android.os.Build
import android.util.Log
import com.example.domain.engine.EvRouteEngine
import com.example.domain.model.ChargerConnector
import com.example.domain.model.ChargingStation
import com.example.domain.model.ConnectorType
import com.example.domain.model.GeoPoint
import com.example.domain.model.PlaceSuggestion
import com.example.domain.model.RawRoute
import com.example.domain.model.TurnInstruction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Real-world, API-key-free geospatial backend powered by:
 * - OpenStreetMap Overpass API (fast bbox query across multiple mirrors) for real EV chargers
 * - OpenStreetMap Nominatim real POI fallback when Overpass is overloaded (HTTP 504/429)
 * - OpenStreetMap Nominatim for real worldwide geocoding, reverse geocoding & autocomplete
 * - OSRM public routing server for real driving routes, distances, ETAs, and turn steps
 */
object RealOsmDataService {
    private const val TAG = "RealOsmDataService"
    private const val USER_AGENT = "NexVoltEvApp/1.0 (Android EV Route Planner)"
    private const val STATION_CACHE_TTL_MS = 10 * 60 * 1000L

    private data class CachedStations(val savedAtMs: Long, val stations: List<ChargingStation>)
    private val stationCache = ConcurrentHashMap<String, CachedStations>()

    private fun openGet(urlStr: String, timeoutMs: Int = 8000): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code from geospatial service")
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun openPost(urlStr: String, formBody: String, timeoutMs: Int = 12000): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            conn.outputStream.use { it.write(formBody.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code from Overpass API")
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun reverseGeocode(context: Context, point: GeoPoint): String =
        withContext(Dispatchers.IO) {
            // 1. Try Android platform Geocoder first (fast when available on device)
            try {
                if (Geocoder.isPresent()) {
                    val geocoder = Geocoder(context, Locale.getDefault())
                    @Suppress("DEPRECATION")
                    val addresses = if (Build.VERSION.SDK_INT >= 33) {
                        // Use synchronous fallback wrapper safely if needed; use legacy lookup inside IO thread
                        geocoder.getFromLocation(point.latitude, point.longitude, 1)
                    } else {
                        geocoder.getFromLocation(point.latitude, point.longitude, 1)
                    }
                    val addr = addresses?.firstOrNull()
                    if (addr != null) {
                        val area = listOfNotNull(
                            addr.subLocality?.takeIf { it.isNotBlank() },
                            addr.locality?.takeIf { it.isNotBlank() } ?: addr.subAdminArea?.takeIf { it.isNotBlank() },
                        ).distinct().joinToString(", ")
                        if (area.isNotBlank()) return@withContext area
                        val line = addr.getAddressLine(0)?.takeIf { it.isNotBlank() }
                        if (line != null) return@withContext line.split(",").take(2).joinToString(",").trim()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Android Geocoder failed: ${e.message}")
            }

            // 2. Fallback to real OpenStreetMap Nominatim reverse geocoding
            try {
                val url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=${point.latitude}&lon=${point.longitude}&zoom=16"
                val body = openGet(url, timeoutMs = 6000)
                val obj = JSONObject(body)
                val addr = obj.optJSONObject("address")
                if (addr != null) {
                    val local = addr.optString("suburb").ifBlank {
                        addr.optString("neighbourhood").ifBlank {
                            addr.optString("road").ifBlank { addr.optString("quarter") }
                        }
                    }
                    val city = addr.optString("city").ifBlank {
                        addr.optString("town").ifBlank {
                            addr.optString("village").ifBlank { addr.optString("county") }
                        }
                    }
                    val combined = listOf(local, city).filter { it.isNotBlank() }.distinct().joinToString(", ")
                    if (combined.isNotBlank()) return@withContext combined
                }
                val display = obj.optString("display_name")
                if (display.isNotBlank()) {
                    return@withContext display.split(",").take(2).joinToString(",").trim()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Nominatim reverse geocode failed: ${e.message}")
            }

            "%.4f, %.4f".format(Locale.US, point.latitude, point.longitude)
        }

    suspend fun searchPlaces(
        query: String,
        biasLocation: GeoPoint? = null,
    ): List<PlaceSuggestion> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()
        try {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val biasParams = if (biasLocation != null && biasLocation.latitude.isFinite() && biasLocation.longitude.isFinite()) {
                val left = biasLocation.longitude - 0.8
                val right = biasLocation.longitude + 0.8
                val top = biasLocation.latitude + 0.8
                val bottom = biasLocation.latitude - 0.8
                "&viewbox=$left,$top,$right,$bottom&bounded=0"
            } else ""
            val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&addressdetails=1&countrycodes=in&limit=8&q=$encoded$biasParams"
            val body = openGet(url, timeoutMs = 7000)
            val arr = JSONArray(body)
            val results = mutableListOf<PlaceSuggestion>()
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val lat = item.optString("lat").toDoubleOrNull() ?: continue
                val lon = item.optString("lon").toDoubleOrNull() ?: continue
                val name = item.optString("name").ifBlank {
                    item.optString("display_name").substringBefore(",")
                }.trim()
                val full = item.optString("display_name").trim()
                val secondary = full.substringAfter(",", "").trim().ifBlank { "Location" }
                results.add(
                    PlaceSuggestion(
                        placeId = "osm_${item.optString("place_id", "$i")}",
                        primaryText = name,
                        secondaryText = secondary,
                        location = GeoPoint(lat, lon),
                        fromOfflineCatalog = false,
                    )
                )
            }
            results
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Nominatim search failed: ${e.message}")
            emptyList()
        }
    }

    suspend fun fetchNearbyEvStations(
        center: GeoPoint,
        radiusMeters: Int = 15000,
    ): List<ChargingStation> = withContext(Dispatchers.IO) {
        val lat = center.latitude
        val lng = center.longitude
        if (!lat.isFinite() || !lng.isFinite()) return@withContext emptyList()

        // Short-circuit duplicate requests for the same ~1 km cell within 10 minutes
        val gridKey = "${"%.2f".format(Locale.US, lat)}_${"%.2f".format(Locale.US, lng)}_$radiusMeters"
        val now = System.currentTimeMillis()
        stationCache[gridKey]?.let { cached ->
            if (now - cached.savedAtMs < STATION_CACHE_TTL_MS && cached.stations.isNotEmpty()) {
                return@withContext cached.stations.map { stn ->
                    stn.copy(distanceKm = EvRouteEngine.haversineKm(center, stn.location))
                }.sortedBy { it.distanceKm }
            }
        }

        // Convert radius to a bbox so Overpass uses its fast R-tree spatial index instead of slow around()
        val effectiveRadiusM = radiusMeters.coerceIn(3000, 15000)
        val latDelta = effectiveRadiusM / 111320.0
        val lngDelta = effectiveRadiusM / (111320.0 * cos(Math.toRadians(lat)).coerceAtLeast(0.15))
        val south = (lat - latDelta).coerceIn(-90.0, 90.0)
        val north = (lat + latDelta).coerceIn(-90.0, 90.0)
        val west = (lng - lngDelta).coerceIn(-180.0, 180.0)
        val east = (lng + lngDelta).coerceIn(-180.0, 180.0)
        val bbox = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f", south, west, north, east)

        val query = """
            [out:json][timeout:10][maxsize:10000000];
            (
              node["amenity"="charging_station"]($bbox);
              way["amenity"="charging_station"]($bbox);
            );
            out center 50;
        """.trimIndent()

        val endpoints = listOf(
            "https://lz4.overpass-api.de/api/interpreter",
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter",
        )

        var lastIssue: String? = null
        for (endpoint in endpoints) {
            try {
                val encodedData = "data=" + URLEncoder.encode(query, "UTF-8")
                val body = openPost(endpoint, encodedData, timeoutMs = 8000)
                val parsed = parseOverpassStations(body, center)
                if (parsed.isNotEmpty()) {
                    stationCache[gridKey] = CachedStations(now, parsed)
                }
                return@withContext parsed
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastIssue = "${e.message}"
                Log.w(TAG, "Overpass mirror unavailable ($endpoint): $lastIssue")
            }
        }

        // Fallback: real EV charging station POIs from Nominatim (separate infrastructure from Overpass)
        Log.w(TAG, "Overpass mirrors unavailable ($lastIssue); trying Nominatim charging_station search")
        val nominatimStations = fetchStationsViaNominatim(center, west, north, east, south)
        if (nominatimStations.isNotEmpty()) {
            stationCache[gridKey] = CachedStations(now, nominatimStations)
        }
        nominatimStations
    }

    private fun parseOverpassStations(body: String, center: GeoPoint): List<ChargingStation> {
        val root = JSONObject(body)
        val elements = root.optJSONArray("elements") ?: return emptyList()
        val parsed = mutableListOf<ChargingStation>()
        val seenIds = mutableSetOf<String>()

        for (i in 0 until elements.length()) {
            val el = elements.getJSONObject(i)
            val id = "osm_${el.optString("type")}_${el.optLong("id")}"
            if (!seenIds.add(id)) continue

            val stnLat = if (el.has("lat")) el.optDouble("lat") else el.optJSONObject("center")?.optDouble("lat") ?: Double.NaN
            val stnLng = if (el.has("lon")) el.optDouble("lon") else el.optJSONObject("center")?.optDouble("lon") ?: Double.NaN
            if (!stnLat.isFinite() || !stnLng.isFinite()) continue

            val tags = el.optJSONObject("tags") ?: JSONObject()
            val operator = tags.optString("operator").ifBlank {
                tags.optString("brand").ifBlank {
                    tags.optString("network").ifBlank { "EV Charging Network" }
                }
            }.trim()
            val rawName = tags.optString("name").ifBlank {
                val street = tags.optString("addr:street")
                if (street.isNotBlank()) "$operator · $street" else "$operator Charging Station"
            }.trim()
            val locality = tags.optString("addr:suburb").ifBlank {
                tags.optString("addr:city").ifBlank {
                    tags.optString("addr:district").ifBlank {
                        tags.optString("addr:street").ifBlank { "Nearby" }
                    }
                }
            }.trim()
            val addressParts = listOf(
                tags.optString("addr:housenumber"),
                tags.optString("addr:street"),
                tags.optString("addr:suburb"),
                tags.optString("addr:city"),
                tags.optString("addr:postcode"),
            ).filter { it.isNotBlank() }
            val address = if (addressParts.isNotEmpty()) {
                addressParts.joinToString(", ")
            } else {
                "%.4f, %.4f".format(Locale.US, stnLat, stnLng)
            }

            val capacity = tags.optString("capacity").toIntOrNull()?.coerceIn(1, 24) ?: 2
            val maxOutputKw = parsePowerKw(tags)
            val connectors = parseConnectors(tags, capacity, maxOutputKw)
            val openHours = tags.optString("opening_hours").ifBlank { "Hours unlisted" }
            val amenities = buildList {
                if (tags.optString("parking").isNotBlank() || tags.optString("access") == "public") add("Public Parking")
                if (tags.optString("fee") == "no") add("Free")
                if (tags.optString("wheelchair") == "yes") add("Wheelchair Access")
                if (tags.optString("lit") == "yes") add("Lit Area")
                if (openHours == "24/7") add("Open 24/7")
                if (tags.optString("motorcar") == "yes") add("Cars")
            }

            val pt = GeoPoint(stnLat, stnLng)
            val distKm = EvRouteEngine.haversineKm(center, pt)
            val osmImageUrl = tags.optString("image")
                .trim()
                .takeIf { it.startsWith("https://") }
                ?: ""

            parsed.add(
                ChargingStation(
                    id = id,
                    name = rawName,
                    operator = operator,
                    locality = locality,
                    address = address,
                    location = pt,
                    connectors = connectors,
                    reliabilityScore = 90,
                    amenities = amenities,
                    openHours = openHours,
                    bookable = false,
                    demoData = false,
                    distanceKm = distKm,
                    imageUrl = osmImageUrl,
                )
            )
        }

        return parsed.sortedBy { it.distanceKm }
    }

    private fun fetchStationsViaNominatim(
        center: GeoPoint,
        west: Double,
        north: Double,
        east: Double,
        south: Double,
    ): List<ChargingStation> {
        val viewbox = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f", west, north, east, south)
        val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&addressdetails=1&limit=30&q=" +
            URLEncoder.encode("ev charging station", "UTF-8") +
            "&viewbox=$viewbox&bounded=1"
        return try {
            val body = openGet(url, timeoutMs = 8000)
            val arr = JSONArray(body)
            val out = mutableListOf<ChargingStation>()
            val seenIds = mutableSetOf<String>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val cat = obj.optString("category")
                val type = obj.optString("type")
                val displayName = obj.optString("display_name")
                val looksLikeCharger = type == "charging_station" ||
                    (cat == "amenity" && displayName.contains("charg", ignoreCase = true)) ||
                    displayName.contains("charging", ignoreCase = true) ||
                    displayName.contains("supercharger", ignoreCase = true)
                if (!looksLikeCharger) continue

                val stnLat = obj.optString("lat").toDoubleOrNull() ?: continue
                val stnLng = obj.optString("lon").toDoubleOrNull() ?: continue
                val id = "nom_${obj.optString("place_id", "$i")}"
                if (!seenIds.add(id)) continue

                val addrObj = obj.optJSONObject("address")
                val locality = addrObj?.let {
                    it.optString("suburb").ifBlank {
                        it.optString("neighbourhood").ifBlank {
                            it.optString("city").ifBlank {
                                it.optString("town").ifBlank { it.optString("county") }
                            }
                        }
                    }
                }.orEmpty().ifBlank { "Nearby" }

                val rawName = obj.optString("name").ifBlank {
                    displayName.substringBefore(",")
                }.trim().ifBlank { "EV Charging Station" }

                val pt = GeoPoint(stnLat, stnLng)
                val distKm = EvRouteEngine.haversineKm(center, pt)
                out.add(
                    ChargingStation(
                        id = id,
                        name = rawName,
                        operator = "OpenStreetMap",
                        locality = locality,
                        address = displayName.ifBlank { "%.4f, %.4f".format(Locale.US, stnLat, stnLng) },
                        location = pt,
                        connectors = listOf(
                            ChargerConnector(
                                type = ConnectorType.CCS2,
                                maxPowerKw = 50.0,
                                totalCount = 2,
                                availableCount = 2,
                                pricePerKwhInr = 19.0,
                                isDcFast = true,
                            )
                        ),
                        reliabilityScore = 88,
                        amenities = listOf("Public Access"),
                        openHours = "Hours unlisted",
                        bookable = false,
                        demoData = false,
                        distanceKm = distKm,
                    )
                )
            }
            out.sortedBy { it.distanceKm }
        } catch (e: Exception) {
            Log.w(TAG, "Nominatim EV fallback failed: ${e.message}")
            emptyList()
        }
    }

    suspend fun fetchOsrmRoutes(
        origin: GeoPoint,
        destination: GeoPoint,
        originLabel: String,
        destinationLabel: String,
    ): List<RawRoute> = withContext(Dispatchers.IO) {
        try {
            val url = "https://router.project-osrm.org/route/v1/driving/" +
                "${origin.longitude},${origin.latitude};${destination.longitude},${destination.latitude}" +
                "?alternatives=true&overview=full&geometries=geojson&steps=true"
            val body = openGet(url, timeoutMs = 8000)
            val root = JSONObject(body)
            val routes = root.optJSONArray("routes") ?: return@withContext emptyList()
            val out = mutableListOf<RawRoute>()
            for (i in 0 until routes.length()) {
                val r = routes.getJSONObject(i)
                val distKm = r.optDouble("distance", 0.0) / 1000.0
                val durMin = (r.optDouble("duration", 0.0) / 60.0).roundToInt().coerceAtLeast(1)
                val coords = r.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                val pts = ArrayList<GeoPoint>(coords.length())
                for (j in 0 until coords.length()) {
                    val c = coords.getJSONArray(j)
                    val lng = c.getDouble(0)
                    val lat = c.getDouble(1)
                    if (lat.isFinite() && lng.isFinite()) pts.add(GeoPoint(lat, lng))
                }
                if (pts.size < 2) continue

                val steps = mutableListOf<TurnInstruction>()
                val legs = r.optJSONArray("legs")
                if (legs != null && legs.length() > 0) {
                    val rawSteps = legs.getJSONObject(0).optJSONArray("steps")
                    if (rawSteps != null) {
                        for (sIdx in 0 until minOf(rawSteps.length(), 18)) {
                            val st = rawSteps.getJSONObject(sIdx)
                            val road = st.optString("name").trim()
                            val man = st.optJSONObject("maneuver")
                            val type = man?.optString("type").orEmpty().replaceFirstChar { it.uppercase() }
                            val mod = man?.optString("modifier").orEmpty()
                            val dm = st.optDouble("distance", 0.0)
                            val dText = if (dm >= 1000.0) "%.1f km".format(dm / 1000.0) else "${dm.roundToInt()} m"
                            val instruction = listOf(type, mod, if (road.isNotBlank()) "on $road" else "")
                                .filter { it.isNotBlank() }
                                .joinToString(" ")
                                .ifBlank { "Continue" }
                            steps.add(TurnInstruction(instruction, dText, type.uppercase()))
                        }
                    }
                }

                out.add(
                    RawRoute(
                        id = "osrm_route_$i",
                        label = when (i) {
                            0 -> "Fastest"
                            1 -> "Alternative"
                            else -> "Route ${i + 1}"
                        },
                        summary = "$originLabel → $destinationLabel",
                        distanceKm = distKm,
                        durationMinutes = durMin,
                        points = pts,
                        instructions = steps,
                        fromLiveApi = true,
                    )
                )
            }
            out
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "OSRM route fetch failed: ${e.message}")
            emptyList()
        }
    }

    private fun parsePowerKw(tags: JSONObject): Double {
        val candidates = listOf(
            tags.optString("socket:ccs2:output"),
            tags.optString("socket:type2_combo:output"),
            tags.optString("socket:type1_combo:output"),
            tags.optString("socket:chademo:output"),
            tags.optString("socket:type2:output"),
            tags.optString("max_output"),
            tags.optString("output"),
        )
        for (raw in candidates) {
            if (raw.isBlank()) continue
            val m = Regex("([0-9]+(?:\\.[0-9]+)?)").find(raw)
            val v = m?.groupValues?.get(1)?.toDoubleOrNull()
            if (v != null && v > 0.0) return v
        }
        // Heuristic: DC socket tags usually imply fast charging
        return if (tags.has("socket:ccs2") || tags.has("socket:type2_combo") || tags.has("socket:type1_combo") || tags.has("socket:chademo")) {
            50.0
        } else {
            22.0
        }
    }

    private fun parseConnectors(tags: JSONObject, totalCapacity: Int, maxKw: Double): List<ChargerConnector> {
        val list = mutableListOf<ChargerConnector>()
        val hasCcs = tags.has("socket:ccs2") || tags.has("socket:type2_combo") || tags.has("socket:type1_combo")
        val hasType2 = tags.has("socket:type2")
        val hasChademo = tags.has("socket:chademo")
        val hasBharatDc = tags.has("socket:bharat_dc_001") || tags.has("socket:gb_dc")
        val priceTag = tags.optString("charge")
        val parsedPrice = Regex("([0-9]+(?:\\.[0-9]+)?)").find(priceTag)?.groupValues?.get(1)?.toDoubleOrNull()

        if (hasCcs) {
            val kw = parseSpecificKw(tags, "socket:ccs2:output", "socket:type2_combo:output", defaultKw = maxKw.coerceAtLeast(30.0))
            val count = tags.optString("socket:ccs2").toIntOrNull()
                ?: tags.optString("socket:type2_combo").toIntOrNull()
                ?: totalCapacity
            list.add(
                ChargerConnector(
                    type = ConnectorType.CCS2,
                    maxPowerKw = kw,
                    totalCount = count.coerceAtLeast(1),
                    availableCount = count.coerceAtLeast(1), // OSM doesn't carry real-time bay telemetry
                    pricePerKwhInr = parsedPrice ?: 19.0,
                    isDcFast = true,
                )
            )
        }
        if (hasType2) {
            val kw = parseSpecificKw(tags, "socket:type2:output", defaultKw = if (maxKw <= 22.0) maxKw else 11.0)
            val count = tags.optString("socket:type2").toIntOrNull() ?: 1
            list.add(
                ChargerConnector(
                    type = ConnectorType.TYPE2,
                    maxPowerKw = kw,
                    totalCount = count.coerceAtLeast(1),
                    availableCount = count.coerceAtLeast(1),
                    pricePerKwhInr = parsedPrice ?: 15.0,
                    isDcFast = false,
                )
            )
        }
        if (hasChademo) {
            val kw = parseSpecificKw(tags, "socket:chademo:output", defaultKw = 50.0)
            val count = tags.optString("socket:chademo").toIntOrNull() ?: 1
            list.add(
                ChargerConnector(
                    type = ConnectorType.CHADEMO,
                    maxPowerKw = kw,
                    totalCount = count.coerceAtLeast(1),
                    availableCount = count.coerceAtLeast(1),
                    pricePerKwhInr = parsedPrice ?: 20.0,
                    isDcFast = true,
                )
            )
        }
        if (hasBharatDc) {
            val count = tags.optString("socket:bharat_dc_001").toIntOrNull() ?: 1
            list.add(
                ChargerConnector(
                    type = ConnectorType.BHARAT_DC,
                    maxPowerKw = 30.0,
                    totalCount = count.coerceAtLeast(1),
                    availableCount = count.coerceAtLeast(1),
                    pricePerKwhInr = parsedPrice ?: 18.0,
                    isDcFast = true,
                )
            )
        }
        if (list.isEmpty()) {
            list.add(
                ChargerConnector(
                    type = ConnectorType.CCS2,
                    maxPowerKw = maxKw,
                    totalCount = totalCapacity.coerceAtLeast(1),
                    availableCount = totalCapacity.coerceAtLeast(1),
                    pricePerKwhInr = parsedPrice ?: 18.0,
                    isDcFast = maxKw >= 25.0,
                )
            )
        }
        return list
    }

    private fun parseSpecificKw(tags: JSONObject, vararg keys: String, defaultKw: Double): Double {
        for (k in keys) {
            val raw = tags.optString(k)
            val v = Regex("([0-9]+(?:\\.[0-9]+)?)").find(raw)?.groupValues?.get(1)?.toDoubleOrNull()
            if (v != null && v > 0.0) return v
        }
        return defaultKw
    }
}
