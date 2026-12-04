package top.tiantaishiju.twinstudy.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import top.tiantaishiju.twinstudy.ui.components.TwinCard
import top.tiantaishiju.twinstudy.ui.components.TwinEmptyState
import top.tiantaishiju.twinstudy.ui.components.TwinErrorBanner
import top.tiantaishiju.twinstudy.ui.components.TwinPrimaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinSecondaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinTopBar
import top.tiantaishiju.twinstudy.ui.components.formatEpochClock
import top.tiantaishiju.twinstudy.ui.theme.TwinColors
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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

    val focusState = uiState.focusState
    val active = focusState?.active
    val partnerActive = focusState?.partnerActive
    val liveElapsed = uiState.liveElapsedSeconds
    var focusNote by rememberSaveable(active?.id) { mutableStateOf("") }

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
        TwinTopBar(
            title = "双人自习室",
            subtitle = if (focusState != null) {
                "今日我已专注 ${focusState.todayTotalMinutes} 分钟" +
                    if (uiState.overview?.partner != null) " · Ta 已专注 ${focusState.partnerTodayMinutes} 分钟" else ""
            } else {
                "选一门课，和 Ta 一起沉下心学习"
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live partner presence strip
            item(key = "partner_strip") {
                PartnerPresenceStrip(
                    partnerName = uiState.overview?.partner?.profile?.displayName ?: "Ta",
                    partnerAvatar = uiState.overview?.partner?.profile?.avatarEmoji ?: "🐰",
                    isPaired = uiState.overview?.couple != null,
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

            // Main Timer Card
            item(key = "timer_card") {
                TwinCard {
                    if (active == null) {
                        // Mode tabs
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
                                onClick = { selectedMode = "pomodoro" }
                            )
                            ModeTogglePill(
                                label = "自由计时",
                                selected = selectedMode == "free",
                                modifier = Modifier.weight(1f),
                                onClick = { selectedMode = "free" }
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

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
                                subtitleText = "${subject.trim().ifEmpty { "专注学习" }} · ${if (selectedMode == "pomodoro") "番茄倒计时" else "自由正计时"}",
                                diameter = 178.dp
                            )
                        }

                        if (linkedPlan != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = TwinColors.AmberContainer
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { selectedPlanId = null }
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "已关联计划 · ${linkedPlan.title}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TwinColors.AmberStarlight,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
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
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                (TwinConstants.POMODORO_PRESETS + plannedMinutes).distinct().sorted().forEach { mins ->
                                    val picked = plannedMinutes == mins
                                    FilterChip(
                                        selected = picked,
                                        onClick = { plannedMinutes = mins },
                                        label = { Text("${mins} 分钟") },
                                        modifier = Modifier.padding(horizontal = 4.dp),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = TwinColors.SagePrimary,
                                            selectedLabelColor = Color.White,
                                            containerColor = TwinColors.SurfaceMuted
                                        )
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            TwinConstants.FOCUS_SUBJECT_PRESETS.forEach { preset ->
                                val picked = subject == preset
                                FilterChip(
                                    selected = picked,
                                    onClick = {
                                        subject = preset
                                        if (linkedPlan != null && linkedPlan.title.take(40) != preset) {
                                            selectedPlanId = null
                                        }
                                    },
                                    label = { Text(preset) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = TwinColors.SageContainer,
                                        selectedLabelColor = TwinColors.SagePrimary
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        TwinPrimaryButton(
                            text = if (uiState.isFocusBusy) "正在进入自习室…" else if (selectedMode == "pomodoro") "开始 $plannedMinutes 分钟专注" else "开始自由专注",
                            enabled = !uiState.isFocusBusy && subject.trim().isNotEmpty(),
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

                        Spacer(modifier = Modifier.height(12.dp))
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
                            label = { Text("自定义科目或内容（≤40字）") },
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
                                    FilterChip(
                                        selected = picked,
                                        onClick = {
                                            if (picked) {
                                                selectedPlanId = null
                                            } else {
                                                selectPlan(task)
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = task.title,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = TwinColors.AmberContainer,
                                            selectedLabelColor = TwinColors.AmberStarlight
                                        )
                                    )
                                }
                            }
                        }
                    } else {
                        // Active focus view
                        val displaySeconds = TimerMath.computeDisplaySeconds(active, liveElapsed)
                        val progress = TimerMath.progressFraction(active, liveElapsed)
                        val statusBadge = if (active.isRunning) {
                            if (active.isPomodoro) "番茄专注中" else "自由计时中"
                        } else {
                            "已暂停 · 休息片刻"
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f, fill = false),
                                shape = RoundedCornerShape(10.dp),
                                color = if (active.isRunning) TwinColors.SageContainer else TwinColors.AmberContainer
                            ) {
                                Text(
                                    text = "${active.subject} · $statusBadge",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active.isRunning) TwinColors.SagePrimary else TwinColors.AmberStarlight,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "已累计 ${liveElapsed / 60} 分 ${liveElapsed % 60} 秒",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            FocusRingCanvas(
                                progress = progress,
                                isRunning = active.isRunning,
                                isPaused = active.isPaused,
                                clockText = TimerMath.formatClock(displaySeconds),
                                subtitleText = if (active.isPomodoro) {
                                    "目标 ${active.plannedMinutes} 分钟"
                                } else {
                                    "自由专注模式"
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TwinSecondaryButton(
                                text = if (active.isRunning) "暂停" else "继续",
                                enabled = !uiState.isFocusBusy,
                                borderColor = TwinColors.SagePrimary.copy(alpha = 0.4f),
                                contentColor = TwinColors.SagePrimary,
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
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = focusNote,
                            onValueChange = { if (it.length <= 120) focusNote = it },
                            placeholder = {
                                Text(
                                    text = "写一句本轮小结（选填，结算时一并保存）",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            TextButton(
                                enabled = !uiState.isFocusBusy,
                                onClick = {
                                    if (liveElapsed >= 60) {
                                        showAbandonDialog = true
                                    } else {
                                        scope.launch { repository.abandonFocusSession() }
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

            // 7-Day comparison chart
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
                        description = "完成至少 1 分钟的专注即可计入今日时长。配对后，专注还可获得共享星光。"
                    )
                }
            } else {
                items(todaySessions, key = { it.id }) { item ->
                    SessionHistoryRow(session = item)
                }
            }
        }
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
                        showAbandonDialog = false
                        scope.launch { repository.abandonFocusSession() }
                    }
                ) {
                    Text("确认放弃", color = TwinColors.ErrorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAbandonDialog = false }) {
                    Text("继续坚持", color = TwinColors.SagePrimary)
                }
            }
        )
    }

    val finishResult = uiState.lastFinishResult
    if (finishResult != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { repository.dismissFinishSummary() },
            sheetState = sheetState,
            containerColor = TwinColors.BgCanvas,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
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
        borderColor = if (isLive) TwinColors.CoralPartner.copy(alpha = 0.25f) else TwinColors.BorderSubtle,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (partnerActive != null && partnerActive.isActive) {
                Text(text = partnerAvatar, fontSize = 20.sp)
                Spacer(modifier = Modifier.width(8.dp))
                PulsingDot(color = TwinColors.CoralPartner, size = 8.dp)
                Spacer(modifier = Modifier.width(8.dp))
                val mins = partnerActive.elapsedSeconds / 60
                val statusHint = if (partnerActive.isPaused) "暂停中" else if (mins == 0) "刚刚开始" else "已专注 $mins 分钟"
                Text(
                    text = "$partnerName 正在同一间自习室 · ${partnerActive.subject} · $statusHint",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = TwinColors.InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Text(text = if (isPaired) "🌿" else "🪑", fontSize = 18.sp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        !isPaired -> "个人自习室 · 专注时长会计入今日记录"
                        myActive?.isPaused == true -> "你已暂停 · $partnerName 暂未加入"
                        myActive?.isRunning == true -> "你正在专注 · $partnerName 暂未加入"
                        else -> "$partnerName 暂未加入，你可以先开始专注"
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
private fun ModeTogglePill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) TwinColors.SurfaceCard else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, TwinColors.BorderSubtle) else null
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) TwinColors.InkPrimary else TwinColors.InkSecondary
            )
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
        else -> "状态待同步"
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
                        .background(if (completed) TwinColors.SageContainer else TwinColors.SurfaceMuted),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            completed -> Icons.Rounded.CheckCircle
                            session.isRunning -> Icons.Rounded.PlayArrow
                            session.isPaused -> Icons.Rounded.Pause
                            else -> Icons.Rounded.Stop
                        },
                        contentDescription = null,
                        tint = if (completed) TwinColors.SagePrimary else TwinColors.InkSecondary,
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
                    )
                )
                if (session.earnedPoints > 0) {
                    Text(
                        text = "+${session.earnedPoints}✨",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = TwinColors.AmberStarlight,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        if (session.note.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = TwinColors.SurfaceMuted
            ) {
                Text(
                    text = "小结：${session.note}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TwinColors.InkPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun FocusCompletionSummarySheet(
    result: FinishFocusResult,
    onDismiss: () -> Unit
) {
    val mins = result.session.elapsedSeconds / 60
    val durationText = if (mins > 0) {
        "「${result.session.subject}」共专注 $mins 分钟"
    } else {
        "「${result.session.subject}」本次专注 ${result.session.elapsedSeconds} 秒（满 1 分钟起计入时长与星光）"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(TwinColors.AmberContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(text = "🌟", fontSize = 30.sp)
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "专注结算完成！",
            style = MaterialTheme.typography.headlineMedium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = durationText,
            style = MaterialTheme.typography.bodyMedium,
            color = TwinColors.InkSecondary,
            textAlign = TextAlign.Center
        )
        if (result.session.note.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = TwinColors.SurfaceMuted
            ) {
                Text(
                    text = "小结：${result.session.note}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TwinColors.InkPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))

        TwinCard(containerColor = TwinColors.SurfaceMuted) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                SummaryStat(value = "+${result.earnedPoints}✨", label = "本轮星光")
                if (result.coStudyBonus > 0) {
                    SummaryStat(value = "+${result.coStudyBonus}✨", label = "同频加成")
                }
                SummaryStat(value = "Lv.${result.treeLevel}", label = result.treeStageName)
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        TwinPrimaryButton(
            text = if (result.earnedPoints > 0) "收下星光" else "完成",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun SummaryStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = TwinColors.AmberStarlight
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
