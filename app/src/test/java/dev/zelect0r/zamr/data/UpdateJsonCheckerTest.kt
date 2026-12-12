package dev.zelect0r.zamr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateJsonCheckerTest {

    private fun installed(
        id: String,
        version: String = "v1.0",
        versionCode: Int = 0,
    ) = InstalledModule(
        id = id,
        dir = "data/adb/modules/$id",
        name = id,
        version = version,
        versionCode = versionCode,
        author = "",
        description = "",
        enabled = true,
        hasWebUi = false,
        hasAction = false,
        updateJson = "https://example.com/update.json",
    )

    @Test
    fun `parse accepts standard update JSON`() {
        val raw = """{"version":"v1.2","versionCode":12,"zipUrl":"https://example.com/m.zip","changelog":"https://example.com/c.md"}"""
        val parsed = UpdateJsonChecker.parse(raw)
        assertNotNull(parsed)
        assertEquals("v1.2", parsed?.version)
        assertEquals(12, parsed?.versionCode)
        assertEquals("https://example.com/m.zip", parsed?.zipUrl)
        assertEquals("https://example.com/c.md", parsed?.changelog)
    }

    @Test
    fun `parse ignores extra fields, trims the zip url and defaults missing codes`() {
        val parsed = UpdateJsonChecker.parse("""{"version":"v2","zipUrl":" https://e.com/x.zip ","extra":true}""")
        assertNotNull(parsed)
        assertEquals(0, parsed?.versionCode)
        assertEquals("https://e.com/x.zip", parsed?.zipUrl)
    }

    @Test
    fun `parse rejects payloads without a zip url`() {
        assertNull(UpdateJsonChecker.parse("""{"version":"v2","versionCode":2}"""))
        assertNull(UpdateJsonChecker.parse("not json"))
        assertNull(UpdateJsonChecker.parse(""))
    }

    @Test
    fun `isOutdated compares version codes when both are present`() {
        val at = ExternalUpdate("a", "v2", 2, "https://e.com/a.zip")
        assertTrue(UpdateJsonChecker.isOutdated(installed("a", versionCode = 1), at))
        assertFalse(UpdateJsonChecker.isOutdated(installed("a", versionCode = 2), at))
        assertFalse(UpdateJsonChecker.isOutdated(installed("a", versionCode = 3), at))
    }

    @Test
    fun `isOutdated falls back to version strings when codes are missing`() {
        val at = ExternalUpdate("a", "v1.5", 0, "https://e.com/a.zip")
        assertTrue(UpdateJsonChecker.isOutdated(installed("a", version = "v1.0"), at))
        assertFalse(UpdateJsonChecker.isOutdated(installed("a", version = "v2.0"), at))
        assertFalse(UpdateJsonChecker.isOutdated(installed("a", version = ""), ExternalUpdate("a", "", 0, "https://e.com/a.zip")))
    }
}
