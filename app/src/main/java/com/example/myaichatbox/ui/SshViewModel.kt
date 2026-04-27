package com.example.myaichatbox.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.myaichatbox.data.SshClient
import com.example.myaichatbox.data.SshKeyManager
import com.example.myaichatbox.data.SshRepository
import com.example.myaichatbox.data.SshServer
import com.example.myaichatbox.data.TerminalEmulator
import com.example.myaichatbox.data.TerminalSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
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

    private var terminalEmulator = TerminalEmulator()

    private val _terminalSnapshot = MutableStateFlow(terminalEmulator.snapshot(showCursor = false))
    val terminalSnapshot: StateFlow<TerminalSnapshot> = _terminalSnapshot.asStateFlow()

    private val _isInstalling = MutableStateFlow(false)
    val isInstalling: StateFlow<Boolean> = _isInstalling.asStateFlow()

    val fontSizeSp: StateFlow<Float> = repository.fontSizeSp
        .stateIn(viewModelScope, SharingStarted.Eagerly, 13f)

    fun increaseFontSize() = viewModelScope.launch {
        repository.setFontSizeSp(fontSizeSp.value + 1f)
    }

    fun decreaseFontSize() = viewModelScope.launch {
        repository.setFontSizeSp(fontSizeSp.value - 1f)
    }

    private val client = SshClient()
    private var outputJob: Job? = null

    fun resizeTerminal(cols: Int, rows: Int) {
        if (cols <= 0 || rows <= 0) return
        if (cols == terminalEmulator.cols && rows == terminalEmulator.rows) return
        terminalEmulator = TerminalEmulator(cols, rows)
        refreshSnapshot()
        if (_connectionState.value == SshConnectionState.Connected) {
            viewModelScope.launch { client.resizePty(cols, rows) }
        }
    }

    fun selectServer(id: String) {
        if (_selectedServerId.value != id) {
            _selectedServerId.value = id
            terminalEmulator.reset()
            refreshSnapshot()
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
            client.openShell(
                viewModelScope,
                cols = terminalEmulator.cols,
                rows = terminalEmulator.rows
            ) {
                viewModelScope.launch {
                    if (_connectionState.value == SshConnectionState.Connected) {
                        _connectionState.value = SshConnectionState.Disconnected
                        appendSystem("连接已断开")
                    }
                }
            }
            _connectionState.value = SshConnectionState.Connected
            refreshSnapshot()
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
        refreshSnapshot()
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
        refreshSnapshot()
    }

    private fun appendShellOutput(text: String) {
        terminalEmulator.feed(text)
        refreshSnapshot()
    }

    private fun appendSystem(msg: String) {
        appendShellOutput("\r\n*** $msg ***\r\n")
    }

    private fun refreshSnapshot() {
        _terminalSnapshot.value = terminalEmulator.snapshot(
            showCursor = _connectionState.value == SshConnectionState.Connected
        )
    }

    override fun onCleared() {
        super.onCleared()
        client.disconnect()
    }

    companion object {
        fun Factory(repository: SshRepository) = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return SshViewModel(repository) as T
            }
        }
    }
}
