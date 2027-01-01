package com.boxtv.features.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * App-owned switch for the global "Hide adult content" filter (BoxTV, not core — the core
 * `owntv_settings` DataStore is shared with the phone app, so this preference stays in its own file).
 *
 * Default ON: adult categories are hidden and blocked for every profile until the user turns it off.
 * Kids profiles stay hard-blocked regardless of this value (see AdultCategoryClassifier).
 */
private val Context.adultFilterDataStore: DataStore<Preferences> by preferencesDataStore(name = "boxtv_adult_filter")

class AdultFilterPrefs(context: Context) {

    private val dataStore = context.adultFilterDataStore

    /** True when adult content should be hidden (default). */
    val hideAdultContent: Flow<Boolean> = dataStore.data
        .map { it[HIDE_ADULT] ?: true }

    suspend fun setHideAdultContent(enabled: Boolean) {
        dataStore.edit { it[HIDE_ADULT] = enabled }
    }

    private companion object {
        val HIDE_ADULT = booleanPreferencesKey("hide_adult_content")
    }
}