package dev.zelect0r.zamr.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class NormalizeModuleNameTest {

    @Test
    fun `plain names lowercase and strip punctuation`() {
        assertEquals("hybridmount", normalizeModuleName("Hybrid Mount"))
        assertEquals("integritybox", normalizeModuleName("Integrity Box"))
        assertEquals("zygisknextv10", normalizeModuleName("Zygisk Next v1.0"))
    }

    @Test
    fun `symbol-only names normalize to empty`() {
        assertEquals("", normalizeModuleName("-𝗔𝗦𝗕 🛸"))
        assertEquals("", normalizeModuleName(".𝙄𝙣𝙩𝙚𝙜𝙧𝙞𝙩𝙮 𝘽𝙤𝙭 📦"))
        assertEquals("", normalizeModuleName("🚀✨"))
    }

    @Test
    fun `mixed names keep only ascii letters and digits`() {
        assertEquals("autoboost", normalizeModuleName("Auto 𝗔𝗦𝗕 Boost"))
        assertEquals("v65", normalizeModuleName("V65 🛸"))
    }
}
