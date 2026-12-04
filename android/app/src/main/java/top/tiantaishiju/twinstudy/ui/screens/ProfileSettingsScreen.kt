package top.tiantaishiju.twinstudy.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import top.tiantaishiju.twinstudy.BuildConfig
import top.tiantaishiju.twinstudy.data.AppUiState
import top.tiantaishiju.twinstudy.data.StudyRepository
import top.tiantaishiju.twinstudy.data.TwinConstants
import top.tiantaishiju.twinstudy.island.CutoutPreset
import top.tiantaishiju.twinstudy.island.DeviceRomDetector
import top.tiantaishiju.twinstudy.island.IslandSettingsNavigator
import top.tiantaishiju.twinstudy.service.FocusTimerService
import top.tiantaishiju.twinstudy.ui.components.AppUpdateDialog
import top.tiantaishiju.twinstudy.ui.components.TwinCard
import top.tiantaishiju.twinstudy.ui.components.TwinPrimaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinSecondaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinTopBar
import top.tiantaishiju.twinstudy.ui.theme.TwinColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSettingsScreen(
    uiState: AppUiState,
    repository: StudyRepository
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val meProfile = uiState.overview?.me?.profile
    val romInfo = remember { DeviceRomDetector.detect() }
    val islandDiagnostics by FocusTimerService.diagnostics.collectAsStateWithLifecycle()

    var displayName by rememberSaveable(repository.sessionStore.getCachedUserId(), meProfile?.displayName) {
        mutableStateOf(meProfile?.displayName ?: repository.sessionStore.getCachedDisplayName())
    }
    var selectedAvatar by rememberSaveable(repository.sessionStore.getCachedUserId(), meProfile?.avatarEmoji) {
        mutableStateOf(meProfile?.avatarEmoji ?: repository.sessionStore.getCachedAvatarEmoji())
    }
    var studyGoal by rememberSaveable(repository.sessionStore.getCachedUserId(), meProfile?.studyGoal) {
        mutableStateOf(meProfile?.studyGoal ?: "")
    }
    var dailyTargetText by rememberSaveable(repository.sessionStore.getCachedUserId(), meProfile?.dailyTargetMinutes) {
        mutableStateOf((meProfile?.dailyTargetMinutes ?: 120).toString())
    }
    var isSavingProfile by remember { mutableStateOf(false) }
    var isEditingProfile by rememberSaveable { mutableStateOf(false) }

    var showUnbindDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showUpdateDialog by rememberSaveable { mutableStateOf(false) }
    var showIslandSettings by rememberSaveable { mutableStateOf(false) }
    var showIslandGuide by remember { mutableStateOf(false) }

    var showServerPanel by remember { mutableStateOf(false) }
    var serverDraft by remember(uiState.serverUrl) { mutableStateOf(uiState.serverUrl) }
    var serverStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var testingServer by remember { mutableStateOf(false) }

    var hasNotifPermission by remember {
        mutableStateOf(FocusTimerService.canPostNotifications(context))
    }
    var canPostPromoted by remember {
        mutableStateOf(IslandSettingsNavigator.canPostPromotedNotifications(context))
    }
    var canDrawOverlay by remember {
        mutableStateOf(IslandSettingsNavigator.canDrawOverlay(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = FocusTimerService.canPostNotifications(context)
                canPostPromoted = IslandSettingsNavigator.canPostPromotedNotifications(context)
                canDrawOverlay = IslandSettingsNavigator.canDrawOverlay(context)
                if (uiState.focusState?.active?.isActive == true || islandDiagnostics.isPreviewActive) {
                    FocusTimerService.refreshIslandConfig(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TwinColors.BgCanvas)
    ) {
        TwinTopBar(
            title = "我的与设置",
            subtitle = if (meProfile != null) "@${meProfile.username}" else "个人资料、陪伴关系与连接设置",
            trailing = { TextButton(onClick = { showUpdateDialog = true }) { Text("检查更新") } }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Profile summary & collapsible editor card
            item(key = "profile_editor") {
                val parsedTarget = dailyTargetText.toIntOrNull()
                val hasUnsavedChanges = meProfile == null ||
                    displayName.trim() != meProfile.displayName ||
                    selectedAvatar != meProfile.avatarEmoji ||
                    studyGoal.trim() != meProfile.studyGoal ||
                    parsedTarget != meProfile.dailyTargetMinutes

                TwinCard(modifier = Modifier.animateContentSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(TwinColors.SageContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = selectedAvatar, fontSize = 26.sp)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayName.ifBlank { "共学伙伴" },
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 18.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (studyGoal.isNotBlank()) studyGoal else "还没有设置近期目标",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "每日目标 ${meProfile?.dailyTargetMinutes ?: (parsedTarget ?: 60)} 分钟",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = TwinColors.SagePrimary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        TextButton(onClick = { isEditingProfile = !isEditingProfile }) {
                            Text(if (isEditingProfile) "收起" else "编辑资料")
                        }
                    }

                    AnimatedVisibility(visible = isEditingProfile) {
                        Column {
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(text = "更换头像伙伴", style = MaterialTheme.typography.labelMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TwinConstants.AVATAR_EMOJIS.forEach { emoji ->
                                    val picked = emoji == selectedAvatar
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(if (picked) TwinColors.SageContainer else TwinColors.SurfaceMuted)
                                            .border(
                                                width = if (picked) 2.dp else 1.dp,
                                                color = if (picked) TwinColors.SagePrimary else TwinColors.BorderSubtle,
                                                shape = CircleShape
                                            )
                                            .clickable { selectedAvatar = emoji },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = emoji, fontSize = 18.sp)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(
                                value = displayName,
                                onValueChange = { if (it.length <= 24) displayName = it },
                                label = { Text("昵称") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = studyGoal,
                                onValueChange = { if (it.length <= 60) studyGoal = it },
                                label = { Text("近期目标") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = dailyTargetText,
                                onValueChange = { dailyTargetText = it.filter { c -> c.isDigit() }.take(4) },
                                label = { Text("每日专注目标（分钟）") },
                                isError = parsedTarget !in 1..1440,
                                supportingText = { Text("1–1440 分钟") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            TwinPrimaryButton(
                                text = when {
                                    isSavingProfile -> "保存中…"
                                    !hasUnsavedChanges -> "资料已是最新"
                                    else -> "保存个人资料"
                                },
                                enabled = !isSavingProfile && hasUnsavedChanges &&
                                    displayName.trim().isNotEmpty() && parsedTarget in 1..1440,
                                onClick = {
                                    val targetMins = parsedTarget ?: return@TwinPrimaryButton
                                    dailyTargetText = targetMins.toString()
                                    scope.launch {
                                        isSavingProfile = true
                                        val res = repository.updateProfile(
                                            displayName = displayName.trim(),
                                            avatarEmoji = selectedAvatar,
                                            studyGoal = studyGoal.trim(),
                                            dailyTargetMinutes = targetMins
                                        )
                                        isSavingProfile = false
                                        if (res.isSuccess) isEditingProfile = false
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // Couple status card
            item(key = "couple_status") {
                val partner = uiState.overview?.partner
                val couple = uiState.overview?.couple
                TwinCard {
                    Text(text = "共学关系", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    if (partner != null && couple != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(text = partner.profile.avatarEmoji, fontSize = 24.sp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "已与 ${partner.profile.displayName} 绑定",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "共学第 ${couple.pairedDays} 天 · 能量树 Lv.${couple.treeLevel}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            TextButton(onClick = { showUnbindDialog = true }) {
                                Text("解除绑定", color = TwinColors.ErrorRed)
                            }
                        }
                    } else {
                        Text(
                            text = "当前处于单人自习状态，回到「共学」首页即可使用 6 位邀请码牵手配对。",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            // Notifications card
            item(key = "notifications") {
                TwinCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "想你提醒与专注通知",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "后台每 15 分钟同步未读轻拍，并显示专注倒计时通知",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = uiState.notificationsEnabled,
                            onCheckedChange = { enabled ->
                                repository.setNotificationsEnabled(enabled)
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = TwinColors.SagePrimary
                            )
                        )
                    }
                    if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Spacer(modifier = Modifier.height(10.dp))
                        TwinSecondaryButton(
                            text = "授权系统通知权限",
                            borderColor = TwinColors.CoralPartner.copy(alpha = 0.4f),
                            contentColor = TwinColors.CoralPartner,
                            onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Dynamic Island Adaptation Center (vivo OriginOS 原子岛 & Honor MagicOS 灵动胶囊)
            item(key = "island_adaptation") {
                TwinCard(modifier = Modifier.animateContentSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "灵动岛与实况胶囊适配",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "管理系统实况通知和应用的开孔胶囊",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = TwinColors.SageContainer
                        ) {
                            Text(
                                text = romInfo.summaryTag,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = TwinColors.SagePrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    TextButton(onClick = { showIslandSettings = !showIslandSettings }) {
                        Text(if (showIslandSettings) "收起实况设置" else "配置实况与悬浮显示")
                    }
                    AnimatedVisibility(visible = showIslandSettings) {
                        Column {
                            Spacer(modifier = Modifier.height(10.dp))

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IslandStatusBadge(
                                    label = if (hasNotifPermission) "通知权限：已开启" else "通知权限：未开启",
                                    ok = hasNotifPermission
                                )
                                if (romInfo.supportsNativeLiveUpdates) {
                                    IslandStatusBadge(
                                        label = if (canPostPromoted) "系统实况卡片：已允许" else "系统实况卡片：待开启",
                                        ok = canPostPromoted
                                    )
                                } else {
                                    IslandStatusBadge(
                                        label = "系统实况：Android 16+ 原生支持",
                                        ok = false
                                    )
                                }
                                IslandStatusBadge(
                                    label = if (uiState.floatingIslandEnabled && canDrawOverlay) "桌面悬浮胶囊：已就绪" else "桌面悬浮胶囊：未启用",
                                    ok = uiState.floatingIslandEnabled && canDrawOverlay
                                )
                                if (romInfo.supportsNativeLiveUpdates && islandDiagnostics.lastNotificationPromotable == true) {
                                    IslandStatusBadge(
                                        label = "通知格式符合实况条件",
                                        ok = true
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Global cutout-aligned floating island toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "全局悬浮灵动胶囊",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "贴合前摄挖孔显示倒计时与同频状态点，点击胶囊下缘 Q 弹展开控制。",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Switch(
                                    checked = uiState.floatingIslandEnabled && canDrawOverlay,
                                    onCheckedChange = { wantEnable ->
                                        if (wantEnable) {
                                            repository.setFloatingIslandEnabled(true)
                                            if (!canDrawOverlay) {
                                                repository.showSnackbar("请开启「悬浮窗 / 显示在其他应用上层」以贴合前摄显示")
                                                IslandSettingsNavigator.openOverlayPermissionSettings(context)
                                            }
                                        } else {
                                            repository.setFloatingIslandEnabled(false)
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = TwinColors.SagePrimary
                                    )
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "前摄挖孔适配模式",
                                style = MaterialTheme.typography.labelMedium,
                                color = TwinColors.InkSecondary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CutoutPreset.entries.forEach { preset ->
                                    val selected = uiState.cutoutPreset == preset
                                    FilterChip(
                                        selected = selected,
                                        onClick = { repository.setCutoutPreset(preset) },
                                        label = {
                                            Text(
                                                text = preset.label,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = TwinColors.SagePrimary,
                                            selectedLabelColor = Color.White,
                                            containerColor = TwinColors.SurfaceMuted,
                                            labelColor = TwinColors.InkPrimary
                                        )
                                    )
                                }
                            }

                            if (romInfo.isVivo && BuildConfig.VIVO_ATOMIC_SCENE.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "vivo 原子岛扩展协议（SuperX）",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "为已开通的 vivo 服务场景提交原子通知卡片",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Switch(
                                        checked = uiState.vivoSuperxEnabled,
                                        onCheckedChange = { repository.setVivoSuperxEnabled(it) },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = TwinColors.SagePrimary
                                        )
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            TwinPrimaryButton(
                                text = if (islandDiagnostics.isPreviewActive) "结束灵动岛预览" else "体验 25 秒灵动岛预览",
                                containerColor = if (islandDiagnostics.isPreviewActive) TwinColors.CoralPartner else TwinColors.SagePrimary,
                                onClick = {
                                    if (islandDiagnostics.isPreviewActive) {
                                        repository.stopIslandPreview()
                                    } else {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                        repository.startIslandPreview()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TwinSecondaryButton(
                                    text = if (romInfo.supportsNativeLiveUpdates) "系统实况设置" else "通知频道设置",
                                    onClick = {
                                        if (romInfo.supportsNativeLiveUpdates) {
                                            IslandSettingsNavigator.openPromotedNotificationSettings(context)
                                        } else {
                                            IslandSettingsNavigator.openLiveChannelSettings(
                                                context,
                                                FocusTimerService.CHANNEL_TIMER_LIVE
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                TwinSecondaryButton(
                                    text = "后台保活设置",
                                    onClick = {
                                        IslandSettingsNavigator.openVendorKeepAliveSettings(context, romInfo.vendor)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showIslandGuide = !showIslandGuide }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "查看 ${romInfo.islandFeatureName} 适配与开启步骤",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TwinColors.SagePrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Icon(
                                    imageVector = if (showIslandGuide) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = TwinColors.SagePrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            AnimatedVisibility(visible = showIslandGuide) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = TwinColors.SurfaceMuted,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        romInfo.setupGuideSteps.forEach { step ->
                                            Text(
                                                text = step,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TwinColors.InkPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Expandable server toggle
            item(key = "server_toggle") {
                TwinCard(modifier = Modifier.animateContentSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showServerPanel = !showServerPanel },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "高级：切换服务器",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = uiState.serverUrl,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = if (showServerPanel) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = TwinColors.InkSecondary
                        )
                    }

                    AnimatedVisibility(visible = showServerPanel) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            OutlinedTextField(
                                value = serverDraft,
                                onValueChange = { serverDraft = it },
                                label = { Text("服务器地址") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { serverDraft = TwinConstants.DEFAULT_SERVER_URL }) {
                                    Text("默认云端", color = TwinColors.SagePrimary)
                                }
                                if (BuildConfig.DEBUG) {
                                    TextButton(onClick = { serverDraft = TwinConstants.DEBUG_LOCAL_URL }) {
                                        Text("本地调试 10.0.2.2", color = TwinColors.CoralPartner)
                                    }
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                TwinSecondaryButton(
                                    text = if (testingServer) "检测中…" else "测试连接",
                                    enabled = !testingServer,
                                    onClick = {
                                        scope.launch {
                                            testingServer = true
                                            val res = repository.testServerConnection(serverDraft)
                                            serverStatus = res.fold(
                                                onSuccess = { true to it },
                                                onFailure = { false to (it.message ?: "连接失败") }
                                            )
                                            testingServer = false
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                TwinPrimaryButton(
                                    text = "保存地址",
                                    onClick = {
                                        val res = repository.updateServerUrl(serverDraft)
                                        serverStatus = res.fold(
                                            onSuccess = {
                                                true to "已切换服务器：$it"
                                            },
                                            onFailure = { false to (it.message ?: "地址无效") }
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (serverStatus != null) {
                                val (ok, msg) = serverStatus!!
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (ok) TwinColors.SagePrimary else TwinColors.ErrorRed
                                )
                            }
                        }
                    }
                }
            }

            // Logout button
            item(key = "logout") {
                TwinSecondaryButton(
                    text = "退出当前账号",
                    borderColor = TwinColors.ErrorRed.copy(alpha = 0.35f),
                    contentColor = TwinColors.ErrorRed,
                    onClick = { showLogoutDialog = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Subtle version footer
            item(key = "version_footer") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "双影共学 TwinStudy · v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = TwinColors.InkSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showUpdateDialog = true }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }

    if (showUpdateDialog) AppUpdateDialog(onDismiss = { showUpdateDialog = false })

    if (showUnbindDialog) {
        AlertDialog(
            onDismissRequest = { showUnbindDialog = false },
            containerColor = TwinColors.BgCanvas,
            title = { Text("确认解除双人绑定？") },
            text = { Text(buildString {
                uiState.overview?.couple?.let { couple ->
                    append("当前余额 ${couple.starlightPoints} 星光")
                    couple.sharedPlanCount?.let { append("，共同计划 $it 项") }
                    couple.pendingRewardCount?.let { append("，待兑现券 $it 张") }
                    append("。\n\n")
                }
                append("个人计划和专注记录会保留。解绑后，双方都无法再查看这段关系的共同计划、星光树、奖励券和互动记录。即使与同一人重新配对，也会从零开始。")
            }) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUnbindDialog = false
                        scope.launch { repository.unbindPartner() }
                    }
                ) {
                    Text("确认解绑", color = TwinColors.ErrorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnbindDialog = false }) {
                    Text("再想想", color = TwinColors.SagePrimary)
                }
            }
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            containerColor = TwinColors.BgCanvas,
            title = { Text("退出登录") },
            text = { Text("确定要退出当前账号吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutDialog = false
                        scope.launch { repository.logout() }
                    }
                ) {
                    Text("退出登录", color = TwinColors.ErrorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) {
                    Text("取消", color = TwinColors.SagePrimary)
                }
            }
        )
    }
}

@Composable
private fun IslandStatusBadge(
    label: String,
    ok: Boolean
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (ok) TwinColors.SageContainer else TwinColors.SurfaceMuted
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            ),
            color = if (ok) TwinColors.SagePrimary else TwinColors.InkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
