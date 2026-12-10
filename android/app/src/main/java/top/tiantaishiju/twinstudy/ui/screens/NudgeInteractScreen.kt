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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import top.tiantaishiju.twinstudy.data.RewardCatalog
import top.tiantaishiju.twinstudy.data.RewardCoupon
import top.tiantaishiju.twinstudy.data.RewardsResponse
import top.tiantaishiju.twinstudy.data.RewardsTab
import top.tiantaishiju.twinstudy.data.StudyRepository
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

private data class QuickNudgeTile(
    val presetKey: String,
    val emoji: String,
    val title: String,
    val caption: String,
    val message: String,
    val tint: Color,
    val accent: Color
)

private val QUICK_NUDGE_TILES = listOf(
    QuickNudgeTile(
        presetKey = "start_focus",
        emoji = "✨",
        title = "开启专注",
        caption = "该开启第一轮啦",
        message = "该开启第一轮专注啦 ✨",
        tint = TwinColors.AmberContainer.copy(alpha = 0.72f),
        accent = TwinColors.AmberStarlight
    ),
    QuickNudgeTile(
        presetKey = "join_room",
        emoji = "📚",
        title = "一起自习",
        caption = "进 25 分钟自习室",
        message = "一起进25分钟自习室吧 📚",
        tint = TwinColors.SageContainer.copy(alpha = 0.72f),
        accent = TwinColors.SagePrimary
    ),
    QuickNudgeTile(
        presetKey = "drink_water",
        emoji = "🍵",
        title = "喝水休息",
        caption = "歇一歇，我陪你",
        message = "喝口水休息一下，我陪你 🍵",
        tint = TwinColors.SurfaceMuted.copy(alpha = 0.85f),
        accent = TwinColors.InkPrimary
    ),
    QuickNudgeTile(
        presetKey = "cheer_up",
        emoji = "💛",
        title = "夸夸同桌",
        caption = "认真学习的你超棒",
        message = "看到你在认真学，超棒 💛",
        tint = TwinColors.CoralContainer.copy(alpha = 0.72f),
        accent = TwinColors.CoralPartner
    )
)

@Composable
fun NudgeInteractScreen(
    uiState: AppUiState,
    repository: StudyRepository,
    onOpenRewards: (RewardsTab) -> Unit = {},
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
        onOpenRewards = onOpenRewards,
        onOpenPairing = onOpenPairing,
        onRefresh = {
            scope.launch {
                repository.refreshNudgesAndRewards()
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
    onOpenRewards: (RewardsTab) -> Unit = {},
    onOpenPairing: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onSendNudge: (kind: String, message: String, presetKey: String?, onSuccess: () -> Unit) -> Unit = { _, _, _, _ -> },
    onAckNudge: (nudgeId: String, reply: String) -> Unit = { _, _ -> }
) {
    var customMessage by remember { mutableStateOf("") }

    val couple = uiState.overview?.couple
    val isPaired = couple != null
    val myProfile = uiState.overview?.me?.profile
    val partnerProfile = uiState.overview?.partner?.profile
    val myUserId = myProfile?.id.orEmpty()
    val myAvatar = myProfile?.avatarEmoji?.ifBlank { "🦊" } ?: "🦊"
    val partnerAvatar = partnerProfile?.avatarEmoji?.ifBlank { "🐰" } ?: "🐰"
    val partnerName = partnerProfile?.displayName?.ifBlank { "Ta" } ?: "Ta"
    val cooldownLeft = uiState.nudgeCooldownSecondsLeft
    val nudgesList = uiState.nudges?.items.orEmpty()
    val unreadCount = uiState.nudges?.unreadCount ?: uiState.overview?.unreadNudges?.size ?: 0

    val rewardsResp = uiState.rewards
    val allRewards = rewardsResp?.rewards.orEmpty()
    val shelfCount = RewardCatalog.availableShelf(allRewards).size
    val vaultCount = RewardCatalog.redeemedVault(allRewards).size
    val pendingRewardCount = if (isPaired) {
        couple?.pendingRewardCount ?: RewardCatalog.pendingCount(allRewards)
    } else {
        0
    }
    val myPoints = rewardsResp?.myStarlightPoints
        ?: couple?.myStarlightPoints
        ?: myProfile?.starlightPoints
        ?: 0
    val partnerPoints = rewardsResp?.partnerStarlightPoints
        ?: couple?.partnerStarlightPoints
        ?: partnerProfile?.starlightPoints
        ?: 0
    val sharedPoints = rewardsResp?.sharedStarlightPoints
        ?: couple?.sharedStarlightPoints
        ?: 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TwinColors.BgCanvas)
    ) {
        TwinTopBar(
            title = "暖心互动",
            subtitle = when {
                !isPaired && myPoints > 0 -> "已攒个人星光 ${myPoints}✨ · 配对后解锁互动与奖励券"
                !isPaired -> "轻拍提醒、共学日报与约定奖励券"
                unreadCount > 0 && pendingRewardCount > 0 -> "${unreadCount} 条未读轻拍 · ${pendingRewardCount} 张待兑现券"
                unreadCount > 0 -> "有 ${unreadCount} 条未读轻拍 · 并肩共学第 ${couple?.pairedDays ?: 1} 天"
                pendingRewardCount > 0 -> "有 ${pendingRewardCount} 张待兑现券 · 共学第 ${couple?.pairedDays ?: 1} 天"
                else -> "与 $partnerName 并肩共学第 ${couple?.pairedDays ?: 1} 天"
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
                        description = "回到「共学」首页生成或输入 6 位邀请码，即可互发轻拍提醒、查看每日共学日报，并进入「约定奖励券」兑换双人心愿。",
                        actionLabel = "去配对",
                        onAction = {
                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                            onOpenPairing()
                        }
                    )
                }
            } else {
                // 1. Refined Daily Co-Study Postcard
                val card = uiState.overview?.dailyCard
                if (card != null) {
                    item(key = "daily_card") {
                        DailyCoStudyPostcard(
                            card = card,
                            myAvatar = myAvatar,
                            partnerAvatar = partnerAvatar,
                            streakDays = uiState.overview.me.streakDays
                        )
                    }
                }

                // 2. Dedicated Entry Card to Rewards Screen (兑换货架 + 已兑券夹)
                item(key = "rewards_entry") {
                    RewardsEntryCard(
                        myPoints = myPoints,
                        partnerName = partnerName,
                        partnerPoints = partnerPoints,
                        sharedPoints = sharedPoints,
                        shelfCount = shelfCount,
                        vaultCount = vaultCount,
                        pendingRewardCount = pendingRewardCount,
                        hasLoadedRewards = rewardsResp != null,
                        onOpenShelf = {
                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                            onOpenRewards(RewardsTab.SHELF)
                        },
                        onOpenVault = {
                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                            onOpenRewards(RewardsTab.VAULT)
                        }
                    )
                }

                // 3. Upgraded 2x2 Quick-Action Nudge Composer
                item(key = "nudge_composer") {
                    NudgeComposerCard(
                        partnerName = partnerName,
                        cooldownLeft = cooldownLeft,
                        isBusy = uiState.isInteractBusy,
                        customMessage = customMessage,
                        onCustomMessageChange = { customMessage = it },
                        onSendPreset = { tile ->
                            haptics.perform(TwinHapticEvent.TASK_CHECK)
                            onSendNudge("nudge", tile.message, tile.presetKey) {}
                        },
                        onSendCustom = {
                            val msg = customMessage.trim()
                            if (msg.isNotEmpty()) {
                                haptics.perform(TwinHapticEvent.TASK_CHECK)
                                onSendNudge("cheer", msg, null) {
                                    customMessage = ""
                                }
                            }
                        }
                    )
                }

                // 4. Interaction Timeline Header + Cards
                item(key = "timeline_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "互动时间线",
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 17.sp
                        )
                        if (unreadCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = TwinColors.CoralContainer
                            ) {
                                Text(
                                    text = "${unreadCount} 条未读",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = TwinColors.CoralPartner,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        } else if (nudgesList.isNotEmpty()) {
                            Text(
                                text = "共 ${nudgesList.size} 条",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = TwinColors.InkTertiary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                if (nudgesList.isEmpty()) {
                    item(key = "timeline_empty") {
                        TwinEmptyState(
                            emoji = "💬",
                            title = "还没有互动记录",
                            description = "点上面的快捷轻拍卡片，给 $partnerName 发今天的第一声鼓励吧！"
                        )
                    }
                } else {
                    items(nudgesList, key = { it.id }) { nudge ->
                        NudgeTimelineCard(
                            nudge = nudge,
                            isMine = nudge.senderId == myUserId,
                            partnerName = partnerName,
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
    myAvatar: String,
    partnerAvatar: String,
    streakDays: Int
) {
    TwinCard(
        containerColor = TwinColors.AmberContainer.copy(alpha = 0.50f),
        borderColor = TwinColors.AmberStarlight.copy(alpha = 0.28f),
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = TwinColors.SurfaceCard.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, TwinColors.AmberStarlight.copy(alpha = 0.22f))
                ) {
                    Text(
                        text = "$myAvatar·$partnerAvatar",
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = card.headline,
                    style = MaterialTheme.typography.titleMedium,
                    color = TwinColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = TwinColors.SurfaceCard.copy(alpha = 0.72f)
            ) {
                Text(
                    text = card.date,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = TwinColors.InkSecondary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PostcardMetricTile(
                value = "${card.combinedMinutes}m",
                label = "双人专注",
                accent = TwinColors.SagePrimary,
                modifier = Modifier.weight(1f)
            )
            PostcardMetricTile(
                value = "${card.coStudyMinutes}m",
                label = "同频共学",
                accent = TwinColors.AmberStarlight,
                modifier = Modifier.weight(1f)
            )
            PostcardMetricTile(
                value = "${card.myTasksDone}+${card.partnerTasksDone}",
                label = "今日打卡",
                accent = TwinColors.CoralPartner,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = TwinColors.SurfaceCard.copy(alpha = 0.85f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = card.highlightText.ifBlank { "今天也要和同桌一起稳步向前 ✨" },
                    style = MaterialTheme.typography.bodySmall,
                    color = TwinColors.InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = TwinColors.CoralContainer
                ) {
                    Text(
                        text = "🔥${streakDays}天",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = TwinColors.CoralPartner,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PostcardMetricTile(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = TwinColors.SurfaceCard.copy(alpha = 0.82f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = accent,
                maxLines = 1,
                softWrap = false
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = TwinColors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RewardsEntryCard(
    myPoints: Int,
    partnerName: String,
    partnerPoints: Int,
    sharedPoints: Int,
    shelfCount: Int,
    vaultCount: Int,
    pendingRewardCount: Int,
    hasLoadedRewards: Boolean,
    onOpenShelf: () -> Unit,
    onOpenVault: () -> Unit
) {
    TwinCard(
        containerColor = TwinColors.SurfaceCard,
        borderColor = TwinColors.AmberStarlight.copy(alpha = 0.34f),
        contentPadding = PaddingValues(14.dp),
        onClick = onOpenShelf
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(TwinColors.AmberContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.CardGiftcard,
                    contentDescription = null,
                    tint = TwinColors.AmberStarlight,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "约定奖励券",
                        style = MaterialTheme.typography.titleMedium,
                        color = TwinColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (pendingRewardCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = TwinColors.CoralPartner
                        ) {
                            Text(
                                text = "待兑 $pendingRewardCount",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (hasLoadedRewards) {
                        "兑换货架 ${shelfCount} 张 · 已兑券夹 ${vaultCount} 张"
                    } else {
                        "个人池 & 共同池分池兑换 · 兑后原位补新"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = TwinColors.InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = CircleShape,
                color = TwinColors.AmberContainer.copy(alpha = 0.85f),
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "进入约定奖励券",
                        tint = TwinColors.AmberStarlight,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MiniPoolPill(
                label = "我的个人",
                value = "${myPoints}✨",
                container = TwinColors.SageContainer.copy(alpha = 0.60f),
                accent = TwinColors.SagePrimary,
                modifier = Modifier.weight(1f)
            )
            MiniPoolPill(
                label = "共同星光",
                value = "${sharedPoints}✨",
                container = TwinColors.AmberContainer.copy(alpha = 0.80f),
                accent = TwinColors.AmberStarlight,
                modifier = Modifier.weight(1f)
            )
            MiniPoolPill(
                label = "${partnerName}个人",
                value = "${partnerPoints}✨",
                container = TwinColors.CoralContainer.copy(alpha = 0.60f),
                accent = TwinColors.CoralPartner,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (pendingRewardCount > 0) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenVault),
                shape = RoundedCornerShape(12.dp),
                color = TwinColors.CoralContainer.copy(alpha = 0.68f),
                border = BorderStroke(1.dp, TwinColors.CoralPartner.copy(alpha = 0.24f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🎫 ${pendingRewardCount} 张约定券待兑现",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = TwinColors.CoralPartner,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "去已兑券夹 ›",
                        style = MaterialTheme.typography.labelMedium,
                        color = TwinColors.CoralPartner,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "兑换后自动入券夹，原位补新券",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = TwinColors.InkTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = TwinColors.SurfaceMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenVault)
                ) {
                    Text(
                        text = if (vaultCount > 0) "已兑券夹 ${vaultCount} ›" else "已兑券夹 ›",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = TwinColors.InkSecondary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniPoolPill(
    label: String,
    value: String,
    container: Color,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = container
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = TwinColors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = accent,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun NudgeComposerCard(
    partnerName: String,
    cooldownLeft: Int,
    isBusy: Boolean,
    customMessage: String,
    onCustomMessageChange: (String) -> Unit,
    onSendPreset: (QuickNudgeTile) -> Unit,
    onSendCustom: () -> Unit
) {
    TwinCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "轻拍一下 $partnerName",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "点一下发暖心提醒，隔着屏幕也并肩",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = TwinColors.InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (cooldownLeft > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = TwinColors.AmberContainer
                ) {
                    Text(
                        text = "冷却 ${cooldownLeft}s",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = TwinColors.AmberStarlight,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val enabled = cooldownLeft == 0 && !isBusy
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            QUICK_NUDGE_TILES.chunked(2).forEach { rowTiles ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowTiles.forEach { tile ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = enabled) { onSendPreset(tile) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (enabled) tile.tint else TwinColors.SurfaceMuted,
                            border = BorderStroke(
                                1.dp,
                                if (enabled) tile.accent.copy(alpha = 0.22f) else TwinColors.BorderSubtle
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = tile.emoji, fontSize = 14.sp)
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = tile.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (enabled) TwinColors.InkPrimary else TwinColors.InkSecondary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = tile.caption,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = TwinColors.InkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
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
                onValueChange = { if (it.length <= 120) onCustomMessageChange(it) },
                placeholder = {
                    Text(
                        text = "写一句鼓励或悄悄话…",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TwinColors.CoralPartner,
                    unfocusedBorderColor = TwinColors.BorderSubtle,
                    focusedContainerColor = TwinColors.BgCanvas.copy(alpha = 0.55f),
                    unfocusedContainerColor = TwinColors.BgCanvas.copy(alpha = 0.55f)
                ),
                modifier = Modifier.weight(1f)
            )
            val canSendCustom = cooldownLeft == 0 && customMessage.isNotBlank() && !isBusy
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (canSendCustom) TwinColors.CoralPartner else TwinColors.SurfaceMuted,
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = canSendCustom, onClick = onSendCustom)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NudgeTimelineCard(
    nudge: NudgeItem,
    isMine: Boolean,
    partnerName: String,
    onAck: (String) -> Unit
) {
    val isUnreadIncoming = !isMine && !nudge.isRead
    TwinCard(
        containerColor = if (isUnreadIncoming) TwinColors.CoralContainer.copy(alpha = 0.42f) else TwinColors.SurfaceCard,
        borderColor = if (isUnreadIncoming) TwinColors.CoralPartner.copy(alpha = 0.30f) else TwinColors.BorderSubtle,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (isMine) TwinColors.SageContainer else TwinColors.CoralContainer),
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isUnreadIncoming) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(TwinColors.CoralPartner)
                            )
                        }
                        Text(
                            text = if (isMine) "我轻拍了 $partnerName" else "${nudge.senderName.ifBlank { partnerName }} 轻拍了我",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isMine) TwinColors.SagePrimary else TwinColors.CoralPartner,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatFriendlyEpoch(nudge.createdAt),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = TwinColors.InkTertiary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = nudge.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TwinColors.InkPrimary
                )
                if (!nudge.ackReply.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TwinColors.SurfaceMuted
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (isMine) TwinColors.CoralPartner else TwinColors.SagePrimary)
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = "回应：${nudge.ackReply}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TwinColors.InkPrimary
                            )
                        }
                    }
                } else if (isUnreadIncoming) {
                    Spacer(modifier = Modifier.height(9.dp))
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
                                fontWeight = FontWeight.SemiBold,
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
                        text = if (isMine) "对方已读" else "已读",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = TwinColors.InkTertiary
                    )
                } else if (isMine) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "待对方查收",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = TwinColors.InkTertiary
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
        pendingRewardCount = 1,
        sharedStarlightPoints = 195,
        myStarlightPoints = 320,
        partnerStarlightPoints = 285,
        todayCoStudyMinutes = 35
    )
    val card = DailyCard(
        date = "2026-12-10",
        headline = "同桌共学日报",
        myMinutes = 45,
        partnerMinutes = 50,
        combinedMinutes = 95,
        myTasksDone = 2,
        partnerTasksDone = 1,
        highlightText = "今天累计专注 95 分钟，并肩同频共学 35 分钟 ✨",
        coStudyMinutes = 35
    )
    val rewards = listOf(
        RewardCoupon("r2", "c1", "u2", "小橘", "双人电影 / 约会一次", "", 180, "available", null, null, null, null, 200.0, "shared", sortOrder = 2),
        RewardCoupon("r1", "c1", "u1", "小绿", "周末奶茶一杯", "", 240, "available", null, null, null, null, 100.0, "personal", sortOrder = 1),
        RewardCoupon("r1_r", "c1", "u1", "小绿", "周末奶茶一杯", "", 240, "redeemed", "u1", "小绿", 1764820000.0, null, 100.0, "personal", sortOrder = 1)
    )
    val nudges = listOf(
        NudgeItem("n1", "c1", "u2", "小橘", "🐰", "u1", "nudge", "cheer_up", "看到你在认真学，超棒 💛", 0.0, null, null),
        NudgeItem("n2", "c1", "u1", "小绿", "🦊", "u2", "nudge", "join_room", "一起进25分钟自习室吧 📚", 0.0, 1.0, "收到 💪")
    )
    return AppUiState(
        isAuthenticated = true,
        overview = CoupleOverview("2026-12-10", me, partner, couple, emptyList(), card),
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
