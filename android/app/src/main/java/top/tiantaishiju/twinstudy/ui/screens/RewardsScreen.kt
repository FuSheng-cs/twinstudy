package top.tiantaishiju.twinstudy.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.verticalDrag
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DragIndicator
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.tiantaishiju.twinstudy.data.AppUiState
import top.tiantaishiju.twinstudy.data.CoupleOverview
import top.tiantaishiju.twinstudy.data.CoupleSummary
import top.tiantaishiju.twinstudy.data.PartnerSlotSummary
import top.tiantaishiju.twinstudy.data.RedeemedPoolFilter
import top.tiantaishiju.twinstudy.data.RewardCatalog
import top.tiantaishiju.twinstudy.data.RewardCoupon
import top.tiantaishiju.twinstudy.data.RewardPoolFilter
import top.tiantaishiju.twinstudy.data.RewardsResponse
import top.tiantaishiju.twinstudy.data.RewardsTab
import top.tiantaishiju.twinstudy.data.StudyRepository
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

@Composable
fun RewardsScreen(
    uiState: AppUiState,
    repository: StudyRepository,
    initialTab: RewardsTab = RewardsTab.SHELF,
    onNavigateBack: (() -> Unit)? = null,
    onOpenPairing: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = rememberTwinHaptics()

    LaunchedEffect(uiState.isAuthenticated, lifecycleOwner) {
        if (!uiState.isAuthenticated) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                repository.refreshRewards()
                repository.refreshOverviewAndPlans(showSpinner = false)
                delay(10_000L)
            }
        }
    }

    RewardsContent(
        uiState = uiState,
        haptics = haptics,
        initialTab = initialTab,
        onNavigateBack = onNavigateBack,
        onOpenPairing = onOpenPairing,
        onRefresh = {
            scope.launch {
                repository.refreshRewards()
                repository.refreshOverviewAndPlans(showSpinner = false)
            }
        },
        onRedeemReward = { reward ->
            scope.launch { repository.redeemReward(reward) }
        },
        onFulfillReward = { reward ->
            scope.launch { repository.fulfillReward(reward) }
        },
        onWithdrawReward = { reward ->
            scope.launch { repository.withdrawReward(reward) }
        },
        onReorderRewards = { orderedIds ->
            scope.launch { repository.reorderRewards(orderedIds) }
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
fun RewardsContent(
    uiState: AppUiState,
    haptics: TwinHapticPerformer = NoOpTwinHapticPerformer,
    initialTab: RewardsTab = RewardsTab.SHELF,
    onNavigateBack: (() -> Unit)? = null,
    onOpenPairing: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onRedeemReward: (RewardCoupon) -> Unit = {},
    onFulfillReward: (RewardCoupon) -> Unit = {},
    onWithdrawReward: (RewardCoupon) -> Unit = {},
    onReorderRewards: (List<String>) -> Unit = {},
    onDeleteReward: (RewardCoupon) -> Unit = {},
    onSubmitReward: (editingId: String?, title: String, desc: String, cost: Int, poolType: String, onSuccess: () -> Unit) -> Unit = { _, _, _, _, _, _ -> }
) {
    var selectedTab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    var selectedPoolFilter by rememberSaveable { mutableStateOf(RewardPoolFilter.ALL) }
    var selectedVaultFilter by rememberSaveable { mutableStateOf(RedeemedPoolFilter.ALL) }
    var editorState by remember { mutableStateOf<RewardEditorState?>(null) }
    var deletingReward by remember { mutableStateOf<RewardCoupon?>(null) }
    var withdrawingReward by remember { mutableStateOf<RewardCoupon?>(null) }

    val lazyListState = rememberLazyListState()
    var draggingRewardId by remember { mutableStateOf<String?>(null) }
    var dragDeltaY by remember { mutableFloatStateOf(0f) }
    var dragShelfSnapshot by remember { mutableStateOf<List<RewardCoupon>?>(null) }
    var dragInitialIds by remember { mutableStateOf<List<String>>(emptyList()) }

    val isPaired = uiState.overview?.couple != null
    val myUserId = uiState.overview?.me?.profile?.id.orEmpty()
    val partnerName = uiState.overview?.partner?.profile?.displayName?.ifBlank { "Ta" } ?: "Ta"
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

    LaunchedEffect(isPaired) {
        if (!isPaired) {
            editorState = null
            deletingReward = null
            withdrawingReward = null
        }
    }

    LaunchedEffect(isPaired, selectedTab, selectedPoolFilter) {
        draggingRewardId = null
        dragDeltaY = 0f
        dragShelfSnapshot = null
        dragInitialIds = emptyList()
    }

    val allRewards = rewardsResp?.rewards.orEmpty()
    val allShelfRewards = RewardCatalog.availableShelf(allRewards, RewardPoolFilter.ALL)
    val filteredShelfRewards = RewardCatalog.availableShelf(allRewards, selectedPoolFilter)
    val displayedShelfRewards = dragShelfSnapshot ?: filteredShelfRewards
    val canReorderShelf = displayedShelfRewards.size >= 2 && !uiState.isRewardsBusy
    val allVaultRewards = RewardCatalog.redeemedVault(allRewards, RedeemedPoolFilter.ALL)
    val filteredVaultRewards = RewardCatalog.redeemedVault(allRewards, selectedVaultFilter)
    val pendingCount = RewardCatalog.pendingCount(allRewards)
    val fulfilledCount = RewardCatalog.fulfilledCount(allRewards)

    val checkAndSwapDraggedItem: () -> Unit = {
        val currentId = draggingRewardId
        val list = dragShelfSnapshot
        if (currentId != null && list != null) {
            val fromIndex = list.indexOfFirst { it.id == currentId }
            if (fromIndex >= 0) {
                val layoutInfo = lazyListState.layoutInfo
                val spacing = layoutInfo.mainAxisItemSpacing
                val draggedInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == currentId }
                if (draggedInfo != null) {
                    val draggedCenterY = draggedInfo.offset + draggedInfo.size / 2f + dragDeltaY
                    val nextSwap = if (fromIndex < list.lastIndex) {
                        val nextId = list[fromIndex + 1].id
                        layoutInfo.visibleItemsInfo.firstOrNull { it.key == nextId }
                            ?.takeIf { draggedCenterY > it.offset + it.size / 2f }
                    } else null
                    val prevSwap = if (nextSwap == null && fromIndex > 0) {
                        val prevId = list[fromIndex - 1].id
                        layoutInfo.visibleItemsInfo.firstOrNull { it.key == prevId }
                            ?.takeIf { draggedCenterY < it.offset + it.size / 2f }
                    } else null
                    if (nextSwap != null) {
                        dragShelfSnapshot = RewardCatalog.moveItem(list, fromIndex, fromIndex + 1)
                        dragDeltaY -= (nextSwap.size + spacing)
                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                    } else if (prevSwap != null) {
                        dragShelfSnapshot = RewardCatalog.moveItem(list, fromIndex, fromIndex - 1)
                        dragDeltaY += (prevSwap.size + spacing)
                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                    }
                }
            }
        }
    }

    LaunchedEffect(draggingRewardId) {
        val activeId = draggingRewardId ?: return@LaunchedEffect
        val threshold = 140f
        while (draggingRewardId == activeId) {
            val layoutInfo = lazyListState.layoutInfo
            val draggedInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeId }
            if (draggedInfo != null) {
                val topEdge = draggedInfo.offset + dragDeltaY
                val bottomEdge = topEdge + draggedInfo.size
                val scrollStep = when {
                    topEdge < layoutInfo.viewportStartOffset + threshold -> -14f
                    bottomEdge > layoutInfo.viewportEndOffset - threshold -> 14f
                    else -> 0f
                }
                if (scrollStep != 0f) {
                    val consumed = lazyListState.scrollBy(scrollStep)
                    if (consumed != 0f) {
                        dragDeltaY += consumed
                        checkAndSwapDraggedItem()
                    }
                }
            }
            delay(16L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TwinColors.BgCanvas)
    ) {
        TwinTopBar(
            title = "约定奖励券",
            subtitle = when {
                isPaired -> "我的 ${myPoints}✨ · 共同池 ${sharedPoints}✨"
                myPoints > 0 -> "个人星光 ${myPoints}✨ · 配对后解锁兑换"
                else -> "用星光兑换双人约定，兑后原位补新"
            },
            leading = onNavigateBack?.let { back ->
                {
                    IconButton(
                        onClick = {
                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                            back()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回互动",
                            tint = TwinColors.InkPrimary
                        )
                    }
                }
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
                        contentDescription = "刷新奖励券",
                        tint = TwinColors.SagePrimary
                    )
                }
            }
        )

        LazyColumn(
            state = lazyListState,
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!uiState.rewardsError.isNullOrBlank()) {
                item(key = "rewards_error") {
                    TwinErrorBanner(
                        message = uiState.rewardsError,
                        onRetry = {
                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                            onRefresh()
                        }
                    )
                }
            }

            if (!isPaired) {
                item(key = "unpaired_rewards_hint") {
                    TwinEmptyState(
                        emoji = "🎟️",
                        title = "配对后解锁约定奖励券",
                        description = "回到「共学」首页生成或输入 6 位邀请码，即可与同桌共同上架约定券、用个人或共同星光兑换，并在「已兑券夹」核销兑现。",
                        actionLabel = "去配对",
                        onAction = {
                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                            onOpenPairing()
                        }
                    )
                }
            } else {
                item(key = "points_pool_summary") {
                    PointsPoolSummaryCard(
                        myPoints = myPoints,
                        partnerName = partnerName,
                        partnerPoints = partnerPoints,
                        sharedPoints = sharedPoints,
                        todayCoStudyMinutes = uiState.overview?.couple?.todayCoStudyMinutes ?: 0
                    )
                }

                item(key = "rewards_tab_switcher") {
                    RewardsPoolSwitcher(
                        selectedTab = selectedTab,
                        shelfCount = allShelfRewards.size,
                        vaultCount = allVaultRewards.size,
                        pendingCount = pendingCount,
                        onSelectTab = { tab ->
                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                            selectedTab = tab
                        }
                    )
                }

                if (selectedTab == RewardsTab.SHELF) {
                    item(key = "shelf_controls") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "兑换货架",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontSize = 17.sp
                                    )
                                    Text(
                                        text = "拖动左侧图标或长按调序 · 兑后原位补新",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TwinColors.InkSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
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
                                            text = "新建约定",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TwinColors.AmberStarlight,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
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

                    if (displayedShelfRewards.isEmpty()) {
                        item(key = "shelf_empty") {
                            TwinEmptyState(
                                emoji = if (selectedPoolFilter == RewardPoolFilter.SHARED) "🌟" else "🎟️",
                                title = when (selectedPoolFilter) {
                                    RewardPoolFilter.PERSONAL -> "还没有普通约定券"
                                    RewardPoolFilter.SHARED -> "还没有特殊约定券"
                                    RewardPoolFilter.ALL -> "兑换货架还是空的"
                                },
                                description = when (selectedPoolFilter) {
                                    RewardPoolFilter.SHARED -> "上架一个用「共同星光池」兑换的特殊约定，激励两人一起坐进自习室吧！"
                                    else -> "定一个普通约定（个人积分兑换）或特殊约定（共同池兑换），每次兑换后原位会自动补一张新券！"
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
                        items(displayedShelfRewards, key = { it.id }) { reward ->
                            val isDragging = draggingRewardId == reward.id
                            ShelfRewardCard(
                                reward = reward,
                                myPoints = myPoints,
                                sharedPoints = sharedPoints,
                                isBusy = uiState.isRewardsBusy,
                                canReorder = canReorderShelf,
                                isDragging = isDragging,
                                dragOffsetY = if (isDragging) dragDeltaY else 0f,
                                haptics = haptics,
                                onDragStart = {
                                    if (canReorderShelf && draggingRewardId == null) {
                                        val snapshot = filteredShelfRewards
                                        draggingRewardId = reward.id
                                        dragDeltaY = 0f
                                        dragShelfSnapshot = snapshot
                                        dragInitialIds = snapshot.map { it.id }
                                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                    }
                                },
                                onDragBy = { deltaY ->
                                    if (draggingRewardId == reward.id) {
                                        dragDeltaY += deltaY
                                        checkAndSwapDraggedItem()
                                    }
                                },
                                onDragEnd = {
                                    if (draggingRewardId == reward.id) {
                                        val finalIds = dragShelfSnapshot?.map { it.id }.orEmpty()
                                        val initialIds = dragInitialIds
                                        draggingRewardId = null
                                        dragDeltaY = 0f
                                        dragShelfSnapshot = null
                                        dragInitialIds = emptyList()
                                        if (finalIds.size >= 2 && finalIds != initialIds) {
                                            onReorderRewards(finalIds)
                                        }
                                    }
                                },
                                onDragCancel = {
                                    if (draggingRewardId == reward.id) {
                                        draggingRewardId = null
                                        dragDeltaY = 0f
                                        dragShelfSnapshot = null
                                        dragInitialIds = emptyList()
                                    }
                                },
                                onRedeem = {
                                    haptics.perform(TwinHapticEvent.FOCUS_SETTLE)
                                    onRedeemReward(reward)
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
                                onDelete = {
                                    haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                    deletingReward = reward
                                },
                                modifier = if (isDragging) {
                                    Modifier.zIndex(1f)
                                } else {
                                    Modifier.animateItem(
                                        fadeInSpec = TwinMotion.standard(),
                                        placementSpec = TwinMotion.standard(),
                                        fadeOutSpec = TwinMotion.exit()
                                    )
                                }
                            )
                        }
                    }
                } else {
                    item(key = "vault_controls") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "已兑券夹",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontSize = 17.sp
                                )
                                Text(
                                    text = "待兑现 ${pendingCount} 张 · 已兑现 ${fulfilledCount} 张",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = TwinColors.InkSecondary
                                )
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                RedeemedPoolFilter.entries.forEach { filter ->
                                    val selected = selectedVaultFilter == filter
                                    val countSuffix = when (filter) {
                                        RedeemedPoolFilter.ALL -> if (allVaultRewards.isNotEmpty()) " ${allVaultRewards.size}" else ""
                                        RedeemedPoolFilter.PENDING -> if (pendingCount > 0) " $pendingCount" else ""
                                        RedeemedPoolFilter.FULFILLED -> if (fulfilledCount > 0) " $fulfilledCount" else ""
                                    }
                                    val selectedColor = when (filter) {
                                        RedeemedPoolFilter.PENDING -> TwinColors.CoralPartner
                                        else -> TwinColors.SagePrimary
                                    }
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                            selectedVaultFilter = filter
                                        },
                                        label = {
                                            Text(
                                                text = "${filter.label}$countSuffix",
                                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = selectedColor,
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

                    if (filteredVaultRewards.isEmpty()) {
                        item(key = "vault_empty") {
                            TwinEmptyState(
                                emoji = when (selectedVaultFilter) {
                                    RedeemedPoolFilter.PENDING -> "💛"
                                    RedeemedPoolFilter.FULFILLED -> "✨"
                                    RedeemedPoolFilter.ALL -> "🎫"
                                },
                                title = when (selectedVaultFilter) {
                                    RedeemedPoolFilter.PENDING -> "目前没有待兑现的券"
                                    RedeemedPoolFilter.FULFILLED -> "还没有已兑现记录"
                                    RedeemedPoolFilter.ALL -> "已兑券夹还是空的"
                                },
                                description = when (selectedVaultFilter) {
                                    RedeemedPoolFilter.PENDING -> "已经兑换的约定都兑现完成啦，去「兑换货架」挑下一张心愿券吧！"
                                    RedeemedPoolFilter.FULFILLED -> "完成线下约定后，在「待兑现」中点击「确认兑现」即可归档留念。"
                                    RedeemedPoolFilter.ALL -> "在「兑换货架」兑换任意约定券后，已兑换的券会自动收进这里等待兑现，原位置也会补一张新券。"
                                },
                                actionLabel = if (selectedVaultFilter == RedeemedPoolFilter.FULFILLED) null else "去兑换货架",
                                onAction = if (selectedVaultFilter == RedeemedPoolFilter.FULFILLED) {
                                    null
                                } else {
                                    {
                                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                        selectedTab = RewardsTab.SHELF
                                    }
                                }
                            )
                        }
                    } else {
                        items(filteredVaultRewards, key = { it.id }) { reward ->
                            VaultRewardCard(
                                reward = reward,
                                myUserId = myUserId,
                                isBusy = uiState.isRewardsBusy,
                                haptics = haptics,
                                onFulfill = {
                                    haptics.perform(TwinHapticEvent.FOCUS_SETTLE)
                                    onFulfillReward(reward)
                                },
                                onWithdraw = {
                                    haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                    withdrawingReward = reward
                                },
                                onRelist = {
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
                isBusy = uiState.isRewardsBusy,
                haptics = haptics,
                onDismiss = { editorState = null },
                onSubmit = { title, desc, cost, poolType ->
                    onSubmitReward(currentEditor.editingRewardId, title, desc, cost, poolType) {
                        editorState = null
                        selectedTab = RewardsTab.SHELF
                    }
                }
            )
        }
    }

    val toWithdraw = withdrawingReward
    if (toWithdraw != null) {
        val payerLabel = when {
            toWithdraw.redeemedBy != null && toWithdraw.redeemedBy == myUserId -> "你"
            !toWithdraw.redeemedByName.isNullOrBlank() -> toWithdraw.redeemedByName
            else -> "伴侣"
        }
        val refundTargetText = when {
            toWithdraw.isSharedPool -> "共同星光池"
            toWithdraw.redeemedBy == myUserId -> "你的个人星光池"
            else -> "$payerLabel 的个人星光池"
        }
        AlertDialog(
            onDismissRequest = { withdrawingReward = null },
            containerColor = TwinColors.BgCanvas,
            title = { Text("撤回「${toWithdraw.title}」？") },
            text = {
                Text("撤回后将退还 ${toWithdraw.costPoints}✨ 至$refundTargetText，该待兑现记录会被移除。")
            },
            confirmButton = {
                TextButton(
                    enabled = !uiState.isRewardsBusy,
                    onClick = {
                        haptics.perform(TwinHapticEvent.WARNING_REJECT)
                        val target = toWithdraw
                        withdrawingReward = null
                        onWithdrawReward(target)
                    }
                ) {
                    Text("确认撤回", color = TwinColors.CoralPartner, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    haptics.perform(TwinHapticEvent.TAP_LIGHT)
                    withdrawingReward = null
                }) {
                    Text("保留", color = TwinColors.SagePrimary)
                }
            }
        )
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
                        "将从已兑券夹移除这条已兑现记录，不影响兑换货架上的券与能量树等级。"
                    } else {
                        "删除后，双方货架都将不再显示这张未兑换的约定券；已兑券夹中的历史记录会保留。"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !uiState.isRewardsBusy,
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
private fun RewardsPoolSwitcher(
    selectedTab: RewardsTab,
    shelfCount: Int,
    vaultCount: Int,
    pendingCount: Int,
    onSelectTab: (RewardsTab) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = TwinColors.SurfaceMuted,
        border = BorderStroke(1.dp, TwinColors.BorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            RewardsTab.entries.forEach { tab ->
                val selected = selectedTab == tab
                val bgColor by animateColorAsState(
                    targetValue = if (selected) TwinColors.SurfaceCard else Color.Transparent,
                    animationSpec = TwinMotion.standard(TwinMotion.SHORT),
                    label = "rewardsTabBg"
                )
                val count = if (tab == RewardsTab.SHELF) shelfCount else vaultCount
                val showPendingDot = tab == RewardsTab.VAULT && pendingCount > 0

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectTab(tab) },
                    shape = RoundedCornerShape(12.dp),
                    color = bgColor,
                    border = if (selected) BorderStroke(1.dp, TwinColors.BorderSubtle) else null
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) TwinColors.InkPrimary else TwinColors.InkSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = when {
                                showPendingDot -> TwinColors.CoralContainer
                                selected -> TwinColors.SageContainer
                                else -> TwinColors.SurfaceSunken
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (showPendingDot) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(TwinColors.CoralPartner)
                                    )
                                }
                                Text(
                                    text = count.toString(),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = when {
                                        showPendingDot -> TwinColors.CoralPartner
                                        selected -> TwinColors.SagePrimary
                                        else -> TwinColors.InkSecondary
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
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
private fun ShelfRewardCard(
    reward: RewardCoupon,
    myPoints: Int,
    sharedPoints: Int,
    isBusy: Boolean,
    canReorder: Boolean,
    isDragging: Boolean,
    dragOffsetY: Float,
    haptics: TwinHapticPerformer,
    onDragStart: () -> Unit,
    onDragBy: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    onRedeem: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember(reward.id) { mutableStateOf(false) }
    var itemCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragBy by rememberUpdatedState(onDragBy)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val latestOnDragCancel by rememberUpdatedState(onDragCancel)
    val handleWidthPx = with(LocalDensity.current) { 40.dp.toPx() }
    val poolBalance = if (reward.isSharedPool) sharedPoints else myPoints
    val canRedeem = reward.isAvailable && poolBalance >= reward.costPoints

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { itemCoords = it }
            .pointerInput(reward.id, canReorder) {
                if (!canReorder) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startedOnHandle = down.position.x <= handleWidthPx
                    val dragStartChange = if (startedOnHandle) {
                        awaitVerticalTouchSlopOrCancellation(down.id) { change, _ ->
                            change.consume()
                        }
                    } else {
                        awaitLongPressOrCancellation(down.id)
                    } ?: return@awaitEachGesture
                    var lastRootY = itemCoords?.localToRoot(dragStartChange.position)?.y
                        ?: dragStartChange.position.y
                    latestOnDragStart()
                    var finishedNormally = false
                    try {
                        finishedNormally = verticalDrag(dragStartChange.id) { change ->
                            val currentRootY = itemCoords?.localToRoot(change.position)?.y
                                ?: change.position.y
                            val deltaY = currentRootY - lastRootY
                            lastRootY = currentRootY
                            if (deltaY != 0f) {
                                latestOnDragBy(deltaY)
                            }
                            change.consume()
                        }
                    } finally {
                        if (finishedNormally) {
                            latestOnDragEnd()
                        } else {
                            latestOnDragCancel()
                        }
                    }
                }
            }
    ) {
        TwinCard(
            modifier = Modifier.graphicsLayer {
                translationY = if (isDragging) dragOffsetY else 0f
                scaleX = if (isDragging) 1.02f else 1f
                scaleY = if (isDragging) 1.02f else 1f
                shadowElevation = if (isDragging) 12.dp.toPx() else 0f
            },
            containerColor = if (isDragging) TwinColors.SurfaceCard else TwinColors.SurfaceCard,
            borderColor = when {
                isDragging -> TwinColors.SagePrimary.copy(alpha = 0.65f)
                reward.isSharedPool -> TwinColors.AmberStarlight.copy(alpha = 0.35f)
                else -> TwinColors.BorderSubtle
            },
            contentPadding = PaddingValues(
                start = if (canReorder) 4.dp else 14.dp,
                end = 10.dp,
                top = 14.dp,
                bottom = 14.dp
            )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (canReorder) {
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(44.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragIndicator,
                            contentDescription = "拖动调整顺序",
                            tint = if (isDragging) TwinColors.SagePrimary else TwinColors.InkTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = reward.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    RewardBadgeRow(reward = reward)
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
                    Text(
                        text = "$poolVerb · 由 ${reward.creatorName.ifBlank { "伴侣" }} 上架",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = TwinColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    val activeBtnColor = if (reward.isSharedPool) TwinColors.AmberStarlight else TwinColors.SagePrimary
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (canRedeem) activeBtnColor else TwinColors.SurfaceMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = canRedeem && !isBusy && !isDragging, onClick = onRedeem)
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

                    Spacer(modifier = Modifier.width(2.dp))
                    Box {
                        IconButton(
                            onClick = {
                                haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                menuOpen = true
                            },
                            enabled = !isBusy && !isDragging,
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
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VaultRewardCard(
    reward: RewardCoupon,
    myUserId: String,
    isBusy: Boolean,
    haptics: TwinHapticPerformer,
    onFulfill: () -> Unit,
    onWithdraw: () -> Unit,
    onRelist: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember(reward.id) { mutableStateOf(false) }
    val redeemedByLabel = when {
        reward.redeemedBy != null && reward.redeemedBy == myUserId -> "我"
        !reward.redeemedByName.isNullOrBlank() -> reward.redeemedByName
        else -> "伴侣"
    }
    val redeemedTime = reward.redeemedAt?.takeIf { it > 0.0 }?.let { formatFriendlyEpoch(it) }
    val fulfilledTime = (reward.fulfilledAt ?: reward.redeemedAt)?.takeIf { it > 0.0 }?.let { formatFriendlyEpoch(it) }

    TwinCard(
        modifier = modifier,
        containerColor = if (reward.isRedeemed) TwinColors.CoralContainer.copy(alpha = 0.22f) else TwinColors.SurfaceCard,
        borderColor = when {
            reward.isRedeemed -> TwinColors.CoralPartner.copy(alpha = 0.35f)
            reward.isSharedPool -> TwinColors.AmberStarlight.copy(alpha = 0.25f)
            else -> TwinColors.BorderSubtle
        },
        contentPadding = PaddingValues(start = 14.dp, end = 12.dp, top = 14.dp, bottom = 14.dp)
    ) {
        if (reward.isRedeemed) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = reward.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(5.dp))
                RewardBadgeRow(reward = reward)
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
                val stateHint = if (redeemedTime != null) {
                    "$redeemedByLabel 于 $redeemedTime 兑换 · 待兑现"
                } else {
                    "已由 $redeemedByLabel 兑换 · 待兑现"
                }
                Text(
                    text = stateHint,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = TwinColors.CoralPartner,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TwinColors.SurfaceCard,
                        border = BorderStroke(1.dp, TwinColors.BorderSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isBusy, onClick = onWithdraw)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "撤回兑换",
                                style = MaterialTheme.typography.labelMedium,
                                color = TwinColors.InkSecondary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = TwinColors.CoralPartner,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isBusy, onClick = onFulfill)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "确认兑现",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        } else {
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
                    RewardBadgeRow(reward = reward)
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
                    val stateHint = if (fulfilledTime != null) {
                        "$redeemedByLabel 兑换 · $fulfilledTime 已兑现 💛"
                    } else {
                        "$redeemedByLabel 兑换 · 已兑现 💛"
                    }
                    Text(
                        text = stateHint,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = TwinColors.SagePrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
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
                                contentDescription = "管理已兑现记录",
                                tint = TwinColors.InkSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            containerColor = TwinColors.SurfaceCard
                        ) {
                            DropdownMenuItem(
                                text = { Text("再上架一张") },
                                onClick = {
                                    menuOpen = false
                                    onRelist()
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RewardBadgeRow(reward: RewardCoupon) {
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
                "仅可用两人实时共同学习攒下的「共同星光池」兑换，兑后原位自动补新。"
            } else {
                "谁点击兑换就扣除谁的「个人星光」，兑后原券进已兑券夹、原位自动补新。"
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

private fun sampleRewardsUiState(): AppUiState {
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
    val rewards = listOf(
        RewardCoupon("r2", "c1", "u2", "小橘", "双人电影 / 约会一次", "一起学习攒下的共同星光限定", 180, "available", null, null, null, null, 200.0, "shared", sortOrder = 2),
        RewardCoupon("r1", "c1", "u1", "小绿", "周末奶茶一杯", "任意口味加双倍小料", 240, "available", null, null, null, null, 100.0, "personal", sortOrder = 1),
        RewardCoupon("r1_old", "c1", "u1", "小绿", "周末奶茶一杯", "任意口味加双倍小料", 240, "redeemed", "u1", "小绿", 1764820000.0, null, 100.0, "personal", sortOrder = 1),
        RewardCoupon("r0_done", "c1", "u2", "小橘", "小甜品一份", "认真学习后的小确幸", 120, "fulfilled", "u2", "小橘", 1764730000.0, 1764740000.0, 90.0, "personal", sortOrder = 0)
    )
    return AppUiState(
        isAuthenticated = true,
        overview = CoupleOverview("2026-12-10", me, partner, couple, emptyList(), null),
        rewards = RewardsResponse(195, 3, "向阳枝桠", 5000, rewards, sharedStarlightPoints = 195, myStarlightPoints = 320, partnerStarlightPoints = 285)
    )
}

@Preview(name = "Shelf_360dp_1x", widthDp = 360, fontScale = 1.0f, showBackground = true)
@Composable
private fun RewardsShelfPreview1x() {
    TwinStudyTheme {
        RewardsContent(uiState = sampleRewardsUiState(), initialTab = RewardsTab.SHELF)
    }
}

@Preview(name = "Shelf_360dp_1_3x", widthDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun RewardsShelfPreview1_3x() {
    TwinStudyTheme {
        RewardsContent(uiState = sampleRewardsUiState(), initialTab = RewardsTab.SHELF)
    }
}

@Preview(name = "Vault_360dp_1_3x", widthDp = 360, fontScale = 1.3f, showBackground = true)
@Composable
private fun RewardsVaultPreview1_3x() {
    TwinStudyTheme {
        RewardsContent(uiState = sampleRewardsUiState(), initialTab = RewardsTab.VAULT)
    }
}
