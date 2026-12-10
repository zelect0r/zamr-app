package dev.zelect0r.zamr.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {

    @Test
    fun `formatSize returns MB with one decimal for sizes of at least 1 MiB`() {
        assertEquals("1.5 MB", formatSize(1024L * 1024L * 3 / 2))
        assertEquals("1.0 MB", formatSize(1024L * 1024L))
        assertEquals("2.0 MB", formatSize(2L * 1024L * 1024L))
    }

    @Test
    fun `formatSize returns KB for sizes below 1 MiB`() {
        assertEquals("0 KB", formatSize(0L))
        assertEquals("1 KB", formatSize(1024L))
        assertEquals("1023 KB", formatSize(1024L * 1024L - 1))
    }

    @Test
    fun `formatShortDate renders sensible date`() {
        // 2024-01-02T03:04:05Z
        val out = formatShortDate(1704164645000L)
        assertEquals("02 Jan 2024", out)
    }
}
