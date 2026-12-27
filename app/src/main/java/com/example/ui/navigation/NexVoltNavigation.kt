package com.example.ui.navigation

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.EvStation
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.NexVoltApp
import com.example.data.remote.LiveLocationHelper
import com.example.data.remote.VoltAiContextSnapshot
import com.example.data.seed.StarterEvsSeed
import com.example.domain.model.UiState
import com.example.ui.auth.NexVoltAuthOnboardingScreen
import com.example.ui.auth.VehicleSelectionScreen
import com.example.ui.screens.BookingPaymentScreen
import com.example.ui.screens.ChargingSessionScreen
import com.example.ui.screens.DiscoveryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LeafletDirectionsScreen
import com.example.ui.screens.ProfileGarageScreen
import com.example.ui.screens.RouteDetailsScreen
import com.example.ui.screens.RoutePlannerScreen
import com.example.data.bluetooth.BtConnectionState
import com.example.ui.components.BluetoothVehicleSheet
import com.example.ui.screens.StationDetailsScreen
import com.example.ui.screens.TripCostEstimatorScreen
import com.example.ui.screens.VoltAiScreen
import com.example.ui.theme.DeepEmerald
import com.example.ui.theme.ElectricGreen
import com.example.ui.theme.ElectricGreenSoft
import com.example.ui.theme.ForestCanopy
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.OnDarkMuted
import com.example.ui.theme.OnDarkPrimary
import com.example.viewmodel.NexVoltMainViewModel
import com.example.viewmodel.VoltAiViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

object NexVoltRoutes {
    const val HOME = "home"
    const val PLANNER = "planner"
    const val DISCOVERY = "discovery"
    const val CHARGE = "charge"
    const val PROFILE = "profile"
    const val ROUTE_DETAILS = "route_details"
    const val STATION_DETAILS = "station_details/{stationId}"
    const val DIRECTIONS = "directions/{stationId}"
    const val BOOKING = "booking/{stationId}"
    const val AI = "volt_ai"
    const val COST_ESTIMATOR = "trip_cost_estimator?distanceKm={distanceKm}"

    fun stationDetails(id: String) = "station_details/$id"
    fun directions(id: String) = "directions/$id"
    fun booking(stationId: String) = "booking/$stationId"
    fun costEstimator(distanceKm: Double? = null): String =
        if (distanceKm != null) "trip_cost_estimator?distanceKm=${"%.1f".format(java.util.Locale.US, distanceKm)}"
        else "trip_cost_estimator?distanceKm=-1"
}

private data class BottomTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val mainTabs = listOf(
    BottomTab(NexVoltRoutes.HOME, "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    BottomTab(NexVoltRoutes.PLANNER, "Map", Icons.Rounded.Route, Icons.Outlined.Route),
    BottomTab(NexVoltRoutes.DISCOVERY, "Stations", Icons.Rounded.EvStation, Icons.Outlined.EvStation),
    BottomTab(NexVoltRoutes.CHARGE, "Charge", Icons.Rounded.Bolt, Icons.Outlined.Bolt),
    BottomTab(NexVoltRoutes.PROFILE, "Profile", Icons.Rounded.Person, Icons.Outlined.Person),
)

@Composable
fun NexVoltAppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val signedInUser = currentUser
    if (signedInUser == null) {
        NexVoltAuthOnboardingScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            },
        )
    } else {
        key(signedInUser.uid) {
            AuthenticatedNexVoltShell(
                currentUserId = signedInUser.uid,
                onSignedInFromGuest = {
                    currentUser = Firebase.auth.currentUser
                },
            )
        }
    }
}

@Composable
private fun AuthenticatedNexVoltShell(
    currentUserId: String?,
    onSignedInFromGuest: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as NexVoltApp
    val container = app.container
    val vmKey = currentUserId ?: "guest"

    val vm: NexVoltMainViewModel = viewModel(
        key = vmKey,
        factory = viewModelFactory {
            initializer {
                NexVoltMainViewModel(
                    uid = currentUserId,
                    firestoreRepo = container.firestoreRepository,
                    stationRepo = container.stationRepository,
                    routeProvider = container.routeProvider,
                    placeProvider = container.placeSearchProvider,
                    paymentProvider = container.paymentProvider,
                    cacheDao = container.database.cacheDao(),
                    preferences = container.preferences,
                )
            }
        }
    )
    val aiVm: VoltAiViewModel = viewModel(key = "volt_ai_$vmKey")

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: NexVoltRoutes.HOME
    val isTopLevel = mainTabs.any { it.route == currentRoute }
    val onDarkTab = false

    val snackbarHostState = remember { SnackbarHostState() }
    val banner by vm.bannerMessage.collectAsStateWithLifecycle()

    LaunchedEffect(banner) {
        banner?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearBanner()
        }
    }

    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val vehiclesState by vm.vehiclesState.collectAsStateWithLifecycle()
    val favsState by vm.favouritesState.collectAsStateWithLifecycle()
    val sessionsState by vm.sessionsState.collectAsStateWithLifecycle()
    val bookingsState by vm.bookingsState.collectAsStateWithLifecycle()
    val recentIds by vm.recentStationIds.collectAsStateWithLifecycle()
    val stations by vm.stations.collectAsStateWithLifecycle()
    val isLoadingStations by vm.isLoadingStations.collectAsStateWithLifecycle()
    val locationStatus by vm.locationStatus.collectAsStateWithLifecycle()
    val currentLocation by vm.currentLocation.collectAsStateWithLifecycle()
    val currentBearing by vm.currentBearing.collectAsStateWithLifecycle()
    val locality by vm.currentLocality.collectAsStateWithLifecycle()
    val routeState by vm.routeState.collectAsStateWithLifecycle()
    val chargingState by vm.chargingState.collectAsStateWithLifecycle()
    val bookingState by vm.bookingState.collectAsStateWithLifecycle()
    val isOutsidePune by vm.isOutsidePune.collectAsStateWithLifecycle()
    val usingPuneOverride by vm.usingPuneOverride.collectAsStateWithLifecycle()
    val aiMessages by aiVm.messages.collectAsStateWithLifecycle()
    val aiChatStatus by aiVm.chatStatus.collectAsStateWithLifecycle()
    val aiPickState by aiVm.pickState.collectAsStateWithLifecycle()
    val btState by container.bluetoothManager.state.collectAsStateWithLifecycle()
    var showBluetoothSheet by remember { mutableStateOf(false) }
    val signInVehicleSelected by vm.signInVehicleSelected.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPromptedLocation by remember { mutableStateOf(false) }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            vm.startLiveLocationTracking(context)
            vm.fetchRealLocationAndStations(context)
        } else {
            vm.markLocationPermissionNeeded()
        }
    }

    fun requestRealLocation() {
        if (LiveLocationHelper.hasLocationPermission(context)) {
            vm.fetchRealLocationAndStations(context)
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                )
            )
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && LiveLocationHelper.hasLocationPermission(context)) {
                vm.startLiveLocationTracking(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(signInVehicleSelected) {
        if (signInVehicleSelected != true) return@LaunchedEffect
        if (LiveLocationHelper.hasLocationPermission(context)) {
            vm.startLiveLocationTracking(context)
            vm.fetchRealLocationAndStations(context)
        } else if (!hasPromptedLocation) {
            hasPromptedLocation = true
            vm.markLocationPermissionNeeded()
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                )
            )
        }
    }

    val profile = (profileState as? UiState.Success)?.data
    val vehicles = (vehiclesState as? UiState.Success)?.data.orEmpty().ifEmpty {
        listOf(StarterEvsSeed.defaultLocalVehicle)
    }
    val activeVehicle = vehicles.firstOrNull { it.active } ?: vehicles.first()
    val favourites = (favsState as? UiState.Success)?.data.orEmpty()
    val favIds = favourites.map { it.stationId }.toSet()
    val sessions = (sessionsState as? UiState.Success)?.data.orEmpty()
    val bookings = (bookingsState as? UiState.Success)?.data.orEmpty()

    fun navigateTab(route: String) {
        navController.navigate(route) {
            popUpTo(NexVoltRoutes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    AnimatedContent(
        targetState = signInVehicleSelected,
        transitionSpec = {
            fadeIn(tween(300)) togetherWith fadeOut(tween(220))
        },
        label = "post_signin_vehicle_gate",
    ) { vehiclePicked ->
        when (vehiclePicked) {
            null -> {
                Box(modifier = Modifier.fillMaxSize().background(ForestDeep))
            }
            false -> {
                val garageList = (vehiclesState as? UiState.Success)?.data.orEmpty()
                VehicleSelectionScreen(
                    userName = profile?.displayName ?: Firebase.auth.currentUser?.displayName,
                    garageVehicles = garageList,
                    onConfirmVehicle = { chosen, soc, onDone, onError ->
                        vm.completeSignInVehicleSelection(
                            chosen = chosen,
                            socPercent = soc,
                            onComplete = onDone,
                            onError = onError,
                        )
                    },
                )
            }
            true -> BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = if (onDarkTab) ForestDeep else MaterialTheme.colorScheme.background,
            bottomBar = {
                if (isTopLevel && !useRail) {
                    NavigationBar(
                        containerColor = if (onDarkTab) ForestCanopy else MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp,
                    ) {
                        mainTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = if (onDarkTab) ForestDeep else DeepEmerald,
                                    selectedTextColor = if (onDarkTab) ElectricGreen else DeepEmerald,
                                    indicatorColor = if (onDarkTab) ElectricGreen else ElectricGreenSoft,
                                    unselectedIconColor = if (onDarkTab) OnDarkMuted else MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = if (onDarkTab) OnDarkMuted else MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize()) {
                if (isTopLevel && useRail) {
                    NavigationRail(
                        containerColor = if (onDarkTab) ForestCanopy else MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        mainTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    val navEasing = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
                    NavHost(
                        navController = navController,
                        startDestination = NexVoltRoutes.HOME,
                        enterTransition = {
                            val targetRoute = targetState.destination.route
                            val isTab = mainTabs.any { it.route == targetRoute }
                            if (isTab) {
                                fadeIn(tween(240, easing = navEasing)) +
                                    scaleIn(initialScale = 0.985f, animationSpec = tween(260, easing = navEasing))
                            } else {
                                slideInHorizontally(tween(300, easing = navEasing)) { it / 8 } +
                                    fadeIn(tween(260, easing = navEasing))
                            }
                        },
                        exitTransition = {
                            val targetRoute = targetState.destination.route
                            val isTab = mainTabs.any { it.route == targetRoute }
                            if (isTab) {
                                fadeOut(tween(180, easing = navEasing))
                            } else {
                                slideOutHorizontally(tween(260, easing = navEasing)) { -it / 10 } +
                                    fadeOut(tween(200, easing = navEasing))
                            }
                        },
                        popEnterTransition = {
                            slideInHorizontally(tween(280, easing = navEasing)) { -it / 10 } +
                                fadeIn(tween(240, easing = navEasing))
                        },
                        popExitTransition = {
                            slideOutHorizontally(tween(260, easing = navEasing)) { it / 8 } +
                                fadeOut(tween(200, easing = navEasing)) +
                                scaleOut(targetScale = 0.98f, animationSpec = tween(240, easing = navEasing))
                        },
                    ) {
                        composable(NexVoltRoutes.HOME) {
                            HomeScreen(
                                profile = profile,
                                activeVehicle = activeVehicle,
                                socPercent = routeState.socPercent,
                                currentLocality = locality,
                                locationStatus = locationStatus,
                                isLoadingStations = isLoadingStations,
                                stations = stations,
                                favourites = favourites,
                                recentStationIds = recentIds,
                                sessions = sessions,
                                activeChargingInProgress = chargingState.isActive,
                                onRequestLocation = { requestRealLocation() },
                                onSearchDestinationClick = {
                                    navigateTab(NexVoltRoutes.PLANNER)
                                    vm.openPlaceSearch(forOrigin = false)
                                },
                                onPlanRouteClick = { navigateTab(NexVoltRoutes.PLANNER) },
                                onQuickDestinationClick = { dest ->
                                    vm.setQuickDestination(dest)
                                    navigateTab(NexVoltRoutes.PLANNER)
                                },
                                onStationClick = { id ->
                                    vm.recordStationViewed(id)
                                    navController.navigate(NexVoltRoutes.stationDetails(id))
                                },
                                onFavouriteToggle = { vm.toggleFavourite(it) },
                                onOpenDiscovery = { navigateTab(NexVoltRoutes.DISCOVERY) },
                                onOpenChargingSession = { navigateTab(NexVoltRoutes.CHARGE) },
                                onOpenProfile = { navigateTab(NexVoltRoutes.PROFILE) },
                                contentPadding = innerPadding,
                                isOutsidePune = isOutsidePune,
                                usingPuneOverride = usingPuneOverride,
                                onUsePune = { vm.usePuneLocation() },
                                onOpenVoltAi = { navController.navigate(NexVoltRoutes.AI) },
                                onOpenCostEstimator = { navController.navigate(NexVoltRoutes.costEstimator()) },
                                btConnected = btState.connectionState == BtConnectionState.CONNECTED,
                                btDeviceName = btState.connectedDevice?.name,
                                onOpenBluetooth = { showBluetoothSheet = true },
                            )
                        }

                        composable(NexVoltRoutes.PLANNER) {
                            RoutePlannerScreen(
                                state = routeState,
                                activeVehicle = activeVehicle,
                                vehicles = vehicles,
                                stations = stations,
                                favouriteIds = favIds,
                                onOpenSearch = { vm.openPlaceSearch(it) },
                                onCloseSearch = { vm.closePlaceSearch() },
                                onSearchQueryChange = { vm.onSearchQueryChanged(it) },
                                onSuggestionSelected = { vm.onSuggestionSelected(it) },
                                onSwapLocations = { vm.swapOriginDestination() },
                                onToggleMapMode = { vm.toggleMapMode() },
                                onSelectVehicle = { vm.selectActiveVehicle(it) },
                                onSocChanged = { vm.updateSocPercent(it) },
                                onSelectRoute = { vm.selectRoute(it) },
                                onOpenRouteDetails = { navController.navigate(NexVoltRoutes.ROUTE_DETAILS) },
                                onStationClick = { id ->
                                    vm.recordStationViewed(id)
                                    navController.navigate(NexVoltRoutes.stationDetails(id))
                                },
                                onOpenDirections = { id ->
                                    vm.recordStationViewed(id)
                                    navController.navigate(NexVoltRoutes.directions(id))
                                },
                                onFavouriteToggle = { vm.toggleFavourite(it) },
                                onRequestRealLocation = { requestRealLocation() },
                                locationStatus = locationStatus,
                                isOutsidePune = isOutsidePune,
                                usingPuneOverride = usingPuneOverride,
                                onUsePune = { vm.usePuneLocation() },
                                contentPadding = innerPadding,
                            )
                        }

                        composable(NexVoltRoutes.DISCOVERY) {
                            DiscoveryScreen(
                                stations = stations,
                                isLoadingStations = isLoadingStations,
                                activeVehicle = activeVehicle,
                                favouriteIds = favIds,
                                onStationClick = { id ->
                                    vm.recordStationViewed(id)
                                    navController.navigate(NexVoltRoutes.stationDetails(id))
                                },
                                onFavouriteToggle = { vm.toggleFavourite(it) },
                                onRefreshStations = {
                                    if (currentLocation == null && routeState.originPoint == null) {
                                        requestRealLocation()
                                    } else {
                                        vm.refreshRealStations()
                                    }
                                },
                                contentPadding = innerPadding,
                            )
                        }

                        composable(NexVoltRoutes.CHARGE) {
                            ChargingSessionScreen(
                                chargingState = chargingState,
                                activeVehicle = activeVehicle,
                                stations = stations,
                                onStartDemoAtStation = { stn, conn -> vm.startDemoCharging(stn, conn) },
                                onStopCharging = { vm.stopDemoCharging() },
                                onToggleChargingLimit = { vm.setChargingLimitEnabled(it) },
                                onTargetSocChanged = { vm.setTargetSocPercent(it) },
                                contentPadding = innerPadding,
                                customerName = profile?.displayName?.takeIf { it.isNotBlank() } ?: "EV Driver",
                            )
                        }

                        composable(NexVoltRoutes.PROFILE) {
                            ProfileGarageScreen(
                                profile = profile,
                                isGuestMode = currentUserId.isNullOrBlank(),
                                vehicles = vehicles,
                                favourites = favourites,
                                sessions = sessions,
                                minArrivalSoc = routeState.minArrivalSoc,
                                preferredSpeed = routeState.preferredSpeed,
                                onSelectActiveVehicle = { vm.selectActiveVehicle(it) },
                                onAddVehicle = { name, make, cap, eff, dc, conn, soc, vType ->
                                    vm.addVehicle(name, make, cap, eff, dc, conn, soc, vType)
                                },
                                onDeleteVehicle = { vm.deleteVehicle(it) },
                                onMinArrivalSocChange = { vm.updateMinArrivalSoc(it) },
                                onPreferredSpeedChange = { vm.updatePreferredSpeed(it) },
                                onStationClick = { id ->
                                    vm.recordStationViewed(id)
                                    navController.navigate(NexVoltRoutes.stationDetails(id))
                                },
                                onOpenBookings = {
                                    val firstId = stations.firstOrNull()?.id
                                    if (firstId != null) {
                                        navController.navigate(NexVoltRoutes.booking(firstId))
                                    } else {
                                        navigateTab(NexVoltRoutes.DISCOVERY)
                                    }
                                },
                                onSignedInFromGuest = onSignedInFromGuest,
                                contentPadding = innerPadding,
                                btConnected = btState.connectionState == BtConnectionState.CONNECTED,
                                btDeviceName = btState.connectedDevice?.name ?: btState.savedDeviceName,
                                onOpenBluetooth = { showBluetoothSheet = true },
                                onBeforeSignOut = { vm.clearSignInVehicleSelectionFlag() },
                            )
                        }

                        composable(NexVoltRoutes.ROUTE_DETAILS) {
                            RouteDetailsScreen(
                                plan = routeState.selectedPlan,
                                activeVehicle = activeVehicle,
                                allStations = stations,
                                originLabel = routeState.originLabel,
                                destinationLabel = routeState.destinationLabel,
                                onBack = { navController.popBackStack() },
                                onAddStop = { vm.addStopToRoute(it) },
                                onRemoveStop = { vm.removeStopFromRoute(it) },
                                onOpenStation = { id ->
                                    vm.recordStationViewed(id)
                                    navController.navigate(NexVoltRoutes.stationDetails(id))
                                },
                                onBookStation = { id -> navController.navigate(NexVoltRoutes.booking(id)) },
                                onOpenCostEstimator = { distKm ->
                                    navController.navigate(NexVoltRoutes.costEstimator(distKm))
                                },
                            )
                        }

                        composable(
                            route = NexVoltRoutes.STATION_DETAILS,
                            arguments = listOf(navArgument("stationId") { type = NavType.StringType }),
                        ) { entry ->
                            val stnId = entry.arguments?.getString("stationId")
                            val stn = stations.firstOrNull { it.id == stnId }
                            StationDetailsScreen(
                                station = stn,
                                activeVehicle = activeVehicle,
                                isFavourite = stn?.id in favIds,
                                onBack = { navController.popBackStack() },
                                onToggleFavourite = { vm.toggleFavourite(it) },
                                onBookSlot = { navController.navigate(NexVoltRoutes.booking(it.id)) },
                                onGetDirections = { navController.navigate(NexVoltRoutes.directions(it.id)) },
                                onStartDemoCharge = { station, conn ->
                                    vm.startDemoCharging(station, conn)
                                    navigateTab(NexVoltRoutes.CHARGE)
                                },
                            )
                        }

                        composable(
                            route = NexVoltRoutes.DIRECTIONS,
                            arguments = listOf(navArgument("stationId") { type = NavType.StringType }),
                        ) { entry ->
                            val stnId = entry.arguments?.getString("stationId")
                            val stn = stations.firstOrNull { it.id == stnId }
                            LeafletDirectionsScreen(
                                origin = currentLocation,
                                originLabel = locality,
                                station = stn,
                                preferredConnector = activeVehicle.connectorEnum(),
                                gpsBearing = currentBearing,
                                onBack = { navController.popBackStack() },
                                onStartCharge = { station, conn ->
                                    vm.startDemoCharging(station, conn)
                                    navigateTab(NexVoltRoutes.CHARGE)
                                },
                                onBookSlot = { navController.navigate(NexVoltRoutes.booking(it.id)) },
                                onRequestLocation = { requestRealLocation() },
                            )
                        }

                        composable(
                            route = NexVoltRoutes.BOOKING,
                            arguments = listOf(navArgument("stationId") { type = NavType.StringType }),
                        ) { entry ->
                            val stnId = entry.arguments?.getString("stationId")
                            val stn = stations.firstOrNull { it.id == stnId } ?: stations.firstOrNull()
                            BookingPaymentScreen(
                                station = stn,
                                activeVehicle = activeVehicle,
                                bookingState = bookingState,
                                bookings = bookings,
                                onBack = { navController.popBackStack() },
                                onSubmitDemoBooking = { s, c, slot, kwh, upi ->
                                    vm.submitDemoBooking(s, c, slot, kwh, upi)
                                },
                                onCancelBooking = { vm.cancelBooking(it) },
                                onDismissLatest = { vm.clearLatestBooking() },
                                customerName = profile?.displayName?.takeIf { it.isNotBlank() } ?: "EV Driver",
                            )
                        }

                        composable(NexVoltRoutes.AI) {
                            val aiSnapshot = remember(activeVehicle, routeState.socPercent, locality, stations) {
                                VoltAiContextSnapshot(
                                    vehicle = activeVehicle,
                                    socPercent = routeState.socPercent,
                                    locality = locality,
                                    nearbyStations = stations,
                                )
                            }
                            VoltAiScreen(
                                snapshot = aiSnapshot,
                                messages = aiMessages,
                                chatStatus = aiChatStatus,
                                pickState = aiPickState,
                                onBack = { navController.popBackStack() },
                                onSendMessage = { msg -> aiVm.sendMessage(msg, aiSnapshot) },
                                onRequestSmartPick = { aiVm.requestSmartPick(aiSnapshot) },
                                onClearChat = { aiVm.clearChat() },
                                onDismissError = { aiVm.dismissChatError() },
                                onOpenStation = { id ->
                                    vm.recordStationViewed(id)
                                    navController.navigate(NexVoltRoutes.stationDetails(id))
                                },
                                onNavigateStation = { id ->
                                    vm.recordStationViewed(id)
                                    navController.navigate(NexVoltRoutes.directions(id))
                                },
                            )
                        }

                        composable(
                            route = NexVoltRoutes.COST_ESTIMATOR,
                            arguments = listOf(
                                navArgument("distanceKm") {
                                    type = NavType.FloatType
                                    defaultValue = -1f
                                }
                            ),
                        ) { entry ->
                            val rawDist = entry.arguments?.getFloat("distanceKm") ?: -1f
                            TripCostEstimatorScreen(
                                vehicles = vehicles,
                                activeVehicle = activeVehicle,
                                initialDistanceKm = rawDist.takeIf { it > 0f }?.toDouble(),
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }

                    if (showBluetoothSheet) {
                        BluetoothVehicleSheet(
                            manager = container.bluetoothManager,
                            state = btState,
                            onDismiss = { showBluetoothSheet = false },
                        )
                    }
                }
            }
        }
            }
        }
    }
}
