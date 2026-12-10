package dev.zelect0r.zamr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun `normalizeVersion strips prefixes and suffixes`() {
        assertEquals("0.1.3", AppUpdateChecker.normalizeVersion("v0.1.3"))
        assertEquals("1.2.3", AppUpdateChecker.normalizeVersion("V1.2.3-beta.1"))
        assertEquals("0.1.2", AppUpdateChecker.normalizeVersion("0.1.2+meta"))
        assertEquals("0.1.2", AppUpdateChecker.normalizeVersion(" v0.1.2 "))
    }

    @Test
    fun `isNewer compares numerically`() {
        assertTrue(AppUpdateChecker.isNewer("v0.1.3", "0.1.2"))
        assertFalse(AppUpdateChecker.isNewer("0.1.2", "v0.1.3"))
        assertFalse(AppUpdateChecker.isNewer("0.1.3", "0.1.3"))
        assertTrue(AppUpdateChecker.isNewer("0.1.10", "0.1.9"))
        assertTrue(AppUpdateChecker.isNewer("0.10.0", "0.9.99"))
        assertFalse(AppUpdateChecker.isNewer("0.9.0", "0.10.0"))
    }
}
