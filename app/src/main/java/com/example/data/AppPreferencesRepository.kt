package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ExportedVideo
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "clipcraft_prefs")

class AppPreferencesRepository(private val context: Context) {

    private val moshi = Moshi.Builder().build()
    private val exportListType = Types.newParameterizedType(List::class.java, ExportedVideo::class.java)
    private val exportListAdapter = moshi.adapter<List<ExportedVideo>>(exportListType)

    companion object {
        private val KEY_REPLICATE_TOKEN = stringPreferencesKey("replicate_api_token")
        private val KEY_EXPORTED_VIDEOS = stringPreferencesKey("exported_videos_json")
    }

    val replicateTokenFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_REPLICATE_TOKEN].orEmpty()
    }

    val exportedVideosFlow: Flow<List<ExportedVideo>> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_EXPORTED_VIDEOS].orEmpty()
        if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching { exportListAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
        }
    }

    suspend fun saveReplicateToken(token: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_REPLICATE_TOKEN] = token.trim()
        }
    }

    suspend fun clearReplicateToken() {
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_REPLICATE_TOKEN)
        }
    }

    suspend fun addExportedVideo(video: ExportedVideo) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_EXPORTED_VIDEOS].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { exportListAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
            }
            val updated = listOf(video) + current.filterNot { it.id == video.id }
            prefs[KEY_EXPORTED_VIDEOS] = exportListAdapter.toJson(updated)
        }
    }

    suspend fun removeExportedVideo(id: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_EXPORTED_VIDEOS].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { exportListAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
            }
            val updated = current.filterNot { it.id == id }
            prefs[KEY_EXPORTED_VIDEOS] = exportListAdapter.toJson(updated)
        }
    }
}
