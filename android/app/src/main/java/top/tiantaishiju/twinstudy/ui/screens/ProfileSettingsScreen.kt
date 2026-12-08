package top.tiantaishiju.twinstudy.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import top.tiantaishiju.twinstudy.data.TwinHapticEvent
import top.tiantaishiju.twinstudy.island.CutoutPreset
import top.tiantaishiju.twinstudy.island.DeviceRomDetector
import top.tiantaishiju.twinstudy.island.IslandSettingsNavigator
import top.tiantaishiju.twinstudy.service.FocusTimerService
import top.tiantaishiju.twinstudy.ui.components.AppUpdateDialog
import top.tiantaishiju.twinstudy.ui.components.TwinAlertDialog
import top.tiantaishiju.twinstudy.ui.components.TwinAvatar
import top.tiantaishiju.twinstudy.ui.components.TwinBanner
import top.tiantaishiju.twinstudy.ui.components.TwinCard
import top.tiantaishiju.twinstudy.ui.components.TwinChip
import top.tiantaishiju.twinstudy.ui.components.TwinDivider
import top.tiantaishiju.twinstudy.ui.components.TwinListGroup
import top.tiantaishiju.twinstudy.ui.components.TwinListItem
import top.tiantaishiju.twinstudy.ui.components.TwinOverline
import top.tiantaishiju.twinstudy.ui.components.TwinPrimaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinSecondaryButton
import top.tiantaishiju.twinstudy.ui.components.TwinTag
import top.tiantaishiju.twinstudy.ui.components.TwinTextButton
import top.tiantaishiju.twinstudy.ui.components.TwinTextField
import top.tiantaishiju.twinstudy.ui.components.TwinTone
import top.tiantaishiju.twinstudy.ui.components.TwinTopBar
import top.tiantaishiju.twinstudy.ui.haptics.rememberTwinHaptics
import top.tiantaishiju.twinstudy.ui.theme.TwinColors
import top.tiantaishiju.twinstudy.ui.theme.TwinMotion
import top.tiantaishiju.twinstudy.ui.theme.TwinShapes
import top.tiantaishiju.twinstudy.ui.theme.TwinSpace

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSettingsScreen(
    uiState: AppUiState,
    repository: StudyRepository
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = rememberTwinHaptics()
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

    val switchColors = SwitchDefaults.colors(
        checkedThumbColor = Color.White,
        checkedTrackColor = TwinColors.SagePrimary,
        uncheckedThumbColor = TwinColors.SurfaceCard,
        uncheckedTrackColor = TwinColors.SurfaceSunken,
        uncheckedBorderColor = TwinColors.BorderStrong
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TwinColors.BgCanvas)
    ) {
        TwinTopBar(
            overline = if (meProfile != null) "@${meProfile.username}" else "个人设置",
            title = "我的",
            trailing = {
                TwinTextButton(
                    text = "检查更新",
                    color = TwinColors.InkSecondary,
                    onClick = { showUpdateDialog = true }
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
            // 个人名片与折叠编辑
            item(key = "profile_editor") {
                val parsedTarget = dailyTargetText.toIntOrNull()
                val hasUnsavedChanges = meProfile == null ||
                    displayName.trim() != meProfile.displayName ||
                    selectedAvatar != meProfile.avatarEmoji ||
                    studyGoal.trim() != meProfile.studyGoal ||
                    parsedTarget != meProfile.dailyTargetMinutes

                TwinCard(modifier = Modifier.animateContentSize(TwinMotion.standard())) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TwinAvatar(
                            emoji = selectedAvatar,
                            size = 52.dp,
                            containerColor = TwinColors.SageContainer
                        )
                        Spacer(Modifier.width(TwinSpace.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayName.ifBlank { "共学伙伴" },
                                style = MaterialTheme.typography.titleLarge,
                                color = TwinColors.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (studyGoal.isNotBlank()) studyGoal else "未设置近期目标",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (studyGoal.isNotBlank()) TwinColors.InkSecondary else TwinColors.InkTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "每日目标 ${meProfile?.dailyTargetMinutes ?: (parsedTarget ?: 120)} 分钟 · 个人星光 ${meProfile?.starlightPoints ?: 0}✨",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = TwinColors.SagePrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TwinTextButton(
                            text = if (isEditingProfile) "收起" else "编辑",
                            onClick = { isEditingProfile = !isEditingProfile }
                        )
                    }

                    AnimatedVisibility(
                        visible = isEditingProfile,
                        enter = fadeIn(TwinMotion.standard()) + expandVertically(TwinMotion.standard()),
                        exit = fadeOut(TwinMotion.exit()) + shrinkVertically(TwinMotion.exit())
                    ) {
                        Column {
                            Spacer(Modifier.height(TwinSpace.md))
                            TwinDivider()
                            Spacer(Modifier.height(TwinSpace.md))

                            TwinOverline(text = "头像")
                            Spacer(Modifier.height(TwinSpace.xs))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(TwinSpace.xs),
                                verticalArrangement = Arrangement.spacedBy(TwinSpace.xs)
                            ) {
                                TwinConstants.AVATAR_EMOJIS.forEach { emoji ->
                                    val picked = emoji == selectedAvatar
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(if (picked) TwinColors.SageContainer else TwinColors.SurfaceMuted)
                                            .then(
                                                if (picked) Modifier.border(1.5.dp, TwinColors.SagePrimary, CircleShape)
                                                else Modifier
                                            )
                                            .clickable { selectedAvatar = emoji }
                                            .semantics {
                                                role = Role.RadioButton
                                                selected = picked
                                                contentDescription = "选择头像 $emoji"
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = emoji, fontSize = 19.sp)
                                    }
                                }
                            }

                            Spacer(Modifier.height(TwinSpace.md))
                            TwinTextField(
                                value = displayName,
                                onValueChange = { if (it.length <= 24) displayName = it },
                                label = "昵称"
                            )
                            Spacer(Modifier.height(TwinSpace.sm))
                            TwinTextField(
                                value = studyGoal,
                                onValueChange = { if (it.length <= 60) studyGoal = it },
                                label = "近期目标"
                            )
                            Spacer(Modifier.height(TwinSpace.sm))
                            TwinTextField(
                                value = dailyTargetText,
                                onValueChange = { dailyTargetText = it.filter { c -> c.isDigit() }.take(4) },
                                label = "每日专注目标（分钟）",
                                isError = parsedTarget !in 1..1440,
                                supportingText = "1–1440 分钟",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                            Spacer(Modifier.height(TwinSpace.lg))
                            TwinPrimaryButton(
                                text = if (!hasUnsavedChanges) "已是最新" else "保存资料",
                                loading = isSavingProfile,
                                enabled = hasUnsavedChanges && displayName.trim().isNotEmpty() && parsedTarget in 1..1440,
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

            // 共学关系
            item(key = "couple_label") {
                TwinOverline(text = "共学关系", modifier = Modifier.padding(top = TwinSpace.sm, start = 4.dp))
            }
            item(key = "couple_status") {
                val partner = uiState.overview?.partner
                val couple = uiState.overview?.couple
                TwinCard {
                    if (partner != null && couple != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TwinAvatar(
                                emoji = partner.profile.avatarEmoji,
                                size = 40.dp,
                                containerColor = TwinColors.CoralContainer
                            )
                            Spacer(Modifier.width(TwinSpace.sm))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = partner.profile.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TwinColors.InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "共学第 ${couple.pairedDays} 天 · 能量树 Lv.${couple.treeLevel}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = TwinColors.InkTertiary
                                )
                            }
                            TwinTextButton(
                                text = "解绑",
                                color = TwinColors.ErrorRed,
                                onClick = { showUnbindDialog = true }
                            )
                        }
                    } else {
                        Text(
                            text = "当前为个人自习状态，回到「共学」页即可用 6 位邀请码绑定伙伴。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TwinColors.InkSecondary
                        )
                    }
                }
            }

            // 通知与灵动岛适配
            item(key = "prefs_label") {
                TwinOverline(text = "通知与显示", modifier = Modifier.padding(top = TwinSpace.sm, start = 4.dp))
            }
            item(key = "prefs_group") {
                TwinListGroup(modifier = Modifier.animateContentSize(TwinMotion.standard())) {
                    TwinListItem(
                        title = "提醒与专注通知",
                        subtitle = "后台同步未读轻拍，并显示专注倒计时",
                        trailing = {
                            Switch(
                                checked = uiState.notificationsEnabled,
                                onCheckedChange = { enabled ->
                                    repository.setNotificationsEnabled(enabled)
                                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                colors = switchColors
                            )
                        }
                    )

                    if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        TwinBanner(
                            message = "尚未授予系统通知权限",
                            tone = TwinTone.Partner,
                            actionLabel = "去授权",
                            onAction = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.padding(bottom = TwinSpace.sm)
                        )
                    }

                    TwinDivider()

                    TwinListItem(
                        title = "计时到点震动提醒",
                        subtitle = "番茄钟完成与休息结束时轻震提示",
                        trailing = {
                            Switch(
                                checked = uiState.timerVibrationEnabled,
                                onCheckedChange = { enabled ->
                                    repository.setTimerVibrationEnabled(enabled)
                                    if (enabled) {
                                        haptics.perform(TwinHapticEvent.TAP_LIGHT)
                                    }
                                },
                                colors = switchColors
                            )
                        }
                    )

                    TwinDivider()

                    val islandChevron by animateFloatAsState(
                        if (showIslandSettings) 90f else 0f, TwinMotion.standard(), label = "islandChevron"
                    )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(TwinShapes.control)
                                .clickable { showIslandSettings = !showIslandSettings }
                                .padding(vertical = TwinSpace.md)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "灵动岛与胶囊",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TwinColors.InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(TwinSpace.xs))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = TwinColors.InkTertiary,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .rotate(islandChevron)
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "系统实况通知与前摄开孔胶囊",
                                style = MaterialTheme.typography.bodySmall,
                                color = TwinColors.InkTertiary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(6.dp))
                            TwinTag(text = romInfo.summaryTag, tone = TwinTone.Sage)
                        }

                    AnimatedVisibility(
                        visible = showIslandSettings,
                        enter = fadeIn(TwinMotion.standard()) + expandVertically(TwinMotion.standard()),
                        exit = fadeOut(TwinMotion.exit()) + shrinkVertically(TwinMotion.exit())
                    ) {
                        Column(modifier = Modifier.padding(bottom = TwinSpace.md)) {
                            TwinDivider()
                            Spacer(Modifier.height(TwinSpace.md))

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(TwinSpace.xs),
                                verticalArrangement = Arrangement.spacedBy(TwinSpace.xs)
                            ) {
                                TwinTag(
                                    text = if (hasNotifPermission) "通知已开" else "通知未开",
                                    tone = if (hasNotifPermission) TwinTone.Sage else TwinTone.Neutral
                                )
                                if (romInfo.supportsNativeLiveUpdates) {
                                    TwinTag(
                                        text = if (canPostPromoted) "系统实况已允许" else "系统实况待开启",
                                        tone = if (canPostPromoted) TwinTone.Sage else TwinTone.Neutral
                                    )
                                } else {
                                    TwinTag(text = "系统实况需 Android 16+", tone = TwinTone.Neutral)
                                }
                                TwinTag(
                                    text = if (uiState.floatingIslandEnabled && canDrawOverlay) "悬浮胶囊已就绪" else "悬浮胶囊未启用",
                                    tone = if (uiState.floatingIslandEnabled && canDrawOverlay) TwinTone.Sage else TwinTone.Neutral
                                )
                                if (romInfo.supportsNativeLiveUpdates && islandDiagnostics.lastNotificationPromotable == true) {
                                    TwinTag(text = "通知格式符合实况", tone = TwinTone.Sage)
                                }
                            }

                            Spacer(Modifier.height(TwinSpace.md))

                            TwinListItem(
                                title = "全局悬浮胶囊",
                                subtitle = "贴合前摄挖孔显示倒计时与同频状态，轻点展开控制",
                                trailing = {
                                    Switch(
                                        checked = uiState.floatingIslandEnabled && canDrawOverlay,
                                        onCheckedChange = { wantEnable ->
                                            if (wantEnable) {
                                                repository.setFloatingIslandEnabled(true)
                                                if (!canDrawOverlay) {
                                                    repository.showSnackbar("请开启「显示在其他应用上层」以贴合前摄显示")
                                                    IslandSettingsNavigator.openOverlayPermissionSettings(context)
                                                }
                                            } else {
                                                repository.setFloatingIslandEnabled(false)
                                            }
                                        },
                                        colors = switchColors
                                    )
                                }
                            )

                            Spacer(Modifier.height(TwinSpace.xs))
                            TwinOverline(text = "前摄挖孔适配")
                            Spacer(Modifier.height(TwinSpace.xs))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(TwinSpace.xs),
                                verticalArrangement = Arrangement.spacedBy(TwinSpace.xs)
                            ) {
                                CutoutPreset.entries.forEach { preset ->
                                    TwinChip(
                                        text = preset.label,
                                        selected = uiState.cutoutPreset == preset,
                                        onClick = { repository.setCutoutPreset(preset) }
                                    )
                                }
                            }

                            if (romInfo.isVivo && BuildConfig.VIVO_ATOMIC_SCENE.isNotBlank()) {
                                Spacer(Modifier.height(TwinSpace.sm))
                                TwinListItem(
                                    title = "vivo 原子岛扩展（SuperX）",
                                    subtitle = "为已开通的 vivo 服务场景提交原子通知卡片",
                                    trailing = {
                                        Switch(
                                            checked = uiState.vivoSuperxEnabled,
                                            onCheckedChange = { repository.setVivoSuperxEnabled(it) },
                                            colors = switchColors
                                        )
                                    }
                                )
                            }

                            Spacer(Modifier.height(TwinSpace.md))
                            TwinPrimaryButton(
                                text = if (islandDiagnostics.isPreviewActive) "结束灵动岛预览" else "体验 25 秒预览",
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

                            Spacer(Modifier.height(TwinSpace.xs))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(TwinSpace.xs)
                            ) {
                                TwinSecondaryButton(
                                    text = if (romInfo.supportsNativeLiveUpdates) "系统实况设置" else "通知频道",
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
                                    text = "后台保活",
                                    onClick = {
                                        IslandSettingsNavigator.openVendorKeepAliveSettings(context, romInfo.vendor)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(Modifier.height(TwinSpace.xs))
                            TwinTextButton(
                                text = if (showIslandGuide) "收起 ${romInfo.islandFeatureName} 步骤" else "查看 ${romInfo.islandFeatureName} 开启步骤",
                                color = TwinColors.InkSecondary,
                                onClick = { showIslandGuide = !showIslandGuide },
                                modifier = Modifier.offset(x = (-12).dp)
                            )

                            AnimatedVisibility(
                                visible = showIslandGuide,
                                enter = fadeIn(TwinMotion.standard()) + expandVertically(TwinMotion.standard()),
                                exit = fadeOut(TwinMotion.exit()) + shrinkVertically(TwinMotion.exit())
                            ) {
                                Surface(
                                    shape = TwinShapes.control,
                                    color = TwinColors.SurfaceMuted,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = TwinSpace.xxs)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(TwinSpace.md),
                                        verticalArrangement = Arrangement.spacedBy(TwinSpace.xs)
                                    ) {
                                        romInfo.setupGuideSteps.forEach { step ->
                                            Text(
                                                text = step,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TwinColors.InkSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 连接与账号
            item(key = "account_label") {
                TwinOverline(text = "连接与账号", modifier = Modifier.padding(top = TwinSpace.sm, start = 4.dp))
            }
            item(key = "account_group") {
                TwinListGroup(modifier = Modifier.animateContentSize(TwinMotion.standard())) {
                    val serverChevron by animateFloatAsState(
                        if (showServerPanel) 90f else 0f, TwinMotion.standard(), label = "serverChevron"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(TwinShapes.control)
                            .clickable { showServerPanel = !showServerPanel }
                            .padding(vertical = TwinSpace.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "服务器地址",
                                style = MaterialTheme.typography.bodyLarge,
                                color = TwinColors.InkPrimary
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = uiState.serverUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = TwinColors.InkTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(TwinSpace.xs))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = TwinColors.InkTertiary,
                            modifier = Modifier
                                .size(20.dp)
                                .rotate(serverChevron)
                        )
                    }

                    AnimatedVisibility(
                        visible = showServerPanel,
                        enter = fadeIn(TwinMotion.standard()) + expandVertically(TwinMotion.standard()),
                        exit = fadeOut(TwinMotion.exit()) + shrinkVertically(TwinMotion.exit())
                    ) {
                        Column(modifier = Modifier.padding(bottom = TwinSpace.md)) {
                            TwinDivider()
                            Spacer(Modifier.height(TwinSpace.md))
                            TwinTextField(
                                value = serverDraft,
                                onValueChange = { serverDraft = it },
                                label = "服务地址",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                            )
                            Spacer(Modifier.height(TwinSpace.xs))
                            Row(
                                modifier = Modifier.offset(x = (-12).dp),
                                horizontalArrangement = Arrangement.spacedBy(TwinSpace.xxs)
                            ) {
                                TwinTextButton(
                                    text = "默认云端",
                                    onClick = { serverDraft = TwinConstants.DEFAULT_SERVER_URL }
                                )
                                if (BuildConfig.DEBUG) {
                                    TwinTextButton(
                                        text = "本地调试 10.0.2.2",
                                        color = TwinColors.CoralPartner,
                                        onClick = { serverDraft = TwinConstants.DEBUG_LOCAL_URL }
                                    )
                                }
                            }
                            Spacer(Modifier.height(TwinSpace.sm))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(TwinSpace.sm),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                TwinSecondaryButton(
                                    text = "测试连接",
                                    loading = testingServer,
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
                                            onSuccess = { true to "已切换至 $it" },
                                            onFailure = { false to (it.message ?: "地址无效") }
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            serverStatus?.let { (ok, msg) ->
                                Spacer(Modifier.height(TwinSpace.sm))
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (ok) TwinColors.SagePrimary else TwinColors.ErrorRed
                                )
                            }
                        }
                    }

                    TwinDivider()

                    TwinListItem(
                        title = "应用版本",
                        trailingText = "v${BuildConfig.VERSION_NAME}",
                        showChevron = true,
                        onClick = { showUpdateDialog = true }
                    )

                    TwinDivider()

                    TwinListItem(
                        title = "退出当前账号",
                        titleColor = TwinColors.ErrorRed,
                        onClick = { showLogoutDialog = true }
                    )
                }
            }

            item(key = "footer_mark") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = TwinSpace.xs),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "同桌 Deskmate · v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = TwinColors.InkTertiary
                    )
                }
            }
        }
    }

    if (showUpdateDialog) AppUpdateDialog(onDismiss = { showUpdateDialog = false })

    if (showUnbindDialog) {
        TwinAlertDialog(
            onDismissRequest = { showUnbindDialog = false },
            title = "解除双人绑定？",
            text = buildString {
                uiState.overview?.couple?.let { couple ->
                    append("当前共同星光池 ${couple.sharedStarlightPoints} 星光")
                    couple.sharedPlanCount?.let { append("，共同计划 $it 项") }
                    couple.pendingRewardCount?.let { append("，待兑现券 $it 张") }
                    append("。\n\n")
                }
                val myPts = uiState.overview?.me?.profile?.starlightPoints ?: 0
                append("你的个人星光（${myPts}✨）、个人计划与专注记录会完整保留。解绑后，双方将不再看到这段关系的共同星光池、共学树、共同计划、约定券和互动记录；即使重新配对，共同部分也会从零开始。")
            },
            confirmLabel = "解除绑定",
            dismissLabel = "保留关系",
            destructive = true,
            onConfirm = {
                showUnbindDialog = false
                scope.launch { repository.unbindPartner() }
            }
        )
    }

    if (showLogoutDialog) {
        TwinAlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = "退出当前账号？",
            text = "退出后需要重新输入用户名和密码登录。",
            confirmLabel = "退出",
            dismissLabel = "取消",
            destructive = true,
            onConfirm = {
                showLogoutDialog = false
                scope.launch { repository.logout() }
            }
        )
    }
}
