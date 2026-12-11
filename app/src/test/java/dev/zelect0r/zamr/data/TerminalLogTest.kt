package dev.zelect0r.zamr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalLogTest {

    @Test
    fun `append adds a line at the end`() {
        val result = TerminalLog.append(listOf("a", "b"), "c")
        assertEquals(listOf("a", "b", "c"), result)
    }

    @Test
    fun `append on an empty list creates a single line`() {
        assertEquals(listOf("x"), TerminalLog.append(emptyList(), "x"))
    }

    @Test
    fun `append caps the buffer at the configured maximum`() {
        val result = TerminalLog.append(listOf("a", "b", "c"), "d", maxLines = 3)
        assertEquals(listOf("b", "c", "d"), result)
    }

    @Test
    fun `default maximum is applied when not specified`() {
        val lines = (1..TerminalLog.DEFAULT_MAX_LINES + 5).map { "line$it" }
        val result = TerminalLog.append(lines, "last")
        assertEquals(TerminalLog.DEFAULT_MAX_LINES, result.size)
        assertEquals("last", result.last())
        // 2006 lines in, 2000 kept -> the six oldest (line1..line6) fall off.
        assertEquals("line7", result.first())
    }

    @Test
    fun `buffer never exceeds the maximum even with many appends`() {
        var lines = emptyList<String>()
        for (i in 1..5000) {
            lines = TerminalLog.append(lines, "line$i", maxLines = 100)
        }
        assertEquals(100, lines.size)
        assertEquals("line5000", lines.last())
        assertTrue(lines.first().startsWith("line490"))
    }
}
