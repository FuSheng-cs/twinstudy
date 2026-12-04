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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
import top.tiantaishiju.twinstudy.data.RewardCoupon
import top.tiantaishiju.twinstudy.data.StudyRepository
import top.tiantaishiju.twinstudy.data.TwinConstants
import top.tiantaishiju.twinstudy.ui.components.TwinCard
import top.tiantaishiju.twinstudy.ui.components.TwinEmptyState
import top.tiantaishiju.twinstudy.ui.components.TwinErrorBanner
import top.tiantaishiju.twinstudy.ui.components.TwinPrimaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinSecondaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinTopBar
import top.tiantaishiju.twinstudy.ui.components.formatEpochClock
import top.tiantaishiju.twinstudy.ui.theme.TwinColors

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
    var showCreateRewardSheet by remember { mutableStateOf(false) }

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
                        actionLabel = "去配对", onAction = onOpenPairing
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
                                placeholder = { Text("写一句悄悄话或鼓励（1–120字）") },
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
                                    .size(50.dp)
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "约定奖励券",
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 17.sp
                            )
                            Text(
                                text = "当前可用星光：${rewardsResp?.starlightPoints ?: 0}✨",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = TwinColors.AmberStarlight,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = TwinColors.AmberContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showCreateRewardSheet = true }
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
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                val rewards = rewardsResp?.rewards.orEmpty()
                if (rewards.isEmpty()) {
                    item(key = "rewards_empty") {
                        TwinEmptyState(
                            emoji = "🎟️",
                            title = "还没有约定奖励券",
                            description = "定一个比如「周末奶茶一杯 · 80✨」的小约定，让共学更有期待感！",
                            actionLabel = "+ 创建第一个约定",
                            onAction = { showCreateRewardSheet = true }
                        )
                    }
                } else {
                    items(rewards, key = { it.id }) { reward ->
                        RewardCouponCard(
                            reward = reward,
                            currentPoints = rewardsResp?.starlightPoints ?: 0,
                            isBusy = uiState.isInteractBusy,
                            onRedeem = { scope.launch { repository.redeemReward(reward) } },
                            onFulfill = { scope.launch { repository.fulfillReward(reward) } }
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
                            onAck = {
                                scope.launch { repository.ackNudge(nudge.id, "收到 💪") }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showCreateRewardSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCreateRewardSheet = false },
            sheetState = sheetState,
            containerColor = TwinColors.BgCanvas,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            CreateRewardSheetContent(
                onDismiss = { showCreateRewardSheet = false },
                onSubmit = { title, desc, cost ->
                    scope.launch {
                        val res = repository.createReward(title, desc, cost)
                        if (res.isSuccess) showCreateRewardSheet = false
                    }
                }
            )
        }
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
    onRedeem: () -> Unit,
    onFulfill: () -> Unit
) {
    var confirming by remember(reward.id, reward.status) { mutableStateOf(false) }
    val canRedeem = reward.isAvailable && currentPoints >= reward.costPoints
    TwinCard(contentPadding = PaddingValues(16.dp)) {
        Text(reward.title, style = MaterialTheme.typography.titleMedium)
        if (reward.description.isNotBlank()) Text(reward.description, style = MaterialTheme.typography.bodyMedium)
        val stateLabel = when {
            reward.isAvailable -> "${reward.costPoints} 星光 · ${reward.creatorName} 发起"
            reward.isRedeemed -> "待兑现 · ${reward.redeemedByName ?: "学习伙伴"} 已兑换"
            else -> "已兑现"
        }
        Text(stateLabel, style = MaterialTheme.typography.bodySmall, color = TwinColors.AmberStarlight)
        if (reward.isAvailable) {
            Spacer(Modifier.height(8.dp))
            TwinPrimaryButton(text = if (canRedeem) "用 ${reward.costPoints} 星光兑换" else "还差 ${reward.costPoints - currentPoints} 星光",
                enabled = canRedeem && !isBusy, onClick = { confirming = true }, modifier = Modifier.align(Alignment.End))
        } else if (reward.isRedeemed) {
            TextButton(enabled = !isBusy, onClick = { confirming = true }) { Text("记录兑现") }
        }
    }
    if (confirming) {
        AlertDialog(onDismissRequest = { confirming = false }, title = { Text(if (reward.isAvailable) "兑换「${reward.title}」？" else "约定已兑现？") },
            text = { Text(if (reward.isAvailable) "将扣除 ${reward.costPoints} 共享星光，兑换后余额 ${currentPoints - reward.costPoints}。" else "确认双方已经完成「${reward.title}」，此记录将标为已兑现。") },
            confirmButton = { TextButton(enabled = !isBusy && (!reward.isAvailable || canRedeem), onClick = {
                confirming = false
                if (reward.isAvailable) onRedeem() else onFulfill()
            }) { Text(if (reward.isAvailable) "确认兑换" else "已兑现") } },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("取消") } })
    }
}

@Composable
private fun NudgeTimelineCard(
    nudge: NudgeItem,
    isMine: Boolean,
    onAck: () -> Unit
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
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = formatEpochClock(nudge.createdAt),
                        style = MaterialTheme.typography.bodySmall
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
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TwinColors.CoralPartner,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onAck)
                    ) {
                        Text(
                            text = "收到 💪",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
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
private fun CreateRewardSheetContent(
    onDismiss: () -> Unit,
    onSubmit: (title: String, description: String, costPoints: Int) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var costText by remember { mutableStateOf("80") }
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
        Text(text = "新建约定奖励券", style = MaterialTheme.typography.headlineMedium)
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
                text = "上架奖励券",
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
