package dev.zelect0r.zamr.data

import kotlinx.serialization.Serializable

/** Root of the module index published by zamr (`json/modules.json`). */
@Serializable
data class RepoIndex(
    val name: String? = null,
    val website: String? = null,
    val support: String? = null,
    val donate: String? = null,
    val submission: String? = null,
    val cover: String? = null,
    val description: String? = null,
    val metadata: IndexMetadata? = null,
    val modules: List<RepoModule> = emptyList(),
)

@Serializable
data class IndexMetadata(
    val version: Int? = null,
    val timestamp: Double? = null,
)

@Serializable
data class RepoModule(
    val id: String,
    val name: String? = null,
    val version: String? = null,
    val versionCode: Int? = null,
    val author: String? = null,
    val description: String? = null,
    val added: Double? = null,
    val maxApi: Int? = null,
    val category: String? = null,
    val categories: List<String>? = null,
    val homepage: String? = null,
    val license: String? = null,
    val verified: Boolean? = null,
    val readme: String? = null,
    val screenshots: List<String>? = null,
    val support: String? = null,
    val size: Long? = null,
    val permissions: List<String>? = null,
    val features: Features? = null,
    val track: Track? = null,
    val versions: List<ModuleVersion> = emptyList(),
)

@Serializable
data class Features(
    val service: Boolean? = null,
    val post_fs_data: Boolean? = null,
    val action: Boolean? = null,
    val webroot: Boolean? = null,
    val boot_completed: Boolean? = null,
)

@Serializable
data class Track(
    val type: String? = null,
    val added: Double? = null,
    val source: String? = null,
    val antifeatures: List<String>? = null,
    val build_metadata: String? = null,
)

@Serializable
data class ModuleVersion(
    val timestamp: Double? = null,
    val version: String? = null,
    val versionCode: Int? = null,
    val zipUrl: String? = null,
    val changelog: String? = null,
    val size: Long? = null,
    /** Optional SHA-256 of the ZIP (`sha256:<hex>` or bare hex). */
    val sha256: String? = null,
)

/** A module installed on the device (read from `/data/adb/modules`). */
data class InstalledModule(
    val id: String,
    val dir: String,
    val name: String,
    val version: String,
    val versionCode: Int,
    val author: String,
    val description: String,
    val enabled: Boolean,
    val hasWebUi: Boolean,
    val hasAction: Boolean,
    val sizeBytes: Long = 0L,
    val installedAt: Long = 0L,
    val foreign: Boolean = false,
    /** Self-declared update feed URL (Magisk/KernelSU `updateJson` standard). */
    val updateJson: String = "",
)

/** `updateJson` feed payload (standard Magisk/KernelSU module update format). */
@Serializable
data class UpdateJson(
    val version: String? = null,
    val versionCode: Int? = null,
    val zipUrl: String? = null,
    val changelog: String? = null,
)

enum class RootManager { MAGISK, KERNELSU, APATCH, UNKNOWN }

data class RootStatus(
    val available: Boolean,
    val manager: RootManager,
    val managerVersion: String? = null,
    val modulesDir: String = "/data/adb/modules",
    val detail: String? = null,
)

/** Generic result of an operation: success with a value or error. */
sealed interface OpResult<out T> {
    data class Success<T>(val value: T, val output: String? = null) : OpResult<T>
    data class Failure(val message: String, val output: String? = null) : OpResult<Nothing>
}
