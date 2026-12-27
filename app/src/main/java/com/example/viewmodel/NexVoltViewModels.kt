package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.NexVoltFirestoreRepository
import com.example.data.local.CacheDao
import com.example.data.local.RecentStationEntity
import com.example.data.local.UserPreferencesDataStore
import com.example.data.remote.HybridPlaceSearchProvider
import com.example.data.remote.HybridRouteProvider
import com.example.data.remote.LiveLocationHelper
import com.example.data.remote.MapsKeyConfig
import com.example.data.remote.RealOsmDataService
import com.example.data.repository.DemoStationRepository
import com.example.data.repository.DemoUpiPaymentProvider
import com.example.data.seed.PuneStationsSeed
import com.example.data.seed.StarterEvsSeed
import com.example.domain.engine.EvRouteEngine
import com.example.domain.model.BookingRecord
import com.example.domain.model.ChargingSessionRecord
import com.example.domain.model.ChargingStation
import com.example.domain.model.ConnectorType
import com.example.domain.model.EvRoutePlan
import com.example.domain.model.EvVehicle
import com.example.domain.model.FavouriteStation
import com.example.domain.model.GeoPoint
import com.example.domain.model.PlaceSuggestion
import com.example.domain.model.PreferredSpeed
import com.example.domain.model.RawRoute
import com.example.domain.model.UiState
import com.example.domain.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.min

enum class LocationStatus {
    LOCATING,
    LIVE_GPS,
    PERMISSION_NEEDED,
    UNAVAILABLE,
}

data class RoutePlannerUiState(
    val originLabel: String = "Tracking GPS…",
    val originPoint: GeoPoint? = null,
    val destinationLabel: String = "",
    val destinationPoint: GeoPoint? = null,
    val searchQuery: String = "",
    val searchingOrigin: Boolean = false,
    val suggestions: List<PlaceSuggestion> = emptyList(),
    val showSearchSheet: Boolean = false,
    val mapMode: Boolean = true,
    val socPercent: Int = 62,
    val minArrivalSoc: Int = 15,
    val preferredSpeed: PreferredSpeed = PreferredSpeed.ALL,
    val rawRoutes: List<RawRoute> = emptyList(),
    val plans: List<EvRoutePlan> = emptyList(),
    val selectedRouteId: String = "",
    val forcedStopIds: Set<String> = emptySet(),
    val excludedStopIds: Set<String> = emptySet(),
    val isLoadingRoute: Boolean = false,
    val isLiveApi: Boolean = false,
    val statusNotice: String? = null,
    val errorMessage: String? = null,
    val mapsKeyConfigured: Boolean = MapsKeyConfig.isConfigured(),
) {
    val selectedPlan: EvRoutePlan?
        get() = plans.firstOrNull { it.routeId == selectedRouteId } ?: plans.firstOrNull()
}

data class ActiveChargingUiState(
    val isActive: Boolean = false,
    val sessionId: String? = null,
    val station: ChargingStation? = null,
    val vehicleName: String = "",
    val vehicleId: String = "",
    val connectorType: ConnectorType = ConnectorType.CCS2,
    val startSocPercent: Int = 28,
    val currentSocPercent: Double = 28.0,
    val targetSocPercent: Int = 80,
    val chargingLimitEnabled: Boolean = true,
    val energyDeliveredKwh: Double = 0.0,
    val currentPowerKw: Double = 0.0,
    val avgPowerKw: Double = 0.0,
    val elapsedSeconds: Int = 0,
    val tariffPerKwh: Double = 19.0,
    val estimatedCostInr: Double = 0.0,
    val statusMessage: String? = null,
    val powerHistory: List<Float> = emptyList(),
    val completedSaved: Boolean = false,
)

data class BookingUiState(
    val isProcessing: Boolean = false,
    val errorMessage: String? = null,
    val latestBooking: BookingRecord? = null,
)

class NexVoltMainViewModel(
    private val uid: String?,
    private val firestoreRepo: NexVoltFirestoreRepository,
    private val stationRepo: DemoStationRepository,
    private val routeProvider: HybridRouteProvider,
    private val placeProvider: HybridPlaceSearchProvider,
    private val paymentProvider: DemoUpiPaymentProvider,
    private val cacheDao: CacheDao,
    val preferences: UserPreferencesDataStore,
) : ViewModel() {

    val isGuestMode: Boolean get() = uid.isNullOrBlank()

    private fun unwrapFirestoreError(error: Throwable, fallback: String): String {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        return (fsError ?: error).localizedMessage ?: fallback
    }

    // Local in-memory fallback flows used strictly when the user taps "Skip" (unauthenticated guest mode)
    private val _localVehicles = MutableStateFlow(StarterEvsSeed.starterVehicles("guest").map { (id, v) -> v.copy(id = id) })
    private val _localFavourites = MutableStateFlow<List<FavouriteStation>>(emptyList())
    private val _localSessions = MutableStateFlow<List<ChargingSessionRecord>>(emptyList())
    private val _localBookings = MutableStateFlow<List<BookingRecord>>(emptyList())

    val profileState: StateFlow<UiState<UserProfile?>> = if (uid.isNullOrBlank()) {
        MutableStateFlow(UiState.Success(UserProfile(displayName = "Guest Driver", email = "")))
    } else {
        firestoreRepo.observeProfile(uid)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { e -> emit(UiState.Error(unwrapFirestoreError(e, "Failed to load profile"))) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    }

    val vehiclesState: StateFlow<UiState<List<EvVehicle>>> = if (uid.isNullOrBlank()) {
        _localVehicles
            .map<List<EvVehicle>, UiState<List<EvVehicle>>> { UiState.Success(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(_localVehicles.value))
    } else {
        firestoreRepo.observeVehicles(uid)
            .map<List<EvVehicle>, UiState<List<EvVehicle>>> { UiState.Success(it) }
            .catch { e -> emit(UiState.Error(unwrapFirestoreError(e, "Failed to load vehicles"))) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    }

    val favouritesState: StateFlow<UiState<List<FavouriteStation>>> = if (uid.isNullOrBlank()) {
        _localFavourites
            .map<List<FavouriteStation>, UiState<List<FavouriteStation>>> { UiState.Success(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))
    } else {
        firestoreRepo.observeFavourites(uid)
            .map<List<FavouriteStation>, UiState<List<FavouriteStation>>> { UiState.Success(it) }
            .catch { e -> emit(UiState.Error(unwrapFirestoreError(e, "Failed to load favourites"))) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    }

    val sessionsState: StateFlow<UiState<List<ChargingSessionRecord>>> = if (uid.isNullOrBlank()) {
        _localSessions
            .map<List<ChargingSessionRecord>, UiState<List<ChargingSessionRecord>>> { UiState.Success(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))
    } else {
        firestoreRepo.observeSessions(uid)
            .map<List<ChargingSessionRecord>, UiState<List<ChargingSessionRecord>>> { UiState.Success(it) }
            .catch { e -> emit(UiState.Error(unwrapFirestoreError(e, "Failed to load charging history"))) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    }

    val bookingsState: StateFlow<UiState<List<BookingRecord>>> = if (uid.isNullOrBlank()) {
        _localBookings
            .map<List<BookingRecord>, UiState<List<BookingRecord>>> { UiState.Success(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))
    } else {
        firestoreRepo.observeBookings(uid)
            .map<List<BookingRecord>, UiState<List<BookingRecord>>> { UiState.Success(it) }
            .catch { e -> emit(UiState.Error(unwrapFirestoreError(e, "Failed to load bookings"))) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    }

    val recentStationIds: StateFlow<List<String>> = cacheDao.observeRecentStationIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _stations = MutableStateFlow<List<ChargingStation>>(PuneStationsSeed.stations)
    val stations: StateFlow<List<ChargingStation>> = _stations.asStateFlow()

    private val _isLoadingStations = MutableStateFlow(false)
    val isLoadingStations: StateFlow<Boolean> = _isLoadingStations.asStateFlow()

    private val _locationStatus = MutableStateFlow(LocationStatus.LOCATING)
    val locationStatus: StateFlow<LocationStatus> = _locationStatus.asStateFlow()

    private val _currentLocation = MutableStateFlow<GeoPoint?>(null)
    val currentLocation: StateFlow<GeoPoint?> = _currentLocation.asStateFlow()

    private val _currentBearing = MutableStateFlow(0f)
    val currentBearing: StateFlow<Float> = _currentBearing.asStateFlow()

    private val _currentLocality = MutableStateFlow("Finding GPS…")
    val currentLocality: StateFlow<String> = _currentLocality.asStateFlow()

    private val _routeState = MutableStateFlow(RoutePlannerUiState())
    val routeState: StateFlow<RoutePlannerUiState> = _routeState.asStateFlow()

    private val _chargingState = MutableStateFlow(ActiveChargingUiState())
    val chargingState: StateFlow<ActiveChargingUiState> = _chargingState.asStateFlow()

    private val _bookingState = MutableStateFlow(BookingUiState())
    val bookingState: StateFlow<BookingUiState> = _bookingState.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _usingPuneOverride = MutableStateFlow(false)
    val usingPuneOverride: StateFlow<Boolean> = _usingPuneOverride.asStateFlow()

    val isOutsidePune: StateFlow<Boolean> = _currentLocation
        .map { loc -> loc != null && !LiveLocationHelper.isInPuneOrPcmc(loc) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    private var searchJob: Job? = null
    private var chargingJob: Job? = null
    private var stationsJob: Job? = null
    private var liveLocationJob: Job? = null
    private var availabilityJob: Job? = null
    private var lastGeocodedPoint: GeoPoint? = null
    private var lastStationFetchPoint: GeoPoint? = null
    private var originFollowsGps: Boolean = true
    private var sessionToken: String = UUID.randomUUID().toString()

    init {
        if (!uid.isNullOrBlank()) {
            viewModelScope.launch {
                firestoreRepo.ensureUserBootstrapped()
                    .onFailure { _bannerMessage.value = "Offline — cached mode" }
            }
        }
        viewModelScope.launch {
            vehiclesState.collect { st ->
                if (st is UiState.Success && st.data.isNotEmpty()) {
                    val active = st.data.firstOrNull { it.active } ?: st.data.first()
                    if (_routeState.value.rawRoutes.isNotEmpty()) {
                        reEvaluateLocalPlans(active)
                    }
                }
            }
        }
        startDemoAvailabilityTicker()
    }

    private fun startDemoAvailabilityTicker() {
        availabilityJob?.cancel()
        availabilityJob = viewModelScope.launch {
            var tick = 0
            while (true) {
                delay(8_000L)
                tick++
                val current = _stations.value
                if (current.isEmpty()) continue
                // Only cycle illustrative demo plug counts; live OSM stations carry no bay telemetry
                _stations.value = current.mapIndexed { sIdx, stn ->
                    if (!stn.demoData || stn.connectors.isEmpty()) {
                        stn
                    } else if ((sIdx + tick) % 3 != 0) {
                        stn
                    } else {
                        val cIdx = (sIdx + tick) % stn.connectors.size
                        val updatedConnectors = stn.connectors.mapIndexed { idx, conn ->
                            if (idx != cIdx || conn.totalCount <= 0) {
                                conn
                            } else {
                                val delta = if (((sIdx + tick) / 3) % 2 == 0) -1 else 1
                                val nextAvail = (conn.availableCount + delta).let {
                                    when {
                                        it < 0 -> conn.totalCount
                                        it > conn.totalCount -> 0
                                        else -> it
                                    }
                                }
                                conn.copy(availableCount = nextAvail)
                            }
                        }
                        stn.copy(connectors = updatedConnectors)
                    }
                }
            }
        }
    }

    fun activeVehicle(): EvVehicle {
        val list = (vehiclesState.value as? UiState.Success)?.data.orEmpty()
        return list.firstOrNull { it.active } ?: list.firstOrNull() ?: StarterEvsSeed.defaultLocalVehicle
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun markLocationPermissionNeeded() {
        liveLocationJob?.cancel()
        liveLocationJob = null
        _locationStatus.value = LocationStatus.PERMISSION_NEEDED
        _currentLocality.value = "Enable GPS"
    }

    fun startLiveLocationTracking(context: Context) {
        if (_usingPuneOverride.value) return
        val appCtx = context.applicationContext
        if (!LiveLocationHelper.hasLocationPermission(appCtx)) {
            markLocationPermissionNeeded()
            return
        }
        if (!LiveLocationHelper.isLocationEnabled(appCtx)) {
            _locationStatus.value = LocationStatus.UNAVAILABLE
            _currentLocality.value = "Turn on GPS"
            _bannerMessage.value = "Device Location is off. Enable GPS to track live position."
            return
        }
        if (liveLocationJob?.isActive == true) return

        _locationStatus.value = LocationStatus.LOCATING
        liveLocationJob = viewModelScope.launch {
            LiveLocationHelper.observeLiveFixes(appCtx, intervalMs = 2000L, minDistanceMeters = 5f)
                .collect { fix ->
                    _currentBearing.value = fix.bearing
                    handleLiveGpsUpdate(appCtx, fix.point)
                }
        }
    }

    private suspend fun handleLiveGpsUpdate(appCtx: Context, point: GeoPoint) {
        if (!LiveLocationHelper.isInIndia(point)) {
            if (!_usingPuneOverride.value || _currentLocation.value == null) {
                liveLocationJob?.cancel()
                liveLocationJob = null
                originFollowsGps = false
                _usingPuneOverride.value = true
                lastGeocodedPoint = LiveLocationHelper.PUNE_DEFAULT_POINT
                applyLiveLocation(
                    point = LiveLocationHelper.PUNE_DEFAULT_POINT,
                    localityLabel = LiveLocationHelper.PUNE_DEFAULT_LABEL,
                )
            }
            return
        }
        _usingPuneOverride.value = false
        placeProvider.biasLocation = point
        _currentLocation.value = point
        _locationStatus.value = LocationStatus.LIVE_GPS

        // Update distances live in memory without extra network calls
        if (_stations.value.isNotEmpty()) {
            _stations.value = _stations.value
                .map { it.copy(distanceKm = EvRouteEngine.haversineKm(point, it.location)) }
                .sortedBy { it.distanceKm }
        }

        if (originFollowsGps) {
            _routeState.update { it.copy(originPoint = point) }
        }

        val movedSinceGeocodeKm = lastGeocodedPoint?.let { EvRouteEngine.haversineKm(it, point) } ?: Double.MAX_VALUE
        if (movedSinceGeocodeKm >= 0.15) {
            lastGeocodedPoint = point
            val label = RealOsmDataService.reverseGeocode(appCtx, point)
            _currentLocality.value = label
            if (originFollowsGps) {
                _routeState.update { it.copy(originLabel = label) }
            }
            preferences.setLastLocality(label)
        }

        val movedSinceStationsKm = lastStationFetchPoint?.let { EvRouteEngine.haversineKm(it, point) } ?: Double.MAX_VALUE
        if (movedSinceStationsKm >= 1.2 || _stations.value.isEmpty()) {
            lastStationFetchPoint = point
            refreshRealStations(point)
        }
    }

    fun fetchRealLocationAndStations(context: Context) {
        val appCtx = context.applicationContext
        if (!LiveLocationHelper.hasLocationPermission(appCtx)) {
            markLocationPermissionNeeded()
            return
        }
        if (!LiveLocationHelper.isLocationEnabled(appCtx)) {
            _locationStatus.value = LocationStatus.UNAVAILABLE
            _currentLocality.value = "Turn on GPS"
            _bannerMessage.value = "Device Location is off. Opening Location settings."
            LiveLocationHelper.openLocationSettings(appCtx)
            return
        }
        _usingPuneOverride.value = false
        originFollowsGps = true
        lastGeocodedPoint = null
        startLiveLocationTracking(appCtx)
        viewModelScope.launch {
            if (_currentLocation.value == null) {
                _locationStatus.value = LocationStatus.LOCATING
                _currentLocality.value = "Locating…"
            }
            val point = LiveLocationHelper.fetchFreshLocation(appCtx)
            if (point == null) {
                if (_currentLocation.value == null) {
                    _locationStatus.value = LocationStatus.UNAVAILABLE
                    _currentLocality.value = "GPS unavailable"
                    _bannerMessage.value = "Waiting for GPS fix. Make sure Location is enabled."
                }
                return@launch
            }
            handleLiveGpsUpdate(appCtx, point)
        }
    }

    fun updateCurrentLocation(point: GeoPoint, localityLabel: String) {
        originFollowsGps = false
        _usingPuneOverride.value = false
        applyLiveLocation(point, localityLabel)
    }

    /** Switches the active location to central Pune. */
    fun usePuneLocation() {
        liveLocationJob?.cancel()
        liveLocationJob = null
        originFollowsGps = false
        _usingPuneOverride.value = true
        lastGeocodedPoint = LiveLocationHelper.PUNE_DEFAULT_POINT
        applyLiveLocation(
            point = LiveLocationHelper.PUNE_DEFAULT_POINT,
            localityLabel = LiveLocationHelper.PUNE_DEFAULT_LABEL,
        )
        _bannerMessage.value = "Switched to Pune & PCMC — tap GPS anytime for live device location."
    }

    private fun applyLiveLocation(point: GeoPoint, localityLabel: String) {
        placeProvider.biasLocation = point
        _currentLocation.value = point
        _currentLocality.value = localityLabel
        _locationStatus.value = LocationStatus.LIVE_GPS
        _routeState.update { it.copy(originPoint = point, originLabel = localityLabel) }
        viewModelScope.launch {
            preferences.setLastLocality(localityLabel)
        }
        lastStationFetchPoint = point
        refreshRealStations(point)
    }

    private fun mergeWithPuneHubs(
        liveStations: List<ChargingStation>,
        referencePoint: GeoPoint?,
    ): List<ChargingStation> {
        val dedupedSeed = PuneStationsSeed.stations.filter { seed ->
            liveStations.none { live ->
                EvRouteEngine.haversineKm(live.location, seed.location) < 0.25
            }
        }
        val combined = liveStations + dedupedSeed
        return if (referencePoint != null) {
            combined
                .map { it.copy(distanceKm = EvRouteEngine.haversineKm(referencePoint, it.location)) }
                .sortedBy { it.distanceKm }
        } else {
            combined
        }
    }

    fun refreshRealStations(centerOverride: GeoPoint? = null) {
        val center = centerOverride ?: _currentLocation.value ?: _routeState.value.originPoint
        if (center == null) {
            _bannerMessage.value = "Enable GPS for live distances — showing Pune & PCMC hubs."
            return
        }
        stationsJob?.cancel()
        stationsJob = viewModelScope.launch {
            _isLoadingStations.value = true
            try {
            val realStations = RealOsmDataService.fetchNearbyEvStations(center, radiusMeters = 15000)
                val inPune = LiveLocationHelper.isInPuneOrPcmc(center)
                _stations.value = when {
                    inPune -> mergeWithPuneHubs(realStations, center)
                    realStations.isNotEmpty() -> realStations
                        .map { it.copy(distanceKm = EvRouteEngine.haversineKm(center, it.location)) }
                        .sortedBy { it.distanceKm }
                    else -> mergeWithPuneHubs(emptyList(), center)
                }
                if (realStations.isEmpty()) {
                    _bannerMessage.value = "No live OSM chargers nearby — showing Pune hubs"
                } else if (_routeState.value.destinationPoint != null) {
                    reEvaluateLocalPlans(activeVehicle())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _bannerMessage.value = "Offline — showing saved Pune hubs"
            } finally {
                _isLoadingStations.value = false
            }
        }
    }

    fun recordStationViewed(stationId: String) {
        viewModelScope.launch {
            cacheDao.recordRecentStation(RecentStationEntity(stationId, System.currentTimeMillis()))
        }
    }

    fun setQuickDestination(suggestion: PlaceSuggestion) {
        val targetPoint = suggestion.location ?: return
        _routeState.update {
            it.copy(
                destinationLabel = suggestion.primaryText,
                destinationPoint = targetPoint,
                forcedStopIds = emptySet(),
                excludedStopIds = emptySet(),
                showSearchSheet = false,
                searchQuery = "",
            )
        }
        calculateRoutes()
    }

    fun openPlaceSearch(forOrigin: Boolean) {
        sessionToken = UUID.randomUUID().toString()
        _routeState.update {
            it.copy(
                showSearchSheet = true,
                searchingOrigin = forOrigin,
                searchQuery = "",
                suggestions = emptyList(),
            )
        }
    }

    fun closePlaceSearch() {
        _routeState.update { it.copy(showSearchSheet = false) }
    }

    fun onSearchQueryChanged(query: String) {
        _routeState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(400) // Cost-saving debounce for Places API
            val results = placeProvider.searchPlaces(query, sessionToken)
            _routeState.update { it.copy(suggestions = results) }
        }
    }

    fun onSuggestionSelected(suggestion: PlaceSuggestion) {
        viewModelScope.launch {
            val resolved = suggestion.location ?: placeProvider.resolvePlace(suggestion, sessionToken)
            if (resolved == null) {
                _bannerMessage.value = "Could not resolve location coordinates. Try another search."
                return@launch
            }
            sessionToken = UUID.randomUUID().toString()
            val wasOrigin = _routeState.value.searchingOrigin
            _routeState.update {
                if (wasOrigin) {
                    it.copy(originLabel = suggestion.primaryText, originPoint = resolved, showSearchSheet = false, searchQuery = "")
                } else {
                    it.copy(
                        destinationLabel = suggestion.primaryText,
                        destinationPoint = resolved,
                        forcedStopIds = emptySet(),
                        excludedStopIds = emptySet(),
                        showSearchSheet = false,
                        searchQuery = "",
                    )
                }
            }
            if (wasOrigin) {
                originFollowsGps = false
                placeProvider.biasLocation = resolved
                lastStationFetchPoint = resolved
                refreshRealStations(resolved)
            }
            calculateRoutes()
        }
    }

    fun swapOriginDestination() {
        _routeState.update {
            it.copy(
                originLabel = it.destinationLabel,
                originPoint = it.destinationPoint,
                destinationLabel = it.originLabel,
                destinationPoint = it.originPoint,
                forcedStopIds = emptySet(),
                excludedStopIds = emptySet(),
            )
        }
        calculateRoutes()
    }

    fun toggleMapMode() {
        _routeState.update { it.copy(mapMode = !it.mapMode) }
    }

    fun updateSocPercent(soc: Int) {
        val clamped = soc.coerceIn(5, 100)
        _routeState.update { it.copy(socPercent = clamped) }
        reEvaluateLocalPlans(activeVehicle())
    }

    fun persistVehicleSoc(vehicleId: String, soc: Int) {
        if (isGuestMode) {
            _localVehicles.update { list ->
                list.map { if (it.id == vehicleId) it.copy(currentSocPercent = soc.coerceIn(0, 100)) else it }
            }
            return
        }
        viewModelScope.launch {
            firestoreRepo.updateVehicleSoc(vehicleId, soc)
        }
    }

    fun updateMinArrivalSoc(soc: Int) {
        val clamped = soc.coerceIn(5, 50)
        _routeState.update { it.copy(minArrivalSoc = clamped) }
        reEvaluateLocalPlans(activeVehicle())
        viewModelScope.launch {
            preferences.setDefaultMinSoc(clamped)
            if (!isGuestMode) {
                firestoreRepo.updateProfilePreferences(clamped, _routeState.value.preferredSpeed)
            }
        }
    }

    fun updatePreferredSpeed(speed: PreferredSpeed) {
        _routeState.update { it.copy(preferredSpeed = speed) }
        reEvaluateLocalPlans(activeVehicle())
        if (isGuestMode) return
        viewModelScope.launch {
            firestoreRepo.updateProfilePreferences(_routeState.value.minArrivalSoc, speed)
        }
    }

    fun selectRoute(routeId: String) {
        _routeState.update { it.copy(selectedRouteId = routeId) }
    }

    fun addStopToRoute(stationId: String) {
        _routeState.update {
            it.copy(
                forcedStopIds = it.forcedStopIds + stationId,
                excludedStopIds = it.excludedStopIds - stationId,
            )
        }
        reEvaluateLocalPlans(activeVehicle())
        _bannerMessage.value = "Charging stop added. Route estimates updated."
    }

    fun removeStopFromRoute(stationId: String) {
        _routeState.update {
            it.copy(
                forcedStopIds = it.forcedStopIds - stationId,
                excludedStopIds = it.excludedStopIds + stationId,
            )
        }
        reEvaluateLocalPlans(activeVehicle())
        _bannerMessage.value = "Charging stop removed. Recalculated arrival battery."
    }

    fun calculateRoutes() {
        val state = _routeState.value
        val origin = state.originPoint ?: return
        val destination = state.destinationPoint ?: return
        viewModelScope.launch {
            _routeState.update { it.copy(isLoadingRoute = true, errorMessage = null) }
            try {
                val result = routeProvider.computeRoutes(
                    origin = origin,
                    destination = destination,
                    originLabel = state.originLabel.ifBlank { "Origin" },
                    destinationLabel = state.destinationLabel.ifBlank { "Destination" },
                )
                val ev = activeVehicle()
                val plans = EvRouteEngine.evaluateRoutes(
                    rawRoutes = result.routes,
                    stations = _stations.value,
                    vehicle = ev,
                    startSocPercent = state.socPercent,
                    minArrivalSocPercent = state.minArrivalSoc,
                    preferredSpeed = state.preferredSpeed,
                    forcedStopIds = state.forcedStopIds,
                    excludedStopIds = state.excludedStopIds,
                )
                _routeState.update {
                    it.copy(
                        rawRoutes = result.routes,
                        plans = plans,
                        selectedRouteId = plans.firstOrNull()?.routeId ?: "",
                        isLoadingRoute = false,
                        isLiveApi = result.isLiveApi,
                        statusNotice = result.statusNotice,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _routeState.update {
                    it.copy(
                        isLoadingRoute = false,
                        errorMessage = e.localizedMessage ?: "Failed to compute EV routes",
                    )
                }
            }
        }
    }

    private fun reEvaluateLocalPlans(vehicle: EvVehicle) {
        val state = _routeState.value
        if (state.rawRoutes.isEmpty()) return
        val plans = EvRouteEngine.evaluateRoutes(
            rawRoutes = state.rawRoutes,
            stations = _stations.value,
            vehicle = vehicle,
            startSocPercent = state.socPercent,
            minArrivalSocPercent = state.minArrivalSoc,
            preferredSpeed = state.preferredSpeed,
            forcedStopIds = state.forcedStopIds,
            excludedStopIds = state.excludedStopIds,
        )
        _routeState.update {
            it.copy(
                plans = plans,
                selectedRouteId = if (plans.any { p -> p.routeId == it.selectedRouteId }) it.selectedRouteId else plans.firstOrNull()?.routeId ?: "",
            )
        }
    }

    // ---- Favourites ----
    fun toggleFavourite(station: ChargingStation) {
        val favs = (favouritesState.value as? UiState.Success)?.data.orEmpty()
        val isFav = favs.any { it.stationId == station.id }
        if (isGuestMode) {
            _localFavourites.update { list ->
                if (isFav) {
                    list.filterNot { it.stationId == station.id }
                } else {
                    list + FavouriteStation(
                        id = station.id,
                        userId = "guest",
                        stationId = station.id,
                        name = station.name,
                        operator = station.operator,
                        locality = station.locality,
                        maxPowerKw = station.maxPowerKw,
                        pricePerKwh = station.minPricePerKwh,
                    )
                }
            }
            _bannerMessage.value = if (isFav) "Removed" else "Saved ${station.name}"
            return
        }
        viewModelScope.launch {
            firestoreRepo.toggleFavourite(station, isFav)
                .onSuccess {
                    _bannerMessage.value = if (isFav) "Removed" else "Saved ${station.name}"
                }
                .onFailure {
                    _bannerMessage.value = "Could not update favourite"
                }
        }
    }

    // ---- Vehicles Garage CRUD ----
    fun selectActiveVehicle(vehicle: EvVehicle) {
        val list = (vehiclesState.value as? UiState.Success)?.data.orEmpty()
        if (isGuestMode) {
            _localVehicles.update { items ->
                items.map { it.copy(active = it.id == vehicle.id) }
            }
            _routeState.update { it.copy(socPercent = vehicle.currentSocPercent) }
            reEvaluateLocalPlans(vehicle.copy(active = true))
            return
        }
        viewModelScope.launch {
            firestoreRepo.setActiveVehicle(vehicle.id, list.map { it.id })
                .onSuccess {
                    _routeState.update { it.copy(socPercent = vehicle.currentSocPercent) }
                    reEvaluateLocalPlans(vehicle)
                }
                .onFailure { _bannerMessage.value = "Failed to switch EV" }
        }
    }

    fun addVehicle(
        name: String,
        make: String,
        capacityKwh: Double,
        efficiencyKmPerKwh: Double,
        maxDcPowerKw: Double,
        connectorType: ConnectorType,
        currentSoc: Int,
        vehicleType: com.example.domain.model.VehicleType = com.example.domain.model.VehicleType.CAR,
    ) {
        if (isGuestMode) {
            val id = "ev_${UUID.randomUUID().toString().take(8)}"
            _localVehicles.update { list ->
                list + EvVehicle(
                    id = id,
                    userId = "guest",
                    name = name,
                    make = make,
                    batteryCapacityKwh = capacityKwh,
                    efficiencyKmPerKwh = efficiencyKmPerKwh,
                    maxDcPowerKw = maxDcPowerKw,
                    connectorType = connectorType.name,
                    currentSocPercent = currentSoc.coerceIn(0, 100),
                    active = false,
                    starterPreset = false,
                    vehicleType = vehicleType.name,
                )
            }
            _bannerMessage.value = "Added $name"
            return
        }
        viewModelScope.launch {
            firestoreRepo.addVehicle(
                name = name,
                make = make,
                batteryCapacityKwh = capacityKwh,
                efficiencyKmPerKwh = efficiencyKmPerKwh,
                maxDcPowerKw = maxDcPowerKw,
                connectorType = connectorType,
                currentSocPercent = currentSoc,
                vehicleType = vehicleType,
                setActive = false,
            ).onSuccess {
                _bannerMessage.value = "Added $name"
            }.onFailure {
                _bannerMessage.value = "Could not add vehicle"
            }
        }
    }

    val signInVehicleSelected: StateFlow<Boolean?> = if (uid.isNullOrBlank()) {
        MutableStateFlow(true)
    } else {
        preferences.isVehicleSelectedForUid(uid)
            .map<Boolean, Boolean?> { it }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    }

    fun completeSignInVehicleSelection(
        chosen: EvVehicle,
        socPercent: Int,
        onComplete: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        val clampedSoc = socPercent.coerceIn(5, 100)
        val userId = uid
        if (userId.isNullOrBlank()) {
            _routeState.update { it.copy(socPercent = clampedSoc) }
            onComplete()
            return
        }
        viewModelScope.launch {
            try {
                // Ensure profile and starter vehicles exist before activating/adding
                firestoreRepo.ensureUserBootstrapped()
                val existingList = (vehiclesState.value as? UiState.Success)?.data.orEmpty()
                    .ifEmpty {
                        StarterEvsSeed.starterVehicles(userId).map { (id, v) -> v.copy(id = id) }
                    }
                val match = existingList.firstOrNull {
                    it.id == chosen.id || it.name.equals(chosen.name, ignoreCase = true)
                }
                val allIds = existingList.map { it.id }.distinct()
                val activeVehicleResult: EvVehicle
                if (match != null && !chosen.id.startsWith("custom_onboarding_")) {
                    firestoreRepo.setActiveVehicle(match.id, allIds)
                        .onFailure { throw it }
                    firestoreRepo.updateVehicleSoc(match.id, clampedSoc)
                    activeVehicleResult = match.copy(active = true, currentSocPercent = clampedSoc)
                } else {
                    val newId = firestoreRepo.addVehicle(
                        name = chosen.name,
                        make = chosen.make,
                        batteryCapacityKwh = chosen.batteryCapacityKwh,
                        efficiencyKmPerKwh = chosen.efficiencyKmPerKwh,
                        maxDcPowerKw = chosen.maxDcPowerKw,
                        connectorType = chosen.connectorEnum(),
                        currentSocPercent = clampedSoc,
                        vehicleType = chosen.vehicleTypeEnum(),
                        setActive = true,
                        allExistingIds = allIds,
                    ).getOrThrow()
                    activeVehicleResult = chosen.copy(
                        id = newId,
                        userId = userId,
                        active = true,
                        currentSocPercent = clampedSoc,
                    )
                }
                _routeState.update { it.copy(socPercent = clampedSoc) }
                reEvaluateLocalPlans(activeVehicleResult)
                preferences.markVehicleSelectedForUid(userId)
                onComplete()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Could not save your vehicle")
            }
        }
    }

    suspend fun clearSignInVehicleSelectionFlag() {
        val userId = uid ?: return
        preferences.clearVehicleSelectedForUid(userId)
    }

    fun deleteVehicle(vehicleId: String) {
        val list = (vehiclesState.value as? UiState.Success)?.data.orEmpty()
        if (list.size <= 1) {
            _bannerMessage.value = "Keep at least one EV"
            return
        }
        if (isGuestMode) {
            _localVehicles.update { items -> items.filterNot { it.id == vehicleId } }
            _bannerMessage.value = "Vehicle removed"
            return
        }
        viewModelScope.launch {
            firestoreRepo.deleteVehicle(vehicleId)
                .onSuccess { _bannerMessage.value = "Vehicle removed" }
                .onFailure { _bannerMessage.value = "Could not delete vehicle" }
        }
    }

    // ---- Demo Charging Session Cockpit ----
    fun setChargingLimitEnabled(enabled: Boolean) {
        _chargingState.update { it.copy(chargingLimitEnabled = enabled) }
    }

    fun setTargetSocPercent(target: Int) {
        _chargingState.update { it.copy(targetSocPercent = target.coerceIn(50, 100)) }
    }

    fun startDemoCharging(station: ChargingStation, connectorType: ConnectorType) {
        if (_chargingState.value.isActive) return
        val ev = activeVehicle()
        val connector = station.connectors.firstOrNull { it.type == connectorType }
            ?: station.connectors.firstOrNull()
        val peakKw = min(ev.maxDcPowerKw, connector?.maxPowerKw ?: 50.0).coerceAtLeast(7.4)
        val tariff = connector?.pricePerKwhInr ?: 19.0
        val startSoc = _routeState.value.socPercent.coerceIn(10, 88)
        val prevLimitEnabled = _chargingState.value.chargingLimitEnabled
        val prevTarget = _chargingState.value.targetSocPercent

        _chargingState.value = ActiveChargingUiState(
            isActive = true,
            station = station,
            vehicleName = ev.name,
            vehicleId = ev.id,
            connectorType = connector?.type ?: connectorType,
            startSocPercent = startSoc,
            currentSocPercent = startSoc.toDouble(),
            targetSocPercent = prevTarget.coerceAtLeast(startSoc + 5).coerceAtMost(100),
            chargingLimitEnabled = prevLimitEnabled,
            currentPowerKw = peakKw * 0.92,
            avgPowerKw = peakKw * 0.92,
            tariffPerKwh = tariff,
            statusMessage = "Charging session active",
            powerHistory = listOf((peakKw * 0.7f).toFloat(), (peakKw * 0.92f).toFloat()),
            completedSaved = false,
        )

        if (!isGuestMode) {
            viewModelScope.launch {
                val createdId = firestoreRepo.startDemoSession(
                    vehicleId = ev.id,
                    vehicleName = ev.name,
                    station = station,
                    connectorType = connector?.type ?: connectorType,
                    startSocPercent = startSoc,
                    initialPowerKw = peakKw * 0.92,
                ).getOrNull()
                _chargingState.update { it.copy(sessionId = createdId, statusMessage = "Charging session active") }
            }
        } else {
            val localId = "sess_${UUID.randomUUID().toString().take(8)}"
            _chargingState.update { it.copy(sessionId = localId) }
        }

        chargingJob?.cancel()
        chargingJob = viewModelScope.launch {
            var tick = 0
            while (_chargingState.value.isActive) {
                val cap = if (_chargingState.value.chargingLimitEnabled) {
                    _chargingState.value.targetSocPercent.toDouble()
                } else 98.0
                if (_chargingState.value.currentSocPercent >= cap) break

                delay(1000)
                tick++
                val s = _chargingState.value
                val taperFactor = when {
                    s.currentSocPercent < 55 -> 0.98
                    s.currentSocPercent < 75 -> 0.84
                    s.currentSocPercent < 85 -> 0.56
                    else -> 0.34
                }
                val livePower = (peakKw * taperFactor).coerceAtLeast(10.0)
                val addedKwh = (livePower / peakKw) * 0.42
                val newEnergy = s.energyDeliveredKwh + addedKwh
                val newSoc = (s.startSocPercent + (newEnergy / ev.batteryCapacityKwh) * 100.0).coerceAtMost(cap)
                val newAvg = ((s.avgPowerKw * tick) + livePower) / (tick + 1)
                val newCost = newEnergy * s.tariffPerKwh
                val hist = (s.powerHistory + livePower.toFloat()).takeLast(24)

                _chargingState.update {
                    it.copy(
                        currentSocPercent = newSoc,
                        energyDeliveredKwh = newEnergy,
                        currentPowerKw = livePower,
                        avgPowerKw = newAvg,
                        elapsedSeconds = tick * 18,
                        estimatedCostInr = newCost,
                        powerHistory = hist,
                    )
                }
            }
            if (_chargingState.value.isActive) {
                stopDemoCharging()
            }
        }
    }

    fun stopDemoCharging() {
        chargingJob?.cancel()
        val s = _chargingState.value
        if (!s.isActive && s.completedSaved) return
        val finalSoc = s.currentSocPercent.toInt().coerceIn(s.startSocPercent, 100)
        _chargingState.update {
            it.copy(
                isActive = false,
                currentPowerKw = 0.0,
                statusMessage = "Session saved",
                completedSaved = true,
            )
        }
        _routeState.update { it.copy(socPercent = finalSoc) }

        if (isGuestMode) {
            val stn = s.station
            if (stn != null) {
                val rec = ChargingSessionRecord(
                    id = s.sessionId ?: "sess_${UUID.randomUUID().toString().take(8)}",
                    userId = "guest",
                    vehicleId = s.vehicleId,
                    vehicleName = s.vehicleName,
                    stationId = stn.id,
                    stationName = stn.name,
                    locality = stn.locality,
                    connectorType = s.connectorType.name,
                    startSocPercent = s.startSocPercent,
                    endSocPercent = finalSoc,
                    energyKwh = s.energyDeliveredKwh,
                    avgPowerKw = s.avgPowerKw,
                    durationSeconds = s.elapsedSeconds,
                    estimatedCostInr = s.estimatedCostInr,
                    demoSession = true,
                    status = "COMPLETED",
                )
                _localSessions.update { list -> listOf(rec) + list }
            }
            if (s.vehicleId.isNotBlank()) {
                _localVehicles.update { list ->
                    list.map { if (it.id == s.vehicleId) it.copy(currentSocPercent = finalSoc) else it }
                }
            }
            return
        }

        val sid = s.sessionId
        if (sid != null) {
            viewModelScope.launch {
                firestoreRepo.finalizeDemoSession(
                    sessionId = sid,
                    endSocPercent = finalSoc,
                    energyKwh = s.energyDeliveredKwh,
                    avgPowerKw = s.avgPowerKw,
                    durationSeconds = s.elapsedSeconds,
                    estimatedCostInr = s.estimatedCostInr,
                )
            }
        }
        if (s.vehicleId.isNotBlank()) {
            viewModelScope.launch {
                firestoreRepo.updateVehicleSoc(s.vehicleId, finalSoc)
            }
        }
    }

    // ---- Booking & Demo UPI ----
    fun submitDemoBooking(
        station: ChargingStation,
        connectorType: ConnectorType,
        slotLabel: String,
        estimatedKwh: Double,
        upiId: String,
    ) {
        val price = station.connectors.firstOrNull { it.type == connectorType }?.pricePerKwhInr
            ?: station.minPricePerKwh
        val amount = estimatedKwh * price
        viewModelScope.launch {
            _bookingState.update { it.copy(isProcessing = true, errorMessage = null) }
            val payRes = paymentProvider.simulateUpiPayment(amount, upiId)
            if (payRes.isFailure) {
                _bookingState.update {
                    it.copy(isProcessing = false, errorMessage = payRes.exceptionOrNull()?.message ?: "Invalid UPI ID")
                }
                return@launch
            }
            if (isGuestMode) {
                val id = "bk_${UUID.randomUUID().toString().take(8)}"
                val inv = "NV-INV-${(1000..9999).random()}"
                val record = BookingRecord(
                    id = id,
                    userId = "guest",
                    stationId = station.id,
                    stationName = station.name,
                    locality = station.locality,
                    operator = station.operator,
                    connectorType = connectorType.name,
                    slotLabel = slotLabel,
                    estimatedKwh = estimatedKwh,
                    pricePerKwh = price,
                    totalCostInr = amount,
                    upiRef = payRes.getOrDefault("UPI-NEXVOLT"),
                    invoiceNumber = inv,
                    demoPayment = true,
                    status = "CONFIRMED",
                )
                _localBookings.update { list -> listOf(record) + list }
                _bookingState.update { it.copy(isProcessing = false, latestBooking = record) }
                _bannerMessage.value = "Slot booking confirmed"
                return@launch
            }
            val bookingRes = firestoreRepo.createDemoBooking(
                station = station,
                connectorType = connectorType,
                slotLabel = slotLabel,
                estimatedKwh = estimatedKwh,
                pricePerKwh = price,
                upiId = upiId,
            )
            bookingRes
                .onSuccess { record ->
                    _bookingState.update { it.copy(isProcessing = false, latestBooking = record) }
                    _bannerMessage.value = "Slot booking confirmed"
                }
                .onFailure { err ->
                    _bookingState.update {
                        it.copy(isProcessing = false, errorMessage = err.localizedMessage ?: "Failed to save booking")
                    }
                }
        }
    }

    fun cancelBooking(bookingId: String) {
        if (isGuestMode) {
            _localBookings.update { list ->
                list.map { if (it.id == bookingId) it.copy(status = "CANCELLED") else it }
            }
            _bannerMessage.value = "Booking cancelled"
            return
        }
        viewModelScope.launch {
            firestoreRepo.cancelBooking(bookingId)
                .onSuccess { _bannerMessage.value = "Booking cancelled" }
                .onFailure { _bannerMessage.value = "Could not cancel" }
        }
    }

    fun clearLatestBooking() {
        _bookingState.update { it.copy(latestBooking = null, errorMessage = null) }
    }

    override fun onCleared() {
        chargingJob?.cancel()
        searchJob?.cancel()
        stationsJob?.cancel()
        liveLocationJob?.cancel()
        availabilityJob?.cancel()
        super.onCleared()
    }
}
