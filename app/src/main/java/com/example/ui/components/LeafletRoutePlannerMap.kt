package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.domain.model.ChargingStation
import com.example.domain.model.RouteStyle
import com.example.viewmodel.RoutePlannerUiState
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

private const val TAG = "LeafletRouteMap"

private class NexVoltMapBridge(
    private val onStationSelected: (String) -> Unit,
    private val onRouteSelected: (String) -> Unit,
    private val onFatalError: () -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onStationClick(stationId: String) {
        mainHandler.post { onStationSelected(stationId) }
    }

    @JavascriptInterface
    fun onRouteClick(routeId: String) {
        mainHandler.post { onRouteSelected(routeId) }
    }

    @JavascriptInterface
    fun onMapScriptFailed() {
        mainHandler.post { onFatalError() }
    }
}

private fun leafletRouteHex(style: RouteStyle): String = when (style) {
    RouteStyle.RECOMMENDED -> "#0E9F57"
    RouteStyle.FASTEST -> "#1F6FEB"
    RouteStyle.ECONOMY -> "#D98A00"
}

/**
 * Interactive Leaflet map using CartoDB Voyager light tiles (Google Maps-style)
 * with automatic OpenStreetMap tile fallback, explicit WebView sizing, and
 * invalidateSize() calls so tiles always render inside Compose AndroidView.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LeafletRoutePlannerMap(
    state: RoutePlannerUiState,
    stations: List<ChargingStation>,
    onSelectRoute: (String) -> Unit,
    onStationClick: (String) -> Unit,
    onLoadError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentStations by rememberUpdatedState(stations)
    val currentPlans by rememberUpdatedState(state.plans)
    val currentOnSelectRoute by rememberUpdatedState(onSelectRoute)
    val currentOnStationClick by rememberUpdatedState(onStationClick)
    val currentOnLoadError by rememberUpdatedState(onLoadError)

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val htmlContent = remember(
        state.originPoint,
        state.destinationPoint,
        state.originLabel,
        state.destinationLabel,
        state.plans,
        state.selectedRouteId,
        stations,
    ) {
        buildPlannerLeafletHtml(state, stations)
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.removeJavascriptInterface("NexVoltBridge")
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    allowFileAccess = false
                    allowContentAccess = false
                    setSupportZoom(true)
                    builtInZoomControls = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    cacheMode = WebSettings.LOAD_DEFAULT
                    userAgentString = "$userAgentString NexVoltEvApp/1.0"
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(msg: ConsoleMessage?): Boolean {
                        if (msg != null && msg.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                            Log.w(TAG, "JS Error: ${msg.message()} (${msg.lineNumber()})")
                        }
                        return true
                    }
                }

                val bridge = NexVoltMapBridge(
                    onStationSelected = { id ->
                        if (currentStations.any { it.id == id }) {
                            currentOnStationClick(id)
                        }
                    },
                    onRouteSelected = { id ->
                        if (currentPlans.any { it.routeId == id }) {
                            currentOnSelectRoute(id)
                        }
                    },
                    onFatalError = { currentOnLoadError() },
                )
                addJavascriptInterface(bridge, "NexVoltBridge")

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean {
                        val scheme = request?.url?.scheme?.lowercase() ?: return true
                        return scheme != "https"
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?,
                    ) {
                        if (request?.isForMainFrame == true) {
                            Log.w(TAG, "Main frame load error: ${error?.description}")
                            currentOnLoadError()
                        }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        view?.evaluateJavascript(
                            "if (window.nvInvalidateAndFit) { window.nvInvalidateAndFit(); }",
                            null,
                        )
                    }
                }
                tag = htmlContent.hashCode()
                loadDataWithBaseURL(
                    "https://cdn.jsdelivr.net/",
                    htmlContent,
                    "text/html",
                    "UTF-8",
                    null,
                )
                webViewRef = this
            }
        },
        update = { webView ->
            val newTag = htmlContent.hashCode()
            if (webView.tag != newTag) {
                webView.tag = newTag
                webView.loadDataWithBaseURL(
                    "https://cdn.jsdelivr.net/",
                    htmlContent,
                    "text/html",
                    "UTF-8",
                    null,
                )
            }
        },
    )
}

private fun buildPlannerLeafletHtml(
    state: RoutePlannerUiState,
    stations: List<ChargingStation>,
): String {
    val hasOrigin = state.originPoint != null
    val hasDest = state.destinationPoint != null
    val fallbackCenter = state.originPoint ?: stations.firstOrNull()?.location
    val centerLat = fallbackCenter?.latitude?.takeIf { it.isFinite() } ?: 20.5937
    val centerLng = fallbackCenter?.longitude?.takeIf { it.isFinite() } ?: 78.9629

    val oLat = state.originPoint?.latitude?.takeIf { it.isFinite() } ?: centerLat
    val oLng = state.originPoint?.longitude?.takeIf { it.isFinite() } ?: centerLng
    val dLat = state.destinationPoint?.latitude?.takeIf { it.isFinite() } ?: centerLat
    val dLng = state.destinationPoint?.longitude?.takeIf { it.isFinite() } ?: centerLng

    val selectedId = state.selectedPlan?.routeId.orEmpty()
    val stopIndexMap = state.selectedPlan?.stops
        ?.mapIndexed { idx, s -> s.station.id to (idx + 1) }
        ?.toMap()
        .orEmpty()

    val routesJson = JSONArray().apply {
        state.plans
            .sortedBy { if (it.routeId == selectedId) 1 else 0 }
            .forEach { plan ->
                val pts = JSONArray().apply {
                    plan.points.forEach { pt ->
                        if (pt.latitude.isFinite() && pt.longitude.isFinite()) {
                            put(JSONArray().put(pt.latitude).put(pt.longitude))
                        }
                    }
                }
                put(JSONObject().apply {
                    put("id", plan.routeId)
                    put("color", leafletRouteHex(plan.style))
                    put("selected", plan.routeId == selectedId)
                    put("points", pts)
                })
            }
    }.toString()

    val stationsJson = JSONArray().apply {
        stations.take(25).forEach { stn ->
            if (stn.location.latitude.isFinite() && stn.location.longitude.isFinite()) {
                put(JSONObject().apply {
                    put("id", stn.id)
                    put("name", stn.name.take(50))
                    put("lat", stn.location.latitude)
                    put("lng", stn.location.longitude)
                    put("price", "₹${stn.minPricePerKwh.roundToInt()}")
                    put("kw", "${stn.maxPowerKw.roundToInt()} kW")
                    put("stopNum", stopIndexMap[stn.id] ?: 0)
                })
            }
        }
    }.toString()

    val safeOriginLabel = JSONObject.quote(state.originLabel.ifBlank { "My Location" }.take(50))
    val safeDestLabel = JSONObject.quote(state.destinationLabel.take(50))

    return """
<!DOCTYPE html>
<html>
<head>
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <link rel="stylesheet" href="https://cdn.jsdelivr.net/npm/leaflet@1.9.4/dist/leaflet.css" />
  <style>
    html, body, #map { height: 100%; width: 100%; margin: 0; padding: 0; background: #EEF4F0; font-family: sans-serif; }
    .nv-origin-wrap { position: relative; width: 22px; height: 22px; }
    .nv-origin-pulse {
      position: absolute; inset: 0; border-radius: 50%;
      background: rgba(14,159,87,0.28); animation: pulse 1.8s infinite;
    }
    .nv-origin {
      position: absolute; top: 3px; left: 3px; width: 16px; height: 16px;
      border-radius: 50%; background: #0E9F57; border: 3px solid #FFFFFF;
      box-shadow: 0 2px 6px rgba(0,0,0,0.3); box-sizing: border-box;
    }
    @keyframes pulse { 0% { transform: scale(0.9); opacity: 0.9; } 70% { transform: scale(1.7); opacity: 0; } 100% { transform: scale(0.9); opacity: 0; } }
    .nv-dest {
      width: 16px; height: 16px; border-radius: 50%;
      background: #E04F3E; border: 3px solid #FFFFFF;
      box-shadow: 0 2px 6px rgba(0,0,0,0.28); box-sizing: border-box;
    }
    .nv-price {
      display: inline-block; background: #0E9F57; color: #FFFFFF;
      font-weight: 700; font-size: 11px; padding: 3px 8px;
      border-radius: 999px; border: 1.5px solid #FFFFFF;
      box-shadow: 0 2px 8px rgba(0,0,0,0.24); white-space: nowrap;
    }
    .nv-stop {
      width: 28px; height: 28px; border-radius: 50%;
      background: #0B2218; color: #1FE074; font-weight: 800; font-size: 12px;
      border: 2px solid #FFFFFF; display: flex; align-items: center; justify-content: center;
      box-shadow: 0 3px 10px rgba(0,0,0,0.32); box-sizing: border-box;
    }
    .leaflet-control-attribution { font-size: 9px; opacity: 0.65; }
  </style>
</head>
<body>
  <div id="map"></div>
  <script src="https://cdn.jsdelivr.net/npm/leaflet@1.9.4/dist/leaflet.js"></script>
  <script>
    (function() {
      function boot() {
        if (typeof L === 'undefined') {
          if (window.NexVoltBridge) window.NexVoltBridge.onMapScriptFailed();
          return;
        }
        const hasOrigin = $hasOrigin;
        const hasDest = $hasDest;
        const origin = [$oLat, $oLng];
        const dest = [$dLat, $dLng];
        const routes = $routesJson;
        const stations = $stationsJson;

        const map = L.map('map', { zoomControl: false, attributionControl: true }).setView([$centerLat, $centerLng], hasOrigin ? 13 : 5);

        // Primary: CartoDB Voyager (clean Google Maps-style light tiles, reliable in mobile WebView)
        const carto = L.tileLayer('https://{s}.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}.png', {
          subdomains: 'abcd',
          maxZoom: 19,
          attribution: '&copy; OSM &copy; CARTO'
        });
        let switchedToOsm = false;
        carto.on('tileerror', function() {
          if (!switchedToOsm) {
            switchedToOsm = true;
            L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
              maxZoom: 19,
              attribution: '&copy; OpenStreetMap'
            }).addTo(map);
          }
        });
        carto.addTo(map);

        let selectedBounds = null;
        routes.forEach(function(r) {
          if (!r.points || r.points.length < 2) return;
          if (r.selected) {
            L.polyline(r.points, { color: '#FFFFFF', weight: 10, opacity: 0.92, lineCap: 'round', lineJoin: 'round' }).addTo(map);
          }
          const poly = L.polyline(r.points, {
            color: r.color,
            weight: r.selected ? 5.5 : 4,
            opacity: r.selected ? 1.0 : 0.45,
            lineCap: 'round',
            lineJoin: 'round'
          }).addTo(map);
          poly.on('click', function() {
            if (window.NexVoltBridge) window.NexVoltBridge.onRouteClick(r.id);
          });
          if (r.selected) selectedBounds = poly.getBounds();
        });

        if (hasOrigin) {
          const oTip = document.createElement('span');
          oTip.textContent = $safeOriginLabel;
          const oIcon = L.divIcon({
            className: '',
            html: '<div class="nv-origin-wrap"><div class="nv-origin-pulse"></div><div class="nv-origin"></div></div>',
            iconSize: [22, 22], iconAnchor: [11, 11]
          });
          L.marker(origin, { icon: oIcon }).addTo(map).bindTooltip(oTip);
        }

        if (hasDest) {
          const dTip = document.createElement('span');
          dTip.textContent = $safeDestLabel;
          const dIcon = L.divIcon({ className: '', html: '<div class="nv-dest"></div>', iconSize: [22, 22], iconAnchor: [11, 11] });
          L.marker(dest, { icon: dIcon }).addTo(map).bindTooltip(dTip);
        }

        const stationLatLngs = [];
        stations.forEach(function(s) {
          stationLatLngs.push([s.lat, s.lng]);
          const isStop = s.stopNum && s.stopNum > 0;
          const iconHtml = isStop ? '<div class="nv-stop"></div>' : '<div class="nv-price"></div>';
          const icon = L.divIcon({
            className: '',
            html: iconHtml,
            iconSize: isStop ? [32, 32] : [54, 24],
            iconAnchor: isStop ? [16, 16] : [27, 12]
          });
          const m = L.marker([s.lat, s.lng], { icon: icon }).addTo(map);
          const el = m.getElement();
          if (el) {
            const target = el.querySelector(isStop ? '.nv-stop' : '.nv-price');
            if (target) target.textContent = isStop ? String(s.stopNum) : s.kw;
          }
          const tip = document.createElement('span');
          tip.textContent = s.name;
          m.bindTooltip(tip);
          m.on('click', function() {
            if (window.NexVoltBridge) window.NexVoltBridge.onStationClick(s.id);
          });
        });

        window.nvInvalidateAndFit = function() {
          map.invalidateSize(true);
          if (selectedBounds) {
            map.fitBounds(selectedBounds, { paddingTopLeft: [40, 150], paddingBottomRight: [40, 48], maxZoom: 15 });
          } else if (hasOrigin && hasDest) {
            map.fitBounds(L.latLngBounds([origin, dest]), { paddingTopLeft: [40, 150], paddingBottomRight: [40, 48], maxZoom: 14 });
          } else if (hasOrigin && stationLatLngs.length > 0) {
            const pts = [origin].concat(stationLatLngs.slice(0, 8));
            map.fitBounds(L.latLngBounds(pts), { paddingTopLeft: [40, 140], paddingBottomRight: [40, 48], maxZoom: 14 });
          } else if (hasOrigin) {
            map.setView(origin, 14);
          }
        };

        window.nvInvalidateAndFit();
        setTimeout(window.nvInvalidateAndFit, 180);
        setTimeout(window.nvInvalidateAndFit, 550);
      }
      if (document.readyState === 'complete') boot();
      else window.addEventListener('load', boot);
    })();
  </script>
</body>
</html>
    """.trimIndent()
}
