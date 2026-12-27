package com.example.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.ChargingStation
import com.example.domain.model.GeoPoint
import com.example.domain.model.RouteStyle
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.RouteEcoAmber
import com.example.ui.theme.RouteFastBlue
import com.example.ui.theme.RoutePrimaryEmerald
import com.example.viewmodel.RoutePlannerUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

private val PUNE_PCMC_DEFAULT_CENTER = GeoPoint(18.5679, 73.8000)
private const val MIN_MAP_ZOOM = 3.0
private const val MAX_MAP_ZOOM = 18.0
private const val TILE_FAILURE_COOLDOWN_MS = 12_000L

private fun lngToWorldX(lng: Double): Double = ((lng + 180.0) / 360.0).coerceIn(0.0, 1.0)

private fun latToWorldY(lat: Double): Double {
    val clamped = lat.coerceIn(-85.05112878, 85.05112878)
    val rad = Math.toRadians(clamped)
    return ((1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0).coerceIn(0.0, 1.0)
}

private fun worldYToLat(wy: Double): Double {
    val n = PI - 2.0 * PI * wy.coerceIn(0.0, 1.0)
    return Math.toDegrees(atan(sinh(n)))
}

private fun composeRouteColor(style: RouteStyle): Color = when (style) {
    RouteStyle.RECOMMENDED -> RoutePrimaryEmerald
    RouteStyle.FASTEST -> RouteFastBlue
    RouteStyle.ECONOMY -> RouteEcoAmber
}

/**
 * Thread-safe OkHttp + LruCache slippy map tile store with automatic multi-provider fallback:
 * CARTO Voyager <-> OpenStreetMap Mapnik -> Esri ArcGIS World Street Map.
 * Zero API key, zero AndroidView Surface glitches, zero WebView/JS dependency.
 */
private object TileBitmapStore {
    @Volatile
    private var httpClient: OkHttpClient? = null

    private val cartoHosts = arrayOf("a", "b", "c", "d")

    private val memoryCache = object : LruCache<String, ImageBitmap>(24 * 1024) { // 24 MB cap
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return ((value.width * value.height * 4) / 1024).coerceAtLeast(1)
        }
    }

    private val inFlight = ConcurrentHashMap<String, Boolean>()
    private val failedAtMs = ConcurrentHashMap<String, Long>()

    @Volatile
    var lastLoadedProvider: String = "CARTO"
        private set

    fun client(context: Context): OkHttpClient {
        val existing = httpClient
        if (existing != null) return existing
        return synchronized(this) {
            httpClient ?: run {
                val appCtx = context.applicationContext
                val cacheDir = File(appCtx.cacheDir, "nexvolt_map_tiles").apply { mkdirs() }
                val built = OkHttpClient.Builder()
                    .cache(Cache(cacheDir, 40L * 1024L * 1024L))
                    .connectTimeout(8, TimeUnit.SECONDS)
                    .readTimeout(8, TimeUnit.SECONDS)
                    .followRedirects(true)
                    .addInterceptor { chain ->
                        val req = chain.request().newBuilder()
                            .header("User-Agent", "NexVoltEvApp/1.0 (${appCtx.packageName})")
                            .header("Accept", "image/png,image/jpeg,image/*")
                            .build()
                        chain.proceed(req)
                    }
                    .build()
                httpClient = built
                built
            }
        }
    }

    private fun styleKey(useOsmStandard: Boolean): String = if (useOsmStandard) "osm" else "voyager"

    fun cacheKey(useOsmStandard: Boolean, z: Int, x: Int, y: Int): String =
        "${styleKey(useOsmStandard)}/$z/$x/$y"

    fun getCached(useOsmStandard: Boolean, z: Int, x: Int, y: Int): ImageBitmap? =
        memoryCache.get(cacheKey(useOsmStandard, z, x, y))

    fun clearFailures() {
        failedAtMs.clear()
    }

    fun shouldFetch(key: String): Boolean {
        if (memoryCache.get(key) != null) return false
        if (inFlight.containsKey(key)) return false
        val lastFail = failedAtMs[key]
        if (lastFail != null && (System.currentTimeMillis() - lastFail) < TILE_FAILURE_COOLDOWN_MS) {
            return false
        }
        return true
    }

    private fun candidateUrls(useOsmStandard: Boolean, z: Int, x: Int, y: Int): List<Pair<String, String>> {
        val cartoHost = cartoHosts[(x + y).and(3)]
        val carto = "CARTO" to "https://$cartoHost.basemaps.cartocdn.com/rastertiles/voyager/$z/$x/$y.png"
        val osm = "OSM" to "https://tile.openstreetmap.org/$z/$x/$y.png"
        val esri = "Esri" to "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$z/$y/$x"
        return if (useOsmStandard) {
            listOf(osm, esri, carto)
        } else {
            listOf(carto, esri, osm)
        }
    }

    suspend fun fetchTile(
        context: Context,
        useOsmStandard: Boolean,
        z: Int,
        x: Int,
        y: Int,
    ): Boolean {
        val key = cacheKey(useOsmStandard, z, x, y)
        if (!shouldFetch(key)) return false
        if (inFlight.putIfAbsent(key, true) != null) return false

        return try {
            val loaded = withContext(Dispatchers.IO) {
                val http = client(context)
                for ((provider, url) in candidateUrls(useOsmStandard, z, x, y)) {
                    try {
                        val req = Request.Builder().url(url).build()
                        http.newCall(req).execute().use { resp ->
                            if (resp.isSuccessful) {
                                val bytes = resp.body?.bytes()
                                if (bytes != null && bytes.size > 100) {
                                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                    if (bmp != null) {
                                        lastLoadedProvider = provider
                                        return@withContext bmp.asImageBitmap()
                                    }
                                }
                            }
                        }
                    } catch (_: Exception) {
                        // Try next fallback provider
                    }
                }
                null
            }
            if (loaded != null) {
                memoryCache.put(key, loaded)
                failedAtMs.remove(key)
                true
            } else {
                failedAtMs[key] = System.currentTimeMillis()
                false
            }
        } finally {
            inFlight.remove(key)
        }
    }
}

private data class MapPolylineOverlay(
    val id: String,
    val points: List<GeoPoint>,
    val color: Color,
    val isSelected: Boolean,
    val isDashed: Boolean = false,
)

private data class MapCameraFitResult(
    val centerWorldX: Double,
    val centerWorldY: Double,
    val zoom: Double,
)

private fun computeFittedCamera(
    points: List<GeoPoint>,
    viewportW: Double,
    viewportH: Double,
    displayTilePx: Double,
    padLeft: Double,
    padTop: Double,
    padRight: Double,
    padBottom: Double,
    singlePointZoom: Double,
): MapCameraFitResult {
    val valid = points.filter { it.latitude.isFinite() && it.longitude.isFinite() }
    val safePoints = if (valid.isEmpty()) listOf(PUNE_PCMC_DEFAULT_CENTER) else valid

    val usableW = max(80.0, viewportW - padLeft - padRight)
    val usableH = max(80.0, viewportH - padTop - padBottom)

    val minX = safePoints.minOf { lngToWorldX(it.longitude) }
    val maxX = safePoints.maxOf { lngToWorldX(it.longitude) }
    val minY = safePoints.minOf { latToWorldY(it.latitude) }
    val maxY = safePoints.maxOf { latToWorldY(it.latitude) }

    val spanX = maxX - minX
    val spanY = maxY - minY

    val zoom = if (safePoints.size == 1 || (spanX < 1e-6 && spanY < 1e-6)) {
        singlePointZoom.coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)
    } else {
        val marginFactor = 0.80
        val zx = if (spanX > 1e-8) log2((usableW * marginFactor) / (displayTilePx * spanX)) else MAX_MAP_ZOOM
        val zy = if (spanY > 1e-8) log2((usableH * marginFactor) / (displayTilePx * spanY)) else MAX_MAP_ZOOM
        minOf(zx, zy).coerceIn(MIN_MAP_ZOOM, 16.2)
    }

    val worldPx = displayTilePx * 2.0.pow(zoom)
    val midX = (minX + maxX) / 2.0
    val midY = (minY + maxY) / 2.0

    // Shift camera center so midPoint lands in the center of the visible area inside contentPadding
    val offsetX = (padRight - padLeft) / 2.0
    val offsetY = (padBottom - padTop) / 2.0
    val adjustedX = (midX + offsetX / worldPx).coerceIn(0.0, 1.0)
    val adjustedY = (midY + offsetY / worldPx).coerceIn(0.05, 0.95)

    return MapCameraFitResult(adjustedX, adjustedY, zoom)
}

@Composable
private fun PureComposeSlippyMap(
    useOsmStandard: Boolean,
    contentPadding: PaddingValues,
    polylines: List<MapPolylineOverlay>,
    origin: GeoPoint?,
    destination: GeoPoint?,
    stations: List<ChargingStation>,
    stopIndexMap: Map<String, Int>,
    stationPillMode: StationPillMode,
    fitPoints: List<GeoPoint>,
    fitKey: String,
    singlePointZoom: Double,
    onStationClick: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val scope = rememberCoroutineScope()

    val displayTilePx = remember(density.density) {
        (256.0 * density.density.coerceIn(1.0f, 3.0f) * 0.90)
    }

    // Synchronous initial camera on Pune & PCMC — NEVER starts at (0,0) zoom 0
    var centerWorldX by remember { mutableDoubleStateOf(lngToWorldX(PUNE_PCMC_DEFAULT_CENTER.longitude)) }
    var centerWorldY by remember { mutableDoubleStateOf(latToWorldY(PUNE_PCMC_DEFAULT_CENTER.latitude)) }
    var zoom by remember { mutableDoubleStateOf(11.8) }
    var lastAppliedFitKey by remember { mutableStateOf("") }

    var tileRevision by remember { mutableIntStateOf(0) }
    var loadedTileCount by remember { mutableIntStateOf(0) }
    var failedTileCount by remember { mutableIntStateOf(0) }
    var retryToken by remember { mutableIntStateOf(0) }

    val pulseTransition = rememberInfiniteTransition(label = "gps_pulse")
    val pulseProgress by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600),
            repeatMode = RepeatMode.Restart,
        ),
        label = "gps_pulse_radius",
    )

    BoxWithConstraints(
        modifier = modifier
            .background(Color(0xFFEEF4F0))
            .clip(RoundedCornerShape(0.dp)),
    ) {
        val wPx = with(density) { maxWidth.toPx() }.toDouble()
        val hPx = with(density) { maxHeight.toPx() }.toDouble()
        val padLeft = with(density) { contentPadding.calculateStartPadding(layoutDirection).toPx() }.toDouble()
        val padTop = with(density) { contentPadding.calculateTopPadding().toPx() }.toDouble()
        val padRight = with(density) { contentPadding.calculateEndPadding(layoutDirection).toPx() }.toDouble()
        val padBottom = with(density) { contentPadding.calculateBottomPadding().toPx() }.toDouble()

        // Fit camera cleanly whenever route/points/recenter changes
        LaunchedEffect(fitKey, wPx > 0.0, hPx > 0.0) {
            if (wPx <= 0.0 || hPx <= 0.0) return@LaunchedEffect
            if (lastAppliedFitKey == fitKey) return@LaunchedEffect
            lastAppliedFitKey = fitKey
            val fitted = computeFittedCamera(
                points = fitPoints,
                viewportW = wPx,
                viewportH = hPx,
                displayTilePx = displayTilePx,
                padLeft = padLeft,
                padTop = padTop,
                padRight = padRight,
                padBottom = padBottom,
                singlePointZoom = singlePointZoom,
            )
            centerWorldX = fitted.centerWorldX
            centerWorldY = fitted.centerWorldY
            zoom = fitted.zoom
        }

        val worldPx = displayTilePx * 2.0.pow(zoom)
        val tileZ = floor(zoom).toInt().coerceIn(3, 18)
        val numTiles = 1 shl tileZ
        val tileScreenSize = worldPx / numTiles

        // Visible tile bounds
        val minWorldX = centerWorldX - (wPx / 2.0) / worldPx
        val maxWorldX = centerWorldX + (wPx / 2.0) / worldPx
        val minWorldY = centerWorldY - (hPx / 2.0) / worldPx
        val maxWorldY = centerWorldY + (hPx / 2.0) / worldPx

        val minTx = floor(minWorldX * numTiles).toInt().coerceIn(0, numTiles - 1)
        val maxTx = floor(maxWorldX * numTiles).toInt().coerceIn(0, numTiles - 1)
        val minTy = floor(minWorldY * numTiles).toInt().coerceIn(0, numTiles - 1)
        val maxTy = floor(maxWorldY * numTiles).toInt().coerceIn(0, numTiles - 1)

        // Trigger async OkHttp fetching for visible tiles (deduplicated + fallback providers)
        LaunchedEffect(useOsmStandard, tileZ, minTx, maxTx, minTy, maxTy, retryToken) {
            val coords = buildList {
                for (ty in minTy..maxTy) {
                    for (tx in minTx..maxTx) {
                        add(tx to ty)
                    }
                }
            }.sortedBy { (tx, ty) ->
                val dx = (tx + 0.5) - centerWorldX * numTiles
                val dy = (ty + 0.5) - centerWorldY * numTiles
                dx * dx + dy * dy
            }

            coords.forEach { (tx, ty) ->
                if (TileBitmapStore.getCached(useOsmStandard, tileZ, tx, ty) != null) {
                    if (loadedTileCount == 0) loadedTileCount++
                    return@forEach
                }
                scope.launch {
                    val ok = TileBitmapStore.fetchTile(context, useOsmStandard, tileZ, tx, ty)
                    if (ok) {
                        loadedTileCount++
                        tileRevision++
                    } else {
                        val cachedNow = TileBitmapStore.getCached(useOsmStandard, tileZ, tx, ty)
                        if (cachedNow == null) {
                            failedTileCount++
                        }
                    }
                }
            }
        }

        fun project(pt: GeoPoint): Offset {
            val px = (lngToWorldX(pt.longitude) - centerWorldX) * worldPx + wPx / 2.0
            val py = (latToWorldY(pt.latitude) - centerWorldY) * worldPx + hPx / 2.0
            return Offset(px.toFloat(), py.toFloat())
        }

        // Main map canvas: tiles + parent-tile fallback + polylines + GPS dot + dest pin
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(displayTilePx, wPx, hPx) {
                    detectTransformGestures { centroid, pan, gestureZoom, _ ->
                        val oldWorldPx = displayTilePx * 2.0.pow(zoom)
                        val newZoom = (zoom + if (gestureZoom != 1f) log2(gestureZoom.toDouble()) else 0.0)
                            .coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)
                        val newWorldPx = displayTilePx * 2.0.pow(newZoom)

                        // Anchor zoom around finger centroid
                        val anchorWorldX = centerWorldX + (centroid.x - wPx / 2.0) / oldWorldPx
                        val anchorWorldY = centerWorldY + (centroid.y - hPx / 2.0) / oldWorldPx

                        val nextX = anchorWorldX - (centroid.x - wPx / 2.0) / newWorldPx - pan.x / newWorldPx
                        val nextY = anchorWorldY - (centroid.y - hPx / 2.0) / newWorldPx - pan.y / newWorldPx

                        zoom = newZoom
                        centerWorldX = nextX.coerceIn(0.0, 1.0)
                        centerWorldY = nextY.coerceIn(0.04, 0.96)
                    }
                }
                .pointerInput(displayTilePx, wPx, hPx) {
                    detectTapGestures(
                        onDoubleTap = { tapOffset ->
                            val oldWorldPx = displayTilePx * 2.0.pow(zoom)
                            val newZoom = (zoom + 1.0).coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)
                            val newWorldPx = displayTilePx * 2.0.pow(newZoom)
                            val tapWX = centerWorldX + (tapOffset.x - wPx / 2.0) / oldWorldPx
                            val tapWY = centerWorldY + (tapOffset.y - hPx / 2.0) / oldWorldPx
                            zoom = newZoom
                            centerWorldX = (tapWX - (tapOffset.x - wPx / 2.0) / newWorldPx).coerceIn(0.0, 1.0)
                            centerWorldY = (tapWY - (tapOffset.y - hPx / 2.0) / newWorldPx).coerceIn(0.04, 0.96)
                        }
                    )
                },
        ) {
            // Read tileRevision so Compose invalidates the canvas as each tile finishes loading
            @Suppress("UNUSED_EXPRESSION")
            tileRevision

            val subtleGridColor = Color(0xFFDDE8E1)

            // Draw map tiles
            for (ty in minTy..maxTy) {
                for (tx in minTx..maxTx) {
                    val leftF = ((tx * tileScreenSize) - centerWorldX * worldPx + wPx / 2.0).toFloat()
                    val topF = ((ty * tileScreenSize) - centerWorldY * worldPx + hPx / 2.0).toFloat()
                    val dstSize = ceil(tileScreenSize).toInt() + 1
                    val dstOffset = IntOffset(floor(leftF).toInt(), floor(topF).toInt())

                    val tileBmp = TileBitmapStore.getCached(useOsmStandard, tileZ, tx, ty)
                    if (tileBmp != null) {
                        drawImage(
                            image = tileBmp,
                            dstOffset = dstOffset,
                            dstSize = IntSize(dstSize, dstSize),
                        )
                    } else {
                        // Draw subtle tile border while loading
                        drawRect(
                            color = Color(0xFFF0F5F2),
                            topLeft = Offset(dstOffset.x.toFloat(), dstOffset.y.toFloat()),
                            size = androidx.compose.ui.geometry.Size(dstSize.toFloat(), dstSize.toFloat()),
                        )
                        drawRect(
                            color = subtleGridColor,
                            topLeft = Offset(dstOffset.x.toFloat(), dstOffset.y.toFloat()),
                            size = androidx.compose.ui.geometry.Size(dstSize.toFloat(), dstSize.toFloat()),
                            style = Stroke(width = 1f),
                        )

                        // Check up to 2 parent zoom levels so zooming never flashes blank
                        for (delta in 1..2) {
                            val pz = tileZ - delta
                            if (pz < 3) break
                            val shift = 1 shl delta
                            val ptx = tx / shift
                            val pty = ty / shift
                            val parentBmp = TileBitmapStore.getCached(useOsmStandard, pz, ptx, pty)
                            if (parentBmp != null) {
                                val srcW = parentBmp.width / shift
                                val srcH = parentBmp.height / shift
                                val subX = (tx % shift) * srcW
                                val subY = (ty % shift) * srcH
                                drawImage(
                                    image = parentBmp,
                                    srcOffset = IntOffset(subX, subY),
                                    srcSize = IntSize(srcW, srcH),
                                    dstOffset = dstOffset,
                                    dstSize = IntSize(dstSize, dstSize),
                                )
                                break
                            }
                        }
                    }
                }
            }

            // Route polylines (unselected first, selected on top with crisp white casing)
            polylines.sortedBy { if (it.isSelected) 1 else 0 }.forEach { overlay ->
                val validPts = overlay.points.filter { it.latitude.isFinite() && it.longitude.isFinite() }
                if (validPts.size >= 2) {
                    val path = Path().apply {
                        val first = project(validPts.first())
                        moveTo(first.x, first.y)
                        for (i in 1 until validPts.size) {
                            val p = project(validPts[i])
                            lineTo(p.x, p.y)
                        }
                    }
                    val dashEffect = if (overlay.isDashed) {
                        PathEffect.dashPathEffect(floatArrayOf(22f, 14f), 0f)
                    } else null

                    if (overlay.isSelected) {
                        drawPath(
                            path = path,
                            color = Color.White.copy(alpha = 0.94f),
                            style = Stroke(
                                width = 9.5.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                                pathEffect = dashEffect,
                            ),
                        )
                    }
                    drawPath(
                        path = path,
                        color = if (overlay.isSelected) overlay.color else overlay.color.copy(alpha = 0.45f),
                        style = Stroke(
                            width = (if (overlay.isSelected) 5.5f else 3.8f).dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                            pathEffect = dashEffect,
                        ),
                    )
                }
            }

            // Real live GPS dot with subtle emerald pulse (ONLY drawn when real originPoint != null)
            if (origin != null && origin.latitude.isFinite() && origin.longitude.isFinite()) {
                val oPt = project(origin)
                val pulseRadius = (10f + 16f * pulseProgress).dp.toPx()
                drawCircle(
                    color = RoutePrimaryEmerald.copy(alpha = 0.30f * (1f - pulseProgress)),
                    radius = pulseRadius,
                    center = oPt,
                )
                drawCircle(color = Color.White, radius = 9.5.dp.toPx(), center = oPt)
                drawCircle(color = RoutePrimaryEmerald, radius = 6.5.dp.toPx(), center = oPt)
            }

            // Destination dot
            if (destination != null && destination.latitude.isFinite() && destination.longitude.isFinite()) {
                val dPt = project(destination)
                drawCircle(color = Color.Black.copy(alpha = 0.22f), radius = 10.dp.toPx(), center = Offset(dPt.x, dPt.y + 2.dp.toPx()))
                drawCircle(color = Color.White, radius = 9.5.dp.toPx(), center = dPt)
                drawCircle(color = AlertCoral, radius = 6.5.dp.toPx(), center = dPt)
            }
        }

        // Interactive Charging Station Pill Markers & Stop Badges (minimum 48.dp touch target)
        val halfTouchPx = with(density) { 24.dp.toPx() }
        val visibleStations = remember(stations, centerWorldX, centerWorldY, zoom, wPx, hPx) {
            stations.filter { stn ->
                stn.location.latitude.isFinite() && stn.location.longitude.isFinite()
            }.filter { stn ->
                val p = project(stn.location)
                p.x >= -60f && p.x <= wPx + 60f && p.y >= -60f && p.y <= hPx + 60f
            }.take(24)
        }

        visibleStations.forEach { stn ->
            val p = project(stn.location)
            val stopNum = stopIndexMap[stn.id]
            val offsetX = (p.x - halfTouchPx).roundToInt()
            val offsetY = (p.y - halfTouchPx).roundToInt()

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset { IntOffset(offsetX, offsetY) }
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .then(
                        if (onStationClick != null) {
                            Modifier.clickable { onStationClick(stn.id) }
                        } else {
                            Modifier
                        }
                    ),
            ) {
                when {
                    stopNum != null -> {
                        Surface(
                            color = ForestDeep,
                            shape = CircleShape,
                            border = BorderStroke(2.dp, Color.White),
                            shadowElevation = 5.dp,
                            modifier = Modifier.size(30.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "$stopNum",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ElectricGreen,
                                )
                            }
                        }
                    }

                    stationPillMode == StationPillMode.PRICE_DARK -> {
                        Surface(
                            color = ForestDeep,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.8.dp, Color.White),
                            shadowElevation = 5.dp,
                        ) {
                            Text(
                                text = "₹${stn.minPricePerKwh.roundToInt()}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = ElectricGreen,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }

                    else -> {
                        Surface(
                            color = RoutePrimaryEmerald,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.6.dp, Color.White),
                            shadowElevation = 4.dp,
                        ) {
                            Text(
                                text = "${stn.maxPowerKw.roundToInt()} kW",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }

        // Honest non-blocking pill if ALL tile servers fail (e.g., emulator offline)
        if (loadedTileCount == 0 && failedTileCount >= 3) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shape = RoundedCornerShape(50),
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                onClick = {
                    TileBitmapStore.clearFailures()
                    failedTileCount = 0
                    retryToken++
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = contentPadding.calculateTopPadding() + 8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.WifiOff, null, tint = AlertCoral, modifier = Modifier.size(16.dp))
                    Text(
                        text = "Map tiles offline · Retry",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(Icons.Rounded.Refresh, "Retry loading map tiles", tint = RoutePrimaryEmerald, modifier = Modifier.size(16.dp))
                }
            }
        }

        // Subtle tile attribution tucked just above bottom sheet
        Text(
            text = "© OSM · ${TileBitmapStore.lastLoadedProvider}",
            fontSize = 9.sp,
            color = ForestDeep.copy(alpha = 0.65f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, bottom = contentPadding.calculateBottomPadding() + 6.dp)
                .background(Color.White.copy(alpha = 0.72f), RoundedCornerShape(4.dp))
                .padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}

private enum class StationPillMode {
    POWER_GREEN,
    PRICE_DARK,
}

/**
 * Reliable pure-Compose OpenStreetMap/CARTO interactive route planner map.
 * Works immediately without API keys, WebView, or AndroidView Surface glitches.
 */
@Composable
fun NativeOsmRoutePlannerMap(
    state: RoutePlannerUiState,
    stations: List<ChargingStation>,
    useOsmStandard: Boolean,
    recenterSignal: Int,
    onSelectRoute: (String) -> Unit,
    onStationClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(top = 146.dp, bottom = 258.dp),
) {
    @Suppress("UNUSED_PARAMETER")
    val ignoredSelectRoute = onSelectRoute

    val selectedId = state.selectedPlan?.routeId.orEmpty()
    val polylines = remember(state.plans, selectedId) {
        state.plans.map { plan ->
            MapPolylineOverlay(
                id = plan.routeId,
                points = plan.points,
                color = composeRouteColor(plan.style),
                isSelected = plan.routeId == selectedId,
                isDashed = false,
            )
        }
    }

    val stopIndexMap = remember(state.selectedPlan) {
        state.selectedPlan?.stops
            ?.mapIndexed { idx, s -> s.station.id to (idx + 1) }
            ?.toMap()
            .orEmpty()
    }

    val fitPoints = remember(state.selectedPlan, state.originPoint, state.destinationPoint, stations) {
        val routePts = state.selectedPlan?.points.orEmpty()
        when {
            routePts.size >= 2 -> routePts
            state.originPoint != null && state.destinationPoint != null -> listOf(state.originPoint, state.destinationPoint)
            state.originPoint != null -> listOf(state.originPoint) + stations.take(6).map { it.location }
            state.destinationPoint != null -> listOf(state.destinationPoint)
            stations.isNotEmpty() -> stations.take(8).map { it.location }
            else -> listOf(PUNE_PCMC_DEFAULT_CENTER)
        }
    }

    val singlePointZoom = if (state.originPoint != null || state.destinationPoint != null || stations.isNotEmpty()) {
        13.8
    } else {
        11.8
    }

    val fitKey = "${state.originPoint}|${state.destinationPoint}|$selectedId|${stations.isNotEmpty()}|$recenterSignal"

    PureComposeSlippyMap(
        useOsmStandard = useOsmStandard,
        contentPadding = contentPadding,
        polylines = polylines,
        origin = state.originPoint,
        destination = state.destinationPoint,
        stations = stations,
        stopIndexMap = stopIndexMap,
        stationPillMode = StationPillMode.POWER_GREEN,
        fitPoints = fitPoints,
        fitKey = fitKey,
        singlePointZoom = singlePointZoom,
        onStationClick = onStationClick,
        modifier = modifier,
    )
}

/**
 * Reliable pure-Compose OpenStreetMap/CARTO directions map with road route polyline.
 */
@Composable
fun NativeOsmDirectionsMap(
    origin: GeoPoint?,
    originLabel: String,
    station: ChargingStation,
    polylinePoints: List<GeoPoint>,
    isDashed: Boolean,
    useOsmStandard: Boolean,
    recenterSignal: Int,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(top = 84.dp, bottom = 210.dp),
) {
    @Suppress("UNUSED_PARAMETER")
    val ignoredOriginLabel = originLabel

    val polylines = remember(polylinePoints, isDashed) {
        if (polylinePoints.size >= 2) {
            listOf(
                MapPolylineOverlay(
                    id = "directions_route",
                    points = polylinePoints,
                    color = RoutePrimaryEmerald,
                    isSelected = true,
                    isDashed = isDashed,
                )
            )
        } else {
            emptyList()
        }
    }

    val fitPoints = remember(polylinePoints, origin, station.location) {
        when {
            polylinePoints.size >= 2 -> polylinePoints
            origin != null -> listOf(origin, station.location)
            else -> listOf(station.location)
        }
    }

    val fitKey = "${origin}|${station.id}|${polylinePoints.size}|$recenterSignal"

    PureComposeSlippyMap(
        useOsmStandard = useOsmStandard,
        contentPadding = contentPadding,
        polylines = polylines,
        origin = origin,
        destination = null,
        stations = listOf(station),
        stopIndexMap = emptyMap(),
        stationPillMode = StationPillMode.PRICE_DARK,
        fitPoints = fitPoints,
        fitKey = fitKey,
        singlePointZoom = 14.8,
        onStationClick = null,
        modifier = modifier,
    )
}
