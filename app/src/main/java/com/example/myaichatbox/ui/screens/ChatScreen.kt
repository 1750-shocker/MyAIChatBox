package com.example.myaichatbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.myaichatbox.data.ChatMessage
import com.example.myaichatbox.ui.ChatViewModel
import dev.jeziellago.compose.markdowntext.MarkdownText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onNavigateToConfigs: () -> Unit,
    onNavigateToConversations: () -> Unit,
    onNavigateToSsh: () -> Unit
) {
    val messages by viewModel.messages.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()
    val activeConfig by viewModel.activeConfig.collectAsState()
    val activeConversation by viewModel.activeConversation.collectAsState()
    var inputText by remember { mutableStateOf("") }
    var showModelDropdown by remember { mutableStateOf(false) }
    var showConfigMenu by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)

    fun sendCurrentInput() {
        if (inputText.isNotEmpty() && activeConfig != null) {
            viewModel.sendMessage(inputText)
            inputText = ""
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    val lastMessageId = messages.lastOrNull()?.id
    val lastMessageContentLength = messages.lastOrNull()?.content?.length ?: 0
    LaunchedEffect(lastMessageId, lastMessageContentLength, isLoading) {
        val targetIndex = if (isLoading) messages.size else messages.lastIndex
        if (targetIndex >= 0) {
            listState.animateScrollToItem(targetIndex, scrollOffset = Int.MAX_VALUE)
        }
    }

    LaunchedEffect(imeBottomPx) {
        if (imeBottomPx > 0) {
            val targetIndex = if (isLoading) messages.size else messages.lastIndex
            if (targetIndex >= 0) {
                listState.animateScrollToItem(targetIndex, scrollOffset = Int.MAX_VALUE)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = activeConversation?.title?.takeIf { it.isNotEmpty() }
                                ?: "新对话",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box {
                            Row(
                                modifier = Modifier
                                    .clickable(enabled = activeConfig != null) {
                                        showModelDropdown = true
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = buildString {
                                        append(activeConfig?.name ?: "No Config")
                                        val model = activeConfig?.selectedModel?.takeIf { it.isNotEmpty() }
                                        if (model != null) {
                                            append(" · ")
                                            append(shortModelName(model))
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (activeConfig != null) {
                                    Icon(
                                        Icons.Default.ArrowDropDown,
                                        null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (showModelDropdown) {
                                ModelSelectionDialog(
                                    models = activeConfig?.models ?: emptyList(),
                                    selectedModel = activeConfig?.selectedModel,
                                    onModelSelect = { model ->
                                        viewModel.selectModel(model)
                                        showModelDropdown = false
                                    },
                                    onDismissRequest = { showModelDropdown = false }
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { showConfigMenu = true }) {
                        Icon(Icons.Default.Menu, "Settings")
                    }
                    DropdownMenu(
                        expanded = showConfigMenu,
                        onDismissRequest = { showConfigMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Manage Configs") },
                            onClick = {
                                showConfigMenu = false
                                onNavigateToConfigs()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("对话历史") },
                            leadingIcon = { Icon(Icons.Default.History, null) },
                            onClick = {
                                showConfigMenu = false
                                onNavigateToConversations()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("SSH 服务器") },
                            leadingIcon = { Icon(Icons.Default.Computer, null) },
                            onClick = {
                                showConfigMenu = false
                                onNavigateToSsh()
                            }
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.newConversation() },
                        enabled = activeConfig != null && !isLoading
                    ) {
                        Icon(Icons.Default.Add, "新对话")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (error != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = error ?: "",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.clearError() }) {
                        Icon(
                            Icons.Default.Close,
                            "Dismiss",
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            if (activeConfig == null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No active config")
                        Button(
                            onClick = onNavigateToConfigs,
                            modifier = Modifier.padding(top = 12.dp)
                        ) {
                            Text("Manage Configs")
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages, key = { it.id }) { message ->
                        MessageBubble(message)
                    }
                    if (isLoading) {
                        item(key = "replying_placeholder") {
                            ReplyingBubble()
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Type a message...") },
                    enabled = activeConfig != null,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = { sendCurrentInput() }
                    )
                )
                if (isLoading) {
                    IconButton(onClick = { viewModel.cancelGeneration() }) {
                        Icon(Icons.Default.Stop, "Stop", tint = MaterialTheme.colorScheme.error)
                    }
                } else {
                    IconButton(
                        onClick = { sendCurrentInput() },
                        enabled = inputText.isNotEmpty() && activeConfig != null
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, "Send")
                    }
                }
            }
        }
    }
}

@Composable
fun MessageBubble(message: ChatMessage) {
    val isUser = message.role == "user"
    val bgColor = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer
    val textColor = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val codeText = MaterialTheme.colorScheme.onSurface

    val customTextSelectionColors = TextSelectionColors(
        handleColor = MaterialTheme.colorScheme.onSurface,
        backgroundColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .background(bgColor, shape = MaterialTheme.shapes.medium)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .fillMaxWidth(0.88f)
        ) {
            if (isUser) {
                CompositionLocalProvider(LocalTextSelectionColors provides customTextSelectionColors) {
                    SelectionContainer {
                        Text(
                            text = message.content,
                            color = textColor,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                CompositionLocalProvider(LocalTextSelectionColors provides customTextSelectionColors) {
                    MarkdownText(
                        markdown = message.content.ifEmpty { "…" },
                        style = MaterialTheme.typography.bodyMedium.copy(color = textColor),
                        modifier = Modifier.fillMaxWidth(),
                        isTextSelectable = true,
                        syntaxHighlightColor = codeBg,
                        syntaxHighlightTextColor = codeText,
                        linkColor = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun ReplyingBubble() {
    val bgColor = MaterialTheme.colorScheme.secondaryContainer
    val textColor = MaterialTheme.colorScheme.onSecondaryContainer

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .background(bgColor, shape = MaterialTheme.shapes.medium)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = textColor
                )
                Text(
                    text = "正在回复...",
                    color = textColor,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

private fun shortModelName(full: String): String {
    return full.substringAfterLast('/')
}

@Composable
fun ModelSelectionDialog(
    models: List<String>,
    selectedModel: String?,
    onModelSelect: (String) -> Unit,
    onDismissRequest: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredModels = remember(searchQuery, models) {
        if (searchQuery.isEmpty()) models else models.filter { it.contains(searchQuery, ignoreCase = true) }
    }

    val listState = rememberLazyListState()

    LaunchedEffect(filteredModels) {
        val index = filteredModels.indexOf(selectedModel)
        if (index >= 0) {
            listState.scrollToItem(index)
        }
    }

    Dialog(onDismissRequest = onDismissRequest) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.8f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    placeholder = { Text("搜索模型...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                    singleLine = true
                )

                Box(modifier = Modifier.weight(1f)) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredModels) { model ->
                            val isSelected = model == selectedModel
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onModelSelect(model) }
                                    .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = model,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    val showScrollbar = listState.layoutInfo.totalItemsCount > listState.layoutInfo.visibleItemsInfo.size
                    if (showScrollbar) {
                        val layoutInfo = listState.layoutInfo
                        val totalItems = layoutInfo.totalItemsCount
                        val visibleItems = layoutInfo.visibleItemsInfo.size
                        if (totalItems > 0 && visibleItems > 0) {
                            val firstVisibleItem = layoutInfo.visibleItemsInfo.firstOrNull()
                            val offsetRatio = if (firstVisibleItem != null) {
                                val itemOffset = firstVisibleItem.offset.toFloat()
                                val itemSize = firstVisibleItem.size.toFloat()
                                val index = firstVisibleItem.index.toFloat()
                                val fraction = if (itemSize > 0) -itemOffset / itemSize else 0f
                                (index + fraction) / totalItems.toFloat()
                            } else {
                                0f
                            }
                            val scrollbarHeightRatio = visibleItems.toFloat() / totalItems.toFloat()

                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .fillMaxHeight()
                                    .width(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(scrollbarHeightRatio)
                                        .offset(y = with(LocalDensity.current) { 
                                            (offsetRatio * layoutInfo.viewportSize.height).toDp() 
                                        })
                                        .background(
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), 
                                            shape = MaterialTheme.shapes.small
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
