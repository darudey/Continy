package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.isolation.ProfileId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.workspaceDataStore by preferencesDataStore(name = "dualbridge_workspace_prefs")

data class WorkspacePrefsSnapshot(
    val splitRatio: Float = 0.5f,
    val splitLayoutModeKey: String = "side_by_side",
    val keepScreenAwake: Boolean = false,
    val lastUrlA: String? = null,
    val lastUrlB: String? = null,
    val phoneSetupCompleted: Boolean = false
)

object WorkspaceUrlPolicy {
    fun shouldPersistUrl(url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        if (!clean.startsWith("https://", ignoreCase = true)) return false
        if (clean.contains("appassets.androidplatform.net", ignoreCase = true)) return false
        if (clean.length > 2048) return false
        return true
    }
}

class WorkspacePreferencesStore(private val context: Context) {

    private val keySplitRatio = floatPreferencesKey("split_ratio")
    private val keySplitLayoutMode = stringPreferencesKey("split_layout_mode")
    private val keyKeepAwake = booleanPreferencesKey("keep_screen_awake")
    private val keyLastUrlA = stringPreferencesKey("last_url_a")
    private val keyLastUrlB = stringPreferencesKey("last_url_b")
    private val keyPhoneSetupCompleted = booleanPreferencesKey("phone_setup_completed")

    val snapshotFlow: Flow<WorkspacePrefsSnapshot> = context.workspaceDataStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs ->
            WorkspacePrefsSnapshot(
                splitRatio = (prefs[keySplitRatio] ?: 0.5f).coerceIn(0.25f, 0.75f),
                splitLayoutModeKey = prefs[keySplitLayoutMode] ?: "side_by_side",
                keepScreenAwake = prefs[keyKeepAwake] ?: false,
                lastUrlA = prefs[keyLastUrlA]?.takeIf { WorkspaceUrlPolicy.shouldPersistUrl(it) },
                lastUrlB = prefs[keyLastUrlB]?.takeIf { WorkspaceUrlPolicy.shouldPersistUrl(it) },
                phoneSetupCompleted = prefs[keyPhoneSetupCompleted] ?: false
            )
        }

    suspend fun saveSplitRatio(ratio: Float) {
        val clamped = ratio.coerceIn(0.25f, 0.75f)
        runCatching {
            context.workspaceDataStore.edit { prefs ->
                prefs[keySplitRatio] = clamped
            }
        }
    }

    suspend fun saveSplitLayoutMode(modeKey: String) {
        runCatching {
            context.workspaceDataStore.edit { prefs ->
                prefs[keySplitLayoutMode] = modeKey
            }
        }
    }

    suspend fun saveKeepScreenAwake(enabled: Boolean) {
        runCatching {
            context.workspaceDataStore.edit { prefs ->
                prefs[keyKeepAwake] = enabled
            }
        }
    }

    suspend fun savePhoneSetupCompleted(completed: Boolean) {
        runCatching {
            context.workspaceDataStore.edit { prefs ->
                prefs[keyPhoneSetupCompleted] = completed
            }
        }
    }

    suspend fun saveBrowserUrl(profileId: ProfileId, url: String) {
        if (!WorkspaceUrlPolicy.shouldPersistUrl(url)) return
        val key = if (profileId == ProfileId.PROFILE_A) keyLastUrlA else keyLastUrlB
        runCatching {
            context.workspaceDataStore.edit { prefs ->
                prefs[key] = url.trim()
            }
        }
    }

    suspend fun clearBrowserUrl(profileId: ProfileId) {
        val key = if (profileId == ProfileId.PROFILE_A) keyLastUrlA else keyLastUrlB
        runCatching {
            context.workspaceDataStore.edit { prefs ->
                prefs.remove(key)
            }
        }
    }
}
