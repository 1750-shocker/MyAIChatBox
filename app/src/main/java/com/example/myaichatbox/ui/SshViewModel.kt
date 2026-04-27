package com.example.myaichatbox.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.myaichatbox.data.SshClient
import com.example.myaichatbox.data.SshKeyManager
import com.example.myaichatbox.data.SshRepository
import com.example.myaichatbox.data.SshServer
import com.example.myaichatbox.data.TerminalEmulator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SshConnectionState { Disconnected, Connecting, Connected }

class SshViewModel(private val repository: SshRepository) : ViewModel() {
    val servers: StateFlow<List<SshServer>> = repository.servers
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _selectedServerId = MutableStateFlow<String?>(null)
    val selectedServerId: StateFlow<String?> = _selectedServerId.asStateFlow()

    private val _connectionState = MutableStateFlow(SshConnectionState.Disconnected)
    val connectionState: StateFlow<SshConnectionState> = _connectionState.asStateFlow()

    private val _terminalBuffer = MutableStateFlow("")
    val terminalBuffer: StateFlow<String> = _terminalBuffer.asStateFlow()

    private val _isInstalling = MutableStateFlow(false)
    val isInstalling: StateFlow<Boolean> = _isInstalling.asStateFlow()

    private val client = SshClient()
    private val terminalEmulator = TerminalEmulator()
    private var outputJob: Job? = null
    private var cursorBlinkJob: Job? = null
    private var cursorVisible: Boolean = true

    fun selectServer(id: String) {
        if (_selectedServerId.value != id) {
            _selectedServerId.value = id
            terminalEmulator.reset()
            refreshTerminalBuffer()
        }
    }

    fun saveServer(server: SshServer) = viewModelScope.launch {
        repository.saveServer(server)
    }

    fun deleteServer(id: String) = viewModelScope.launch {
        repository.deleteServer(id)
        if (_selectedServerId.value == id) {
            client.disconnect()
            _connectionState.value = SshConnectionState.Disconnected
            _selectedServerId.value = null
        }
    }

    fun generateKey(server: SshServer, onResult: (Result<SshServer>) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val gen = SshKeyManager.generateRsa(
                        "android@${server.name.ifEmpty { "myaichatbox" }}"
                    )
                    val keyFile = repository.privateKeyFile(server.id)
                    SshKeyManager.savePrivateKeyToFile(gen.privateKeyPem, keyFile)
                    val updated = server.copy(hasKey = true, publicKey = gen.publicKeyOpenSsh)
                    repository.saveServer(updated)
                    Result.success(updated)
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
            onResult(result)
        }
    }

    fun connect(serverId: String) = viewModelScope.launch {
        val server = servers.value.find { it.id == serverId } ?: return@launch
        _selectedServerId.value = serverId
        _connectionState.value = SshConnectionState.Connecting
        appendSystem("正在连接 ${server.username}@${server.host}:${server.port} …")
        try {
            val keyFile = if (server.hasKey) repository.privateKeyFile(server.id) else null
            client.connect(server, keyFile)
            client.openShell(viewModelScope) {
                viewModelScope.launch {
                    if (_connectionState.value == SshConnectionState.Connected) {
                        _connectionState.value = SshConnectionState.Disconnected
                        appendSystem("连接已断开")
                        stopCursorBlink()
                        refreshTerminalBuffer()
                    }
                }
            }
            _connectionState.value = SshConnectionState.Connected
            startCursorBlink()
            refreshTerminalBuffer()
            appendSystem("已连接，启动交互式 shell")

            outputJob?.cancel()
            outputJob = viewModelScope.launch {
                client.output.collect { chunk ->
                    appendShellOutput(chunk)
                }
            }
        } catch (e: Exception) {
            _connectionState.value = SshConnectionState.Disconnected
            appendSystem("连接失败: ${e.message}")
        }
    }

    fun disconnect() {
        outputJob?.cancel()
        outputJob = null
        client.disconnect()
        _connectionState.value = SshConnectionState.Disconnected
        stopCursorBlink()
        refreshTerminalBuffer()
        appendSystem("已断开")
    }

    fun sendCommand(cmd: String) = viewModelScope.launch {
        if (_connectionState.value != SshConnectionState.Connected) {
            appendSystem("未连接")
            return@launch
        }
        try {
            client.sendInput(cmd + "\n")
        } catch (e: Exception) {
            appendSystem("发送失败: ${e.message}")
        }
    }

    fun sendRawInput(text: String) = viewModelScope.launch {
        if (_connectionState.value != SshConnectionState.Connected) return@launch
        try {
            client.sendInput(text)
        } catch (_: Exception) {
        }
    }

    fun installPublicKey(server: SshServer, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            if (server.publicKey.isEmpty()) {
                onResult(Result.failure(IllegalStateException("先生成密钥")))
                return@launch
            }
            if (server.password.isEmpty()) {
                onResult(Result.failure(IllegalStateException("需要密码用于一次性安装公钥")))
                return@launch
            }
            _isInstalling.value = true
            val tempClient = SshClient()
            val result = withContext(Dispatchers.IO) {
                try {
                    tempClient.connect(server, null, usePasswordOnly = true)
                    val escaped = server.publicKey.replace("'", "'\\''")
                    val cmd = "mkdir -p ~/.ssh && chmod 700 ~/.ssh && " +
                        "(grep -qF '$escaped' ~/.ssh/authorized_keys 2>/dev/null || echo '$escaped' >> ~/.ssh/authorized_keys) && " +
                        "chmod 600 ~/.ssh/authorized_keys && echo OK"
                    val out = tempClient.execute(cmd)
                    tempClient.disconnect()
                    if (out.contains("OK")) {
                        Result.success("公钥已安装到服务器 ~/.ssh/authorized_keys")
                    } else {
                        Result.failure(RuntimeException("安装结果异常: $out"))
                    }
                } catch (e: Exception) {
                    tempClient.disconnect()
                    Result.failure(e)
                }
            }
            _isInstalling.value = false
            onResult(result)
        }
    }

    fun clearTerminal() {
        terminalEmulator.reset()
        refreshTerminalBuffer()
    }

    private fun appendShellOutput(text: String) {
        terminalEmulator.feed(text)
        refreshTerminalBuffer()
    }

    private fun appendSystem(msg: String) {
        val current = _terminalBuffer.value
        val needsNewline = current.isNotEmpty() && !current.endsWith("\n")
        appendShellOutput("${if (needsNewline) "\n" else ""}*** $msg ***\n")
    }

    override fun onCleared() {
        super.onCleared()
        stopCursorBlink()
        client.disconnect()
    }

    private fun refreshTerminalBuffer() {
        _terminalBuffer.value = terminalEmulator.render(
            maxChars = MAX_BUFFER,
            showCursor = _connectionState.value == SshConnectionState.Connected && cursorVisible
        )
    }

    private fun startCursorBlink() {
        stopCursorBlink()
        cursorVisible = true
        cursorBlinkJob = viewModelScope.launch {
            while (isActive && _connectionState.value == SshConnectionState.Connected) {
                delay(CURSOR_BLINK_MS)
                cursorVisible = !cursorVisible
                refreshTerminalBuffer()
            }
        }
    }

    private fun stopCursorBlink() {
        cursorBlinkJob?.cancel()
        cursorBlinkJob = null
        cursorVisible = true
    }

    companion object {
        private const val MAX_BUFFER = 80_000
        private const val CURSOR_BLINK_MS = 500L

        fun Factory(repository: SshRepository) = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return SshViewModel(repository) as T
            }
        }
    }
}
