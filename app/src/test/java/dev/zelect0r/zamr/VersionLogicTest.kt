package dev.zelect0r.zamr

import dev.zelect0r.zamr.data.InstalledModule
import dev.zelect0r.zamr.data.ModuleCompatibility
import dev.zelect0r.zamr.data.ModuleVersion
import dev.zelect0r.zamr.data.RepoModule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM tests for the module-update detection logic.
 * Regression for the "module stays flagged as available after updating" bug:
 * the latest release used to be picked as the first `versions` entry
 * (highest versionCode), which is not necessarily the newest release.
 */
class VersionLogicTest {

    private fun installed(
        version: String = "v1",
        versionCode: Int = 1,
    ) = InstalledModule(
        id = "m",
        dir = "/data/adb/modules/m",
        name = "Module",
        version = version,
        versionCode = versionCode,
        author = "",
        description = "",
        enabled = true,
        hasWebUi = false,
        hasAction = false,
    )

    private fun repo(
        versions: List<ModuleVersion>,
    ) = RepoModule(id = "m", name = "Module", versions = versions)

    private fun v(version: String, code: Int, timestamp: Double) =
        ModuleVersion(version = version, versionCode = code, timestamp = timestamp)

    /** Mirrors ios-emoji (26.4 / 26400) and susfs4ksu (152 / 105002028): high build number published first, stable release later. */
    private fun highCodeOldFirstRepo(): RepoModule = repo(
        versions = listOf(
            v("v26.4 (build 26400)", 26400, 1782413177.0),
            v("v26.4", 264, 1786750000.0),
        ),
    )

    @Test
    fun newestVersionPrefersNewestTimestampOverHighestCode() {
        val newest = ModuleCompatibility.newestVersion(highCodeOldFirstRepo())
        assertTrue(newest!!.versionCode == 264)
    }

    @Test
    fun installedNewestReleaseIsNotFlaggedAsUpdate() {
        val m = installed(version = "v26.4", versionCode = 264)
        val latest = ModuleCompatibility.newestVersion(highCodeOldFirstRepo())!!
        assertFalse(ModuleCompatibility.isOutdated(m, latest))
    }

    @Test
    fun installedOlderReleaseIsFlaggedAsUpdate() {
        val m = installed(version = "v26.3", versionCode = 263)
        val latest = ModuleCompatibility.newestVersion(highCodeOldFirstRepo())!!
        assertTrue(ModuleCompatibility.isOutdated(m, latest))
    }

    @Test
    fun installedOldHighBuildIsNotFlaggedAgain() {
        // The user is on the older high build 26400; the newest release is 264.
        // They are not "behind" the latest release, so no update nagging.
        val m = installed(version = "v26.4 (build 26400)", versionCode = 26400)
        val latest = ModuleCompatibility.newestVersion(highCodeOldFirstRepo())!!
        assertFalse(ModuleCompatibility.isOutdated(m, latest))
    }

    @Test
    fun missingVersionCodeFallsBackToStringComparison() {
        val m = installed(version = "6.2.0", versionCode = 0)
        val latest = v("6.2.0", 0, 1790000000.0)
        assertFalse(ModuleCompatibility.isOutdated(m, latest))
        assertTrue(ModuleCompatibility.isOutdated(m, v("6.2.1", 0, 1790000001.0)))
    }

    @Test
    fun emptyVersionNeverFlagsUpdate() {
        val m = installed(version = "", versionCode = 0)
        assertFalse(ModuleCompatibility.isOutdated(m, v("6.2.0", 0, 1790000000.0)))
    }

    @Test
    fun fallbackToFirstVersionWhenTimestampsMissing() {
        val r = repo(
            versions = listOf(
                v("v2", 2, 0.0),
                v("v1", 1, 0.0),
            ),
        )
        val newest = ModuleCompatibility.newestVersion(r)
        assertTrue(newest!!.versionCode == 2)
        assertFalse(ModuleCompatibility.isOutdated(installed(version = "v2", versionCode = 2), newest))
    }
}
