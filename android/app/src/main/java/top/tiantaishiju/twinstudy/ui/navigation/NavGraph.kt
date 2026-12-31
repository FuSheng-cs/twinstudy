package top.tiantaishiju.twinstudy.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import top.tiantaishiju.twinstudy.data.RewardsTab
import top.tiantaishiju.twinstudy.data.StudyRepository
import top.tiantaishiju.twinstudy.service.FocusTimerService
import top.tiantaishiju.twinstudy.ui.components.InAppTwinIsland
import top.tiantaishiju.twinstudy.ui.components.rememberCameraDock
import top.tiantaishiju.twinstudy.ui.haptics.rememberTwinHaptics
import top.tiantaishiju.twinstudy.ui.screens.FocusRoomScreen
import top.tiantaishiju.twinstudy.ui.screens.HomeDashboardScreen
import top.tiantaishiju.twinstudy.ui.screens.NudgeInteractScreen
import top.tiantaishiju.twinstudy.ui.screens.OnboardingScreen
import top.tiantaishiju.twinstudy.ui.screens.ProfileSettingsScreen
import top.tiantaishiju.twinstudy.ui.screens.RewardsScreen
import top.tiantaishiju.twinstudy.ui.theme.TwinColors

sealed class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    data object Home : MainTab("home", "共学", Icons.AutoMirrored.Rounded.MenuBook)
    data object Focus : MainTab("focus", "自习室", Icons.Rounded.Timer)
    data object Interact : MainTab("interact", "互动", Icons.Rounded.FavoriteBorder)
    data object Profile : MainTab("profile", "我的", Icons.Rounded.PersonOutline)
}

private const val ROUTE_REWARDS = "rewards"
private const val ROUTE_REWARDS_PATTERN = "rewards?tab={tab}"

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
    val haptics = rememberTwinHaptics()

    LaunchedEffect(uiState.pendingTimerReminderHaptic) {
        val event = uiState.pendingTimerReminderHaptic ?: return@LaunchedEffect
        haptics.perform(event)
        repository.consumePendingTimerReminderHaptic()
    }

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

        val navigateToRewards: (RewardsTab) -> Unit = { initialTab ->
            navController.navigate("$ROUTE_REWARDS?tab=${initialTab.name}") {
                launchSingleTop = true
            }
        }

        LaunchedEffect(requestedTab) {
            val target = requestedTab
            if (!target.isNullOrBlank()) {
                when {
                    target == ROUTE_REWARDS -> {
                        navigateToTab(MainTab.Interact.route)
                        navigateToRewards(RewardsTab.SHELF)
                        onConsumeRequestedTab()
                    }
                    mainTabs.any { it.route == target } -> {
                        navigateToTab(target)
                        onConsumeRequestedTab()
                    }
                }
            }
        }

        val islandDiagnostics by FocusTimerService.diagnostics.collectAsStateWithLifecycle()
        val isOnFocusTab = currentDestination?.hierarchy?.any { it.route == MainTab.Focus.route } == true
        val showBottomBar = currentDestination?.route?.startsWith(ROUTE_REWARDS) != true
        val activeSession = uiState.focusState?.active
        val activeBreak = uiState.activeBreak
        val partnerActive = uiState.focusState?.partnerActive ?: uiState.overview?.partner?.activeFocus
        val previewPayload = if (activeSession?.isActive == true || activeBreak != null) null else islandDiagnostics.previewPayload
        val showInAppIsland = (!isOnFocusTab && (activeSession?.isActive == true || activeBreak != null || partnerActive?.isActive == true)) ||
            previewPayload != null

        val unreadCount = maxOf(
            uiState.overview?.unreadNudges?.size ?: 0,
            uiState.nudges?.unreadCount ?: 0
        )
        val activeCouple = uiState.overview?.couple
        val pendingRewardCount = if (activeCouple != null) {
            activeCouple.pendingRewardCount
                ?: uiState.rewards?.rewards?.count { it.isRedeemed }
                ?: 0
        } else {
            0
        }
        val interactBadgeCount = unreadCount + pendingRewardCount

        Scaffold(
            containerColor = TwinColors.BgCanvas,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { TwinSnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showBottomBar) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(TwinColors.SurfaceCard)
                    ) {
                        HorizontalDivider(thickness = 1.dp, color = TwinColors.BorderSubtle)
                        NavigationBar(
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                            containerColor = TwinColors.SurfaceCard,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets(0, 0, 0, 0)
                        ) {
                            mainTabs.forEach { tab ->
                                val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        if (tab == MainTab.Interact && interactBadgeCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(
                                                        containerColor = TwinColors.CoralPartner,
                                                        contentColor = Color.White
                                                    ) {
                                                        Text(if (interactBadgeCount > 9) "9+" else interactBadgeCount.toString())
                                                    }
                                                }
                                            ) {
                                                Icon(imageVector = tab.icon, contentDescription = tab.label)
                                            }
                                        } else {
                                            Icon(imageVector = tab.icon, contentDescription = tab.label)
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            maxLines = 1,
                                            softWrap = false,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = TwinColors.SagePrimary,
                                        selectedTextColor = TwinColors.SagePrimary,
                                        indicatorColor = TwinColors.SageContainer,
                                        unselectedIconColor = TwinColors.InkSecondary,
                                        unselectedTextColor = TwinColors.InkSecondary
                                    )
                                )
                            }
                        }
                    }
                }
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
                    enterTransition = { fadeIn(tween(180)) },
                    exitTransition = { fadeOut(tween(100)) }
                ) {
                    composable(MainTab.Home.route) {
                        HomeDashboardScreen(
                            openPairing = openPairing,
                            onPairingOpened = { openPairing = false },
                            uiState = uiState,
                            repository = repository,
                            onJumpToFocus = { planId ->
                                val running = activeSession?.takeIf { it.isActive }
                                    ?: uiState.overview?.me?.activeFocus?.takeIf { it.isActive }
                                if (running != null) {
                                    if (running.planId != planId) {
                                        repository.showSnackbar("已有一轮专注，结束后可带入新计划")
                                    }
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
                            onOpenRewards = { tab -> navigateToRewards(tab) },
                            onOpenPairing = {
                                openPairing = true
                                navigateToTab(MainTab.Home.route)
                            }
                        )
                    }
                    composable(
                        route = ROUTE_REWARDS_PATTERN,
                        arguments = listOf(
                            navArgument("tab") {
                                type = NavType.StringType
                                defaultValue = RewardsTab.SHELF.name
                            }
                        )
                    ) { backStackEntry ->
                        val tabName = backStackEntry.arguments?.getString("tab")
                        val initialTab = RewardsTab.entries.firstOrNull { it.name == tabName } ?: RewardsTab.SHELF
                        RewardsScreen(
                            uiState = uiState,
                            repository = repository,
                            initialTab = initialTab,
                            onNavigateBack = { navController.popBackStack() },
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
                        activeBreak = if (isOnFocusTab) null else activeBreak,
                        breakRemainingSeconds = uiState.breakRemainingSeconds,
                        partnerActive = if (isOnFocusTab) null else partnerActive,
                        partnerName = uiState.overview?.partner?.profile?.displayName,
                        partnerAvatar = uiState.overview?.partner?.profile?.avatarEmoji,
                        isBusy = uiState.isFocusBusy,
                        onTogglePause = { scope.launch { repository.pauseOrResumeFocus() } },
                        onOpenFocusRoom = { navigateToTab(MainTab.Focus.route) },
                        onFinish = { scope.launch { repository.finishFocusSession() } },
                        onSkipBreak = { repository.skipActiveBreak() },
                        dock = camera,
                        previewPayload = previewPayload,
                        onStopPreview = { repository.stopIslandPreview() }
                    )
                }
            }
        }
    }
}

@Composable
private fun TwinSnackbarHost(hostState: SnackbarHostState) {
    SnackbarHost(hostState = hostState) { data ->
        Snackbar(
            containerColor = TwinColors.InkPrimary,
            contentColor = Color.White,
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
                color = Color.White
            )
        }
    }
}
