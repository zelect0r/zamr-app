package dev.zelect0r.zamr.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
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
import java.util.concurrent.TimeUnit

/**
 * Background job that checks GitHub for a newer ZAMR release and posts a
 * notification. Scheduled every 6 hours with a network constraint.
 */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val result = AppUpdateChecker.fetchLatest()
        if (result is OpResult.Success) {
            val release = result.value
            if (AppUpdateChecker.isNewer(release.version, BuildConfig.VERSION_NAME)) {
                notifyUpdate(release)
            }
        }
        return Result.success()
    }

    private fun notifyUpdate(release: AppRelease) {
        val ctx = applicationContext
        ensureChannel(ctx)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_NOTIFIED_VERSION, null) == release.version) return

        val intent = Intent(ctx, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pending = PendingIntent.getActivity(
            ctx,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(ctx.getString(R.string.notify_title, release.version))
            .setContentText(ctx.getString(R.string.notify_text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        try {
            NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID, notification)
            prefs.edit().putString(KEY_NOTIFIED_VERSION, release.version).apply()
        } catch (_: SecurityException) {
            // Notification permission was revoked between check and notify.
        }
    }

    companion object {
        const val CHANNEL_ID = "zamr_updates"
        private const val CHANNEL_NAME = "App updates"
        private const val WORK_NAME = "zamr_update_check"
        private const val NOTIFICATION_ID = 4101
        private const val PREFS_NAME = "zamr_prefs"
        private const val KEY_NOTIFIED_VERSION = "update_notified_version"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        context.getString(R.string.notify_channel),
                        NotificationManager.IMPORTANCE_DEFAULT,
                    )
                    channel.description = context.getString(R.string.notify_channel_desc)
                    manager.createNotificationChannel(channel)
                }
            }
        }

        /** Enqueues the periodic worker (idempotent thanks to KEEP). */
        fun schedule(context: Context) {
            ensureChannel(context)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<UpdateWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
