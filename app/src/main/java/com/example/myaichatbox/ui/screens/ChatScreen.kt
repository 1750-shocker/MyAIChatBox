package com.example.myaichatbox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.ArrowDownward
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
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import com.example.myaichatbox.data.ChatMessage
import com.example.myaichatbox.ui.ChatViewModel
import kotlinx.coroutines.launch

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
    var pendingSendScroll by remember { mutableStateOf(false) }
    var pendingQuestionMessageId by remember { mutableStateOf<String?>(null) }
    var offerScrollToLatestReply by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()
    val latestMessageVisible by remember(messages.size, listState) {
        derivedStateOf {
            val targetIndex = messages.lastIndex
            targetIndex < 0 || listState.layoutInfo.visibleItemsInfo.any { it.index == targetIndex }
        }
    }

    suspend fun scrollQuestionToBottom(questionIndex: Int) {
        if (questionIndex !in messages.indices) return
        listState.scrollToItem(questionIndex)

        val layoutInfo = listState.layoutInfo
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == questionIndex } ?: return
        val viewportHeight = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
        val desiredTop = viewportHeight - itemInfo.size
        val delta = itemInfo.offset - desiredTop
        if (delta != 0) {
            listState.scrollBy(delta.toFloat())
        }
    }

    suspend fun scrollLatestReplyToTop() {
        val latestIndex = messages.lastIndex
        if (latestIndex >= 0) {
            listState.scrollToItem(latestIndex)
        }
    }

    fun sendCurrentInput() {
        if (inputText.isNotEmpty() && activeConfig != null) {
            pendingSendScroll = true
            offerScrollToLatestReply = false
            viewModel.sendMessage(inputText)
            inputText = ""
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    LaunchedEffect(messages.size) {
        if (pendingSendScroll && isLoading && messages.size >= 2) {
            val assistant = messages.last()
            val user = messages[messages.lastIndex - 1]
            if (assistant.role == "assistant" && assistant.content.isEmpty() && user.role == "user") {
                scrollQuestionToBottom(messages.lastIndex - 1)
                pendingSendScroll = false
            }
        }
    }

    LaunchedEffect(messages, isLoading) {
        if (isLoading && pendingQuestionMessageId == null && messages.size >= 2) {
            val assistant = messages.last()
            val user = messages[messages.lastIndex - 1]
            if (assistant.role == "assistant" && assistant.content.isEmpty() && user.role == "user") {
                pendingQuestionMessageId = user.id
            }
        }

        if (!isLoading && pendingQuestionMessageId != null) {
            val targetId = pendingQuestionMessageId ?: return@LaunchedEffect
            val questionIndex = messages.indexOfFirst { it.id == targetId }
            val answerIndex = questionIndex + 1
            if (
                questionIndex >= 0 &&
                    answerIndex in messages.indices &&
                    messages[answerIndex].role == "assistant"
            ) {
                val questionVisible = listState.layoutInfo.visibleItemsInfo.any { it.index == questionIndex }
                if (questionVisible) {
                    listState.scrollToItem(answerIndex)
                    offerScrollToLatestReply = false
                } else {
                    offerScrollToLatestReply = true
                }
            } else {
                offerScrollToLatestReply = false
            }
            pendingQuestionMessageId = null
        }
    }

    LaunchedEffect(latestMessageVisible, offerScrollToLatestReply) {
        if (offerScrollToLatestReply && latestMessageVisible) {
            offerScrollToLatestReply = false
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
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val latestMessageId = messages.lastOrNull()?.id
                        items(
                            items = messages,
                            key = { it.id },
                            contentType = { it.id }
                        ) { message ->
                            val showReplying =
                                isLoading &&
                                    message.role == "assistant" &&
                                    message.content.isEmpty() &&
                                    message.id == latestMessageId

                            if (showReplying) {
                                ReplyingBubble()
                            } else {
                                MessageBubble(message)
                            }
                        }
                    }

                    if (offerScrollToLatestReply && !latestMessageVisible && messages.isNotEmpty()) {
                        SmallFloatingActionButton(
                            onClick = {
                                offerScrollToLatestReply = false
                                coroutineScope.launch { scrollLatestReplyToTop() }
                            },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 20.dp, bottom = 16.dp)
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Jump to latest reply")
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
                    SelectionContainer {
                        MarkdownMessage(
                            markdown = message.content.ifEmpty { "…" },
                            textColor = textColor,
                            codeBg = codeBg,
                            codeText = codeText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownMessage(
    markdown: String,
    textColor: Color,
    codeBg: Color,
    codeText: Color
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        for (block in blocks) {
            when (block) {
                is MarkdownBlock.Heading -> {
                    val textStyle = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    Text(
                        text = buildInlineAnnotatedString(block.text, codeBg, codeText),
                        style = textStyle.copy(color = textColor),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = buildInlineAnnotatedString(block.text, codeBg, codeText),
                        style = MaterialTheme.typography.bodyMedium.copy(color = textColor),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                is MarkdownBlock.BulletList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                        for (item in block.items) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "•",
                                    style = MaterialTheme.typography.bodyMedium.copy(color = textColor)
                                )
                                Text(
                                    text = buildInlineAnnotatedString(item, codeBg, codeText),
                                    style = MaterialTheme.typography.bodyMedium.copy(color = textColor),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                is MarkdownBlock.CodeFence -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(codeBg, shape = MaterialTheme.shapes.small)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = block.code,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = codeText,
                                fontFamily = FontFamily.Monospace
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                is MarkdownBlock.Table -> {
                    val hScroll = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(hScroll)
                    ) {
                        MarkdownTableRow(
                            cells = block.headers,
                            isHeader = true,
                            textColor = textColor,
                            codeBg = codeBg,
                            codeText = codeText
                        )
                        for (row in block.rows) {
                            MarkdownTableRow(
                                cells = row,
                                isHeader = false,
                                textColor = textColor,
                                codeBg = codeBg,
                                codeText = codeText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownTableRow(
    cells: List<String>,
    isHeader: Boolean,
    textColor: Color,
    codeBg: Color,
    codeText: Color
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        for (cell in cells) {
            Box(
                modifier = Modifier
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    .background(if (isHeader) codeBg.copy(alpha = 0.6f) else Color.Transparent)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .width(160.dp)
            ) {
                Text(
                    text = buildInlineAnnotatedString(cell, codeBg, codeText),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = textColor,
                        fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal
                    )
                )
            }
        }
    }
}

private sealed class MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock()
    data class Paragraph(val text: String) : MarkdownBlock()
    data class BulletList(val items: List<String>) : MarkdownBlock()
    data class CodeFence(val code: String) : MarkdownBlock()
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock()
}

private fun parseMarkdownBlocks(markdown: String): List<MarkdownBlock> {
    val blocks = mutableListOf<MarkdownBlock>()
    val lines = markdown.replace("\r\n", "\n").split('\n')
    var i = 0

    while (i < lines.size) {
        val line = lines[i]

        if (line.isBlank()) {
            i++
            continue
        }

        if (line.startsWith("```")) {
            i++
            val codeLines = mutableListOf<String>()
            while (i < lines.size && !lines[i].startsWith("```")) {
                codeLines += lines[i]
                i++
            }
            if (i < lines.size && lines[i].startsWith("```")) i++
            blocks += MarkdownBlock.CodeFence(codeLines.joinToString("\n"))
            continue
        }

        val headingMatch = Regex("^(#{1,6})\\s+(.+)$").find(line)
        if (headingMatch != null) {
            val level = headingMatch.groupValues[1].length
            val text = headingMatch.groupValues[2]
            blocks += MarkdownBlock.Heading(level = level, text = text)
            i++
            continue
        }

        if (line.matches(Regex("^\\s*[-*]\\s+.+$"))) {
            val items = mutableListOf<String>()
            while (i < lines.size && lines[i].matches(Regex("^\\s*[-*]\\s+.+$"))) {
                items += lines[i].replaceFirst(Regex("^\\s*[-*]\\s+"), "")
                i++
            }
            blocks += MarkdownBlock.BulletList(items)
            continue
        }

        if (
            i + 1 < lines.size &&
            line.contains('|') &&
            isMarkdownTableSeparatorLine(lines[i + 1])
        ) {
            val headers = parseMarkdownTableRow(line)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].contains('|') && lines[i].isNotBlank()) {
                val row = parseMarkdownTableRow(lines[i])
                if (row.isNotEmpty()) {
                    rows += row
                }
                i++
            }
            if (headers.isNotEmpty()) {
                blocks += MarkdownBlock.Table(headers = headers, rows = rows)
                continue
            }
        }

        val paragraphLines = mutableListOf<String>()
        while (
            i < lines.size &&
            lines[i].isNotBlank() &&
            !lines[i].startsWith("```") &&
            !lines[i].matches(Regex("^(#{1,6})\\s+.+$")) &&
            !lines[i].matches(Regex("^\\s*[-*]\\s+.+$"))
        ) {
            paragraphLines += lines[i]
            i++
        }
        blocks += MarkdownBlock.Paragraph(paragraphLines.joinToString("\n"))
    }

    return if (blocks.isEmpty()) listOf(MarkdownBlock.Paragraph("")) else blocks
}

private fun isMarkdownTableSeparatorLine(line: String): Boolean {
    val trimmed = line.trim()
    if (!trimmed.contains('|')) return false
    val cells = trimmed.removePrefix("|").removeSuffix("|").split('|')
    if (cells.isEmpty()) return false
    return cells.all { cell ->
        val part = cell.trim()
        part.isNotEmpty() && part.all { it == '-' || it == ':' }
    }
}

private fun parseMarkdownTableRow(line: String): List<String> {
    val trimmed = line.trim().removePrefix("|").removeSuffix("|")
    if (trimmed.isEmpty()) return emptyList()
    return trimmed.split('|').map { it.trim() }
}

private fun buildInlineAnnotatedString(text: String, codeBg: Color, codeText: Color): AnnotatedString {
    val builder = AnnotatedString.Builder()
    var index = 0

    while (index < text.length) {
        if (text.startsWith("**", index)) {
            val end = text.indexOf("**", index + 2)
            if (end > index + 1) {
                builder.pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                builder.append(text.substring(index + 2, end))
                builder.pop()
                index = end + 2
                continue
            }
        }

        if (text.startsWith("*", index)) {
            val end = text.indexOf("*", index + 1)
            if (end > index) {
                builder.pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                builder.append(text.substring(index + 1, end))
                builder.pop()
                index = end + 1
                continue
            }
        }

        if (text.startsWith("`", index)) {
            val end = text.indexOf("`", index + 1)
            if (end > index) {
                builder.pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBg,
                        color = codeText
                    )
                )
                builder.append(text.substring(index + 1, end))
                builder.pop()
                index = end + 1
                continue
            }
        }

        builder.append(text[index])
        index++
    }

    return builder.toAnnotatedString()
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
