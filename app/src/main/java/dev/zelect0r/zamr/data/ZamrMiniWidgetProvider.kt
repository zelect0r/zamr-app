package dev.zelect0r.zamr.data

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import dev.zelect0r.zamr.MainActivity
import dev.zelect0r.zamr.R

/**
 * Compact 1×1 widget: banner background with the update count and an
 * updates icon. Tapping it opens the app on the Updates tab.
 */
class ZamrMiniWidgetProvider : ZamrWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isEmpty()) return
        val status = readStatus(context)
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, buildViews(context, status))
        }
    }

    override fun buildViews(context: Context, status: WidgetStatus): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_zamr_mini)
        views.setTextViewText(R.id.widget_mini_count, status.updateCount.toString())
        val open = Intent(context, MainActivity::class.java).putExtra("open_tab", "updates")
        val pi = PendingIntent.getActivity(
            context,
            4,
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_mini_root, pi)
        applyAccentIfEnabled(
            context,
            views,
            rootId = R.id.widget_mini_root,
            bannerId = R.id.widget_mini_banner,
            countIds = listOf(R.id.widget_mini_count),
            iconIds = listOf(R.id.widget_mini_icon),
        )
        return views
    }
}
