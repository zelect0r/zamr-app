package dev.zelect0r.zamr.ui

import dev.zelect0r.zamr.data.ExternalUpdate
import dev.zelect0r.zamr.data.InstalledModule
import dev.zelect0r.zamr.data.ModuleVersion
import dev.zelect0r.zamr.data.RepoModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildRowsTest {

    private fun installed(
        id: String,
        name: String = id,
        versionCode: Int = 0,
        foreign: Boolean = false,
    ) = InstalledModule(
        id = id,
        dir = "data/adb/modules/$id",
        name = name,
        version = "v1.0",
        versionCode = versionCode,
        author = "",
        description = "",
        enabled = true,
        hasWebUi = false,
        hasAction = false,
        foreign = foreign,
    )

    private fun repo(
        id: String,
        name: String = id,
        versionCode: Int? = null,
    ) = RepoModule(
        id = id,
        name = name,
        versionCode = versionCode,
    )

    @Test
    fun `symbol-only names never pair`() {
        val repoModules = listOf(repo("integrity-box", name = ".𝙄𝙣𝙩𝙚𝙜𝙧𝙞𝙩𝙮 𝘽𝙤𝙭 📦", versionCode = 52000))
        val installed = listOf(installed("autosystemboost", name = "-𝗔𝗦𝗕 🛸", versionCode = 650))

        val rows = buildRows(repoModules, installed)

        assertEquals(2, rows.size)
        val repoRow = rows.first { it.repo != null }
        val thirdPartyRow = rows.first { it.repo == null }
        assertNull(repoRow.installed)
        assertEquals(installed[0], thirdPartyRow.installed)
    }

    @Test
    fun `plain normalized name pairs`() {
        val repoModules = listOf(repo("hybrid-mount", name = "Hybrid Mount"))
        val installed = listOf(installed("hybrid_mount", name = "Hybrid Mount"))

        val rows = buildRows(repoModules, installed)

        assertEquals(1, rows.size)
        assertEquals("hybrid-mount", rows[0].repo?.id)
        assertEquals("hybrid_mount", rows[0].installed?.id)
    }

    @Test
    fun `exact folder id is a fallback`() {
        val repoModules = listOf(repo("zygisk-detach"))
        val installed = listOf(installed("zygisk-detach", name = "Zygisk Detach (custom)"))

        val rows = buildRows(repoModules, installed)

        assertEquals(1, rows.size)
        assertNotNull(rows[0].installed)
    }

    @Test
    fun `unambiguous versionCode pairs as last resort`() {
        val repoModules = listOf(repo("mystery-mod", name = "Mystery Mod", versionCode = 42))
        val installed = listOf(installed("some_other_folder", name = "Completely Different", versionCode = 42))

        val rows = buildRows(repoModules, installed)

        assertEquals(1, rows.size)
        assertEquals("mystery-mod", rows[0].repo?.id)
        assertEquals("some_other_folder", rows[0].installed?.id)
    }

    @Test
    fun `unmatched installed module stays third-party`() {
        val repoModules = listOf(repo("known", name = "Known Module"))
        val installed = listOf(
            installed("known_dir", name = "Known Module"),
            installed("rogue", name = "Rogue Module"),
        )

        val rows = buildRows(repoModules, installed)

        assertEquals(2, rows.size)
        val thirdParty = rows.first { it.repo == null }
        assertEquals("rogue", thirdParty.installed?.id)
    }

    @Test
    fun `ambiguous equal names do not pair`() {
        val repoModules = listOf(repo("one", name = "My Module"), repo("two", name = "My Module"))
        val installed = listOf(installed("dir_a", name = "My Module"))

        val rows = buildRows(repoModules, installed)

        assertEquals(3, rows.size)
        // The installed module stays unpaired as a third-party row.
        assertEquals(1, rows.count { it.repo == null && it.installed != null })
        // And no repo module is falsely paired with it.
        assertEquals(0, rows.count { it.repo != null && it.installed != null })
    }

    @Test
    fun `foreign module with newer updateJson update is flagged`() {
        val m = installed("foo", versionCode = 1)
        val external = ExternalUpdate("foo", "v2.0", 2, "https://example.com/foo.zip")

        val rows = buildRows(emptyList(), listOf(m), mapOf("foo" to external))

        assertEquals(1, rows.size)
        assertEquals("foo", rows[0].id)
        assertEquals(external, rows[0].externalUpdate)
        assertTrue(rows[0].updateAvailable)
        assertEquals("v2.0", rows[0].latestVersion)
        assertEquals(2, rows[0].latestVersionCode)
    }

    @Test
    fun `foreign module without update information is not flagged`() {
        val m = installed("bar", versionCode = 1)

        val rows = buildRows(emptyList(), listOf(m))

        assertEquals(1, rows.size)
        assertNull(rows[0].externalUpdate)
        assertFalse(rows[0].updateAvailable)
    }

    @Test
    fun `repo module keeps feed priority over updateJson`() {
        val mod = RepoModule(
            id = "magisk-mod",
            name = "Magic Module",
            versionCode = 10,
            versions = listOf(ModuleVersion(version = "v1.0", versionCode = 10)),
        )
        val installed = listOf(installed("magisk-mod", name = "Magic Module", versionCode = 1))
        val external = ExternalUpdate("magisk-mod", "v3", 30, "https://example.com/magic.zip")

        val rows = buildRows(listOf(mod), installed, mapOf("magisk-mod" to external))

        assertEquals(1, rows.size)
        assertTrue(rows[0].updateAvailable)
        // The repo feed decides the target version.
        assertEquals(10, rows[0].latestVersionCode)
    }
}
