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

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ai_chat_config")

class ConfigRepository(private val context: Context) {
    private val configsKey = stringPreferencesKey("configs")
    private val activeConfigKey = stringPreferencesKey("active_config_id")
    private val conversationsKey = stringPreferencesKey("conversations")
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
            val currentConfigs = readConfigs(preferences).toMutableList()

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
            val currentConfigs = readConfigs(preferences).toMutableList()
            currentConfigs.removeAll { it.id == configId }
            preferences[configsKey] = json.encodeToString(currentConfigs)

            val currentConvs = readConversations(preferences).filterNot { it.configId == configId }
            preferences[conversationsKey] = json.encodeToString(currentConvs)

            preferences.remove(activeConversationKey(configId))
        }
    }

    suspend fun setActiveConfig(configId: String) {
        context.dataStore.edit { preferences ->
            preferences[activeConfigKey] = configId
        }
    }

    val conversations: Flow<List<Conversation>> = context.dataStore.data.map { preferences ->
        readConversations(preferences)
    }

    fun conversationsForConfig(configId: String): Flow<List<Conversation>> = conversations.map { all ->
        all.filter { it.configId == configId }.sortedByDescending { it.updatedAt }
    }

    private fun activeConversationKey(configId: String) =
        stringPreferencesKey("active_conv_$configId")

    fun getActiveConversationId(configId: String): Flow<String?> =
        context.dataStore.data.map { it[activeConversationKey(configId)] }

    suspend fun setActiveConversationId(configId: String, conversationId: String) {
        context.dataStore.edit { it[activeConversationKey(configId)] = conversationId }
    }

    suspend fun saveConversation(conversation: Conversation) {
        context.dataStore.edit { preferences ->
            val current = readConversations(preferences).toMutableList()
            val updated = conversation.copy(updatedAt = System.currentTimeMillis())
            val idx = current.indexOfFirst { it.id == conversation.id }
            if (idx >= 0) current[idx] = updated else current.add(updated)
            preferences[conversationsKey] = json.encodeToString(current)
        }
    }

    suspend fun deleteConversation(conversationId: String) {
        context.dataStore.edit { preferences ->
            val current = readConversations(preferences).toMutableList()
            current.removeAll { it.id == conversationId }
            preferences[conversationsKey] = json.encodeToString(current)
        }
    }

    private fun readConfigs(preferences: Preferences): List<ApiConfig> = try {
        json.decodeFromString(preferences[configsKey] ?: "[]")
    } catch (e: Exception) {
        emptyList()
    }

    private fun readConversations(preferences: Preferences): List<Conversation> = try {
        json.decodeFromString(preferences[conversationsKey] ?: "[]")
    } catch (e: Exception) {
        emptyList()
    }
}
