package top.tiantaishiju.twinstudy.data

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import top.tiantaishiju.twinstudy.BuildConfig
import top.tiantaishiju.twinstudy.island.CutoutPreset
import top.tiantaishiju.twinstudy.service.FocusTimerService
import top.tiantaishiju.twinstudy.service.NudgeSyncWorker

data class AppUiState(
    val isAuthenticated: Boolean = false,
    val authNotice: String? = null,
    val isAuthBusy: Boolean = false,
    val serverUrl: String = TwinConstants.DEFAULT_SERVER_URL,
    val notificationsEnabled: Boolean = true,
    val floatingIslandEnabled: Boolean = false,
    val cutoutPreset: CutoutPreset = CutoutPreset.AUTO,
    val vivoSuperxEnabled: Boolean = true,

    val isLoadingDashboard: Boolean = false,
    val dashboardError: String? = null,
    val overview: CoupleOverview? = null,
    val plans: PlansResponse? = null,
    val selectedPlanFilter: PlanFilter = PlanFilter.ALL,
    val activeInvite: InviteResponse? = null,
    val isPairingBusy: Boolean = false,
    val isSavingPlan: Boolean = false,

    val focusState: FocusStateResponse? = null,
    val focusHistory: FocusHistoryResponse? = null,
    val isFocusBusy: Boolean = false,
    val focusError: String? = null,
    val pendingOfflineFinishSessionId: String? = null,
    val lastFinishResult: FinishFocusResult? = null,
    val timerAnchorRealtimeMs: Long = 0L,
    val timerAnchorBaseSeconds: Int = 0,
    val liveElapsedSeconds: Int = 0,

    val nudges: NudgesResponse? = null,
    val rewards: RewardsResponse? = null,
    val isInteractBusy: Boolean = false,
    val interactError: String? = null,
    val nudgeCooldownUntilRealtimeMs: Long = 0L,
    val nudgeCooldownSecondsLeft: Int = 0,

    val snackbarMessage: String? = null
)

object AppStateReducer {
    fun onUnauthorized(state: AppUiState, notice: String = "登录状态已过期，请重新登录"): AppUiState {
        return AppUiState(
            isAuthenticated = false,
            authNotice = notice,
            serverUrl = state.serverUrl,
            notificationsEnabled = state.notificationsEnabled,
            floatingIslandEnabled = state.floatingIslandEnabled,
            cutoutPreset = state.cutoutPreset,
            vivoSuperxEnabled = state.vivoSuperxEnabled
        )
    }

    fun onLoggedOut(state: AppUiState): AppUiState {
        return AppUiState(
            isAuthenticated = false,
            authNotice = null,
            serverUrl = state.serverUrl,
            notificationsEnabled = state.notificationsEnabled,
            floatingIslandEnabled = state.floatingIslandEnabled,
            cutoutPreset = state.cutoutPreset,
            vivoSuperxEnabled = state.vivoSuperxEnabled
        )
    }

    fun withAnchoredSession(
        state: AppUiState,
        session: FocusSession?,
        nowRealtimeMs: Long
    ): AppUiState {
        if (session == null) {
            return state.copy(
                timerAnchorRealtimeMs = 0L,
                timerAnchorBaseSeconds = 0,
                liveElapsedSeconds = 0
            )
        }
        val base = session.elapsedSeconds.coerceIn(0, TimerMath.maxSecondsFor(session))
        return state.copy(
            timerAnchorRealtimeMs = nowRealtimeMs,
            timerAnchorBaseSeconds = base,
            liveElapsedSeconds = base
        )
    }

    fun shouldTriggerAutoFinish(
        state: AppUiState,
        liveElapsedSeconds: Int,
        inFlightSessionId: String?
    ): Boolean {
        val active = state.focusState?.active ?: return false
        if (state.isFocusBusy) return false
        if (state.pendingOfflineFinishSessionId == active.id) return false
        if (inFlightSessionId == active.id) return false
        return TimerMath.isPomodoroReachedZero(active, liveElapsedSeconds)
    }

    fun onFinishFailure(
        state: AppUiState,
        sessionId: String,
        errorDetail: String
    ): AppUiState {
        return state.copy(
            isFocusBusy = false,
            pendingOfflineFinishSessionId = sessionId,
            focusError = "结束结算失败，点击下方按钮可重试：$errorDetail"
        )
    }
}

class StudyRepository(context: Context) {
    private val appContext = context.applicationContext
    val sessionStore = SessionStore(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(
        AppUiState(
            isAuthenticated = sessionStore.isLoggedIn(),
            serverUrl = sessionStore.getServerUrl(),
            notificationsEnabled = sessionStore.isNotificationsEnabled(),
            floatingIslandEnabled = sessionStore.isFloatingIslandEnabled(),
            cutoutPreset = CutoutPreset.fromKey(sessionStore.getCutoutPresetKey()),
            vivoSuperxEnabled = sessionStore.isVivoSuperxEnabled()
        )
    )
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    val api: ApiClient = ApiClient(
        sessionStore = sessionStore,
        onUnauthorized = { handleUnauthorized() }
    )

    private var tickerJob: Job? = null
    private var autoFinishingSessionId: String? = null
    private var lastSyncedServiceId: String? = null
    private var lastSyncedServiceStatus: String? = null
    private var lastSyncedServiceElapsed: Int = -1
    private var lastSyncedServiceRealtimeMs: Long = 0L
    private var lastSyncedPartnerSignature: String? = null

    init {
        startLocalTickerLoop()
        if (_uiState.value.isAuthenticated) {
            NudgeSyncWorker.schedule(appContext)
            scope.launch {
                refreshAll()
            }
        }
    }

    private fun startLocalTickerLoop() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (true) {
                delay(1000L)
                val current = _uiState.value
                val nowMs = SystemClock.elapsedRealtime()

                // Update nudge cooldown countdown if active
                val cooldownLeft = if (current.nudgeCooldownUntilRealtimeMs > nowMs) {
                    ((current.nudgeCooldownUntilRealtimeMs - nowMs + 999L) / 1000L).toInt()
                } else {
                    0
                }

                val active = current.focusState?.active
                val updatedElapsed = if (active != null && active.isRunning && current.timerAnchorRealtimeMs > 0L) {
                    TimerMath.computeLiveElapsedSeconds(
                        session = active,
                        nowElapsedRealtimeMs = nowMs,
                        anchorElapsedRealtimeMs = current.timerAnchorRealtimeMs,
                        anchorBaseSeconds = current.timerAnchorBaseSeconds
                    )
                } else if (active != null) {
                    active.elapsedSeconds.coerceIn(0, TimerMath.maxSecondsFor(active))
                } else {
                    0
                }

                if (cooldownLeft != current.nudgeCooldownSecondsLeft || updatedElapsed != current.liveElapsedSeconds) {
                    _uiState.update {
                        it.copy(
                            nudgeCooldownSecondsLeft = cooldownLeft,
                            liveElapsedSeconds = updatedElapsed
                        )
                    }
                }

                // Trigger Pomodoro 00:00 auto-finish once when countdown completes
                val latestState = _uiState.value
                if (active != null &&
                    AppStateReducer.shouldTriggerAutoFinish(latestState, updatedElapsed, autoFinishingSessionId)
                ) {
                    autoFinishingSessionId = active.id
                    launch {
                        finishFocusSession(note = "")
                    }
                }
            }
        }
    }

    fun handleUnauthorized() {
        FocusTimerService.stop(appContext)
        autoFinishingSessionId = null
        lastSyncedServiceId = null
        lastSyncedServiceStatus = null
        _uiState.update { AppStateReducer.onUnauthorized(it) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun clearAuthNotice() {
        _uiState.update { it.copy(authNotice = null) }
    }

    fun dismissFinishSummary() {
        _uiState.update { it.copy(lastFinishResult = null) }
    }

    fun setPlanFilter(filter: PlanFilter) {
        _uiState.update { it.copy(selectedPlanFilter = filter) }
    }

    fun updateServerUrl(rawUrl: String): Result<String> {
        val checked = UrlSanitizer.sanitize(rawUrl, BuildConfig.DEBUG)
        checked.onSuccess { clean ->
            if (clean != sessionStore.getServerUrl()) {
                val wasLoggedIn = _uiState.value.isAuthenticated
                sessionStore.setServerUrl(clean)
                stopServiceSync()
                NudgeSyncWorker.cancel(appContext)
                autoFinishingSessionId = null
                _uiState.update {
                    AppStateReducer.onLoggedOut(it).copy(serverUrl = clean,
                        authNotice = if (wasLoggedIn) "服务器已切换，请登录该服务器的账号" else null)
                }
            }
        }
        return checked
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        sessionStore.setNotificationsEnabled(enabled)
        _uiState.update { it.copy(notificationsEnabled = enabled) }
        if (enabled && _uiState.value.isAuthenticated) {
            NudgeSyncWorker.schedule(appContext)
        } else if (!enabled) {
            NudgeSyncWorker.cancel(appContext)
        }
    }

    fun setFloatingIslandEnabled(enabled: Boolean) {
        sessionStore.setFloatingIslandEnabled(enabled)
        _uiState.update { it.copy(floatingIslandEnabled = enabled) }
        FocusTimerService.refreshIslandConfig(appContext)
    }

    fun setCutoutPreset(preset: CutoutPreset) {
        sessionStore.setCutoutPresetKey(preset.key)
        _uiState.update { it.copy(cutoutPreset = preset) }
        FocusTimerService.refreshIslandConfig(appContext)
    }

    fun setVivoSuperxEnabled(enabled: Boolean) {
        sessionStore.setVivoSuperxEnabled(enabled)
        _uiState.update { it.copy(vivoSuperxEnabled = enabled) }
        FocusTimerService.refreshIslandConfig(appContext)
    }

    fun startIslandPreview() {
        val active = _uiState.value.focusState?.active
        if (active != null && active.isActive) {
            FocusTimerService.refreshIslandConfig(appContext)
            showSnackbar("当前已有进行中的专注，已实时同步至灵动岛")
            return
        }
        FocusTimerService.startIslandPreview(appContext)
        val floatingReady = _uiState.value.floatingIslandEnabled &&
            top.tiantaishiju.twinstudy.island.IslandSettingsNavigator.canDrawOverlay(appContext)
        showSnackbar(
            if (floatingReady) {
                "已开始 25 秒预览，返回桌面可查看开孔胶囊"
            } else {
                "已开始 25 秒应用内预览。桌面显示需要开启悬浮胶囊"
            }
        )
    }

    fun stopIslandPreview() {
        FocusTimerService.stopIslandPreview(appContext)
    }

    suspend fun testServerConnection(candidateUrl: String): Result<String> {
        val checked = UrlSanitizer.sanitize(candidateUrl, BuildConfig.DEBUG)
        if (checked.isFailure) return Result.failure(checked.exceptionOrNull()!!)
        val clean = checked.getOrThrow()
        return runCatching {
            val res = api.healthCheck(clean)
            if (res.optBoolean("ok", false)) {
                "连接成功：双影共学服务端正常"
            } else {
                error("服务器响应异常")
            }
        }
    }

    suspend fun login(username: String, password: String): Result<Unit> {
        val loginServer = sessionStore.getServerUrl()
        _uiState.update { it.copy(isAuthBusy = true, authNotice = null) }
        return try {
            val result = api.login(username, password, loginServer)
            onAuthSuccess(result, loginServer)
            Result.success(Unit)
        } catch (e: Exception) {
            _uiState.update { it.copy(isAuthBusy = false, authNotice = e.message ?: "登录失败") }
            Result.failure(e)
        }
    }

    suspend fun register(
        username: String,
        password: String,
        displayName: String,
        avatarEmoji: String,
        studyGoal: String
    ): Result<Unit> {
        val loginServer = sessionStore.getServerUrl()
        _uiState.update { it.copy(isAuthBusy = true, authNotice = null) }
        return try {
            val result = api.register(username, password, displayName, avatarEmoji, studyGoal, loginServer)
            onAuthSuccess(result, loginServer)
            Result.success(Unit)
        } catch (e: Exception) {
            _uiState.update { it.copy(isAuthBusy = false, authNotice = e.message ?: "注册失败") }
            Result.failure(e)
        }
    }

    private suspend fun onAuthSuccess(result: AuthResult, server: String) {
        sessionStore.saveToken(result.token, server)
        sessionStore.saveUserCache(result.user)
        _uiState.update {
            it.copy(
                isAuthenticated = true,
                isAuthBusy = false,
                authNotice = null
            )
        }
        if (sessionStore.isNotificationsEnabled()) {
            NudgeSyncWorker.schedule(appContext)
        }
        refreshAll()
    }

    suspend fun logout() {
        runCatching { api.logout() }
        sessionStore.clearSession()
        stopServiceSync()
        NudgeSyncWorker.cancel(appContext)
        autoFinishingSessionId = null
        _uiState.update { AppStateReducer.onLoggedOut(it) }
    }

    suspend fun refreshAll() {
        if (!sessionStore.isLoggedIn()) return
        refreshOverviewAndPlans()
        refreshFocusStateAndHistory()
        refreshNudgesAndRewards()
    }

    suspend fun refreshOverviewAndPlans(showSpinner: Boolean = _uiState.value.overview == null) {
        if (!sessionStore.isLoggedIn()) return
        if (showSpinner) {
            _uiState.update { it.copy(isLoadingDashboard = true, dashboardError = null) }
        }
        try {
            val overview = api.getOverview()
            val plans = api.getPlans(overview.date.ifBlank { null })
            sessionStore.saveUserCache(overview.me.profile)
            // Mark unread nudges seen in background dedup store when user views them on overview
            if (overview.unreadNudges.isNotEmpty()) {
                sessionStore.markNudgesSeen(overview.unreadNudges.map { it.id })
            }
            _uiState.update {
                it.copy(
                    isLoadingDashboard = false,
                    dashboardError = null,
                    overview = overview,
                    plans = plans,
                    selectedPlanFilter = if (overview.couple == null && it.selectedPlanFilter in listOf(PlanFilter.SHARED, PlanFilter.PARTNER)) PlanFilter.ALL else it.selectedPlanFilter,
                    activeInvite = if (overview.couple != null) null else it.activeInvite
                )
            }
        } catch (e: ApiException) {
            if (!e.isUnauthorized) {
                _uiState.update {
                    it.copy(isLoadingDashboard = false, dashboardError = e.message)
                }
            }
        } catch (e: Exception) {
            _uiState.update {
                it.copy(isLoadingDashboard = false, dashboardError = "同步进度失败，请稍后重试")
            }
        }
    }

    suspend fun refreshFocusStateAndHistory() {
        if (!sessionStore.isLoggedIn()) return
        try {
            val state = api.getFocusState()
            val history = runCatching { api.getFocusHistory(7) }.getOrNull()
            val nowMs = SystemClock.elapsedRealtime()
            _uiState.update { current ->
                val base = current.copy(
                    focusState = state,
                    focusHistory = history ?: current.focusHistory,
                    focusError = null
                )
                AppStateReducer.withAnchoredSession(base, state.active, nowMs)
            }
            syncServiceWithSession(state.active)
        } catch (e: ApiException) {
            if (!e.isUnauthorized) {
                _uiState.update { it.copy(focusError = e.message) }
            }
        } catch (_: Exception) {
            _uiState.update { it.copy(focusError = "自习室状态同步失败") }
        }
    }

    suspend fun pollFocusStateLight() {
        if (!sessionStore.isLoggedIn()) return
        try {
            val state = api.getFocusState()
            val nowMs = SystemClock.elapsedRealtime()
            _uiState.update { current ->
                val activeChanged = current.focusState?.active?.id != state.active?.id ||
                    current.focusState?.active?.status != state.active?.status ||
                    (state.active != null && kotlin.math.abs(current.liveElapsedSeconds - state.active.elapsedSeconds) > 4)
                val updated = current.copy(focusState = state, focusError = null)
                if (activeChanged) {
                    AppStateReducer.withAnchoredSession(updated, state.active, nowMs)
                } else {
                    updated
                }
            }
            syncServiceWithSession(state.active)
        } catch (e: ApiException) {
            if (!e.isUnauthorized) {
                _uiState.update { it.copy(focusError = e.message) }
            }
        } catch (_: Exception) {
            // Keep UI responsive during transient network hiccups while polling
        }
    }

    suspend fun refreshNudgesAndRewards() {
        if (!sessionStore.isLoggedIn()) return
        try {
            val nudges = api.getNudges()
            val rewards = api.getRewards()
            sessionStore.markNudgesSeen(nudges.items.map { it.id })
            _uiState.update {
                it.copy(
                    nudges = nudges,
                    rewards = rewards,
                    interactError = null
                )
            }
        } catch (e: ApiException) {
            if (!e.isUnauthorized) {
                _uiState.update { it.copy(interactError = e.message) }
            }
        } catch (_: Exception) {
            _uiState.update { it.copy(interactError = "互动消息同步失败") }
        }
    }

    suspend fun generateInviteCode(): Result<InviteResponse> {
        _uiState.update { it.copy(isPairingBusy = true) }
        return try {
            val invite = api.createInvite()
            _uiState.update {
                it.copy(
                    isPairingBusy = false,
                    activeInvite = invite,
                    snackbarMessage = "邀请码已生成，快发给 Ta 吧 ✨"
                )
            }
            Result.success(invite)
        } catch (e: Exception) {
            _uiState.update {
                it.copy(isPairingBusy = false, snackbarMessage = e.message ?: "生成邀请码失败")
            }
            Result.failure(e)
        }
    }

    suspend fun bindPartnerCode(code: String): Result<Unit> {
        _uiState.update { it.copy(isPairingBusy = true) }
        return try {
            api.bindCouple(code)
            _uiState.update {
                it.copy(
                    isPairingBusy = false,
                    activeInvite = null,
                    snackbarMessage = "牵手成功！开始你们的双影共学之旅 🌱"
                )
            }
            refreshAll()
            Result.success(Unit)
        } catch (e: Exception) {
            _uiState.update {
                it.copy(isPairingBusy = false, snackbarMessage = e.message ?: "绑定失败")
            }
            Result.failure(e)
        }
    }

    suspend fun unbindPartner(): Result<Unit> {
        return try {
            api.unbindCouple()
            _uiState.update {
                it.copy(
                    activeInvite = null,
                    snackbarMessage = "已解除双人绑定，你的个人学习记录已完整保留"
                )
            }
            refreshAll()
            Result.success(Unit)
        } catch (e: Exception) {
            _uiState.update { it.copy(snackbarMessage = e.message ?: "解绑失败") }
            Result.failure(e)
        }
    }

    suspend fun createPlan(
        title: String,
        category: String,
        scope: String,
        targetMinutes: Int,
        requestKey: String,
        note: String
    ): Result<Unit> {
        if (_uiState.value.isSavingPlan) return Result.failure(IllegalStateException("计划保存中"))
        _uiState.update { it.copy(isSavingPlan = true) }
        val dueDate = _uiState.value.plans?.date?.ifBlank { null }
            ?: _uiState.value.overview?.date?.ifBlank { null }
            ?: java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).toString()
        return try {
            api.createPlan(title, category, scope, targetMinutes, dueDate, requestKey, note)
            _uiState.update { it.copy(snackbarMessage = "已添加计划「$title」") }
            refreshOverviewAndPlans(showSpinner = false)
            Result.success(Unit)
        } catch (e: Exception) {
            _uiState.update { it.copy(snackbarMessage = e.message ?: "创建计划失败") }
            Result.failure(e)
        } finally {
            _uiState.update { it.copy(isSavingPlan = false) }
        }
    }

    suspend fun updatePlan(
        planId: String,
        title: String,
        category: String,
        targetMinutes: Int,
        note: String
    ): Result<Unit> {
        if (_uiState.value.isSavingPlan) return Result.failure(IllegalStateException("计划保存中"))
        _uiState.update { it.copy(isSavingPlan = true) }
        return try {
            api.updatePlan(planId, title, category, targetMinutes, note)
            _uiState.update { it.copy(snackbarMessage = "已更新计划「$title」") }
            refreshOverviewAndPlans(showSpinner = false)
            Result.success(Unit)
        } catch (e: Exception) {
            _uiState.update { it.copy(snackbarMessage = e.message ?: "更新计划失败") }
            Result.failure(e)
        } finally {
            _uiState.update { it.copy(isSavingPlan = false) }
        }
    }

    suspend fun togglePlan(task: PlanTask) {
        try {
            val (_, _) = api.togglePlan(task.id, !task.myCompleted)
            val msg = if (!task.myCompleted) {
                if (_uiState.value.overview?.couple != null) "打卡完成！星光 +10 ✨" else "打卡完成！"
            } else {
                "已取消今日打卡"
            }
            _uiState.update { it.copy(snackbarMessage = msg) }
            refreshOverviewAndPlans(showSpinner = false)
            refreshNudgesAndRewards()
        } catch (e: Exception) {
            _uiState.update { it.copy(snackbarMessage = e.message ?: "操作失败") }
        }
    }

    suspend fun deletePlan(task: PlanTask) {
        try {
            api.deletePlan(task.id)
            _uiState.update { it.copy(snackbarMessage = "已删除「${task.title}」") }
            refreshOverviewAndPlans(showSpinner = false)
        } catch (e: Exception) {
            _uiState.update { it.copy(snackbarMessage = e.message ?: "删除失败") }
        }
    }

    suspend fun startFocusSession(
        subject: String,
        mode: String,
        plannedMinutes: Int,
        planId: String?
    ): Result<FocusSession> {
        _uiState.update { it.copy(isFocusBusy = true, focusError = null) }
        return try {
            val session = api.startFocus(subject, mode, plannedMinutes, planId)
            val nowMs = SystemClock.elapsedRealtime()
            autoFinishingSessionId = null
            _uiState.update { current ->
                val existingState = current.focusState ?: FocusStateResponse(null, null, emptyList(), 0, 0)
                val updated = current.copy(
                    isFocusBusy = false,
                    focusError = null,
                    pendingOfflineFinishSessionId = null,
                    lastFinishResult = null,
                    focusState = existingState.copy(active = session)
                )
                AppStateReducer.withAnchoredSession(updated, session, nowMs)
            }
            syncServiceWithSession(session)
            refreshOverviewAndPlans(showSpinner = false)
            Result.success(session)
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    isFocusBusy = false,
                    focusError = e.message ?: "开启专注失败",
                    snackbarMessage = e.message ?: "开启专注失败"
                )
            }
            Result.failure(e)
        }
    }

    suspend fun pauseOrResumeFocus() {
        val active = _uiState.value.focusState?.active ?: return
        val action = if (active.isRunning) "pause" else "resume"
        _uiState.update { it.copy(isFocusBusy = true) }
        try {
            val (updatedSession, partnerActive) = api.heartbeatFocus(active.id, action)
            val nowMs = SystemClock.elapsedRealtime()
            _uiState.update { current ->
                val curState = current.focusState ?: FocusStateResponse(null, null, emptyList(), 0, 0)
                val next = current.copy(
                    isFocusBusy = false,
                    focusError = null,
                    focusState = curState.copy(
                        active = updatedSession,
                        partnerActive = partnerActive
                    )
                )
                AppStateReducer.withAnchoredSession(next, updatedSession, nowMs)
            }
            syncServiceWithSession(updatedSession)
        } catch (e: Exception) {
            _uiState.update {
                it.copy(isFocusBusy = false, snackbarMessage = e.message ?: "切换计时状态失败")
            }
        }
    }

    suspend fun sendHeartbeatTick(sessionId: String) {
        if (!sessionStore.isLoggedIn()) return
        try {
            val (updatedSession, partnerActive) = api.heartbeatFocus(sessionId, "tick")
            _uiState.update { current ->
                val curState = current.focusState ?: return@update current
                if (curState.active?.id != sessionId) return@update current
                current.copy(
                    focusState = curState.copy(
                        active = updatedSession,
                        partnerActive = partnerActive
                    )
                )
            }
            syncServiceWithSession(updatedSession)
        } catch (_: Exception) {
            // Best-effort heartbeat; UI stays anchored locally
        }
    }

    suspend fun finishFocusSession(note: String = ""): Result<FinishFocusResult> {
        val targetId = _uiState.value.focusState?.active?.id
            ?: _uiState.value.pendingOfflineFinishSessionId
            ?: return Result.failure(IllegalStateException("当前没有进行中的专注"))
        _uiState.update { it.copy(isFocusBusy = true, focusError = null) }
        return try {
            val result = api.finishFocus(targetId, note)
            stopServiceSync()
            autoFinishingSessionId = null
            _uiState.update {
                it.copy(
                    isFocusBusy = false,
                    focusError = null,
                    pendingOfflineFinishSessionId = null,
                    lastFinishResult = result
                )
            }
            refreshAll()
            Result.success(result)
        } catch (e: Exception) {
            _uiState.update {
                AppStateReducer.onFinishFailure(it, targetId, e.message ?: "网络异常")
            }
            Result.failure(e)
        }
    }

    suspend fun abandonFocusSession() {
        val active = _uiState.value.focusState?.active ?: return
        _uiState.update { it.copy(isFocusBusy = true) }
        try {
            api.abandonFocus(active.id)
            stopServiceSync()
            autoFinishingSessionId = null
            _uiState.update {
                it.copy(
                    isFocusBusy = false,
                    pendingOfflineFinishSessionId = null,
                    snackbarMessage = "已结束本轮专注，休息一下再出发"
                )
            }
            refreshAll()
        } catch (e: Exception) {
            _uiState.update {
                it.copy(isFocusBusy = false, snackbarMessage = e.message ?: "放弃专注失败")
            }
        }
    }

    suspend fun sendNudge(kind: String, message: String, presetKey: String? = null): Result<Unit> {
        _uiState.update { it.copy(isInteractBusy = true) }
        return try {
            api.sendNudge(kind, message, presetKey)
            val cooldownUntil = SystemClock.elapsedRealtime() + 15_000L
            _uiState.update {
                it.copy(
                    isInteractBusy = false,
                    nudgeCooldownUntilRealtimeMs = cooldownUntil,
                    nudgeCooldownSecondsLeft = 15,
                    snackbarMessage = "已轻轻提醒 Ta ✨"
                )
            }
            refreshNudgesAndRewards()
            Result.success(Unit)
        } catch (e: ApiException) {
            val retrySec = (e.retryAfterSeconds ?: if (e.statusCode == 429) 15 else 0)
            val cooldownUntil = if (retrySec > 0) SystemClock.elapsedRealtime() + retrySec * 1000L else _uiState.value.nudgeCooldownUntilRealtimeMs
            _uiState.update {
                it.copy(
                    isInteractBusy = false,
                    nudgeCooldownUntilRealtimeMs = cooldownUntil,
                    nudgeCooldownSecondsLeft = maxOf(it.nudgeCooldownSecondsLeft, retrySec),
                    snackbarMessage = e.message
                )
            }
            Result.failure(e)
        } catch (e: Exception) {
            _uiState.update {
                it.copy(isInteractBusy = false, snackbarMessage = e.message ?: "发送提醒失败")
            }
            Result.failure(e)
        }
    }

    suspend fun ackNudge(nudgeId: String, reply: String?) {
        try {
            api.ackNudge(nudgeId, reply)
            _uiState.update {
                it.copy(snackbarMessage = if (reply.isNullOrBlank()) "已回应 Ta 💪" else "已回复「$reply」")
            }
            refreshOverviewAndPlans(showSpinner = false)
            refreshNudgesAndRewards()
        } catch (e: Exception) {
            _uiState.update { it.copy(snackbarMessage = e.message ?: "回应失败") }
        }
    }

    suspend fun createReward(title: String, description: String, costPoints: Int): Result<Unit> {
        _uiState.update { it.copy(isInteractBusy = true) }
        return try {
            api.createReward(title, description, costPoints)
            _uiState.update {
                it.copy(isInteractBusy = false, snackbarMessage = "新约定奖励券已上架 🎟️")
            }
            refreshNudgesAndRewards()
            Result.success(Unit)
        } catch (e: Exception) {
            _uiState.update {
                it.copy(isInteractBusy = false, snackbarMessage = e.message ?: "创建奖励券失败")
            }
            Result.failure(e)
        }
    }

    suspend fun updateReward(
        rewardId: String,
        title: String,
        description: String,
        costPoints: Int
    ): Result<Unit> {
        _uiState.update { it.copy(isInteractBusy = true) }
        return try {
            api.updateReward(rewardId, title, description, costPoints)
            _uiState.update {
                it.copy(isInteractBusy = false, snackbarMessage = "已更新约定「$title」")
            }
            refreshNudgesAndRewards()
            Result.success(Unit)
        } catch (e: ApiException) {
            val message = if (isUnsupportedRewardMutation(e)) {
                "当前服务端暂不支持修改约定券，请升级服务端至 v1.3.0"
            } else {
                e.message
            }
            _uiState.update { it.copy(isInteractBusy = false, snackbarMessage = message) }
            Result.failure(e)
        } catch (e: Exception) {
            _uiState.update {
                it.copy(isInteractBusy = false, snackbarMessage = e.message ?: "修改约定失败")
            }
            Result.failure(e)
        }
    }

    suspend fun deleteReward(reward: RewardCoupon): Result<Unit> {
        _uiState.update { it.copy(isInteractBusy = true) }
        return try {
            api.deleteReward(reward.id)
            _uiState.update {
                it.copy(isInteractBusy = false, snackbarMessage = "已删除约定「${reward.title}」")
            }
            refreshNudgesAndRewards()
            refreshOverviewAndPlans(showSpinner = false)
            Result.success(Unit)
        } catch (e: ApiException) {
            val message = if (isUnsupportedRewardMutation(e)) {
                "当前服务端暂不支持删除约定券，请升级服务端至 v1.3.0"
            } else {
                e.message
            }
            _uiState.update { it.copy(isInteractBusy = false, snackbarMessage = message) }
            Result.failure(e)
        } catch (e: Exception) {
            _uiState.update {
                it.copy(isInteractBusy = false, snackbarMessage = e.message ?: "删除约定失败")
            }
            Result.failure(e)
        }
    }

    private fun isUnsupportedRewardMutation(e: ApiException): Boolean {
        return e.statusCode == 405 || (e.statusCode == 404 && e.message.contains("接口不存在"))
    }

    suspend fun redeemReward(reward: RewardCoupon) {
        _uiState.update { it.copy(isInteractBusy = true) }
        try {
            api.redeemReward(reward.id)
            _uiState.update {
                it.copy(isInteractBusy = false, snackbarMessage = "已收下约定「${reward.title}」，快和 Ta 一起兑现吧 🎉")
            }
            refreshNudgesAndRewards()
            refreshOverviewAndPlans(showSpinner = false)
        } catch (e: Exception) {
            _uiState.update {
                it.copy(isInteractBusy = false, snackbarMessage = e.message ?: "兑换失败")
            }
        }
    }

    suspend fun fulfillReward(reward: RewardCoupon) {
        _uiState.update { it.copy(isInteractBusy = true) }
        try {
            api.fulfillReward(reward.id)
            _uiState.update {
                it.copy(isInteractBusy = false, snackbarMessage = "约定已兑现，太棒了 💛")
            }
            refreshNudgesAndRewards()
            refreshOverviewAndPlans(showSpinner = false)
        } catch (e: Exception) {
            _uiState.update {
                it.copy(isInteractBusy = false, snackbarMessage = e.message ?: "更新状态失败")
            }
        }
    }

    suspend fun updateProfile(
        displayName: String,
        avatarEmoji: String,
        studyGoal: String,
        dailyTargetMinutes: Int
    ): Result<Unit> {
        return try {
            val updated = api.updateMe(displayName, avatarEmoji, studyGoal, dailyTargetMinutes)
            sessionStore.saveUserCache(updated)
            _uiState.update { it.copy(snackbarMessage = "个人资料已更新") }
            refreshOverviewAndPlans(showSpinner = false)
            Result.success(Unit)
        } catch (e: Exception) {
            _uiState.update { it.copy(snackbarMessage = e.message ?: "保存资料失败") }
            Result.failure(e)
        }
    }

    private fun syncServiceWithSession(session: FocusSession?) {
        if (session != null && session.isActive) {
            val state = _uiState.value
            val partnerProfile = state.overview?.partner?.profile
            val partnerActive = state.focusState?.partnerActive ?: state.overview?.partner?.activeFocus
            val partnerSubject = partnerActive?.takeIf { it.isActive }?.subject
            val partnerName = partnerProfile?.displayName
            val partnerAvatar = partnerProfile?.avatarEmoji
            val partnerSignature = "${partnerName.orEmpty()}|${partnerAvatar.orEmpty()}|${partnerSubject.orEmpty()}"

            val nowMs = SystemClock.elapsedRealtime()
            val expectedElapsed = if (lastSyncedServiceId == session.id && lastSyncedServiceStatus == "running" && lastSyncedServiceRealtimeMs > 0L) {
                lastSyncedServiceElapsed + ((nowMs - lastSyncedServiceRealtimeMs) / 1000L).toInt()
            } else {
                lastSyncedServiceElapsed
            }
            val needsSync = lastSyncedServiceId != session.id ||
                lastSyncedServiceStatus != session.status ||
                lastSyncedPartnerSignature != partnerSignature ||
                kotlin.math.abs(session.elapsedSeconds - expectedElapsed) > 4
            if (needsSync) {
                lastSyncedServiceId = session.id
                lastSyncedServiceStatus = session.status
                lastSyncedServiceElapsed = session.elapsedSeconds
                lastSyncedServiceRealtimeMs = nowMs
                lastSyncedPartnerSignature = partnerSignature
                FocusTimerService.syncSession(
                    context = appContext,
                    session = session,
                    partnerName = partnerName,
                    partnerAvatar = partnerAvatar,
                    partnerSubject = partnerSubject
                )
            }
        } else if (lastSyncedServiceId != null) {
            stopServiceSync()
        }
    }

    private fun stopServiceSync() {
        lastSyncedServiceId = null
        lastSyncedServiceStatus = null
        lastSyncedServiceElapsed = -1
        lastSyncedServiceRealtimeMs = 0L
        lastSyncedPartnerSignature = null
        FocusTimerService.stop(appContext)
    }

    fun onServiceTogglePause() {
        scope.launch {
            pauseOrResumeFocus()
        }
    }

    fun onServiceFinishNow() {
        scope.launch {
            finishFocusSession(note = "")
        }
    }

    fun onServicePomodoroComplete(sessionId: String) {
        val current = _uiState.value
        if (autoFinishingSessionId == sessionId || current.pendingOfflineFinishSessionId == sessionId || current.isFocusBusy) {
            return
        }
        autoFinishingSessionId = sessionId
        scope.launch {
            finishFocusSession(note = "")
        }
    }

    fun onServiceHeartbeat(sessionId: String) {
        scope.launch {
            sendHeartbeatTick(sessionId)
        }
    }
}
