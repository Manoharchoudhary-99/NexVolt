package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Log
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.engine.EvRouteEngine
import com.example.domain.model.ChargingStation
import com.example.domain.model.ConnectorType
import com.example.domain.model.GeoPoint
import com.example.domain.model.PlugStatus
import com.example.domain.model.RouteStyle
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.RoutePrimaryEmerald
import com.example.viewmodel.RoutePlannerUiState
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

private const val TAG = "MapLibreMapView"
private val PUNE_PCMC_LAT_LNG = LatLng(18.5679, 73.8000)

// Free, high-resolution vector map styles (OpenFreeMap, zero API key required)
private const val STYLE_LIBERTY_URL = "https://tiles.openfreemap.org/styles/liberty"
private const val STYLE_BRIGHT_URL = "https://tiles.openfreemap.org/styles/bright"

// Automatic raster fallback style JSON (CARTO Voyager tiles) if vector style is unreachable
private const val FALLBACK_CARTO_RASTER_STYLE_JSON = """
{
  "version": 8,
  "sources": {
    "carto-voyager": {
      "type": "raster",
      "tiles": [
        "https://a.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}.png",
        "https://b.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}.png",
        "https://c.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}.png"
      ],
      "tileSize": 256,
      "attribution": "© OpenStreetMap contributors © CARTO"
    }
  },
  "layers": [
    {
      "id": "carto-voyager-layer",
      "type": "raster",
      "source": "carto-voyager",
      "minzoom": 0,
      "maxzoom": 19
    }
  ]
}
"""

private const val SRC_ROUTE_CASING = "nexvolt-route-casing-src"
private const val SRC_ROUTES = "nexvolt-routes-src"
private const val SRC_STATIONS = "nexvolt-stations-src"
private const val SRC_ORIGIN = "nexvolt-origin-src"
private const val SRC_DEST = "nexvolt-dest-src"

private const val LYR_ROUTE_CASING = "nexvolt-route-casing-lyr"
private const val LYR_ROUTES = "nexvolt-routes-lyr"
private const val LYR_ROUTES_DASHED = "nexvolt-routes-dashed-lyr"
private const val LYR_STATIONS = "nexvolt-stations-lyr"
private const val LYR_ORIGIN_HALO = "nexvolt-origin-halo-lyr"
private const val LYR_ORIGIN_DOT = "nexvolt-origin-dot-lyr"
private const val LYR_DEST_DOT = "nexvolt-dest-dot-lyr"

private val mapLibreInitialized = AtomicBoolean(false)

private fun ensureMapLibreInitialized(context: Context) {
    if (mapLibreInitialized.compareAndSet(false, true)) {
        MapLibre.getInstance(context.applicationContext)
    }
}

/**
 * Idempotent lifecycle guard for MapLibre MapView inside Compose AndroidView.
 * Prevents duplicate onStart/onResume calls and ensures camera transitions and
 * listeners are cleaned up before TextureView/GL buffers are released.
 */
private class MapViewLifecycleHolder {
    var mapView: MapView? = null
    var map: MapLibreMap? = null
    var failListener: MapView.OnDidFailLoadingMapListener? = null
    var clickListener: MapLibreMap.OnMapClickListener? = null
    var created = false
    var started = false
    var resumed = false
    var destroyed = false

    fun onCreate(mv: MapView) {
        if (destroyed || created) return
        mapView = mv
        created = true
        mv.onCreate(null)
    }

    fun onStart() {
        val mv = mapView ?: return
        if (destroyed || !created || started) return
        started = true
        mv.onStart()
    }

    fun onResume() {
        val mv = mapView ?: return
        if (destroyed) return
        if (!started) onStart()
        if (resumed) return
        resumed = true
        mv.onResume()
    }

    fun onPause() {
        val mv = mapView ?: return
        if (destroyed || !resumed) return
        resumed = false
        try {
            map?.cancelTransitions()
        } catch (_: Exception) {
        }
        try {
            mv.onPause()
        } catch (e: Exception) {
            Log.w(TAG, "MapView onPause warning: ${e.message}")
        }
    }

    fun onStop() {
        val mv = mapView ?: return
        if (destroyed) return
        if (resumed) onPause()
        if (!started) return
        started = false
        try {
            mv.onStop()
        } catch (e: Exception) {
            Log.w(TAG, "MapView onStop warning: ${e.message}")
        }
    }

    fun syncTo(state: Lifecycle.State) {
        if (destroyed) return
        when {
            state.isAtLeast(Lifecycle.State.RESUMED) -> onResume()
            state.isAtLeast(Lifecycle.State.STARTED) -> {
                if (resumed) onPause() else onStart()
            }
            else -> {
                if (resumed) onPause()
                if (started) onStop()
            }
        }
    }

    fun onDestroy() {
        if (destroyed) return
        val mv = mapView
        val m = map
        try {
            m?.cancelTransitions()
        } catch (_: Exception) {
        }
        failListener?.let { fl ->
            try { mv?.removeOnDidFailLoadingMapListener(fl) } catch (_: Exception) {}
        }
        failListener = null
        clickListener?.let { cl ->
            try { m?.removeOnMapClickListener(cl) } catch (_: Exception) {}
        }
        clickListener = null
        if (resumed) onPause()
        if (started) onStop()
        destroyed = true
        mv?.visibility = View.GONE
        if (mv != null && created) {
            try {
                mv.onDestroy()
            } catch (e: Exception) {
                Log.w(TAG, "MapView onDestroy warning: ${e.message}")
            }
        }
        map = null
        mapView = null
    }
}

private fun routeHex(style: RouteStyle): String = when (style) {
    RouteStyle.RECOMMENDED -> "#0E9F57"
    RouteStyle.FASTEST -> "#1F6FEB"
    RouteStyle.ECONOMY -> "#D98A00"
}

private enum class MapLibreStationMode {
    POWER_GREEN,
    PRICE_DARK,
}

private data class MapLibrePolylineData(
    val id: String,
    val points: List<GeoPoint>,
    val colorHex: String,
    val isSelected: Boolean,
    val isDashed: Boolean = false,
)

private fun createPillBitmap(
    text: String,
    bgColor: Int,
    textColor: Int,
    density: Float,
    borderColor: Int = AndroidColor.WHITE,
    textSizeSp: Float = 10.5f,
): Bitmap {
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor
        textSize = textSizeSp * density
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val textW = textPaint.measureText(text)
    val padH = 8.0f * density
    val height = (23f * density).roundToInt().coerceAtLeast(24)
    val width = (textW + padH * 2f).roundToInt().coerceAtLeast((36f * density).roundToInt())
    val stroke = 1.7f * density

    val bmp = Bitmap.createBitmap(width + 8, height + 10, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val rect = RectF(4f, 3f, width + 4f, height + 3f)
    val radius = height / 2f

    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(68, 0, 0, 0)
    }
    canvas.drawRoundRect(RectF(rect.left, rect.top + 2f, rect.right, rect.bottom + 2f), radius, radius, shadowPaint)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
    canvas.drawRoundRect(rect, radius, radius, bgPaint)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = borderColor
        style = Paint.Style.STROKE
        strokeWidth = stroke
    }
    canvas.drawRoundRect(rect, radius, radius, borderPaint)

    val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(text, rect.centerX(), baseline, textPaint)
    return bmp
}

private fun plugStatusColorInt(status: PlugStatus): Int = when (status) {
    PlugStatus.AVAILABLE -> AndroidColor.parseColor("#1FE074")
    PlugStatus.LIMITED -> AndroidColor.parseColor("#FBBF24")
    PlugStatus.BUSY -> AndroidColor.parseColor("#F87171")
    PlugStatus.NONE -> AndroidColor.parseColor("#94A3B8")
}

private data class PlugChipInfo(
    val shortLabel: String,
    val text: String,
    val color: Int,
)

private fun createHubStatusMarkerBitmap(
    title: String,
    titleStatusColor: Int,
    plugs: List<PlugChipInfo>,
    bgColor: Int,
    borderColor: Int,
    isSelected: Boolean,
    density: Float,
): Bitmap {
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isSelected) AndroidColor.parseColor("#1FE074") else AndroidColor.WHITE
        textSize = 9.2f * density
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val plugPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 8.0f * density
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    val dotRadius = 2.9f * density
    val titleDotRadius = 3.2f * density
    val padX = 7.5f * density
    val padTop = 5.0f * density
    val padBottom = 5.5f * density
    val rowGap = 3.5f * density
    val chipGap = 6.0f * density

    val titleRowW = titleDotRadius * 2f + 4.5f * density + titlePaint.measureText(title)
    var plugRowW = 0f
    plugs.forEachIndexed { idx, chip ->
        plugRowW += dotRadius * 2f + 2.5f * density + plugPaint.measureText(chip.text)
        if (idx < plugs.lastIndex) plugRowW += chipGap
    }

    val contentW = maxOf(titleRowW, plugRowW)
    val cardW = (contentW + padX * 2f).roundToInt()
    val titleH = (titlePaint.descent() - titlePaint.ascent())
    val plugH = if (plugs.isNotEmpty()) (plugPaint.descent() - plugPaint.ascent()) else 0f
    val cardH = (padTop + titleH + (if (plugs.isNotEmpty()) rowGap + plugH else 0f) + padBottom).roundToInt()

    val margin = (4f * density).roundToInt()
    val bmp = Bitmap.createBitmap(cardW + margin * 2, cardH + margin * 2, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val rect = RectF(margin.toFloat(), margin.toFloat() - 1f, (margin + cardW).toFloat(), (margin + cardH).toFloat() - 1f)
    val corner = 9f * density

    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(if (isSelected) 110 else 72, 0, 0, 0)
    }
    canvas.drawRoundRect(RectF(rect.left, rect.top + 2f * density, rect.right, rect.bottom + 2f * density), corner, corner, shadowPaint)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
    canvas.drawRoundRect(rect, corner, corner, bgPaint)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = borderColor
        style = Paint.Style.STROKE
        strokeWidth = (if (isSelected) 2.2f else 1.4f) * density
    }
    canvas.drawRoundRect(rect, corner, corner, borderPaint)

    // Row 1: status dot + locality/kW
    val titleCenterY = rect.top + padTop + titleH / 2f
    val statusDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = titleStatusColor }
    val titleStartX = rect.left + padX
    canvas.drawCircle(titleStartX + titleDotRadius, titleCenterY, titleDotRadius, statusDotPaint)
    val titleBaseline = titleCenterY - (titlePaint.descent() + titlePaint.ascent()) / 2f
    canvas.drawText(title, titleStartX + titleDotRadius * 2f + 4.5f * density, titleBaseline, titlePaint)

    // Row 2: CCS2, Type 2, CHAdeMO color-coded availability pills
    if (plugs.isNotEmpty()) {
        val plugCenterY = rect.top + padTop + titleH + rowGap + plugH / 2f
        val plugBaseline = plugCenterY - (plugPaint.descent() + plugPaint.ascent()) / 2f
        var cursorX = rect.left + padX
        plugs.forEach { chip ->
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = chip.color }
            canvas.drawCircle(cursorX + dotRadius, plugCenterY, dotRadius, dotPaint)
            cursorX += dotRadius * 2f + 2.5f * density
            plugPaint.color = chip.color
            canvas.drawText(chip.text, cursorX, plugBaseline, plugPaint)
            cursorX += plugPaint.measureText(chip.text) + chipGap
        }
    }

    return bmp
}

private fun createStopBadgeBitmap(stopNum: Int, density: Float): Bitmap {
    val size = (30f * density).roundToInt().coerceAtLeast(26)
    val bmp = Bitmap.createBitmap(size + 4, size + 6, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = (size + 4) / 2f
    val cy = size / 2f + 1f

    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(70, 0, 0, 0)
    }
    canvas.drawCircle(cx, cy + 1.5f * density, size * 0.46f, shadowPaint)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE }
    canvas.drawCircle(cx, cy, size * 0.46f, borderPaint)

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.parseColor("#0B2218") }
    canvas.drawCircle(cx, cy, size * 0.38f, fillPaint)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.parseColor("#1FE074")
        textSize = 12f * density
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(stopNum.toString(), cx, baseline, textPaint)
    return bmp
}

private fun ensureOverlayLayers(style: Style) {
    if (style.getSource(SRC_ROUTE_CASING) == null) {
        style.addSource(GeoJsonSource(SRC_ROUTE_CASING))
    }
    if (style.getSource(SRC_ROUTES) == null) {
        style.addSource(GeoJsonSource(SRC_ROUTES))
    }
    if (style.getSource(SRC_STATIONS) == null) {
        style.addSource(GeoJsonSource(SRC_STATIONS))
    }
    if (style.getSource(SRC_ORIGIN) == null) {
        style.addSource(GeoJsonSource(SRC_ORIGIN))
    }
    if (style.getSource(SRC_DEST) == null) {
        style.addSource(GeoJsonSource(SRC_DEST))
    }

    if (style.getLayer(LYR_ROUTE_CASING) == null) {
        style.addLayer(
            LineLayer(LYR_ROUTE_CASING, SRC_ROUTE_CASING).withProperties(
                lineColor("#FFFFFF"),
                lineWidth(9.0f),
                lineOpacity(0.94f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND),
            )
        )
    }
    if (style.getLayer(LYR_ROUTES) == null) {
        style.addLayer(
            LineLayer(LYR_ROUTES, SRC_ROUTES)
                .withFilter(Expression.eq(Expression.get("dashed"), Expression.literal(false)))
                .withProperties(
                    lineColor(Expression.get("color")),
                    lineWidth(Expression.get("width")),
                    lineOpacity(Expression.get("opacity")),
                    lineCap(Property.LINE_CAP_ROUND),
                    lineJoin(Property.LINE_JOIN_ROUND),
                )
        )
    }
    if (style.getLayer(LYR_ROUTES_DASHED) == null) {
        style.addLayer(
            LineLayer(LYR_ROUTES_DASHED, SRC_ROUTES)
                .withFilter(Expression.eq(Expression.get("dashed"), Expression.literal(true)))
                .withProperties(
                    lineColor(Expression.get("color")),
                    lineWidth(Expression.get("width")),
                    lineOpacity(Expression.get("opacity")),
                    lineCap(Property.LINE_CAP_ROUND),
                    lineJoin(Property.LINE_JOIN_ROUND),
                    lineDasharray(arrayOf(2.2f, 1.4f)),
                )
        )
    }
    if (style.getLayer(LYR_STATIONS) == null) {
        style.addLayer(
            SymbolLayer(LYR_STATIONS, SRC_STATIONS).withProperties(
                iconImage(Expression.get("icon")),
                iconAllowOverlap(true),
                iconIgnorePlacement(true),
                iconAnchor(Property.ICON_ANCHOR_CENTER),
            )
        )
    }
    if (style.getLayer(LYR_ORIGIN_HALO) == null) {
        style.addLayer(
            CircleLayer(LYR_ORIGIN_HALO, SRC_ORIGIN).withProperties(
                circleRadius(16f),
                circleColor("#0E9F57"),
                circleOpacity(0.22f),
            )
        )
    }
    if (style.getLayer(LYR_ORIGIN_DOT) == null) {
        style.addLayer(
            CircleLayer(LYR_ORIGIN_DOT, SRC_ORIGIN).withProperties(
                circleRadius(6.5f),
                circleColor("#0E9F57"),
                circleStrokeColor("#FFFFFF"),
                circleStrokeWidth(2.6f),
            )
        )
    }
    if (style.getLayer(LYR_DEST_DOT) == null) {
        style.addLayer(
            CircleLayer(LYR_DEST_DOT, SRC_DEST).withProperties(
                circleRadius(6.5f),
                circleColor("#E04F3E"),
                circleStrokeColor("#FFFFFF"),
                circleStrokeWidth(2.6f),
            )
        )
    }
}

private fun shortHubLabel(station: ChargingStation): String {
    val loc = station.locality.trim()
    val shortLoc = when {
        loc.equals("Pimple Saudagar", ignoreCase = true) -> "P. Saudagar"
        loc.equals("Shivajinagar", ignoreCase = true) -> "Shivajinagar"
        loc.equals("NH-48 Corridor", ignoreCase = true) -> "Shirwal"
        loc.length > 12 -> loc.take(11).trimEnd() + "…"
        loc.isNotBlank() -> loc
        else -> station.name.substringBefore(" ").take(10)
    }
    return "$shortLoc · ${station.maxPowerKw.roundToInt()}kW"
}

private fun buildPlugChips(station: ChargingStation): List<PlugChipInfo> {
    val trackedTypes = listOf(ConnectorType.CCS2, ConnectorType.TYPE2, ConnectorType.CHADEMO)
    return trackedTypes.mapNotNull { type ->
        val (avail, total) = station.availabilityOf(type)
        if (total <= 0) {
            null
        } else {
            val status = station.plugStatusFor(type)
            val color = plugStatusColorInt(status)
            PlugChipInfo(
                shortLabel = type.shortLabel,
                text = "${type.shortLabel} $avail/$total",
                color = color,
            )
        }
    }
}

private fun syncOverlays(
    style: Style,
    density: Float,
    polylines: List<MapLibrePolylineData>,
    origin: GeoPoint?,
    destination: GeoPoint?,
    stations: List<ChargingStation>,
    stopIndexMap: Map<String, Int>,
    selectedStationId: String?,
    plugFilter: ConnectorType?,
    iconSignatures: MutableMap<String, String>,
    stationMode: MapLibreStationMode,
) {
    ensureOverlayLayers(style)

    // 1. Routes (unselected first, selected on top)
    val casingFeatures = mutableListOf<Feature>()
    val routeFeatures = mutableListOf<Feature>()

    polylines.sortedBy { if (it.isSelected) 1 else 0 }.forEach { line ->
        val coords = line.points
            .filter { it.latitude.isFinite() && it.longitude.isFinite() }
            .map { Point.fromLngLat(it.longitude, it.latitude) }
        if (coords.size >= 2) {
            val geom = LineString.fromLngLats(coords)
            if (line.isSelected && !line.isDashed) {
                casingFeatures.add(Feature.fromGeometry(geom))
            }
            val feat = Feature.fromGeometry(geom).apply {
                addStringProperty("routeId", line.id)
                addStringProperty("color", line.colorHex)
                addNumberProperty("width", if (line.isSelected) 5.2 else 3.6)
                addNumberProperty("opacity", if (line.isSelected) 1.0 else 0.45)
                addBooleanProperty("dashed", line.isDashed)
            }
            routeFeatures.add(feat)
        }
    }

    style.getSourceAs<GeoJsonSource>(SRC_ROUTE_CASING)
        ?.setGeoJson(FeatureCollection.fromFeatures(casingFeatures))
    style.getSourceAs<GeoJsonSource>(SRC_ROUTES)
        ?.setGeoJson(FeatureCollection.fromFeatures(routeFeatures))

    // 2. Charging stations with live CCS2 / Type 2 / CHAdeMO status pills (in-place bitmap replace avoids GPU leak)
    val stationFeatures = mutableListOf<Feature>()
    stations.take(45).sortedBy { if (it.id == selectedStationId) 1 else 0 }.forEach { stn ->
        if (stn.location.latitude.isFinite() && stn.location.longitude.isFinite()) {
            val stopNum = stopIndexMap[stn.id]
            val isSelected = stn.id == selectedStationId
            val iconId = when {
                stopNum != null && !isSelected -> {
                    val id = "nxv_stop_$stopNum"
                    if (style.getImage(id) == null) {
                        style.addImage(id, createStopBadgeBitmap(stopNum, density))
                    }
                    id
                }
                stationMode == MapLibreStationMode.PRICE_DARK -> {
                    val price = stn.minPricePerKwh.roundToInt()
                    val id = "nxv_price_$price"
                    if (style.getImage(id) == null) {
                        style.addImage(
                            id,
                            createPillBitmap(
                                text = "₹$price",
                                bgColor = AndroidColor.parseColor("#0B2218"),
                                textColor = AndroidColor.parseColor("#1FE074"),
                                density = density,
                            )
                        )
                    }
                    id
                }
                else -> {
                    val id = "nxv_stn_${stn.id}"
                    val title = shortHubLabel(stn)
                    val plugChips = buildPlugChips(stn)
                    val focusStatus = if (plugFilter != null) stn.plugStatusFor(plugFilter) else stn.overallPlugStatus()
                    val statusColor = plugStatusColorInt(focusStatus)
                    val isLive = !stn.demoData
                    val bgColor = when {
                        isSelected -> AndroidColor.parseColor("#061911")
                        isLive -> AndroidColor.parseColor("#0C3A29")
                        else -> AndroidColor.parseColor("#0B2218")
                    }
                    val borderColor = when {
                        isSelected -> statusColor
                        focusStatus == PlugStatus.BUSY -> AndroidColor.parseColor("#F87171")
                        focusStatus == PlugStatus.LIMITED -> AndroidColor.parseColor("#FBBF24")
                        else -> AndroidColor.WHITE
                    }
                    val signature = "$title|$isSelected|$isLive|$statusColor|${plugChips.joinToString(",") { "${it.text}:${it.color}" }}"
                    if (iconSignatures[id] != signature || style.getImage(id) == null) {
                        if (style.getImage(id) != null) {
                            style.removeImage(id)
                        }
                        style.addImage(
                            id,
                            createHubStatusMarkerBitmap(
                                title = title,
                                titleStatusColor = statusColor,
                                plugs = plugChips,
                                bgColor = bgColor,
                                borderColor = borderColor,
                                isSelected = isSelected,
                                density = density,
                            )
                        )
                        iconSignatures[id] = signature
                    }
                    id
                }
            }

            stationFeatures.add(
                Feature.fromGeometry(Point.fromLngLat(stn.location.longitude, stn.location.latitude)).apply {
                    addStringProperty("stationId", stn.id)
                    addStringProperty("icon", iconId)
                }
            )
        }
    }
    style.getSourceAs<GeoJsonSource>(SRC_STATIONS)
        ?.setGeoJson(FeatureCollection.fromFeatures(stationFeatures))

    // 3. Real GPS origin dot (only when origin != null)
    val originFeatures = if (origin != null && origin.latitude.isFinite() && origin.longitude.isFinite()) {
        listOf(Feature.fromGeometry(Point.fromLngLat(origin.longitude, origin.latitude)))
    } else {
        emptyList()
    }
    style.getSourceAs<GeoJsonSource>(SRC_ORIGIN)
        ?.setGeoJson(FeatureCollection.fromFeatures(originFeatures))

    // 4. Destination marker
    val destFeatures = if (destination != null && destination.latitude.isFinite() && destination.longitude.isFinite()) {
        listOf(Feature.fromGeometry(Point.fromLngLat(destination.longitude, destination.latitude)))
    } else {
        emptyList()
    }
    style.getSourceAs<GeoJsonSource>(SRC_DEST)
        ?.setGeoJson(FeatureCollection.fromFeatures(destFeatures))
}

private fun fitMapLibreCamera(
    map: MapLibreMap,
    points: List<GeoPoint>,
    paddingPx: Int,
    singlePointZoom: Double,
    animate: Boolean,
) {
    val valid = points
        .filter { it.latitude.isFinite() && it.longitude.isFinite() }
        .map { LatLng(it.latitude, it.longitude) }
    if (valid.isEmpty()) return

    val update = if (valid.size == 1) {
        CameraUpdateFactory.newLatLngZoom(valid.first(), singlePointZoom)
    } else {
        val builder = LatLngBounds.Builder()
        valid.forEach { builder.include(it) }
        val bounds = builder.build()
        val latSpan = bounds.latitudeNorth - bounds.latitudeSouth
        val lngSpan = bounds.longitudeEast - bounds.longitudeWest
        if (latSpan < 0.0005 && lngSpan < 0.0005) {
            CameraUpdateFactory.newLatLngZoom(bounds.center, singlePointZoom)
        } else {
            CameraUpdateFactory.newLatLngBounds(bounds, paddingPx)
        }
    }

    try {
        if (animate) map.animateCamera(update, 500) else map.moveCamera(update)
    } catch (_: Exception) {
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(valid.first(), 12.5))
    }
}

@Composable
private fun MapLibreMapContainer(
    useBrightStyle: Boolean,
    contentPadding: PaddingValues,
    polylines: List<MapLibrePolylineData>,
    origin: GeoPoint?,
    destination: GeoPoint?,
    stations: List<ChargingStation>,
    stopIndexMap: Map<String, Int>,
    selectedStationId: String?,
    plugFilter: ConnectorType?,
    stationMode: MapLibreStationMode,
    fitPoints: List<GeoPoint>,
    fitKey: String,
    singlePointZoom: Double,
    followGpsMode: Boolean = false,
    gpsBearing: Float = 0f,
    onStationClick: ((String) -> Unit)?,
    onSelectRoute: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    val currentOnStationClick by rememberUpdatedState(onStationClick)
    val currentOnSelectRoute by rememberUpdatedState(onSelectRoute)
    val currentPolylines by rememberUpdatedState(polylines)
    val currentOrigin by rememberUpdatedState(origin)
    val currentDest by rememberUpdatedState(destination)
    val currentStations by rememberUpdatedState(stations)
    val currentStops by rememberUpdatedState(stopIndexMap)
    val currentSelectedStationId by rememberUpdatedState(selectedStationId)
    val currentPlugFilter by rememberUpdatedState(plugFilter)
    val iconSignatures = remember { mutableMapOf<String, String>() }

    val holder = remember { MapViewLifecycleHolder() }
    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var activeStyle by remember { mutableStateOf<Style?>(null) }
    var styleRequestedKey by remember { mutableStateOf("") }
    var lastFitKey by remember { mutableStateOf("") }
    var mapLoadFailed by remember { mutableStateOf(false) }
    var usedFallbackRaster by remember { mutableStateOf(false) }
    var isLoadingStyle by remember { mutableStateOf(true) }
    var retryCounter by remember { mutableIntStateOf(0) }

    val padLeftPx = with(density) { contentPadding.calculateStartPadding(layoutDirection).roundToPx() }
    val padTopPx = with(density) { contentPadding.calculateTopPadding().roundToPx() }
    val padRightPx = with(density) { contentPadding.calculateEndPadding(layoutDirection).roundToPx() }
    val padBottomPx = with(density) { contentPadding.calculateBottomPadding().roundToPx() }
    val boundsPaddingPx = with(density) { 44.dp.roundToPx() }

    val desiredStyleUrl = if (useBrightStyle) STYLE_BRIGHT_URL else STYLE_LIBERTY_URL

    fun applyStyle(map: MapLibreMap, useRasterFallback: Boolean, force: Boolean = false) {
        if (holder.destroyed) return
        val targetKey = "$desiredStyleUrl|$useRasterFallback|$retryCounter"
        if (!force && styleRequestedKey == targetKey) return
        styleRequestedKey = targetKey
        isLoadingStyle = true
        val builder = if (useRasterFallback) {
            Style.Builder().fromJson(FALLBACK_CARTO_RASTER_STYLE_JSON)
        } else {
            Style.Builder().fromUri(desiredStyleUrl)
        }
        map.setStyle(builder) { loadedStyle ->
            if (holder.destroyed) return@setStyle
            isLoadingStyle = false
            mapLoadFailed = false
            iconSignatures.clear()
            activeStyle = loadedStyle
            syncOverlays(
                style = loadedStyle,
                density = density.density,
                polylines = currentPolylines,
                origin = currentOrigin,
                destination = currentDest,
                stations = currentStations,
                stopIndexMap = currentStops,
                selectedStationId = currentSelectedStationId,
                plugFilter = currentPlugFilter,
                iconSignatures = iconSignatures,
                stationMode = stationMode,
            )
            map.setPadding(padLeftPx, padTopPx, padRightPx, padBottomPx)
        }
    }

    // Reload style when user toggles Liberty <-> Bright or hits Retry
    LaunchedEffect(mapRef, desiredStyleUrl, retryCounter) {
        val map = mapRef ?: return@LaunchedEffect
        applyStyle(map, useRasterFallback = usedFallbackRaster)
    }

    // Sync GeoJSON overlays cleanly whenever route/stations/GPS/selection/plug availability change
    LaunchedEffect(activeStyle, polylines, origin, destination, stations, stopIndexMap, selectedStationId, plugFilter, stationMode) {
        val style = activeStyle ?: return@LaunchedEffect
        syncOverlays(
            style = style,
            density = density.density,
            polylines = polylines,
            origin = origin,
            destination = destination,
            stations = stations,
            stopIndexMap = stopIndexMap,
            selectedStationId = selectedStationId,
            plugFilter = plugFilter,
            iconSignatures = iconSignatures,
            stationMode = stationMode,
        )
    }

    // Keep padding & camera fit updated
    LaunchedEffect(mapRef, activeStyle, padLeftPx, padTopPx, padRightPx, padBottomPx) {
        val map = mapRef ?: return@LaunchedEffect
        map.setPadding(padLeftPx, padTopPx, padRightPx, padBottomPx)
    }

    LaunchedEffect(mapRef, activeStyle, fitKey, followGpsMode, origin, gpsBearing) {
        val map = mapRef ?: return@LaunchedEffect
        if (activeStyle == null) return@LaunchedEffect
        if (followGpsMode && origin != null && origin.latitude.isFinite() && origin.longitude.isFinite()) {
            val navCam = CameraPosition.Builder()
                .target(LatLng(origin.latitude, origin.longitude))
                .zoom(16.8)
                .tilt(48.0)
                .bearing(gpsBearing.toDouble())
                .build()
            map.animateCamera(CameraUpdateFactory.newCameraPosition(navCam), 550)
            lastFitKey = fitKey
        } else if (lastFitKey != fitKey) {
            val animate = lastFitKey.isNotEmpty()
            lastFitKey = fitKey
            fitMapLibreCamera(
                map = map,
                points = fitPoints,
                paddingPx = boundsPaddingPx,
                singlePointZoom = singlePointZoom,
                animate = animate,
            )
        }
    }

    // Forward Android Lifecycle events strictly once per transition to MapView
    DisposableEffect(lifecycleOwner, holder) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> holder.onStart()
                Lifecycle.Event.ON_RESUME -> holder.onResume()
                Lifecycle.Event.ON_PAUSE -> holder.onPause()
                Lifecycle.Event.ON_STOP -> holder.onStop()
                Lifecycle.Event.ON_DESTROY -> holder.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            holder.onPause()
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                ensureMapLibreInitialized(ctx)
                val options = MapLibreMapOptions.createFromAttributes(ctx)
                    .textureMode(true)
                    .compassEnabled(false)
                    .logoEnabled(false)
                    .attributionEnabled(true)
                    .camera(
                        CameraPosition.Builder()
                            .target(PUNE_PCMC_LAT_LNG)
                            .zoom(11.6)
                            .build()
                    )

                MapView(ctx, options).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    holder.onCreate(this)
                    holder.syncTo(lifecycleOwner.lifecycle.currentState)

                    val failListener = MapView.OnDidFailLoadingMapListener { errorMessage ->
                        if (holder.destroyed) return@OnDidFailLoadingMapListener
                        Log.w(TAG, "MapLibre style/map load error: $errorMessage")
                        if (!usedFallbackRaster) {
                            usedFallbackRaster = true
                            holder.map?.let { applyStyle(it, useRasterFallback = true, force = true) }
                        } else {
                            isLoadingStyle = false
                            mapLoadFailed = true
                        }
                    }
                    holder.failListener = failListener
                    addOnDidFailLoadingMapListener(failListener)

                    getMapAsync { map ->
                        if (holder.destroyed) return@getMapAsync
                        holder.map = map
                        mapRef = map
                        map.uiSettings.apply {
                            isCompassEnabled = false
                            isLogoEnabled = false
                            isAttributionEnabled = true
                            setAttributionMargins(
                                (10f * density.density).roundToInt(),
                                0,
                                0,
                                padBottomPx + (6f * density.density).roundToInt(),
                            )
                        }
                        map.setMinZoomPreference(3.0)
                        map.setMaxZoomPreference(19.0)
                        map.setPadding(padLeftPx, padTopPx, padRightPx, padBottomPx)

                        val clickListener = MapLibreMap.OnMapClickListener { latLng ->
                            if (holder.destroyed) return@OnMapClickListener false
                            val screenPt = map.projection.toScreenLocation(latLng)
                            val stationHits = map.queryRenderedFeatures(screenPt, LYR_STATIONS)
                            val clickedStation = stationHits.firstOrNull()?.getStringProperty("stationId")
                            if (clickedStation != null && currentOnStationClick != null) {
                                currentOnStationClick?.invoke(clickedStation)
                                return@OnMapClickListener true
                            }
                            val routeHits = map.queryRenderedFeatures(screenPt, LYR_ROUTES, LYR_ROUTES_DASHED)
                            val clickedRoute = routeHits.firstOrNull()?.getStringProperty("routeId")
                            if (clickedRoute != null && currentOnSelectRoute != null) {
                                currentOnSelectRoute?.invoke(clickedRoute)
                                return@OnMapClickListener true
                            }
                            false
                        }
                        holder.clickListener = clickListener
                        map.addOnMapClickListener(clickListener)

                        applyStyle(map, useRasterFallback = usedFallbackRaster)
                    }
                }
            },
            onRelease = { _ ->
                holder.onDestroy()
                activeStyle = null
                mapRef = null
            },
        )

        if (isLoadingStyle && !mapLoadFailed) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                shape = RoundedCornerShape(50),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = contentPadding.calculateTopPadding() + 8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = DeepEmerald,
                        strokeWidth = 2.dp,
                    )
                    Text(
                        text = "Loading MapLibre…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        if (mapLoadFailed) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                shape = RoundedCornerShape(50),
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                onClick = {
                    usedFallbackRaster = false
                    mapLoadFailed = false
                    retryCounter++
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
                        text = "Map offline · Retry",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Icon(Icons.Rounded.Refresh, "Retry loading MapLibre map", tint = RoutePrimaryEmerald, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

/**
 * Interactive MapLibre Native Android route planner map (OpenGL ES + textureMode)
 * using OpenFreeMap vector tiles with automatic CARTO Voyager raster fallback.
 */
@Composable
fun MapLibreRoutePlannerMap(
    state: RoutePlannerUiState,
    stations: List<ChargingStation>,
    useBrightStyle: Boolean,
    recenterSignal: Int,
    onSelectRoute: (String) -> Unit,
    onStationClick: (String) -> Unit,
    selectedStationId: String? = null,
    plugFilter: ConnectorType? = null,
    contentPadding: PaddingValues = PaddingValues(top = 184.dp, bottom = 258.dp),
    modifier: Modifier = Modifier,
) {
    val selectedId = state.selectedPlan?.routeId.orEmpty()
    val polylines = remember(state.plans, selectedId) {
        state.plans.map { plan ->
            MapLibrePolylineData(
                id = plan.routeId,
                points = plan.points,
                colorHex = routeHex(plan.style),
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

    val fitPoints = remember(state.selectedPlan, state.originPoint, state.destinationPoint, stations, recenterSignal) {
        val routePts = state.selectedPlan?.points.orEmpty()
        val metroCenter = GeoPoint(PUNE_PCMC_LAT_LNG.latitude, PUNE_PCMC_LAT_LNG.longitude)
        val cityHubs = stations.filter {
            EvRouteEngine.haversineKm(metroCenter, it.location) <= 22.0
        }
        when {
            recenterSignal > 0 && state.originPoint != null -> listOf(state.originPoint)
            routePts.size >= 2 -> routePts
            state.originPoint != null && state.destinationPoint != null -> listOf(state.originPoint, state.destinationPoint)
            state.originPoint != null -> listOf(state.originPoint)
            state.destinationPoint != null -> listOf(state.destinationPoint)
            cityHubs.isNotEmpty() -> cityHubs.map { it.location }
            stations.isNotEmpty() -> stations.take(10).map { it.location }
            else -> listOf(metroCenter)
        }
    }

    val singlePointZoom = when {
        recenterSignal > 0 && state.originPoint != null -> 15.6
        state.originPoint != null -> 14.4
        state.destinationPoint != null -> 14.0
        else -> 11.6
    }

    val fitKey = "${state.originPoint}|${state.destinationPoint}|$selectedId|${stations.size > 0}|$recenterSignal"

    MapLibreMapContainer(
        useBrightStyle = useBrightStyle,
        contentPadding = contentPadding,
        polylines = polylines,
        origin = state.originPoint,
        destination = state.destinationPoint,
        stations = stations,
        stopIndexMap = stopIndexMap,
        selectedStationId = selectedStationId,
        plugFilter = plugFilter,
        stationMode = MapLibreStationMode.POWER_GREEN,
        fitPoints = fitPoints,
        fitKey = fitKey,
        singlePointZoom = singlePointZoom,
        onStationClick = onStationClick,
        onSelectRoute = onSelectRoute,
        modifier = modifier,
    )
}

/**
 * Interactive MapLibre Native Android directions map (OpenGL ES + textureMode)
 * with OSRM road route polyline and live GPS dot.
 */
@Composable
fun MapLibreDirectionsMap(
    origin: GeoPoint?,
    station: ChargingStation,
    polylinePoints: List<GeoPoint>,
    isDashed: Boolean,
    useBrightStyle: Boolean,
    recenterSignal: Int,
    followGpsMode: Boolean = false,
    gpsBearing: Float = 0f,
    contentPadding: PaddingValues = PaddingValues(top = 128.dp, bottom = 210.dp),
    modifier: Modifier = Modifier,
) {
    val polylines = remember(polylinePoints, isDashed) {
        if (polylinePoints.size >= 2) {
            listOf(
                MapLibrePolylineData(
                    id = "directions_route",
                    points = polylinePoints,
                    colorHex = "#0E9F57",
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

    val fitKey = "${origin}|${station.id}|${polylinePoints.size}|$recenterSignal|$followGpsMode"

    MapLibreMapContainer(
        useBrightStyle = useBrightStyle,
        contentPadding = contentPadding,
        polylines = polylines,
        origin = origin,
        destination = station.location,
        stations = listOf(station),
        stopIndexMap = emptyMap(),
        selectedStationId = null,
        plugFilter = null,
        stationMode = MapLibreStationMode.PRICE_DARK,
        fitPoints = fitPoints,
        fitKey = fitKey,
        singlePointZoom = 15.2,
        followGpsMode = followGpsMode,
        gpsBearing = gpsBearing,
        onStationClick = null,
        onSelectRoute = null,
        modifier = modifier,
    )
}

/**
 * Real street-level MapLibre location preview pinned to a charging station's exact GPS coordinates.
 */
@Composable
fun MapLibreStationLocationPreview(
    station: ChargingStation,
    modifier: Modifier = Modifier,
) {
    MapLibreMapContainer(
        useBrightStyle = false,
        contentPadding = PaddingValues(0.dp),
        polylines = emptyList(),
        origin = null,
        destination = station.location,
        stations = listOf(station),
        stopIndexMap = emptyMap(),
        selectedStationId = station.id,
        plugFilter = null,
        stationMode = MapLibreStationMode.PRICE_DARK,
        fitPoints = listOf(station.location),
        fitKey = "preview|${station.id}|${station.location.latitude},${station.location.longitude}",
        singlePointZoom = 16.0,
        onStationClick = null,
        onSelectRoute = null,
        modifier = modifier,
    )
}

