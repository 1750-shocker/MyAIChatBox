package com.example.myaichatbox.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.myaichatbox.data.ApiConfig
import com.example.myaichatbox.data.ChatMessage
import com.example.myaichatbox.data.ConfigRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class ChatViewModel(private val repository: ConfigRepository) : ViewModel() {
    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _configs = MutableStateFlow<List<ApiConfig>>(emptyList())
    val configs: StateFlow<List<ApiConfig>> = _configs.asStateFlow()

    private val _activeConfigId = MutableStateFlow<String?>(null)
    val activeConfigId: StateFlow<String?> = _activeConfigId.asStateFlow()

    private val _activeConfig = MutableStateFlow<ApiConfig?>(null)
    val activeConfig: StateFlow<ApiConfig?> = _activeConfig.asStateFlow()

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    init {
        viewModelScope.launch {
            repository.configs.collect { configs ->
                _configs.value = configs
            }
        }

        viewModelScope.launch {
            repository.activeConfigId.collect { activeId ->
                _activeConfigId.value = activeId
            }
        }

        viewModelScope.launch {
            combine(_configs, _activeConfigId) { configs, activeId ->
                if (activeId != null && activeId.isNotEmpty()) {
                    configs.find { it.id == activeId }
                } else {
                    null
                }
            }.collect { config ->
                _activeConfig.value = config
            }
        }
    }

    fun sendMessage(content: String) = viewModelScope.launch {
        val config = _activeConfig.value
        if (config == null || config.selectedModel.isEmpty()) {
            _error.value = "No active config or model selected"
            return@launch
        }

        _messages.update { it + ChatMessage(role = "user", content = content) }
        _isLoading.value = true
        _error.value = null

        try {
            val messagesJson = _messages.value.joinToString(",") { msg ->
                """{"role":"${msg.role}","content":"${msg.content.replace("\"", "\\\"")}"}"""
            }

            val requestBodyStr = """{"model":"${config.selectedModel}","messages":[$messagesJson]}"""

            val request = Request.Builder()
                .url("${config.baseUrl}/chat/completions")
                .post(requestBodyStr.toRequestBody("application/json".toMediaType()))
                .addHeader("Authorization", "Bearer ${config.apiKey}")
                .addHeader("Content-Type", "application/json")
                .build()

            val response = httpClient.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful) {
                try {
                    val jsonResponse = json.parseToJsonElement(responseBody).jsonObject
                    val content = jsonResponse["choices"]?.jsonArray?.get(0)
                        ?.jsonObject?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.content
                        ?: "No response"
                    _messages.update { it + ChatMessage(role = "assistant", content = content) }
                } catch (e: Exception) {
                    _error.value = "Error parsing response: ${e.message}"
                }
            } else {
                _error.value = "API Error: ${response.code}"
            }
        } catch (e: Exception) {
            _error.value = "Error: ${e.message}"
        } finally {
            _isLoading.value = false
        }
    }

    fun setActiveConfig(configId: String) = viewModelScope.launch {
        repository.setActiveConfig(configId)
        _messages.value = emptyList()
    }

    fun selectModel(model: String) = viewModelScope.launch {
        val config = _activeConfig.value ?: return@launch
        val updated = config.copy(selectedModel = model)
        repository.saveConfig(updated)
        _activeConfig.value = updated
    }

    fun saveConfig(config: ApiConfig) = viewModelScope.launch {
        repository.saveConfig(config)
    }

    fun deleteConfig(configId: String) = viewModelScope.launch {
        repository.deleteConfig(configId)
        if (_activeConfigId.value == configId) {
            repository.setActiveConfig("")
            _activeConfigId.value = null
            _activeConfig.value = null
            _messages.value = emptyList()
        }
    }

    private fun <T> MutableStateFlow<T>.update(block: (T) -> T) {
        value = block(value)
    }

    companion object {
        fun Factory(repository: ConfigRepository) = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ChatViewModel(repository) as T
            }
        }
    }
}
