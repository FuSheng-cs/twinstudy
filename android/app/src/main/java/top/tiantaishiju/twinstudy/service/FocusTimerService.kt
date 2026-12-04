package top.tiantaishiju.twinstudy.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import top.tiantaishiju.twinstudy.BuildConfig
import top.tiantaishiju.twinstudy.MainActivity
import top.tiantaishiju.twinstudy.R
import top.tiantaishiju.twinstudy.TwinStudyApp
import top.tiantaishiju.twinstudy.data.FocusSession
import top.tiantaishiju.twinstudy.data.SessionStore
import top.tiantaishiju.twinstudy.data.TimerMath
import top.tiantaishiju.twinstudy.island.AppForegroundTracker
import top.tiantaishiju.twinstudy.island.CutoutPreset
import top.tiantaishiju.twinstudy.island.DeviceRomDetector
import top.tiantaishiju.twinstudy.island.FloatingIslandController
import top.tiantaishiju.twinstudy.island.LiveIslandNotificationBuilder
import top.tiantaishiju.twinstudy.island.LiveIslandPayload

data class IslandRuntimeDiagnostics(
    val isPreviewActive: Boolean = false,
    val previewPayload: LiveIslandPayload? = null,
    val lastNotificationPromotable: Boolean? = null,
    val lastVivoSuperxAttached: Boolean = false
)

class FocusTimerService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null
    private lateinit var sessionStore: SessionStore
    private lateinit var floatingIsland: FloatingIslandController
    private val romInfo by lazy { DeviceRomDetector.detect() }

    private var sessionId: String = ""
    private var subject: String = "专注学习"
    private var mode: String = "pomodoro"
    private var plannedMinutes: Int = 25
    private var status: String = "running"
    private var partnerName: String? = null
    private var partnerAvatar: String? = null
    private var partnerSubject: String? = null
    private var isPreviewMode: Boolean = false

    private var anchorRealtimeMs: Long = 0L
    private var anchorBaseSeconds: Int = 0
    private var lastHeartbeatElapsed: Int = -1
    private var changeSequence: Int = 0
    private var hasMountedIsland: Boolean = false
    private var lastNotificationSignature: String = ""

    private val foregroundListener: (Boolean) -> Unit = { _ ->
        floatingIsland.refreshVisibility(
            enabled = sessionStore.isFloatingIslandEnabled(),
            preset = CutoutPreset.fromKey(sessionStore.getCutoutPresetKey())
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        sessionStore = SessionStore(applicationContext)
        ensureChannels()
        floatingIsland = FloatingIslandController(
            context = this,
            onTogglePause = {
                if (!isPreviewMode && sessionId.isNotBlank()) {
                    TwinStudyApp.from(applicationContext).repository.onServiceTogglePause()
                }
            },
            onFinishOrStop = {
                if (isPreviewMode) {
                    stopPreviewAndExit()
                } else if (sessionId.isNotBlank()) {
                    TwinStudyApp.from(applicationContext).repository.onServiceFinishNow()
                }
            }
        )
        AppForegroundTracker.addListener(foregroundListener)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                dismissAllAndStop()
                return START_NOT_STICKY
            }
            ACTION_STOP_PREVIEW -> {
                if (isPreviewMode) {
                    stopPreviewAndExit()
                }
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PAUSE -> {
                if (!isPreviewMode && sessionId.isNotBlank()) {
                    TwinStudyApp.from(applicationContext).repository.onServiceTogglePause()
                }
                return START_STICKY
            }
            ACTION_FINISH_NOW -> {
                if (isPreviewMode) {
                    stopPreviewAndExit()
                } else if (sessionId.isNotBlank()) {
                    TwinStudyApp.from(applicationContext).repository.onServiceFinishNow()
                }
                return START_NOT_STICKY
            }
            ACTION_REFRESH_ISLAND_CONFIG -> {
                if (sessionId.isNotBlank() || isPreviewMode) {
                    val payload = currentPayload()
                    val built = buildLiveNotification(payload, operation = 1)
                    updateNotificationSafe(built.notification)
                    floatingIsland.update(
                        payload = payload,
                        enabled = sessionStore.isFloatingIslandEnabled(),
                        preset = CutoutPreset.fromKey(sessionStore.getCutoutPresetKey())
                    )
                    return START_STICKY
                }
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PREVIEW_ISLAND -> {
                // Never clobber an active real study session
                if (sessionId.isNotBlank() && !isPreviewMode) {
                    floatingIsland.refreshVisibility(
                        enabled = sessionStore.isFloatingIslandEnabled(),
                        preset = CutoutPreset.fromKey(sessionStore.getCutoutPresetKey())
                    )
                    return START_STICKY
                }
                isPreviewMode = true
                sessionId = PREVIEW_SESSION_ID
                subject = "高数冲刺"
                mode = "pomodoro"
                plannedMinutes = 1
                status = "running"
                partnerName = "Ta"
                partnerAvatar = "🐰"
                partnerSubject = "英语阅读"
                anchorBaseSeconds = 35 // 25 seconds countdown demo
                anchorRealtimeMs = SystemClock.elapsedRealtime()
                hasMountedIsland = false
                lastNotificationSignature = ""

                val initialPayload = currentPayload()
                _diagnostics.value = _diagnostics.value.copy(
                    isPreviewActive = true,
                    previewPayload = initialPayload
                )
                val built = buildLiveNotification(initialPayload, operation = 0)
                hasMountedIsland = true
                lastNotificationSignature = notificationSignature(initialPayload)
                startForegroundSafe(built.notification)
                floatingIsland.update(
                    payload = initialPayload,
                    enabled = sessionStore.isFloatingIslandEnabled(),
                    preset = CutoutPreset.fromKey(sessionStore.getCutoutPresetKey())
                )
                startTickLoop()
                return START_NOT_STICKY
            }
            ACTION_SYNC -> {
                val id = intent.getStringExtra(EXTRA_SESSION_ID).orEmpty()
                if (id.isBlank()) {
                    dismissAllAndStop()
                    return START_NOT_STICKY
                }
                val isNewMount = !hasMountedIsland || sessionId != id || isPreviewMode
                isPreviewMode = false
                sessionId = id
                subject = intent.getStringExtra(EXTRA_SUBJECT) ?: "专注学习"
                mode = intent.getStringExtra(EXTRA_MODE) ?: "pomodoro"
                plannedMinutes = intent.getIntExtra(EXTRA_PLANNED_MINUTES, 25)
                status = intent.getStringExtra(EXTRA_STATUS) ?: "running"
                partnerName = intent.getStringExtra(EXTRA_PARTNER_NAME)?.takeIf { it.isNotBlank() }
                partnerAvatar = intent.getStringExtra(EXTRA_PARTNER_AVATAR)?.takeIf { it.isNotBlank() }
                partnerSubject = intent.getStringExtra(EXTRA_PARTNER_SUBJECT)?.takeIf { it.isNotBlank() }
                anchorBaseSeconds = intent.getIntExtra(EXTRA_ELAPSED_SECONDS, 0)
                anchorRealtimeMs = SystemClock.elapsedRealtime()
                lastHeartbeatElapsed = anchorBaseSeconds
                lastNotificationSignature = ""
                _diagnostics.value = _diagnostics.value.copy(
                    isPreviewActive = false,
                    previewPayload = null
                )

                val initialPayload = currentPayload()
                val built = buildLiveNotification(initialPayload, operation = if (isNewMount) 0 else 1)
                hasMountedIsland = true
                lastNotificationSignature = notificationSignature(initialPayload)
                startForegroundSafe(built.notification)
                floatingIsland.update(
                    payload = initialPayload,
                    enabled = sessionStore.isFloatingIslandEnabled(),
                    preset = CutoutPreset.fromKey(sessionStore.getCutoutPresetKey())
                )
                startTickLoop()
            }
        }
        return START_STICKY
    }

    private fun startTickLoop() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (true) {
                val snapshot = snapshotSession()
                val liveElapsed = TimerMath.computeLiveElapsedSeconds(
                    session = snapshot,
                    nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
                    anchorElapsedRealtimeMs = anchorRealtimeMs,
                    anchorBaseSeconds = anchorBaseSeconds
                )
                val payload = LiveIslandPayload(
                    sessionId = sessionId,
                    subject = subject,
                    mode = mode,
                    plannedMinutes = plannedMinutes,
                    status = status,
                    liveElapsedSeconds = liveElapsed,
                    partnerName = partnerName,
                    partnerAvatar = partnerAvatar,
                    partnerSubject = partnerSubject,
                    isPreview = isPreviewMode
                )

                if (isPreviewMode) {
                    _diagnostics.value = _diagnostics.value.copy(
                        isPreviewActive = true,
                        previewPayload = payload
                    )
                }

                val sig = notificationSignature(payload)
                if (sig != lastNotificationSignature) {
                    val built = buildLiveNotification(payload, operation = 1)
                    updateNotificationSafe(built.notification)
                    lastNotificationSignature = sig
                }
                floatingIsland.update(
                    payload = payload,
                    enabled = sessionStore.isFloatingIslandEnabled(),
                    preset = CutoutPreset.fromKey(sessionStore.getCutoutPresetKey())
                )

                if (!isPreviewMode && status == "running" && liveElapsed - lastHeartbeatElapsed >= 15) {
                    lastHeartbeatElapsed = liveElapsed
                    runCatching {
                        TwinStudyApp.from(applicationContext).repository.onServiceHeartbeat(sessionId)
                    }
                }

                if (TimerMath.isPomodoroReachedZero(snapshot, liveElapsed)) {
                    if (isPreviewMode) {
                        stopPreviewAndExit()
                    } else {
                        postCompletionNotification(subject, plannedMinutes)
                        runCatching {
                            TwinStudyApp.from(applicationContext).repository.onServicePomodoroComplete(sessionId)
                        }
                        dismissAllAndStop()
                    }
                    break
                }

                delay(1000L)
            }
        }
    }

    private fun snapshotSession(): FocusSession = FocusSession(
        id = sessionId,
        userId = "",
        coupleId = null,
        planId = null,
        subject = subject,
        mode = mode,
        plannedMinutes = plannedMinutes,
        status = status,
        startedAt = 0.0,
        lastResumedAt = 0.0,
        accumulatedSeconds = anchorBaseSeconds,
        elapsedSeconds = anchorBaseSeconds,
        endedAt = null,
        earnedPoints = 0,
        note = ""
    )

    private fun currentPayload(): LiveIslandPayload {
        val snapshot = snapshotSession()
        val liveElapsed = TimerMath.computeLiveElapsedSeconds(
            session = snapshot,
            nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
            anchorElapsedRealtimeMs = anchorRealtimeMs,
            anchorBaseSeconds = anchorBaseSeconds
        )
        return LiveIslandPayload(
            sessionId = sessionId,
            subject = subject,
            mode = mode,
            plannedMinutes = plannedMinutes,
            status = status,
            liveElapsedSeconds = liveElapsed,
            partnerName = partnerName,
            partnerAvatar = partnerAvatar,
            partnerSubject = partnerSubject,
            isPreview = isPreviewMode
        )
    }

    private fun buildLiveNotification(
        payload: LiveIslandPayload,
        operation: Int
    ) = LiveIslandNotificationBuilder.build(
        context = this,
        channelId = CHANNEL_TIMER_LIVE,
        payload = payload,
        openAppIntent = createOpenFocusPendingIntent(101),
        togglePauseIntent = createServiceActionPendingIntent(ACTION_TOGGLE_PAUSE, 201),
        finishOrStopIntent = createServiceActionPendingIntent(
            if (payload.isPreview) ACTION_STOP_PREVIEW else ACTION_FINISH_NOW,
            202
        ),
        attachVivoSuperx = romInfo.isVivo && BuildConfig.VIVO_ATOMIC_SCENE.isNotBlank() && sessionStore.isVivoSuperxEnabled(),
        vivoOperation = operation,
        changeSequence = ++changeSequence
    ).also { built ->
        _diagnostics.value = _diagnostics.value.copy(
            isPreviewActive = isPreviewMode,
            lastNotificationPromotable = built.hasPromotableCharacteristics,
            lastVivoSuperxAttached = built.vivoSuperxAttached
        )
    }

    private fun createOpenFocusPendingIntent(requestCode: Int): PendingIntent {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_TAB, "focus")
        }
        return PendingIntent.getActivity(
            this,
            requestCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createServiceActionPendingIntent(actionName: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, FocusTimerService::class.java).apply {
            action = actionName
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun postCompletionNotification(subjectName: String, minutes: Int) {
        if (!canPostNotifications(this)) return
        val pendingIntent = createOpenFocusPendingIntent(102)
        val notification = NotificationCompat.Builder(this, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_leaf)
            .setContentTitle("完成一轮专注 ✨")
            .setContentText("「$subjectName」已专注 $minutes 分钟，星光已记录")
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        val manager = getSystemService(NotificationManager::class.java)
        runCatching { manager.notify(COMPLETION_NOTIFICATION_ID, notification) }
    }

    private fun emitVivoSuperxDismissIfNeeded() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (hasMountedIsland && romInfo.isVivo && BuildConfig.VIVO_ATOMIC_SCENE.isNotBlank() && sessionStore.isVivoSuperxEnabled() && canPostNotifications(this)) {
            runCatching {
                val dismissNotif = LiveIslandNotificationBuilder.buildVivoDismissNotification(
                    context = this,
                    channelId = CHANNEL_TIMER_LIVE,
                    changeSequence = ++changeSequence
                )
                manager.notify(ONGOING_NOTIFICATION_ID, dismissNotif)
            }
        }
        runCatching {
            manager.cancel(ONGOING_NOTIFICATION_ID)
            manager.cancel(VIVO_SUPERX_TAG, ONGOING_NOTIFICATION_ID)
        }
    }

    private fun notificationSignature(payload: LiveIslandPayload): String {
        val highFreq = payload.isPreview || (payload.isPomodoro && payload.remainingSeconds <= 60)
        val timeBucket = if (highFreq) payload.displaySeconds else payload.liveElapsedSeconds / 15
        val title = top.tiantaishiju.twinstudy.island.IslandFormatter.notificationTitle(payload)
        return "${payload.sessionId}|${payload.status}|$timeBucket|$title|${payload.partnerName}|${payload.partnerSubject}"
    }

    private fun stopPreviewAndExit() {
        isPreviewMode = false
        _diagnostics.value = _diagnostics.value.copy(
            isPreviewActive = false,
            previewPayload = null
        )
        dismissAllAndStop()
    }

    private fun dismissAllAndStop() {
        tickJob?.cancel()
        floatingIsland.dismiss()
        emitVivoSuperxDismissIfNeeded()
        hasMountedIsland = false
        lastNotificationSignature = ""
        sessionId = ""
        isPreviewMode = false
        _diagnostics.value = _diagnostics.value.copy(
            isPreviewActive = false,
            previewPayload = null
        )
        stopForegroundCompat()
        stopSelf()
    }

    private fun startForegroundSafe(notification: Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    ONGOING_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(ONGOING_NOTIFICATION_ID, notification)
            }
        }
    }

    private fun updateNotificationSafe(notification: Notification) {
        if (!canPostNotifications(this)) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.notify(ONGOING_NOTIFICATION_ID, notification) }
    }

    private fun stopForegroundCompat() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
    }

    private fun ensureChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        // New silent IMPORTANCE_DEFAULT channel required for Android 16 Live Updates,
        // vivo OriginOS 原子岛, and Honor MagicOS 灵动胶囊 promotion.
        val liveTimerChannel = NotificationChannel(
            CHANNEL_TIMER_LIVE,
            "实况专注胶囊（原子岛 / 灵动胶囊）",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "进行中的双影共学专注倒计时与同频状态，静默实时更新并适配灵动岛"
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val alertChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "专注完成与想你提醒",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "番茄结束结算与伴侣互动提醒"
        }
        manager.createNotificationChannel(liveTimerChannel)
        manager.createNotificationChannel(alertChannel)
    }

    override fun onDestroy() {
        AppForegroundTracker.removeListener(foregroundListener)
        tickJob?.cancel()
        floatingIsland.dismiss()
        emitVivoSuperxDismissIfNeeded()
        hasMountedIsland = false
        lastNotificationSignature = ""
        _diagnostics.value = _diagnostics.value.copy(
            isPreviewActive = false,
            previewPayload = null
        )
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_TIMER = "twinstudy_focus_timer"
        const val CHANNEL_TIMER_LIVE = "twinstudy_focus_live_v2"
        const val CHANNEL_ALERTS = "twinstudy_alerts"

        private const val ONGOING_NOTIFICATION_ID = 4101
        private const val COMPLETION_NOTIFICATION_ID = 4102
        private const val PREVIEW_SESSION_ID = "__island_preview__"
        private const val VIVO_SUPERX_TAG = "VIVO_SUPERX_TAG"

        private const val ACTION_SYNC = "top.tiantaishiju.twinstudy.action.SYNC_FOCUS"
        private const val ACTION_STOP = "top.tiantaishiju.twinstudy.action.STOP_FOCUS"
        private const val ACTION_TOGGLE_PAUSE = "top.tiantaishiju.twinstudy.action.TOGGLE_PAUSE"
        private const val ACTION_FINISH_NOW = "top.tiantaishiju.twinstudy.action.FINISH_NOW"
        private const val ACTION_PREVIEW_ISLAND = "top.tiantaishiju.twinstudy.action.PREVIEW_ISLAND"
        private const val ACTION_STOP_PREVIEW = "top.tiantaishiju.twinstudy.action.STOP_PREVIEW"
        private const val ACTION_REFRESH_ISLAND_CONFIG = "top.tiantaishiju.twinstudy.action.REFRESH_ISLAND_CONFIG"

        private const val EXTRA_SESSION_ID = "session_id"
        private const val EXTRA_SUBJECT = "subject"
        private const val EXTRA_MODE = "mode"
        private const val EXTRA_PLANNED_MINUTES = "planned_minutes"
        private const val EXTRA_STATUS = "status"
        private const val EXTRA_ELAPSED_SECONDS = "elapsed_seconds"
        private const val EXTRA_PARTNER_NAME = "partner_name"
        private const val EXTRA_PARTNER_AVATAR = "partner_avatar"
        private const val EXTRA_PARTNER_SUBJECT = "partner_subject"

        private val _diagnostics = MutableStateFlow(IslandRuntimeDiagnostics())
        val diagnostics: StateFlow<IslandRuntimeDiagnostics> = _diagnostics.asStateFlow()

        fun canPostNotifications(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun syncSession(
            context: Context,
            session: FocusSession,
            partnerName: String? = null,
            partnerAvatar: String? = null,
            partnerSubject: String? = null
        ) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_SYNC
                putExtra(EXTRA_SESSION_ID, session.id)
                putExtra(EXTRA_SUBJECT, session.subject)
                putExtra(EXTRA_MODE, session.mode)
                putExtra(EXTRA_PLANNED_MINUTES, session.plannedMinutes)
                putExtra(EXTRA_STATUS, session.status)
                putExtra(EXTRA_ELAPSED_SECONDS, session.elapsedSeconds)
                putExtra(EXTRA_PARTNER_NAME, partnerName ?: "")
                putExtra(EXTRA_PARTNER_AVATAR, partnerAvatar ?: "")
                putExtra(EXTRA_PARTNER_SUBJECT, partnerSubject ?: "")
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun startIslandPreview(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_PREVIEW_ISLAND
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stopIslandPreview(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_STOP_PREVIEW
            }
            runCatching { context.startService(intent) }
        }

        fun refreshIslandConfig(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_REFRESH_ISLAND_CONFIG
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.stopService(intent)
            }
        }
    }
}
