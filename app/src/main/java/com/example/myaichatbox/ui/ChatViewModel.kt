package com.example.myaichatbox.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.myaichatbox.data.ApiConfig
import com.example.myaichatbox.data.ChatMessage
import com.example.myaichatbox.data.ChatStreamingState
import com.example.myaichatbox.data.ConfigRepository
import com.example.myaichatbox.data.Conversation
import com.example.myaichatbox.data.Providers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ChatViewModel(private val repository: ConfigRepository) : ViewModel() {
    val isLoading: StateFlow<Boolean> = ChatStreamingState.isActive

    private val _isFetchingModels = MutableStateFlow(false)
    val isFetchingModels: StateFlow<Boolean> = _isFetchingModels.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _configs = MutableStateFlow<List<ApiConfig>>(emptyList())
    val configs: StateFlow<List<ApiConfig>> = _configs.asStateFlow()

    private val _activeConfigId = MutableStateFlow<String?>(null)
    val activeConfigId: StateFlow<String?> = _activeConfigId.asStateFlow()

    private val _activeConfig = MutableStateFlow<ApiConfig?>(null)
    val activeConfig: StateFlow<ApiConfig?> = _activeConfig.asStateFlow()

    private val _activeConversation = MutableStateFlow<Conversation?>(null)
    val activeConversation: StateFlow<Conversation?> = _activeConversation.asStateFlow()

    val messages: StateFlow<List<ChatMessage>> = _activeConversation
        .map { it?.messages ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val conversationsForActiveConfig: StateFlow<List<Conversation>> = _activeConfigId
        .flatMapLatest { id ->
            if (id == null || id.isEmpty()) flowOf(emptyList())
            else repository.conversationsForConfig(id)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    private var currentCall: Call? = null
    private var currentStreamJob: Job? = null

    init {
        viewModelScope.launch {
            repository.configs.collect { configs ->
                _configs.value = configs
            }
        }

        viewModelScope.launch {
            ChatStreamingState.conversation.collect { streaming ->
                if (streaming != null && streaming.id == _activeConversation.value?.id) {
                    _activeConversation.value = streaming
                }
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

        viewModelScope.launch {
            _activeConfigId.collect { configId ->
                if (configId == null || configId.isEmpty()) {
                    _activeConversation.value = null
                    return@collect
                }
                ensureActiveConversation(configId)
            }
        }
    }

    private suspend fun ensureActiveConversation(configId: String) {
        val activeConvId = repository.getActiveConversationId(configId).first()
        val all = repository.conversationsForConfig(configId).first()

        val target = activeConvId?.let { id -> all.find { it.id == id } }
            ?: all.firstOrNull()

        val streaming = ChatStreamingState.conversation.value
        val merged = if (streaming != null && target != null && streaming.id == target.id) {
            streaming
        } else target

        if (merged != null) {
            _activeConversation.value = merged
            if (activeConvId != merged.id) {
                repository.setActiveConversationId(configId, merged.id)
            }
        } else {
            val fresh = Conversation(configId = configId)
            repository.saveConversation(fresh)
            repository.setActiveConversationId(configId, fresh.id)
            _activeConversation.value = fresh
        }
    }

    private suspend fun reloadActiveConversation() {
        val configId = _activeConfigId.value ?: return
        val activeConvId = repository.getActiveConversationId(configId).first() ?: return
        val all = repository.conversationsForConfig(configId).first()
        _activeConversation.value = all.find { it.id == activeConvId }
    }

    private fun <T> MutableStateFlow<T>.updateValue(block: (T) -> T) {
        value = block(value)
    }

    fun sendMessage(content: String) {
        val config = _activeConfig.value
        val conversation = _activeConversation.value
        if (config == null || config.selectedModel.isEmpty()) {
            _error.value = "No active config or model selected"
            return
        }
        if (conversation == null) {
            _error.value = "No active conversation"
            return
        }

        currentStreamJob?.cancel()
        currentStreamJob = ChatStreamingState.scope.launch {
            val userMessage = ChatMessage(role = "user", content = content)
            val assistantMessage = ChatMessage(role = "assistant", content = "")
            val isFirstMessage = conversation.messages.isEmpty()
            var updatedConv = conversation.copy(
                messages = conversation.messages + userMessage + assistantMessage,
                title = if (isFirstMessage) Conversation.deriveTitle(content) else conversation.title
            )
            _activeConversation.value = updatedConv
            ChatStreamingState.start(updatedConv)
            repository.saveConversation(updatedConv)

            _error.value = null

            val accumulator = StringBuilder()
            val historyForApi = updatedConv.messages.dropLast(1)
            var lastSaveTime = System.currentTimeMillis()

            val onUpdate: () -> Unit = {
                val msgs = updatedConv.messages.toMutableList()
                msgs[msgs.lastIndex] = msgs.last().copy(content = accumulator.toString())
                updatedConv = updatedConv.copy(messages = msgs)
                _activeConversation.value = updatedConv
                ChatStreamingState.update(updatedConv)

                val now = System.currentTimeMillis()
                if (now - lastSaveTime > 500) {
                    lastSaveTime = now
                    val snapshot = updatedConv
                    ChatStreamingState.scope.launch {
                        repository.saveConversation(snapshot)
                    }
                }
            }

            try {
                if (config.provider == Providers.ANTHROPIC) {
                    streamAnthropic(config, historyForApi, accumulator, onUpdate)
                } else {
                    streamOpenAI(config, historyForApi, accumulator, onUpdate)
                }
                if (accumulator.isEmpty()) {
                    val msgs = updatedConv.messages.toMutableList()
                    msgs.removeAt(msgs.lastIndex)
                    updatedConv = updatedConv.copy(messages = msgs)
                    _activeConversation.value = updatedConv
                }
                repository.saveConversation(updatedConv)
            } catch (e: Exception) {
                _error.value = "Error: ${e.message}"
                repository.saveConversation(updatedConv)
            } finally {
                currentCall = null
                ChatStreamingState.finish()
            }
        }
    }

    private suspend fun streamOpenAI(
        config: ApiConfig,
        history: List<ChatMessage>,
        accumulator: StringBuilder,
        onUpdate: () -> Unit
    ) {
        withContext(Dispatchers.IO) {
            val messagesJson = history.joinToString(",") { msg ->
                """{"role":"${msg.role}","content":${jsonString(msg.content)}}"""
            }
            val requestBodyStr =
                """{"model":"${config.selectedModel}","messages":[$messagesJson],"stream":true}"""

            val request = Request.Builder()
                .url("${config.baseUrl.trimEnd('/')}/chat/completions")
                .post(requestBodyStr.toRequestBody("application/json".toMediaType()))
                .addHeader("Authorization", "Bearer ${config.apiKey}")
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "text/event-stream")
                .build()

            executeStream(request, accumulator, { dataJson ->
                try {
                    val chunk = json.parseToJsonElement(dataJson).jsonObject
                    chunk["choices"]?.jsonArray?.getOrNull(0)
                        ?.jsonObject?.get("delta")?.jsonObject
                        ?.get("content")?.jsonPrimitive
                        ?.takeIf { it.isString }
                        ?.content
                } catch (e: Exception) {
                    null
                }
            }, onUpdate)
        }
    }

    private suspend fun streamAnthropic(
        config: ApiConfig,
        history: List<ChatMessage>,
        accumulator: StringBuilder,
        onUpdate: () -> Unit
    ) {
        withContext(Dispatchers.IO) {
            val messagesJson = history.joinToString(",") { msg ->
                """{"role":"${msg.role}","content":${jsonString(msg.content)}}"""
            }
            val requestBodyStr =
                """{"model":"${config.selectedModel}","max_tokens":${config.maxTokens},"messages":[$messagesJson],"stream":true}"""

            val request = Request.Builder()
                .url("${config.baseUrl.trimEnd('/')}/messages")
                .post(requestBodyStr.toRequestBody("application/json".toMediaType()))
                .addHeader("x-api-key", config.apiKey)
                .addHeader("anthropic-version", "2023-06-01")
                .addHeader("content-type", "application/json")
                .addHeader("accept", "text/event-stream")
                .build()

            executeStream(request, accumulator, { dataJson ->
                try {
                    val chunk = json.parseToJsonElement(dataJson).jsonObject
                    val type = chunk["type"]?.jsonPrimitive?.content
                    if (type == "content_block_delta") {
                        val delta = chunk["delta"]?.jsonObject
                        if (delta?.get("type")?.jsonPrimitive?.content == "text_delta") {
                            delta["text"]?.jsonPrimitive
                                ?.takeIf { it.isString }
                                ?.content
                        } else null
                    } else null
                } catch (e: Exception) {
                    null
                }
            }, onUpdate)
        }
    }

    private suspend fun executeStream(
        request: Request,
        accumulator: StringBuilder,
        extractPiece: (String) -> String?,
        onUpdate: () -> Unit
    ) {
        val call = httpClient.newCall(request)
        currentCall = call

        val response = call.execute()
        if (!response.isSuccessful) {
            val errBody = response.body?.string() ?: ""
            throw RuntimeException("API ${response.code}: $errBody")
        }

        val source = response.body?.byteStream() ?: throw RuntimeException("Empty response")
        val reader = BufferedReader(InputStreamReader(source))

        reader.use { r ->
            var line: String?
            while (r.readLine().also { line = it } != null) {
                val l = line!!.trim()
                if (l.isEmpty()) continue
                if (!l.startsWith("data:")) continue
                val data = l.removePrefix("data:").trim()
                if (data == "[DONE]") break

                val piece = extractPiece(data)
                if (!piece.isNullOrEmpty()) {
                    accumulator.append(piece)
                    onUpdate()
                }
            }
        }
    }

    private fun jsonString(s: String): String {
        val sb = StringBuilder("\"")
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (c.code < 0x20) {
                    sb.append("\\u%04x".format(c.code))
                } else {
                    sb.append(c)
                }
            }
        }
        sb.append("\"")
        return sb.toString()
    }

    fun cancelGeneration() {
        currentCall?.cancel()
        currentStreamJob?.cancel()
        ChatStreamingState.finish()
    }

    fun newConversation() = viewModelScope.launch {
        val configId = _activeConfigId.value ?: return@launch
        if (configId.isEmpty()) return@launch
        val fresh = Conversation(configId = configId)
        repository.saveConversation(fresh)
        repository.setActiveConversationId(configId, fresh.id)
        _activeConversation.value = fresh
    }

    fun selectConversation(conversationId: String) = viewModelScope.launch {
        val configId = _activeConfigId.value ?: return@launch
        repository.setActiveConversationId(configId, conversationId)
        val all = repository.conversationsForConfig(configId).first()
        _activeConversation.value = all.find { it.id == conversationId }
    }

    fun renameConversation(conversationId: String, newTitle: String) = viewModelScope.launch {
        val configId = _activeConfigId.value ?: return@launch
        val all = repository.conversationsForConfig(configId).first()
        val target = all.find { it.id == conversationId } ?: return@launch
        val updated = target.copy(title = newTitle, updatedAt = System.currentTimeMillis())
        repository.saveConversation(updated)
        if (_activeConversation.value?.id == conversationId) {
            _activeConversation.value = updated
        }
    }

    fun deleteConversation(conversationId: String) = viewModelScope.launch {
        val configId = _activeConfigId.value ?: return@launch
        repository.deleteConversation(conversationId)
        if (_activeConversation.value?.id == conversationId) {
            ensureActiveConversation(configId)
        }
    }

    fun fetchModels(
        provider: String,
        baseUrl: String,
        apiKey: String,
        onResult: (Result<List<String>>) -> Unit
    ) {
        viewModelScope.launch {
            _isFetchingModels.value = true
            val result = withContext(Dispatchers.IO) {
                try {
                    val cleanUrl = baseUrl.trimEnd('/')
                    val builder = Request.Builder()
                        .url("$cleanUrl/models")
                        .get()

                    if (provider == Providers.ANTHROPIC) {
                        builder.addHeader("x-api-key", apiKey)
                            .addHeader("anthropic-version", "2023-06-01")
                    } else {
                        builder.addHeader("Authorization", "Bearer $apiKey")
                    }

                    val response = httpClient.newCall(builder.build()).execute()
                    if (response.isSuccessful) {
                        val body = response.body?.string() ?: ""
                        val parsed = json.parseToJsonElement(body).jsonObject
                        val arr = parsed["data"]?.jsonArray ?: parsed["models"]?.jsonArray
                        val models = arr?.mapNotNull { el ->
                            val obj = el as? JsonObject ?: return@mapNotNull null
                            obj["id"]?.jsonPrimitive?.content
                                ?: obj["name"]?.jsonPrimitive?.content
                        }?.filter { it.isNotEmpty() } ?: emptyList()
                        Result.success(models)
                    } else {
                        Result.failure(RuntimeException("HTTP ${response.code}"))
                    }
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
            _isFetchingModels.value = false
            onResult(result)
        }
    }

    fun setActiveConfig(configId: String) = viewModelScope.launch {
        repository.setActiveConfig(configId)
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
            _activeConversation.value = null
        }
    }

    fun clearError() {
        _error.value = null
    }

    companion object {
        fun Factory(repository: ConfigRepository) = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return ChatViewModel(repository) as T
            }
        }
    }
}
