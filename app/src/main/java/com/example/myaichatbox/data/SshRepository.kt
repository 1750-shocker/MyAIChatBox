package com.example.myaichatbox.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

private val Context.sshDataStore: DataStore<Preferences> by preferencesDataStore(name = "ssh_servers")

class SshRepository(private val context: Context) {
    private val serversKey = stringPreferencesKey("servers")
    private val fontSizeKey = floatPreferencesKey("terminal_font_size_sp")
    private val json = Json { ignoreUnknownKeys = true }

    val servers: Flow<List<SshServer>> = context.sshDataStore.data.map { preferences ->
        val raw = preferences[serversKey] ?: "[]"
        try {
            json.decodeFromString(raw)
        } catch (e: Exception) {
            emptyList()
        }
    }

    val fontSizeSp: Flow<Float> = context.sshDataStore.data.map { it[fontSizeKey] ?: 13f }

    suspend fun setFontSizeSp(size: Float) {
        context.sshDataStore.edit { it[fontSizeKey] = size.coerceIn(MIN_FONT_SP, MAX_FONT_SP) }
    }

    suspend fun saveServer(server: SshServer) {
        context.sshDataStore.edit { preferences ->
            val current = readAll(preferences).toMutableList()
            val idx = current.indexOfFirst { it.id == server.id }
            if (idx >= 0) current[idx] = server else current.add(server)
            preferences[serversKey] = json.encodeToString(current)
        }
    }

    suspend fun deleteServer(id: String) {
        context.sshDataStore.edit { preferences ->
            val current = readAll(preferences).toMutableList()
            current.removeAll { it.id == id }
            preferences[serversKey] = json.encodeToString(current)
        }
        privateKeyFile(id).delete()
    }

    private fun readAll(preferences: Preferences): List<SshServer> = try {
        json.decodeFromString(preferences[serversKey] ?: "[]")
    } catch (e: Exception) {
        emptyList()
    }

    fun privateKeyFile(serverId: String): File {
        val dir = File(context.filesDir, "ssh_keys")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, serverId)
    }

    companion object {
        const val MIN_FONT_SP = 7f
        const val MAX_FONT_SP = 28f
    }
}
