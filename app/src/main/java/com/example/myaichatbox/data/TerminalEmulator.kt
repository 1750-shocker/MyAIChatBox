package com.example.myaichatbox.data

class TerminalEmulator(
    private val columns: Int = 160,
    private val rows: Int = 200
) {
    private val screen: MutableList<CharArray> = MutableList(rows) { blankLine() }

    private var cursorRow: Int = 0
    private var cursorCol: Int = 0
    private var savedRow: Int = 0
    private var savedCol: Int = 0

    private enum class ParseState { Normal, Escape, EscapeCharset, Csi, Osc }
    private var state = ParseState.Normal
    private val csiBuffer = StringBuilder()

    fun reset() {
        for (i in 0 until rows) {
            screen[i] = blankLine()
        }
        cursorRow = 0
        cursorCol = 0
        savedRow = 0
        savedCol = 0
        state = ParseState.Normal
        csiBuffer.setLength(0)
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
    }

    fun render(maxChars: Int, showCursor: Boolean = false): String {
        val snapshot = screen.map { it.copyOf() }.toMutableList()
        if (showCursor) {
            val row = cursorRow.coerceIn(0, rows - 1)
            val col = cursorCol.coerceIn(0, columns - 1)
            snapshot[row][col] = '|'
        }
        val lines = snapshot.map { it.concatToString().trimEnd() }.toMutableList()
        while (lines.size > 1 && lines.last().isEmpty()) {
            lines.removeAt(lines.lastIndex)
        }
        val all = lines.joinToString("\n")
        if (all.length <= maxChars) return all
        return all.takeLast(maxChars)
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
                while (cursorCol < nextStop) {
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
            '(', ')' -> {
                // ESC ( X / ESC ) X : charset designator, consume one extra byte.
                state = ParseState.EscapeCharset
            }
            '>', '=', 'D', 'E', 'M' -> {
                // ignore charset/mode/index control in minimal emulator
                state = ParseState.Normal
            }
            else -> state = ParseState.Normal
        }
    }

    private fun handleCsi(ch: Char) {
        if (ch in '@'..'~') {
            val params = parseParams(csiBuffer.toString())
            applyCsi(ch, params)
            csiBuffer.setLength(0)
            state = ParseState.Normal
            return
        }
        csiBuffer.append(ch)
    }

    private fun handleOsc(ch: Char) {
        // OSC ends at BEL. We only need to skip it.
        if (ch == '\u0007') {
            state = ParseState.Normal
        } else if (ch == '\u001B') {
            // Some terminals use ST (ESC \). Drop ESC and wait for '\'.
            state = ParseState.Escape
        }
    }

    private fun applyCsi(final: Char, params: List<Int?>) {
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
            'm' -> {
                // style/color; ignored in plain text output
            }
            's' -> saveCursor()
            'u' -> restoreCursor()
            else -> {
                // unsupported CSI sequence, ignore
            }
        }
    }

    private fun clearDisplay(mode: Int) {
        when (mode) {
            0 -> {
                clearLineFrom(cursorRow, cursorCol, columns - 1)
                for (r in cursorRow + 1 until rows) {
                    screen[r] = blankLine()
                }
            }
            1 -> {
                for (r in 0 until cursorRow) {
                    screen[r] = blankLine()
                }
                clearLineFrom(cursorRow, 0, cursorCol)
            }
            2, 3 -> {
                for (r in 0 until rows) {
                    screen[r] = blankLine()
                }
                setCursor(0, 0)
            }
        }
    }

    private fun clearLine(mode: Int) {
        when (mode) {
            0 -> clearLineFrom(cursorRow, cursorCol, columns - 1)
            1 -> clearLineFrom(cursorRow, 0, cursorCol)
            2 -> screen[cursorRow] = blankLine()
        }
    }

    private fun clearLineFrom(row: Int, fromCol: Int, toCol: Int) {
        val line = screen[row]
        val from = fromCol.coerceIn(0, columns - 1)
        val to = toCol.coerceIn(0, columns - 1)
        if (from > to) return
        for (c in from..to) {
            line[c] = ' '
        }
    }

    private fun parseParams(raw: String): List<Int?> {
        if (raw.isEmpty()) return emptyList()
        val body = raw.substringAfterLast('?')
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
        cursorCol = (cursorCol + n).coerceAtMost(columns - 1)
    }

    private fun moveLeft(n: Int) {
        cursorCol = (cursorCol - n).coerceAtLeast(0)
    }

    private fun setColumn(col: Int) {
        cursorCol = col.coerceIn(0, columns - 1)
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
        cursorCol = savedCol.coerceIn(0, columns - 1)
    }

    private fun putChar(ch: Char) {
        screen[cursorRow][cursorCol] = ch
        if (cursorCol >= columns - 1) {
            cursorCol = 0
            moveDown(1)
        } else {
            cursorCol++
        }
    }

    private fun scrollUp() {
        screen.removeAt(0)
        screen.add(blankLine())
    }

    private fun blankLine(): CharArray = CharArray(columns) { ' ' }

    private fun List<Int?>.firstOrDefault(defaultValue: Int): Int {
        val value = firstOrNull()
        return if (value == null || value <= 0) defaultValue else value
    }
}
