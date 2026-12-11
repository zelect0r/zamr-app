package dev.zelect0r.zamr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstalledModuleTest {

    private fun shellOutput(moduleProp: String?, extra: String = "", dateLine: String = "###DATE 1704164645"): String {
        val prop = moduleProp?.let { "###BEGIN /data/adb/modules/testmod\n$it" } ?: "###BEGIN /data/adb/modules/testmod\n###FOREIGN"
        return "$prop\n$extra###SIZE 1234\n$dateLine\n###END"
    }

    @Test
    fun `module with module prop parses fully`() {
        val raw = shellOutput(
            moduleProp = "id=foo_mod\nname=Foo Module\nversion=v2.0\nversionCode=42\nauthor=Jane\n" +
                "description=A test module.",
        )
        val list = InstalledModules.parse(raw)
        assertEquals(1, list.size)
        val m = list[0]
        assertEquals("foo_mod", m.id)
        assertEquals("data/adb/modules/testmod", m.dir)
        assertEquals("Foo Module", m.name)
        assertEquals("v2.0", m.version)
        assertEquals(42, m.versionCode)
        assertEquals("Jane", m.author)
        assertEquals("A test module.", m.description)
        assertTrue(m.enabled)
        assertFalse(m.hasWebUi)
        assertFalse(m.foreign)
        assertEquals(1234L * 1024L, m.sizeBytes)
        assertEquals(1704164645L * 1000L, m.installedAt)
    }

    @Test
    fun `module without module prop falls back to placeholder values`() {
        val list = InstalledModules.parse(shellOutput(moduleProp = null))
        assertEquals(1, list.size)
        val m = list[0]
        assertEquals("testmod", m.id)
        assertEquals("testmod", m.name)
        assertEquals("?", m.version)
        assertEquals(0, m.versionCode)
        assertEquals("", m.author)
        assertEquals("", m.description)
        assertTrue(m.enabled)
        assertTrue(m.foreign)
        assertEquals(1234L * 1024L, m.sizeBytes)
    }

    @Test
    fun `disabled webui action and zero date flags are parsed`() {
        val raw = shellOutput(
            moduleProp = "id=bar_mod\nname=Bar\nversion=v1.0\nversionCode=7\n",
            extra = "###DISABLED\n###WEBUI\n###ACTION\n",
            dateLine = "###DATE 0",
        )
        val list = InstalledModules.parse(raw)
        assertEquals(1, list.size)
        val m = list[0]
        assertFalse(m.enabled)
        assertTrue(m.hasWebUi)
        assertTrue(m.hasAction)
        assertEquals(0L, m.installedAt)
    }
}
