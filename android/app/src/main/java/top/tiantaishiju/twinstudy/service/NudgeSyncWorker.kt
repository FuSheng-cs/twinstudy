package top.tiantaishiju.twinstudy.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import top.tiantaishiju.twinstudy.MainActivity
import top.tiantaishiju.twinstudy.R
import top.tiantaishiju.twinstudy.TwinStudyApp
import top.tiantaishiju.twinstudy.data.ApiException
import top.tiantaishiju.twinstudy.data.NudgeDeduplicator
import top.tiantaishiju.twinstudy.data.NudgeItem
import top.tiantaishiju.twinstudy.data.SessionStore
import java.util.concurrent.TimeUnit

class NudgeSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val store = SessionStore(applicationContext)
        if (!store.isLoggedIn() || !store.isNotificationsEnabled()) {
            return Result.success()
        }

        val api = TwinStudyApp.from(applicationContext).repository.api

        return try {
            val response = api.getNudges(limit = 30, unreadOnly = true)
            val unseen = NudgeDeduplicator.filterUnseen(response.items, store.getSeenNudgeIds())
            if (unseen.isNotEmpty() && FocusTimerService.canPostNotifications(applicationContext)) {
                unseen.forEach { nudge ->
                    postNudgeNotification(nudge)
                }
                store.markNudgesSeen(unseen.map { it.id })
            }
            Result.success()
        } catch (e: ApiException) {
            if (e.isUnauthorized) Result.success() else Result.retry()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun postNudgeNotification(nudge: NudgeItem) {
        val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            FocusTimerService.CHANNEL_ALERTS,
            "专注完成与想你提醒",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        manager.createNotificationChannel(channel)

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_TAB, "interact")
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            nudge.id.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val senderLabel = nudge.senderName.ifBlank { "伴侣" }
        val notification = NotificationCompat.Builder(applicationContext, FocusTimerService.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_deskmate)
            .setContentTitle("${nudge.senderAvatar} $senderLabel 轻拍了你")
            .setContentText(nudge.message)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            manager.notify(NOTIFICATION_BASE_ID + (nudge.id.hashCode() and 0x0FFF), notification)
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "twinstudy-nudge-sync"
        private const val NOTIFICATION_BASE_ID = 5200

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<NudgeSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
