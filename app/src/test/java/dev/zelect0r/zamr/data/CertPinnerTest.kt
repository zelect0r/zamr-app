package dev.zelect0r.zamr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CertPinnerTest {

    @Test
    fun `pins cover all hosts the app talks to`() {
        assertTrue(CertPinner.PINS.containsKey("zelect0r.github.io"))
        assertTrue(CertPinner.PINS.containsKey("raw.githubusercontent.com"))
        assertTrue(CertPinner.PINS.containsKey("api.github.com"))
    }

    @Test
    fun `every pin is a base64-encoded SHA-256 SPKI hash`() {
        // Base64 of a 32-byte SHA-256 digest is always 44 characters.
        assertTrue(CertPinner.PINS.values.all { it.length == 44 })
    }

    @Test
    fun `pins contain the documented SPKI hashes`() {
        assertEquals(
            "hh8w9scWTKIE1jzFVWrR8UR+k6mwnz51Mz0iTzttIOA=",
            CertPinner.PINS["zelect0r.github.io"],
        )
        assertEquals(
            "hh8w9scWTKIE1jzFVWrR8UR+k6mwnz51Mz0iTzttIOA=",
            CertPinner.PINS["raw.githubusercontent.com"],
        )
        assertEquals(
            "P5437A6f5e2OnunPOzNhRV2iWeOE1XGTN9xskQ53yTk=",
            CertPinner.PINS["api.github.com"],
        )
    }
}
