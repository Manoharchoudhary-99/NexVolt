package com.example.data.remote

import android.util.Log
import com.example.domain.model.ChargingStation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class RealLocationPhoto(
    val url: String,
    val title: String,
    val sourceLabel: String,
)

/**
 * Fetches real photographs of a charging station's actual location (zero AI-generated images).
 * Priority order:
 * 1. Direct OpenStreetMap `image` tag URL (if attached to the station node).
 * 2. Google Street View Static image (only when the user configures MAPS_API_KEY in Secrets).
 * 3. Geotagged real photographs from Wikimedia Commons near the station's exact GPS coordinates
 *    (with a locality fallback query for Pune/PCMC areas when fewer than 2 nearby photos exist).
 */
object RealStationPhotoService {
    private const val TAG = "RealStationPhotoService"
    private const val USER_AGENT = "NexVoltEvApp/1.0 (https://nexvolt.app; EV Charging Station Photos)"

    private val photoCache = ConcurrentHashMap<String, List<RealLocationPhoto>>()

    private val excludedTitleKeywords = listOf(
        "logo", "icon", "flag", "map", "diagram", "chart", "coat of arms",
        "locator", "symbol", "stamp", "poster", "banner", "emblem", "vector",
        "graph", "plan", "sketch", "painting", "engraving", "seal", "signature",
    )

    suspend fun fetchPhotosForStation(station: ChargingStation): List<RealLocationPhoto> {
        val cacheKey = "${station.id}|${"%.4f".format(Locale.US, station.location.latitude)},${"%.4f".format(Locale.US, station.location.longitude)}"
        photoCache[cacheKey]?.let { return it }

        return withContext(Dispatchers.IO) {
            val collected = mutableListOf<RealLocationPhoto>()
            val seenUrls = mutableSetOf<String>()

            fun addUnique(photo: RealLocationPhoto) {
                if (photo.url.startsWith("https://") && seenUrls.add(photo.url)) {
                    collected.add(photo)
                }
            }

            // 1. Direct real OSM photo tag if present
            if (station.imageUrl.startsWith("https://")) {
                addUnique(
                    RealLocationPhoto(
                        url = station.imageUrl,
                        title = station.name,
                        sourceLabel = "OpenStreetMap",
                    )
                )
            }

            // 2. Real Google Street View image when MAPS_API_KEY is configured via Secrets panel
            if (MapsKeyConfig.isConfigured()) {
                val lat = String.format(Locale.US, "%.6f", station.location.latitude)
                val lng = String.format(Locale.US, "%.6f", station.location.longitude)
                val key = URLEncoder.encode(MapsKeyConfig.apiKey(), "UTF-8")
                addUnique(
                    RealLocationPhoto(
                        url = "https://maps.googleapis.com/maps/api/streetview?size=1200x750&location=$lat,$lng&fov=85&pitch=0&source=outdoor&key=$key",
                        title = "${station.name} Street View",
                        sourceLabel = "Street View",
                    )
                )
            }

            // 3. Real geotagged photos around exact coordinates from Wikimedia Commons
            val geoPhotos = fetchWikimediaGeoPhotos(
                lat = station.location.latitude,
                lng = station.location.longitude,
                radiusMeters = 1800,
                fallbackLocality = station.locality,
            )
            geoPhotos.forEach(::addUnique)

            // 4. If fewer than 2 photos found nearby, search Wikimedia Commons for the exact locality
            if (collected.size < 2 && station.locality.isNotBlank()) {
                val query = buildString {
                    append(station.locality.trim())
                    if (!station.locality.contains("Pune", ignoreCase = true) &&
                        !station.locality.contains("PCMC", ignoreCase = true)
                    ) {
                        append(" Pune")
                    }
                }
                val areaPhotos = fetchWikimediaSearchPhotos(query, station.locality)
                areaPhotos.forEach(::addUnique)
            }

            val finalPhotos = collected.take(5)
            if (finalPhotos.isNotEmpty()) {
                photoCache[cacheKey] = finalPhotos
            }
            finalPhotos
        }
    }

    private fun fetchWikimediaGeoPhotos(
        lat: Double,
        lng: Double,
        radiusMeters: Int,
        fallbackLocality: String,
    ): List<RealLocationPhoto> {
        val url = "https://commons.wikimedia.org/w/api.php" +
            "?action=query&generator=geosearch" +
            "&ggscoord=${String.format(Locale.US, "%.5f|%.5f", lat, lng)}" +
            "&ggsradius=$radiusMeters&ggsnamespace=6&ggslimit=14" +
            "&prop=imageinfo&iiprop=url|mime|size&iiurlwidth=1200&format=json"
        return queryWikimedia(url, fallbackLocality.ifBlank { "Nearby" })
    }

    private fun fetchWikimediaSearchPhotos(
        searchTerm: String,
        localityLabel: String,
    ): List<RealLocationPhoto> {
        val encoded = URLEncoder.encode(searchTerm, "UTF-8")
        val url = "https://commons.wikimedia.org/w/api.php" +
            "?action=query&generator=search" +
            "&gsrsearch=$encoded&gsrnamespace=6&gsrlimit=12" +
            "&prop=imageinfo&iiprop=url|mime|size&iiurlwidth=1200&format=json"
        return queryWikimedia(url, localityLabel.ifBlank { "Area" })
    }

    private fun queryWikimedia(urlStr: String, areaLabel: String): List<RealLocationPhoto> {
        return try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7000
                readTimeout = 7000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            val body = try {
                if (conn.responseCode !in 200..299) return emptyList()
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }

            val root = JSONObject(body)
            val pages = root.optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
            val results = mutableListOf<RealLocationPhoto>()
            val keys = pages.keys()
            while (keys.hasNext()) {
                val page = pages.optJSONObject(keys.next()) ?: continue
                val rawTitle = page.optString("title").removePrefix("File:")
                val cleanTitle = rawTitle.substringBeforeLast(".").replace('_', ' ').trim()
                val lowerTitle = cleanTitle.lowercase(Locale.US)
                if (excludedTitleKeywords.any { it in lowerTitle }) continue

                val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val mime = info.optString("mime").lowercase(Locale.US)
                if (mime != "image/jpeg" && mime != "image/png" && mime != "image/webp") continue

                val width = info.optInt("width", 0)
                val height = info.optInt("height", 0)
                if (width < 500 || height < 320) continue
                // Skip very tall portrait shots or ultra-thin banners
                val ratio = width.toDouble() / height.coerceAtLeast(1)
                if (ratio < 0.85 || ratio > 2.6) continue

                val photoUrl = info.optString("thumburl")
                    .ifBlank { info.optString("url") }
                if (!photoUrl.startsWith("https://")) continue

                results.add(
                    RealLocationPhoto(
                        url = photoUrl,
                        title = cleanTitle.take(60),
                        sourceLabel = "Wikimedia · $areaLabel",
                    )
                )
            }
            results.take(4)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Wikimedia photo lookup failed: ${e.message}")
            emptyList()
        }
    }
}
