package dev.zelect0r.zamr.data

import java.io.File
import java.util.zip.ZipInputStream

/** Metadata extracted from a module ZIP without extracting it. */
data class ZipModuleInfo(
    val props: Map<String, String> = emptyMap(),
    val hasLib32: Boolean = false,
    val hasLib64: Boolean = false,
    val hasZygisk: Boolean = false,
    val hasSystem: Boolean = false,
)

/** Result of the pre-install compatibility check. */
data class CompatibilityReport(
    val errors: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
) {
    val ok: Boolean get() = errors.isEmpty()
}

/**
 * Inspects a module ZIP and compares it with the device and the repo metadata
 * before installation. Pure logic (all device values are parameters) so it can
 * be unit tested on the JVM.
 */
object ModuleCompatibility {

    private val CONFLICT_SPLIT = Regex("[,\\s]+")

    fun inspectZip(zip: File): ZipModuleInfo {
        var props = emptyMap<String, String>()
        var hasLib32 = false
        var hasLib64 = false
        var hasZygisk = false
        var hasSystem = false
        try {
            ZipInputStream(zip.inputStream()).use { z ->
                while (true) {
                    val entry = z.nextEntry ?: break
                    val name = entry.name.removePrefix("./")
                    when {
                        name == "module.prop" -> props = parseProps(z.readBytes())
                        name.startsWith("system/lib64/") -> hasLib64 = true
                        name.startsWith("system/lib/") -> hasLib32 = true
                        name.startsWith("zygisk/") -> hasZygisk = true
                        name.startsWith("system/") -> hasSystem = true
                    }
                    z.closeEntry()
                }
            }
        } catch (_: Exception) {
            // A corrupt ZIP is reported through the missing module.prop.
        }
        return ZipModuleInfo(props, hasLib32, hasLib64, hasZygisk, hasSystem)
    }

    fun parseProps(bytes: ByteArray): Map<String, String> =
        bytes.toString(Charsets.UTF_8)
            .lineSequence()
            .mapNotNull { raw ->
                val line = raw.removePrefix("\uFEFF")
                val index = line.indexOf('=')
                if (index <= 0) {
                    null
                } else {
                    line.substring(0, index).trim() to line.substring(index + 1).trim()
                }
            }
            .toMap()

    /** Cheap checks that only need the repo entry; shown before downloading. */
    fun preflight(module: RepoModule, sdkInt: Int): List<String> = buildList {
        val maxApi = module.maxApi
        if (maxApi != null && sdkInt > maxApi) {
            add(
                "This module targets up to Android API $maxApi; " +
                    "this device runs API $sdkInt.",
            )
        }
    }

    /**
     * Full check after the ZIP was downloaded.
     *
     * [managerVersion] is the installed root manager version for Magisk so a
     * `minMagisk` requirement can be evaluated. Conflicts are declared via a
     * `conflicts=` line in module.prop (comma or whitespace separated ids).
     */
    fun check(
        module: RepoModule,
        zipInfo: ZipModuleInfo,
        sdkInt: Int,
        abis: List<String>,
        installedIds: Set<String>,
        manager: RootManager,
        managerVersion: String? = null,
    ): CompatibilityReport {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val props = zipInfo.props

        if (props.isEmpty()) {
            errors += "The ZIP does not contain a valid module.prop."
            return CompatibilityReport(errors, warnings)
        }

        val zipId = props["id"].orEmpty()
        if (zipId.isNotBlank() && zipId != module.id) {
            warnings += "ZIP module id \"$zipId\" differs from the repo id \"${module.id}\"."
        }

        props["minApi"]?.toIntOrNull()?.let { minApi ->
            if (sdkInt < minApi) {
                errors += "This module requires Android API $minApi or newer; this device runs API $sdkInt."
            }
        }

        module.maxApi?.let { maxApi ->
            if (sdkInt > maxApi) {
                warnings += "Designed for Android API $maxApi; this device runs API $sdkInt."
            }
        }

        if (manager == RootManager.MAGISK && !managerVersion.isNullOrBlank()) {
            props["minMagisk"]?.let { min ->
                if (compareVersions(managerVersion, min) < 0) {
                    warnings += "Requires Magisk $min or newer; installed Magisk is $managerVersion."
                }
            }
        }

        if (zipInfo.hasLib64 && abis.none { it.contains("64") }) {
            errors += "Ships 64-bit libraries, but this device has no 64-bit ABI."
        }
        if (zipInfo.hasLib32 && abis.isNotEmpty() && abis.none { !it.contains("64") }) {
            warnings += "Ships 32-bit libraries, but this device exposes only 64-bit ABIs."
        }

        props["conflicts"]
            ?.split(CONFLICT_SPLIT)
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() && it in installedIds }
            ?.takeIf { it.isNotEmpty() }
            ?.let { conflicts ->
                warnings += "Declares conflicts with installed module(s): ${conflicts.joinToString(", ")}."
            }

        props["depends"]
            ?.split(CONFLICT_SPLIT)
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() && it !in installedIds }
            ?.takeIf { it.isNotEmpty() }
            ?.let { missing ->
                warnings += "Declares a dependency on missing module(s): ${missing.joinToString(", ")}."
            }

        val zipCode = props["versionCode"]?.toIntOrNull()
        if (zipCode != null && module.versionCode != null && zipCode != module.versionCode) {
            warnings += "ZIP versionCode $zipCode differs from the repo versionCode ${module.versionCode}."
        }

        return CompatibilityReport(errors.distinct(), warnings.distinct())
    }

    /**
     * The newest published version of a repo module. The index lists every
     * historical release, so the "latest" is the entry with the most recent
     * timestamp — NOT necessarily the one with the highest versionCode (e.g.
     * a module may publish a stable release after a high build number, or the
     * feed may list entries in descending versionCode order). Falls back to
     * the first entry when timestamps are missing.
     */
    fun newestVersion(repo: RepoModule): ModuleVersion? =
        repo.versions.maxByOrNull { it.timestamp ?: 0.0 } ?: repo.versions.firstOrNull()

    /**
     * True when [installed] is older than [latest]. Compares versionCode when
     * both sides carry one; otherwise falls back to a numeric version-string
     * comparison (modules without a versionCode in their `module.prop` read as
     * 0 and would otherwise be flagged as eternally outdated).
     */
    fun isOutdated(installed: InstalledModule, latest: ModuleVersion): Boolean {
        val installedCode = installed.versionCode
        val latestCode = latest.versionCode ?: 0
        if (installedCode > 0 && latestCode > 0) return installedCode < latestCode
        val installedVersion = installed.version.trim()
        val latestVersion = latest.version?.trim().orEmpty()
        if (installedVersion.isEmpty() || latestVersion.isEmpty()) return false
        return compareVersions(installedVersion, latestVersion) < 0
    }

    /** Numeric dot-separated version comparison; non-numeric parts count as 0. */
    fun compareVersions(a: String, b: String): Int {
        fun parts(value: String) = value.trim()
            .removePrefix("v").removePrefix("V")
            .split('.', '-', '+')
            .map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val x = parts(a)
        val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val dx = x.getOrElse(i) { 0 }
            val dy = y.getOrElse(i) { 0 }
            if (dx != dy) return dx.compareTo(dy)
        }
        return 0
    }
}
