package top.tiantaishiju.twinstudy.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
import top.tiantaishiju.twinstudy.data.DailyCard
import top.tiantaishiju.twinstudy.data.NudgeItem
import top.tiantaishiju.twinstudy.data.NudgesResponse
import top.tiantaishiju.twinstudy.data.PartnerSlotSummary
import top.tiantaishiju.twinstudy.data.RewardCatalog
import top.tiantaishiju.twinstudy.data.RewardCoupon
import top.tiantaishiju.twinstudy.data.RewardPoolFilter
import top.tiantaishiju.twinstudy.data.RewardsResponse
import top.tiantaishiju.twinstudy.data.StudyRepository
import top.tiantaishiju.twinstudy.data.TwinConstants
import top.tiantaishiju.twinstudy.data.TwinHapticEvent
import top.tiantaishiju.twinstudy.data.UserProfile
import top.tiantaishiju.twinstudy.ui.components.TwinCard
import top.tiantaishiju.twinstudy.ui.components.TwinEmptyState
import top.tiantaishiju.twinstudy.ui.components.TwinErrorBanner
import top.tiantaishiju.twinstudy.ui.components.TwinPrimaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinSecondaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinTopBar
import top.tiantaishiju.twinstudy.ui.components.formatFriendlyEpoch
import top.tiantaishiju.twinstudy.ui.haptics.NoOpTwinHapticPerformer
import top.tiantaishiju.twinstudy.ui.haptics.TwinHapticPerformer
import top.tiantaishiju.twinstudy.ui.haptics.rememberTwinHaptics
import top.tiantaishiju.twinstudy.ui.theme.TwinColors
import top.tiantaishiju.twinstudy.ui.theme.TwinMotion
import top.tiantaishiju.twinstudy.ui.theme.TwinStudyTheme

private data class RewardEditorState(
    val editingRewardId: String? = null,
    val initialTitle: String = "",
    val initialDescription: String = "",
    val initialCost: Int = 240,
    val initialPoolType: String = "personal"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NudgeInteractScreen(
    uiState: AppUiState,
    repository: StudyRepository,
    onOpenPairing: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = rememberTwinHaptics()

    LaunchedEffect(uiState.isAuthenticated, lifecycleOwner) {
        if (!uiState.isAuthenticated) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                repository.refreshNudgesAndRewards()
                repository.refreshOverviewAndPlans(showSpinner = false)
                delay(10_000L)
            }
        }
    }

    NudgeInteractContent(
        uiState = uiState,
        haptics = haptics,
        onOpenPairing = onOpenPairing,
        onRefresh = { scope.launch { repository.refreshNudgesAndRewards() } },
        onSendNudge = { kind, message, presetKey, onSuccess ->
            scope.launch {
                val res = repository.sendNudge(kind = kind, message = message, presetKey = presetKey)
                if (res.isSuccess) onSuccess()
            }
        },
        onAckNudge = { nudgeId, reply ->
            scope.launch { repository.ackNudge(nudgeId, reply) }
        },
        onRedeemReward = { reward ->
            scope.launch { repository.redeemReward(reward) }
        },
        onFulfillReward = { reward ->
            scope.launch { repository.fulfillReward(reward) }
        },
        onDeleteReward = { reward ->
            scope.launch { repository.deleteReward(reward) }
        },
        onSubmitReward = { editingId, title, desc, cost, poolType, onSuccess ->
            scope.launch {
                val res = if (editingId != null) {
                    repository.updateReward(editingId, title, desc, cost, poolType)
                } else {
                    repository.createReward(title, desc, cost, poolType)
                }
                if (res.isSuccess) onSuccess()
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NudgeInteractContent(
    uiState: AppUiState,
    haptics: TwinHapticPerformer = NoOpTwinHapticPerformer,
    onOpenPairing: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onSendNudge: (kind: String, message: String, presetKey: String?, onSuccess: () -> Unit) -> Unit = { _, _, _, _ -> },
    onAckNudge: (nudgeId: String, reply: String) -> Unit = { _, _ -> },
    onRedeemReward: (RewardCoupon) -> Unit = {},
    onFulfillReward: (RewardCoupon) -> Unit = {},
    onDeleteReward: (RewardCoupon) -> Unit = {},
    onSubmitReward: (editingId: String?, title: String, desc: String, cost: Int, poolType: String, onSuccess: () -> Unit) -> Unit = { _, _, _, _, _, _ -> }
) {
    var customMessage by remember { mutableStateOf("") }
    var editorState by remember { mutableStateOf<RewardEditorState?>(null) }
    var deletingReward by remember { mutableStateOf<RewardCoupon?>(null) }
    var selectedPoolFilter by rememberSaveable { mutableStateOf(RewardPoolFilter.ALL) }

    val isPaired = uiState.overview?.couple != null
    val myUserId = uiState.overview?.me?.profile?.id.orEmpty()
    val partnerName = uiState.overview?.partner?.profile?.displayName?.ifBlank { "Ta" } ?: "Ta"
    val cooldownLeft = uiState.nudgeCooldownSecondsLeft
    val rewardsResp = uiState.rewards
    val myPoints = rewardsResp?.myStarlightPoints
        ?: uiState.overview?.couple?.myStarlightPoints
        ?: uiState.overview?.me?.profile?.starlightPoints
        ?: 0
    val partnerPoints = rewardsResp?.partnerStarlightPoints
        ?: uiState.overview?.couple?.partnerStarlightPoints
        ?: uiState.overview?.partner?.profile?.starlightPoints
        ?: 0
    val sharedPoints = rewardsResp?.sharedStarlightPoints
        ?: uiState.overview?.couple?.sharedStarlightPoints
        ?: 0
    val nudgesList = uiState.nudges?.items.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TwinColors.BgCanvas)
    ) {
        TwinTopBar(
            title = "暖心互动",
            subtitle = if (rewardsResp != null && isPaired) {
                "我的 ${myPoints}✨ · 共同池 ${sharedPoints}✨ · Lv.${rewardsResp.treeLevel}"
            } else {
                "轻拍提醒、共学日报与现实奖励券"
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
                        contentDescription = "刷新互动",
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
            if (!uiState.interactError.isNullOrBlank()) {
                item(key = "interact_error") {
                    TwinErrorBanner(
                        message = uiState.interactError,
                        onRetry = {
                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                            onRefresh()
                        }
                    )
                }
            }

            if (!isPaired) {
                item(key = "unpaired_hint") {
                    TwinEmptyState(
                        emoji = "🫶",
                        title = "配对后解锁双人互动",
                        description = "回到「共学」首页生成或输入 6 位邀请码，即可互发轻拍、共养星光树和兑换约定奖励券。",
                        actionLabel = "去配对",
                        onAction = {
                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                            onOpenPairing()
                        }
                    )
                }
            } else {
                // Daily Co-Study Report Card
                val card = uiState.overview?.dailyCard
                if (card != null) {
                    item(key = "daily_card") {
                        DailyCoStudyPostcard(
                            card = card,
                            streakDays = uiState.overview.me.streakDays
                        )
                    }
                }

                // Nudge Composer
                item(key = "nudge_composer") {
                    TwinCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "轻拍一下 Ta",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (cooldownLeft > 0) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = TwinColors.AmberContainer
                                ) {
                                    Text(
                                        text = "冷却 ${cooldownLeft}s",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = TwinColors.AmberStarlight,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TwinConstants.NUDGE_PRESETS.forEach { (presetKey, text) ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (cooldownLeft == 0) TwinColors.CoralContainer else TwinColors.SurfaceMuted,
                                    border = BorderStroke(
                                        1.dp,
                                        if (cooldownLeft == 0) TwinColors.CoralPartner.copy(alpha = 0.25f) else TwinColors.BorderSubtle
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = cooldownLeft == 0 && !uiState.isInteractBusy) {
                                            haptics.perform(TwinHapticEvent.TASK_CHECK)
                                            onSendNudge("nudge", text, presetKey) {}
                                        }
                                ) {
                                    Text(
                                        text = text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (cooldownLeft == 0) TwinColors.InkPrimary else TwinColors.InkSecondary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customMessage,
                                onValueChange = { if (it.length <= 120) customMessage = it },
                                placeholder = {
                                    Text(
                                        text = "写一句鼓励或悄悄话…",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            )
                            val canSendCustom = cooldownLeft == 0 && customMessage.isNotBlank() && !uiState.isInteractBusy
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (canSendCustom) TwinColors.CoralPartner else TwinColors.SurfaceMuted,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(enabled = canSendCustom) {
                                        haptics.perform(TwinHapticEvent.TASK_CHECK)
                                        val msg = customMessage.trim()
                                        onSendNudge("cheer", msg, null) {
                                            customMessage = ""
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "发送提醒",
                                        tint = if (canSendCustom) Color.White else TwinColors.InkSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Promise Coupons section + 3-pool wallet card
                item(key = "rewards_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "约定奖励券",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontSize = 17.sp
                                )
                                Text(
                                    text = "普通商品扣个人积分 · 特殊商品扣共同池",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TwinColors.InkSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = TwinColors.AmberContainer,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                        editorState = RewardEditorState(
                                            initialPoolType = if (selectedPoolFilter == RewardPoolFilter.SHARED) "shared" else "personal"
                                        )
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = TwinColors.AmberStarlight,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "自定义约定",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TwinColors.AmberStarlight,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        PointsPoolSummaryCard(
                            myPoints = myPoints,
                            partnerName = partnerName,
                            partnerPoints = partnerPoints,
                            sharedPoints = sharedPoints,
                            todayCoStudyMinutes = uiState.overview?.couple?.todayCoStudyMinutes ?: 0
                        )

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RewardPoolFilter.entries.forEach { filter ->
                                val selected = selectedPoolFilter == filter
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                        selectedPoolFilter = filter
                                    },
                                    label = {
                                        Text(
                                            text = filter.label,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = if (filter == RewardPoolFilter.SHARED) TwinColors.AmberStarlight else TwinColors.SagePrimary,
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

                val allRewards = rewardsResp?.rewards.orEmpty()
                val rewards = RewardCatalog.filterByPool(allRewards, selectedPoolFilter)
                if (rewards.isEmpty()) {
                    item(key = "rewards_empty") {
                        TwinEmptyState(
                            emoji = if (selectedPoolFilter == RewardPoolFilter.SHARED) "🌟" else "🎟️",
                            title = when (selectedPoolFilter) {
                                RewardPoolFilter.PERSONAL -> "还没有普通约定券"
                                RewardPoolFilter.SHARED -> "还没有特殊约定券"
                                RewardPoolFilter.ALL -> "还没有约定奖励券"
                            },
                            description = when (selectedPoolFilter) {
                                RewardPoolFilter.SHARED -> "上架一个需要用「共同星光池」兑换的特殊约定，激励两人一起坐进自习室吧！"
                                else -> "定一个普通约定（个人积分兑换）或特殊约定（共同池兑换），让共学更有期待感！"
                            },
                            actionLabel = "+ 创建约定券",
                            onAction = {
                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                editorState = RewardEditorState(
                                    initialPoolType = if (selectedPoolFilter == RewardPoolFilter.SHARED) "shared" else "personal"
                                )
                            }
                        )
                    }
                } else {
                    items(rewards, key = { it.id }) { reward ->
                        RewardCouponCard(
                            reward = reward,
                            myPoints = myPoints,
                            sharedPoints = sharedPoints,
                            isBusy = uiState.isInteractBusy,
                            haptics = haptics,
                            onRedeem = {
                                haptics.perform(TwinHapticEvent.FOCUS_SETTLE)
                                onRedeemReward(reward)
                            },
                            onFulfill = {
                                haptics.perform(TwinHapticEvent.FOCUS_SETTLE)
                                onFulfillReward(reward)
                            },
                            onEdit = {
                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                editorState = RewardEditorState(
                                    editingRewardId = reward.id,
                                    initialTitle = reward.title,
                                    initialDescription = reward.description,
                                    initialCost = reward.costPoints,
                                    initialPoolType = reward.poolType
                                )
                            },
                            onDuplicate = {
                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                editorState = RewardEditorState(
                                    editingRewardId = null,
                                    initialTitle = reward.title,
                                    initialDescription = reward.description,
                                    initialCost = reward.costPoints,
                                    initialPoolType = reward.poolType
                                )
                            },
                            onDelete = {
                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                deletingReward = reward
                            },
                            modifier = Modifier.animateItem(
                                fadeInSpec = TwinMotion.standard(),
                                placementSpec = TwinMotion.standard(),
                                fadeOutSpec = TwinMotion.exit()
                            )
                        )
                    }
                }

                // Interaction Timeline
                item(key = "timeline_header") {
                    Text(
                        text = "互动时间线",
                        style = MaterialTheme.typography.titleMedium,
                        fontSize = 17.sp
                    )
                }

                if (nudgesList.isEmpty()) {
                    item(key = "timeline_empty") {
                        TwinEmptyState(
                            emoji = "💬",
                            title = "还没有互动记录",
                            description = "点上面的快捷轻拍，给 Ta 发今天的第一声鼓励吧！"
                        )
                    }
                } else {
                    items(nudgesList, key = { it.id }) { nudge ->
                        NudgeTimelineCard(
                            nudge = nudge,
                            isMine = nudge.senderId == myUserId,
                            onAck = { reply ->
                                haptics.perform(TwinHapticEvent.TASK_CHECK)
                                onAckNudge(nudge.id, reply)
                            }
                        )
                    }
                }
            }
        }
    }

    val currentEditor = editorState
    if (currentEditor != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { editorState = null },
            sheetState = sheetState,
            containerColor = TwinColors.BgCanvas,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            RewardEditorSheetContent(
                isEditing = currentEditor.editingRewardId != null,
                initialTitle = currentEditor.initialTitle,
                initialDescription = currentEditor.initialDescription,
                initialCost = currentEditor.initialCost,
                initialPoolType = currentEditor.initialPoolType,
                isBusy = uiState.isInteractBusy,
                haptics = haptics,
                onDismiss = { editorState = null },
                onSubmit = { title, desc, cost, poolType ->
                    onSubmitReward(currentEditor.editingRewardId, title, desc, cost, poolType) {
                        editorState = null
                    }
                }
            )
        }
    }

    val toDelete = deletingReward
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingReward = null },
            containerColor = TwinColors.BgCanvas,
            title = { Text("删除「${toDelete.title}」？") },
            text = {
                Text(
                    if (toDelete.isFulfilled) {
                        "将移除这条已兑现记录，不影响已积累的星光与能量树等级。"
                    } else {
                        "删除后，双方都不再看到这张未兑换的约定奖励券。"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !uiState.isInteractBusy,
                    onClick = {
                        haptics.perform(TwinHapticEvent.WARNING_REJECT)
                        val target = toDelete
                        deletingReward = null
                        onDeleteReward(target)
                    }
                ) {
                    Text("确认删除", color = TwinColors.ErrorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    haptics.perform(TwinHapticEvent.TAP_LIGHT)
                    deletingReward = null
                }) {
                    Text("保留", color = TwinColors.SagePrimary)
                }
            }
        )
    }
}

@Composable
private fun DailyCoStudyPostcard(
    card: DailyCard,
    streakDays: Int
) {
    TwinCard(
        containerColor = TwinColors.AmberContainer.copy(alpha = 0.55f),
        borderColor = TwinColors.AmberStarlight.copy(alpha = 0.28f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "📮 ${card.headline}",
                style = MaterialTheme.typography.titleMedium,
                color = TwinColors.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = card.date,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
                softWrap = false
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            PostcardStat(value = "${card.combinedMinutes}m", label = "双人总专注")
            PostcardStat(value = "${card.myTasksDone}+${card.partnerTasksDone}", label = "今日打卡")
            PostcardStat(value = "🔥${streakDays}天", label = "我的连续")
        }
        if (card.highlightText.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TwinColors.SurfaceCard.copy(alpha = 0.85f)
            ) {
                Text(
                    text = card.highlightText,
                    style = MaterialTheme.typography.bodySmall,
                    color = TwinColors.InkPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun PostcardStat(value: String, label: String) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun PointsPoolSummaryCard(
    myPoints: Int,
    partnerName: String,
    partnerPoints: Int,
    sharedPoints: Int,
    todayCoStudyMinutes: Int
) {
    TwinCard(contentPadding = PaddingValues(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                color = TwinColors.SageContainer.copy(alpha = 0.65f)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(
                        text = "我的个人池",
                        style = MaterialTheme.typography.bodySmall,
                        color = TwinColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${myPoints}✨",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = TwinColors.SagePrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "可兑普通商品",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = TwinColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                color = TwinColors.CoralContainer.copy(alpha = 0.65f)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(
                        text = "${partnerName} 的个人池",
                        style = MaterialTheme.typography.bodySmall,
                        color = TwinColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${partnerPoints}✨",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = TwinColors.CoralPartner,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "Ta 独立积分",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = TwinColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = TwinColors.AmberContainer.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, TwinColors.AmberStarlight.copy(alpha = 0.28f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "🤝 共同星光池",
                        style = MaterialTheme.typography.labelMedium,
                        color = TwinColors.AmberStarlight,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (todayCoStudyMinutes > 0) {
                            "特殊商品专用 · 今日同频共学 ${todayCoStudyMinutes}m"
                        } else {
                            "特殊商品专用 · 仅两人同时学习累加"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = TwinColors.InkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${sharedPoints}✨",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = TwinColors.AmberStarlight,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RewardCouponCard(
    reward: RewardCoupon,
    myPoints: Int,
    sharedPoints: Int,
    isBusy: Boolean,
    haptics: TwinHapticPerformer,
    onRedeem: () -> Unit,
    onFulfill: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember(reward.id) { mutableStateOf(false) }
    val poolBalance = if (reward.isSharedPool) sharedPoints else myPoints
    val canRedeem = reward.isAvailable && poolBalance >= reward.costPoints
    TwinCard(
        modifier = modifier,
        borderColor = if (reward.isSharedPool) TwinColors.AmberStarlight.copy(alpha = 0.35f) else TwinColors.BorderSubtle,
        contentPadding = PaddingValues(start = 14.dp, end = 10.dp, top = 14.dp, bottom = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = reward.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(5.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (reward.isSharedPool) TwinColors.AmberContainer else TwinColors.SageContainer
                    ) {
                        Text(
                            text = if (reward.isSharedPool) "特殊 · 共同池" else "普通 · 个人池",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (reward.isSharedPool) TwinColors.AmberStarlight else TwinColors.SagePrimary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = TwinColors.AmberContainer
                    ) {
                        Text(
                            text = "${reward.costPoints}✨",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold
                            ),
                            color = TwinColors.AmberStarlight,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                if (reward.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = reward.description,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                val poolVerb = if (reward.isSharedPool) "扣共同池" else "扣个人积分"
                val stateHint = when {
                    reward.isAvailable -> "待兑换 · $poolVerb · 由 ${reward.creatorName.ifBlank { "伴侣" }} 发起"
                    reward.isRedeemed -> "已由 ${reward.redeemedByName ?: "伴侣"} 兑换 · 待兑现"
                    else -> "已兑现完成 💛"
                }
                Text(
                    text = stateHint,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = when {
                        reward.isRedeemed -> TwinColors.CoralPartner
                        reward.isFulfilled -> TwinColors.SagePrimary
                        else -> TwinColors.InkSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    reward.isAvailable -> {
                        val activeBtnColor = if (reward.isSharedPool) TwinColors.AmberStarlight else TwinColors.SagePrimary
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (canRedeem) activeBtnColor else TwinColors.SurfaceMuted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = canRedeem && !isBusy, onClick = onRedeem)
                        ) {
                            Text(
                                text = when {
                                    canRedeem -> "兑换"
                                    reward.isSharedPool -> "共同不足"
                                    else -> "个人不足"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (canRedeem) Color.White else TwinColors.InkSecondary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }
                    reward.isRedeemed -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = TwinColors.CoralPartner,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !isBusy, onClick = onFulfill)
                        ) {
                            Text(
                                text = "确认兑现",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }
                    else -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = TwinColors.SageContainer
                        ) {
                            Text(
                                text = "已兑现",
                                style = MaterialTheme.typography.labelMedium,
                                color = TwinColors.SagePrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }
                }

                if (reward.isAvailable || reward.isFulfilled) {
                    Spacer(modifier = Modifier.width(2.dp))
                    Box {
                        IconButton(
                            onClick = {
                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                menuOpen = true
                            },
                            enabled = !isBusy,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "管理约定券",
                                tint = TwinColors.InkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            containerColor = TwinColors.SurfaceCard
                        ) {
                            if (reward.isAvailable) {
                                DropdownMenuItem(
                                    text = { Text("编辑约定") },
                                    onClick = {
                                        menuOpen = false
                                        onEdit()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("删除约定", color = TwinColors.ErrorRed) },
                                    onClick = {
                                        menuOpen = false
                                        onDelete()
                                    }
                                )
                            } else {
                                DropdownMenuItem(
                                    text = { Text("再来一张") },
                                    onClick = {
                                        menuOpen = false
                                        onDuplicate()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("删除记录", color = TwinColors.ErrorRed) },
                                    onClick = {
                                        menuOpen = false
                                        onDelete()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NudgeTimelineCard(
    nudge: NudgeItem,
    isMine: Boolean,
    onAck: (String) -> Unit
) {
    TwinCard(
        containerColor = if (!isMine && !nudge.isRead) TwinColors.CoralContainer.copy(alpha = 0.45f) else TwinColors.SurfaceCard,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(TwinColors.SurfaceMuted),
                contentAlignment = Alignment.Center
            ) {
                Text(text = nudge.senderAvatar, fontSize = 18.sp)
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isMine) "我轻拍了 Ta" else "${nudge.senderName.ifBlank { "Ta" }} 轻拍了我",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isMine) TwinColors.SagePrimary else TwinColors.CoralPartner,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatFriendlyEpoch(nudge.createdAt),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = nudge.message,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!nudge.ackReply.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TwinColors.SurfaceMuted
                    ) {
                        Text(
                            text = "回应：${nudge.ackReply}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TwinColors.InkPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                } else if (!isMine && !nudge.isRead) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = TwinColors.CoralPartner,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onAck("收到 💪") }
                        ) {
                            Text(
                                text = "收到 💪",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = TwinColors.SageContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onAck("回拍 ✨") }
                        ) {
                            Text(
                                text = "回拍 ✨",
                                style = MaterialTheme.typography.labelMedium,
                                color = TwinColors.SagePrimary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                } else if (nudge.isRead) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "已读",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RewardEditorSheetContent(
    isEditing: Boolean,
    initialTitle: String,
    initialDescription: String,
    initialCost: Int,
    initialPoolType: String,
    isBusy: Boolean,
    haptics: TwinHapticPerformer,
    onDismiss: () -> Unit,
    onSubmit: (title: String, description: String, costPoints: Int, poolType: String) -> Unit
) {
    var title by remember(isEditing, initialTitle) { mutableStateOf(initialTitle) }
    var description by remember(isEditing, initialDescription) { mutableStateOf(initialDescription) }
    var costText by remember(isEditing, initialCost) { mutableStateOf(initialCost.toString()) }
    var poolType by remember(isEditing, initialPoolType) { mutableStateOf(initialPoolType) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val quickSuggestions = listOf(
        listOf("小甜品 / 零食一份", "认真学习后的小确幸奖励", 120, "personal"),
        listOf("周末奶茶一杯", "任意口味加双倍小料", 240, "personal"),
        listOf("双人电影 / 约会一次", "一起专注攒下的共同星光限定", 180, "shared")
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            text = if (isEditing) "编辑约定奖励券" else "新建约定奖励券",
            style = MaterialTheme.typography.headlineMedium
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(text = "商品类型与扣款池", style = MaterialTheme.typography.labelMedium)
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val isPersonal = poolType != "shared"
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                        poolType = "personal"
                    },
                shape = RoundedCornerShape(12.dp),
                color = if (isPersonal) TwinColors.SagePrimary else TwinColors.SurfaceMuted,
                border = BorderStroke(
                    1.dp,
                    if (isPersonal) TwinColors.SagePrimary else TwinColors.BorderSubtle
                )
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                    Text(
                        text = "普通商品",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isPersonal) Color.White else TwinColors.InkPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "扣个人星光池",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = if (isPersonal) Color.White.copy(alpha = 0.88f) else TwinColors.InkSecondary
                    )
                }
            }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                        poolType = "shared"
                    },
                shape = RoundedCornerShape(12.dp),
                color = if (!isPersonal) TwinColors.AmberStarlight else TwinColors.SurfaceMuted,
                border = BorderStroke(
                    1.dp,
                    if (!isPersonal) TwinColors.AmberStarlight else TwinColors.BorderSubtle
                )
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                    Text(
                        text = "特殊商品",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (!isPersonal) Color.White else TwinColors.InkPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "扣共同星光池",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = if (!isPersonal) Color.White.copy(alpha = 0.88f) else TwinColors.InkSecondary
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (poolType == "shared") {
                "仅可用两人实时共同学习攒下的「共同星光池」兑换。"
            } else {
                "谁点击兑换就扣除谁的「个人星光」，不影响同桌和共同池。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = TwinColors.InkSecondary
        )

        if (!isEditing) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(text = "快捷灵感", style = MaterialTheme.typography.labelMedium)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickSuggestions.forEach { item ->
                    val t = item[0] as String
                    val d = item[1] as String
                    val c = item[2] as Int
                    val p = item[3] as String
                    val isSpecial = p == "shared"
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSpecial) TwinColors.AmberContainer else TwinColors.SageContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                title = t
                                description = d
                                costText = c.toString()
                                poolType = p
                            }
                    ) {
                        Text(
                            text = "${if (isSpecial) "特殊·" else ""}$t · ${c}✨",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSpecial) TwinColors.AmberStarlight else TwinColors.SagePrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        if (errorMsg != null) {
            TwinErrorBanner(message = errorMsg!!)
            Spacer(modifier = Modifier.height(10.dp))
        }

        OutlinedTextField(
            value = title,
            onValueChange = { if (it.length <= 40) title = it },
            label = { Text("约定名称（1–40字）") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = description,
            onValueChange = { if (it.length <= 120) description = it },
            label = { Text("补充说明（选填）") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = costText,
            onValueChange = { costText = it.filter { ch -> ch.isDigit() }.take(4) },
            label = { Text(if (poolType == "shared") "所需共同星光（10–5000）" else "所需个人星光（10–5000）") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
                text = if (isEditing) "保存修改" else "上架奖励券",
                loading = isBusy,
                onClick = {
                    val trimmed = title.trim()
                    val cost = costText.toIntOrNull()
                    when {
                        trimmed.isEmpty() -> {
                            haptics.perform(TwinHapticEvent.WARNING_REJECT)
                            errorMsg = "请填写约定名称"
                        }
                        cost == null || cost !in 10..5000 -> {
                            haptics.perform(TwinHapticEvent.WARNING_REJECT)
                            errorMsg = "所需星光需在 10 到 5000 之间"
                        }
                        else -> {
                            haptics.perform(TwinHapticEvent.TASK_CHECK)
                            errorMsg = null
                            onSubmit(trimmed, description.trim(), cost, poolType)
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
    }
}

private fun sampleInteractUiState(): AppUiState {
    val me = PartnerSlotSummary(
        profile = UserProfile("u1", "alice", "小绿", "🦊", "上岸", 120, "c1", starlightPoints = 320, totalStarlightEarned = 560),
        todayFocusMinutes = 45,
        todayTasksDone = 2,
        todayTasksTotal = 3,
        streakDays = 7,
        activeFocus = null,
        liveStatusText = "休息中"
    )
    val partner = PartnerSlotSummary(
        profile = UserProfile("u2", "bob", "小橘", "🐰", "坚持", 120, "c1", starlightPoints = 285, totalStarlightEarned = 490),
        todayFocusMinutes = 50,
        todayTasksDone = 1,
        todayTasksTotal = 2,
        streakDays = 5,
        activeFocus = null,
        liveStatusText = "休息中"
    )
    val couple = CoupleSummary(
        id = "c1",
        starlightPoints = 195,
        treeLevel = 3,
        treeStageName = "向阳枝桠",
        nextLevelPoints = 5000,
        pairedDays = 14,
        todayCombinedMinutes = 95,
        coStudyBonusUnlocked = true,
        sharedStarlightPoints = 195,
        myStarlightPoints = 320,
        partnerStarlightPoints = 285,
        todayCoStudyMinutes = 35
    )
    val card = DailyCard(
        date = "2026-12-05",
        headline = "今天也一起稳步向前",
        myMinutes = 45,
        partnerMinutes = 50,
        combinedMinutes = 95,
        myTasksDone = 2,
        partnerTasksDone = 1,
        highlightText = "今天累计专注 95 分钟，并肩同频共学 35 分钟 ✨",
        coStudyMinutes = 35
    )
    val rewards = listOf(
        RewardCoupon("r1", "c1", "u1", "小绿", "周末奶茶一杯", "任意口味加双倍小料", 240, "available", null, null, null, null, 0.0, "personal"),
        RewardCoupon("r2", "c1", "u2", "小橘", "双人电影 / 约会一次", "一起学习攒下的共同星光限定", 180, "available", null, null, null, null, 0.0, "shared")
    )
    val nudges = listOf(
        NudgeItem("n1", "c1", "u2", "小橘", "🐰", "u1", "nudge", "cheer_up", "看到你在认真学，超棒 💛", 0.0, null, null)
    )
    return AppUiState(
        isAuthenticated = true,
        overview = CoupleOverview("2026-12-05", me, partner, couple, emptyList(), card),
        rewards = RewardsResponse(195, 3, "向阳枝桠", 5000, rewards, sharedStarlightPoints = 195, myStarlightPoints = 320, partnerStarlightPoints = 285),
        nudges = NudgesResponse(nudges, 1)
    )
}

@Preview(name = "360dp_1x", widthDp = 360, fontScale = 1.0f, showBackground = true)
@Composable
private fun NudgeInteractPreview1x() {
    TwinStudyTheme {
        NudgeInteractContent(uiState = sampleInteractUiState())
    }
}

@Preview(name = "360dp_1_3x", widthDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun NudgeInteractPreview1_3x() {
    TwinStudyTheme {
        NudgeInteractContent(uiState = sampleInteractUiState())
    }
}
