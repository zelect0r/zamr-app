package dev.zelect0r.zamr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleUpdatesTest {

    private fun module(id: String, versionCode: Int, latestCode: Int, latestTs: Double = 10.0) =
        RepoModule(
            id = id,
            versionCode = versionCode,
            versions = listOf(
                ModuleVersion(versionCode = latestCode, timestamp = latestTs),
                ModuleVersion(versionCode = versionCode, timestamp = latestTs - 1.0),
            ),
        )

    private fun installed(id: String, versionCode: Int) = InstalledModule(
        id = id,
        dir = "/data/adb/modules/$id",
        name = id,
        version = "v$versionCode",
        versionCode = versionCode,
        author = "",
        description = "",
        enabled = true,
        hasWebUi = false,
        hasAction = false,
    )

    @Test
    fun `lists outdated modules matched by id`() {
        val result = ModuleUpdates.compute(
            installed = listOf(installed("alpha", 20)),
            modules = listOf(module("alpha", 20, 30)),
        )
        assertEquals(listOf(ModuleUpdates.Update("alpha", 30)), result)
    }

    @Test
    fun `skips modules that are up to date`() {
        val result = ModuleUpdates.compute(
            installed = listOf(installed("alpha", 30)),
            modules = listOf(module("alpha", 30, 30)),
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun `skips installed modules that are not in the repo`() {
        val result = ModuleUpdates.compute(
            installed = listOf(installed("unknown", 1)),
            modules = listOf(module("alpha", 20, 30)),
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun `falls back to matching by versionCode when ids differ`() {
        val result = ModuleUpdates.compute(
            installed = listOf(installed("custom_id", 20)),
            modules = listOf(module("alpha", 20, 30)),
        )
        assertEquals(listOf(ModuleUpdates.Update("alpha", 30)), result)
    }

    @Test
    fun `skips modules without a comparable repo version`() {
        val stale = RepoModule(
            id = "alpha",
            versionCode = null,
            versions = listOf(ModuleVersion(versionCode = null, timestamp = 5.0)),
        )
        val result = ModuleUpdates.compute(
            installed = listOf(installed("alpha", 20)),
            modules = listOf(stale),
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun `handles empty inputs`() {
        assertTrue(ModuleUpdates.compute(emptyList(), emptyList()).isEmpty())
    }
}
