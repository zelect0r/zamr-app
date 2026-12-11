package dev.zelect0r.zamr.data

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import dev.zelect0r.zamr.MainActivity
import dev.zelect0r.zamr.R
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/**
 * Home-screen widget showing the module update status. The background is
 * intentionally transparent — the launcher applies its own shaping.
 */
open class ZamrWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isEmpty()) return
        val status = runBlocking(Dispatchers.IO) { readStatus(context) }
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, buildViews(context, status))
        }
    }

    override fun onEnabled(context: Context) {
        val status = runBlocking(Dispatchers.IO) { readStatus(context) }
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, ZamrWidgetProvider::class.java))
        ids.forEach { mgr.updateAppWidget(it, buildViews(context, status)) }
    }

    protected open fun buildViews(context: Context, status: WidgetStatus): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_zamr)
        views.setTextViewText(R.id.widget_count_repo, status.repoCount.toString())
        views.setTextViewText(R.id.widget_count_installed, status.installedCount.toString())
        views.setTextViewText(R.id.widget_count_updates, status.updateCount.toString())
        views.setOnClickPendingIntent(R.id.widget_col_repo, openPendingIntent(context, "repo", 1))
        views.setOnClickPendingIntent(R.id.widget_col_installed, openPendingIntent(context, "installed", 2))
        views.setOnClickPendingIntent(R.id.widget_col_updates, openPendingIntent(context, "updates", 3))
        return views
    }

    private fun openPendingIntent(context: Context, tab: String, requestCode: Int): PendingIntent {
        val open = Intent(context, MainActivity::class.java).putExtra("open_tab", tab)
        return PendingIntent.getActivity(
            context,
            requestCode,
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    protected open fun readStatus(context: Context): WidgetStatus {
        val prefs = context.getSharedPreferences("zamr_prefs", Context.MODE_PRIVATE)
        val baseUrl = prefs.getString("repo_base_url", DEFAULT_REPO_URL) ?: DEFAULT_REPO_URL
        val cache = File(context.cacheDir, "repo_index.json")
        val index = when (val r = runBlocking { RepoApi.fetchIndex(baseUrl, context, cache) }) {
            is OpResult.Success -> r.value
            else -> return WidgetStatus(online = false)
        }
        val installed = runCatching { runBlocking { InstalledModules.list() } }.getOrDefault(emptyList())
        val byId = installed.associateBy { it.id }
        var updates = 0
        for (module in index.modules) {
            val m = byId[module.id] ?: continue
            val latest = ModuleCompatibility.newestVersion(module) ?: continue
            if (ModuleCompatibility.isOutdated(m, latest)) updates++
        }
        return WidgetStatus(
            online = true,
            repoCount = index.modules.size,
            installedCount = installed.size,
            updateCount = updates,
        )
    }

    data class WidgetStatus(
        val online: Boolean,
        val repoCount: Int = 0,
        val installedCount: Int = 0,
        val updateCount: Int = 0,
    )

    companion object {
        private const val DEFAULT_REPO_URL = "https://zelect0r.github.io/zamr"

        /** Freshens every visible widget instance (called after repo/install refreshes). */
        fun updateAll(context: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, ZamrWidgetProvider::class.java))
                if (ids.isEmpty()) return
                ZamrWidgetProvider().onUpdate(context, mgr, ids)
            }
        }
    }
}
