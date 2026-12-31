package top.tiantaishiju.twinstudy.ui.screens

import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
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
import top.tiantaishiju.twinstudy.data.FocusSession
import top.tiantaishiju.twinstudy.data.InviteResponse
import top.tiantaishiju.twinstudy.data.NudgeItem
import top.tiantaishiju.twinstudy.data.PartnerSlotSummary
import top.tiantaishiju.twinstudy.data.PlanFilter
import top.tiantaishiju.twinstudy.data.PlanFiltering
import top.tiantaishiju.twinstudy.data.PlanTask
import top.tiantaishiju.twinstudy.data.PlansResponse
import top.tiantaishiju.twinstudy.data.StudyRepository
import top.tiantaishiju.twinstudy.data.TwinConstants
import top.tiantaishiju.twinstudy.data.TwinHapticEvent
import top.tiantaishiju.twinstudy.data.UserProfile
import top.tiantaishiju.twinstudy.ui.components.EnergyTreeCanvas
import top.tiantaishiju.twinstudy.ui.components.PulsingDot
import top.tiantaishiju.twinstudy.ui.components.TwinCard
import top.tiantaishiju.twinstudy.ui.components.TwinEmptyState
import top.tiantaishiju.twinstudy.ui.components.TwinErrorBanner
import top.tiantaishiju.twinstudy.ui.components.TwinLoadingCard
import top.tiantaishiju.twinstudy.ui.components.TwinPrimaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinSecondaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinTag
import top.tiantaishiju.twinstudy.ui.components.TwinTone
import top.tiantaishiju.twinstudy.ui.components.TwinTopBar
import top.tiantaishiju.twinstudy.ui.components.formatFriendlyEpoch
import top.tiantaishiju.twinstudy.ui.components.formatRemainingInvite
import top.tiantaishiju.twinstudy.ui.haptics.NoOpTwinHapticPerformer
import top.tiantaishiju.twinstudy.ui.haptics.TwinHapticPerformer
import top.tiantaishiju.twinstudy.ui.haptics.rememberTwinHaptics
import top.tiantaishiju.twinstudy.ui.theme.TwinColors
import top.tiantaishiju.twinstudy.ui.theme.TwinStudyTheme

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeDashboardScreen(
    uiState: AppUiState,
    repository: StudyRepository,
    openPairing: Boolean = false,
    onPairingOpened: () -> Unit = {},
    onJumpToFocus: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val listState = rememberLazyListState()
    val haptics = rememberTwinHaptics()

    LaunchedEffect(openPairing, uiState.overview) {
        if (openPairing && uiState.overview != null) {
            listState.scrollToItem(0)
            onPairingOpened()
        }
    }

    // Consume one-shot tree haptic cues from AppStateReducer
    LaunchedEffect(uiState.pendingTreeHaptic) {
        val event = uiState.pendingTreeHaptic ?: return@LaunchedEffect
        haptics.perform(event)
        repository.consumePendingTreeHaptic()
    }

    // Poll overview every 10s while on HomeDashboardScreen in STARTED state
    LaunchedEffect(uiState.isAuthenticated, lifecycleOwner) {
        if (!uiState.isAuthenticated) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                repository.refreshOverviewAndPlans(showSpinner = uiState.overview == null)
                delay(10_000L)
            }
        }
    }

    HomeDashboardContent(
        uiState = uiState,
        listState = listState,
        haptics = haptics,
        onRefresh = { scope.launch { repository.refreshOverviewAndPlans(showSpinner = false) } },
        onRetryDashboard = { scope.launch { repository.refreshOverviewAndPlans(showSpinner = true) } },
        onAckNudge = { nudgeId, reply -> scope.launch { repository.ackNudge(nudgeId, reply) } },
        onGenerateInvite = { scope.launch { repository.generateInviteCode() } },
        onBindCode = { code -> scope.launch { repository.bindPartnerCode(code) } },
        onCopiedInvite = { repository.showSnackbar("邀请码已复制，快发给 Ta 吧") },
        onSelectPlanFilter = { filter -> repository.setPlanFilter(filter) },
        onTogglePlan = { task -> scope.launch { repository.togglePlan(task) } },
        onDeletePlan = { task -> scope.launch { repository.deletePlan(task) } },
        onSubmitCreatePlan = { title, category, planScope, targetMinutes, requestKey, note, timerMode, onSuccess ->
            scope.launch {
                val res = repository.createPlan(title, category, planScope, targetMinutes, requestKey, note, timerMode)
                if (res.isSuccess) {
                    if (uiState.selectedPlanFilter != PlanFilter.ALL) {
                        repository.setPlanFilter(if (planScope == "shared") PlanFilter.SHARED else PlanFilter.MINE)
                    }
                    onSuccess()
                }
            }
        },
        onSubmitEditPlan = { planId, title, category, targetMinutes, note, timerMode, previousTimerMode, onSuccess ->
            scope.launch {
                val res = repository.updatePlan(planId, title, category, targetMinutes, note, timerMode, previousTimerMode)
                if (res.isSuccess) {
                    onSuccess()
                }
            }
        },
        onJumpToFocus = onJumpToFocus
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeDashboardContent(
    uiState: AppUiState,
    listState: LazyListState = rememberLazyListState(),
    haptics: TwinHapticPerformer = NoOpTwinHapticPerformer,
    onRefresh: () -> Unit = {},
    onRetryDashboard: () -> Unit = {},
    onAckNudge: (nudgeId: String, reply: String?) -> Unit = { _, _ -> },
    onGenerateInvite: () -> Unit = {},
    onBindCode: (String) -> Unit = {},
    onCopiedInvite: () -> Unit = {},
    onSelectPlanFilter: (PlanFilter) -> Unit = {},
    onTogglePlan: (PlanTask) -> Unit = {},
    onDeletePlan: (PlanTask) -> Unit = {},
    onSubmitCreatePlan: (
        title: String,
        category: String,
        scope: String,
        targetMinutes: Int,
        requestKey: String,
        note: String,
        timerMode: String,
        onSuccess: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onSubmitEditPlan: (
        planId: String,
        title: String,
        category: String,
        targetMinutes: Int,
        note: String,
        timerMode: String,
        previousTimerMode: String,
        onSuccess: () -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onJumpToFocus: (String) -> Unit = {}
) {
    var showCreatePlanSheet by rememberSaveable { mutableStateOf(false) }
    var editingPlan by remember { mutableStateOf<PlanTask?>(null) }

    val overview = uiState.overview
    val myUserId = overview?.me?.profile?.id.orEmpty()
    val myActiveFocus = (overview?.me?.activeFocus ?: uiState.focusState?.active)?.takeIf { it.isActive }
    val activeFocusPlanId = myActiveFocus?.planId
    val activeFocusPaused = myActiveFocus?.isPaused == true
    val isSelfFocusing = myActiveFocus != null
    val isPartnerFocusing = overview?.partner?.activeFocus?.isActive == true

    val filteredTasks = remember(uiState.plans, myUserId, uiState.selectedPlanFilter) {
        PlanFiltering.filterTasks(uiState.plans, myUserId, uiState.selectedPlanFilter)
    }

    val myTodayTasks = remember(uiState.plans) {
        val p = uiState.plans ?: return@remember emptyList()
        val combined = LinkedHashMap<String, PlanTask>()
        p.sharedTasks.forEach { combined[it.id] = it }
        p.myTasks.forEach { combined[it.id] = it }
        combined.values.toList()
    }
    val progressDone = if (uiState.selectedPlanFilter == PlanFilter.PARTNER) {
        filteredTasks.count { it.partnerCompleted }
    } else {
        myTodayTasks.count { it.myCompleted }
    }
    val progressTotal = if (uiState.selectedPlanFilter == PlanFilter.PARTNER) {
        filteredTasks.size
    } else {
        myTodayTasks.size
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TwinColors.BgCanvas)
    ) {
        val headerSubtitle = when {
            overview?.couple != null -> "${overview.date} · 已携手共学第 ${overview.couple.pairedDays} 天"
            overview != null -> "${overview.date} · 个人自习中"
            else -> "把两个人的陪伴变成向上的微光"
        }
        TwinTopBar(
            title = "同桌",
            subtitle = headerSubtitle,
            trailing = {
                IconButton(
                    onClick = {
                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                        onRefresh()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "刷新进度",
                        tint = TwinColors.SagePrimary
                    )
                }
            }
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!uiState.dashboardError.isNullOrBlank()) {
                item(key = "error") {
                    TwinErrorBanner(
                        message = uiState.dashboardError,
                        onRetry = {
                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                            onRetryDashboard()
                        }
                    )
                }
            }

            if (uiState.isLoadingDashboard && overview == null) {
                item(key = "loading") {
                    TwinLoadingCard()
                }
            }

            // Unread nudge banner
            val latestUnread = overview?.unreadNudges?.firstOrNull()
            item(key = "unread_banner") {
                AnimatedVisibility(
                    visible = latestUnread != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    if (latestUnread != null) {
                        UnreadNudgeBanner(
                            nudge = latestUnread,
                            unreadCount = overview.unreadNudges.size,
                            onAck = { reply ->
                                haptics.perform(TwinHapticEvent.TASK_CHECK)
                                onAckNudge(latestUnread.id, reply)
                            }
                        )
                    }
                }
            }

            if (overview != null) {
                item(key = "hero") {
                    DualPartnerHeroCard(overview = overview)
                }

                if (overview.couple == null) {
                    item(key = "pairing") {
                        CouplePairingCard(
                            invite = uiState.activeInvite,
                            isBusy = uiState.isPairingBusy,
                            onGenerateInvite = {
                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                onGenerateInvite()
                            },
                            onBindCode = { code ->
                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                onBindCode(code)
                            },
                            onCopied = {
                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                onCopiedInvite()
                            }
                        )
                    }
                } else {
                    item(key = "tree") {
                        EnergyTreeCard(
                            couple = overview.couple,
                            isSelfFocusing = isSelfFocusing,
                            isPartnerFocusing = isPartnerFocusing,
                            levelUpTrigger = uiState.treeLevelUpCueVersion
                        )
                    }
                }
            }

            // Plans header + filter chips
            item(key = "plans_header") {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FlowRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "今日学习计划",
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 17.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                            if (progressTotal > 0) {
                                val allDone = progressDone >= progressTotal
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (allDone) TwinColors.SageContainer else TwinColors.SurfaceMuted
                                ) {
                                    Text(
                                        text = "已完成 $progressDone/$progressTotal",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontSize = 11.sp,
                                            fontFeatureSettings = "tnum",
                                            fontWeight = if (allDone) FontWeight.SemiBold else FontWeight.Medium
                                        ),
                                        color = if (allDone) TwinColors.SagePrimary else TwinColors.InkSecondary,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = TwinColors.SageContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                    showCreatePlanSheet = true
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = TwinColors.SagePrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "新建计划",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TwinColors.SagePrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PlanFilter.entries.filter {
                            overview?.couple != null || it == PlanFilter.ALL || it == PlanFilter.MINE
                        }.forEach { filter ->
                            val selected = uiState.selectedPlanFilter == filter
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                    onSelectPlanFilter(filter)
                                },
                                label = {
                                    Text(
                                        text = filter.label,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TwinColors.SagePrimary,
                                    selectedLabelColor = Color.White,
                                    containerColor = TwinColors.SurfaceCard,
                                    labelColor = TwinColors.InkSecondary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = TwinColors.BorderSubtle
                                )
                            )
                        }
                    }
                }
            }

            if (filteredTasks.isEmpty() && overview != null) {
                item(key = "plans_empty") {
                    val emptyMsg = when (uiState.selectedPlanFilter) {
                        PlanFilter.PARTNER -> "Ta 今天还没有公开个人计划，可以去互动页轻拍一下 Ta"
                        PlanFilter.SHARED -> "还没有双人共同约定，添一个一起完成的今日小目标吧"
                        else -> "今天还没有学习计划，添一个 25 分钟小目标吧"
                    }
                    TwinEmptyState(
                        emoji = "📝",
                        title = "今日待办还是空的",
                        description = emptyMsg,
                        actionLabel = if (uiState.selectedPlanFilter != PlanFilter.PARTNER) "+ 添加学习计划" else null,
                        onAction = if (uiState.selectedPlanFilter != PlanFilter.PARTNER) {
                            {
                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                showCreatePlanSheet = true
                            }
                        } else null
                    )
                }
            } else {
                items(filteredTasks, key = { it.id }) { task ->
                    val canToggle = task.isShared || task.creatorId == myUserId
                    val canManage = task.creatorId == myUserId || task.isShared
                    PlanTaskCard(
                        task = task,
                        isPaired = overview?.couple != null,
                        canToggle = canToggle,
                        canManage = canManage,
                        activeFocusPlanId = activeFocusPlanId,
                        activeFocusPaused = activeFocusPaused,
                        haptics = haptics,
                        modifier = Modifier.animateItem(),
                        onToggle = {
                            haptics.perform(TwinHapticEvent.TASK_CHECK)
                            onTogglePlan(task)
                        },
                        onEdit = {
                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                            editingPlan = task
                        },
                        onDelete = {
                            haptics.perform(TwinHapticEvent.WARNING_REJECT)
                            onDeletePlan(task)
                        },
                        onStartFocus = {
                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                            onJumpToFocus(task.id)
                        }
                    )
                }
            }
        }
    }

    if (showCreatePlanSheet || editingPlan != null) {
        val targetEdit = editingPlan
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                showCreatePlanSheet = false
                editingPlan = null
            },
            sheetState = sheetState,
            containerColor = TwinColors.BgCanvas,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            PlanEditorSheetContent(
                editingTask = targetEdit,
                isPaired = overview?.couple != null,
                defaultShared = uiState.selectedPlanFilter == PlanFilter.SHARED,
                saving = uiState.isSavingPlan,
                haptics = haptics,
                onDismiss = {
                    showCreatePlanSheet = false
                    editingPlan = null
                },
                onSubmitCreate = { title, category, planScope, targetMinutes, requestKey, note, timerMode ->
                    onSubmitCreatePlan(title, category, planScope, targetMinutes, requestKey, note, timerMode) {
                        showCreatePlanSheet = false
                    }
                },
                onSubmitEdit = { planId, title, category, targetMinutes, note, timerMode, previousTimerMode ->
                    onSubmitEditPlan(planId, title, category, targetMinutes, note, timerMode, previousTimerMode) {
                        editingPlan = null
                    }
                }
            )
        }
    }
}

@Composable
private fun UnreadNudgeBanner(
    nudge: NudgeItem,
    unreadCount: Int,
    onAck: (String?) -> Unit
) {
    TwinCard(
        containerColor = TwinColors.CoralContainer,
        borderColor = TwinColors.CoralPartner.copy(alpha = 0.25f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = nudge.senderAvatar, fontSize = 24.sp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${nudge.senderName.ifBlank { "伴侣" }} 给你发来提醒",
                        style = MaterialTheme.typography.labelMedium,
                        color = TwinColors.CoralPartner,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (unreadCount > 1) {
                        Text(
                            text = "+${unreadCount - 1}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TwinColors.CoralPartner
                        )
                    }
                    val ts = formatFriendlyEpoch(nudge.createdAt)
                    if (ts.isNotBlank()) {
                        Text(
                            text = ts,
                            style = MaterialTheme.typography.bodySmall,
                            color = TwinColors.InkSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = nudge.message,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = TwinColors.SurfaceCard,
                border = BorderStroke(1.dp, TwinColors.BorderSubtle),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onAck("收到 💪") }
            ) {
                Text(
                    text = "收到 💪",
                    style = MaterialTheme.typography.labelMedium,
                    color = TwinColors.InkPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = TwinColors.CoralPartner,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onAck("回拍一下，一起加油 ✨") }
            ) {
                Text(
                    text = "回拍一下 ✨",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun DualPartnerHeroCard(overview: CoupleOverview) {
    TwinCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PartnerMetricSlot(
                slot = overview.me,
                accentColor = TwinColors.SagePrimary,
                containerColor = TwinColors.SageContainer,
                roleTag = "我",
                modifier = Modifier.weight(1f)
            )
            if (overview.partner != null) {
                PartnerMetricSlot(
                    slot = overview.partner,
                    accentColor = TwinColors.CoralPartner,
                    containerColor = TwinColors.CoralContainer,
                    roleTag = "Ta",
                    modifier = Modifier.weight(1f)
                )
            } else {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    color = TwinColors.SurfaceMuted
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(TwinColors.SurfaceCard),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "💌", fontSize = 20.sp)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "等待 Ta 加入",
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "生成或输入 6 位邀请码即可双人同步",
                            style = MaterialTheme.typography.bodySmall,
                            color = TwinColors.InkSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PartnerMetricSlot(
    slot: PartnerSlotSummary,
    accentColor: Color,
    containerColor: Color,
    roleTag: String,
    modifier: Modifier = Modifier
) {
    val isFocusing = slot.activeFocus?.isActive == true
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = containerColor.copy(alpha = 0.55f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(TwinColors.SurfaceCard),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = slot.profile.avatarEmoji, fontSize = 20.sp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = slot.profile.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = accentColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = roleTag,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = accentColor,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isFocusing) {
                            PulsingDot(color = accentColor, size = 7.dp)
                        }
                        Text(
                            text = slot.liveStatusText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            ),
                            color = if (isFocusing) accentColor else TwinColors.InkSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = TwinColors.SurfaceCard.copy(alpha = 0.88f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "个人星光",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = TwinColors.InkSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "${slot.profile.starlightPoints}✨",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.Bold
                        ),
                        color = accentColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricMini(
                    value = "${slot.todayFocusMinutes}m",
                    label = "专注"
                )
                MetricMini(
                    value = "${slot.todayTasksDone}/${slot.todayTasksTotal}",
                    label = "计划"
                )
                MetricMini(
                    value = "🔥${slot.streakDays}天",
                    label = "连续"
                )
            }
        }
    }
}

@Composable
private fun MetricMini(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
            color = TwinColors.InkSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun CouplePairingCard(
    invite: InviteResponse?,
    isBusy: Boolean,
    onGenerateInvite: () -> Unit,
    onBindCode: (String) -> Unit,
    onCopied: () -> Unit
) {
    val context = LocalContext.current
    var inputCode by remember { mutableStateOf("") }

    TwinCard(
        containerColor = TwinColors.SurfaceCard,
        modifier = Modifier.animateContentSize()
    ) {
        Text(
            text = "双人结伴配对",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "和学习搭子或另一半绑定后，就能同步自习室状态、共养能量树与互相轻拍鼓励。",
            style = MaterialTheme.typography.bodySmall,
            color = TwinColors.InkSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = TwinColors.SageContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, TwinColors.SagePrimary.copy(alpha = 0.16f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EnergyTreeCanvas(
                    treeLevel = 1,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "🌱 配对后即可共同领养并培育双人星光树",
                        style = MaterialTheme.typography.labelMedium,
                        color = TwinColors.SagePrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "每一次专注与打卡，都能让树苗一路长成双星守望树并续写守望年轮。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TwinColors.InkSecondary
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))

        if (invite != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = TwinColors.SageContainer.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "我的 6 位邀请码",
                        style = MaterialTheme.typography.labelMedium,
                        color = TwinColors.SagePrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = invite.code.toCharArray().joinToString(" "),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 28.sp,
                            letterSpacing = 2.sp
                        ),
                        color = TwinColors.InkPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatRemainingInvite(invite.expiresAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = TwinColors.InkSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TwinPrimaryButton(
                            text = "复制邀请码",
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("invite_code", invite.code))
                                onCopied()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        TwinSecondaryButton(
                            text = "重新生成",
                            enabled = !isBusy,
                            onClick = onGenerateInvite,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        } else {
            TwinPrimaryButton(
                text = if (isBusy) "生成中…" else "生成我的 6 位邀请码",
                enabled = !isBusy,
                onClick = onGenerateInvite,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = inputCode,
                onValueChange = { next ->
                    if (next.length <= 6) {
                        inputCode = next.uppercase().filter { it.isLetterOrDigit() }
                    }
                },
                placeholder = { Text("输入 Ta 的 6 位邀请码") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            )
            TwinPrimaryButton(
                text = "牵手绑定",
                enabled = !isBusy && inputCode.trim().length == 6,
                containerColor = TwinColors.CoralPartner,
                onClick = { onBindCode(inputCode.trim()) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EnergyTreeCard(
    couple: CoupleSummary,
    isSelfFocusing: Boolean,
    isPartnerFocusing: Boolean,
    levelUpTrigger: Int
) {
    val growthPoints = couple.totalStarlightEarned ?: couple.starlightPoints
    val nextPts = couple.nextLevelPoints.takeIf { it > 0 }
        ?: EnergyTreeProgression.stageForLevel(couple.treeLevel).nextPoints
    val fractionTarget = EnergyTreeProgression.levelProgressFraction(
        treeLevel = couple.treeLevel,
        starlightPoints = growthPoints,
        nextLevelPoints = nextPts
    )
    val animatedFraction by animateFloatAsState(
        targetValue = fractionTarget,
        animationSpec = tween(500),
        label = "treeBar"
    )
    val totalFocusMins = couple.totalTreeFocusMinutes
        .takeIf { it > 0 || (couple.myTreeFocusMinutes + couple.partnerTreeFocusMinutes) == 0 }
        ?: (couple.myTreeFocusMinutes + couple.partnerTreeFocusMinutes)
    val myShare = if (totalFocusMins > 0) {
        (couple.myTreeFocusMinutes.toFloat() / totalFocusMins.toFloat()).coerceIn(0f, 1f)
    } else {
        0.5f
    }

    TwinCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EnergyTreeCanvas(
                treeLevel = couple.treeLevel,
                isFocusing = isSelfFocusing,
                partnerFocusing = isPartnerFocusing,
                levelUpTrigger = levelUpTrigger,
                modifier = Modifier.size(86.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TwinColors.SageContainer
                    ) {
                        Text(
                            text = "Lv.${couple.treeLevel} ${couple.treeStageName}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TwinColors.SagePrimary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TwinColors.AmberContainer
                    ) {
                        Text(
                            text = "🤝 共同池 ${couple.sharedStarlightPoints}✨",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            color = TwinColors.AmberStarlight,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                LinearProgressIndicator(
                    progress = { animatedFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = TwinColors.SagePrimary,
                    trackColor = TwinColors.SurfaceMuted,
                    strokeCap = StrokeCap.Round,
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )

                Spacer(modifier = Modifier.height(6.dp))

                val coStudyHint = if (couple.todayCoStudyMinutes > 0) {
                    " · 同频 ${couple.todayCoStudyMinutes}m"
                } else {
                    ""
                }
                Text(
                    text = "成长值 $growthPoints/$nextPts · 今日 ${couple.todayCombinedMinutes}m$coStudyHint",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    color = TwinColors.InkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (couple.coStudyBonusUnlocked) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TwinTag(text = "同频首学 +20✨ 已入池", tone = TwinTone.Starlight)
                }
            }
        }

        // Full-width dual-partner focus contribution bar (360dp @ 1.3x safe)
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "我专注 ${couple.myTreeFocusMinutes}m",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Medium
                ),
                color = TwinColors.SagePrimary
            )
            Text(
                text = "Ta 专注 ${couple.partnerTreeFocusMinutes}m",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Medium
                ),
                color = TwinColors.CoralPartner
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(TwinColors.SurfaceMuted)
        ) {
            if (totalFocusMins > 0) {
                if (myShare > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(myShare.coerceAtLeast(0.01f))
                            .height(6.dp)
                            .background(TwinColors.SagePrimary)
                    )
                }
                val partnerShare = 1f - myShare
                if (partnerShare > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(partnerShare.coerceAtLeast(0.01f))
                            .height(6.dp)
                            .background(TwinColors.CoralPartner)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanTaskCard(
    task: PlanTask,
    isPaired: Boolean,
    canToggle: Boolean,
    canManage: Boolean,
    activeFocusPlanId: String? = null,
    activeFocusPaused: Boolean = false,
    haptics: TwinHapticPerformer,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onStartFocus: () -> Unit
) {
    var confirmDelete by rememberSaveable(task.id) { mutableStateOf(false) }
    var menuExpanded by remember(task.id) { mutableStateOf(false) }
    val checked = if (canToggle) task.myCompleted else task.partnerCompleted
    val isActiveFocusPlan = !activeFocusPlanId.isNullOrBlank() && task.id == activeFocusPlanId
    val focusedMinutes = if (canToggle) task.myFocusedMinutes else task.partnerFocusedMinutes
    val animatorsEnabled = !LocalInspectionMode.current && ValueAnimator.areAnimatorsEnabled()
    val checkScale = remember { Animatable(1f) }
    var previousChecked by remember(task.id) { mutableStateOf(checked) }
    LaunchedEffect(checked) {
        if (checked != previousChecked) {
            previousChecked = checked
            if (animatorsEnabled) {
                checkScale.snapTo(0.84f)
                checkScale.animateTo(
                    targetValue = 1.15f,
                    animationSpec = tween(durationMillis = 110)
                )
                checkScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                )
            }
        }
    }

    val cardBg = when {
        isActiveFocusPlan && !activeFocusPaused -> TwinColors.SageContainer.copy(alpha = 0.42f)
        isActiveFocusPlan && activeFocusPaused -> TwinColors.AmberContainer.copy(alpha = 0.50f)
        checked && !task.isShared -> TwinColors.SurfaceCard.copy(alpha = 0.80f)
        else -> TwinColors.SurfaceCard
    }
    val cardBorder = when {
        isActiveFocusPlan && !activeFocusPaused -> TwinColors.SagePrimary.copy(alpha = 0.45f)
        isActiveFocusPlan && activeFocusPaused -> TwinColors.AmberStarlight.copy(alpha = 0.45f)
        else -> TwinColors.BorderSubtle
    }

    val focusProgressText = when {
        task.isFreeTimer && focusedMinutes > 0 -> "自由计时 · 已专注 $focusedMinutes 分钟"
        task.isFreeTimer -> "自由计时"
        focusedMinutes > 0 -> "已专注 $focusedMinutes/${task.targetMinutes} 分钟"
        else -> "目标 ${task.targetMinutes} 分钟"
    }
    val targetMet = !task.isFreeTimer && task.targetMinutes > 0 && focusedMinutes >= task.targetMinutes

    TwinCard(
        modifier = modifier,
        containerColor = cardBg,
        borderColor = cardBorder,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        onClick = if (canManage) onEdit else null
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .then(if (canToggle) Modifier.clickable(onClick = onToggle) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .graphicsLayer {
                            scaleX = checkScale.value
                            scaleY = checkScale.value
                        }
                        .clip(CircleShape)
                        .background(
                            when {
                                checked -> TwinColors.SagePrimary
                                canToggle -> TwinColors.SurfaceMuted
                                else -> TwinColors.SurfaceMuted.copy(alpha = 0.5f)
                            }
                        )
                        .border(
                            width = 1.5.dp,
                            color = if (checked) TwinColors.SagePrimary else TwinColors.BorderStrong,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (checked) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "已完成",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        textDecoration = if (checked && !task.isShared) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (checked && !task.isShared) TwinColors.InkSecondary else TwinColors.InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(5.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (task.isShared) TwinColors.CoralContainer else TwinColors.SageContainer
                    ) {
                        Text(
                            text = if (task.isShared) "共同约定" else task.category,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = if (task.isShared) TwinColors.CoralPartner else TwinColors.SagePrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (task.isShared) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = TwinColors.SurfaceMuted
                        ) {
                            Text(
                                text = task.category,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = TwinColors.InkSecondary,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = focusProgressText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = if (focusedMinutes > 0) FontWeight.Medium else FontWeight.Normal
                        ),
                        color = if (targetMet || (task.isFreeTimer && focusedMinutes > 0)) {
                            TwinColors.SagePrimary
                        } else {
                            TwinColors.InkSecondary
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (task.isShared && isPaired) {
                        DualCompletionIndicators(
                            myDone = task.myCompleted,
                            partnerDone = task.partnerCompleted
                        )
                    }
                }

                if (!task.isFreeTimer && focusedMinutes > 0) {
                    Spacer(modifier = Modifier.height(6.dp))
                    val ratio = (focusedMinutes.toFloat() / task.targetMinutes.coerceAtLeast(1).toFloat())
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

                if (task.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = task.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = TwinColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (isActiveFocusPlan) {
                    val pillBg = if (activeFocusPaused) TwinColors.AmberContainer else TwinColors.SageContainer
                    val pillFg = if (activeFocusPaused) TwinColors.AmberStarlight else TwinColors.SagePrimary
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = pillBg,
                        border = BorderStroke(1.dp, pillFg.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onStartFocus)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (activeFocusPaused) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(pillFg)
                                )
                            } else {
                                PulsingDot(color = pillFg, size = 6.dp)
                            }
                            Text(
                                text = if (activeFocusPaused) "已暂停" else "专注中",
                                style = MaterialTheme.typography.labelMedium,
                                color = pillFg,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                } else if (canToggle && !task.myCompleted) {
                    Surface(
                        shape = CircleShape,
                        color = TwinColors.SageContainer,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onStartFocus)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "带入自习室专注",
                                tint = TwinColors.SagePrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (canManage) {
                    Box {
                        IconButton(
                            onClick = {
                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                menuExpanded = true
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = "更多操作",
                                tint = TwinColors.InkSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = TwinColors.SurfaceCard
                        ) {
                            DropdownMenuItem(
                                text = { Text("编辑计划", color = TwinColors.InkPrimary) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = null,
                                        tint = TwinColors.InkSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onEdit()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("删除计划", color = TwinColors.ErrorRed) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = TwinColors.ErrorRed,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                    confirmDelete = true
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = TwinColors.BgCanvas,
            title = { Text("删除「${task.title}」？") },
            text = { Text(if (task.isShared) "双方的计划和这项计划的打卡记录都会删除。" else "这项计划及其打卡记录都会删除。") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text("删除计划", color = TwinColors.ErrorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    haptics.perform(TwinHapticEvent.TAP_LIGHT)
                    confirmDelete = false
                }) {
                    Text("保留计划", color = TwinColors.SagePrimary)
                }
            }
        )
    }
}

@Composable
private fun DualCompletionIndicators(
    myDone: Boolean,
    partnerDone: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (myDone) TwinColors.SagePrimary else TwinColors.BorderSubtle)
        )
        Text(
            text = "我",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
            color = TwinColors.InkSecondary,
            maxLines = 1,
            softWrap = false
        )
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (partnerDone) TwinColors.CoralPartner else TwinColors.BorderSubtle)
        )
        Text(
            text = "Ta",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
            color = TwinColors.InkSecondary,
            maxLines = 1,
            softWrap = false
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanEditorSheetContent(
    editingTask: PlanTask?,
    isPaired: Boolean,
    defaultShared: Boolean,
    saving: Boolean,
    haptics: TwinHapticPerformer,
    onDismiss: () -> Unit,
    onSubmitCreate: (title: String, category: String, scope: String, targetMinutes: Int, requestKey: String, note: String, timerMode: String) -> Unit,
    onSubmitEdit: (planId: String, title: String, category: String, targetMinutes: Int, note: String, timerMode: String, previousTimerMode: String) -> Unit
) {
    val isEditing = editingTask != null
    val initialTimerMode = editingTask?.timerMode ?: "pomodoro"
    var title by rememberSaveable(editingTask?.id) { mutableStateOf(editingTask?.title ?: "") }
    var category by rememberSaveable(editingTask?.id) { mutableStateOf(editingTask?.category ?: "专业课") }
    var planScope by rememberSaveable(editingTask?.id) {
        mutableStateOf(editingTask?.scope ?: if (isPaired && defaultShared) "shared" else "personal")
    }
    var timerMode by rememberSaveable(editingTask?.id) { mutableStateOf(initialTimerMode) }
    var targetMinutes by rememberSaveable(editingTask?.id) {
        mutableIntStateOf(editingTask?.targetMinutes?.takeIf { it >= 5 } ?: 45)
    }
    var customMinutesText by rememberSaveable(editingTask?.id) {
        mutableStateOf((editingTask?.targetMinutes?.takeIf { it >= 5 } ?: 45).toString())
    }
    var note by rememberSaveable(editingTask?.id) { mutableStateOf(editingTask?.note ?: "") }
    val requestKey = rememberSaveable(title, category, planScope, timerMode, targetMinutes, note) {
        java.util.UUID.randomUUID().toString()
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun updateTargetMinutes(next: Int) {
        val clamped = next.coerceIn(5, 480)
        targetMinutes = clamped
        customMinutesText = clamped.toString()
        errorMsg = null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            text = if (isEditing) "编辑学习计划" else "新建学习计划",
            style = MaterialTheme.typography.headlineMedium
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (errorMsg != null) {
            TwinErrorBanner(message = errorMsg!!)
            Spacer(modifier = Modifier.height(10.dp))
        }

        OutlinedTextField(
            value = title,
            onValueChange = { if (it.length <= 60) title = it },
            label = { Text("计划标题（如：高数真题一套）") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(14.dp))
        Text(text = "分类标签", style = MaterialTheme.typography.labelMedium)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            (TwinConstants.PLAN_CATEGORIES + category).distinct().forEach { cat ->
                val selected = category == cat
                FilterChip(
                    selected = selected,
                    onClick = {
                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                        category = cat
                    },
                    label = { Text(cat) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TwinColors.SageContainer,
                        selectedLabelColor = TwinColors.SagePrimary
                    )
                )
            }
        }

        if (!isEditing) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(text = "计划类型", style = MaterialTheme.typography.labelMedium)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = planScope == "personal",
                    onClick = {
                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                        planScope = "personal"
                    },
                    label = { Text("个人计划") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TwinColors.SageContainer,
                        selectedLabelColor = TwinColors.SagePrimary
                    )
                )
                FilterChip(
                    selected = planScope == "shared",
                    enabled = isPaired,
                    onClick = {
                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                        planScope = "shared"
                    },
                    label = { Text(if (isPaired) "双人共同约定" else "双人共同约定（需先配对）") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TwinColors.CoralContainer,
                        selectedLabelColor = TwinColors.CoralPartner
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(text = "计时方式", style = MaterialTheme.typography.labelMedium)
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(TwinColors.SurfaceMuted)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("pomodoro" to "番茄倒计时", "free" to "自由计时").forEach { (modeKey, modeLabel) ->
                val selected = timerMode == modeKey
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            if (timerMode != modeKey) {
                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                timerMode = modeKey
                                errorMsg = null
                            }
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) TwinColors.SurfaceCard else Color.Transparent,
                    border = if (selected) BorderStroke(1.dp, TwinColors.BorderSubtle) else null
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = modeLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) {
                                if (modeKey == "free") TwinColors.AmberStarlight else TwinColors.SagePrimary
                            } else {
                                TwinColors.InkSecondary
                            },
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        if (timerMode == "free") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TwinColors.AmberContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, TwinColors.AmberStarlight.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "自由正计时 · 不设固定时长，带入自习室自动进入自由计时",
                    style = MaterialTheme.typography.bodySmall,
                    color = TwinColors.AmberStarlight,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        } else {
            Text(
                text = "目标专注时长（5～480 分钟）",
                style = MaterialTheme.typography.labelMedium
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (targetMinutes > 5) TwinColors.SurfaceCard else TwinColors.SurfaceMuted,
                    border = BorderStroke(1.dp, TwinColors.BorderSubtle),
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = targetMinutes > 5) {
                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                            updateTargetMinutes(targetMinutes - 5)
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "减少 5 分钟",
                            tint = if (targetMinutes > 5) TwinColors.InkPrimary else TwinColors.InkDisabled,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "5m",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (targetMinutes > 5) TwinColors.InkPrimary else TwinColors.InkDisabled,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                OutlinedTextField(
                    value = customMinutesText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(3)
                        customMinutesText = digits
                        val parsed = digits.toIntOrNull()
                        if (parsed != null && parsed in 5..480) {
                            targetMinutes = parsed
                            errorMsg = null
                        }
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        textAlign = TextAlign.Center,
                        fontFeatureSettings = "tnum"
                    ),
                    suffix = {
                        Text(
                            text = "分钟",
                            style = MaterialTheme.typography.bodySmall,
                            color = TwinColors.InkSecondary
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (targetMinutes < 480) TwinColors.SurfaceCard else TwinColors.SurfaceMuted,
                    border = BorderStroke(1.dp, TwinColors.BorderSubtle),
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = targetMinutes < 480) {
                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                            updateTargetMinutes(targetMinutes + 5)
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "增加 5 分钟",
                            tint = if (targetMinutes < 480) TwinColors.InkPrimary else TwinColors.InkDisabled,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "5m",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (targetMinutes < 480) TwinColors.InkPrimary else TwinColors.InkDisabled,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TwinConstants.PLAN_TARGET_PRESETS.forEach { mins ->
                    val selected = targetMinutes == mins && customMinutesText.toIntOrNull() == mins
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                            updateTargetMinutes(mins)
                        },
                        label = { Text("${mins}m", maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TwinColors.AmberContainer,
                            selectedLabelColor = TwinColors.AmberStarlight
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = note,
            onValueChange = { if (it.length <= 200) note = it },
            label = { Text("备注（选填，如：重点复盘错题）") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TwinSecondaryButton(
                text = "取消",
                onClick = {
                    haptics.perform(TwinHapticEvent.TAP_LIGHT)
                    onDismiss()
                },
                modifier = Modifier.weight(1f)
            )
            TwinPrimaryButton(
                text = when {
                    saving -> "保存中…"
                    isEditing -> "保存修改"
                    else -> "保存计划"
                },
                enabled = !saving,
                onClick = {
                    val trimmed = title.trim()
                    val parsedMinutes = customMinutesText.toIntOrNull()
                    if (trimmed.isEmpty()) {
                        haptics.perform(TwinHapticEvent.WARNING_REJECT)
                        errorMsg = "请先输入计划标题"
                    } else if (timerMode == "pomodoro" && (parsedMinutes == null || parsedMinutes !in 5..480)) {
                        haptics.perform(TwinHapticEvent.WARNING_REJECT)
                        errorMsg = "目标时长需在 5～480 分钟之间"
                    } else if (editingTask != null) {
                        haptics.perform(TwinHapticEvent.TASK_CHECK)
                        val resolvedMinutes = if (timerMode == "free") 0 else parsedMinutes!!
                        onSubmitEdit(editingTask.id, trimmed, category, resolvedMinutes, note.trim(), timerMode, initialTimerMode)
                    } else {
                        haptics.perform(TwinHapticEvent.TASK_CHECK)
                        val resolvedMinutes = if (timerMode == "free") 0 else parsedMinutes!!
                        onSubmitCreate(trimmed, category, planScope, resolvedMinutes, requestKey, note.trim(), timerMode)
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
    }
}

private fun sampleHomeUiState(paired: Boolean = true): AppUiState {
    val me = PartnerSlotSummary(
        profile = UserProfile("u1", "alice", "小绿", "🦊", "上岸", 120, if (paired) "c1" else null, starlightPoints = 320, totalStarlightEarned = 560),
        todayFocusMinutes = 45,
        todayTasksDone = 2,
        todayTasksTotal = 3,
        streakDays = 7,
        activeFocus = if (paired) FocusSession("s1", "u1", "c1", "p2", "背诵 50 个核心单词", "pomodoro", 25, "running", 0.0, 0.0, 0, 600, null, 0, "") else null,
        liveStatusText = if (paired) "专注高数中" else "休息中"
    )
    val partner = if (paired) {
        PartnerSlotSummary(
            profile = UserProfile("u2", "bob", "小橘", "🐰", "坚持", 120, "c1", starlightPoints = 285, totalStarlightEarned = 490),
            todayFocusMinutes = 50,
            todayTasksDone = 1,
            todayTasksTotal = 2,
            streakDays = 5,
            activeFocus = null,
            liveStatusText = "休息中"
        )
    } else null
    val couple = if (paired) {
        CoupleSummary(
            id = "c1",
            starlightPoints = 195,
            treeLevel = 3,
            treeStageName = "向阳枝桠",
            nextLevelPoints = 5000,
            pairedDays = 14,
            todayCombinedMinutes = 95,
            coStudyBonusUnlocked = true,
            totalStarlightEarned = 2420,
            currentStageMinPoints = 1500,
            pointsToNextLevel = 2580,
            myTreeFocusMinutes = 1240,
            partnerTreeFocusMinutes = 980,
            totalTreeFocusMinutes = 2220,
            sharedStarlightPoints = 195,
            myStarlightPoints = 320,
            partnerStarlightPoints = 285,
            todayCoStudyMinutes = 35
        )
    } else null
    val tasks = listOf(
        PlanTask("p1", if (paired) "c1" else null, "u1", if (paired) "shared" else "personal", "高数真题一套", "专业课", 45, "2026-12-05", "重点复盘错题", true, false, 1.0, "pomodoro", myFocusedMinutes = 45, partnerFocusedMinutes = 25),
        PlanTask("p2", null, "u1", "personal", "背诵 50 个核心单词", "英语", 25, "2026-12-05", "", false, false, 2.0, "pomodoro", myFocusedMinutes = 15),
        PlanTask("p3", null, "u1", "personal", "英文原著泛读", "阅读", 0, "2026-12-05", "", false, false, 3.0, "free", myFocusedMinutes = 20)
    )
    return AppUiState(
        isAuthenticated = true,
        overview = CoupleOverview("2026-12-05", me, partner, couple, emptyList(), null),
        plans = PlansResponse("2026-12-05", tasks.filter { !it.isShared }, emptyList(), tasks.filter { it.isShared })
    )
}

@Preview(name = "360dp_1x", widthDp = 360, fontScale = 1.0f, showBackground = true)
@Composable
private fun HomeDashboardPreview1x() {
    TwinStudyTheme {
        HomeDashboardContent(uiState = sampleHomeUiState(paired = true))
    }
}

@Preview(name = "360dp_1_3x", widthDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun HomeDashboardPreview1_3x() {
    TwinStudyTheme {
        HomeDashboardContent(uiState = sampleHomeUiState(paired = true))
    }
}

@Preview(name = "360dp_1_3x_unpaired", widthDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun HomeDashboardUnpairedPreview() {
    TwinStudyTheme {
        HomeDashboardContent(uiState = sampleHomeUiState(paired = false))
    }
}
