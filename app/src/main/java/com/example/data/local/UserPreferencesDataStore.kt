package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nexVoltDataStore: DataStore<Preferences> by preferencesDataStore(name = "nexvolt_prefs")

class UserPreferencesDataStore(private val context: Context) {

    private val onboardingDoneKey = booleanPreferencesKey("onboarding_done")
    private val lastLocalityKey = stringPreferencesKey("last_locality")
    private val defaultMinSocKey = intPreferencesKey("default_min_soc")
    private val costSaverCacheKey = booleanPreferencesKey("cost_saver_cache")
    private val btVehicleMacKey = stringPreferencesKey("bt_vehicle_mac")
    private val btVehicleNameKey = stringPreferencesKey("bt_vehicle_name")
    private val vehicleSelectedUidsKey = stringSetPreferencesKey("vehicle_selected_uids")

    val onboardingCompleted: Flow<Boolean> = context.nexVoltDataStore.data.map { prefs ->
        prefs[onboardingDoneKey] ?: false
    }

    val lastLocality: Flow<String> = context.nexVoltDataStore.data.map { prefs ->
        prefs[lastLocalityKey] ?: "Shivajinagar, Pune"
    }

    val defaultMinSoc: Flow<Int> = context.nexVoltDataStore.data.map { prefs ->
        prefs[defaultMinSocKey] ?: 15
    }

    val costSaverCacheEnabled: Flow<Boolean> = context.nexVoltDataStore.data.map { prefs ->
        prefs[costSaverCacheKey] ?: true
    }

    val pairedBluetoothDevice: Flow<Pair<String, String>?> = context.nexVoltDataStore.data.map { prefs ->
        val mac = prefs[btVehicleMacKey]
        val name = prefs[btVehicleNameKey]
        if (!mac.isNullOrBlank()) mac to (name ?: "EV Vehicle") else null
    }

    fun isVehicleSelectedForUid(uid: String): Flow<Boolean> = context.nexVoltDataStore.data.map { prefs ->
        uid in (prefs[vehicleSelectedUidsKey] ?: emptySet())
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.nexVoltDataStore.edit { it[onboardingDoneKey] = done }
    }

    suspend fun setLastLocality(locality: String) {
        context.nexVoltDataStore.edit { it[lastLocalityKey] = locality }
    }

    suspend fun setDefaultMinSoc(soc: Int) {
        context.nexVoltDataStore.edit { it[defaultMinSocKey] = soc.coerceIn(5, 50) }
    }

    suspend fun setCostSaverCache(enabled: Boolean) {
        context.nexVoltDataStore.edit { it[costSaverCacheKey] = enabled }
    }

    suspend fun setPairedBluetoothDevice(mac: String?, name: String?) {
        context.nexVoltDataStore.edit { prefs ->
            if (mac.isNullOrBlank()) {
                prefs.remove(btVehicleMacKey)
                prefs.remove(btVehicleNameKey)
            } else {
                prefs[btVehicleMacKey] = mac
                prefs[btVehicleNameKey] = name?.takeIf { it.isNotBlank() } ?: "EV Vehicle"
            }
        }
    }

    suspend fun markVehicleSelectedForUid(uid: String) {
        if (uid.isBlank()) return
        context.nexVoltDataStore.edit { prefs ->
            val current = prefs[vehicleSelectedUidsKey] ?: emptySet()
            prefs[vehicleSelectedUidsKey] = current + uid
        }
    }

    suspend fun clearVehicleSelectedForUid(uid: String) {
        if (uid.isBlank()) return
        context.nexVoltDataStore.edit { prefs ->
            val current = prefs[vehicleSelectedUidsKey] ?: emptySet()
            prefs[vehicleSelectedUidsKey] = current - uid
        }
    }
}
