package com.example.myaichatbox.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ai_chat_config")

class ConfigRepository(private val context: Context) {
    private val configsKey = stringPreferencesKey("configs")
    private val activeConfigKey = stringPreferencesKey("active_config_id")
    private val json = Json { ignoreUnknownKeys = true }

    val configs: Flow<List<ApiConfig>> = context.dataStore.data.map { preferences ->
        val configsJson = preferences[configsKey] ?: "[]"
        try {
            json.decodeFromString(configsJson)
        } catch (e: Exception) {
            emptyList()
        }
    }

    val activeConfigId: Flow<String?> = context.dataStore.data.map { preferences ->
        preferences[activeConfigKey]
    }

    suspend fun saveConfig(config: ApiConfig) {
        context.dataStore.edit { preferences ->
            val currentConfigs = try {
                val configsJson = preferences[configsKey] ?: "[]"
                json.decodeFromString<List<ApiConfig>>(configsJson).toMutableList()
            } catch (e: Exception) {
                mutableListOf()
            }

            val index = currentConfigs.indexOfFirst { it.id == config.id }
            if (index >= 0) {
                currentConfigs[index] = config
            } else {
                currentConfigs.add(config)
            }

            preferences[configsKey] = json.encodeToString(currentConfigs)
        }
    }

    suspend fun deleteConfig(configId: String) {
        context.dataStore.edit { preferences ->
            val currentConfigs = try {
                val configsJson = preferences[configsKey] ?: "[]"
                json.decodeFromString<List<ApiConfig>>(configsJson).toMutableList()
            } catch (e: Exception) {
                mutableListOf()
            }

            currentConfigs.removeAll { it.id == configId }
            preferences[configsKey] = json.encodeToString(currentConfigs)
        }
    }

    suspend fun setActiveConfig(configId: String) {
        context.dataStore.edit { preferences ->
            preferences[activeConfigKey] = configId
        }
    }
}
