package dev.zelect0r.zamr.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.zelect0r.zamr.BuildConfig
import dev.zelect0r.zamr.MainActivity
import dev.zelect0r.zamr.R
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Background job that checks GitHub for a newer ZAMR release and — when
 * enabled — also checks the module repository for module updates, posting a
 * notification in both cases. Scheduled every 6 hours with a network constraint.
 */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // App updates
        val result = AppUpdateChecker.fetchLatest()
        if (result is OpResult.Success) {
            val release = result.value
            if (AppUpdateChecker.isNewer(release.version, BuildConfig.VERSION_NAME)) {
                notifyAppUpdate(release)
            }
        }

        // Module updates (optional, off by default until enabled in Settings)
        if (prefs.getBoolean(KEY_MODULE_UPDATE_NOTIFICATIONS, true)) {
            checkModuleUpdates(prefs)
        }

        // Keep home-screen widgets fresh even when the app is not opened (data
        // comes from the cached/last network index).
        ZamrWidgetProvider.updateAll(applicationContext)

        return Result.success()
    }

    private suspend fun checkModuleUpdates(prefs: SharedPreferences) {
        val ctx = applicationContext
        val baseUrl = prefs.getString(KEY_REPO_URL, null)?.trimEnd('/') ?: DEFAULT_REPO_URL
        val indexResult = RepoApi.fetchIndex(baseUrl, ctx, File(ctx.cacheDir, "repo_index.json"))
        val index = (indexResult as? OpResult.Success)?.value ?: return
        val installed = runCatching { InstalledModules.list() }.getOrNull() ?: return

        val updates = ModuleUpdates.compute(installed, index.modules)
            .map { it.moduleId to it.latestVersionCode }
            .toMutableList()

        // Third-party (feed-foreign) modules: opt-in check via their own
        // updateJson feed (not verified by the signed zamr index).
        if (prefs.getBoolean(KEY_THIRD_PARTY_UPDATES, false)) {
            val external = UpdateJsonChecker.check(installed.filter { it.updateJson.isNotBlank() })
            external.values.forEach { ex -> updates += ex.moduleId to ex.versionCode }
        }

        val distinctUpdates = updates.distinct()
        if (distinctUpdates.isEmpty()) {
            prefs.edit().putString(KEY_MODULE_NOTIFIED_SIG, "").apply()
            return
        }

        val signature = distinctUpdates.joinToString(",") { (id, code) -> "$id@$code" }
        if (prefs.getString(KEY_MODULE_NOTIFIED_SIG, null) == signature) return

        notifyModuleUpdates(updates.size)
        prefs.edit().putString(KEY_MODULE_NOTIFIED_SIG, signature).apply()
    }

    private fun notifyAppUpdate(release: AppRelease) {
        val ctx = applicationContext
        ensureChannel(ctx, CHANNEL_ID, CHANNEL_NAME, ctx.getString(R.string.notify_channel_desc))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_NOTIFIED_VERSION, null) == release.version) return

        val pending = mainActivityPendingIntent(ctx)
        val notification = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(ctx.getString(R.string.notify_title, release.version))
            .setContentText(ctx.getString(R.string.notify_text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        try {
            NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID_APP, notification)
            prefs.edit().putString(KEY_NOTIFIED_VERSION, release.version).apply()
        } catch (_: SecurityException) {
            // Notification permission was revoked between check and notify.
        }
    }

    private fun notifyModuleUpdates(count: Int) {
        val ctx = applicationContext
        ensureChannel(ctx, MODULE_CHANNEL_ID, MODULE_CHANNEL_NAME, ctx.getString(R.string.notify_module_channel_desc))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val pending = mainActivityPendingIntent(ctx)
        val updateNow = PendingIntent.getActivity(
            ctx,
            5,
            Intent(ctx, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_AUTO_UPDATE_ALL, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(ctx, MODULE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(ctx.getString(R.string.notify_module_title, count))
            .setContentText(ctx.getString(R.string.notify_module_text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .addAction(R.drawable.ic_notification, ctx.getString(R.string.notify_update_now), updateNow)
            .build()

        try {
            NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID_MODULES, notification)
        } catch (_: SecurityException) {
            // Notification permission was revoked between check and notify.
        }
    }

    private fun mainActivityPendingIntent(ctx: Context): PendingIntent {
        val intent = Intent(ctx, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            ctx,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_ID = "zamr_updates"
        const val MODULE_CHANNEL_ID = "zamr_module_updates"
        const val EXTRA_AUTO_UPDATE_ALL = "auto_update_all"
        private const val CHANNEL_NAME = "App updates"
        private const val MODULE_CHANNEL_NAME = "Module updates"
        private const val WORK_NAME = "zamr_update_check"
        private const val NOTIFICATION_ID_APP = 4101
        private const val NOTIFICATION_ID_MODULES = 4102
        private const val PREFS_NAME = "zamr_prefs"
        private const val KEY_NOTIFIED_VERSION = "update_notified_version"
        private const val KEY_MODULE_UPDATE_NOTIFICATIONS = "module_update_notifications"
        private const val KEY_THIRD_PARTY_UPDATES = "third_party_updates"
        private const val KEY_UPDATE_CHECK_INTERVAL = "update_check_interval"
        private const val KEY_UPDATE_WIFI_ONLY = "update_wifi_only"
        private const val KEY_SCHEDULED_INTERVAL = "scheduled_check_interval"
        private const val KEY_SCHEDULED_WIFI_ONLY = "scheduled_check_wifi_only"
        private const val DEFAULT_UPDATE_CHECK_INTERVAL_HOURS = 6L
        private const val KEY_MODULE_NOTIFIED_SIG = "module_notified_sig"
        private const val KEY_REPO_URL = "repo_base_url"
        private const val DEFAULT_REPO_URL = "https://zelect0r.github.io/zamr"

        fun ensureChannel(context: Context, channelId: String = CHANNEL_ID, name: String = CHANNEL_NAME, description: String) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                if (manager.getNotificationChannel(channelId) == null) {
                    val channel = NotificationChannel(
                        channelId,
                        name,
                        NotificationManager.IMPORTANCE_DEFAULT,
                    )
                    channel.description = description
                    manager.createNotificationChannel(channel)
                }
            }
        }

        /** Enqueues the periodic worker with the user-chosen interval (default 6 h). */
        fun schedule(context: Context) {
            ensureChannel(context, description = context.getString(R.string.notify_channel_desc))
            ensureChannel(context, MODULE_CHANNEL_ID, MODULE_CHANNEL_NAME, context.getString(R.string.notify_module_channel_desc))
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val intervalHours = prefs.getLong(KEY_UPDATE_CHECK_INTERVAL, DEFAULT_UPDATE_CHECK_INTERVAL_HOURS)
                .coerceAtLeast(1L)
            val wifiOnly = prefs.getBoolean(KEY_UPDATE_WIFI_ONLY, true)
            // Reschedule only when the interval or the Wi-Fi constraint changed; KEEP
            // otherwise so the period is not reset on every app start.
            val scheduled = prefs.getLong(KEY_SCHEDULED_INTERVAL, -1L)
            val scheduledWifi = prefs.getBoolean(KEY_SCHEDULED_WIFI_ONLY, !wifiOnly)
            val policy = if (scheduled == intervalHours && scheduledWifi == wifiOnly) {
                ExistingPeriodicWorkPolicy.KEEP
            } else {
                ExistingPeriodicWorkPolicy.UPDATE
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.NOT_REQUIRED)
                .build()
            val request = PeriodicWorkRequestBuilder<UpdateWorker>(intervalHours, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                policy,
                request,
            )
            if (policy == ExistingPeriodicWorkPolicy.UPDATE) {
                prefs.edit()
                    .putLong(KEY_SCHEDULED_INTERVAL, intervalHours)
                    .putBoolean(KEY_SCHEDULED_WIFI_ONLY, wifiOnly)
                    .apply()
            }
        }
    }
}
