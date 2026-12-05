package top.tiantaishiju.twinstudy.ui.screens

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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.tiantaishiju.twinstudy.data.AppUiState
import top.tiantaishiju.twinstudy.data.DailyCard
import top.tiantaishiju.twinstudy.data.NudgeItem
import top.tiantaishiju.twinstudy.data.RewardCatalog
import top.tiantaishiju.twinstudy.data.RewardCoupon
import top.tiantaishiju.twinstudy.data.RewardFilter
import top.tiantaishiju.twinstudy.data.StudyRepository
import top.tiantaishiju.twinstudy.data.TwinConstants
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
import top.tiantaishiju.twinstudy.ui.components.TwinListGroup
import top.tiantaishiju.twinstudy.ui.components.TwinOverline
import top.tiantaishiju.twinstudy.ui.components.TwinPrimaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinProgressBar
import top.tiantaishiju.twinstudy.ui.components.TwinSecondaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinSectionHeader
import top.tiantaishiju.twinstudy.ui.components.TwinSegmentedControl
import top.tiantaishiju.twinstudy.ui.components.TwinSheetHeader
import top.tiantaishiju.twinstudy.ui.components.TwinStat
import top.tiantaishiju.twinstudy.ui.components.TwinTag
import top.tiantaishiju.twinstudy.ui.components.TwinTextButton
import top.tiantaishiju.twinstudy.ui.components.TwinTextField
import top.tiantaishiju.twinstudy.ui.components.TwinTone
import top.tiantaishiju.twinstudy.ui.components.TwinTopBar
import top.tiantaishiju.twinstudy.ui.components.formatFriendlyEpoch
import top.tiantaishiju.twinstudy.ui.components.formatShortDate
import top.tiantaishiju.twinstudy.ui.theme.TwinColors
import top.tiantaishiju.twinstudy.ui.theme.TwinMotion
import top.tiantaishiju.twinstudy.ui.theme.TwinShapes
import top.tiantaishiju.twinstudy.ui.theme.TwinSpace

private data class RewardEditorState(
    val editingRewardId: String? = null,
    val initialTitle: String = "",
    val initialDescription: String = "",
    val initialCost: Int = 80
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NudgeInteractScreen(
    uiState: AppUiState,
    repository: StudyRepository,
    onOpenPairing: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var customMessage by remember { mutableStateOf("") }
    var editorState by remember { mutableStateOf<RewardEditorState?>(null) }
    var redeemingReward by remember { mutableStateOf<RewardCoupon?>(null) }
    var fulfillingReward by remember { mutableStateOf<RewardCoupon?>(null) }
    var deletingReward by remember { mutableStateOf<RewardCoupon?>(null) }
    var selectedRewardFilter by rememberSaveable { mutableStateOf(RewardFilter.ALL) }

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

    val isPaired = uiState.overview?.couple != null
    val myUserId = uiState.overview?.me?.profile?.id.orEmpty()
    val cooldownLeft = uiState.nudgeCooldownSecondsLeft
    val rewardsResp = uiState.rewards
    val allRewards = rewardsResp?.rewards.orEmpty()
    val visibleRewards = remember(allRewards, selectedRewardFilter) {
        RewardCatalog.filterAndSort(allRewards, selectedRewardFilter)
    }
    val hasMultipleStatuses = remember(allRewards) {
        allRewards.map { it.status }.distinct().size > 1
    }
    val pendingCount = remember(allRewards) { allRewards.count { it.isRedeemed } }
    val nudgesList = uiState.nudges?.items.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TwinColors.BgCanvas)
    ) {
        val overline = if (rewardsResp != null && isPaired) {
            "可用星光 ${rewardsResp.starlightPoints} · Lv.${rewardsResp.treeLevel} ${rewardsResp.treeStageName}"
        } else {
            "轻拍、日报与约定"
        }
        TwinTopBar(
            overline = overline,
            title = "互动",
            trailing = {
                TwinIconButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "刷新互动",
                    tint = TwinColors.InkTertiary,
                    onClick = { scope.launch { repository.refreshNudgesAndRewards() } }
                )
            }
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
            if (!uiState.interactError.isNullOrBlank()) {
                item(key = "interact_error") {
                    TwinErrorBanner(
                        message = uiState.interactError,
                        onRetry = { scope.launch { repository.refreshNudgesAndRewards() } }
                    )
                }
            }

            if (!isPaired) {
                item(key = "unpaired_hint") {
                    TwinEmptyState(
                        emoji = "",
                        title = "配对后开启双人互动",
                        description = "绑定伙伴后，可以互发轻拍、共养能量树，并用星光兑换约定奖励券。",
                        actionLabel = "去配对",
                        onAction = onOpenPairing
                    )
                }
            } else {
                val card = uiState.overview?.dailyCard
                if (card != null) {
                    item(key = "daily_card") {
                        DailyCoStudyPostcard(
                            card = card,
                            streakDays = uiState.overview.me.streakDays
                        )
                    }
                }

                item(key = "nudge_composer") {
                    TwinCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "轻拍 Ta",
                                style = MaterialTheme.typography.titleMedium,
                                color = TwinColors.InkPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            if (cooldownLeft > 0) {
                                TwinTag(text = "冷却 ${cooldownLeft}s", tone = TwinTone.Starlight)
                            }
                        }

                        Spacer(Modifier.height(TwinSpace.sm))

                        Column(verticalArrangement = Arrangement.spacedBy(TwinSpace.xs)) {
                            TwinConstants.NUDGE_PRESETS.forEach { (presetKey, text) ->
                                val enabled = cooldownLeft == 0 && !uiState.isInteractBusy
                                Surface(
                                    onClick = {
                                        scope.launch {
                                            repository.sendNudge(
                                                kind = "nudge",
                                                message = text,
                                                presetKey = presetKey
                                            )
                                        }
                                    },
                                    enabled = enabled,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = TwinShapes.control,
                                    color = if (enabled) TwinColors.SurfaceMuted else TwinColors.SurfaceSunken
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (enabled) TwinColors.InkPrimary else TwinColors.InkTertiary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(TwinSpace.xs))
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Send,
                                            contentDescription = null,
                                            tint = if (enabled) TwinColors.InkTertiary else TwinColors.InkDisabled,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(TwinSpace.md))

                        val canSendCustom = cooldownLeft == 0 && customMessage.isNotBlank() && !uiState.isInteractBusy
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(TwinSpace.xs)
                        ) {
                            TwinTextField(
                                value = customMessage,
                                onValueChange = { if (it.length <= 120) customMessage = it },
                                placeholder = "写一句鼓励或悄悄话…",
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = {
                                    val msg = customMessage.trim()
                                    scope.launch {
                                        val res = repository.sendNudge(kind = "cheer", message = msg)
                                        if (res.isSuccess) customMessage = ""
                                    }
                                },
                                enabled = canSendCustom,
                                shape = TwinShapes.control,
                                color = if (canSendCustom) TwinColors.CoralPartner else TwinColors.SurfaceSunken,
                                modifier = Modifier.size(54.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "发送提醒",
                                        tint = if (canSendCustom) Color.White else TwinColors.InkTertiary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "rewards_header") {
                    Column(modifier = Modifier.padding(top = TwinSpace.md)) {
                        TwinSectionHeader(
                            title = "约定奖励券",
                            caption = buildString {
                                append("可用 ${rewardsResp?.starlightPoints ?: 0} 星光")
                                if (pendingCount > 0) append(" · $pendingCount 待兑现")
                            },
                            actionLabel = "新建",
                            actionIcon = Icons.Rounded.Add,
                            onAction = { editorState = RewardEditorState() }
                        )
                        if (hasMultipleStatuses || allRewards.size >= 3) {
                            Spacer(Modifier.height(TwinSpace.xs))
                            val filters = RewardFilter.entries
                            TwinSegmentedControl(
                                options = filters.map { it.label },
                                selectedIndex = filters.indexOf(selectedRewardFilter).coerceAtLeast(0),
                                onSelect = { selectedRewardFilter = filters[it] }
                            )
                        }
                    }
                }

                if (allRewards.isEmpty()) {
                    item(key = "rewards_empty") {
                        TwinEmptyState(
                            emoji = "",
                            title = "还没有约定奖励券",
                            description = "定一个像「周末奶茶一杯 · 80 星光」的小约定，让共学多一点期待。",
                            actionLabel = "新建约定",
                            onAction = { editorState = RewardEditorState() }
                        )
                    }
                } else if (visibleRewards.isEmpty()) {
                    item(key = "rewards_filter_empty") {
                        TwinEmptyState(
                            emoji = "",
                            title = "这个分类还没有约定券",
                            description = "可以切换其他分类，或新建一张新的约定。"
                        )
                    }
                } else {
                    items(visibleRewards, key = { it.id }) { reward ->
                        RewardCouponCard(
                            reward = reward,
                            currentPoints = rewardsResp?.starlightPoints ?: 0,
                            isBusy = uiState.isInteractBusy,
                            onRequestRedeem = { redeemingReward = reward },
                            onRequestFulfill = { fulfillingReward = reward },
                            onEdit = {
                                editorState = RewardEditorState(
                                    editingRewardId = reward.id,
                                    initialTitle = reward.title,
                                    initialDescription = reward.description,
                                    initialCost = reward.costPoints
                                )
                            },
                            onDuplicate = {
                                editorState = RewardEditorState(
                                    editingRewardId = null,
                                    initialTitle = reward.title,
                                    initialDescription = reward.description,
                                    initialCost = reward.costPoints
                                )
                            },
                            onRequestDelete = { deletingReward = reward },
                            modifier = Modifier.animateItem(
                                fadeInSpec = TwinMotion.standard(),
                                placementSpec = TwinMotion.standard(),
                                fadeOutSpec = TwinMotion.exit()
                            )
                        )
                    }
                }

                item(key = "timeline_header") {
                    TwinSectionHeader(
                        title = "互动记录",
                        caption = if (nudgesList.isNotEmpty()) "${nudgesList.size} 条" else null,
                        modifier = Modifier.padding(top = TwinSpace.md)
                    )
                }

                if (nudgesList.isEmpty()) {
                    item(key = "timeline_empty") {
                        TwinEmptyState(
                            emoji = "",
                            title = "还没有互动记录",
                            description = "点上面的轻拍，发今天的第一声问候。"
                        )
                    }
                } else {
                    item(key = "timeline_list") {
                        TwinListGroup {
                            nudgesList.forEachIndexed { index, nudge ->
                                if (index > 0) TwinDivider()
                                NudgeTimelineRow(
                                    nudge = nudge,
                                    isMine = nudge.senderId == myUserId,
                                    onAck = { reply -> scope.launch { repository.ackNudge(nudge.id, reply) } }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val currentEditor = editorState
    if (currentEditor != null) {
        TwinBottomSheet(onDismissRequest = { editorState = null }) {
            RewardEditorSheetContent(
                isEditing = currentEditor.editingRewardId != null,
                initialTitle = currentEditor.initialTitle,
                initialDescription = currentEditor.initialDescription,
                initialCost = currentEditor.initialCost,
                isBusy = uiState.isInteractBusy,
                onDismiss = { editorState = null },
                onSubmit = { title, desc, cost ->
                    scope.launch {
                        val res = if (currentEditor.editingRewardId != null) {
                            repository.updateReward(currentEditor.editingRewardId, title, desc, cost)
                        } else {
                            repository.createReward(title, desc, cost)
                        }
                        if (res.isSuccess) editorState = null
                    }
                }
            )
        }
    }

    val toRedeem = redeemingReward
    if (toRedeem != null) {
        TwinBottomSheet(onDismissRequest = { redeemingReward = null }) {
            WarmRedeemCouponSheet(
                reward = toRedeem,
                isBusy = uiState.isInteractBusy,
                onDismiss = { redeemingReward = null },
                onConfirm = {
                    val chosen = toRedeem
                    redeemingReward = null
                    scope.launch { repository.redeemReward(chosen) }
                }
            )
        }
    }

    val toFulfill = fulfillingReward
    if (toFulfill != null) {
        TwinAlertDialog(
            onDismissRequest = { fulfillingReward = null },
            title = "这份约定已经兑现了？",
            text = "确认已完成「${toFulfill.title}」，标记后会收存到已兑现记录中。",
            confirmLabel = "标记已兑现",
            dismissLabel = "还没呢",
            confirmEnabled = !uiState.isInteractBusy,
            onConfirm = {
                val chosen = toFulfill
                fulfillingReward = null
                scope.launch { repository.fulfillReward(chosen) }
            }
        )
    }

    val toDelete = deletingReward
    if (toDelete != null) {
        TwinAlertDialog(
            onDismissRequest = { deletingReward = null },
            title = "删除「${toDelete.title}」？",
            text = if (toDelete.isFulfilled) {
                "将移除这条已兑现记录，不影响已积累的星光与能量树等级。"
            } else {
                "删除后，双方都不再看到这张未兑换的约定券。"
            },
            confirmLabel = "删除",
            dismissLabel = "保留",
            destructive = true,
            confirmEnabled = !uiState.isInteractBusy,
            onConfirm = {
                val chosen = toDelete
                deletingReward = null
                scope.launch { repository.deleteReward(chosen) }
            }
        )
    }
}

@Composable
private fun DailyCoStudyPostcard(
    card: DailyCard,
    streakDays: Int
) {
    TwinCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TwinOverline(text = "共学日报", color = TwinColors.AmberStarlight, modifier = Modifier.weight(1f))
            Text(
                text = card.date,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = TwinColors.InkTertiary
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = card.headline,
            style = MaterialTheme.typography.titleLarge,
            color = TwinColors.InkPrimary
        )
        Spacer(Modifier.height(TwinSpace.md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TwinSpace.sm)
        ) {
            TwinStat(value = "${card.combinedMinutes}m", label = "双人专注", modifier = Modifier.weight(1f))
            TwinStat(value = "${card.myTasksDone}+${card.partnerTasksDone}", label = "今日打卡", modifier = Modifier.weight(1f))
            TwinStat(value = "$streakDays 天", label = "我的连续", modifier = Modifier.weight(1f))
        }
        if (card.highlightText.isNotBlank()) {
            Spacer(Modifier.height(TwinSpace.md))
            TwinDivider()
            Spacer(Modifier.height(TwinSpace.sm))
            Text(
                text = card.highlightText,
                style = MaterialTheme.typography.bodySmall,
                color = TwinColors.InkSecondary
            )
        }
    }
}

@Composable
private fun RewardCouponCard(
    reward: RewardCoupon,
    currentPoints: Int,
    isBusy: Boolean,
    onRequestRedeem: () -> Unit,
    onRequestFulfill: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember(reward.id) { mutableStateOf(false) }
    val canRedeem = reward.isAvailable && currentPoints >= reward.costPoints
    val progress = if (reward.costPoints > 0) {
        (currentPoints.toFloat() / reward.costPoints.toFloat()).coerceIn(0f, 1f)
    } else 1f

    val container = when {
        reward.isRedeemed -> TwinColors.CoralContainer
        reward.isFulfilled -> TwinColors.SurfaceMuted
        else -> TwinColors.SurfaceCard
    }
    val border = if (reward.isRedeemed) Color.Transparent else TwinColors.BorderSubtle

    TwinCard(
        modifier = modifier,
        containerColor = container,
        borderColor = border,
        contentPadding = PaddingValues(start = TwinSpace.card, end = TwinSpace.xs, top = TwinSpace.md, bottom = TwinSpace.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 6.dp)
            ) {
                Text(
                    text = reward.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (reward.isFulfilled) TwinColors.InkSecondary else TwinColors.InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                val meta = when {
                    reward.isAvailable -> "${reward.creatorName.ifBlank { "伴侣" }} 写下"
                    reward.isRedeemed -> "待兑现 · ${reward.redeemedByName ?: "伴侣"} 已拆封"
                    else -> buildString {
                        append("已兑现")
                        reward.fulfilledAt?.let { ts ->
                            val d = formatShortDate(ts)
                            if (d.isNotBlank()) append(" · $d")
                        }
                    }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (reward.isRedeemed) TwinColors.CoralPartner else TwinColors.InkTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(TwinSpace.xs))
            TwinTag(
                text = "${reward.costPoints} 星光",
                tone = if (reward.isFulfilled) TwinTone.Sage else TwinTone.Starlight,
                modifier = Modifier.padding(top = 8.dp)
            )
            Box {
                TwinIconButton(
                    icon = Icons.Rounded.MoreHoriz,
                    contentDescription = "更多约定操作",
                    tint = TwinColors.InkTertiary,
                    onClick = { menuOpen = true }
                )
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = TwinColors.SurfaceCard,
                    shape = TwinShapes.control
                ) {
                    if (reward.isAvailable) {
                        DropdownMenuItem(
                            text = { Text("编辑约定", style = MaterialTheme.typography.bodyLarge) },
                            onClick = {
                                menuOpen = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("删除约定", style = MaterialTheme.typography.bodyLarge, color = TwinColors.ErrorRed) },
                            onClick = {
                                menuOpen = false
                                onRequestDelete()
                            }
                        )
                    } else if (reward.isRedeemed) {
                        DropdownMenuItem(
                            text = { Text("标记已兑现", style = MaterialTheme.typography.bodyLarge) },
                            onClick = {
                                menuOpen = false
                                onRequestFulfill()
                            }
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text("再来一张", style = MaterialTheme.typography.bodyLarge) },
                            onClick = {
                                menuOpen = false
                                onDuplicate()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("删除记录", style = MaterialTheme.typography.bodyLarge, color = TwinColors.ErrorRed) },
                            onClick = {
                                menuOpen = false
                                onRequestDelete()
                            }
                        )
                    }
                }
            }
        }

        Column(modifier = Modifier.padding(end = TwinSpace.sm)) {
            if (reward.description.isNotBlank()) {
                Spacer(Modifier.height(TwinSpace.xs))
                Text(
                    text = reward.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TwinColors.InkSecondary
                )
            }

            if (reward.isAvailable) {
                Spacer(Modifier.height(TwinSpace.md))
                if (canRedeem) {
                    TwinDivider()
                    Spacer(Modifier.height(TwinSpace.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "星光已足够",
                            style = MaterialTheme.typography.bodySmall,
                            color = TwinColors.SagePrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(TwinSpace.xs))
                        Surface(
                            onClick = onRequestRedeem,
                            enabled = !isBusy,
                            shape = TwinShapes.pill,
                            color = TwinColors.SageContainer
                        ) {
                            Text(
                                text = "拆封约定",
                                style = MaterialTheme.typography.labelLarge,
                                color = TwinColors.SagePrimary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                            )
                        }
                    }
                } else {
                    val gap = (reward.costPoints - currentPoints).coerceAtLeast(1)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "进度 $currentPoints / ${reward.costPoints}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = TwinColors.InkTertiary
                        )
                        Text(
                            text = "还差 $gap 星光",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = TwinColors.AmberStarlight
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    TwinProgressBar(progress = progress, color = TwinColors.AmberStarlight, height = 3.dp)
                }
            } else if (reward.isRedeemed) {
                Spacer(Modifier.height(TwinSpace.md))
                TwinDivider(color = TwinColors.CoralPartner.copy(alpha = 0.16f))
                Spacer(Modifier.height(TwinSpace.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "待和 Ta 一起实现",
                        style = MaterialTheme.typography.bodySmall,
                        color = TwinColors.CoralPartner,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(TwinSpace.xs))
                    Surface(
                        onClick = onRequestFulfill,
                        enabled = !isBusy,
                        shape = TwinShapes.pill,
                        color = TwinColors.CoralPartner
                    ) {
                        Text(
                            text = "标记已兑现",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WarmRedeemCouponSheet(
    reward: RewardCoupon,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = TwinSpace.xl, vertical = TwinSpace.xs)
    ) {
        TwinSheetHeader(
            title = "拆封这份约定？",
            subtitle = "仅消耗可用星光，能量树成长等级不会降低。"
        )
        Spacer(Modifier.height(TwinSpace.lg))

        TwinCard(
            containerColor = TwinColors.AmberContainer,
            borderColor = Color.Transparent
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = reward.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TwinColors.InkPrimary,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(TwinSpace.xs))
                TwinTag(text = "${reward.costPoints} 星光", tone = TwinTone.Starlight)
            }
            if (reward.description.isNotBlank()) {
                Spacer(Modifier.height(TwinSpace.xs))
                Text(
                    text = reward.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TwinColors.InkSecondary
                )
            }
            Spacer(Modifier.height(TwinSpace.sm))
            Text(
                text = "由 ${reward.creatorName.ifBlank { "伴侣" }} 发起",
                style = MaterialTheme.typography.bodySmall,
                color = TwinColors.InkTertiary
            )
        }

        Spacer(Modifier.height(TwinSpace.xl))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TwinSpace.sm)
        ) {
            TwinSecondaryButton(text = "先留着", onClick = onDismiss, modifier = Modifier.weight(1f))
            TwinPrimaryButton(
                text = "确认兑换",
                loading = isBusy,
                onClick = onConfirm,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(TwinSpace.lg))
    }
}

@Composable
private fun NudgeTimelineRow(
    nudge: NudgeItem,
    isMine: Boolean,
    onAck: (String) -> Unit
) {
    val unreadIncoming = !isMine && !nudge.isRead
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = TwinSpace.md),
        verticalAlignment = Alignment.Top
    ) {
        TwinAvatar(
            emoji = nudge.senderAvatar,
            size = 34.dp,
            containerColor = if (unreadIncoming) TwinColors.CoralContainer else TwinColors.SurfaceMuted
        )
        Spacer(Modifier.width(TwinSpace.sm))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (unreadIncoming) {
                    PulsingDot(color = TwinColors.CoralPartner, size = 6.dp)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = if (isMine) "我轻拍了 Ta" else "${nudge.senderName.ifBlank { "Ta" }} 轻拍了我",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isMine) TwinColors.SagePrimary else TwinColors.CoralPartner,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(TwinSpace.xs))
                Text(
                    text = formatFriendlyEpoch(nudge.createdAt),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = TwinColors.InkTertiary
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = nudge.message,
                style = MaterialTheme.typography.bodyMedium,
                color = TwinColors.InkPrimary
            )
            if (!nudge.ackReply.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(width = 2.dp, height = 14.dp)
                            .clip(CircleShape)
                            .background(TwinColors.BorderStrong)
                    )
                    Spacer(Modifier.width(TwinSpace.xs))
                    Text(
                        text = "回应：${nudge.ackReply}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TwinColors.InkSecondary
                    )
                }
            } else if (unreadIncoming) {
                Spacer(Modifier.height(TwinSpace.xxs))
                Row(
                    modifier = Modifier.offset(x = (-12).dp),
                    horizontalArrangement = Arrangement.spacedBy(TwinSpace.xxs)
                ) {
                    TwinTextButton(
                        text = "收到",
                        color = TwinColors.InkSecondary,
                        onClick = { onAck("收到 💪") }
                    )
                    TwinTextButton(
                        text = "回拍一下",
                        color = TwinColors.CoralPartner,
                        onClick = { onAck("回拍一下，一起加油 ✨") }
                    )
                }
            } else if (nudge.isRead) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "已读",
                    style = MaterialTheme.typography.bodySmall,
                    color = TwinColors.InkTertiary
                )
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
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (title: String, description: String, costPoints: Int) -> Unit
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var description by remember(initialDescription) { mutableStateOf(initialDescription) }
    var costText by remember(initialCost) { mutableStateOf(initialCost.toString()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val quickSuggestions = listOf(
        Triple("周末奶茶一杯", "任意口味加双倍小料", 80),
        Triple("免洗碗一次", "今天轮到对方承包洗碗", 120),
        Triple("指定电影陪看", "周末挑一部一起看", 150)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = TwinSpace.xl, vertical = TwinSpace.xs)
    ) {
        TwinSheetHeader(
            title = if (isEditing) "编辑约定" else "新建约定",
            subtitle = if (isEditing) null else "攒够共享星光后，双方都可以拆封。"
        )

        if (!isEditing) {
            Spacer(Modifier.height(TwinSpace.lg))
            TwinOverline(text = "参考灵感")
            Spacer(Modifier.height(TwinSpace.xs))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(TwinSpace.xs),
                verticalArrangement = Arrangement.spacedBy(TwinSpace.xs)
            ) {
                quickSuggestions.forEach { (t, d, c) ->
                    TwinChip(
                        text = "$t · $c",
                        selected = title == t && costText == c.toString(),
                        onClick = {
                            title = t
                            description = d
                            costText = c.toString()
                            errorMsg = null
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(TwinSpace.lg))
        if (errorMsg != null) {
            TwinErrorBanner(message = errorMsg!!)
            Spacer(Modifier.height(TwinSpace.sm))
        }

        TwinTextField(
            value = title,
            onValueChange = { if (it.length <= 40) title = it },
            label = "约定名称",
            placeholder = "1–40 字"
        )
        Spacer(Modifier.height(TwinSpace.sm))
        TwinTextField(
            value = description,
            onValueChange = { if (it.length <= 120) description = it },
            label = "补充说明（选填）"
        )
        Spacer(Modifier.height(TwinSpace.sm))
        TwinTextField(
            value = costText,
            onValueChange = { costText = it.filter { ch -> ch.isDigit() }.take(4) },
            label = "所需星光点数",
            placeholder = "10–5000",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )

        Spacer(Modifier.height(TwinSpace.xl))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TwinSpace.sm)
        ) {
            TwinSecondaryButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f))
            TwinPrimaryButton(
                text = if (isEditing) "保存修改" else "创建约定",
                loading = isBusy,
                onClick = {
                    val trimmed = title.trim()
                    val cost = costText.toIntOrNull()
                    when {
                        trimmed.isEmpty() -> errorMsg = "请填写约定名称"
                        cost == null || cost !in 10..5000 -> errorMsg = "所需星光需在 10 到 5000 之间"
                        else -> onSubmit(trimmed, description.trim(), cost)
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(TwinSpace.lg))
    }
}
