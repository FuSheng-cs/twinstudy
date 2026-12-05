package top.tiantaishiju.twinstudy.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.tiantaishiju.twinstudy.data.AppUiState
import top.tiantaishiju.twinstudy.data.FinishFocusResult
import top.tiantaishiju.twinstudy.data.FocusSession
import top.tiantaishiju.twinstudy.data.PlanTask
import top.tiantaishiju.twinstudy.data.StudyRepository
import top.tiantaishiju.twinstudy.data.TimerMath
import top.tiantaishiju.twinstudy.data.TwinConstants
import top.tiantaishiju.twinstudy.service.FocusTimerService
import top.tiantaishiju.twinstudy.ui.components.FocusRingCanvas
import top.tiantaishiju.twinstudy.ui.components.PulsingDot
import top.tiantaishiju.twinstudy.ui.components.SevenDayComparisonChart
import top.tiantaishiju.twinstudy.ui.components.TwinAlertDialog
import top.tiantaishiju.twinstudy.ui.components.TwinAvatar
import top.tiantaishiju.twinstudy.ui.components.TwinBottomSheet
import top.tiantaishiju.twinstudy.ui.components.TwinCard
import top.tiantaishiju.twinstudy.ui.components.TwinChip
import top.tiantaishiju.twinstudy.ui.components.TwinDivider
import top.tiantaishiju.twinstudy.ui.components.TwinEmptyState
import top.tiantaishiju.twinstudy.ui.components.TwinErrorBanner
import top.tiantaishiju.twinstudy.ui.components.TwinListGroup
import top.tiantaishiju.twinstudy.ui.components.TwinOverline
import top.tiantaishiju.twinstudy.ui.components.TwinPrimaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinSecondaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinSectionHeader
import top.tiantaishiju.twinstudy.ui.components.TwinSegmentedControl
import top.tiantaishiju.twinstudy.ui.components.TwinStat
import top.tiantaishiju.twinstudy.ui.components.TwinTag
import top.tiantaishiju.twinstudy.ui.components.TwinTextButton
import top.tiantaishiju.twinstudy.ui.components.TwinTextField
import top.tiantaishiju.twinstudy.ui.components.TwinTone
import top.tiantaishiju.twinstudy.ui.components.TwinTopBar
import top.tiantaishiju.twinstudy.ui.components.formatEpochClock
import top.tiantaishiju.twinstudy.ui.theme.TwinColors
import top.tiantaishiju.twinstudy.ui.theme.TwinMotion
import top.tiantaishiju.twinstudy.ui.theme.TwinShapes
import top.tiantaishiju.twinstudy.ui.theme.TwinSpace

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

    var selectedMode by rememberSaveable { mutableStateOf("pomodoro") }
    var plannedMinutes by rememberSaveable { mutableIntStateOf(25) }
    var subject by rememberSaveable { mutableStateOf("高数") }
    var selectedPlanId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAbandonDialog by remember { mutableStateOf(false) }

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
    ) { _ -> }

    val focusState = uiState.focusState
    val active = focusState?.active
    val partnerActive = focusState?.partnerActive
    val liveElapsed = uiState.liveElapsedSeconds
    var focusNote by rememberSaveable(active?.id) { mutableStateOf("") }
    val isPaired = uiState.overview?.couple != null

    val uncompletedPlans = remember(uiState.plans) {
        val list = mutableListOf<PlanTask>()
        uiState.plans?.sharedTasks?.filter { !it.myCompleted }?.let { list.addAll(it) }
        uiState.plans?.myTasks?.filter { !it.myCompleted }?.let { list.addAll(it) }
        list.distinctBy { it.id }
    }

    fun selectPlan(plan: PlanTask) {
        selectedPlanId = plan.id
        subject = plan.title.take(40)
        plannedMinutes = plan.targetMinutes.coerceIn(1, 240)
        selectedMode = "pomodoro"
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
        val overline = if (focusState != null) {
            buildString {
                append("今日我 ${focusState.todayTotalMinutes} 分钟")
                if (uiState.overview?.partner != null) {
                    append(" · Ta ${focusState.partnerTodayMinutes} 分钟")
                }
            }
        } else {
            if (isPaired) "双人自习室" else "个人自习室"
        }
        TwinTopBar(
            overline = overline,
            title = "自习室"
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentPadding = PaddingValues(
                start = TwinSpace.page,
                end = TwinSpace.page,
                top = TwinSpace.xs,
                bottom = TwinSpace.xxxl
            ),
            verticalArrangement = Arrangement.spacedBy(TwinSpace.stack)
        ) {
            item(key = "partner_strip") {
                PartnerPresenceStrip(
                    partnerName = uiState.overview?.partner?.profile?.displayName ?: "Ta",
                    partnerAvatar = uiState.overview?.partner?.profile?.avatarEmoji ?: "🐰",
                    isPaired = isPaired,
                    partnerActive = partnerActive,
                    myActive = active
                )
            }

            if (!uiState.focusError.isNullOrBlank()) {
                item(key = "focus_error") {
                    TwinErrorBanner(
                        message = uiState.focusError,
                        onRetry = {
                            scope.launch {
                                if (uiState.pendingOfflineFinishSessionId != null) {
                                    repository.finishFocusSession()
                                } else {
                                    repository.refreshFocusStateAndHistory()
                                }
                            }
                        }
                    )
                }
            }

            item(key = "timer_card") {
                TwinCard(modifier = Modifier.animateContentSize(TwinMotion.standard())) {
                    if (active == null) {
                        val modes = listOf("pomodoro", "free")
                        TwinSegmentedControl(
                            options = listOf("番茄专注", "自由计时"),
                            selectedIndex = modes.indexOf(selectedMode).coerceAtLeast(0),
                            onSelect = { selectedMode = modes[it] }
                        )

                        Spacer(Modifier.height(TwinSpace.md))

                        val linkedPlan = uncompletedPlans.firstOrNull { it.id == selectedPlanId }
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
                                subtitleText = subject.trim().ifEmpty { "专注学习" },
                                diameter = 188.dp
                            )
                        }

                        if (linkedPlan != null) {
                            Spacer(Modifier.height(TwinSpace.xs))
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Surface(
                                    onClick = { selectedPlanId = null },
                                    shape = TwinShapes.pill,
                                    color = TwinColors.AmberContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "已关联 · ${linkedPlan.title}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TwinColors.AmberStarlight,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "取消关联计划",
                                            tint = TwinColors.AmberStarlight,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (selectedMode == "pomodoro") {
                            Spacer(Modifier.height(TwinSpace.md))
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(TwinSpace.xs)
                                ) {
                                    (TwinConstants.POMODORO_PRESETS + plannedMinutes).distinct().sorted().forEach { mins ->
                                        TwinChip(
                                            text = "$mins 分钟",
                                            selected = plannedMinutes == mins,
                                            onClick = { plannedMinutes = mins }
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(TwinSpace.sm))
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(TwinSpace.xs)
                            ) {
                                TwinConstants.FOCUS_SUBJECT_PRESETS.forEach { preset ->
                                    TwinChip(
                                        text = preset,
                                        selected = subject == preset,
                                        horizontalPadding = 12.dp,
                                        onClick = {
                                            subject = preset
                                            if (linkedPlan != null && linkedPlan.title.take(40) != preset) {
                                                selectedPlanId = null
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(TwinSpace.lg))
                        TwinPrimaryButton(
                            text = if (selectedMode == "pomodoro") "开始 $plannedMinutes 分钟专注" else "开始自由专注",
                            loading = uiState.isFocusBusy,
                            enabled = subject.trim().isNotEmpty(),
                            onClick = {
                                if (uiState.notificationsEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !FocusTimerService.canPostNotifications(context)
                                ) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                scope.launch {
                                    repository.startFocusSession(
                                        subject = subject.trim(),
                                        mode = selectedMode,
                                        plannedMinutes = if (selectedMode == "pomodoro") plannedMinutes else 0,
                                        planId = selectedPlanId
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(Modifier.height(TwinSpace.lg))
                        TwinDivider()
                        Spacer(Modifier.height(TwinSpace.md))

                        TwinTextField(
                            value = subject,
                            onValueChange = { next ->
                                if (next.length <= 40) {
                                    subject = next
                                    if (linkedPlan != null && next.trim() != linkedPlan.title.take(40)) {
                                        selectedPlanId = null
                                    }
                                }
                            },
                            label = "科目或内容",
                            placeholder = "自定义，40 字以内"
                        )

                        if (uncompletedPlans.isNotEmpty()) {
                            Spacer(Modifier.height(TwinSpace.md))
                            TwinOverline(text = "关联今日未完成计划")
                            Spacer(Modifier.height(TwinSpace.xs))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(TwinSpace.xs)
                            ) {
                                uncompletedPlans.forEach { task ->
                                    val picked = selectedPlanId == task.id
                                    TwinChip(
                                        text = task.title,
                                        selected = picked,
                                        onClick = {
                                            if (picked) selectedPlanId = null else selectPlan(task)
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        val displaySeconds = TimerMath.computeDisplaySeconds(active, liveElapsed)
                        val progress = TimerMath.progressFraction(active, liveElapsed)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (active.isRunning) {
                                    PulsingDot(color = TwinColors.SagePrimary, size = 7.dp)
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(TwinColors.AmberStarlight)
                                    )
                                }
                                Spacer(Modifier.width(TwinSpace.xs))
                                Text(
                                    text = active.subject,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TwinColors.InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(Modifier.width(TwinSpace.xs))
                                TwinTag(
                                    text = if (active.isRunning) "专注中" else "已暂停",
                                    tone = if (active.isRunning) TwinTone.Sage else TwinTone.Starlight
                                )
                            }
                            Spacer(Modifier.width(TwinSpace.xs))
                            Text(
                                text = "已计 ${liveElapsed / 60} 分 ${liveElapsed % 60} 秒",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = TwinColors.InkTertiary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Spacer(Modifier.height(TwinSpace.xl))

                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            FocusRingCanvas(
                                progress = progress,
                                isRunning = active.isRunning,
                                isPaused = active.isPaused,
                                clockText = TimerMath.formatClock(displaySeconds),
                                subtitleText = if (active.isPomodoro) "目标 ${active.plannedMinutes} 分钟" else "自由专注",
                                diameter = 224.dp
                            )
                        }

                        Spacer(Modifier.height(TwinSpace.xl))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(TwinSpace.sm)
                        ) {
                            TwinSecondaryButton(
                                text = if (active.isRunning) "暂停" else "继续",
                                enabled = !uiState.isFocusBusy,
                                onClick = { scope.launch { repository.pauseOrResumeFocus() } },
                                modifier = Modifier.weight(1f)
                            )
                            TwinPrimaryButton(
                                text = "完成结算",
                                enabled = !uiState.isFocusBusy,
                                onClick = { scope.launch { repository.finishFocusSession(focusNote.trim()) } },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(Modifier.height(TwinSpace.md))

                        TwinTextField(
                            value = focusNote,
                            onValueChange = { if (it.length <= 120) focusNote = it },
                            placeholder = "写一句本轮小结（选填，结算时保存）"
                        )

                        Spacer(Modifier.height(TwinSpace.xs))
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            TwinTextButton(
                                text = "放弃本轮",
                                color = TwinColors.InkTertiary,
                                enabled = !uiState.isFocusBusy,
                                onClick = {
                                    if (liveElapsed >= 60) {
                                        showAbandonDialog = true
                                    } else {
                                        scope.launch { repository.abandonFocusSession() }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            val history = uiState.focusHistory
            if (history != null) {
                item(key = "chart") {
                    TwinCard {
                        SevenDayComparisonChart(
                            days = history.days,
                            myName = uiState.overview?.me?.profile?.displayName ?: "我",
                            partnerName = uiState.overview?.partner?.profile?.displayName
                        )
                    }
                }
            }

            val todaySessions = focusState?.todaySessions.orEmpty()
            item(key = "today_sessions_header") {
                TwinSectionHeader(
                    title = "今日记录",
                    caption = if (todaySessions.isNotEmpty()) "${todaySessions.size} 轮" else null,
                    modifier = Modifier.padding(top = TwinSpace.md)
                )
            }

            if (todaySessions.isEmpty()) {
                item(key = "today_sessions_empty") {
                    TwinEmptyState(
                        emoji = "",
                        title = "今天还没有已结算的专注",
                        description = "完成满 1 分钟即可计入今日时长。配对后，专注还可积累共享星光。"
                    )
                }
            } else {
                item(key = "today_sessions_list") {
                    TwinListGroup {
                        todaySessions.forEachIndexed { index, item ->
                            if (index > 0) TwinDivider()
                            SessionHistoryRow(session = item)
                        }
                    }
                }
            }
        }
    }

    if (showAbandonDialog) {
        TwinAlertDialog(
            onDismissRequest = { showAbandonDialog = false },
            title = "放弃本轮专注？",
            text = "当前已专注 ${liveElapsed / 60} 分钟。放弃后不会获得星光点数，本次记录仍会保留。",
            confirmLabel = "放弃",
            dismissLabel = "继续专注",
            destructive = true,
            onConfirm = {
                showAbandonDialog = false
                scope.launch { repository.abandonFocusSession() }
            }
        )
    }

    val finishResult = uiState.lastFinishResult
    if (finishResult != null) {
        TwinBottomSheet(onDismissRequest = { repository.dismissFinishSummary() }) {
            FocusCompletionSummarySheet(
                result = finishResult,
                onDismiss = { repository.dismissFinishSummary() }
            )
        }
    }
}

@Composable
private fun PartnerPresenceStrip(
    partnerName: String,
    partnerAvatar: String,
    isPaired: Boolean,
    partnerActive: FocusSession?,
    myActive: FocusSession?
) {
    val isLive = partnerActive != null && partnerActive.isActive
    TwinCard(
        containerColor = if (isLive) TwinColors.CoralContainer else TwinColors.SurfaceMuted,
        borderColor = Color.Transparent,
        contentPadding = PaddingValues(horizontal = TwinSpace.md, vertical = TwinSpace.sm)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isLive) {
                TwinAvatar(emoji = partnerAvatar, size = 34.dp, containerColor = TwinColors.SurfaceCard)
                Spacer(Modifier.width(TwinSpace.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PulsingDot(color = TwinColors.CoralPartner, size = 6.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "$partnerName · ${partnerActive.subject}",
                            style = MaterialTheme.typography.titleSmall,
                            color = TwinColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    val mins = partnerActive.elapsedSeconds / 60
                    val statusHint = when {
                        partnerActive.isPaused -> "暂停休息中"
                        mins == 0 -> "刚刚入座"
                        else -> "已专注 $mins 分钟"
                    }
                    Text(
                        text = "同在自习室 · $statusHint",
                        style = MaterialTheme.typography.bodySmall,
                        color = TwinColors.CoralPartner,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(TwinColors.BorderStrong)
                )
                Spacer(Modifier.width(TwinSpace.sm))
                Text(
                    text = when {
                        !isPaired -> "个人自习室 · 专注时长会计入今日记录"
                        myActive?.isPaused == true -> "你已暂停 · $partnerName 暂未入座"
                        myActive?.isRunning == true -> "你正在专注 · $partnerName 暂未入座"
                        else -> "$partnerName 暂未入座，你可以先开始"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TwinColors.InkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SessionHistoryRow(session: FocusSession) {
    val mins = session.elapsedSeconds / 60
    val completed = session.status == "completed"
    val statusLabel = when (session.status) {
        "running" -> "进行中"
        "paused" -> "已暂停"
        "completed" -> "已完成"
        "abandoned" -> "已放弃"
        else -> "待同步"
    }
    val dotColor = when {
        completed -> TwinColors.SagePrimary
        session.isRunning -> TwinColors.SagePrimary
        session.isPaused -> TwinColors.AmberStarlight
        else -> TwinColors.BorderStrong
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = TwinSpace.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(Modifier.width(TwinSpace.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session.subject,
                    style = MaterialTheme.typography.titleSmall,
                    color = TwinColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                val modeLabel = if (session.isPomodoro) "番茄 ${session.plannedMinutes}m" else "自由计时"
                val timeLabel = formatEpochClock(session.startedAt)
                Text(
                    text = "$timeLabel · $modeLabel · $statusLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = TwinColors.InkTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(TwinSpace.sm))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (mins > 0) "$mins 分钟" else "${session.elapsedSeconds} 秒",
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    color = TwinColors.InkPrimary,
                    maxLines = 1,
                    softWrap = false
                )
                if (session.earnedPoints > 0) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "+${session.earnedPoints} 星光",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = TwinColors.AmberStarlight,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        if (session.note.isNotBlank()) {
            Spacer(Modifier.height(TwinSpace.xs))
            Text(
                text = session.note,
                style = MaterialTheme.typography.bodySmall,
                color = TwinColors.InkSecondary,
                modifier = Modifier.padding(start = 20.dp)
            )
        }
    }
}

@Composable
private fun FocusCompletionSummarySheet(
    result: FinishFocusResult,
    onDismiss: () -> Unit
) {
    val mins = result.session.elapsedSeconds / 60
    val bigValue = if (mins > 0) "$mins 分钟" else "${result.session.elapsedSeconds} 秒"
    val subCaption = if (mins > 0) {
        "「${result.session.subject}」已完成本轮专注"
    } else {
        "「${result.session.subject}」· 满 1 分钟起计入时长与星光"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = TwinSpace.xl, vertical = TwinSpace.sm),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TwinOverline(text = "专注结算")
        Spacer(Modifier.height(TwinSpace.sm))
        Text(
            text = bigValue,
            style = MaterialTheme.typography.displayMedium,
            color = TwinColors.InkPrimary
        )
        Spacer(Modifier.height(TwinSpace.xs))
        Text(
            text = subCaption,
            style = MaterialTheme.typography.bodyMedium,
            color = TwinColors.InkSecondary,
            textAlign = TextAlign.Center
        )

        if (result.session.note.isNotBlank()) {
            Spacer(Modifier.height(TwinSpace.md))
            Surface(
                shape = TwinShapes.control,
                color = TwinColors.SurfaceMuted
            ) {
                Text(
                    text = result.session.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = TwinColors.InkSecondary,
                    modifier = Modifier.padding(horizontal = TwinSpace.md, vertical = TwinSpace.xs)
                )
            }
        }

        Spacer(Modifier.height(TwinSpace.xl))

        TwinCard(
            containerColor = TwinColors.SurfaceCard,
            contentPadding = PaddingValues(vertical = TwinSpace.lg, horizontal = TwinSpace.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                TwinStat(
                    value = "+${result.earnedPoints}",
                    label = "本轮星光",
                    valueColor = TwinColors.AmberStarlight,
                    horizontalAlignment = Alignment.CenterHorizontally
                )
                if (result.coStudyBonus > 0) {
                    TwinStat(
                        value = "+${result.coStudyBonus}",
                        label = "同频加成",
                        valueColor = TwinColors.CoralPartner,
                        horizontalAlignment = Alignment.CenterHorizontally
                    )
                }
                TwinStat(
                    value = "Lv.${result.treeLevel}",
                    label = result.treeStageName,
                    valueColor = TwinColors.SagePrimary,
                    horizontalAlignment = Alignment.CenterHorizontally
                )
            }
        }

        Spacer(Modifier.height(TwinSpace.xl))
        TwinPrimaryButton(
            text = if (result.earnedPoints > 0) "收下星光" else "完成",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(TwinSpace.lg))
    }
}
