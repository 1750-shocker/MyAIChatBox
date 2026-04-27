package com.example.myaichatbox.data

class TerminalEmulator(
    val cols: Int = 80,
    val rows: Int = 24
) {
    private val mainScreen: MutableList<Array<TerminalCell>> = MutableList(rows) { blankRow() }
    private val altScreen: MutableList<Array<TerminalCell>> = MutableList(rows) { blankRow() }
    private var onAltScreen: Boolean = false
    private val screen: MutableList<Array<TerminalCell>> get() = if (onAltScreen) altScreen else mainScreen

    private var cursorRow: Int = 0
    private var cursorCol: Int = 0
    private var savedRow: Int = 0
    private var savedCol: Int = 0

    private var currentFg: Int = TerminalCell.COLOR_DEFAULT
    private var currentBg: Int = TerminalCell.COLOR_DEFAULT
    private var currentBold: Boolean = false
    private var currentUnderline: Boolean = false
    private var currentReverse: Boolean = false

    private var revision: Long = 0L

    private enum class ParseState { Normal, Escape, EscapeCharset, Csi, Osc }
    private var state = ParseState.Normal
    private val csiBuffer = StringBuilder()

    fun reset() {
        for (i in 0 until rows) {
            mainScreen[i] = blankRow()
            altScreen[i] = blankRow()
        }
        onAltScreen = false
        cursorRow = 0
        cursorCol = 0
        savedRow = 0
        savedCol = 0
        resetAttrs()
        state = ParseState.Normal
        csiBuffer.setLength(0)
        revision++
    }

    fun feed(text: String) {
        for (ch in text) {
            when (state) {
                ParseState.Normal -> handleNormal(ch)
                ParseState.Escape -> handleEscape(ch)
                ParseState.EscapeCharset -> state = ParseState.Normal
                ParseState.Csi -> handleCsi(ch)
                ParseState.Osc -> handleOsc(ch)
            }
        }
        revision++
    }

    fun snapshot(showCursor: Boolean): TerminalSnapshot {
        val copy = Array(rows) { r -> screen[r].copyOf() }
        return TerminalSnapshot(
            cells = copy,
            cols = cols,
            rows = rows,
            cursorRow = cursorRow.coerceIn(0, rows - 1),
            cursorCol = cursorCol.coerceIn(0, cols - 1),
            showCursor = showCursor,
            revision = revision
        )
    }

    private fun handleNormal(ch: Char) {
        when (ch) {
            '\u001B' -> state = ParseState.Escape
            '\n' -> {
                cursorCol = 0
                moveDown(1)
            }
            '\r' -> cursorCol = 0
            '\b' -> cursorCol = (cursorCol - 1).coerceAtLeast(0)
            '\t' -> {
                val nextStop = ((cursorCol / 8) + 1) * 8
                while (cursorCol < nextStop && cursorCol < cols - 1) {
                    putChar(' ')
                }
            }
            else -> {
                if (ch >= ' ') {
                    putChar(ch)
                }
            }
        }
    }

    private fun handleEscape(ch: Char) {
        when (ch) {
            '[' -> {
                csiBuffer.setLength(0)
                state = ParseState.Csi
            }
            ']' -> state = ParseState.Osc
            '7' -> {
                saveCursor()
                state = ParseState.Normal
            }
            '8' -> {
                restoreCursor()
                state = ParseState.Normal
            }
            'c' -> {
                reset()
                state = ParseState.Normal
            }
            '(', ')' -> state = ParseState.EscapeCharset
            '>', '=', 'D', 'E', 'M' -> state = ParseState.Normal
            else -> state = ParseState.Normal
        }
    }

    private fun handleCsi(ch: Char) {
        if (ch in '@'..'~') {
            val raw = csiBuffer.toString()
            val params = parseParams(raw)
            applyCsi(ch, params, raw.startsWith('?'))
            csiBuffer.setLength(0)
            state = ParseState.Normal
            return
        }
        csiBuffer.append(ch)
    }

    private fun handleOsc(ch: Char) {
        if (ch == '\u0007') {
            state = ParseState.Normal
        } else if (ch == '\u001B') {
            state = ParseState.Escape
        }
    }

    private fun applyCsi(final: Char, params: List<Int?>, private_: Boolean) {
        when (final) {
            'A' -> moveUp(params.firstOrDefault(1))
            'B' -> moveDown(params.firstOrDefault(1))
            'C' -> moveRight(params.firstOrDefault(1))
            'D' -> moveLeft(params.firstOrDefault(1))
            'G' -> setColumn(params.firstOrDefault(1) - 1)
            'd' -> setRow(params.firstOrDefault(1) - 1)
            'H', 'f' -> {
                val row = params.getOrNull(0) ?: 1
                val col = params.getOrNull(1) ?: 1
                setCursor(row - 1, col - 1)
            }
            'J' -> clearDisplay(params.firstOrDefault(0))
            'K' -> clearLine(params.firstOrDefault(0))
            'm' -> applySgr(params)
            's' -> saveCursor()
            'u' -> restoreCursor()
            'h' -> handleModeSet(params, true, private_)
            'l' -> handleModeSet(params, false, private_)
            else -> { /* unsupported */ }
        }
    }

    private fun applySgr(params: List<Int?>) {
        if (params.isEmpty()) {
            resetAttrs()
            return
        }
        var i = 0
        while (i < params.size) {
            val p = params[i] ?: 0
            when {
                p == 0 -> resetAttrs()
                p == 1 -> currentBold = true
                p == 4 -> currentUnderline = true
                p == 7 -> currentReverse = true
                p == 22 -> currentBold = false
                p == 24 -> currentUnderline = false
                p == 27 -> currentReverse = false
                p in 30..37 -> currentFg = TerminalCell.ansiColor(p - 30)
                p == 38 -> {
                    val mode = params.getOrNull(i + 1)
                    when (mode) {
                        5 -> {
                            currentFg = TerminalCell.ansiColor(params.getOrNull(i + 2) ?: 0)
                            i += 2
                        }
                        2 -> {
                            currentFg = TerminalCell.trueColor(
                                params.getOrNull(i + 2) ?: 0,
                                params.getOrNull(i + 3) ?: 0,
                                params.getOrNull(i + 4) ?: 0
                            )
                            i += 4
                        }
                    }
                }
                p == 39 -> currentFg = TerminalCell.COLOR_DEFAULT
                p in 40..47 -> currentBg = TerminalCell.ansiColor(p - 40)
                p == 48 -> {
                    val mode = params.getOrNull(i + 1)
                    when (mode) {
                        5 -> {
                            currentBg = TerminalCell.ansiColor(params.getOrNull(i + 2) ?: 0)
                            i += 2
                        }
                        2 -> {
                            currentBg = TerminalCell.trueColor(
                                params.getOrNull(i + 2) ?: 0,
                                params.getOrNull(i + 3) ?: 0,
                                params.getOrNull(i + 4) ?: 0
                            )
                            i += 4
                        }
                    }
                }
                p == 49 -> currentBg = TerminalCell.COLOR_DEFAULT
                p in 90..97 -> currentFg = TerminalCell.ansiColor(p - 90 + 8)
                p in 100..107 -> currentBg = TerminalCell.ansiColor(p - 100 + 8)
            }
            i++
        }
    }

    private fun handleModeSet(params: List<Int?>, enable: Boolean, private_: Boolean) {
        if (!private_) return
        when (params.firstOrNull()) {
            1049, 47, 1047 -> {
                if (enable && !onAltScreen) {
                    savedRow = cursorRow
                    savedCol = cursorCol
                    onAltScreen = true
                    for (i in 0 until rows) altScreen[i] = blankRow()
                    cursorRow = 0
                    cursorCol = 0
                } else if (!enable && onAltScreen) {
                    onAltScreen = false
                    cursorRow = savedRow.coerceIn(0, rows - 1)
                    cursorCol = savedCol.coerceIn(0, cols - 1)
                }
            }
            else -> { /* 25 cursor visibility, others: ignore */ }
        }
    }

    private fun clearDisplay(mode: Int) {
        when (mode) {
            0 -> {
                clearLineFrom(cursorRow, cursorCol, cols - 1)
                for (r in cursorRow + 1 until rows) {
                    screen[r] = eraseRow()
                }
            }
            1 -> {
                for (r in 0 until cursorRow) {
                    screen[r] = eraseRow()
                }
                clearLineFrom(cursorRow, 0, cursorCol)
            }
            2, 3 -> {
                for (r in 0 until rows) {
                    screen[r] = eraseRow()
                }
                setCursor(0, 0)
            }
        }
    }

    private fun clearLine(mode: Int) {
        when (mode) {
            0 -> clearLineFrom(cursorRow, cursorCol, cols - 1)
            1 -> clearLineFrom(cursorRow, 0, cursorCol)
            2 -> screen[cursorRow] = eraseRow()
        }
    }

    private fun clearLineFrom(row: Int, fromCol: Int, toCol: Int) {
        val line = screen[row]
        val from = fromCol.coerceIn(0, cols - 1)
        val to = toCol.coerceIn(0, cols - 1)
        if (from > to) return
        val erase = eraseCell()
        for (c in from..to) {
            line[c] = erase
        }
    }

    private fun parseParams(raw: String): List<Int?> {
        if (raw.isEmpty()) return emptyList()
        val body = if (raw.startsWith('?')) raw.substring(1) else raw
        if (body.isEmpty()) return emptyList()
        return body.split(';').map { token ->
            if (token.isEmpty()) null else token.toIntOrNull()
        }
    }

    private fun moveUp(n: Int) {
        cursorRow = (cursorRow - n).coerceAtLeast(0)
    }

    private fun moveDown(n: Int) {
        repeat(n) {
            if (cursorRow >= rows - 1) {
                scrollUp()
            } else {
                cursorRow++
            }
        }
    }

    private fun moveRight(n: Int) {
        cursorCol = (cursorCol + n).coerceAtMost(cols - 1)
    }

    private fun moveLeft(n: Int) {
        cursorCol = (cursorCol - n).coerceAtLeast(0)
    }

    private fun setColumn(col: Int) {
        cursorCol = col.coerceIn(0, cols - 1)
    }

    private fun setRow(row: Int) {
        cursorRow = row.coerceIn(0, rows - 1)
    }

    private fun setCursor(row: Int, col: Int) {
        setRow(row)
        setColumn(col)
    }

    private fun saveCursor() {
        savedRow = cursorRow
        savedCol = cursorCol
    }

    private fun restoreCursor() {
        cursorRow = savedRow.coerceIn(0, rows - 1)
        cursorCol = savedCol.coerceIn(0, cols - 1)
    }

    private fun putChar(ch: Char) {
        screen[cursorRow][cursorCol] = makeCell(ch)
        if (cursorCol >= cols - 1) {
            cursorCol = 0
            moveDown(1)
        } else {
            cursorCol++
        }
    }

    private fun scrollUp() {
        screen.removeAt(0)
        screen.add(eraseRow())
    }

    private fun resetAttrs() {
        currentFg = TerminalCell.COLOR_DEFAULT
        currentBg = TerminalCell.COLOR_DEFAULT
        currentBold = false
        currentUnderline = false
        currentReverse = false
    }

    private fun makeCell(ch: Char): TerminalCell = TerminalCell(
        char = ch,
        fg = currentFg,
        bg = currentBg,
        bold = currentBold,
        underline = currentUnderline,
        reverse = currentReverse
    )

    private fun eraseCell(): TerminalCell = TerminalCell(
        char = ' ',
        fg = TerminalCell.COLOR_DEFAULT,
        bg = currentBg
    )

    private fun blankRow(): Array<TerminalCell> = Array(cols) { TerminalCell.BLANK }

    private fun eraseRow(): Array<TerminalCell> {
        val cell = eraseCell()
        return Array(cols) { cell }
    }

    private fun List<Int?>.firstOrDefault(defaultValue: Int): Int {
        val value = firstOrNull()
        return if (value == null || value <= 0) defaultValue else value
    }
}
