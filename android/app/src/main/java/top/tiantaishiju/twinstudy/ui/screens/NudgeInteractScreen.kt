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
import androidx.compose.material.icons.rounded.CheckCircle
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
import top.tiantaishiju.twinstudy.data.DailyCard
import top.tiantaishiju.twinstudy.data.NudgeItem
import top.tiantaishiju.twinstudy.data.RewardCatalog
import top.tiantaishiju.twinstudy.data.RewardCoupon
import top.tiantaishiju.twinstudy.data.RewardFilter
import top.tiantaishiju.twinstudy.data.StudyRepository
import top.tiantaishiju.twinstudy.data.TwinConstants
import top.tiantaishiju.twinstudy.ui.components.TwinCard
import top.tiantaishiju.twinstudy.ui.components.TwinEmptyState
import top.tiantaishiju.twinstudy.ui.components.TwinErrorBanner
import top.tiantaishiju.twinstudy.ui.components.TwinPrimaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinSecondaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinTopBar
import top.tiantaishiju.twinstudy.ui.components.formatFriendlyEpoch
import top.tiantaishiju.twinstudy.ui.components.formatShortDate
import top.tiantaishiju.twinstudy.ui.theme.TwinColors

private data class RewardEditorState(
    val editingRewardId: String? = null,
    val initialTitle: String = "",
    val initialDescription: String = "",
    val initialCost: Int = 80
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
        TwinTopBar(
            title = "暖心互动",
            subtitle = if (rewardsResp != null && isPaired) {
                "共享星光 ${rewardsResp.starlightPoints}✨ · Lv.${rewardsResp.treeLevel} ${rewardsResp.treeStageName}"
            } else {
                "轻拍提醒、共学日报与现实奖励券"
            },
            trailing = {
                IconButton(onClick = { scope.launch { repository.refreshNudgesAndRewards() } }) {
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
                        onRetry = { scope.launch { repository.refreshNudgesAndRewards() } }
                    )
                }
            }

            if (!isPaired) {
                item(key = "unpaired_hint") {
                    TwinEmptyState(
                        emoji = "🫶",
                        title = "配对后解锁双人互动",
                        description = "配对后可以互发轻拍、共养星光树和兑换约定奖励券。",
                        actionLabel = "去配对",
                        onAction = onOpenPairing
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
                                            scope.launch {
                                                repository.sendNudge(
                                                    kind = "nudge",
                                                    message = text,
                                                    presetKey = presetKey
                                                )
                                            }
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
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (cooldownLeft == 0 && customMessage.isNotBlank() && !uiState.isInteractBusy) {
                                    TwinColors.CoralPartner
                                } else {
                                    TwinColors.SurfaceMuted
                                },
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(
                                        enabled = cooldownLeft == 0 && customMessage.isNotBlank() && !uiState.isInteractBusy
                                    ) {
                                        val msg = customMessage.trim()
                                        scope.launch {
                                            val res = repository.sendNudge(kind = "cheer", message = msg)
                                            if (res.isSuccess) customMessage = ""
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "发送提醒",
                                        tint = if (cooldownLeft == 0 && customMessage.isNotBlank()) Color.White else TwinColors.InkSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Promise Coupons section
                item(key = "rewards_header") {
                    Column {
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
                                    text = buildString {
                                        append("可用星光 ${rewardsResp?.starlightPoints ?: 0}✨")
                                        if (pendingCount > 0) append(" · $pendingCount 张待兑现")
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = TwinColors.AmberStarlight,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = TwinColors.AmberContainer,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { editorState = RewardEditorState() }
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
                                        text = "新建约定",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TwinColors.AmberStarlight,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        if (hasMultipleStatuses || allRewards.size >= 3) {
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RewardFilter.entries.forEach { filter ->
                                    val selected = selectedRewardFilter == filter
                                    val count = when (filter) {
                                        RewardFilter.ALL -> allRewards.size
                                        RewardFilter.AVAILABLE -> allRewards.count { it.isAvailable }
                                        RewardFilter.REDEEMED -> pendingCount
                                        RewardFilter.FULFILLED -> allRewards.count { it.isFulfilled }
                                    }
                                    val label = if (filter == RewardFilter.ALL || count == 0) {
                                        filter.label
                                    } else {
                                        "${filter.label} $count"
                                    }
                                    FilterChip(
                                        selected = selected,
                                        onClick = { selectedRewardFilter = filter },
                                        label = { Text(label, maxLines = 1, softWrap = false) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = TwinColors.AmberStarlight,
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
                }

                if (allRewards.isEmpty()) {
                    item(key = "rewards_empty") {
                        TwinEmptyState(
                            emoji = "🎟️",
                            title = "还没有约定奖励券",
                            description = "定一个比如「周末奶茶一杯 · 80✨」的小约定，让共学更有期待感！",
                            actionLabel = "+ 创建第一个约定",
                            onAction = { editorState = RewardEditorState() }
                        )
                    }
                } else if (visibleRewards.isEmpty()) {
                    item(key = "rewards_filter_empty") {
                        TwinEmptyState(
                            emoji = "🎟️",
                            title = "该分类下暂无约定券",
                            description = "可以切换其他分类，或者新建一张你们的小约定。"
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
                            onRequestDelete = { deletingReward = reward }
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
                                scope.launch { repository.ackNudge(nudge.id, reply) }
                            }
                        )
                    }
                }
            }
        }
    }

    // Create / Edit Reward Bottom Sheet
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

    // Warm Ticket-Unsealing Redemption Sheet (replaces cold debit/balance AlertDialog)
    val toRedeem = redeemingReward
    if (toRedeem != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { redeemingReward = null },
            sheetState = sheetState,
            containerColor = TwinColors.BgCanvas,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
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

    // Warm Fulfill Confirmation
    val toFulfill = fulfillingReward
    if (toFulfill != null) {
        AlertDialog(
            onDismissRequest = { fulfillingReward = null },
            containerColor = TwinColors.BgCanvas,
            title = { Text("这份约定已经实现啦？") },
            text = {
                Text("确认双方已经一起完成「${toFulfill.title}」，标记后将收藏为已兑现的美好记录 💛")
            },
            confirmButton = {
                TextButton(
                    enabled = !uiState.isInteractBusy,
                    onClick = {
                        val chosen = toFulfill
                        fulfillingReward = null
                        scope.launch { repository.fulfillReward(chosen) }
                    }
                ) {
                    Text("标记已兑现", color = TwinColors.SagePrimary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { fulfillingReward = null }) {
                    Text("还没呢", color = TwinColors.InkSecondary)
                }
            }
        )
    }

    // Delete Reward Confirmation
    val toDelete = deletingReward
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingReward = null },
            containerColor = TwinColors.BgCanvas,
            title = { Text("删除「${toDelete.title}」？") },
            text = {
                Text(
                    if (toDelete.isFulfilled) {
                        "将清理这条已兑现的约定记录，不会影响双方已积累的星光与能量树等级。"
                    } else {
                        "删除后双方都将不再看到这张未兑换的约定券。"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !uiState.isInteractBusy,
                    onClick = {
                        val chosen = toDelete
                        deletingReward = null
                        scope.launch { repository.deleteReward(chosen) }
                    }
                ) {
                    Text("确认删除", color = TwinColors.ErrorRed, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingReward = null }) {
                    Text("先留着", color = TwinColors.SagePrimary)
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
                color = TwinColors.InkPrimary
            )
            Text(
                text = card.date,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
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
            )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall
        )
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
    onRequestDelete: () -> Unit
) {
    var menuOpen by remember(reward.id) { mutableStateOf(false) }
    val canRedeem = reward.isAvailable && currentPoints >= reward.costPoints
    val progress = if (reward.costPoints > 0) {
        (currentPoints.toFloat() / reward.costPoints.toFloat()).coerceIn(0f, 1f)
    } else 1f

    val cardBg = when {
        reward.isRedeemed -> TwinColors.CoralContainer.copy(alpha = 0.42f)
        reward.isFulfilled -> TwinColors.SurfaceMuted.copy(alpha = 0.72f)
        else -> TwinColors.SurfaceCard
    }
    val cardBorder = when {
        reward.isRedeemed -> TwinColors.CoralPartner.copy(alpha = 0.30f)
        reward.isAvailable && canRedeem -> TwinColors.AmberStarlight.copy(alpha = 0.32f)
        else -> TwinColors.BorderSubtle
    }

    TwinCard(
        containerColor = cardBg,
        borderColor = cardBorder,
        contentPadding = PaddingValues(15.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        when {
                            reward.isRedeemed -> TwinColors.CoralContainer
                            reward.isFulfilled -> TwinColors.SageContainer
                            else -> TwinColors.AmberContainer
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (reward.isFulfilled) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = TwinColors.SagePrimary,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(
                        text = if (reward.isRedeemed) "🎁" else "🎟️",
                        fontSize = 18.sp
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = reward.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TwinColors.InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = when {
                    reward.isAvailable -> "${reward.creatorName.ifBlank { "伴侣" }} 写下的约定"
                    reward.isRedeemed -> "待兑现 · ${reward.redeemedByName ?: "伴侣"} 已收下"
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
                    color = if (reward.isRedeemed) TwinColors.CoralPartner else TwinColors.InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (reward.isFulfilled) TwinColors.SageContainer else TwinColors.AmberContainer
            ) {
                Text(
                    text = "${reward.costPoints}✨",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (reward.isFulfilled) TwinColors.SagePrimary else TwinColors.AmberStarlight,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "更多约定操作",
                        tint = TwinColors.InkSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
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
                                onRequestDelete()
                            }
                        )
                    } else if (reward.isRedeemed) {
                        DropdownMenuItem(
                            text = { Text("标记已兑现") },
                            onClick = {
                                menuOpen = false
                                onRequestFulfill()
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
                                onRequestDelete()
                            }
                        )
                    }
                }
            }
        }

        if (reward.description.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = reward.description,
                style = MaterialTheme.typography.bodyMedium,
                color = TwinColors.InkPrimary.copy(alpha = 0.88f)
            )
        }

        if (reward.isAvailable) {
            Spacer(modifier = Modifier.height(12.dp))
            if (canRedeem) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "星光已攒够，随时可以拆封 ✨",
                        style = MaterialTheme.typography.bodySmall,
                        color = TwinColors.SagePrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    TwinPrimaryButton(
                        text = "兑换约定",
                        enabled = !isBusy,
                        onClick = onRequestRedeem
                    )
                }
            } else {
                val gap = (reward.costPoints - currentPoints).coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "星光进度 $currentPoints / ${reward.costPoints}✨",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = TwinColors.InkSecondary
                        )
                        Text(
                            text = "还差 ${gap}✨",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = TwinColors.AmberStarlight
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = TwinColors.AmberStarlight.copy(alpha = 0.78f),
                        trackColor = TwinColors.SurfaceMuted,
                        strokeCap = StrokeCap.Round,
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )
                }
            }
        } else if (reward.isRedeemed) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "快和 Ta 一起实现这份小约定吧",
                    style = MaterialTheme.typography.bodySmall,
                    color = TwinColors.CoralPartner,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                TwinPrimaryButton(
                    text = "标记已兑现",
                    enabled = !isBusy,
                    containerColor = TwinColors.CoralPartner,
                    onClick = onRequestFulfill
                )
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
            .padding(horizontal = 22.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(TwinColors.AmberContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(text = "🎟️", fontSize = 28.sp)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "拆封这份小约定？",
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))

        TwinCard(
            containerColor = TwinColors.AmberContainer.copy(alpha = 0.45f),
            borderColor = TwinColors.AmberStarlight.copy(alpha = 0.25f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = reward.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TwinColors.InkPrimary,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = TwinColors.SurfaceCard
                ) {
                    Text(
                        text = "${reward.costPoints}✨",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = TwinColors.AmberStarlight,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
            if (reward.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = reward.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TwinColors.InkPrimary.copy(alpha = 0.85f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "由 ${reward.creatorName.ifBlank { "伴侣" }} 发起 · 能量树成长等级不会降低 🌿",
                style = MaterialTheme.typography.bodySmall,
                color = TwinColors.InkSecondary
            )
        }

        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TwinSecondaryButton(
                text = "先留着",
                onClick = onDismiss,
                modifier = Modifier.weight(1f)
            )
            TwinPrimaryButton(
                text = "开心兑换 ✨",
                enabled = !isBusy,
                onClick = onConfirm,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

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
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = formatFriendlyEpoch(nudge.createdAt),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = TwinColors.InkSecondary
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
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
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
                                text = "回拍 ✨",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                } else if (nudge.isRead) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "已读",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = TwinColors.InkSecondary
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
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            text = if (isEditing) "编辑约定奖励券" else "新建约定奖励券",
            style = MaterialTheme.typography.headlineMedium
        )
        if (!isEditing) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = "快捷灵感", style = MaterialTheme.typography.labelMedium)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickSuggestions.forEach { (t, d, c) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TwinColors.AmberContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                title = t
                                description = d
                                costText = c.toString()
                                errorMsg = null
                            }
                    ) {
                        Text(
                            text = "$t · ${c}✨",
                            style = MaterialTheme.typography.bodySmall,
                            color = TwinColors.AmberStarlight,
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
            label = { Text("所需星光点数（10–5000）") },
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
            TwinSecondaryButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f))
            TwinPrimaryButton(
                text = when {
                    isBusy -> "保存中…"
                    isEditing -> "保存修改"
                    else -> "上架约定券"
                },
                enabled = !isBusy,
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
        Spacer(modifier = Modifier.height(18.dp))
    }
}
