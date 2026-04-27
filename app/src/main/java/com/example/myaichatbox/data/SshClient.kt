package com.example.myaichatbox.data

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Properties

class SshClient {
    private var session: Session? = null
    private var shell: ChannelShell? = null
    private var stdin: OutputStream? = null
    private var stdout: InputStream? = null
    private var readJob: Job? = null

    private val _output = MutableSharedFlow<String>(replay = 0, extraBufferCapacity = 1024)
    val output: SharedFlow<String> = _output.asSharedFlow()

    val isConnected: Boolean get() = session?.isConnected == true
    val isShellOpen: Boolean get() = shell?.isConnected == true

    suspend fun connect(
        server: SshServer,
        privateKeyFile: File?,
        usePasswordOnly: Boolean = false
    ) {
        withContext(Dispatchers.IO) {
            disconnectInternal()
            val jsch = JSch()
            if (!usePasswordOnly && privateKeyFile != null && privateKeyFile.exists()) {
                jsch.addIdentity(privateKeyFile.absolutePath)
            }
            val s = jsch.getSession(server.username, server.host, server.port)
            if (server.password.isNotEmpty()) {
                s.setPassword(server.password)
            }
            val cfg = Properties()
            cfg["StrictHostKeyChecking"] = "no"
            cfg["PreferredAuthentications"] =
                if (usePasswordOnly) "password,keyboard-interactive"
                else "publickey,password,keyboard-interactive"
            s.setConfig(cfg)
            s.connect(15000)
            session = s
        }
    }

    suspend fun openShell(
        scope: CoroutineScope,
        cols: Int = 80,
        rows: Int = 24,
        onDisconnect: () -> Unit = {}
    ) {
        val s = session ?: throw IllegalStateException("Not connected")
        withContext(Dispatchers.IO) {
            val ch = s.openChannel("shell") as ChannelShell
            ch.setPtyType("xterm-256color")
            ch.setPtySize(cols, rows, 0, 0)
            stdin = ch.outputStream
            stdout = ch.inputStream
            ch.connect(10000)
            shell = ch

            readJob = scope.launch(Dispatchers.IO) {
                val buf = ByteArray(4096)
                try {
                    while (isActive) {
                        val n = stdout?.read(buf) ?: -1
                        if (n < 0) break
                        if (n > 0) {
                            val raw = String(buf, 0, n, Charsets.UTF_8)
                            if (raw.isNotEmpty()) {
                                _output.emit(raw)
                            }
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    onDisconnect()
                }
            }
        }
    }

    suspend fun sendInput(text: String) {
        withContext(Dispatchers.IO) {
            stdin?.let {
                try {
                    it.write(text.toByteArray(Charsets.UTF_8))
                    it.flush()
                } catch (_: Exception) {
                }
            }
        }
    }

    suspend fun execute(cmd: String): String {
        val s = session ?: throw IllegalStateException("Not connected")
        return withContext(Dispatchers.IO) {
            val channel = s.openChannel("exec") as ChannelExec
            channel.setCommand(cmd)
            val out = ByteArrayOutputStream()
            val err = ByteArrayOutputStream()
            channel.outputStream = out
            channel.setErrStream(err)
            channel.connect(10000)

            val deadline = System.currentTimeMillis() + 60_000
            while (!channel.isClosed && System.currentTimeMillis() < deadline) {
                Thread.sleep(50)
            }
            val exit = channel.exitStatus
            channel.disconnect()

            val stdout = out.toString("UTF-8")
            val stderr = err.toString("UTF-8")
            buildString {
                append(stdout)
                if (stderr.isNotEmpty()) {
                    if (stdout.isNotEmpty() && !stdout.endsWith("\n")) append('\n')
                    append(stderr)
                }
                if (exit != 0 && exit != -1) {
                    if (!endsWith("\n") && isNotEmpty()) append('\n')
                    append("[exit ").append(exit).append("]")
                }
            }
        }
    }

    suspend fun resizePty(cols: Int, rows: Int) {
        withContext(Dispatchers.IO) {
            try {
                shell?.setPtySize(cols, rows, 0, 0)
            } catch (_: Exception) {
            }
        }
    }

    fun disconnect() {
        disconnectInternal()
    }

    private fun disconnectInternal() {
        readJob?.cancel()
        readJob = null
        try {
            shell?.disconnect()
        } catch (_: Exception) {
        }
        shell = null
        stdin = null
        stdout = null
        try {
            session?.disconnect()
        } catch (_: Exception) {
        }
        session = null
    }

}
