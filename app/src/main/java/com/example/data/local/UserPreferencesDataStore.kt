package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nexVoltDataStore: DataStore<Preferences> by preferencesDataStore(name = "nexvolt_prefs")

class UserPreferencesDataStore(private val context: Context) {

    private val onboardingDoneKey = booleanPreferencesKey("onboarding_done")
    private val lastLocalityKey = stringPreferencesKey("last_locality")
    private val defaultMinSocKey = intPreferencesKey("default_min_soc")
    private val costSaverCacheKey = booleanPreferencesKey("cost_saver_cache")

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
}
