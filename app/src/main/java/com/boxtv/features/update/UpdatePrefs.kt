package com.boxtv.features.update

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * App-owned storage for the in-app updater (BoxTV, not core — the core `owntv_settings` DataStore is
 * shared with the phone app, so this preference stays in its own file).
 *
 * Today it holds one thing: the version the user declined. Without it the startup prompt re-offers
 * the same release on every launch, which is the one thing that makes an updater feel broken rather
 * than merely optional. A newer release clears it on its own, because the stored version no longer
 * matches.
 */
private val Context.updatePrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "boxtv_update")

class UpdatePrefs(context: Context) {

    private val dataStore = context.updatePrefsDataStore

    /** The version the user chose "Later" for, or null when nothing was declined. */
    val declinedVersion: Flow<String?> = dataStore.data
        .map { it[DECLINED] }

    suspend fun setDeclinedVersion(version: String?) {
        dataStore.edit { prefs ->
            if (version == null) prefs.remove(DECLINED) else prefs[DECLINED] = version
        }
    }

    private companion object {
        val DECLINED = stringPreferencesKey("declined_version")
    }
}