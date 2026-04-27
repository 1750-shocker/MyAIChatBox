package com.example.myaichatbox.data

data class TerminalCell(
    val char: Char = ' ',
    val fg: Int = COLOR_DEFAULT,
    val bg: Int = COLOR_DEFAULT,
    val bold: Boolean = false,
    val underline: Boolean = false,
    val reverse: Boolean = false
) {
    companion object {
        const val COLOR_DEFAULT = Int.MIN_VALUE
        const val DEFAULT_FG_COLOR = 0xFFE0E0E0.toInt()
        const val DEFAULT_BG_COLOR = 0xFF111418.toInt()

        private val ANSI_16 = intArrayOf(
            0xFF000000.toInt(), // 0  black
            0xFFCD3131.toInt(), // 1  red
            0xFF0DBC79.toInt(), // 2  green
            0xFFE5E510.toInt(), // 3  yellow
            0xFF2472C8.toInt(), // 4  blue
            0xFFBC3FBC.toInt(), // 5  magenta
            0xFF11A8CD.toInt(), // 6  cyan
            0xFFE5E5E5.toInt(), // 7  white
            0xFF666666.toInt(), // 8  bright black
            0xFFF14C4C.toInt(), // 9  bright red
            0xFF23D18B.toInt(), // 10 bright green
            0xFFF5F543.toInt(), // 11 bright yellow
            0xFF3B8EEA.toInt(), // 12 bright blue
            0xFFD670D6.toInt(), // 13 bright magenta
            0xFF29B8DB.toInt(), // 14 bright cyan
            0xFFFFFFFF.toInt()  // 15 bright white
        )

        fun ansiColor(index: Int): Int {
            if (index in 0..15) return ANSI_16[index]
            if (index in 16..231) {
                val n = index - 16
                val r = (n / 36) % 6
                val g = (n / 6) % 6
                val b = n % 6
                fun ch(v: Int) = if (v == 0) 0 else v * 40 + 55
                return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
            }
            if (index in 232..255) {
                val v = (index - 232) * 10 + 8
                return (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
            return DEFAULT_FG_COLOR
        }

        fun trueColor(r: Int, g: Int, b: Int): Int =
            (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

        val BLANK = TerminalCell()
    }
}

data class TerminalSnapshot(
    val cells: Array<Array<TerminalCell>>,
    val cols: Int,
    val rows: Int,
    val cursorRow: Int,
    val cursorCol: Int,
    val showCursor: Boolean,
    val revision: Long
)
