package top.tiantaishiju.twinstudy.island

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import top.tiantaishiju.twinstudy.BuildConfig
import top.tiantaishiju.twinstudy.R

data class BuiltIslandNotification(
    val notification: Notification,
    val hasPromotableCharacteristics: Boolean,
    val vivoSuperxAttached: Boolean
)

/** Android live timer notification with optional, vendor-approved local OriginOS templates. */
object LiveIslandNotificationBuilder {

    const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"

    private const val COLOR_SAGE_INT = 0xFF2F6F5E.toInt()
    private const val COLOR_CORAL_INT = 0xFFD96B52.toInt()
    private const val COLOR_REMAINING_INT = 0xFFE4DDD1.toInt()
    private const val COLOR_AMBER_INT = 0xFFC98A2C.toInt()

    fun build(
        context: Context,
        channelId: String,
        payload: LiveIslandPayload,
        openAppIntent: PendingIntent,
        togglePauseIntent: PendingIntent,
        finishOrStopIntent: PendingIntent,
        attachVivoSuperx: Boolean,
        vivoOperation: Int,
        changeSequence: Int,
        nowWallMs: Long = System.currentTimeMillis()
    ): BuiltIslandNotification {
        return if (Build.VERSION.SDK_INT >= 36) {
            buildApi36LiveUpdate(
                context = context,
                channelId = channelId,
                payload = payload,
                openAppIntent = openAppIntent,
                togglePauseIntent = togglePauseIntent,
                finishOrStopIntent = finishOrStopIntent,
                attachVivoSuperx = attachVivoSuperx,
                vivoOperation = vivoOperation,
                changeSequence = changeSequence,
                nowWallMs = nowWallMs
            )
        } else {
            buildLegacyCompatible(
                context = context,
                channelId = channelId,
                payload = payload,
                openAppIntent = openAppIntent,
                togglePauseIntent = togglePauseIntent,
                finishOrStopIntent = finishOrStopIntent,
                attachVivoSuperx = attachVivoSuperx,
                vivoOperation = vivoOperation,
                changeSequence = changeSequence,
                nowWallMs = nowWallMs
            )
        }
    }

    @RequiresApi(36)
    private fun buildApi36LiveUpdate(
        context: Context,
        channelId: String,
        payload: LiveIslandPayload,
        openAppIntent: PendingIntent,
        togglePauseIntent: PendingIntent,
        finishOrStopIntent: PendingIntent,
        attachVivoSuperx: Boolean,
        vivoOperation: Int,
        changeSequence: Int,
        nowWallMs: Long
    ): BuiltIslandNotification {
        fun construct(withVivoExtras: Boolean): Notification {
            val progressPermille = payload.progressPermille
            val primaryColor = when {
                payload.isBreak || payload.isPaused -> COLOR_AMBER_INT
                payload.isCoStudying -> COLOR_CORAL_INT
                else -> COLOR_SAGE_INT
            }

            val progressStyle = Notification.ProgressStyle().apply {
                setStyledByProgress(false)
                setProgress(progressPermille)
                val segments = mutableListOf<Notification.ProgressStyle.Segment>()
                if (progressPermille > 0) {
                    segments.add(
                        Notification.ProgressStyle.Segment(progressPermille)
                            .setColor(primaryColor)
                    )
                }
                val remaining = (1000 - progressPermille).coerceAtLeast(0)
                if (remaining > 0 || segments.isEmpty()) {
                    segments.add(
                        Notification.ProgressStyle.Segment(remaining.coerceAtLeast(1))
                            .setColor(COLOR_REMAINING_INT)
                    )
                }
                setProgressSegments(segments)
                if (payload.isCoStudying) {
                    addProgressPoint(
                        Notification.ProgressStyle.Point(progressPermille.coerceIn(40, 960))
                            .setColor(COLOR_CORAL_INT)
                    )
                }
                runCatching {
                    setProgressTrackerIcon(
                        Icon.createWithResource(context, R.drawable.ic_notification_deskmate)
                    )
                }
            }

            val extras = Bundle().apply {
                putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true)
                if (withVivoExtras) {
                    putAll(
                        buildVivoSuperxExtras(
                            context = context,
                            payload = payload,
                            openAppIntent = openAppIntent,
                            operation = vivoOperation,
                            changeSequence = changeSequence
                        )
                    )
                }
            }

            val builder = Notification.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification_deskmate)
                .setContentTitle(IslandFormatter.notificationTitle(payload))
                .setContentText(IslandFormatter.contentText(payload))
                .setSubText(IslandFormatter.subText(payload))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setAutoCancel(false)
                .setColor(primaryColor)
                // IMPORTANT: Never setColorized(true) on Android 16 Live Updates; it disqualifies promotion.
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                .setContentIntent(openAppIntent)
                .setStyle(progressStyle)
                .setShortCriticalText(IslandFormatter.shortCriticalText(payload))
                .addExtras(extras)

            if (payload.isRunning) {
                builder
                    .setShowWhen(true)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(payload.isCountdown)
                    .setWhen(IslandFormatter.computeChronometerBaseWallMs(payload, nowWallMs))
            } else {
                builder
                    .setShowWhen(false)
                    .setUsesChronometer(false)
            }

            if (payload.isPreview) {
                builder.addAction(
                    Notification.Action.Builder(
                        Icon.createWithResource(context, R.drawable.ic_notification_deskmate),
                        "结束预览",
                        finishOrStopIntent
                    ).build()
                )
            } else if (payload.isBreak) {
                builder.addAction(
                    Notification.Action.Builder(
                        Icon.createWithResource(context, R.drawable.ic_notification_deskmate),
                        "跳过休息",
                        finishOrStopIntent
                    ).build()
                )
            } else {
                val toggleLabel = if (payload.isRunning) "暂停" else "继续"
                builder.addAction(
                    Notification.Action.Builder(
                        Icon.createWithResource(context, R.drawable.ic_notification_deskmate),
                        toggleLabel,
                        togglePauseIntent
                    ).build()
                )
                builder.addAction(
                    Notification.Action.Builder(
                        Icon.createWithResource(context, R.drawable.ic_notification_deskmate),
                        "完成结算",
                        finishOrStopIntent
                    ).build()
                )
            }

            return builder.build()
        }

        val firstAttempt = construct(withVivoExtras = attachVivoSuperx)
        val promotable = runCatching { firstAttempt.hasPromotableCharacteristics() }.getOrDefault(false)
        if (attachVivoSuperx && !promotable) {
            // Ensure vendor extras never break Android 16 native Live Updates eligibility
            val cleanAttempt = construct(withVivoExtras = false)
            val cleanPromotable = runCatching { cleanAttempt.hasPromotableCharacteristics() }.getOrDefault(false)
            return BuiltIslandNotification(
                notification = cleanAttempt,
                hasPromotableCharacteristics = cleanPromotable,
                vivoSuperxAttached = false
            )
        }
        return BuiltIslandNotification(
            notification = firstAttempt,
            hasPromotableCharacteristics = promotable,
            vivoSuperxAttached = attachVivoSuperx
        )
    }

    private fun buildLegacyCompatible(
        context: Context,
        channelId: String,
        payload: LiveIslandPayload,
        openAppIntent: PendingIntent,
        togglePauseIntent: PendingIntent,
        finishOrStopIntent: PendingIntent,
        attachVivoSuperx: Boolean,
        vivoOperation: Int,
        changeSequence: Int,
        nowWallMs: Long
    ): BuiltIslandNotification {
        val primaryColor = when {
            payload.isBreak || payload.isPaused -> COLOR_AMBER_INT
            payload.isCoStudying -> COLOR_CORAL_INT
            else -> COLOR_SAGE_INT
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_deskmate)
            .setContentTitle(IslandFormatter.notificationTitle(payload))
            .setContentText(IslandFormatter.contentText(payload))
            .setSubText(IslandFormatter.subText(payload))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setColor(primaryColor)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent)
            .setProgress(1000, payload.progressPermille, false)

        if (payload.isRunning) {
            builder
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(payload.isCountdown)
                .setWhen(IslandFormatter.computeChronometerBaseWallMs(payload, nowWallMs))
        } else {
            builder
                .setShowWhen(false)
                .setUsesChronometer(false)
        }

        if (payload.isPreview) {
            builder.addAction(
                R.drawable.ic_notification_deskmate,
                "结束预览",
                finishOrStopIntent
            )
        } else if (payload.isBreak) {
            builder.addAction(
                R.drawable.ic_notification_deskmate,
                "跳过休息",
                finishOrStopIntent
            )
        } else {
            val toggleLabel = if (payload.isRunning) "暂停" else "继续"
            builder.addAction(
                R.drawable.ic_notification_deskmate,
                toggleLabel,
                togglePauseIntent
            )
            builder.addAction(
                R.drawable.ic_notification_deskmate,
                "完成结算",
                finishOrStopIntent
            )
        }

        if (attachVivoSuperx) {
            builder.addExtras(
                buildVivoSuperxExtras(
                    context = context,
                    payload = payload,
                    openAppIntent = openAppIntent,
                    operation = vivoOperation,
                    changeSequence = changeSequence
                )
            )
        }

        return BuiltIslandNotification(
            notification = builder.build(),
            hasPromotableCharacteristics = false,
            vivoSuperxAttached = attachVivoSuperx
        )
    }

    /**
     * Emits an explicit SuperX end/dismiss notification (operation = 2) on vivo devices
     * so OriginOS clears any cached island card cleanly before cancel().
     */
    fun buildVivoDismissNotification(
        context: Context,
        channelId: String,
        changeSequence: Int
    ): Notification {
        val extras = Bundle().apply {
            putInt("notification.superx.operation", 2)
            putBoolean("notification.superx.showNotify", false)
            putInt("notification.superx.changedRecord", changeSequence)
            putInt("notification.superx.keepDuration", 0)
        }
        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_deskmate)
            .setContentTitle("同桌")
            .setContentText("专注已结束")
            .setAutoCancel(true)
            .setSilent(true)
            .addExtras(extras)
            .build()
    }

    fun buildVivoSuperxExtras(
        context: Context,
        payload: LiveIslandPayload,
        openAppIntent: PendingIntent,
        operation: Int,
        changeSequence: Int
    ): Bundle {
        val scene = BuildConfig.VIVO_ATOMIC_SCENE
        if (scene.isBlank()) return Bundle()
        val icon = Icon.createWithResource(context, R.drawable.ic_notification_deskmate)
        val status = when {
            payload.isBreak -> if (payload.isLongBreak) "深度长休" else "课间休息"
            payload.isPaused -> "已暂停"
            payload.isCoStudying -> "同频专注"
            else -> "专注中"
        }
        val accent = when {
            payload.isBreak || payload.isPaused -> COLOR_AMBER_INT
            payload.isCoStudying -> COLOR_CORAL_INT
            else -> COLOR_SAGE_INT
        }
        val minutes = if (payload.isCountdown) (payload.remainingSeconds + 59) / 60 else payload.liveElapsedSeconds / 60
        val time = if (payload.isPaused) "暂停" else "${minutes}分"
        val baseTitle = if (payload.isBreak) (if (payload.isLongBreak) "深度长休" else "课间休息") else payload.subject
        val base = Bundle().apply {
            putParcelable("notification.superx.baseInfos.icon", icon)
            putCharSequence("notification.superx.baseInfos.title", baseTitle)
            putCharSequence("notification.superx.baseInfos.content", status)
        }
        val card = Bundle().apply {
            putString("notification.superx.infos.describe", when {
                payload.isBreak -> "休息剩余"
                payload.isPomodoro -> "剩余时间"
                else -> "已专注"
            })
            putString("notification.superx.infos.coreInfo", time)
            putParcelable("notification.superx.infos.image", icon)
        }
        val small = Bundle().apply {
            putParcelable("notification.superx.shortInfos.image", icon)
            putParcelable("notification.superx.shortInfos.imageClickResp", openAppIntent)
            putString("notification.superx.shortInfos.describeShort", baseTitle)
            putString("notification.superx.shortInfos.coreInfoShort", time)
        }
        val capsule = Bundle().apply {
            putInt("notification.superx.capsule.state", 1)
            putParcelable("notification.superx.capsule.icon", icon)
            putString("notification.superx.capsule.content", time)
        }
        val island = Bundle().apply {
            putInt("island.superx.leftTemplate", 1)
            putBundle("island.superx.leftInfo", Bundle().apply {
                putParcelable("island.superx.leftInfo.icon", icon)
                putCharSequence("island.superx.leftInfo.content", time)
            })
            putInt("island.superx.rightTemplate", 2)
            putBundle("island.superx.rightInfo", Bundle().apply {
                putInt("island.superx.rightInfo.progressValue", payload.progressPermille / 10)
                putInt("island.superx.rightInfo.progressColor", accent)
                putInt("island.superx.rightInfo.progressState", 0)
            })
            putInt("island.superx.islandClick", 0)
            putInt("island.superx.template", 1)
            putParcelable("island.superx.clickResp", openAppIntent)
        }
        return Bundle().apply {
            putString("notification.superx.scene", scene)
            putInt("notification.superx.operation", operation)
            putInt("notification.superx.changedRecord", changeSequence)
            putBoolean("notification.superx.showNotify", true)
            putBoolean("notification.superx.sound", false)
            putInt("notification.superx.template", 1)
            putParcelable("notification.superx.clickResp", openAppIntent)
            putBundle("notification.superx.baseInfos", base)
            putBundle("notification.superx.infos", card)
            putBundle("notification.superx.shortInfos", small)
            putBundle("notification.superx.capsule", capsule)
            putBundle("notification.superx.island", island)
        }
    }
}
