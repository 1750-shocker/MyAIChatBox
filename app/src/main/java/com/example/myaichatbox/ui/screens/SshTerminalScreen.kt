package com.example.myaichatbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.myaichatbox.ui.SshConnectionState
import com.example.myaichatbox.ui.SshViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SshTerminalScreen(
    viewModel: SshViewModel,
    serverId: String,
    onNavigateBack: () -> Unit
) {
    val servers by viewModel.servers.collectAsState()
    val server = servers.find { it.id == serverId }
    val connectionState by viewModel.connectionState.collectAsState()
    val terminalBuffer by viewModel.terminalBuffer.collectAsState()

    var imeBridgeText by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)

    LaunchedEffect(serverId) {
        viewModel.selectServer(serverId)
        if (connectionState != SshConnectionState.Connected) {
            viewModel.connect(serverId)
        }
    }

    LaunchedEffect(terminalBuffer.length, imeBottomPx) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, connectionState) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && connectionState == SshConnectionState.Connected) {
                try {
                    focusRequester.requestFocus()
                    keyboardController?.show()
                } catch (e: Exception) {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        
        if (connectionState == SshConnectionState.Connected) {
            try {
                focusRequester.requestFocus()
                keyboardController?.show()
            } catch (e: Exception) {}
        }
        
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    MaterialTheme(colorScheme = darkColorScheme()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0),
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = server?.name ?: "Terminal",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = when (connectionState) {
                                    SshConnectionState.Connected -> "已连接"
                                    SshConnectionState.Connecting -> "连接中…"
                                    SshConnectionState.Disconnected -> "未连接"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = when (connectionState) {
                                    SshConnectionState.Connected -> Color(0xFF4CAF50)
                                    SshConnectionState.Connecting -> MaterialTheme.colorScheme.onSurfaceVariant
                                    SshConnectionState.Disconnected -> MaterialTheme.colorScheme.error
                                }
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            viewModel.disconnect()
                            onNavigateBack()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            viewModel.sendRawInput("\u0003")
                        }, enabled = connectionState == SshConnectionState.Connected) {
                            Icon(Icons.Default.Stop, "Ctrl+C")
                        }
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, "Menu")
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("重连") },
                                leadingIcon = { Icon(Icons.Default.PowerSettingsNew, null) },
                                onClick = {
                                    showMenu = false
                                    viewModel.disconnect()
                                    viewModel.connect(serverId)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("清屏") },
                                leadingIcon = { Icon(Icons.Default.Clear, null) },
                                onClick = {
                                    showMenu = false
                                    viewModel.clearTerminal()
                                }
                            )
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(Color(0xFF111418))
                    .imePadding()
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clickable(enabled = connectionState == SshConnectionState.Connected) {
                            focusRequester.requestFocus()
                            keyboardController?.show()
                        }
                ) {
                    SelectionContainer(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = terminalBuffer,
                            color = Color(0xFFE0E0E0),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace
                            )
                        )
                    }

                    BasicTextField(
                        value = imeBridgeText,
                        onValueChange = { newValue ->
                            if (connectionState == SshConnectionState.Connected) {
                                forwardInputDelta(imeBridgeText, newValue) { delta ->
                                    viewModel.sendRawInput(delta)
                                }
                            }
                            imeBridgeText = trimImeBridgeBuffer(newValue)
                        },
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .focusRequester(focusRequester)
                            .size(1.dp)
                            .alpha(0f),
                        enabled = connectionState == SshConnectionState.Connected,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                viewModel.sendRawInput("\r")
                                imeBridgeText = ""
                            }
                        )
                    )
                }

                SpecialKeyBar(
                    enabled = connectionState == SshConnectionState.Connected,
                    onSend = { seq ->
                        viewModel.sendRawInput(seq)
                        focusRequester.requestFocus()
                        keyboardController?.show()
                    }
                )
            }
        }
    }
}

private fun forwardInputDelta(
    previous: String,
    current: String,
    onSend: (String) -> Unit
) {
    if (previous == current) return

    val prefixLen = previous.commonPrefixWith(current).length
    val previousRemain = previous.length - prefixLen
    val currentRemain = current.length - prefixLen
    val suffixLen = previous.substring(prefixLen)
        .commonSuffixWith(current.substring(prefixLen))
        .length
        .coerceAtMost(minOf(previousRemain, currentRemain))

    val deleteCount = (previous.length - prefixLen - suffixLen).coerceAtLeast(0)
    val insertStart = prefixLen
    val insertEnd = (current.length - suffixLen).coerceAtLeast(insertStart)
    val insertText = current.substring(insertStart, insertEnd)

    if (deleteCount > 0) {
        onSend("\u007F".repeat(deleteCount))
    }
    if (insertText.isNotEmpty()) {
        onSend(insertText.replace("\n", "\r"))
    }
}

private fun trimImeBridgeBuffer(value: String): String {
    val line = value.substringAfterLast('\n').substringAfterLast('\r')
    return line.takeLast(256)
}

@Composable
private fun SpecialKeyBar(
    enabled: Boolean,
    onSend: (String) -> Unit
) {
    val keys = remember {
        listOf(
            "↑" to "\u001B[A",
            "↓" to "\u001B[B",
            "←" to "\u001B[D",
            "→" to "\u001B[C",
            "⏎" to "\r",
            "Tab" to "\t",
            "Esc" to "\u001B",
            "Space" to " ",
            "Ctrl+C" to "\u0003",
            "Ctrl+D" to "\u0004",
            "Ctrl+L" to "\u000C",
            "Ctrl+Z" to "\u001A"
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0D1014))
            .padding(vertical = 6.dp)
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            keys.forEach { (label, seq) ->
                AssistChip(
                    onClick = { onSend(seq) },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                    enabled = enabled,
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                )
            }
        }
    }
}
