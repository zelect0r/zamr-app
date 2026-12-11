package dev.zelect0r.zamr.ui

import dev.zelect0r.zamr.data.InstalledModule
import dev.zelect0r.zamr.data.RepoModule
import org.junit.Assert.assertEquals
import org.junit.Test

class InstalledFirstGroupTest {

    private fun row(repo: RepoModule?, installed: InstalledModule?) = ModuleRow(repo, installed)

    private fun repo(id: String = "r") = RepoModule(id = id, name = id)

    private fun installed(id: String = "i") = InstalledModule(
        id = id,
        dir = "data/adb/modules/$id",
        name = id,
        version = "v1.0",
        versionCode = 1,
        author = "",
        description = "",
        enabled = true,
        hasWebUi = false,
        hasAction = false,
    )

    @Test
    fun `installed repo modules come first`() {
        assertEquals(0, installedFirstGroup(row(repo(), installed())))
    }

    @Test
    fun `third-party modules come second`() {
        assertEquals(1, installedFirstGroup(row(null, installed())))
    }

    @Test
    fun `not-installed repo modules come last`() {
        assertEquals(2, installedFirstGroup(row(repo(), null)))
    }
}
