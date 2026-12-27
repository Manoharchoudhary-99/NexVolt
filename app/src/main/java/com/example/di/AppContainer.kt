package com.example.di

import android.content.Context
import com.example.R
import com.example.data.bluetooth.BluetoothVehicleManager
import com.example.data.firebase.NexVoltFirestoreRepository
import com.example.data.local.NexVoltDatabase
import com.example.data.local.UserPreferencesDataStore
import com.example.data.remote.HybridPlaceSearchProvider
import com.example.data.remote.HybridRouteProvider
import com.example.data.remote.MapsNetworkFactory
import com.example.data.repository.DemoStationRepository
import com.example.data.repository.DemoUpiPaymentProvider
import com.google.firebase.firestore.FirebaseFirestore

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    // Always resolve the provisioned named database ID (NEVER parameterless Firebase.firestore)
    val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }

    val firestoreRepository: NexVoltFirestoreRepository by lazy {
        NexVoltFirestoreRepository(firestore)
    }

    val database: NexVoltDatabase by lazy {
        NexVoltDatabase.getInstance(appContext)
    }

    val preferences: UserPreferencesDataStore by lazy {
        UserPreferencesDataStore(appContext)
    }

    val bluetoothManager: BluetoothVehicleManager by lazy {
        BluetoothVehicleManager(appContext, preferences)
    }

    val stationRepository: DemoStationRepository by lazy {
        DemoStationRepository()
    }

    val paymentProvider: DemoUpiPaymentProvider by lazy {
        DemoUpiPaymentProvider()
    }

    private val routesApi by lazy { MapsNetworkFactory.createRoutesApi() }
    private val placesApi by lazy { MapsNetworkFactory.createPlacesApi() }

    val routeProvider: HybridRouteProvider by lazy {
        HybridRouteProvider(routesApi, database.cacheDao())
    }

    val placeSearchProvider: HybridPlaceSearchProvider by lazy {
        HybridPlaceSearchProvider(placesApi, database.cacheDao())
    }
}
