package dev.zelect0r.zamr.data

import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.zelect0r.zamr.R
import dev.zelect0r.zamr.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

/**
 * Quick Settings tile that shows the number of available module updates.
 * Tapping it opens the app on the Updates tab.
 */
class QuickSettingsTile : TileService() {

    private val scope = CoroutineScope(Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java)
            .putExtra(EXTRA_OPEN_TAB, "updates")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }

    private fun refresh() {
        scope.launch {
            val tile = qsTile ?: return@launch
            try {
                val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                val baseUrl = prefs.getString(KEY_REPO_URL, DEFAULT_REPO_URL) ?: DEFAULT_REPO_URL
                val cacheFile = File(cacheDir, "repo_index.json")
                val result = RepoApi.fetchIndex(baseUrl, this@QuickSettingsTile, cacheFile)
                val modules = when (result) {
                    is OpResult.Success -> (result.output as? RepoIndex)?.modules ?: emptyList()
                    else -> emptyList()
                }
                val installed = runCatching { InstalledModules.list() }.getOrDefault(emptyList())
                val updates = modules.count { repo ->
                    val inst = installed.firstOrNull { it.id == repo.id } ?: return@count false
                    val latest = repo.versions.firstOrNull() ?: return@count false
                    (latest.versionCode ?: 0) > inst.versionCode
                }
                tile.label = getString(R.string.tile_label)
                tile.icon = Icon.createWithResource(this@QuickSettingsTile, R.drawable.ic_notification)
                if (updates > 0) {
                    tile.state = Tile.STATE_ACTIVE
                    setSubtitle(tile, getString(R.string.tile_subtitle_updates, updates))
                } else {
                    tile.state = Tile.STATE_INACTIVE
                    setSubtitle(tile, getString(R.string.tile_subtitle_uptodate))
                }
                tile.updateTile()
            } catch (e: Exception) {
                setSubtitle(tile, getString(R.string.tile_subtitle_offline))
                tile.updateTile()
            }
        }
    }

    private fun setSubtitle(tile: Tile, value: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = value
        }
    }

    private companion object {
        const val EXTRA_OPEN_TAB = "open_tab"
        const val PREFS_NAME = "zamr_prefs"
        const val KEY_REPO_URL = "repo_base_url"
        const val DEFAULT_REPO_URL = "https://zelect0r.github.io/zamr"
    }
}
