package top.tiantaishiju.twinstudy.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import top.tiantaishiju.twinstudy.data.StudyRepository
import top.tiantaishiju.twinstudy.service.FocusTimerService
import top.tiantaishiju.twinstudy.ui.components.InAppTwinIsland
import top.tiantaishiju.twinstudy.ui.components.TwinDivider
import top.tiantaishiju.twinstudy.ui.components.rememberCameraDock
import top.tiantaishiju.twinstudy.ui.screens.FocusRoomScreen
import top.tiantaishiju.twinstudy.ui.screens.HomeDashboardScreen
import top.tiantaishiju.twinstudy.ui.screens.NudgeInteractScreen
import top.tiantaishiju.twinstudy.ui.screens.OnboardingScreen
import top.tiantaishiju.twinstudy.ui.screens.ProfileSettingsScreen
import top.tiantaishiju.twinstudy.ui.theme.TwinColors
import top.tiantaishiju.twinstudy.ui.theme.TwinMotion
import top.tiantaishiju.twinstudy.ui.theme.TwinShapes

sealed class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
) {
    data object Home : MainTab("home", "共学", Icons.AutoMirrored.Outlined.MenuBook, Icons.AutoMirrored.Rounded.MenuBook)
    data object Focus : MainTab("focus", "自习室", Icons.Outlined.Timer, Icons.Rounded.Timer)
    data object Interact : MainTab("interact", "互动", Icons.Rounded.FavoriteBorder, Icons.Rounded.Favorite)
    data object Profile : MainTab("profile", "我的", Icons.Rounded.PersonOutline, Icons.Rounded.Person)
}

private val mainTabs = listOf(
    MainTab.Home,
    MainTab.Focus,
    MainTab.Interact,
    MainTab.Profile
)

@Composable
fun TwinStudyRoot(
    repository: StudyRepository,
    requestedTabFlow: StateFlow<String?> = remember { MutableStateFlow(null) },
    onConsumeRequestedTab: () -> Unit = {}
) {
    val uiState by repository.uiState.collectAsStateWithLifecycle()
    val requestedTab by requestedTabFlow.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            repository.clearSnackbar()
        }
    }

    if (!uiState.isAuthenticated) {
        Scaffold(
            containerColor = TwinColors.BgCanvas,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { TwinSnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                OnboardingScreen(uiState = uiState, repository = repository)
            }
        }
    } else {
        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = navBackStackEntry?.destination
        var openPairing by rememberSaveable { mutableStateOf(false) }
        var pendingPlanId by rememberSaveable { mutableStateOf<String?>(null) }

        val navigateToTab: (String) -> Unit = { route ->
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        LaunchedEffect(requestedTab) {
            val target = requestedTab
            if (!target.isNullOrBlank() && mainTabs.any { it.route == target }) {
                navigateToTab(target)
                onConsumeRequestedTab()
            }
        }

        val islandDiagnostics by FocusTimerService.diagnostics.collectAsStateWithLifecycle()
        val isOnFocusTab = currentDestination?.hierarchy?.any { it.route == MainTab.Focus.route } == true
        val activeSession = uiState.focusState?.active
        val partnerActive = uiState.focusState?.partnerActive ?: uiState.overview?.partner?.activeFocus
        val previewPayload = if (activeSession?.isActive == true) null else islandDiagnostics.previewPayload
        val showInAppIsland = (!isOnFocusTab && (activeSession?.isActive == true || partnerActive?.isActive == true)) ||
            previewPayload != null

        val unreadCount = maxOf(
            uiState.overview?.unreadNudges?.size ?: 0,
            uiState.nudges?.unreadCount ?: 0
        )

        Scaffold(
            containerColor = TwinColors.BgCanvas,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { TwinSnackbarHost(snackbarHostState) },
            bottomBar = {
                TwinBottomBar(
                    currentDestination = currentDestination,
                    unreadCount = unreadCount,
                    onSelect = navigateToTab
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TwinColors.BgCanvas)
                    .padding(innerPadding)
            ) {
                val camera = rememberCameraDock(uiState.cutoutPreset)
                NavHost(
                    modifier = Modifier.padding(top = if (showInAppIsland && camera == null) 48.dp else 0.dp),
                    navController = navController,
                    startDestination = MainTab.Home.route,
                    enterTransition = { fadeIn(TwinMotion.standard(TwinMotion.MEDIUM)) },
                    exitTransition = { fadeOut(TwinMotion.exit(TwinMotion.SHORT)) },
                    popEnterTransition = { fadeIn(TwinMotion.standard(TwinMotion.MEDIUM)) },
                    popExitTransition = { fadeOut(TwinMotion.exit(TwinMotion.SHORT)) }
                ) {
                    composable(MainTab.Home.route) {
                        HomeDashboardScreen(
                            openPairing = openPairing,
                            onPairingOpened = { openPairing = false },
                            uiState = uiState,
                            repository = repository,
                            onJumpToFocus = { planId ->
                                if (activeSession?.isActive == true) {
                                    repository.showSnackbar("已有一轮专注，结束后可带入新计划")
                                } else {
                                    pendingPlanId = planId
                                }
                                navigateToTab(MainTab.Focus.route)
                            }
                        )
                    }
                    composable(MainTab.Focus.route) {
                        FocusRoomScreen(
                            uiState = uiState,
                            repository = repository,
                            initialPlanId = pendingPlanId,
                            onConsumeInitialPlan = { pendingPlanId = null }
                        )
                    }
                    composable(MainTab.Interact.route) {
                        NudgeInteractScreen(
                            uiState = uiState,
                            repository = repository,
                            onOpenPairing = {
                                openPairing = true
                                navigateToTab(MainTab.Home.route)
                            }
                        )
                    }
                    composable(MainTab.Profile.route) {
                        ProfileSettingsScreen(
                            uiState = uiState,
                            repository = repository
                        )
                    }
                }
                if (showInAppIsland) {
                    InAppTwinIsland(
                        activeSession = if (isOnFocusTab) null else activeSession,
                        liveElapsedSeconds = uiState.liveElapsedSeconds,
                        partnerActive = if (isOnFocusTab) null else partnerActive,
                        partnerName = uiState.overview?.partner?.profile?.displayName,
                        partnerAvatar = uiState.overview?.partner?.profile?.avatarEmoji,
                        isBusy = uiState.isFocusBusy,
                        onTogglePause = { scope.launch { repository.pauseOrResumeFocus() } },
                        onOpenFocusRoom = { navigateToTab(MainTab.Focus.route) },
                        onFinish = { scope.launch { repository.finishFocusSession() } },
                        dock = camera,
                        previewPayload = previewPayload,
                        onStopPreview = { repository.stopIslandPreview() }
                    )
                }
            }
        }
    }
}

/**
 * 底栏：与页面同为纸色，只用一条细线分隔。选中项换为实心图标与墨色，不加色块指示器。
 */
@Composable
private fun TwinBottomBar(
    currentDestination: NavDestination?,
    unreadCount: Int,
    onSelect: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(TwinColors.BgCanvas)
    ) {
        TwinDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .heightIn(min = 64.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            mainTabs.forEach { tab ->
                val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                TwinBottomBarItem(
                    tab = tab,
                    selected = selected,
                    badgeCount = if (tab == MainTab.Interact) unreadCount else 0,
                    onClick = { onSelect(tab.route) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TwinBottomBarItem(
    tab: MainTab,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint by animateColorAsState(
        if (selected) TwinColors.InkPrimary else TwinColors.InkTertiary,
        TwinMotion.standard(), label = "tabTint"
    )
    val a11y = if (badgeCount > 0) "${tab.label}，$badgeCount 条未读" else tab.label
    Column(
        modifier = modifier
            .fillMaxHeight()
            .heightIn(min = 64.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                this.selected = selected
                contentDescription = a11y
            }
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box {
            Icon(
                imageVector = if (selected) tab.selectedIcon else tab.icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 10.dp, y = (-4).dp)
                        .heightIn(min = 16.dp)
                        .clip(TwinShapes.pill)
                        .background(TwinColors.CoralPartner)
                        .padding(horizontal = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp),
                        color = TwinColors.OnInverse
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = tint,
            maxLines = 1,
            softWrap = false
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .size(width = if (selected) 12.dp else 0.dp, height = 2.dp)
                .clip(CircleShape)
                .background(if (selected) TwinColors.SagePrimary else TwinColors.BgCanvas)
        )
    }
}

@Composable
private fun TwinSnackbarHost(hostState: SnackbarHostState) {
    SnackbarHost(hostState = hostState) { data ->
        Snackbar(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            shape = TwinShapes.control,
            containerColor = TwinColors.InverseSurface,
            contentColor = TwinColors.OnInverse,
            action = {
                data.visuals.actionLabel?.let { label ->
                    TextButton(onClick = { data.performAction() }) {
                        Text(text = label, color = TwinColors.AmberContainer)
                    }
                }
            }
        ) {
            Text(
                text = data.visuals.message,
                style = MaterialTheme.typography.bodyMedium,
                color = TwinColors.OnInverse
            )
        }
    }
}
