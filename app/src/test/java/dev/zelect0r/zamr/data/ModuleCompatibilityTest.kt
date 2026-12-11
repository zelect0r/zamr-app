package dev.zelect0r.zamr.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleCompatibilityTest {

    private fun module(
        id: String = "demo",
        maxApi: Int? = null,
        versionCode: Int? = null,
    ) = RepoModule(id = id, maxApi = maxApi, versionCode = versionCode)

    @Test
    fun `compareVersions compares numeric dot parts`() {
        assertTrue(ModuleCompatibility.compareVersions("v2.1.4", "v2.1.5") < 0)
        assertTrue(ModuleCompatibility.compareVersions("1.0", "1.0.0") == 0)
        assertTrue(ModuleCompatibility.compareVersions("10.0", "9.9.9") > 0)
        assertTrue(ModuleCompatibility.compareVersions("v2.1.4-1013f8a-release", "v2.1.4") > 0)
        assertTrue(ModuleCompatibility.compareVersions("1.0.0", "1.0.0") == 0)
        assertTrue(ModuleCompatibility.compareVersions("v2.1.5", "v2.1.5") == 0)
    }

    @Test
    fun `parseProps reads module prop content`() {
        val props = ModuleCompatibility.parseProps(
            "\uFEFFid=demo\nname=Demo\n\nminApi=26\n# comment\nnonsense".toByteArray(),
        )
        assertEquals("demo", props["id"])
        assertEquals("Demo", props["name"])
        assertEquals("26", props["minApi"])
        assertNull(props["nonsense"])
        assertEquals(3, props.size)
    }

    @Test
    fun `preflight warns when device SDK exceeds maxApi`() {
        val warnings = ModuleCompatibility.preflight(module(maxApi = 34), sdkInt = 35)
        assertEquals(1, warnings.size)
        assertTrue(warnings[0].contains("API 34"))
        assertTrue(ModuleCompatibility.preflight(module(maxApi = 34), sdkInt = 33).isEmpty())
        assertTrue(ModuleCompatibility.preflight(module(), sdkInt = 35).isEmpty())
    }

    @Test
    fun `check rejects missing module prop`() {
        val report = ModuleCompatibility.check(
            module = module(),
            zipInfo = ZipModuleInfo(),
            sdkInt = 35,
            abis = listOf("arm64-v8a"),
            installedIds = emptySet(),
            manager = RootManager.MAGISK,
        )
        assertFalse(report.ok)
        assertTrue(report.errors.any { it.contains("module.prop") })
    }

    @Test
    fun `check errors on minApi newer than device`() {
        val report = ModuleCompatibility.check(
            module = module(),
            zipInfo = ZipModuleInfo(props = mapOf("minApi" to "36")),
            sdkInt = 35,
            abis = listOf("arm64-v8a"),
            installedIds = emptySet(),
            manager = RootManager.MAGISK,
        )
        assertFalse(report.ok)
        assertTrue(report.errors.any { it.contains("requires Android API 36") })
    }

    @Test
    fun `check errors on 64-bit libs without 64-bit ABI`() {
        val report = ModuleCompatibility.check(
            module = module(),
            zipInfo = ZipModuleInfo(props = mapOf("id" to "demo"), hasLib64 = true),
            sdkInt = 35,
            abis = listOf("armeabi-v7a"),
            installedIds = emptySet(),
            manager = RootManager.MAGISK,
        )
        assertFalse(report.ok)
        assertTrue(report.errors.any { it.contains("64-bit") })
    }

    @Test
    fun `check warns on conflicts, minMagisk and id mismatch`() {
        val report = ModuleCompatibility.check(
            module = module(id = "demo", versionCode = 99),
            zipInfo = ZipModuleInfo(
                props = mapOf(
                    "id" to "other",
                    "minMagisk" to "27000",
                    "conflicts" to "riru,zygisk_next",
                    "versionCode" to "100",
                ),
            ),
            sdkInt = 35,
            abis = listOf("arm64-v8a"),
            installedIds = setOf("riru"),
            manager = RootManager.MAGISK,
            managerVersion = "26400",
        )
        assertTrue(report.ok)
        val joined = report.warnings.joinToString("\n")
        assertTrue(joined.contains("differs from the repo id"))
        assertTrue(joined.contains("Requires Magisk 27000"))
        assertTrue(joined.contains("Declares conflicts"))
        assertTrue(joined.contains("versionCode 100 differs"))
    }

    @Test
    fun `check warns on missing dependencies`() {
        val report = ModuleCompatibility.check(
            module = module(id = "demo", versionCode = 99),
            zipInfo = ZipModuleInfo(
                props = mapOf(
                    "id" to "demo",
                    "depends" to "zygisk,riru",
                    "versionCode" to "99",
                ),
            ),
            sdkInt = 35,
            abis = listOf("arm64-v8a"),
            installedIds = setOf("zygisk"),
            manager = RootManager.MAGISK,
            managerVersion = "27000",
        )
        assertTrue(report.ok)
        val joined = report.warnings.joinToString("\n")
        assertTrue(joined.contains("Declares a dependency on missing module(s): riru"))
        assertFalse(joined.contains("zygisk"))
    }

    @Test
    fun `check is quiet for a matching module`() {
        val report = ModuleCompatibility.check(
            module = module(id = "demo", maxApi = 36, versionCode = 100),
            zipInfo = ZipModuleInfo(
                props = mapOf(
                    "id" to "demo",
                    "minApi" to "26",
                    "versionCode" to "100",
                ),
                hasLib32 = true,
                hasSystem = true,
            ),
            sdkInt = 35,
            abis = listOf("arm64-v8a", "armeabi-v7a"),
            installedIds = setOf("other"),
            manager = RootManager.MAGISK,
            managerVersion = "27000",
        )
        assertTrue(report.ok)
        assertTrue(report.warnings.isEmpty())
    }
}
