package top.tiantaishiju.twinstudy.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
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
import top.tiantaishiju.twinstudy.data.InviteResponse
import top.tiantaishiju.twinstudy.data.NudgeItem
import top.tiantaishiju.twinstudy.data.PartnerSlotSummary
import top.tiantaishiju.twinstudy.data.PlanFilter
import top.tiantaishiju.twinstudy.data.PlanFiltering
import top.tiantaishiju.twinstudy.data.PlanTask
import top.tiantaishiju.twinstudy.data.StudyRepository
import top.tiantaishiju.twinstudy.data.TwinConstants
import top.tiantaishiju.twinstudy.ui.components.EnergyTreeCanvas
import top.tiantaishiju.twinstudy.ui.components.PulsingDot
import top.tiantaishiju.twinstudy.ui.components.TwinAlertDialog
import top.tiantaishiju.twinstudy.ui.components.TwinAvatar
import top.tiantaishiju.twinstudy.ui.components.TwinBottomSheet
import top.tiantaishiju.twinstudy.ui.components.TwinCard
import top.tiantaishiju.twinstudy.ui.components.TwinChip
import top.tiantaishiju.twinstudy.ui.components.TwinDivider
import top.tiantaishiju.twinstudy.ui.components.TwinEmptyState
import top.tiantaishiju.twinstudy.ui.components.TwinErrorBanner
import top.tiantaishiju.twinstudy.ui.components.TwinIconButton
import top.tiantaishiju.twinstudy.ui.components.TwinLoadingCard
import top.tiantaishiju.twinstudy.ui.components.TwinOverline
import top.tiantaishiju.twinstudy.ui.components.TwinPrimaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinProgressBar
import top.tiantaishiju.twinstudy.ui.components.TwinSecondaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinSectionHeader
import top.tiantaishiju.twinstudy.ui.components.TwinSegmentedControl
import top.tiantaishiju.twinstudy.ui.components.TwinSheetHeader
import top.tiantaishiju.twinstudy.ui.components.TwinTag
import top.tiantaishiju.twinstudy.ui.components.TwinTextButton
import top.tiantaishiju.twinstudy.ui.components.TwinTextField
import top.tiantaishiju.twinstudy.ui.components.TwinTone
import top.tiantaishiju.twinstudy.ui.components.TwinTopBar
import top.tiantaishiju.twinstudy.ui.components.formatFriendlyEpoch
import top.tiantaishiju.twinstudy.ui.components.formatOverlineDate
import top.tiantaishiju.twinstudy.ui.components.formatRemainingInvite
import top.tiantaishiju.twinstudy.ui.theme.TwinColors
import top.tiantaishiju.twinstudy.ui.theme.TwinMotion
import top.tiantaishiju.twinstudy.ui.theme.TwinShapes
import top.tiantaishiju.twinstudy.ui.theme.TwinSpace
import java.time.LocalTime
import java.time.ZoneId

private fun PlanFilter.shortLabel(): String = when (this) {
    PlanFilter.ALL -> "全部"
    PlanFilter.SHARED -> "共同"
    PlanFilter.MINE -> "我的"
    PlanFilter.PARTNER -> "Ta 的"
}

private fun greetingFor(now: LocalTime = LocalTime.now(ZoneId.of("Asia/Shanghai"))): String = when (now.hour) {
    in 5..10 -> "早上好"
    in 11..12 -> "中午好"
    in 13..17 -> "下午好"
    in 18..22 -> "晚上好"
    else -> "夜深了"
}

@Composable
fun HomeDashboardScreen(
    uiState: AppUiState,
    repository: StudyRepository,
    openPairing: Boolean,
    onPairingOpened: () -> Unit,
    onJumpToFocus: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var showCreatePlanSheet by rememberSaveable { mutableStateOf(false) }
    var editingPlan by remember { mutableStateOf<PlanTask?>(null) }
    var pairingExpanded by rememberSaveable { mutableStateOf(false) }

    val listState = rememberLazyListState()
    LaunchedEffect(openPairing, uiState.overview) {
        if (openPairing && uiState.overview != null) {
            pairingExpanded = true
            listState.scrollToItem(0)
            onPairingOpened()
        }
    }

    // 停留在首页且处于前台时，每 10 秒同步一次概览。
    LaunchedEffect(uiState.isAuthenticated, lifecycleOwner) {
        if (!uiState.isAuthenticated) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                repository.refreshOverviewAndPlans(showSpinner = uiState.overview == null)
                delay(10_000L)
            }
        }
    }

    val overview = uiState.overview
    val myUserId = overview?.me?.profile?.id.orEmpty()
    val isPaired = overview?.couple != null
    val filteredTasks = remember(uiState.plans, myUserId, uiState.selectedPlanFilter) {
        PlanFiltering.filterTasks(uiState.plans, myUserId, uiState.selectedPlanFilter)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TwinColors.BgCanvas)
    ) {
        val overline = buildString {
            append(formatOverlineDate())
            if (overview?.couple != null) append(" · 共学第 ${overview.couple.pairedDays} 天")
        }
        val myName = overview?.me?.profile?.displayName.orEmpty()
        TwinTopBar(
            overline = overline,
            title = if (myName.isNotBlank()) "${greetingFor()}，$myName" else greetingFor(),
            trailing = {
                TwinIconButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "刷新进度",
                    tint = TwinColors.InkTertiary,
                    onClick = { scope.launch { repository.refreshOverviewAndPlans(showSpinner = false) } }
                )
            }
        )

        LazyColumn(
            state = listState,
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
            if (!uiState.dashboardError.isNullOrBlank()) {
                item(key = "error") {
                    TwinErrorBanner(
                        message = uiState.dashboardError,
                        onRetry = { scope.launch { repository.refreshOverviewAndPlans(showSpinner = true) } }
                    )
                }
            }

            if (uiState.isLoadingDashboard && overview == null) {
                item(key = "loading") { TwinLoadingCard() }
            }

            val latestUnread = overview?.unreadNudges?.firstOrNull()
            item(key = "unread_banner") {
                AnimatedVisibility(
                    visible = latestUnread != null,
                    enter = fadeIn(TwinMotion.standard()) + expandVertically(TwinMotion.standard()),
                    exit = fadeOut(TwinMotion.exit()) + shrinkVertically(TwinMotion.exit())
                ) {
                    if (latestUnread != null) {
                        UnreadNudgeCard(
                            nudge = latestUnread,
                            unreadCount = overview.unreadNudges.size,
                            onAck = { reply -> scope.launch { repository.ackNudge(latestUnread.id, reply) } }
                        )
                    }
                }
            }

            if (overview != null) {
                item(key = "hero") {
                    if (overview.partner != null) {
                        DualTodayCard(overview)
                    } else {
                        SoloTodayCard(overview.me)
                    }
                }

                if (overview.couple == null) {
                    item(key = "pairing") {
                        PairingEntry(
                            expanded = pairingExpanded,
                            onToggle = { pairingExpanded = !pairingExpanded },
                            invite = uiState.activeInvite,
                            isBusy = uiState.isPairingBusy,
                            onGenerateInvite = { scope.launch { repository.generateInviteCode() } },
                            onBindCode = { code -> scope.launch { repository.bindPartnerCode(code) } },
                            onCopied = { repository.showSnackbar("邀请码已复制，发给 Ta 吧") }
                        )
                    }
                } else {
                    item(key = "tree") { EnergyTreeCard(couple = overview.couple) }
                }
            }

            item(key = "plans_header") {
                val doneCount = overview?.me?.todayTasksDone ?: 0
                val myTotal = overview?.me?.todayTasksTotal ?: 0
                Column(modifier = Modifier.padding(top = TwinSpace.lg)) {
                    TwinSectionHeader(
                        title = "今日计划",
                        caption = if (myTotal > 0) "已完成 $doneCount / $myTotal" else null,
                        actionLabel = "新建",
                        actionIcon = Icons.Rounded.Add,
                        onAction = { showCreatePlanSheet = true }
                    )
                    Spacer(Modifier.height(TwinSpace.xs))
                    val filters = PlanFilter.entries.filter { isPaired || it == PlanFilter.ALL || it == PlanFilter.MINE }
                    TwinSegmentedControl(
                        options = filters.map { it.shortLabel() },
                        selectedIndex = filters.indexOf(uiState.selectedPlanFilter).coerceAtLeast(0),
                        onSelect = { index -> repository.setPlanFilter(filters[index]) }
                    )
                }
            }

            if (filteredTasks.isEmpty() && overview != null) {
                item(key = "plans_empty") {
                    val emptyMsg = when (uiState.selectedPlanFilter) {
                        PlanFilter.PARTNER -> "Ta 今天还没有公开个人计划。"
                        PlanFilter.SHARED -> "还没有共同约定，定一个一起完成的小目标。"
                        else -> "从一个 25 分钟的小目标开始。"
                    }
                    TwinEmptyState(
                        emoji = "",
                        title = "今天还没有计划",
                        description = emptyMsg,
                        actionLabel = if (uiState.selectedPlanFilter != PlanFilter.PARTNER) "添加计划" else null,
                        onAction = if (uiState.selectedPlanFilter != PlanFilter.PARTNER) {
                            { showCreatePlanSheet = true }
                        } else null
                    )
                }
            } else {
                items(filteredTasks, key = { it.id }) { task ->
                    val canToggle = task.isShared || task.creatorId == myUserId
                    val canManage = task.creatorId == myUserId || task.isShared
                    PlanTaskCard(
                        task = task,
                        isPaired = isPaired,
                        canToggle = canToggle,
                        canManage = canManage,
                        onToggle = { scope.launch { repository.togglePlan(task) } },
                        onEdit = { editingPlan = task },
                        onDelete = { scope.launch { repository.deletePlan(task) } },
                        onStartFocus = { onJumpToFocus(task.id) },
                        modifier = Modifier.animateItem(
                            fadeInSpec = TwinMotion.standard(),
                            placementSpec = TwinMotion.standard(),
                            fadeOutSpec = TwinMotion.exit()
                        )
                    )
                }
            }
        }
    }

    if (showCreatePlanSheet || editingPlan != null) {
        val targetEdit = editingPlan
        TwinBottomSheet(
            onDismissRequest = {
                showCreatePlanSheet = false
                editingPlan = null
            }
        ) {
            PlanEditorSheetContent(
                editingTask = targetEdit,
                isPaired = isPaired,
                defaultShared = uiState.selectedPlanFilter == PlanFilter.SHARED,
                saving = uiState.isSavingPlan,
                onDismiss = {
                    showCreatePlanSheet = false
                    editingPlan = null
                },
                onSubmitCreate = { title, category, planScope, targetMinutes, requestKey, note ->
                    scope.launch {
                        val res = repository.createPlan(title, category, planScope, targetMinutes, requestKey, note)
                        if (res.isSuccess) {
                            if (uiState.selectedPlanFilter != PlanFilter.ALL) {
                                repository.setPlanFilter(if (planScope == "shared") PlanFilter.SHARED else PlanFilter.MINE)
                            }
                            showCreatePlanSheet = false
                        }
                    }
                },
                onSubmitEdit = { planId, title, category, targetMinutes, note ->
                    scope.launch {
                        val res = repository.updatePlan(planId, title, category, targetMinutes, note)
                        if (res.isSuccess) editingPlan = null
                    }
                }
            )
        }
    }
}

/* ------------------------------------------------------------------------------------------
 * 未读轻拍
 * ---------------------------------------------------------------------------------------- */

@Composable
private fun UnreadNudgeCard(
    nudge: NudgeItem,
    unreadCount: Int,
    onAck: (String?) -> Unit
) {
    TwinCard(
        containerColor = TwinColors.CoralContainer,
        borderColor = Color.Transparent,
        contentPadding = PaddingValues(start = TwinSpace.md, end = TwinSpace.md, top = TwinSpace.md, bottom = TwinSpace.xs)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            TwinAvatar(emoji = nudge.senderAvatar, size = 36.dp, containerColor = TwinColors.SurfaceCard)
            Spacer(Modifier.width(TwinSpace.sm))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = nudge.senderName.ifBlank { "Ta" },
                        style = MaterialTheme.typography.titleSmall,
                        color = TwinColors.CoralPartner,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    val meta = buildString {
                        val ts = formatFriendlyEpoch(nudge.createdAt)
                        if (ts.isNotBlank()) append(" · $ts")
                        if (unreadCount > 1) append(" · 还有 ${unreadCount - 1} 条")
                    }
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = TwinColors.InkTertiary,
                            maxLines = 1
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = nudge.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TwinColors.InkPrimary
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.offset(x = (-12).dp),
                    horizontalArrangement = Arrangement.spacedBy(TwinSpace.xxs)
                ) {
                    TwinTextButton(
                        text = "收到",
                        onClick = { onAck("收到 💪") },
                        color = TwinColors.InkSecondary
                    )
                    TwinTextButton(
                        text = "回拍一下",
                        onClick = { onAck("回拍一下，一起加油 ✨") },
                        color = TwinColors.CoralPartner
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------------------------------
 * 今日概览
 * ---------------------------------------------------------------------------------------- */

@Composable
private fun DualTodayCard(overview: CoupleOverview) {
    val partner = overview.partner ?: return
    TwinCard(contentPadding = PaddingValues(vertical = TwinSpace.lg)) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            PersonTodayColumn(
                slot = overview.me,
                roleTag = "我",
                accent = TwinColors.SagePrimary,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = TwinSpace.lg)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(TwinColors.BorderSubtle)
            )
            PersonTodayColumn(
                slot = partner,
                roleTag = "Ta",
                accent = TwinColors.CoralPartner,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = TwinSpace.lg)
            )
        }
    }
}

@Composable
private fun PersonTodayColumn(
    slot: PartnerSlotSummary,
    roleTag: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val isFocusing = slot.activeFocus?.isActive == true
    val target = slot.profile.dailyTargetMinutes.coerceAtLeast(1)
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TwinAvatar(emoji = slot.profile.avatarEmoji, size = 28.dp)
            Spacer(Modifier.width(TwinSpace.xs))
            Text(
                text = slot.profile.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = TwinColors.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = roleTag,
                style = MaterialTheme.typography.labelMedium,
                color = accent
            )
        }
        Spacer(Modifier.height(TwinSpace.md))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = slot.todayFocusMinutes.toString(),
                style = MaterialTheme.typography.displaySmall,
                color = TwinColors.InkPrimary,
                maxLines = 1,
                softWrap = false
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "分钟",
                style = MaterialTheme.typography.bodySmall,
                color = TwinColors.InkTertiary,
                modifier = Modifier.padding(bottom = 6.dp),
                maxLines = 1,
                softWrap = false
            )
        }
        Spacer(Modifier.height(TwinSpace.xs))
        TwinProgressBar(
            progress = slot.todayFocusMinutes.toFloat() / target,
            color = accent,
            height = 3.dp
        )
        Spacer(Modifier.height(TwinSpace.sm))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isFocusing) {
                PulsingDot(color = accent, size = 6.dp)
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = slot.liveStatusText,
                style = MaterialTheme.typography.bodySmall,
                color = if (isFocusing) accent else TwinColors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(2.dp))
        if (LocalDensity.current.fontScale > 1.1f) {
            Text(
                text = "计划 ${slot.todayTasksDone}/${slot.todayTasksTotal}",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = TwinColors.InkTertiary,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "连续 ${slot.streakDays} 天",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = TwinColors.InkTertiary,
                maxLines = 1,
                softWrap = false
            )
        } else {
            Text(
                text = "计划 ${slot.todayTasksDone}/${slot.todayTasksTotal}   连续 ${slot.streakDays} 天",
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = TwinColors.InkTertiary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun SoloTodayCard(me: PartnerSlotSummary) {
    val target = me.profile.dailyTargetMinutes.coerceAtLeast(1)
    TwinCard {
        TwinOverline("今日专注")
        Spacer(Modifier.height(TwinSpace.xs))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = me.todayFocusMinutes.toString(),
                style = MaterialTheme.typography.displayMedium,
                color = TwinColors.InkPrimary
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "/ $target 分钟",
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = TwinColors.InkTertiary,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        Spacer(Modifier.height(TwinSpace.sm))
        TwinProgressBar(progress = me.todayFocusMinutes.toFloat() / target)
        Spacer(Modifier.height(TwinSpace.md))
        Row(horizontalArrangement = Arrangement.spacedBy(TwinSpace.xl)) {
            MiniFigure(label = "计划", value = "${me.todayTasksDone}/${me.todayTasksTotal}")
            MiniFigure(label = "连续", value = "${me.streakDays} 天")
        }
    }
}

@Composable
private fun MiniFigure(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TwinColors.InkTertiary)
        Spacer(Modifier.width(6.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            color = TwinColors.InkPrimary
        )
    }
}

/* ------------------------------------------------------------------------------------------
 * 配对
 * ---------------------------------------------------------------------------------------- */

@Composable
private fun PairingEntry(
    expanded: Boolean,
    onToggle: () -> Unit,
    invite: InviteResponse?,
    isBusy: Boolean,
    onGenerateInvite: () -> Unit,
    onBindCode: (String) -> Unit,
    onCopied: () -> Unit
) {
    TwinCard(
        modifier = Modifier.animateContentSize(TwinMotion.standard()),
        contentPadding = PaddingValues(0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .semantics { stateDescription = if (expanded) "已展开" else "已收起" }
                .padding(horizontal = TwinSpace.card, vertical = TwinSpace.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(TwinColors.CoralContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PersonAdd,
                    contentDescription = null,
                    tint = TwinColors.CoralPartner,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.width(TwinSpace.md))
            Column(modifier = Modifier.weight(1f)) {
                Text("邀请伙伴一起学", style = MaterialTheme.typography.titleMedium, color = TwinColors.InkPrimary)
                Spacer(Modifier.height(2.dp))
                Text(
                    "绑定后同步自习室、共养能量树、互相轻拍",
                    style = MaterialTheme.typography.bodySmall,
                    color = TwinColors.InkTertiary
                )
            }
            val rotation by animateFloatAsState(
                if (expanded) 90f else 0f, TwinMotion.standard(), label = "pairChevron"
            )
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = TwinColors.InkTertiary,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(rotation)
            )
        }
        if (expanded) {
            TwinDivider(modifier = Modifier.padding(horizontal = TwinSpace.card))
            PairingContent(
                invite = invite,
                isBusy = isBusy,
                onGenerateInvite = onGenerateInvite,
                onBindCode = onBindCode,
                onCopied = onCopied
            )
        }
    }
}

@Composable
private fun PairingContent(
    invite: InviteResponse?,
    isBusy: Boolean,
    onGenerateInvite: () -> Unit,
    onBindCode: (String) -> Unit,
    onCopied: () -> Unit
) {
    val context = LocalContext.current
    var inputCode by remember { mutableStateOf("") }

    Column(modifier = Modifier.padding(TwinSpace.card)) {
        TwinOverline("我的邀请码")
        Spacer(Modifier.height(TwinSpace.sm))
        if (invite != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(TwinShapes.control)
                    .background(TwinColors.SurfaceMuted)
                    .padding(vertical = TwinSpace.lg),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = invite.code.toCharArray().joinToString(" "),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 2.sp
                        ),
                        color = TwinColors.InkPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = formatRemainingInvite(invite.expiresAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = TwinColors.InkTertiary
                    )
                }
            }
            Spacer(Modifier.height(TwinSpace.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(TwinSpace.xs)) {
                TwinPrimaryButton(
                    text = "复制",
                    leadingIcon = Icons.Rounded.ContentCopy,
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
        } else {
            TwinPrimaryButton(
                text = "生成 6 位邀请码",
                loading = isBusy,
                onClick = onGenerateInvite,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(TwinSpace.xl))
        TwinOverline("已有 Ta 的邀请码")
        Spacer(Modifier.height(TwinSpace.sm))
        TwinTextField(
            value = inputCode,
            onValueChange = { next ->
                if (next.length <= 6) inputCode = next.uppercase().filter { it.isLetterOrDigit() }
            },
            placeholder = "输入 6 位邀请码",
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace, letterSpacing = 2.sp)
        )
        Spacer(Modifier.height(TwinSpace.sm))
        TwinPrimaryButton(
            text = "绑定",
            enabled = inputCode.trim().length == 6,
            loading = isBusy && inputCode.trim().length == 6,
            containerColor = TwinColors.CoralPartner,
            onClick = { onBindCode(inputCode.trim()) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/* ------------------------------------------------------------------------------------------
 * 能量树
 * ---------------------------------------------------------------------------------------- */

@Composable
private fun EnergyTreeCard(couple: CoupleSummary) {
    val growthPoints = couple.totalStarlightEarned ?: couple.starlightPoints
    val fraction = EnergyTreeProgression.levelProgressFraction(
        treeLevel = couple.treeLevel,
        starlightPoints = growthPoints,
        nextLevelPoints = couple.nextLevelPoints
    )
    val progressCaption = when {
        couple.nextLevelPoints <= 0 -> "已满级"
        couple.totalStarlightEarned != null -> "成长 ${couple.totalStarlightEarned} / ${couple.nextLevelPoints}"
        else -> "成长 ${couple.starlightPoints} / ${couple.nextLevelPoints}"
    }

    TwinCard(contentPadding = PaddingValues(0.dp)) {
        Row(
            modifier = Modifier.padding(TwinSpace.card),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EnergyTreeCanvas(treeLevel = couple.treeLevel, modifier = Modifier.size(72.dp))
            Spacer(Modifier.width(TwinSpace.lg))
            Column(modifier = Modifier.weight(1f)) {
                TwinOverline("能量树 · Lv.${couple.treeLevel}")
                Spacer(Modifier.height(4.dp))
                Text(
                    text = couple.treeStageName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TwinColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(TwinSpace.sm))
                TwinProgressBar(progress = fraction, height = 3.dp)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = progressCaption,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = TwinColors.InkTertiary
                )
            }
        }
        TwinDivider(modifier = Modifier.padding(horizontal = TwinSpace.card))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TwinSpace.card, vertical = TwinSpace.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TreeFooterFigure(
                label = "可用星光",
                value = couple.starlightPoints.toString(),
                valueColor = TwinColors.AmberStarlight,
                modifier = Modifier.weight(1f)
            )
            TreeFooterFigure(
                label = "今日合力",
                value = "${couple.todayCombinedMinutes} 分钟",
                modifier = Modifier.weight(1f)
            )
            if (couple.coStudyBonusUnlocked) {
                TwinTag(text = "同频 +15", tone = TwinTone.Starlight)
            }
        }
    }
}

@Composable
private fun TreeFooterFigure(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = TwinColors.InkPrimary
) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TwinColors.InkTertiary, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            color = valueColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

/* ------------------------------------------------------------------------------------------
 * 计划
 * ---------------------------------------------------------------------------------------- */

@Composable
private fun PlanCheck(
    checked: Boolean,
    enabled: Boolean,
    accent: Color,
    onToggle: () -> Unit,
    label: String
) {
    val fill by animateColorAsState(if (checked) accent else Color.Transparent, TwinMotion.standard(), label = "checkFill")
    val ring by animateColorAsState(if (checked) accent else TwinColors.BorderStrong, TwinMotion.standard(), label = "checkRing")
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onToggle)
            .semantics {
                role = Role.Checkbox
                contentDescription = label
                stateDescription = if (checked) "已完成" else "未完成"
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(fill)
                .border(1.5.dp, ring, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun CompletionMark(label: String, done: Boolean, accent: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (done) accent else Color.Transparent)
                .border(1.dp, if (done) accent else TwinColors.BorderStrong, CircleShape)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = "$label${if (done) "已完成" else "未完成"}",
            style = MaterialTheme.typography.bodySmall,
            color = if (done) TwinColors.InkSecondary else TwinColors.InkTertiary,
            maxLines = 1,
            softWrap = false
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanTaskCard(
    task: PlanTask,
    isPaired: Boolean,
    canToggle: Boolean,
    canManage: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onStartFocus: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val done = if (canToggle) task.myCompleted else task.partnerCompleted
    val accent = when {
        task.isShared -> TwinColors.SagePrimary
        canToggle -> TwinColors.SagePrimary
        else -> TwinColors.CoralPartner
    }
    val owner = when {
        task.isShared -> "共同约定"
        canToggle -> "我的"
        else -> "Ta 的"
    }
    val titleColor by animateColorAsState(
        if (done && !task.isShared) TwinColors.InkTertiary else TwinColors.InkPrimary,
        TwinMotion.standard(), label = "planTitle"
    )

    TwinCard(
        modifier = modifier,
        contentPadding = PaddingValues(start = TwinSpace.xxs, end = TwinSpace.xxs, top = TwinSpace.xs, bottom = TwinSpace.xs)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            if (canToggle) {
                PlanCheck(
                    checked = done,
                    enabled = true,
                    accent = accent,
                    onToggle = onToggle,
                    label = "打卡 · ${task.title}"
                )
            } else {
                Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (done) TwinColors.CoralPartner else TwinColors.BorderStrong)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 11.dp, bottom = if (canToggle && !done) 2.dp else TwinSpace.xs)
            ) {
                Text(
                    task.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = titleColor,
                    textDecoration = if (done && !task.isShared) TextDecoration.LineThrough else null
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "$owner · ${task.category} · ${task.targetMinutes} 分钟",
                    style = MaterialTheme.typography.bodySmall,
                    color = TwinColors.InkTertiary
                )
                if (task.note.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(task.note, style = MaterialTheme.typography.bodyMedium, color = TwinColors.InkSecondary)
                }
                if (task.isShared && isPaired) {
                    Spacer(Modifier.height(TwinSpace.xs))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(TwinSpace.md)) {
                        CompletionMark("我", task.myCompleted, TwinColors.SagePrimary)
                        CompletionMark("Ta ", task.partnerCompleted, TwinColors.CoralPartner)
                    }
                } else if (!canToggle) {
                    Spacer(Modifier.height(TwinSpace.xs))
                    CompletionMark("Ta ", done, TwinColors.CoralPartner)
                }
                if (canToggle && !done) {
                    Spacer(Modifier.height(TwinSpace.xxs))
                    TwinTextButton(
                        text = "开始专注",
                        leadingIcon = Icons.Rounded.PlayArrow,
                        onClick = onStartFocus,
                        // 文字按钮自带内边距，向左挪齐正文起点。
                        modifier = Modifier.offset(x = (-12).dp)
                    )
                }
            }
            if (canManage) {
                Box {
                    TwinIconButton(
                        icon = Icons.Rounded.MoreHoriz,
                        contentDescription = "更多计划操作",
                        tint = TwinColors.InkTertiary,
                        onClick = { menuOpen = true }
                    )
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = TwinColors.SurfaceCard,
                        shape = TwinShapes.control
                    ) {
                        DropdownMenuItem(
                            text = { Text("编辑计划", style = MaterialTheme.typography.bodyLarge) },
                            onClick = {
                                menuOpen = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("删除计划", style = MaterialTheme.typography.bodyLarge, color = TwinColors.ErrorRed) },
                            onClick = {
                                menuOpen = false
                                confirmDelete = true
                            }
                        )
                    }
                }
            } else {
                Spacer(Modifier.width(TwinSpace.md))
            }
        }
    }

    if (confirmDelete) {
        TwinAlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = "删除「${task.title}」？",
            text = if (task.isShared) "双方的这项计划和打卡记录都会删除。" else "这项计划和它的打卡记录都会删除。",
            confirmLabel = "删除",
            destructive = true,
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            dismissLabel = "保留"
        )
    }
}

/* ------------------------------------------------------------------------------------------
 * 计划编辑
 * ---------------------------------------------------------------------------------------- */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanEditorSheetContent(
    editingTask: PlanTask?,
    isPaired: Boolean,
    defaultShared: Boolean,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSubmitCreate: (title: String, category: String, scope: String, targetMinutes: Int, requestKey: String, note: String) -> Unit,
    onSubmitEdit: (planId: String, title: String, category: String, targetMinutes: Int, note: String) -> Unit
) {
    val isEditing = editingTask != null
    var title by rememberSaveable(editingTask?.id) { mutableStateOf(editingTask?.title ?: "") }
    var category by rememberSaveable(editingTask?.id) { mutableStateOf(editingTask?.category ?: "专业课") }
    var planScope by rememberSaveable(editingTask?.id) {
        mutableStateOf(editingTask?.scope ?: if (isPaired && defaultShared) "shared" else "personal")
    }
    var targetMinutes by rememberSaveable(editingTask?.id) { mutableIntStateOf(editingTask?.targetMinutes ?: 45) }
    var note by rememberSaveable(editingTask?.id) { mutableStateOf(editingTask?.note ?: "") }
    val requestKey = rememberSaveable(title, category, planScope, targetMinutes, note) {
        java.util.UUID.randomUUID().toString()
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = TwinSpace.xl, vertical = TwinSpace.xs)
    ) {
        TwinSheetHeader(
            title = if (isEditing) "编辑计划" else "新建计划",
            subtitle = if (isEditing) null else "写下今天要完成的一件事。"
        )
        Spacer(Modifier.height(TwinSpace.xl))

        if (errorMsg != null) {
            TwinErrorBanner(message = errorMsg!!)
            Spacer(Modifier.height(TwinSpace.sm))
        }

        TwinTextField(
            value = title,
            onValueChange = {
                if (it.length <= 60) title = it
                if (errorMsg != null && it.isNotBlank()) errorMsg = null
            },
            label = "计划标题",
            placeholder = "如：高数真题一套"
        )

        if (!isEditing) {
            Spacer(Modifier.height(TwinSpace.xl))
            TwinOverline("类型")
            Spacer(Modifier.height(TwinSpace.sm))
            if (isPaired) {
                val scopes = listOf("personal", "shared")
                TwinSegmentedControl(
                    options = listOf("个人计划", "共同约定"),
                    selectedIndex = scopes.indexOf(planScope).coerceAtLeast(0),
                    onSelect = { planScope = scopes[it] }
                )
            } else {
                Text(
                    "个人计划 · 配对后可以创建共同约定",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TwinColors.InkSecondary
                )
            }
        }

        Spacer(Modifier.height(TwinSpace.xl))
        TwinOverline("分类")
        Spacer(Modifier.height(TwinSpace.sm))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(TwinSpace.xs),
            verticalArrangement = Arrangement.spacedBy(TwinSpace.xs)
        ) {
            (TwinConstants.PLAN_CATEGORIES + category).distinct().forEach { cat ->
                TwinChip(text = cat, selected = category == cat, onClick = { category = cat })
            }
        }

        Spacer(Modifier.height(TwinSpace.xl))
        Row(verticalAlignment = Alignment.Bottom) {
            TwinOverline("目标时长", modifier = Modifier.weight(1f))
            Text(
                "$targetMinutes 分钟",
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                color = TwinColors.InkPrimary
            )
        }
        Spacer(Modifier.height(TwinSpace.sm))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(TwinSpace.xs),
            verticalArrangement = Arrangement.spacedBy(TwinSpace.xs)
        ) {
            (TwinConstants.PLAN_TARGET_PRESETS + targetMinutes).distinct().sorted().forEach { mins ->
                TwinChip(text = "$mins", selected = targetMinutes == mins, onClick = { targetMinutes = mins })
            }
        }

        Spacer(Modifier.height(TwinSpace.xl))
        TwinTextField(
            value = note,
            onValueChange = { if (it.length <= 200) note = it },
            label = "备注（选填）",
            placeholder = "如：重点复盘错题"
        )

        Spacer(Modifier.height(TwinSpace.xxl))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TwinSpace.sm)
        ) {
            TwinSecondaryButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f))
            TwinPrimaryButton(
                text = if (isEditing) "保存修改" else "保存计划",
                loading = saving,
                onClick = {
                    val trimmed = title.trim()
                    if (trimmed.isEmpty()) {
                        errorMsg = "请先写下计划标题"
                    } else if (editingTask != null) {
                        onSubmitEdit(editingTask.id, trimmed, category, targetMinutes, note.trim())
                    } else {
                        onSubmitCreate(trimmed, category, planScope, targetMinutes, requestKey, note.trim())
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(TwinSpace.lg))
    }
}
