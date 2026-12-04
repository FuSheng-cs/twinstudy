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
import org.json.JSONArray
import org.json.JSONObject
import top.tiantaishiju.twinstudy.R

data class BuiltIslandNotification(
    val notification: Notification,
    val hasPromotableCharacteristics: Boolean,
    val vivoSuperxAttached: Boolean
)

/**
 * Builds ongoing study timer notifications tailored for:
 * 1. Android 16 (API 36+) Live Updates -> powers vivo OriginOS 6 原子岛 & Honor MagicOS 10 灵动胶囊 natively.
 * 2. vivo OriginOS optional SuperX metadata bridge (with automatic safety fallback if it affects API 36 promotability).
 * 3. Android 14/15 high-visibility silent Chronometer + Progress foreground card with direct island quick actions.
 */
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
                payload.isPaused -> COLOR_AMBER_INT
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
                        Icon.createWithResource(context, R.drawable.ic_notification_leaf)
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
                .setSmallIcon(R.drawable.ic_notification_leaf)
                .setContentTitle(IslandFormatter.contentTitle(payload))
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
                    .setChronometerCountDown(payload.isPomodoro)
                    .setWhen(IslandFormatter.computeChronometerBaseWallMs(payload, nowWallMs))
            } else {
                builder
                    .setShowWhen(false)
                    .setUsesChronometer(false)
            }

            if (payload.isPreview) {
                builder.addAction(
                    Notification.Action.Builder(
                        Icon.createWithResource(context, R.drawable.ic_notification_leaf),
                        "结束预览",
                        finishOrStopIntent
                    ).build()
                )
            } else {
                val toggleLabel = if (payload.isRunning) "暂停" else "继续"
                builder.addAction(
                    Notification.Action.Builder(
                        Icon.createWithResource(context, R.drawable.ic_notification_leaf),
                        toggleLabel,
                        togglePauseIntent
                    ).build()
                )
                builder.addAction(
                    Notification.Action.Builder(
                        Icon.createWithResource(context, R.drawable.ic_notification_leaf),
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
            payload.isPaused -> COLOR_AMBER_INT
            payload.isCoStudying -> COLOR_CORAL_INT
            else -> COLOR_SAGE_INT
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_leaf)
            .setContentTitle(IslandFormatter.contentTitle(payload))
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
                .setChronometerCountDown(payload.isPomodoro)
                .setWhen(IslandFormatter.computeChronometerBaseWallMs(payload, nowWallMs))
        } else {
            builder
                .setShowWhen(false)
                .setUsesChronometer(false)
        }

        if (payload.isPreview) {
            builder.addAction(
                R.drawable.ic_notification_leaf,
                "结束预览",
                finishOrStopIntent
            )
        } else {
            val toggleLabel = if (payload.isRunning) "暂停" else "继续"
            builder.addAction(
                R.drawable.ic_notification_leaf,
                toggleLabel,
                togglePauseIntent
            )
            builder.addAction(
                R.drawable.ic_notification_leaf,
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
            putInt("notification.superx.changeRecord", changeSequence)
            putInt("notification.superx.keepDuration", 0)
        }
        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_leaf)
            .setContentTitle("双影共学")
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
        val accentHex = when {
            payload.isPaused -> "#FFC98A2C"
            payload.isCoStudying -> "#FFD96B52"
            else -> "#FF2F6F5E"
        }
        val shortChip = IslandFormatter.shortCriticalText(payload)
        val leftText = if (payload.isCoStudying) "同频" else payload.subject.take(4)

        val capsuleJson = JSONObject().apply {
            put("type", 3)
            put("status", if (payload.isRunning) 1 else 2)
            put("bgColor", accentHex)
            put("remind", false)
            put("title", payload.subject.take(6))
            put("content", shortChip)
        }
        val islandJson = JSONObject().apply {
            put("leftTemplate", 1)
            put("rightTemplate", 1)
            put(
                "leftInfo",
                JSONObject().apply {
                    put("text", leftText)
                    put("textColor", "#FFFFFF")
                }
            )
            put(
                "rightInfo",
                JSONObject().apply {
                    put("text", shortChip)
                    put("textColor", "#FFFFFF")
                    put("waveColor", JSONArray().put(accentHex))
                }
            )
        }

        val baseInfos = Bundle().apply {
            putCharSequence("notification.superx.baseInfos.title", IslandFormatter.contentTitle(payload))
            putCharSequence("notification.superx.baseInfos.content", IslandFormatter.contentText(payload))
        }

        // Keep standard OriginOS hint extras without setting islandNotify=true or vendor-reserved
        // scene keys, so VivoSuperXCoordinator never hides our Android 16 ProgressStyle shade card.
        return Bundle().apply {
            putInt("notification.superx.operation", operation.coerceIn(0, 2))
            putBoolean("notification.superx.showNotify", true)
            putInt("notification.superx.template", 2)
            putString("notification.superx.scene", "STUDY_FOCUS")
            putInt("notification.superx.changeRecord", changeSequence)
            putParcelable("notification.superx.clickResp", openAppIntent)
            putBundle("notification.superx.baseInfos", baseInfos)
            putString("notification.superx.capsuleData", capsuleJson.toString())
            putString("notification.superx.islandData", islandJson.toString())
            putInt("notification.superx.progress", payload.progressPermille / 10)
            putInt("notification.superx.accentColor", Color.parseColor(accentHex))
        }
    }
}
