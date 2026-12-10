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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import top.tiantaishiju.twinstudy.data.StudyRepository
import top.tiantaishiju.twinstudy.data.TwinConstants
import top.tiantaishiju.twinstudy.data.TwinHapticEvent
import top.tiantaishiju.twinstudy.data.UserProfile
import top.tiantaishiju.twinstudy.ui.components.TwinCard
import top.tiantaishiju.twinstudy.ui.components.TwinEmptyState
import top.tiantaishiju.twinstudy.ui.components.TwinErrorBanner
import top.tiantaishiju.twinstudy.ui.components.TwinTopBar
import top.tiantaishiju.twinstudy.ui.components.formatFriendlyEpoch
import top.tiantaishiju.twinstudy.ui.haptics.NoOpTwinHapticPerformer
import top.tiantaishiju.twinstudy.ui.haptics.TwinHapticPerformer
import top.tiantaishiju.twinstudy.ui.haptics.rememberTwinHaptics
import top.tiantaishiju.twinstudy.ui.theme.TwinColors
import top.tiantaishiju.twinstudy.ui.theme.TwinStudyTheme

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
                repository.refreshNudges()
                repository.refreshOverviewAndPlans(showSpinner = false)
                delay(10_000L)
            }
        }
    }

    NudgeInteractContent(
        uiState = uiState,
        haptics = haptics,
        onOpenPairing = onOpenPairing,
        onRefresh = {
            scope.launch {
                repository.refreshNudges()
                repository.refreshOverviewAndPlans(showSpinner = false)
            }
        },
        onSendNudge = { kind, message, presetKey, onSuccess ->
            scope.launch {
                val res = repository.sendNudge(kind = kind, message = message, presetKey = presetKey)
                if (res.isSuccess) onSuccess()
            }
        },
        onAckNudge = { nudgeId, reply ->
            scope.launch { repository.ackNudge(nudgeId, reply) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NudgeInteractContent(
    uiState: AppUiState,
    haptics: TwinHapticPerformer = NoOpTwinHapticPerformer,
    onOpenPairing: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onSendNudge: (kind: String, message: String, presetKey: String?, onSuccess: () -> Unit) -> Unit = { _, _, _, _ -> },
    onAckNudge: (nudgeId: String, reply: String) -> Unit = { _, _ -> }
) {
    var customMessage by remember { mutableStateOf("") }

    val couple = uiState.overview?.couple
    val isPaired = couple != null
    val myUserId = uiState.overview?.me?.profile?.id.orEmpty()
    val cooldownLeft = uiState.nudgeCooldownSecondsLeft
    val nudgesList = uiState.nudges?.items.orEmpty()
    val unreadCount = uiState.nudges?.unreadCount ?: uiState.overview?.unreadNudges?.size ?: 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TwinColors.BgCanvas)
    ) {
        TwinTopBar(
            title = "暖心互动",
            subtitle = when {
                isPaired && unreadCount > 0 -> "有 ${unreadCount} 条未读轻拍 · 每日共学日报"
                couple != null -> "并肩共学第 ${couple.pairedDays} 天 · 轻拍提醒与共学日报"
                else -> "轻拍提醒与每日共学日报"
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
                        description = "回到「共学」首页生成或输入 6 位邀请码，即可互发暖心轻拍与查看每日共学日报。",
                        actionLabel = "去配对",
                        onAction = {
                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                            onOpenPairing()
                        }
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
        date = "2026-12-10",
        headline = "今天也一起稳步向前",
        myMinutes = 45,
        partnerMinutes = 50,
        combinedMinutes = 95,
        myTasksDone = 2,
        partnerTasksDone = 1,
        highlightText = "今天累计专注 95 分钟，并肩同频共学 35 分钟 ✨",
        coStudyMinutes = 35
    )
    val nudges = listOf(
        NudgeItem("n1", "c1", "u2", "小橘", "🐰", "u1", "nudge", "cheer_up", "看到你在认真学，超棒 💛", 0.0, null, null)
    )
    return AppUiState(
        isAuthenticated = true,
        overview = CoupleOverview("2026-12-10", me, partner, couple, emptyList(), card),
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
