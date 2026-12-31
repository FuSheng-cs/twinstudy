package top.tiantaishiju.twinstudy.ui.screens

import android.Manifest
import android.animation.ValueAnimator
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.tiantaishiju.twinstudy.data.AppUiState
import top.tiantaishiju.twinstudy.data.CoupleOverview
import top.tiantaishiju.twinstudy.data.CoupleSummary
import top.tiantaishiju.twinstudy.data.EnergyTreeProgression
import top.tiantaishiju.twinstudy.data.FinishFocusResult
import top.tiantaishiju.twinstudy.data.FocusHistoryDay
import top.tiantaishiju.twinstudy.data.FocusHistoryResponse
import top.tiantaishiju.twinstudy.data.FocusSession
import top.tiantaishiju.twinstudy.data.FocusStateResponse
import top.tiantaishiju.twinstudy.data.LinkedPlanSummary
import top.tiantaishiju.twinstudy.data.PartnerSlotSummary
import top.tiantaishiju.twinstudy.data.PlanTask
import top.tiantaishiju.twinstudy.data.PlansResponse
import top.tiantaishiju.twinstudy.data.PomodoroBreakState
import top.tiantaishiju.twinstudy.data.StudyRepository
import top.tiantaishiju.twinstudy.data.TimerMath
import top.tiantaishiju.twinstudy.data.TwinConstants
import top.tiantaishiju.twinstudy.data.TwinFeedbackEngine
import top.tiantaishiju.twinstudy.data.TwinHapticEvent
import top.tiantaishiju.twinstudy.data.UserProfile
import top.tiantaishiju.twinstudy.service.FocusTimerService
import top.tiantaishiju.twinstudy.ui.components.FocusRingCanvas
import top.tiantaishiju.twinstudy.ui.components.PulsingDot
import top.tiantaishiju.twinstudy.ui.components.SevenDayComparisonChart
import top.tiantaishiju.twinstudy.ui.components.TwinAvatar
import top.tiantaishiju.twinstudy.ui.components.TwinBanner
import top.tiantaishiju.twinstudy.ui.components.TwinCard
import top.tiantaishiju.twinstudy.ui.components.TwinEmptyState
import top.tiantaishiju.twinstudy.ui.components.TwinErrorBanner
import top.tiantaishiju.twinstudy.ui.components.TwinPrimaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinSecondaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinTone
import top.tiantaishiju.twinstudy.ui.components.TwinTopBar
import top.tiantaishiju.twinstudy.ui.components.formatEpochClock
import top.tiantaishiju.twinstudy.ui.haptics.NoOpTwinHapticPerformer
import top.tiantaishiju.twinstudy.ui.haptics.TwinHapticPerformer
import top.tiantaishiju.twinstudy.ui.haptics.rememberTwinHaptics
import top.tiantaishiju.twinstudy.ui.theme.TwinColors
import top.tiantaishiju.twinstudy.ui.theme.TwinMotion
import top.tiantaishiju.twinstudy.ui.theme.TwinStudyTheme

@Composable
fun FocusRoomScreen(
    uiState: AppUiState,
    repository: StudyRepository,
    initialPlanId: String? = null,
    onConsumeInitialPlan: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = rememberTwinHaptics()

    // Consume one-shot tree haptic cues if any arrive while on FocusRoomScreen
    LaunchedEffect(uiState.pendingTreeHaptic) {
        val event = uiState.pendingTreeHaptic ?: return@LaunchedEffect
        haptics.perform(event)
        repository.consumePendingTreeHaptic()
    }

    // Consume one-shot focus settlement haptic cue once per settled session
    LaunchedEffect(uiState.lastFinishResult) {
        val result = uiState.lastFinishResult ?: return@LaunchedEffect
        if (result.session.id != uiState.lastSettledFeedbackSessionId) {
            val cue = TwinFeedbackEngine.evaluateFocusSettleCue(
                lastProcessedSessionId = uiState.lastSettledFeedbackSessionId,
                result = result,
                lastCelebratedTreeLevel = uiState.lastCelebratedTreeLevel,
                timerVibrationEnabled = uiState.timerVibrationEnabled
            )
            if (cue != null) {
                haptics.perform(cue)
            }
            repository.onFocusSettledCueConsumed(
                sessionId = result.session.id,
                leveledUpTo = if (result.leveledUp) result.treeLevel else null
            )
        }
    }

    // Rehydrate and poll focus state every 3s while screen is visible in STARTED state
    LaunchedEffect(uiState.isAuthenticated, lifecycleOwner) {
        if (!uiState.isAuthenticated) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            repository.refreshFocusStateAndHistory()
            while (true) {
                delay(3000L)
                repository.pollFocusStateLight()
            }
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Permission grant or deny never blocks starting the focus timer
    }

    FocusRoomContent(
        uiState = uiState,
        initialPlanId = initialPlanId,
        onConsumeInitialPlan = onConsumeInitialPlan,
        haptics = haptics,
        onRefresh = {
            scope.launch {
                repository.refreshFocusStateAndHistory()
                repository.refreshOverviewAndPlans(showSpinner = false)
            }
        },
        onStartFocus = { subject, mode, plannedMinutes, planId ->
            if (uiState.notificationsEnabled &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !FocusTimerService.canPostNotifications(context)
            ) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            scope.launch {
                repository.startFocusSession(
                    subject = subject,
                    mode = mode,
                    plannedMinutes = plannedMinutes,
                    planId = planId
                )
            }
        },
        onPauseOrResume = { scope.launch { repository.pauseOrResumeFocus() } },
        onFinishFocus = { note -> scope.launch { repository.finishFocusSession(note) } },
        onAbandonFocus = { scope.launch { repository.abandonFocusSession() } },
        onRetryPendingFinish = { note -> scope.launch { repository.finishFocusSession(note) } },
        onSkipBreak = { repository.skipActiveBreak() },
        onDismissFinishSummary = { repository.dismissFinishSummary() },
        onConsumePomodoroPreset = { version -> repository.consumePendingPomodoroPreset(version) },
        onCheckInLinkedPlan = { planId -> scope.launch { repository.togglePlanById(planId, targetCompleted = true) } },
        onShowSnackbar = { msg -> repository.showSnackbar(msg) }
    )
}

private enum class FocusCardMode {
    READY,
    ACTIVE_FOCUS,
    ACTIVE_BREAK
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FocusRoomContent(
    uiState: AppUiState,
    initialPlanId: String? = null,
    onConsumeInitialPlan: () -> Unit = {},
    haptics: TwinHapticPerformer = NoOpTwinHapticPerformer,
    onRefresh: () -> Unit = {},
    onStartFocus: (subject: String, mode: String, plannedMinutes: Int, planId: String?) -> Unit = { _, _, _, _ -> },
    onPauseOrResume: () -> Unit = {},
    onFinishFocus: (note: String) -> Unit = {},
    onAbandonFocus: () -> Unit = {},
    onRetryPendingFinish: (note: String) -> Unit = {},
    onSkipBreak: () -> Unit = {},
    onDismissFinishSummary: () -> Unit = {},
    onConsumePomodoroPreset: (Int) -> Unit = {},
    onCheckInLinkedPlan: (String) -> Unit = {},
    onShowSnackbar: (String) -> Unit = {}
) {
    var selectedMode by rememberSaveable { mutableStateOf("pomodoro") }
    var plannedMinutes by rememberSaveable { mutableIntStateOf(25) }
    var subject by rememberSaveable { mutableStateOf("高数") }
    var selectedPlanId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAbandonDialog by remember { mutableStateOf(false) }
    var showEarlyFinishDialog by remember { mutableStateOf(false) }
    var showInlineSubjectPicker by remember { mutableStateOf(false) }
    var ringPulseTrigger by remember { mutableIntStateOf(0) }

    val focusState = uiState.focusState
    val active = focusState?.active
    val activeBreak = uiState.activeBreak
    val partnerActive = focusState?.partnerActive
    val liveElapsed = uiState.liveElapsedSeconds
    var focusNote by rememberSaveable(active?.id) { mutableStateOf("") }

    // One-shot consumption of post-pomodoro preset so tab revisits never clobber
    // a newly linked plan or user-selected mode.
    LaunchedEffect(uiState.pendingPomodoroPresetVersion) {
        val version = uiState.pendingPomodoroPresetVersion
        if (version > 0) {
            if (initialPlanId == null) {
                val lastSubj = uiState.lastCompletedPomodoroSubject?.trim().orEmpty()
                val lastMins = uiState.lastCompletedPomodoroMinutes
                if (lastSubj.isNotEmpty() && lastMins != null && lastMins in 1..240) {
                    subject = lastSubj.take(40)
                    plannedMinutes = lastMins
                    selectedMode = "pomodoro"
                }
            }
            onConsumePomodoroPreset(version)
        }
    }

    val isPaired = uiState.overview?.couple != null
    val couple = uiState.overview?.couple
    val fontScale = LocalConfiguration.current.fontScale
    val readyRingDiameter = if (fontScale >= 1.25f) 180.dp else 184.dp
    val ringDiameter = if (fontScale >= 1.25f) 208.dp else 220.dp

    val uncompletedPlans = remember(uiState.plans) {
        val list = mutableListOf<PlanTask>()
        uiState.plans?.sharedTasks?.filter { !it.myCompleted }?.let { list.addAll(it) }
        uiState.plans?.myTasks?.filter { !it.myCompleted }?.let { list.addAll(it) }
        list.distinctBy { it.id }
    }

    val planTitleById = remember(uiState.plans) {
        buildMap {
            uiState.plans?.sharedTasks?.forEach { put(it.id, it.title) }
            uiState.plans?.myTasks?.forEach { put(it.id, it.title) }
            uiState.plans?.partnerTasks?.forEach { put(it.id, it.title) }
        }
    }

    fun selectPlan(plan: PlanTask) {
        selectedPlanId = plan.id
        subject = plan.title.take(40)
        if (plan.isFreeTimer) {
            selectedMode = "free"
        } else {
            selectedMode = "pomodoro"
            plannedMinutes = plan.targetMinutes.coerceIn(1, 240)
        }
    }

    LaunchedEffect(initialPlanId, uiState.plans) {
        if (uiState.plans != null) {
            if (initialPlanId != null) {
                uncompletedPlans.firstOrNull { it.id == initialPlanId }?.let(::selectPlan)
                onConsumeInitialPlan()
            } else if (uncompletedPlans.none { it.id == selectedPlanId }) {
                selectedPlanId = null
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TwinColors.BgCanvas)
    ) {
        TwinTopBar(
            title = if (isPaired) "双人自习室" else "自习室",
            subtitle = if (focusState != null) {
                "今日我已专注 ${focusState.todayTotalMinutes} 分钟" +
                    if (isPaired && uiState.overview?.partner != null) " · Ta 已专注 ${focusState.partnerTodayMinutes} 分钟" else ""
            } else {
                if (isPaired) "选一门课，和 Ta 一起沉下心学习" else "选一门课，开启专注时光"
            },
            trailing = {
                IconButton(
                    onClick = {
                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                        onRefresh()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "刷新自习室",
                        tint = TwinColors.SagePrimary
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Perspective-aware partner presence strip
            item(key = "partner_strip") {
                PartnerPresenceStrip(
                    myAvatar = uiState.overview?.me?.profile?.avatarEmoji ?: "🦊",
                    partnerName = uiState.overview?.partner?.profile?.displayName ?: "Ta",
                    partnerAvatar = uiState.overview?.partner?.profile?.avatarEmoji ?: "🐰",
                    isPaired = isPaired,
                    partnerTodayMinutes = focusState?.partnerTodayMinutes
                        ?: uiState.overview?.partner?.todayFocusMinutes
                        ?: 0,
                    coStudyBonusUnlocked = couple?.coStudyBonusUnlocked == true,
                    partnerActive = partnerActive,
                    myActive = active,
                    currentSubject = subject,
                    currentMode = selectedMode,
                    currentPlannedMinutes = plannedMinutes,
                    onFollowPartner = { partnerSession ->
                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                        val trimmedPartner = partnerSession.subject.trim().take(40)
                        if (trimmedPartner.isNotEmpty()) {
                            subject = trimmedPartner
                        }
                        val targetMode = if (partnerSession.isPomodoro) "pomodoro" else "free"
                        selectedMode = targetMode
                        if (targetMode == "pomodoro" && partnerSession.plannedMinutes in 1..240) {
                            plannedMinutes = partnerSession.plannedMinutes
                        }
                        val linked = uncompletedPlans.firstOrNull { it.id == selectedPlanId }
                        if (linked != null) {
                            val sameTitle = linked.title.take(40) == trimmedPartner
                            val sameMode = (linked.isFreeTimer && targetMode == "free") ||
                                (!linked.isFreeTimer && targetMode == "pomodoro")
                            if (!sameTitle || !sameMode) {
                                selectedPlanId = null
                            }
                        }
                        showInlineSubjectPicker = false
                        val modeLabel = if (targetMode == "pomodoro") "番茄 ${plannedMinutes}m" else "自由计时"
                        onShowSnackbar("已同步「${subject.ifBlank { trimmedPartner }} · $modeLabel」，点击开始专注与 Ta 同频 ✨")
                    }
                )
            }

            if (!uiState.focusError.isNullOrBlank()) {
                item(key = "focus_error") {
                    TwinErrorBanner(
                        message = uiState.focusError,
                        onRetry = {
                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                            if (uiState.pendingOfflineFinishSessionId != null) {
                                onRetryPendingFinish(focusNote.trim())
                            } else {
                                onRefresh()
                            }
                        }
                    )
                }
            }

            // Main Timer Card
            item(key = "timer_card") {
                val cardMode = when {
                    active != null -> FocusCardMode.ACTIVE_FOCUS
                    activeBreak != null -> FocusCardMode.ACTIVE_BREAK
                    else -> FocusCardMode.READY
                }
                TwinCard(
                    modifier = Modifier.animateContentSize(TwinMotion.standard()),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    AnimatedContent(
                        targetState = cardMode,
                        transitionSpec = {
                            fadeIn(animationSpec = TwinMotion.standard(TwinMotion.MEDIUM)) togetherWith
                                fadeOut(animationSpec = TwinMotion.standard(TwinMotion.MEDIUM))
                        },
                        label = "focusTimerModeContent"
                    ) { modeState ->
                        when (modeState) {
                            FocusCardMode.ACTIVE_BREAK -> {
                                val br = activeBreak
                                if (br != null) {
                                    val elapsedBreak = (br.totalSeconds - uiState.breakRemainingSeconds).coerceIn(0, br.totalSeconds)
                                    val breakProgress = (elapsedBreak.toFloat() / br.totalSeconds.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (br.isLongBreak) TwinColors.SageContainer else TwinColors.AmberContainer
                                        ) {
                                            Text(
                                                text = if (br.isLongBreak) {
                                                    "🌿 深度长休 · 已完成 4/4 轮"
                                                } else {
                                                    "☕ 课间短休 · 第 ${br.completedRoundInCycle}/4 轮"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (br.isLongBreak) TwinColors.SagePrimary else TwinColors.AmberStarlight,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(16.dp))

                                        FocusRingCanvas(
                                            progress = breakProgress,
                                            isRunning = true,
                                            isPaused = false,
                                            clockText = TimerMath.formatClock(uiState.breakRemainingSeconds),
                                            subtitleText = if (br.isLongBreak) "深度长休 15 分钟" else "课间短休 5 分钟",
                                            diameter = ringDiameter,
                                            accentColorOverride = TwinColors.AmberStarlight,
                                            glowColorOverride = TwinColors.AmberContainer
                                        )

                                        Spacer(modifier = Modifier.height(12.dp))

                                        Text(
                                            text = if (br.isLongBreak) {
                                                "连续完成 4 轮番茄超棒！彻底放松 15 分钟，让收获慢慢沉淀"
                                            } else {
                                                "喝口水、远眺片刻，5 分钟后再继续「${br.lastSubject}」"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TwinColors.InkSecondary,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )

                                        Spacer(modifier = Modifier.height(18.dp))

                                        TwinSecondaryButton(
                                            text = "跳过休息",
                                            borderColor = TwinColors.AmberStarlight.copy(alpha = 0.45f),
                                            contentColor = TwinColors.AmberStarlight,
                                            onClick = {
                                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                                onSkipBreak()
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }

                            FocusCardMode.READY -> {
                                val linkedPlan = uncompletedPlans.firstOrNull { it.id == selectedPlanId }

                            Column(modifier = Modifier.fillMaxWidth()) {
                                // 1. Mode toggle pills
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(TwinColors.SurfaceMuted)
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    ModeTogglePill(
                                        label = "番茄专注",
                                        selected = selectedMode == "pomodoro",
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            if (selectedMode != "pomodoro") {
                                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                                selectedMode = "pomodoro"
                                            }
                                        }
                                    )
                                    ModeTogglePill(
                                        label = "自由计时",
                                        selected = selectedMode == "free",
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            if (selectedMode != "free") {
                                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                                selectedMode = "free"
                                            }
                                        }
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                // 2. Compact Linked Plan / Subject bar
                                if (linkedPlan != null) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = TwinColors.AmberContainer,
                                        border = BorderStroke(1.dp, TwinColors.AmberStarlight.copy(alpha = 0.28f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "📌 ${linkedPlan.title}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = TwinColors.AmberStarlight,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = TwinColors.SurfaceCard.copy(alpha = 0.85f)
                                            ) {
                                                Text(
                                                    text = if (linkedPlan.isFreeTimer) "自由计时" else "${linkedPlan.targetMinutes}m",
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontSize = 10.sp,
                                                        fontFeatureSettings = "tnum"
                                                    ),
                                                    color = TwinColors.AmberStarlight,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                                    selectedPlanId = null
                                                },
                                                modifier = Modifier.size(30.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "取消关联计划",
                                                    tint = TwinColors.AmberStarlight,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = TwinColors.SurfaceMuted,
                                        border = BorderStroke(1.dp, TwinColors.BorderSubtle),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                                showInlineSubjectPicker = !showInlineSubjectPicker
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "📖 ${subject.trim().ifBlank { "选择或输入科目" }}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = TwinColors.InkPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = if (showInlineSubjectPicker) "收起" else "切换",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TwinColors.SagePrimary,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                                Icon(
                                                    imageVector = if (showInlineSubjectPicker) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                                    contentDescription = "切换科目",
                                                    tint = TwinColors.SagePrimary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = showInlineSubjectPicker,
                                        enter = fadeIn() + expandVertically(),
                                        exit = fadeOut() + shrinkVertically()
                                    ) {
                                        Column(modifier = Modifier.padding(top = 8.dp)) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                TwinConstants.FOCUS_SUBJECT_PRESETS.forEach { preset ->
                                                    val picked = subject == preset
                                                    FilterChip(
                                                        selected = picked,
                                                        onClick = {
                                                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                                            subject = preset
                                                            selectedPlanId = null
                                                            showInlineSubjectPicker = false
                                                        },
                                                        label = { Text(preset, maxLines = 1, softWrap = false) },
                                                        colors = FilterChipDefaults.filterChipColors(
                                                            selectedContainerColor = TwinColors.SageContainer,
                                                            selectedLabelColor = TwinColors.SagePrimary
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                // 3. Focus Ring Canvas (compact above-the-fold sizing)
                                val previewClock = if (selectedMode == "pomodoro") {
                                    TimerMath.formatClock(plannedMinutes * 60)
                                } else {
                                    "00:00"
                                }
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FocusRingCanvas(
                                        progress = 0f,
                                        isRunning = false,
                                        isPaused = false,
                                        clockText = previewClock,
                                        subtitleText = if (selectedMode == "pomodoro") "番茄倒计时" else "自由正计时",
                                        diameter = readyRingDiameter,
                                        pulseTrigger = ringPulseTrigger
                                    )
                                }

                                if (selectedMode == "pomodoro") {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        (TwinConstants.POMODORO_PRESETS + plannedMinutes).distinct().sorted().forEach { mins ->
                                            val picked = plannedMinutes == mins
                                            FilterChip(
                                                selected = picked,
                                                onClick = {
                                                    haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                                    plannedMinutes = mins
                                                },
                                                label = { Text("${mins} 分钟", maxLines = 1, softWrap = false) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = TwinColors.SagePrimary,
                                                    selectedLabelColor = Color.White,
                                                    containerColor = TwinColors.SurfaceMuted
                                                )
                                            )
                                        }
                                    }
                                    if (uiState.pomodoroCycleCount > 0) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "今日已完成 ${uiState.pomodoroCycleCount}/4 轮 · 满 4 轮享 15 分钟长休",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                            color = TwinColors.AmberStarlight,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }

                                // 4. Primary CTA IMMEDIATELY below ring/duration chips (above the fold!)
                                Spacer(modifier = Modifier.height(10.dp))
                                TwinPrimaryButton(
                                    text = if (uiState.isFocusBusy) "正在进入自习室…" else "开始专注",
                                    loading = uiState.isFocusBusy,
                                    enabled = subject.trim().isNotEmpty(),
                                    onClick = {
                                        haptics.perform(TwinHapticEvent.FOCUS_START)
                                        ringPulseTrigger += 1
                                        showInlineSubjectPicker = false
                                        onStartFocus(
                                            subject.trim(),
                                            selectedMode,
                                            if (selectedMode == "pomodoro") plannedMinutes else 0,
                                            selectedPlanId
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // 5. Concise starlight rule caption
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = if (isPaired) {
                                        "✨ 1 分钟=1 个人星光 · 满 25/45/60m 享加成 · 同频入共同池"
                                    } else {
                                        "✨ 1 分钟=1 个人星光 · 满 25/45/60m 享 +5/+10/+15 奖励"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TwinColors.InkSecondary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(modifier = Modifier.height(12.dp))
                                HorizontalDivider(thickness = 1.dp, color = TwinColors.BorderSubtle.copy(alpha = 0.7f))

                                // 6. Subject presets / Custom Subject / Uncompleted Today's Plans
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(text = "专注科目", style = MaterialTheme.typography.labelMedium)
                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    TwinConstants.FOCUS_SUBJECT_PRESETS.forEach { preset ->
                                        val picked = subject == preset
                                        FilterChip(
                                            selected = picked,
                                            onClick = {
                                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                                subject = preset
                                                if (linkedPlan != null && linkedPlan.title.take(40) != preset) {
                                                    selectedPlanId = null
                                                }
                                            },
                                            label = { Text(preset, maxLines = 1, softWrap = false) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = TwinColors.SageContainer,
                                                selectedLabelColor = TwinColors.SagePrimary
                                            )
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = subject,
                                    onValueChange = { next ->
                                        if (next.length <= 40) {
                                            subject = next
                                            if (linkedPlan != null && next.trim() != linkedPlan.title.take(40)) {
                                                selectedPlanId = null
                                            }
                                        }
                                    },
                                    label = { Text("自定义科目或内容（<=40字）") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (uncompletedPlans.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(text = "关联今日未完成计划（选填）", style = MaterialTheme.typography.labelMedium)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        uncompletedPlans.forEach { task ->
                                            val picked = selectedPlanId == task.id
                                            val taskLabel = when {
                                                task.isFreeTimer && task.myFocusedMinutes > 0 ->
                                                    "${task.title} · 已学 ${task.myFocusedMinutes}m"
                                                task.isFreeTimer ->
                                                    "${task.title} · 自由计时"
                                                task.myFocusedMinutes > 0 ->
                                                    "${task.title} · ${task.myFocusedMinutes}/${task.targetMinutes}m"
                                                else ->
                                                    "${task.title} · ${task.targetMinutes}m"
                                            }
                                            FilterChip(
                                                selected = picked,
                                                onClick = {
                                                    haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                                    if (picked) {
                                                        selectedPlanId = null
                                                    } else {
                                                        selectPlan(task)
                                                        showInlineSubjectPicker = false
                                                    }
                                                },
                                                label = {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            text = taskLabel,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.widthIn(max = 200.dp)
                                                        )
                                                        if (task.isShared) {
                                                            Surface(
                                                                shape = RoundedCornerShape(6.dp),
                                                                color = TwinColors.SageContainer
                                                            ) {
                                                                Text(
                                                                    text = "共同约定",
                                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                                        fontSize = 10.sp,
                                                                        fontWeight = FontWeight.SemiBold
                                                                    ),
                                                                    color = TwinColors.SagePrimary,
                                                                    maxLines = 1,
                                                                    softWrap = false,
                                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = TwinColors.AmberContainer,
                                                    selectedLabelColor = TwinColors.AmberStarlight
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            }

                            FocusCardMode.ACTIVE_FOCUS -> {
                                val session = active ?: return@AnimatedContent
                                // Active focus view
                            val displaySeconds = TimerMath.computeDisplaySeconds(session, liveElapsed)
                            val progress = TimerMath.progressFraction(session, liveElapsed)
                            val statusBadge = if (session.isRunning) {
                                if (session.isPomodoro) "番茄专注中" else "自由计时中"
                            } else {
                                "已暂停 · 休息片刻"
                            }

                            Column(modifier = Modifier.fillMaxWidth()) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    itemVerticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (session.isRunning) TwinColors.SageContainer else TwinColors.AmberContainer
                                    ) {
                                        Text(
                                            text = "${session.subject} · $statusBadge",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (session.isRunning) TwinColors.SagePrimary else TwinColors.AmberStarlight,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "已累计 ${liveElapsed / 60} 分 ${liveElapsed % 60} 秒",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = TwinColors.InkSecondary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (!session.planId.isNullOrBlank()) {
                                        val linkedTitle = planTitleById[session.planId] ?: session.subject
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = TwinColors.AmberContainer,
                                            border = BorderStroke(1.dp, TwinColors.AmberStarlight.copy(alpha = 0.25f))
                                        ) {
                                            Text(
                                                text = "📌 $linkedTitle",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = TwinColors.AmberStarlight,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    if (couple != null) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = TwinColors.SageContainer.copy(alpha = 0.65f)
                                        ) {
                                            Text(
                                                text = "🌱 Lv.${couple.treeLevel} 小树蓄力中",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = TwinColors.SagePrimary,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    FocusRingCanvas(
                                        progress = progress,
                                        isRunning = session.isRunning,
                                        isPaused = session.isPaused,
                                        clockText = TimerMath.formatClock(displaySeconds),
                                        subtitleText = if (session.isPomodoro) {
                                            "目标 ${session.plannedMinutes} 分钟"
                                        } else {
                                            "自由专注模式"
                                        },
                                        diameter = ringDiameter,
                                        pulseTrigger = ringPulseTrigger
                                    )
                                }

                                val liveEstimate = TimerMath.estimateLiveStarlight(liveElapsed)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = if (liveElapsed < 60) {
                                        "满 1 分钟起计入时长与星光"
                                    } else {
                                        "已达最低结算时长 · 预计个人 +${liveEstimate.estimatedPersonalPoints}✨"
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (liveElapsed < 60) TwinColors.InkSecondary else TwinColors.SagePrimary,
                                    fontWeight = if (liveElapsed < 60) FontWeight.Normal else FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                val milestoneHint = when {
                                    liveElapsed < 60 -> "坚持满 25m 享 +5✨ 长专注奖励"
                                    liveEstimate.minutesToNextMilestone != null && liveEstimate.nextMilestoneBonus != null ->
                                        "再坚持 ${liveEstimate.minutesToNextMilestone}m 享 +${liveEstimate.nextMilestoneBonus}✨ 长专注奖励"
                                    else -> "🎉 已达成最高 +15✨ 长专注奖励"
                                }
                                Text(
                                    text = milestoneHint,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = TwinColors.AmberStarlight,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (uiState.pendingOfflineFinishSessionId != null) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    TwinBanner(
                                        title = "待重传结算",
                                        message = "本轮记录已保留在本地，点击右侧按钮立即重试结算。",
                                        tone = TwinTone.Error,
                                        icon = Icons.Rounded.WarningAmber,
                                        actionLabel = "重试结算",
                                        onAction = {
                                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                            onRetryPendingFinish(focusNote.trim())
                                        }
                                    )
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    TwinSecondaryButton(
                                        text = if (session.isRunning) "暂停" else "继续",
                                        enabled = !uiState.isFocusBusy,
                                        borderColor = TwinColors.SagePrimary.copy(alpha = 0.4f),
                                        contentColor = TwinColors.SagePrimary,
                                        onClick = {
                                            haptics.perform(TwinHapticEvent.FOCUS_PAUSE_RESUME)
                                            ringPulseTrigger += 1
                                            onPauseOrResume()
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    TwinPrimaryButton(
                                        text = "完成结算",
                                        enabled = !uiState.isFocusBusy,
                                        onClick = {
                                            if (liveElapsed < 60) {
                                                haptics.perform(TwinHapticEvent.WARNING_REJECT)
                                                showEarlyFinishDialog = true
                                            } else {
                                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                                onFinishFocus(focusNote.trim())
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                OutlinedTextField(
                                    value = focusNote,
                                    onValueChange = { if (it.length <= 120) focusNote = it },
                                    placeholder = {
                                        Text(
                                            text = "写一句本轮小结（选填，结算时保存）",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Text(
                                        text = "${focusNote.length}/120",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = TwinColors.InkTertiary
                                    )
                                }

                                Spacer(modifier = Modifier.height(4.dp))
                                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    TextButton(
                                        enabled = !uiState.isFocusBusy,
                                        onClick = {
                                            if (liveElapsed >= 60) {
                                                haptics.perform(TwinHapticEvent.WARNING_REJECT)
                                                showAbandonDialog = true
                                            } else {
                                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                                onAbandonFocus()
                                            }
                                        }
                                    ) {
                                        Text(
                                            text = "提前放弃本轮",
                                            color = TwinColors.InkSecondary,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                            }
                        }
                    }
                }
            }

            // 7-Day comparison chart
            val history = uiState.focusHistory
            if (history != null) {
                item(key = "chart") {
                    TwinCard {
                        SevenDayComparisonChart(
                            days = history.days,
                            myName = uiState.overview?.me?.profile?.displayName ?: "我",
                            partnerName = if (isPaired) uiState.overview?.partner?.profile?.displayName else null
                        )
                    }
                }
            }

            // Today's focus sessions
            item(key = "today_sessions_header") {
                Text(
                    text = "今日专注记录",
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 17.sp
                )
            }

            val todaySessions = focusState?.todaySessions.orEmpty()
            if (todaySessions.isEmpty()) {
                item(key = "today_sessions_empty") {
                    TwinEmptyState(
                        emoji = "⏳",
                        title = "今天还没有已结算的专注",
                        description = if (isPaired) {
                            "专注满 1 分钟即可收获个人星光，与 Ta 同时学习还能累积共同星光池。"
                        } else {
                            "专注满 1 分钟即可计入今日时长并收获个人星光。"
                        }
                    )
                }
            } else {
                items(todaySessions, key = { it.id }) { item ->
                    SessionHistoryRow(
                        session = item,
                        linkedPlanTitle = item.planId?.let { planTitleById[it] }
                    )
                }
            }
        }
    }

    if (showEarlyFinishDialog && active != null) {
        AlertDialog(
            onDismissRequest = { showEarlyFinishDialog = false },
            containerColor = TwinColors.BgCanvas,
            title = { Text("专注不足 1 分钟") },
            text = { Text("当前专注不足 1 分钟，现在结算将不计入时长与星光，确定结束吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                        showEarlyFinishDialog = false
                        onFinishFocus(focusNote.trim())
                    }
                ) {
                    Text("确定结束", color = TwinColors.ErrorRed)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                        showEarlyFinishDialog = false
                    }
                ) {
                    Text("继续专注", color = TwinColors.SagePrimary)
                }
            }
        )
    }

    if (showAbandonDialog) {
        AlertDialog(
            onDismissRequest = { showAbandonDialog = false },
            containerColor = TwinColors.BgCanvas,
            title = { Text("确认放弃本轮专注？") },
            text = { Text("当前已专注 ${liveElapsed / 60} 分钟，放弃后将不会获得星光点数，但仍会保留本次记录。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.perform(TwinHapticEvent.WARNING_REJECT)
                        showAbandonDialog = false
                        onAbandonFocus()
                    }
                ) {
                    Text("确认放弃", color = TwinColors.ErrorRed)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                        showAbandonDialog = false
                    }
                ) {
                    Text("继续坚持", color = TwinColors.SagePrimary)
                }
            }
        )
    }

    val finishResult = uiState.lastFinishResult
    if (finishResult != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val matchedPlanFromState = finishResult.session.planId?.let { pid ->
            (uiState.plans?.sharedTasks.orEmpty() + uiState.plans?.myTasks.orEmpty())
                .firstOrNull { it.id == pid }
        }
        val resolvedLinkedPlan: LinkedPlanSummary? = when {
            finishResult.linkedPlan != null -> {
                val liveCompleted = matchedPlanFromState?.myCompleted ?: finishResult.linkedPlan.myCompleted
                val liveFocused = maxOf(
                    finishResult.linkedPlan.myFocusedMinutes,
                    matchedPlanFromState?.myFocusedMinutes ?: 0
                )
                finishResult.linkedPlan.copy(
                    myCompleted = liveCompleted,
                    myFocusedMinutes = liveFocused
                )
            }
            matchedPlanFromState != null -> LinkedPlanSummary(
                id = matchedPlanFromState.id,
                title = matchedPlanFromState.title,
                scope = matchedPlanFromState.scope,
                timerMode = matchedPlanFromState.timerMode,
                targetMinutes = matchedPlanFromState.targetMinutes,
                myCompleted = matchedPlanFromState.myCompleted,
                myFocusedMinutes = maxOf(
                    matchedPlanFromState.myFocusedMinutes,
                    finishResult.session.elapsedSeconds / 60
                )
            )
            else -> null
        }
        ModalBottomSheet(
            onDismissRequest = onDismissFinishSummary,
            sheetState = sheetState,
            containerColor = TwinColors.BgCanvas,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            FocusCompletionSummarySheet(
                result = finishResult,
                linkedPlan = resolvedLinkedPlan,
                isPaired = isPaired,
                couple = couple,
                activeBreak = activeBreak,
                haptics = haptics,
                onCheckInLinkedPlan = onCheckInLinkedPlan,
                onDismiss = onDismissFinishSummary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartnerPresenceStrip(
    myAvatar: String,
    partnerName: String,
    partnerAvatar: String,
    isPaired: Boolean,
    partnerTodayMinutes: Int,
    coStudyBonusUnlocked: Boolean,
    partnerActive: FocusSession?,
    myActive: FocusSession?,
    currentSubject: String,
    currentMode: String,
    currentPlannedMinutes: Int,
    onFollowPartner: (FocusSession) -> Unit
) {
    val activePartner = partnerActive?.takeIf { isPaired && it.isActive }

    when {
        !isPaired -> {
            // Unpaired / Unbound: clean personal focus mode card with zero stale partner artifacts
            TwinCard(
                containerColor = TwinColors.SurfaceMuted,
                borderColor = TwinColors.BorderSubtle,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "🪑", fontSize = 18.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "个人自习模式 · 时长与个人星光均独立保存",
                        style = MaterialTheme.typography.bodySmall,
                        color = TwinColors.InkSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        activePartner != null && myActive?.isActive == true -> {
            // Co-studying: dual-tone Sage + Coral strip
            val mins = activePartner.elapsedSeconds / 60
            val statusHint = when {
                activePartner.isPaused -> "暂停中"
                mins == 0 -> "刚刚开始"
                else -> "已专注 $mins 分钟"
            }
            val bonusText = if (coStudyBonusUnlocked) {
                "重叠时长实时计入共同池 · 今日首学 +20✨ 已解锁"
            } else {
                "重叠满 1 分钟入共同池 · 解锁首学 +20✨"
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, TwinColors.CoralPartner.copy(alpha = 0.25f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    TwinColors.SageContainer.copy(alpha = 0.9f),
                                    TwinColors.CoralContainer.copy(alpha = 0.9f)
                                )
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TwinAvatar(
                            emoji = myAvatar,
                            size = 30.dp,
                            containerColor = TwinColors.SurfaceCard,
                            ringColor = TwinColors.SagePrimary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        TwinAvatar(
                            emoji = partnerAvatar,
                            size = 30.dp,
                            containerColor = TwinColors.SurfaceCard,
                            ringColor = TwinColors.CoralPartner
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        PulsingDot(color = TwinColors.CoralPartner, size = 8.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "同频共学中 · $partnerName 在学「${activePartner.subject}」· $statusHint",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = TwinColors.InkPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TwinColors.SurfaceCard.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, TwinColors.AmberStarlight.copy(alpha = 0.25f))
                    ) {
                        Text(
                            text = bonusText,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = TwinColors.AmberStarlight,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        activePartner != null -> {
            // Partner active, Self idle: Coral-tinted card + compact one-tap "跟 Ta 一起学" pill
            val mins = activePartner.elapsedSeconds / 60
            val modeLabel = if (activePartner.isPomodoro) "番茄 ${activePartner.plannedMinutes}m" else "自由计时"
            val statusSuffix = if (activePartner.isPaused) " · 暂停中" else " · 已专注 $mins 分钟"
            val alreadySynced = currentSubject.trim() == activePartner.subject.trim() &&
                ((activePartner.isPomodoro && currentMode == "pomodoro" && currentPlannedMinutes == activePartner.plannedMinutes) ||
                    (!activePartner.isPomodoro && currentMode == "free"))
            TwinCard(
                containerColor = TwinColors.CoralContainer,
                borderColor = TwinColors.CoralPartner.copy(alpha = 0.25f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TwinAvatar(
                        emoji = partnerAvatar,
                        size = 32.dp,
                        containerColor = TwinColors.SurfaceCard,
                        ringColor = TwinColors.CoralPartner
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    PulsingDot(color = TwinColors.CoralPartner, size = 7.dp)
                    Spacer(modifier = Modifier.width(7.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$partnerName 正在自习 · ${activePartner.subject}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TwinColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "$modeLabel$statusSuffix",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = TwinColors.InkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    if (alreadySynced) {
                        Text(
                            text = "✓ 已同步科目与模式",
                            style = MaterialTheme.typography.bodySmall,
                            color = TwinColors.SagePrimary,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (alreadySynced) TwinColors.SageContainer else TwinColors.SurfaceCard,
                        border = BorderStroke(1.dp, TwinColors.SagePrimary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { onFollowPartner(activePartner) }
                    ) {
                        Text(
                            text = "跟 Ta 一起学",
                            style = MaterialTheme.typography.labelMedium,
                            color = TwinColors.SagePrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        else -> {
            // Paired, Partner idle
            TwinCard(
                containerColor = TwinColors.SurfaceMuted,
                borderColor = TwinColors.BorderSubtle,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = partnerAvatar.ifBlank { "🌿" }, fontSize = 18.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Ta 今日已专注 $partnerTodayMinutes 分钟 · 暂未入座",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = TwinColors.InkSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeTogglePill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) TwinColors.SurfaceCard else Color.Transparent,
        animationSpec = TwinMotion.standard(TwinMotion.SHORT),
        label = "modePillContainer"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) TwinColors.InkPrimary else TwinColors.InkSecondary,
        animationSpec = TwinMotion.standard(TwinMotion.SHORT),
        label = "modePillText"
    )
    Surface(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = if (selected) BorderStroke(1.dp, TwinColors.BorderSubtle) else null
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun SessionHistoryRow(
    session: FocusSession,
    linkedPlanTitle: String? = null
) {
    val mins = session.elapsedSeconds / 60
    val completed = session.status == "completed"
    val statusLabel = when (session.status) {
        "running" -> "进行中"
        "paused" -> "已暂停"
        "completed" -> "已完成"
        "abandoned" -> "已放弃"
        else -> "待同步"
    }
    val iconVector = when (session.status) {
        "completed" -> Icons.Rounded.CheckCircle
        "running" -> Icons.Rounded.PlayArrow
        "paused" -> Icons.Rounded.Pause
        else -> Icons.Rounded.Stop
    }
    val badgeBg = when (session.status) {
        "completed", "running" -> TwinColors.SageContainer
        "paused" -> TwinColors.AmberContainer
        else -> TwinColors.SurfaceMuted
    }
    val badgeTint = when (session.status) {
        "completed", "running" -> TwinColors.SagePrimary
        "paused" -> TwinColors.AmberStarlight
        else -> TwinColors.InkSecondary
    }
    TwinCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = iconVector,
                        contentDescription = null,
                        tint = badgeTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session.subject,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val modeLabel = if (session.isPomodoro) "番茄 ${session.plannedMinutes}m" else "自由计时"
                    val timeLabel = formatEpochClock(session.startedAt)
                    Text(
                        text = "$timeLabel · $modeLabel · $statusLabel",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (mins > 0) "${mins} 分钟" else "${session.elapsedSeconds} 秒",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    softWrap = false
                )
                if (session.earnedPoints > 0 && completed) {
                    Text(
                        text = "个人 +${session.earnedPoints}✨",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = TwinColors.SagePrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (completed && session.sharedPointsEarned > 0) {
                    Text(
                        text = "共同 +${session.sharedPointsEarned}✨",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = TwinColors.AmberStarlight,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                } else if (completed && session.coStudyMinutes > 0) {
                    Text(
                        text = "共学 ${session.coStudyMinutes}m",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = TwinColors.CoralPartner,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        if (!linkedPlanTitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = TwinColors.AmberContainer,
                modifier = Modifier.padding(start = 44.dp)
            ) {
                Text(
                    text = "📌 $linkedPlanTitle",
                    style = MaterialTheme.typography.labelMedium,
                    color = TwinColors.AmberStarlight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        if (session.note.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = session.note,
                style = MaterialTheme.typography.bodySmall,
                color = TwinColors.InkSecondary,
                modifier = Modifier.padding(start = 44.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusCompletionSummarySheet(
    result: FinishFocusResult,
    linkedPlan: LinkedPlanSummary? = null,
    isPaired: Boolean,
    couple: CoupleSummary?,
    activeBreak: PomodoroBreakState? = null,
    haptics: TwinHapticPerformer = NoOpTwinHapticPerformer,
    onCheckInLinkedPlan: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val mins = result.session.elapsedSeconds / 60
    val durationCopy = if (mins > 0) {
        "「${result.session.subject}」共专注 $mins 分钟"
    } else {
        "「${result.session.subject}」本次专注 ${result.session.elapsedSeconds} 秒（满 1 分钟起计入时长与星光）"
    }

    val showLinkedPlanCard = remember(result.session.id, linkedPlan?.id) {
        linkedPlan != null && !linkedPlan.myCompleted
    }

    val personalEarned = result.earnedPoints
    val animatorsEnabled = !LocalInspectionMode.current && ValueAnimator.areAnimatorsEnabled()
    val rolledPoints = remember(result.session.id, personalEarned) {
        Animatable(if (animatorsEnabled && personalEarned > 0) 0f else personalEarned.toFloat())
    }
    val bannerScale = remember(result.session.id, result.leveledUp) {
        Animatable(if (animatorsEnabled && isPaired && result.leveledUp) 0.88f else 1f)
    }

    LaunchedEffect(result.session.id, personalEarned, animatorsEnabled) {
        if (animatorsEnabled && personalEarned > 0) {
            rolledPoints.snapTo(0f)
            rolledPoints.animateTo(
                targetValue = personalEarned.toFloat(),
                animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
            )
        } else {
            rolledPoints.snapTo(personalEarned.toFloat())
        }
    }

    LaunchedEffect(result.session.id, isPaired, result.leveledUp, animatorsEnabled) {
        if (animatorsEnabled && isPaired && result.leveledUp) {
            bannerScale.snapTo(0.88f)
            bannerScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        } else {
            bannerScale.snapTo(1f)
        }
    }

    val displayedPersonal = rolledPoints.value.toInt().coerceIn(0, personalEarned)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(if (result.sharedPointsEarned > 0) TwinColors.AmberContainer else TwinColors.SageContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(text = if (result.sharedPointsEarned > 0 || personalEarned > 0) "🌟" else "✅", fontSize = 30.sp)
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "专注结算完成！",
            style = MaterialTheme.typography.headlineMedium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = durationCopy,
            style = MaterialTheme.typography.bodyMedium,
            color = TwinColors.InkSecondary,
            textAlign = TextAlign.Center
        )
        if (result.session.note.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TwinColors.SurfaceMuted
            ) {
                Text(
                    text = result.session.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = TwinColors.InkSecondary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        if (isPaired) {
            if (result.leveledUp) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = TwinColors.AmberContainer,
                    border = BorderStroke(1.dp, TwinColors.AmberStarlight.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = bannerScale.value
                            scaleY = bannerScale.value
                        }
                ) {
                    Text(
                        text = "🎉 小树进阶突破！Lv.${result.previousTreeLevel} → Lv.${result.treeLevel} ${result.treeStageName}",
                        style = MaterialTheme.typography.labelLarge,
                        color = TwinColors.AmberStarlight,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            val growthPoints = result.totalStarlightEarned
                ?: couple?.totalStarlightEarned
                ?: result.starlightPoints
            val nextLevelPoints = if (result.nextLevelPoints > 0) {
                result.nextLevelPoints
            } else {
                EnergyTreeProgression.stageForLevel(result.treeLevel).nextPoints
            }
            val targetProgress = EnergyTreeProgression.levelProgressFraction(
                treeLevel = result.treeLevel,
                starlightPoints = growthPoints,
                nextLevelPoints = nextLevelPoints
            )
            val animatedProgress by animateFloatAsState(
                targetValue = targetProgress,
                animationSpec = if (animatorsEnabled) tween(durationMillis = 600, easing = FastOutSlowInEasing) else tween(0),
                label = "summaryTreeProgress"
            )

            TwinCard(containerColor = TwinColors.SurfaceMuted) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryStat(
                        value = "+${displayedPersonal}✨",
                        label = "我的个人星光",
                        valueColor = TwinColors.SagePrimary
                    )
                    if (result.focusBonus > 0) {
                        SummaryStat(
                            value = "+${result.focusBonus}✨",
                            label = "含长专注奖励",
                            valueColor = TwinColors.SagePrimary
                        )
                    }
                    if (result.sharedPointsEarned > 0) {
                        SummaryStat(
                            value = "+${result.sharedPointsEarned}✨",
                            label = "共同星光池",
                            valueColor = TwinColors.AmberStarlight
                        )
                    }
                    SummaryStat(
                        value = "Lv.${result.treeLevel}",
                        label = result.treeStageName,
                        valueColor = TwinColors.InkPrimary
                    )
                }

                if (result.sharedPointsEarned > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    val detail = buildString {
                        append("🤝 共同池 +${result.sharedPointsEarned}✨")
                        val parts = buildList {
                            if (result.coStudyPoints > 0) add("同频共学 ${result.coStudyPoints}✨")
                            if (result.coStudyBonus > 0) add("每日首学 +${result.coStudyBonus}✨")
                        }
                        if (parts.isNotEmpty()) {
                            append("（")
                            append(parts.joinToString(" · "))
                            append("）")
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TwinColors.AmberContainer,
                        border = BorderStroke(1.dp, TwinColors.AmberStarlight.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = TwinColors.AmberStarlight,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                } else if (result.coStudyMinutes > 0) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TwinColors.SageContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "🤝 本轮与 Ta 同频共学 ${result.coStudyMinutes} 分钟（共同星光已入账，不重复计算）",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = TwinColors.SagePrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "余额：我的 ${result.myStarlightPoints}✨ · 共同池 ${result.sharedStarlightPoints}✨",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = TwinColors.InkSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "🌱 Lv.${result.treeLevel} ${result.treeStageName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TwinColors.SagePrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$growthPoints / $nextLevelPoints",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = TwinColors.InkSecondary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = TwinColors.SagePrimary,
                    trackColor = TwinColors.SurfaceCard,
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )
            }
        } else {
            // Unpaired / unbound: personal focus duration & personal starlight summary
            TwinCard(containerColor = TwinColors.SurfaceMuted) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryStat(
                        value = "+${displayedPersonal}✨",
                        label = "个人星光",
                        valueColor = TwinColors.SagePrimary
                    )
                    if (result.focusBonus > 0) {
                        SummaryStat(
                            value = "+${result.focusBonus}✨",
                            label = "含长专注奖励",
                            valueColor = TwinColors.AmberStarlight
                        )
                    }
                    SummaryStat(
                        value = "${result.myStarlightPoints}✨",
                        label = "当前余额",
                        valueColor = TwinColors.InkPrimary
                    )
                }
            }
        }

        if (showLinkedPlanCard && linkedPlan != null) {
            Spacer(modifier = Modifier.height(12.dp))
            val planCheckedIn = linkedPlan.myCompleted
            TwinCard(
                containerColor = if (planCheckedIn) TwinColors.SageContainer.copy(alpha = 0.55f) else TwinColors.SurfaceCard,
                borderColor = if (planCheckedIn) TwinColors.SagePrimary.copy(alpha = 0.35f) else TwinColors.AmberStarlight.copy(alpha = 0.30f),
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "📌 ${linkedPlan.title}",
                        style = MaterialTheme.typography.titleSmall,
                        color = TwinColors.InkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (linkedPlan.isShared) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = TwinColors.CoralContainer
                        ) {
                            Text(
                                text = "共同约定",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = TwinColors.CoralPartner,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                val progressLabel = if (linkedPlan.isFreeTimer) {
                    "自由计时 · 已累计专注 ${linkedPlan.myFocusedMinutes} 分钟"
                } else {
                    "已累计专注 ${linkedPlan.myFocusedMinutes}/${linkedPlan.targetMinutes} 分钟"
                }
                Text(
                    text = progressLabel,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = TwinColors.InkSecondary
                )
                if (!linkedPlan.isFreeTimer && linkedPlan.targetMinutes > 0) {
                    Spacer(modifier = Modifier.height(6.dp))
                    val ratio = (linkedPlan.myFocusedMinutes.toFloat() / linkedPlan.targetMinutes.toFloat())
                        .coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = TwinColors.SagePrimary,
                        trackColor = TwinColors.SurfaceMuted,
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (planCheckedIn) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TwinColors.SageContainer,
                        border = BorderStroke(1.dp, TwinColors.SagePrimary.copy(alpha = 0.30f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "✓ 已完成今日打卡",
                            style = MaterialTheme.typography.labelLarge,
                            color = TwinColors.SagePrimary,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                } else {
                    TwinSecondaryButton(
                        text = "顺便完成计划打卡 (+5✨)",
                        borderColor = TwinColors.SagePrimary.copy(alpha = 0.45f),
                        contentColor = TwinColors.SagePrimary,
                        onClick = {
                            haptics.perform(TwinHapticEvent.TASK_CHECK)
                            onCheckInLinkedPlan(linkedPlan.id)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (result.isAutoCompleted && activeBreak != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TwinColors.AmberContainer,
                border = BorderStroke(1.dp, TwinColors.AmberStarlight.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (activeBreak.isLongBreak) {
                        "🌿 已连续完成 4 轮番茄，自动开启 15 分钟深度长休"
                    } else {
                        "☕ 已自动开启 5 分钟课间短休（第 ${activeBreak.completedRoundInCycle}/4 轮）"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = TwinColors.AmberStarlight,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        val ctaText = when {
            result.isAutoCompleted && activeBreak != null -> "收下星光 · 去休息"
            personalEarned > 0 || result.sharedPointsEarned > 0 -> "收下星光"
            else -> "完成"
        }
        TwinPrimaryButton(
            text = ctaText,
            onClick = {
                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                onDismiss()
            },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun SummaryStat(
    value: String,
    label: String,
    valueColor: Color = TwinColors.AmberStarlight
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = valueColor
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

private fun sampleFocusUiState(
    paired: Boolean = true,
    activeFreeMode: Boolean = false
): AppUiState {
    val me = PartnerSlotSummary(
        profile = UserProfile("u1", "alice", "小绿", "🦊", "上岸", 120, if (paired) "c1" else null),
        todayFocusMinutes = 45,
        todayTasksDone = 1,
        todayTasksTotal = 2,
        streakDays = 5,
        activeFocus = null,
        liveStatusText = "休息中"
    )
    val partner = if (paired) {
        PartnerSlotSummary(
            profile = UserProfile("u2", "bob", "小橘", "🐰", "坚持", 120, "c1"),
            todayFocusMinutes = 38,
            todayTasksDone = 1,
            todayTasksTotal = 2,
            streakDays = 4,
            activeFocus = null,
            liveStatusText = "专注英语阅读中"
        )
    } else null
    val couple = if (paired) {
        CoupleSummary(
            id = "c1",
            starlightPoints = 620,
            treeLevel = 3,
            treeStageName = "向阳枝桠",
            nextLevelPoints = 5000,
            pairedDays = 14,
            todayCombinedMinutes = 83,
            coStudyBonusUnlocked = true,
            totalStarlightEarned = 2420
        )
    } else null
    val myActiveSession = if (activeFreeMode) {
        FocusSession(
            id = "s_me",
            userId = "u1",
            coupleId = if (paired) "c1" else null,
            planId = "p1",
            subject = "高等数学真题精讲与复盘",
            mode = "free",
            plannedMinutes = 0,
            status = "running",
            startedAt = 1733370000.0,
            lastResumedAt = 1733370000.0,
            accumulatedSeconds = 3909,
            elapsedSeconds = 3909,
            endedAt = null,
            earnedPoints = 0,
            note = ""
        )
    } else null
    val partnerActiveSession = if (paired) {
        FocusSession(
            id = "s_partner",
            userId = "u2",
            coupleId = "c1",
            planId = null,
            subject = "英语真题精读",
            mode = "pomodoro",
            plannedMinutes = 45,
            status = "running",
            startedAt = 1733371200.0,
            lastResumedAt = 1733371200.0,
            accumulatedSeconds = 1080,
            elapsedSeconds = 1080,
            endedAt = null,
            earnedPoints = 0,
            note = ""
        )
    } else null

    val tasks = listOf(
        PlanTask("p1", if (paired) "c1" else null, "u1", if (paired) "shared" else "personal", "高数真题一套", "专业课", 45, "2026-12-05", "", false, false, 0.0),
        PlanTask("p2", null, "u1", "personal", "背诵核心单词", "英语", 25, "2026-12-05", "", false, false, 0.0)
    )
    val historyDays = listOf(
        FocusHistoryDay("2026-11-29", 25, if (paired) 30 else 0, 1),
        FocusHistoryDay("2026-11-30", 45, if (paired) 25 else 0, 2),
        FocusHistoryDay("2026-12-01", 60, if (paired) 50 else 0, 2),
        FocusHistoryDay("2026-12-02", 30, if (paired) 40 else 0, 1),
        FocusHistoryDay("2026-12-03", 50, if (paired) 45 else 0, 2),
        FocusHistoryDay("2026-12-04", 75, if (paired) 60 else 0, 3),
        FocusHistoryDay("2026-12-05", 45, if (paired) 38 else 0, 1)
    )
    val completedSession = FocusSession(
        id = "s_done",
        userId = "u1",
        coupleId = if (paired) "c1" else null,
        planId = "p1",
        subject = "高数真题一套",
        mode = "pomodoro",
        plannedMinutes = 45,
        status = "completed",
        startedAt = 1733364000.0,
        lastResumedAt = 1733364000.0,
        accumulatedSeconds = 2700,
        elapsedSeconds = 2700,
        endedAt = 1733366700.0,
        earnedPoints = if (paired) 55 else 0,
        note = "完成第 1-10 题错题复盘"
    )
    return AppUiState(
        isAuthenticated = true,
        overview = CoupleOverview("2026-12-05", me, partner, couple, emptyList(), null),
        plans = PlansResponse("2026-12-05", tasks.filter { !it.isShared }, emptyList(), tasks.filter { it.isShared }),
        focusState = FocusStateResponse(
            active = myActiveSession,
            partnerActive = partnerActiveSession,
            todaySessions = listOf(completedSession),
            todayTotalMinutes = 45,
            partnerTodayMinutes = if (paired) 38 else 0
        ),
        focusHistory = FocusHistoryResponse(historyDays, listOf(completedSession)),
        liveElapsedSeconds = if (activeFreeMode) 3909 else 0
    )
}

@Preview(name = "360dp_1x", widthDp = 360, fontScale = 1.0f, showBackground = true)
@Composable
private fun FocusRoomSetupPreview1x() {
    TwinStudyTheme {
        FocusRoomContent(uiState = sampleFocusUiState(paired = true, activeFreeMode = false))
    }
}

@Preview(name = "360dp_1_3x", widthDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun FocusRoomSetupPreview1_3x() {
    TwinStudyTheme {
        FocusRoomContent(uiState = sampleFocusUiState(paired = true, activeFreeMode = false))
    }
}

@Preview(name = "360dp_1x_active_free", widthDp = 360, fontScale = 1.0f, showBackground = true)
@Composable
private fun FocusRoomActiveFreePreview1x() {
    TwinStudyTheme {
        FocusRoomContent(uiState = sampleFocusUiState(paired = true, activeFreeMode = true))
    }
}

@Preview(name = "360dp_1_3x_active_free", widthDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun FocusRoomActiveFreePreview1_3x() {
    TwinStudyTheme {
        FocusRoomContent(uiState = sampleFocusUiState(paired = true, activeFreeMode = true))
    }
}

@Preview(name = "360dp_1_3x_unpaired", widthDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun FocusRoomUnpairedPreview1_3x() {
    TwinStudyTheme {
        FocusRoomContent(uiState = sampleFocusUiState(paired = false, activeFreeMode = false))
    }
}
