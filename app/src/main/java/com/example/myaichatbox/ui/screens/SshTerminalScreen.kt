package com.example.myaichatbox.ui.screens

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.view.KeyEvent
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.myaichatbox.data.TerminalCell
import com.example.myaichatbox.data.TerminalSnapshot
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
    val snapshot by viewModel.terminalSnapshot.collectAsState()
    val fontSizeSp by viewModel.fontSizeSp.collectAsState()

    var imeBridgeText by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var ctrlArmed by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    val rootView = LocalView.current
    DisposableEffect(rootView) {
        rootView.isFocusableInTouchMode = true
        val keyListener = View.OnKeyListener { _, keyCode, event ->
            if (event.action == KeyEvent.ACTION_DOWN) {
                when (keyCode) {
                    KeyEvent.KEYCODE_VOLUME_UP -> { viewModel.increaseFontSize(); true }
                    KeyEvent.KEYCODE_VOLUME_DOWN -> { viewModel.decreaseFontSize(); true }
                    else -> false
                }
            } else if (event.action == KeyEvent.ACTION_UP &&
                       (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) {
                true
            } else false
        }
        rootView.setOnKeyListener(keyListener)
        onDispose { rootView.setOnKeyListener(null) }
    }

    LaunchedEffect(serverId) {
        viewModel.selectServer(serverId)
        if (connectionState != SshConnectionState.Connected) {
            viewModel.connect(serverId)
        }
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
                                    SshConnectionState.Connected -> "已连接 · ${fontSizeSp.toInt()}sp"
                                    SshConnectionState.Connecting -> "连接中…"
                                    SshConnectionState.Disconnected -> "未连接 · ${fontSizeSp.toInt()}sp"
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
                    .background(Color(TerminalCell.DEFAULT_BG_COLOR))
                    .imePadding()
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(connectionState) {
                            detectTapGestures {
                                if (connectionState == SshConnectionState.Connected) {
                                    focusRequester.requestFocus()
                                    keyboardController?.show()
                                }
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        TerminalCanvas(
                            snapshot = snapshot,
                            fontSizeSp = fontSizeSp,
                            onResize = { cols, rows -> viewModel.resizeTerminal(cols, rows) }
                        )
                    }

                    BasicTextField(
                        value = imeBridgeText,
                        onValueChange = { newValue ->
                            if (connectionState != SshConnectionState.Connected) {
                                imeBridgeText = trimImeBridgeBuffer(newValue)
                                return@BasicTextField
                            }
                            if (ctrlArmed && newValue.length > imeBridgeText.length) {
                                val added = newValue.substring(imeBridgeText.length)
                                val first = added.first()
                                val code = first.uppercaseChar().code
                                val toSend = if (code in 'A'.code..'Z'.code) {
                                    (code - 'A'.code + 1).toChar().toString()
                                } else {
                                    first.toString()
                                }
                                viewModel.sendRawInput(toSend)
                                ctrlArmed = false
                                val rest = added.drop(1)
                                if (rest.isNotEmpty()) {
                                    viewModel.sendRawInput(rest.replace("\n", "\r"))
                                }
                                imeBridgeText = ""
                                return@BasicTextField
                            }
                            forwardInputDelta(imeBridgeText, newValue) { delta ->
                                viewModel.sendRawInput(delta)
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
                    ctrlArmed = ctrlArmed,
                    onSend = { seq ->
                        viewModel.sendRawInput(seq)
                        focusRequester.requestFocus()
                        keyboardController?.show()
                    },
                    onCtrlToggle = {
                        ctrlArmed = !ctrlArmed
                        if (ctrlArmed) {
                            focusRequester.requestFocus()
                            keyboardController?.show()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun TerminalCanvas(
    snapshot: TerminalSnapshot,
    fontSizeSp: Float,
    onResize: (cols: Int, rows: Int) -> Unit
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current

    val (cols, rows) = remember(
        configuration.orientation,
        configuration.screenHeightDp,
        configuration.screenWidthDp,
        fontSizeSp
    ) {
        val tmpPaint = Paint().apply {
            typeface = Typeface.MONOSPACE
            isAntiAlias = true
            letterSpacing = -0.05f
            textSize = fontSizeSp * density.density
        }
        val cellW = tmpPaint.measureText("M".repeat(20)) / 20f
        val cellH = tmpPaint.fontSpacing
        val screenWidthPx = with(density) { configuration.screenWidthDp.dp.toPx() }
        val screenHeightPx = with(density) { configuration.screenHeightDp.dp.toPx() }
        val reservedPx = with(density) { 130.dp.toPx() }
        val padPx = with(density) { 12.dp.toPx() }
        val availW = (screenWidthPx - padPx).coerceAtLeast(cellW * 20)
        val availH = (screenHeightPx - reservedPx).coerceAtLeast(cellH * 10)
        val c = (availW / cellW).toInt().coerceIn(20, 200)
        val r = (availH / cellH).toInt().coerceIn(10, 80)
        c to r
    }

    LaunchedEffect(cols, rows) { onResize(cols, rows) }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            TerminalRenderView(ctx).also {
                it.setFontSizeSp(fontSizeSp)
                it.update(snapshot)
            }
        },
        update = { v ->
            v.setFontSizeSp(fontSizeSp)
            v.update(snapshot)
        }
    )
}

private class TerminalRenderView(context: Context) : View(context) {
    private val textPaint = Paint().apply {
        typeface = Typeface.MONOSPACE
        isAntiAlias = true
        letterSpacing = -0.05f
        textSize = 13f * resources.displayMetrics.density
    }
    private val boldPaint = Paint(textPaint).apply { isFakeBoldText = true }
    private val rectPaint = Paint()

    private var snapshot: TerminalSnapshot? = null
    private var cellW: Float = 0f
    private var cellH: Float = 0f
    private var baseline: Float = 0f

    init {
        recalcMetrics()
    }

    fun setFontSizeSp(sp: Float) {
        val px = sp * resources.displayMetrics.density
        if (textPaint.textSize != px) {
            textPaint.textSize = px
            boldPaint.textSize = px
            recalcMetrics()
            invalidate()
        }
    }

    fun update(s: TerminalSnapshot) {
        snapshot = s
        invalidate()
    }

    private fun recalcMetrics() {
        cellW = textPaint.measureText("M".repeat(20)) / 20f
        cellH = textPaint.fontSpacing
        baseline = -textPaint.fontMetrics.ascent
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        val s = snapshot ?: return
        if (cellW <= 0 || cellH <= 0) return

        rectPaint.color = TerminalCell.DEFAULT_BG_COLOR
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), rectPaint)

        val visibleRows = ((height / cellH).toInt()).coerceIn(1, s.rows)
        val rowOffset = s.rows - visibleRows
        val maxCol = minOf(s.cols, ((width / cellW).toInt()).coerceAtLeast(0))

        for (r in 0 until visibleRows) {
            val row = s.cells[rowOffset + r]
            val y = r * cellH

            var c = 0
            while (c < maxCol) {
                val bg = effectiveBg(row[c])
                if (bg != TerminalCell.DEFAULT_BG_COLOR) {
                    var end = c + 1
                    while (end < maxCol && effectiveBg(row[end]) == bg) end++
                    rectPaint.color = bg
                    canvas.drawRect(c * cellW, y, end * cellW, y + cellH, rectPaint)
                    c = end
                } else c++
            }

            for (col in 0 until maxCol) {
                val cell = row[col]
                if (cell.char == ' ') continue
                val paint = if (cell.bold) boldPaint else textPaint
                paint.color = effectiveFg(cell)
                paint.isUnderlineText = cell.underline
                canvas.drawText(cell.char.toString(), col * cellW, y + baseline, paint)
            }
        }

        if (s.showCursor) {
            val cursorVisRow = s.cursorRow - rowOffset
            if (cursorVisRow in 0 until visibleRows && s.cursorCol < maxCol) {
                rectPaint.color = 0x99FFFFFF.toInt()
                val x = s.cursorCol * cellW
                val y = cursorVisRow * cellH
                canvas.drawRect(x, y, x + cellW, y + cellH, rectPaint)
            }
        }
    }

    private fun effectiveFg(cell: TerminalCell): Int {
        val fg = if (cell.fg == TerminalCell.COLOR_DEFAULT) TerminalCell.DEFAULT_FG_COLOR else cell.fg
        val bg = if (cell.bg == TerminalCell.COLOR_DEFAULT) TerminalCell.DEFAULT_BG_COLOR else cell.bg
        return if (cell.reverse) bg else fg
    }

    private fun effectiveBg(cell: TerminalCell): Int {
        val fg = if (cell.fg == TerminalCell.COLOR_DEFAULT) TerminalCell.DEFAULT_FG_COLOR else cell.fg
        val bg = if (cell.bg == TerminalCell.COLOR_DEFAULT) TerminalCell.DEFAULT_BG_COLOR else cell.bg
        return if (cell.reverse) fg else bg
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
    ctrlArmed: Boolean,
    onSend: (String) -> Unit,
    onCtrlToggle: () -> Unit
) {
    val keys = remember {
        listOf(
            "↑" to "\u001B[A",
            "↓" to "\u001B[B",
            "←" to "\u001B[D",
            "→" to "\u001B[C",
            "Enter" to "\r",
            "Tab" to "\t",
            "Esc" to "\u001B",
            "Space" to " "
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
            AssistChip(
                onClick = { onCtrlToggle() },
                label = {
                    Text(
                        if (ctrlArmed) "Ctrl …" else "Ctrl",
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                enabled = enabled,
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = if (ctrlArmed) Color(0xFFFFB300) else MaterialTheme.colorScheme.surfaceContainerHighest,
                    labelColor = if (ctrlArmed) Color.Black else MaterialTheme.colorScheme.onSurface
                )
            )
        }
    }
}
