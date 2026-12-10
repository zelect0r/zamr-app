package dev.zelect0r.zamr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModuleLogsTest {

    @Test
    fun `logcat line level detection`() {
        assertEquals(LogLevel.INFO, logLevelOf("12-10 03:42:32.423  9950  9950 I AndroidRuntime: Leaving lock profiling enabled"))
        assertEquals(LogLevel.ERROR, logLevelOf("12-10 03:42:32.423  9950  9950 E AndroidRuntime: FATAL EXCEPTION"))
        assertEquals(LogLevel.DEBUG, logLevelOf("12-10 03:42:32.423  9950  9950 D AndroidRuntime: debug"))
        assertEquals(LogLevel.WARN, logLevelOf("12-10 03:42:32.423  9950  9950 W AndroidRuntime: warn"))
        assertEquals(LogLevel.FATAL, logLevelOf("12-10 03:42:32.423  9950  9950 F AndroidRuntime: fatal"))
        assertEquals(LogLevel.VERBOSE, logLevelOf("12-10 03:42:32.423  9950  9950 V AndroidRuntime: verbose"))
    }

    @Test
    fun `dmesg level detection`() {
        assertEquals(LogLevel.FATAL, logLevelOf("[    0.001234] <0> fatal message"))
        assertEquals(LogLevel.ERROR, logLevelOf("[    1.234567] <1> error message"))
        assertEquals(LogLevel.WARN, logLevelOf("[    2.345678] <2> warn message"))
        assertEquals(LogLevel.INFO, logLevelOf("[    3.456789] <3> info message"))
        assertEquals(LogLevel.DEBUG, logLevelOf("[    4.567890] <4> debug message"))
        assertEquals(LogLevel.VERBOSE, logLevelOf("[    5.678901] <7> verbose message"))
    }

    @Test
    fun `keyword fallback`() {
        assertEquals(LogLevel.FATAL, logLevelOf("FATAL EXCEPTION: main"))
        assertEquals(LogLevel.ERROR, logLevelOf("E/AndroidRuntime: crashed"))
        assertEquals(LogLevel.ERROR, logLevelOf("ERROR: something failed"))
        assertEquals(LogLevel.WARN, logLevelOf("W/System: warning"))
        assertEquals(LogLevel.WARN, logLevelOf("WARNING: deprecated"))
        assertEquals(LogLevel.INFO, logLevelOf("I/ActivityTaskManager: displayed"))
        assertEquals(LogLevel.INFO, logLevelOf("INFO: starting"))
        assertEquals(LogLevel.DEBUG, logLevelOf("D/ViewRootImpl: debug"))
        assertEquals(LogLevel.DEBUG, logLevelOf("DEBUG: detail"))
        assertEquals(LogLevel.VERBOSE, logLevelOf("V/Log: verbose"))
        assertEquals(LogLevel.VERBOSE, logLevelOf("VERBOSE: noise"))
    }

    @Test
    fun `garbage lines return null`() {
        assertNull(logLevelOf(""))
        assertNull(logLevelOf("plain text without prefix"))
        assertNull(logLevelOf("---"))
    }
}
