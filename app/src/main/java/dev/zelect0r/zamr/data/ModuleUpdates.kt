package dev.zelect0r.zamr.data

/** Pure helper for discovering installed modules that have a newer release. */
object ModuleUpdates {

    data class Update(val moduleId: String, val latestVersionCode: Int)

    /**
     * Returns one [Update] per installed module whose latest repo version is
     * newer than what is installed. Matching tries the module id first and
     * falls back to a unique versionCode match.
     */
    fun compute(installed: List<InstalledModule>, modules: List<RepoModule>): List<Update> =
        installed.mapNotNull { m ->
            val repo = modules.firstOrNull { it.id == m.id }
                ?: modules.firstOrNull { (it.versionCode ?: 0) == m.versionCode && (it.versionCode ?: 0) > 0 }
                ?: return@mapNotNull null
            val latest = ModuleCompatibility.newestVersion(repo) ?: return@mapNotNull null
            if (ModuleCompatibility.isOutdated(m, latest)) {
                Update(repo.id, latest.versionCode ?: 0)
            } else {
                null
            }
        }
}
