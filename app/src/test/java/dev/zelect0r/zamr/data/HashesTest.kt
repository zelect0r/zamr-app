package dev.zelect0r.zamr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HashesTest {

    private val hex = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

    @Test
    fun `parse extracts sha256 from common formats`() {
        assertEquals(hex, Hashes.parse("sha256:$hex"))
        assertEquals(hex, Hashes.parse("$hex  file.zip"))
        assertEquals(hex, Hashes.parse(hex))
        assertEquals(hex, Hashes.parse("SHA256:$hex".uppercase()))
    }

    @Test
    fun `parse returns null for blank or invalid input`() {
        assertNull(Hashes.parse(null))
        assertNull(Hashes.parse(""))
        assertNull(Hashes.parse("   "))
        assertNull(Hashes.parse("not a hash"))
        assertNull(Hashes.parse("sha256:xyz"))
    }

    @Test
    fun `sha256 of abc is the well-known digest`() {
        assertEquals(hex, Hashes.sha256("abc".toByteArray()))
    }

    @Test
    fun `matches compares file hash with expected value`() {
        val file = File.createTempFile("hashes", ".zip")
        try {
            file.writeBytes("hello world".toByteArray())
            val computed = Hashes.sha256(file)!!

            assertTrue(Hashes.matches(file, computed))
            assertTrue(Hashes.matches(file, "sha256:$computed"))
            assertTrue(Hashes.matches(file, "$computed  file.zip"))
            assertFalse(Hashes.matches(file, "deadbeef".repeat(8)))
            assertFalse(Hashes.matches(file, null))
            assertFalse(Hashes.matches(File(file.path + ".nope"), computed))
        } finally {
            file.delete()
        }
    }
}
