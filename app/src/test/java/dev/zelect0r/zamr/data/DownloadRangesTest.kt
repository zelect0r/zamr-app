package dev.zelect0r.zamr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadRangesTest {

    @Test
    fun `parses a plain content range`() {
        assertEquals(3_752_658L, DownloadRanges.totalFromContentRange("bytes 0-99/3752658"))
    }

    @Test
    fun `parses ranges starting past zero`() {
        assertEquals(3_752_658L, DownloadRanges.totalFromContentRange("bytes 100-199/3752658"))
    }

    @Test
    fun `returns null when total is asterisk`() {
        assertNull(DownloadRanges.totalFromContentRange("bytes 0-99/*"))
    }

    @Test
    fun `returns null for missing or malformed header`() {
        assertNull(DownloadRanges.totalFromContentRange(null))
        assertNull(DownloadRanges.totalFromContentRange(""))
        assertNull(DownloadRanges.totalFromContentRange("bytes abc"))
    }
}
