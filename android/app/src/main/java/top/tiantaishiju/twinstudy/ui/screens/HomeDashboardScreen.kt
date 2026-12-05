package top.tiantaishiju.twinstudy.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import top.tiantaishiju.twinstudy.ui.components.TwinCard
import top.tiantaishiju.twinstudy.ui.components.TwinEmptyState
import top.tiantaishiju.twinstudy.ui.components.TwinErrorBanner
import top.tiantaishiju.twinstudy.ui.components.TwinLoadingCard
import top.tiantaishiju.twinstudy.ui.components.TwinPrimaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinSecondaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinTopBar
import top.tiantaishiju.twinstudy.ui.components.formatFriendlyEpoch
import top.tiantaishiju.twinstudy.ui.components.formatRemainingInvite
import top.tiantaishiju.twinstudy.ui.theme.TwinColors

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
    var showCreatePlanSheet by rememberSaveable { mutableStateOf(false) }
    var editingPlan by remember { mutableStateOf<PlanTask?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(openPairing, uiState.overview) {
        if (openPairing && uiState.overview != null) {
            listState.scrollToItem(0)
            onPairingOpened()
        }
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

    val overview = uiState.overview
    val myUserId = overview?.me?.profile?.id.orEmpty()
    val filteredTasks = remember(uiState.plans, myUserId, uiState.selectedPlanFilter) {
        PlanFiltering.filterTasks(uiState.plans, myUserId, uiState.selectedPlanFilter)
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
            title = "双影共学",
            subtitle = headerSubtitle,
            trailing = {
                IconButton(
                    onClick = { scope.launch { repository.refreshOverviewAndPlans(showSpinner = false) } }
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
                        onRetry = { scope.launch { repository.refreshOverviewAndPlans(showSpinner = true) } }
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
                                scope.launch { repository.ackNudge(latestUnread.id, reply) }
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
                            onGenerateInvite = { scope.launch { repository.generateInviteCode() } },
                            onBindCode = { code -> scope.launch { repository.bindPartnerCode(code) } },
                            onCopied = { repository.showSnackbar("邀请码已复制，快发给 Ta 吧") }
                        )
                    }
                } else {
                    item(key = "tree") {
                        EnergyTreeCard(couple = overview.couple)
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
                        Text(
                            text = "今日学习计划",
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 17.sp
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = TwinColors.SageContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showCreatePlanSheet = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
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
                                    fontWeight = FontWeight.SemiBold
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
                                onClick = { repository.setPlanFilter(filter) },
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
                        isPaired = overview?.couple != null,
                        canToggle = canToggle,
                        canManage = canManage,
                        onToggle = { scope.launch { repository.togglePlan(task) } },
                        onEdit = { editingPlan = task },
                        onDelete = { scope.launch { repository.deletePlan(task) } },
                        onStartFocus = { onJumpToFocus(task.id) }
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
                        if (res.isSuccess) {
                            editingPlan = null
                        }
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

            Spacer(modifier = Modifier.height(10.dp))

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
private fun EnergyTreeCard(couple: CoupleSummary) {
    val growthPoints = couple.totalStarlightEarned ?: couple.starlightPoints
    val fractionTarget = EnergyTreeProgression.levelProgressFraction(
        treeLevel = couple.treeLevel,
        starlightPoints = growthPoints,
        nextLevelPoints = couple.nextLevelPoints
    )
    val animatedFraction by animateFloatAsState(
        targetValue = fractionTarget,
        animationSpec = tween(500),
        label = "treeBar"
    )

    TwinCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EnergyTreeCanvas(
                treeLevel = couple.treeLevel,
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
                            text = "✨ ${couple.starlightPoints} 星光",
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "今日合力专注 ${couple.todayCombinedMinutes} 分钟",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        color = TwinColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (couple.coStudyBonusUnlocked) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "同频共学加成 +15✨",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = TwinColors.AmberStarlight,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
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
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onStartFocus: () -> Unit
) {
    var confirmDelete by rememberSaveable(task.id) { mutableStateOf(false) }
    val checked = if (canToggle) task.myCompleted else task.partnerCompleted

    TwinCard(
        containerColor = TwinColors.SurfaceCard,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .then(if (canToggle) Modifier.clickable(onClick = onToggle) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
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
                            color = if (checked) TwinColors.SagePrimary else TwinColors.BorderSubtle,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (checked) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "已完成",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            textDecoration = if (checked && !task.isShared) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (checked && !task.isShared) TwinColors.InkSecondary else TwinColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (task.isShared) TwinColors.CoralContainer else TwinColors.SageContainer
                    ) {
                        Text(
                            text = if (task.isShared) "共同约定" else task.category,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = if (task.isShared) TwinColors.CoralPartner else TwinColors.SagePrimary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${task.category} · 目标 ${task.targetMinutes} 分钟",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = TwinColors.InkSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (task.isShared && isPaired) {
                        DualCompletionIndicators(
                            myDone = task.myCompleted,
                            partnerDone = task.partnerCompleted
                        )
                    }
                }

                if (task.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = task.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = TwinColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (canToggle && !task.myCompleted) {
                IconButton(onClick = onStartFocus, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "带入自习室专注",
                        tint = TwinColors.SagePrimary
                    )
                }
            }
            if (canManage) {
                IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "编辑计划",
                        tint = TwinColors.InkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = { confirmDelete = true }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "删除计划",
                        tint = TwinColors.InkSecondary,
                        modifier = Modifier.size(19.dp)
                    )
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
                TextButton(onClick = { confirmDelete = false }) {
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
                    onClick = { category = cat },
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
                    onClick = { planScope = "personal" },
                    label = { Text("个人计划") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TwinColors.SageContainer,
                        selectedLabelColor = TwinColors.SagePrimary
                    )
                )
                FilterChip(
                    selected = planScope == "shared",
                    enabled = isPaired,
                    onClick = { planScope = "shared" },
                    label = { Text(if (isPaired) "双人共同约定" else "双人共同约定（需先配对）") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TwinColors.CoralContainer,
                        selectedLabelColor = TwinColors.CoralPartner
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "目标专注时长：$targetMinutes 分钟",
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            (TwinConstants.PLAN_TARGET_PRESETS + targetMinutes).distinct().sorted().forEach { mins ->
                val selected = targetMinutes == mins
                FilterChip(
                    selected = selected,
                    onClick = { targetMinutes = mins },
                    label = { Text("${mins}m") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TwinColors.AmberContainer,
                        selectedLabelColor = TwinColors.AmberStarlight
                    )
                )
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
                onClick = onDismiss,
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
                    if (trimmed.isEmpty()) {
                        errorMsg = "请先输入计划标题"
                    } else if (editingTask != null) {
                        onSubmitEdit(editingTask.id, trimmed, category, targetMinutes, note.trim())
                    } else {
                        onSubmitCreate(trimmed, category, planScope, targetMinutes, requestKey, note.trim())
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
    }
}
