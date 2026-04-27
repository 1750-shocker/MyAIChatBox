package com.example.myaichatbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.myaichatbox.data.SshServer
import com.example.myaichatbox.ui.SshViewModel
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SshServerEditScreen(
    viewModel: SshViewModel,
    serverId: String,
    onNavigateBack: () -> Unit
) {
    val servers by viewModel.servers.collectAsState()
    val existing = if (serverId != "new") servers.find { it.id == serverId } else null
    val stableId = remember { existing?.id ?: UUID.randomUUID().toString() }

    var name by remember { mutableStateOf(existing?.name ?: "") }
    var host by remember { mutableStateOf(existing?.host ?: "") }
    var port by remember { mutableStateOf((existing?.port ?: 22).toString()) }
    var username by remember { mutableStateOf(existing?.username ?: "root") }
    var password by remember { mutableStateOf(existing?.password ?: "") }
    var publicKey by remember { mutableStateOf(existing?.publicKey ?: "") }
    var hasKey by remember { mutableStateOf(existing?.hasKey ?: false) }
    var generating by remember { mutableStateOf(false) }
    var installing by remember { mutableStateOf(false) }

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    fun currentServer(): SshServer = SshServer(
        id = stableId,
        name = name,
        host = host,
        port = port.toIntOrNull() ?: 22,
        username = username,
        password = password,
        hasKey = hasKey,
        publicKey = publicKey
    )

    fun onSave() {
        if (name.isEmpty() || host.isEmpty() || username.isEmpty()) return
        viewModel.saveServer(currentServer())
        onNavigateBack()
    }

    fun onGenerateKey() {
        if (host.isEmpty() || username.isEmpty()) {
            scope.launch { snackbar.showSnackbar("先填好主机和用户名") }
            return
        }
        // ensure server is saved before key gen so we have a stable id
        val saved = currentServer()
        viewModel.saveServer(saved)
        generating = true
        viewModel.generateKey(saved) { result ->
            generating = false
            scope.launch {
                result.onSuccess { updated ->
                    publicKey = updated.publicKey
                    hasKey = true
                    snackbar.showSnackbar("已生成 RSA 2048 密钥")
                }
                result.onFailure { e ->
                    snackbar.showSnackbar("生成失败: ${e.message}")
                }
            }
        }
    }

    fun onInstallKey() {
        val saved = currentServer()
        if (!saved.hasKey || saved.publicKey.isEmpty()) {
            scope.launch { snackbar.showSnackbar("请先生成密钥") }
            return
        }
        if (saved.password.isEmpty()) {
            scope.launch { snackbar.showSnackbar("需要密码用于一次性安装公钥") }
            return
        }
        viewModel.saveServer(saved)
        installing = true
        viewModel.installPublicKey(saved) { result ->
            installing = false
            scope.launch {
                result.onSuccess { msg -> snackbar.showSnackbar(msg) }
                result.onFailure { e -> snackbar.showSnackbar("安装失败: ${e.message}") }
            }
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(if (serverId == "new") "新增 SSH 服务器" else "编辑服务器") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("名称") },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("如 我的阿里云") }
            )
            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = { Text("主机 / IP") },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("123.45.67.89") }
            )
            OutlinedTextField(
                value = port,
                onValueChange = { port = it.filter { c -> c.isDigit() } },
                label = { Text("端口") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("用户名") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("密码（用于首次连接 / 安装公钥）") },
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "SSH 密钥",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onGenerateKey() },
                    enabled = !generating,
                    modifier = Modifier.weight(1f)
                ) {
                    if (generating) {
                        Box(modifier = Modifier.size(18.dp)) {
                            CircularProgressIndicator(strokeWidth = 2.dp)
                        }
                    } else {
                        Icon(Icons.Default.Key, null, modifier = Modifier.padding(end = 4.dp))
                        Text(if (hasKey) "重新生成" else "一键生成密钥")
                    }
                }
                OutlinedButton(
                    onClick = { onInstallKey() },
                    enabled = hasKey && !installing && password.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    if (installing) {
                        Box(modifier = Modifier.size(18.dp)) {
                            CircularProgressIndicator(strokeWidth = 2.dp)
                        }
                    } else {
                        Icon(Icons.Default.UploadFile, null, modifier = Modifier.padding(end = 4.dp))
                        Text("自动安装到服务器")
                    }
                }
            }

            if (hasKey && publicKey.isNotEmpty()) {
                Text(
                    text = "公钥（OpenSSH 格式）",
                    style = MaterialTheme.typography.labelLarge
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = MaterialTheme.shapes.small
                        )
                        .padding(12.dp)
                ) {
                    Text(
                        text = publicKey,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(publicKey))
                            scope.launch { snackbar.showSnackbar("已复制公钥到剪贴板") }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.ContentCopy, null, modifier = Modifier.padding(end = 4.dp))
                        Text("复制公钥")
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.tertiaryContainer,
                            shape = MaterialTheme.shapes.small
                        )
                        .padding(12.dp)
                ) {
                    Text(
                        text = """
                            手动配置（如不用上面的"自动安装"）：

                            1. 复制上方公钥
                            2. SSH 登录到服务器：ssh ${username}@${host}
                            3. 执行：
                               mkdir -p ~/.ssh && chmod 700 ~/.ssh
                               echo '<粘贴公钥>' >> ~/.ssh/authorized_keys
                               chmod 600 ~/.ssh/authorized_keys
                            4. 之后可免密登录
                        """.trimIndent(),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            } else {
                Text(
                    text = "点击上方按钮在本地生成 RSA 2048 密钥对，私钥保存在 App 私有目录，公钥用于服务器免密登录。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Button(
                onClick = { onSave() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .padding(top = 8.dp),
                enabled = name.isNotEmpty() && host.isNotEmpty() && username.isNotEmpty()
            ) {
                Text("保存")
            }
        }
    }
}
