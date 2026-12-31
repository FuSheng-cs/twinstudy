package top.tiantaishiju.twinstudy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import top.tiantaishiju.twinstudy.data.AppStateReducer
import top.tiantaishiju.twinstudy.data.AppUiState
import top.tiantaishiju.twinstudy.data.CoupleOverview
import top.tiantaishiju.twinstudy.data.CoupleSummary
import top.tiantaishiju.twinstudy.data.FinishFocusResult
import top.tiantaishiju.twinstudy.data.FocusSession
import top.tiantaishiju.twinstudy.data.FocusStateResponse
import top.tiantaishiju.twinstudy.data.LinkedPlanSummary
import top.tiantaishiju.twinstudy.data.NudgeDeduplicator
import top.tiantaishiju.twinstudy.data.NudgeItem
import top.tiantaishiju.twinstudy.data.NudgesResponse
import top.tiantaishiju.twinstudy.data.PartnerSlotSummary
import top.tiantaishiju.twinstudy.data.PlanFilter
import top.tiantaishiju.twinstudy.data.PlanFiltering
import top.tiantaishiju.twinstudy.data.PlanTask
import top.tiantaishiju.twinstudy.data.PlansResponse
import top.tiantaishiju.twinstudy.data.PomodoroBreakState
import top.tiantaishiju.twinstudy.data.RedeemedPoolFilter
import top.tiantaishiju.twinstudy.data.RewardCatalog
import top.tiantaishiju.twinstudy.data.RewardCoupon
import top.tiantaishiju.twinstudy.data.RewardFilter
import top.tiantaishiju.twinstudy.data.RewardPoolFilter
import top.tiantaishiju.twinstudy.data.RewardsResponse
import top.tiantaishiju.twinstudy.data.TimerMath
import top.tiantaishiju.twinstudy.data.TreeSyncSnapshot
import top.tiantaishiju.twinstudy.data.TreeVisualCue
import top.tiantaishiju.twinstudy.data.TwinFeedbackEngine
import top.tiantaishiju.twinstudy.data.TwinHapticEvent
import top.tiantaishiju.twinstudy.data.UrlSanitizer
import top.tiantaishiju.twinstudy.data.UserProfile
import top.tiantaishiju.twinstudy.ui.components.formatFriendlyEpoch
import java.time.LocalDate
import java.time.ZoneId

class StudyStateTest {

    @Test
    fun planFilteringDeduplicatesSharedAndRespectsCategories() {
        val myPersonal = PlanTask("p_1", "c_1", "u_me", "personal", "个人背词", "英语", 30, "2026-12-04", "", false, false, 1.0)
        val partnerPersonal = PlanTask("p_2", "c_1", "u_partner", "personal", "伴侣刷题", "刷题", 45, "2026-12-04", "", false, true, 2.0)
        val shared = PlanTask("p_3", "c_1", "u_partner", "shared", "共同高数", "专业课", 60, "2026-12-04", "", true, false, 3.0)

        val response = PlansResponse(
            date = "2026-12-04",
            myTasks = listOf(myPersonal, shared),
            partnerTasks = listOf(partnerPersonal),
            sharedTasks = listOf(shared)
        )

        val all = PlanFiltering.filterTasks(response, "u_me", PlanFilter.ALL)
        assertEquals(3, all.size)

        val sharedOnly = PlanFiltering.filterTasks(response, "u_me", PlanFilter.SHARED)
        assertEquals(listOf("p_3"), sharedOnly.map { it.id })

        val mine = PlanFiltering.filterTasks(response, "u_me", PlanFilter.MINE)
        assertEquals(setOf("p_1", "p_3"), mine.map { it.id }.toSet())

        val partner = PlanFiltering.filterTasks(response, "u_me", PlanFilter.PARTNER)
        assertEquals(listOf("p_2"), partner.map { it.id })
    }

    @Test
    fun nudgeDeduplicatorBoundsTo100AndSkipsSeen() {
        val items = listOf(
            NudgeItem("n_1", "c_1", "u_2", "小希", "🐰", "u_1", "nudge", null, "msg1", 1.0, null, null),
            NudgeItem("n_2", "c_1", "u_2", "小希", "🐰", "u_1", "nudge", null, "msg2", 2.0, null, null)
        )
        val unseen = NudgeDeduplicator.filterUnseen(items, listOf("n_1"))
        assertEquals(listOf("n_2"), unseen.map { it.id })

        val existing = (1..98).map { "old_$it" }
        val updated = NudgeDeduplicator.appendSeen(existing, listOf("new_1", "new_2", "new_3", "new_4"))
        assertEquals(NudgeDeduplicator.MAX_SEEN, updated.size)
        assertEquals("new_4", updated.last())
        assertFalse(updated.contains("old_1"))
    }

    @Test
    fun urlSanitizerEnforcesHttpsInReleaseAndAllowsLocalInDebug() {
        assertTrue(UrlSanitizer.sanitize("https://tiantaishiju.top/twinstudy/", isDebugBuild = false).isSuccess)
        assertEquals(
            "https://tiantaishiju.top/twinstudy",
            UrlSanitizer.sanitize("https://tiantaishiju.top/twinstudy/", isDebugBuild = false).getOrNull()
        )
        assertTrue(UrlSanitizer.sanitize("http://10.0.2.2:47870", isDebugBuild = false).isFailure)
        assertTrue(UrlSanitizer.sanitize("http://10.0.2.2:47870/", isDebugBuild = true).isSuccess)
        assertTrue(UrlSanitizer.sanitize("http://evil.example.com", isDebugBuild = true).isFailure)
        assertTrue(UrlSanitizer.sanitize("https://user:pass@tiantaishiju.top", isDebugBuild = true).isFailure)
    }

    @Test
    fun appStateReducerHandlesUnauthorizedAndAnchoring() {
        val initial = AppUiState(
            isAuthenticated = true,
            serverUrl = "https://tiantaishiju.top/twinstudy",
            notificationsEnabled = false,
            liveElapsedSeconds = 500
        )
        val after401 = AppStateReducer.onUnauthorized(initial)
        assertFalse(after401.isAuthenticated)
        assertEquals("登录状态已过期，请重新登录", after401.authNotice)
        assertEquals("https://tiantaishiju.top/twinstudy", after401.serverUrl)
        assertFalse(after401.notificationsEnabled)
        assertEquals(0, after401.liveElapsedSeconds)
        assertNull(after401.overview)

        val session = FocusSession(
            id = "f_1", userId = "u_1", coupleId = null, planId = null,
            subject = "英语", mode = "pomodoro", plannedMinutes = 25,
            status = "running", startedAt = 1.0, lastResumedAt = 1.0,
            accumulatedSeconds = 120, elapsedSeconds = 120, endedAt = null,
            earnedPoints = 0, note = ""
        )
        val anchored = AppStateReducer.withAnchoredSession(initial, session, nowRealtimeMs = 45_000L)
        assertEquals(45_000L, anchored.timerAnchorRealtimeMs)
        assertEquals(120, anchored.timerAnchorBaseSeconds)
        assertEquals(120, anchored.liveElapsedSeconds)
    }

    @Test
    fun offlinePomodoroAutoFinishFailureStopsRepeatedRetries() {
        val completedPomodoro = FocusSession(
            id = "f_pomo", userId = "u_1", coupleId = "c_1", planId = null,
            subject = "高数", mode = "pomodoro", plannedMinutes = 25,
            status = "running", startedAt = 1.0, lastResumedAt = 1.0,
            accumulatedSeconds = 1500, elapsedSeconds = 1500, endedAt = null,
            earnedPoints = 0, note = ""
        )
        val runningState = AppUiState(
            isAuthenticated = true,
            focusState = FocusStateResponse(
                active = completedPomodoro,
                partnerActive = null,
                todaySessions = emptyList(),
                todayTotalMinutes = 0,
                partnerTodayMinutes = 0
            ),
            liveElapsedSeconds = 1500
        )

        // First trigger at 00:00 should be allowed
        assertTrue(AppStateReducer.shouldTriggerAutoFinish(runningState, 1500, inFlightSessionId = null))
        // While in-flight, duplicate tick must not trigger again
        assertFalse(AppStateReducer.shouldTriggerAutoFinish(runningState, 1500, inFlightSessionId = "f_pomo"))

        // After network failure, pendingOfflineFinishSessionId is set -> ticker must NOT retry automatically
        val failedState = AppStateReducer.onFinishFailure(runningState, "f_pomo", "网络连接失败")
        assertFalse(failedState.isFocusBusy)
        assertEquals("f_pomo", failedState.pendingOfflineFinishSessionId)
        assertTrue(failedState.focusError!!.contains("重试"))
        assertFalse(AppStateReducer.shouldTriggerAutoFinish(failedState, 1500, inFlightSessionId = null))
        assertFalse(AppStateReducer.shouldTriggerAutoFinish(failedState, 1500, inFlightSessionId = "f_pomo"))
    }

    @Test
    fun rewardCatalogPrioritizesRedeemedThenAvailableThenFulfilled() {
        val fulfilled = RewardCoupon("r_f", "c", "u1", "A", "电影", "", 150, "fulfilled", "u2", "B", 200.0, 210.0, 300.0, "shared")
        val availOld = RewardCoupon("r_a1", "c", "u1", "A", "奶茶", "", 80, "available", null, null, null, null, 100.0, "personal")
        val availNew = RewardCoupon("r_a2", "c", "u2", "B", "散步", "", 50, "available", null, null, null, null, 400.0, "shared")
        val redeemed = RewardCoupon("r_r", "c", "u1", "A", "请吃饭", "", 500, "redeemed", "u2", "B", 250.0, null, 150.0, "personal")

        val all = RewardCatalog.filterAndSort(listOf(fulfilled, availOld, availNew, redeemed), RewardFilter.ALL)
        assertEquals(listOf("r_r", "r_a2", "r_a1", "r_f"), all.map { it.id })
        assertEquals(listOf("r_a2", "r_a1"), RewardCatalog.filterAndSort(all, RewardFilter.AVAILABLE).map { it.id })
        assertEquals(listOf("r_r"), RewardCatalog.filterAndSort(all, RewardFilter.REDEEMED).map { it.id })
        assertEquals(listOf("r_f"), RewardCatalog.filterAndSort(all, RewardFilter.FULFILLED).map { it.id })

        assertEquals(listOf("r_r", "r_a1"), RewardCatalog.filterByPool(all, RewardPoolFilter.PERSONAL).map { it.id })
        assertEquals(listOf("r_a2", "r_f"), RewardCatalog.filterByPool(all, RewardPoolFilter.SHARED).map { it.id })
    }

    @Test
    fun rewardCatalogSeparatesShelfBySortOrderAndRedeemedVaultByStatusAndTime() {
        val shelfBottom = RewardCoupon("s_1", "c", "u1", "A", "零食", "", 80, "available", null, null, null, null, 100.0, "personal", sortOrder = 1)
        val shelfMidRepl = RewardCoupon("s_2_new", "c", "u1", "A", "奶茶", "", 120, "available", null, null, null, null, 150.0, "personal", sortOrder = 2)
        val shelfTop = RewardCoupon("s_3", "c", "u2", "B", "电影", "", 180, "available", null, null, null, null, 200.0, "shared", sortOrder = 3)
        val redeemedOlder = RewardCoupon("v_r1", "c", "u1", "A", "奶茶", "", 120, "redeemed", "u1", "A", 300.0, null, 150.0, "personal", sortOrder = 2)
        val redeemedNewer = RewardCoupon("v_r2", "c", "u2", "B", "电影", "", 180, "redeemed", "u2", "B", 500.0, null, 200.0, "shared", sortOrder = 3)
        val fulfilledOlder = RewardCoupon("v_f1", "c", "u1", "A", "零食", "", 80, "fulfilled", "u1", "A", 210.0, 220.0, 100.0, "personal", sortOrder = 1)
        val fulfilledNewer = RewardCoupon("v_f2", "c", "u1", "A", "奶茶", "", 120, "fulfilled", "u2", "B", 250.0, 400.0, 150.0, "personal", sortOrder = 2)

        val mixed = listOf(fulfilledOlder, shelfBottom, redeemedOlder, shelfTop, fulfilledNewer, shelfMidRepl, redeemedNewer)

        // Shelf contains ONLY available coupons in exact sortOrder DESC (original slot preserved!).
        assertEquals(listOf("s_3", "s_2_new", "s_1"), RewardCatalog.availableShelf(mixed).map { it.id })
        assertEquals(listOf("s_2_new", "s_1"), RewardCatalog.availableShelf(mixed, RewardPoolFilter.PERSONAL).map { it.id })
        assertEquals(listOf("s_3"), RewardCatalog.availableShelf(mixed, RewardPoolFilter.SHARED).map { it.id })

        // Vault contains ONLY redeemed + fulfilled coupons: pending first (newest redeemed first), then fulfilled (newest fulfilled first).
        assertEquals(listOf("v_r2", "v_r1", "v_f2", "v_f1"), RewardCatalog.redeemedVault(mixed, RedeemedPoolFilter.ALL).map { it.id })
        assertEquals(listOf("v_r2", "v_r1"), RewardCatalog.redeemedVault(mixed, RedeemedPoolFilter.PENDING).map { it.id })
        assertEquals(listOf("v_f2", "v_f1"), RewardCatalog.redeemedVault(mixed, RedeemedPoolFilter.FULFILLED).map { it.id })
        assertEquals(2, RewardCatalog.pendingCount(mixed))
        assertEquals(2, RewardCatalog.fulfilledCount(mixed))
    }

    @Test
    fun rewardCatalogMoveAndLocalShelfOrderPreserveFilteredSlots() {
        val p1 = RewardCoupon("p1", "c", "u1", "A", "P1", "", 10, "available", null, null, null, null, 10.0, "personal", sortOrder = 4)
        val s1 = RewardCoupon("s1", "c", "u1", "A", "S1", "", 10, "available", null, null, null, null, 20.0, "shared", sortOrder = 3)
        val p2 = RewardCoupon("p2", "c", "u2", "B", "P2", "", 10, "available", null, null, null, null, 30.0, "personal", sortOrder = 2)
        val s2 = RewardCoupon("s2", "c", "u2", "B", "S2", "", 10, "available", null, null, null, null, 40.0, "shared", sortOrder = 1)
        val vault = RewardCoupon("v1", "c", "u1", "A", "V1", "", 10, "redeemed", "u1", "A", 50.0, null, 5.0, "personal", sortOrder = 99)

        val shelf = listOf(p1, s1, p2, s2)
        assertEquals(listOf("s1", "p1", "p2", "s2"), RewardCatalog.moveItem(shelf, 0, 1).map { it.id })
        assertEquals(listOf("p1", "s1", "p2", "s2"), RewardCatalog.moveItem(shelf, 0, 9).map { it.id })

        val mixed = listOf(vault, s2, p2, s1, p1)
        // Reorder full shelf -> [s2, p1, s1, p2]
        val fullReordered = RewardCatalog.applyLocalShelfOrder(mixed, listOf("s2", "p1", "s1", "p2"))
        assertEquals(listOf("s2", "p1", "s1", "p2"), RewardCatalog.availableShelf(fullReordered).map { it.id })
        assertEquals(99, fullReordered.first { it.id == "v1" }.sortOrder)

        // Filtered subset reorder: swap only personal [p1, p2] -> [p2, p1] while preserving shared slots s2 (0) and s1 (2)
        val subsetReordered = RewardCatalog.applyLocalShelfOrder(fullReordered, listOf("p2", "p1"))
        assertEquals(listOf("s2", "p2", "s1", "p1"), RewardCatalog.availableShelf(subsetReordered).map { it.id })

        // No-op on single element, duplicates, or unknown IDs
        assertEquals(subsetReordered, RewardCatalog.applyLocalShelfOrder(subsetReordered, listOf("p1")))
        assertEquals(subsetReordered, RewardCatalog.applyLocalShelfOrder(subsetReordered, listOf("p1", "p1")))
        assertEquals(subsetReordered, RewardCatalog.applyLocalShelfOrder(subsetReordered, listOf("p1", "unknown")))
    }

    @Test
    fun friendlyEpochFormatsTodayYesterdayAndOlderDates() {
        val zone = ZoneId.of("Asia/Shanghai")
        val today = LocalDate.of(2026, 12, 5)
        val todayTs = today.atTime(9, 15).atZone(zone).toEpochSecond().toDouble()
        val yesterdayTs = today.minusDays(1).atTime(22, 40).atZone(zone).toEpochSecond().toDouble()
        val olderTs = today.minusDays(3).atTime(8, 5).atZone(zone).toEpochSecond().toDouble()

        assertEquals("09:15", formatFriendlyEpoch(todayTs, today))
        assertEquals("昨天 22:40", formatFriendlyEpoch(yesterdayTs, today))
        assertEquals("12-02 08:05", formatFriendlyEpoch(olderTs, today))
    }

    @Test
    fun twinFeedbackEngineEvaluatesTransitionsAndDeduplicatesPolls() {
        val base = TreeSyncSnapshot("c_1", treeLevel = 1, growthPoints = 250)

        // Null current -> NONE
        val nullCue = TwinFeedbackEngine.evaluateTreeTransition(base, null)
        assertNull(nullCue.haptic)
        assertEquals(TreeVisualCue.NONE, nullCue.visual)
        assertNull(nullCue.leveledUpTo)

        // Baseline sync (previous == null) -> NONE, no false burst
        val baselineCue = TwinFeedbackEngine.evaluateTreeTransition(null, base.copy(treeLevel = 3, growthPoints = 1800))
        assertNull(baselineCue.haptic)
        assertEquals(TreeVisualCue.NONE, baselineCue.visual)

        // Rebind to different couple -> baseline sync, no false burst
        val rebindCue = TwinFeedbackEngine.evaluateTreeTransition(
            base.copy(coupleId = "c_old", treeLevel = 4),
            base.copy(coupleId = "c_new", treeLevel = 1)
        )
        assertNull(rebindCue.haptic)
        assertEquals(TreeVisualCue.NONE, rebindCue.visual)

        // Nourish glow (points grew without level up)
        val nourish = TwinFeedbackEngine.evaluateTreeTransition(base, base.copy(growthPoints = 280))
        assertNull(nourish.haptic)
        assertEquals(TreeVisualCue.NOURISH_GLOW, nourish.visual)

        // Stage-up triggers STAGE_UP_BURST + TREE_LEVEL_UP (including Lv.6 -> Lv.7 annual rings)
        val levelUp = TwinFeedbackEngine.evaluateTreeTransition(
            base.copy(growthPoints = 290),
            base.copy(treeLevel = 2, growthPoints = 320)
        )
        assertEquals(TwinHapticEvent.TREE_LEVEL_UP, levelUp.haptic)
        assertEquals(TreeVisualCue.STAGE_UP_BURST, levelUp.visual)
        assertEquals(2, levelUp.leveledUpTo)

        val ringUp = TwinFeedbackEngine.evaluateTreeTransition(
            TreeSyncSnapshot("c_1", treeLevel = 6, growthPoints = 31980),
            TreeSyncSnapshot("c_1", treeLevel = 7, growthPoints = 32030)
        )
        assertEquals(TwinHapticEvent.TREE_LEVEL_UP, ringUp.haptic)
        assertEquals(TreeVisualCue.STAGE_UP_BURST, ringUp.visual)
        assertEquals(7, ringUp.leveledUpTo)

        // Repeated identical poll -> NONE
        val dup = TwinFeedbackEngine.evaluateTreeTransition(base, base)
        assertNull(dup.haptic)
        assertEquals(TreeVisualCue.NONE, dup.visual)

        // Focus settle cue deduplication
        val session = FocusSession("f_10", "u_1", "c_1", null, "高数", "pomodoro", 25, "completed", 1.0, 1.0, 1500, 1500, 2.0, 30, "")
        val normalFinish = FinishFocusResult(session, 30, 0, 200, 1, "嫩芽萌动", 1, false, 300, 200, 5)
        val levelUpFinish = FinishFocusResult(session.copy(id = "f_11"), 30, 0, 310, 2, "晨露小苗", 1, true, 1500, 310, 5)

        assertNull(TwinFeedbackEngine.evaluateFocusSettleCue(null, null))
        assertEquals(TwinHapticEvent.FOCUS_SETTLE, TwinFeedbackEngine.evaluateFocusSettleCue(null, normalFinish))
        assertNull(TwinFeedbackEngine.evaluateFocusSettleCue("f_10", normalFinish))
        assertEquals(TwinHapticEvent.TREE_LEVEL_UP, TwinFeedbackEngine.evaluateFocusSettleCue("f_10", levelUpFinish, lastCelebratedTreeLevel = 1))
        assertNull(TwinFeedbackEngine.evaluateFocusSettleCue("f_10", levelUpFinish, lastCelebratedTreeLevel = 2))
        assertNull(TwinFeedbackEngine.evaluateFocusSettleCue("f_11", levelUpFinish))
    }

    @Test
    fun appStateReducerManagesTreeSyncAndReset() {
        val meSlot = PartnerSlotSummary(
            profile = UserProfile("u_1", "ming", "阿明", "🦊", "", 120, "c_1"),
            todayFocusMinutes = 20, todayTasksDone = 1, todayTasksTotal = 2, streakDays = 1,
            activeFocus = null, liveStatusText = "今天已专注 20 分钟"
        )
        val partnerSlot = PartnerSlotSummary(
            profile = UserProfile("u_2", "xi", "小希", "🐰", "", 120, "c_1"),
            todayFocusMinutes = 0, todayTasksDone = 0, todayTasksTotal = 1, streakDays = 1,
            activeFocus = null, liveStatusText = "休息中"
        )
        val coupleLv1 = CoupleSummary(
            id = "c_1", starlightPoints = 280, treeLevel = 1, treeStageName = "嫩芽萌动",
            nextLevelPoints = 300, pairedDays = 1, todayCombinedMinutes = 20,
            coStudyBonusUnlocked = false, totalStarlightEarned = 280
        )
        val overview1 = CoupleOverview("2026-12-05", meSlot, partnerSlot, coupleLv1, emptyList(), null)

        // 1. Baseline sync sets lastCelebratedTreeLevel without emitting level-up cues
        val s1 = AppStateReducer.onOverviewSynced(AppUiState(isAuthenticated = true), overview1, null)
        assertEquals("c_1", s1.lastTreeSnapshot?.coupleId)
        assertEquals(1, s1.lastCelebratedTreeLevel)
        assertEquals(0, s1.treeLevelUpCueVersion)
        assertNull(s1.pendingTreeHaptic)

        // 2. Partner focus pushes tree to Lv.2 on next poll -> STAGE_UP_BURST + TREE_LEVEL_UP
        val overviewLv2 = overview1.copy(
            couple = coupleLv1.copy(totalStarlightEarned = 310, treeLevel = 2, treeStageName = "晨露小苗", nextLevelPoints = 1500)
        )
        val s2 = AppStateReducer.onOverviewSynced(s1, overviewLv2, null)
        assertEquals(1, s2.treeLevelUpCueVersion)
        assertEquals(2, s2.lastCelebratedTreeLevel)
        assertEquals(TwinHapticEvent.TREE_LEVEL_UP, s2.pendingTreeHaptic)

        // Consume pending haptic
        val s2Consumed = AppStateReducer.consumePendingTreeHaptic(s2)
        assertNull(s2Consumed.pendingTreeHaptic)

        // 3. Repeated poll does not re-trigger
        val s2Repeat = AppStateReducer.onOverviewSynced(s2Consumed, overviewLv2, null)
        assertEquals(1, s2Repeat.treeLevelUpCueVersion)
        assertNull(s2Repeat.pendingTreeHaptic)

        // 4. Focus settle cue consumed tracking
        val s4 = AppStateReducer.onFocusSettledCueConsumed(s2Repeat, "f_10", leveledUpTo = 3)
        assertEquals("f_10", s4.lastSettledFeedbackSessionId)
        assertEquals(3, s4.lastCelebratedTreeLevel)

        // 5. Unbind (couple == null) clears lastTreeSnapshot, pendingTreeHaptic, lastCelebratedTreeLevel, shared/partner filter, and couple rewards/nudges
        val unboundOverview = CoupleOverview("2026-12-05", meSlot, null, null, emptyList(), null)
        val sUnbound = AppStateReducer.onOverviewSynced(
            s4.copy(
                selectedPlanFilter = PlanFilter.SHARED,
                pendingTreeHaptic = TwinHapticEvent.TREE_LEVEL_UP,
                rewards = RewardsResponse(100, 2, "晨露小苗", 1500, emptyList()),
                nudges = NudgesResponse(emptyList(), 1),
                rewardsError = "err",
                interactError = "err"
            ),
            unboundOverview,
            null
        )
        assertNull(sUnbound.lastTreeSnapshot)
        assertNull(sUnbound.pendingTreeHaptic)
        assertNull(sUnbound.rewards)
        assertNull(sUnbound.nudges)
        assertNull(sUnbound.rewardsError)
        assertNull(sUnbound.interactError)
        assertEquals(0, sUnbound.lastCelebratedTreeLevel)
        assertEquals(PlanFilter.ALL, sUnbound.selectedPlanFilter)

        // Rebind to new couple at Lv.1 starts cleanly as baseline
        val reboundOverview = overview1.copy(couple = coupleLv1.copy(id = "c_2", totalStarlightEarned = 0))
        val sRebound = AppStateReducer.onOverviewSynced(sUnbound, reboundOverview, null)
        assertEquals("c_2", sRebound.lastTreeSnapshot?.coupleId)
        assertEquals(1, sRebound.lastCelebratedTreeLevel)
        assertEquals(0, sRebound.treeLevelUpCueVersion - sUnbound.treeLevelUpCueVersion)
        assertNull(sRebound.pendingTreeHaptic)

        // 6. Logout & 401 reset all tree/feedback fields cleanly
        val loggedOut = AppStateReducer.onLoggedOut(s4.copy(pendingTreeHaptic = TwinHapticEvent.TREE_LEVEL_UP))
        assertNull(loggedOut.lastTreeSnapshot)
        assertEquals(0, loggedOut.treeLevelUpCueVersion)
        assertNull(loggedOut.pendingTreeHaptic)
        assertNull(loggedOut.lastSettledFeedbackSessionId)
        assertEquals(0, loggedOut.lastCelebratedTreeLevel)

        val unauthorized = AppStateReducer.onUnauthorized(s4.copy(pendingTreeHaptic = TwinHapticEvent.TREE_LEVEL_UP))
        assertNull(unauthorized.lastTreeSnapshot)
        assertEquals(0, unauthorized.treeLevelUpCueVersion)
        assertNull(unauthorized.pendingTreeHaptic)
        assertNull(unauthorized.lastSettledFeedbackSessionId)
        assertEquals(0, unauthorized.lastCelebratedTreeLevel)
    }

    @Test
    fun focusLevelUpAndOverviewSyncNeverFireDoubleHapticInEitherOrder() {
        val meSlot = PartnerSlotSummary(
            profile = UserProfile("u_1", "ming", "阿明", "🦊", "", 120, "c_1"),
            todayFocusMinutes = 25, todayTasksDone = 0, todayTasksTotal = 0, streakDays = 1,
            activeFocus = null, liveStatusText = "今天已专注 25 分钟"
        )
        val coupleLv1 = CoupleSummary(
            id = "c_1", starlightPoints = 280, treeLevel = 1, treeStageName = "嫩芽萌动",
            nextLevelPoints = 300, pairedDays = 1, todayCombinedMinutes = 25,
            coStudyBonusUnlocked = false, totalStarlightEarned = 280
        )
        val coupleLv2 = coupleLv1.copy(
            starlightPoints = 310, treeLevel = 2, treeStageName = "晨露小苗",
            nextLevelPoints = 1500, totalStarlightEarned = 310
        )
        val overviewLv1 = CoupleOverview("2026-12-05", meSlot, null, coupleLv1, emptyList(), null)
        val overviewLv2 = CoupleOverview("2026-12-05", meSlot, null, coupleLv2, emptyList(), null)
        val session = FocusSession("f_lvl", "u_1", "c_1", null, "高数", "pomodoro", 25, "completed", 1.0, 1.0, 1500, 1500, 2.0, 30, "")
        val finishLv2 = FinishFocusResult(session, 30, 0, 310, 2, "晨露小苗", 1, true, 1500, 310, 5)

        val baseline = AppStateReducer.onOverviewSynced(AppUiState(isAuthenticated = true), overviewLv1, null)

        // Case A: FocusRoomScreen consumes finish cue first -> then onOverviewSynced arrives
        val hapticA1 = TwinFeedbackEngine.evaluateFocusSettleCue(
            baseline.lastSettledFeedbackSessionId,
            finishLv2,
            baseline.lastCelebratedTreeLevel
        )
        assertEquals(TwinHapticEvent.TREE_LEVEL_UP, hapticA1)
        val afterConsumedA = AppStateReducer.onFocusSettledCueConsumed(baseline, "f_lvl", leveledUpTo = finishLv2.treeLevel)
        assertEquals(2, afterConsumedA.lastCelebratedTreeLevel)

        val afterSyncA = AppStateReducer.onOverviewSynced(afterConsumedA, overviewLv2, null)
        // Visual cue still increments for EnergyTreeCanvas, but pendingTreeHaptic stays null (no duplicate haptic)
        assertEquals(1, afterSyncA.treeLevelUpCueVersion)
        assertNull(afterSyncA.pendingTreeHaptic)

        // Case B: onOverviewSynced arrives first -> fires pendingTreeHaptic once, then evaluateFocusSettleCue returns null
        val afterSyncB = AppStateReducer.onOverviewSynced(baseline, overviewLv2, null)
        assertEquals(1, afterSyncB.treeLevelUpCueVersion)
        assertEquals(2, afterSyncB.lastCelebratedTreeLevel)
        assertEquals(TwinHapticEvent.TREE_LEVEL_UP, afterSyncB.pendingTreeHaptic)

        val hapticB2 = TwinFeedbackEngine.evaluateFocusSettleCue(
            afterSyncB.lastSettledFeedbackSessionId,
            finishLv2,
            afterSyncB.lastCelebratedTreeLevel
        )
        assertNull(hapticB2)
    }

    @Test
    fun timerVibrationSettingGatesOnlyAutoFinishAndBreakEndNotManualSettle() {
        val defaultState = AppUiState(isAuthenticated = true)
        assertFalse(defaultState.timerVibrationEnabled)

        val session = FocusSession("f_auto", "u_1", "c_1", null, "高数", "pomodoro", 25, "completed", 1.0, 1.0, 1500, 1500, 2.0, 30, "")
        val manualFinish = FinishFocusResult(session, 30, 0, 120, 1, "嫩芽萌动", 1, false, 300, 120, 5, isAutoCompleted = false)
        val autoFinish = manualFinish.copy(session = session.copy(id = "f_auto_2"), isAutoCompleted = true)
        val autoLevelUp = autoFinish.copy(session = session.copy(id = "f_auto_3"), treeLevel = 2, leveledUp = true)

        // Manual settle still fires normal UI haptic even when timerVibrationEnabled is OFF
        assertEquals(
            TwinHapticEvent.FOCUS_SETTLE,
            TwinFeedbackEngine.evaluateFocusSettleCue(null, manualFinish, lastCelebratedTreeLevel = 1, timerVibrationEnabled = false)
        )
        // Natural Pomodoro auto-finish respects timerVibrationEnabled (OFF -> null, ON -> FOCUS_SETTLE / TREE_LEVEL_UP)
        assertNull(
            TwinFeedbackEngine.evaluateFocusSettleCue(null, autoFinish, lastCelebratedTreeLevel = 1, timerVibrationEnabled = false)
        )
        assertNull(
            TwinFeedbackEngine.evaluateFocusSettleCue(null, autoLevelUp, lastCelebratedTreeLevel = 1, timerVibrationEnabled = false)
        )
        assertEquals(
            TwinHapticEvent.FOCUS_SETTLE,
            TwinFeedbackEngine.evaluateFocusSettleCue(null, autoFinish, lastCelebratedTreeLevel = 1, timerVibrationEnabled = true)
        )
        assertEquals(
            TwinHapticEvent.TREE_LEVEL_UP,
            TwinFeedbackEngine.evaluateFocusSettleCue(null, autoLevelUp, lastCelebratedTreeLevel = 1, timerVibrationEnabled = true)
        )

        // Break start / natural completion / skip / logout state transitions
        val nowMs = 1_700_000_000_000L
        val br = PomodoroBreakState("b_1", 300, nowMs + 300_000L, false, 2, "英语", 45)
        val breakActiveSilent = AppStateReducer.onBreakStarted(defaultState, br, nextCycleCount = 2, nowEpochMs = nowMs)
        assertEquals(br, breakActiveSilent.activeBreak)
        assertEquals(300, breakActiveSilent.breakRemainingSeconds)
        assertEquals(2, breakActiveSilent.pomodoroCycleCount)
        assertEquals("英语", breakActiveSilent.lastCompletedPomodoroSubject)
        assertEquals(45, breakActiveSilent.lastCompletedPomodoroMinutes)

        // Natural break end with switch OFF -> no timer reminder haptic
        val endedSilent = AppStateReducer.onBreakEnded(breakActiveSilent, completedNaturally = true)
        assertNull(endedSilent.activeBreak)
        assertEquals(0, endedSilent.breakRemainingSeconds)
        assertNull(endedSilent.pendingTimerReminderHaptic)
        assertEquals(2, endedSilent.pomodoroCycleCount)

        // Natural break end with switch ON -> emits FOCUS_SETTLE reminder haptic
        val endedTactile = AppStateReducer.onBreakEnded(
            breakActiveSilent.copy(timerVibrationEnabled = true),
            completedNaturally = true
        )
        assertEquals(TwinHapticEvent.FOCUS_SETTLE, endedTactile.pendingTimerReminderHaptic)
        assertNull(AppStateReducer.consumePendingTimerReminderHaptic(endedTactile).pendingTimerReminderHaptic)

        // Skipping break does NOT fire completion alarm haptic and keeps pomodoroCycleCount intact
        val skipped = AppStateReducer.onBreakEnded(
            breakActiveSilent.copy(timerVibrationEnabled = true),
            completedNaturally = false
        )
        assertNull(skipped.activeBreak)
        assertNull(skipped.pendingTimerReminderHaptic)
        assertEquals(2, skipped.pomodoroCycleCount)

        // Logout clears activeBreak and cycle count while preserving timerVibrationEnabled preference
        val loggedOut = AppStateReducer.onLoggedOut(breakActiveSilent.copy(timerVibrationEnabled = true))
        assertTrue(loggedOut.timerVibrationEnabled)
        assertNull(loggedOut.activeBreak)
        assertEquals(0, loggedOut.breakRemainingSeconds)
        assertEquals(0, loggedOut.pomodoroCycleCount)
        assertEquals(0, loggedOut.pendingPomodoroPresetVersion)
    }

    @Test
    fun planFilteringOrdersUncompletedFirstPreservingCreationOrder() {
        val myDoneEarly = PlanTask("m_done_1", null, "u_me", "personal", "早打卡", "英语", 25, "2026-12-31", "", myCompleted = true, partnerCompleted = false, createdAt = 1.0)
        val myTodoEarly = PlanTask("m_todo_1", null, "u_me", "personal", "未完成1", "高数", 45, "2026-12-31", "", myCompleted = false, partnerCompleted = false, createdAt = 2.0)
        val sharedDone = PlanTask("s_done", "c_1", "u_me", "shared", "共同已完成", "专业课", 60, "2026-12-31", "", myCompleted = true, partnerCompleted = false, createdAt = 3.0)
        val myTodoLate = PlanTask("m_todo_2", null, "u_me", "personal", "未完成2", "刷题", 30, "2026-12-31", "", myCompleted = false, partnerCompleted = false, createdAt = 4.0)
        val sharedTodo = PlanTask("s_todo", "c_1", "u_partner", "shared", "共同未完成", "阅读", 0, "2026-12-31", "", myCompleted = false, partnerCompleted = true, createdAt = 5.0, timerMode = "free")
        val partnerDoneEarly = PlanTask("p_done", "c_1", "u_partner", "personal", "伴侣已完成", "英语", 30, "2026-12-31", "", myCompleted = false, partnerCompleted = true, createdAt = 1.5)
        val partnerTodoEarly = PlanTask("p_todo_1", "c_1", "u_partner", "personal", "伴侣未完成1", "刷题", 45, "2026-12-31", "", myCompleted = false, partnerCompleted = false, createdAt = 2.5)
        val partnerTodoLate = PlanTask("p_todo_2", "c_1", "u_partner", "personal", "伴侣未完成2", "阅读", 20, "2026-12-31", "", myCompleted = false, partnerCompleted = false, createdAt = 6.0)

        val response = PlansResponse(
            date = "2026-12-31",
            myTasks = listOf(myDoneEarly, myTodoEarly, myTodoLate),
            partnerTasks = listOf(partnerDoneEarly, partnerTodoEarly, partnerTodoLate),
            sharedTasks = listOf(sharedDone, sharedTodo)
        )

        // MINE: uncompleted first in creation order (m_todo_1, m_todo_2, s_todo), then completed in creation order (m_done_1, s_done)
        assertEquals(
            listOf("m_todo_1", "m_todo_2", "s_todo", "m_done_1", "s_done"),
            PlanFiltering.filterTasks(response, "u_me", PlanFilter.MINE).map { it.id }
        )

        // SHARED: s_todo before s_done
        assertEquals(
            listOf("s_todo", "s_done"),
            PlanFiltering.filterTasks(response, "u_me", PlanFilter.SHARED).map { it.id }
        )

        // PARTNER: uses partnerCompleted (p_todo_1, p_todo_2 before p_done)
        assertEquals(
            listOf("p_todo_1", "p_todo_2", "p_done"),
            PlanFiltering.filterTasks(response, "u_me", PlanFilter.PARTNER).map { it.id }
        )

        // ALL: uses myCompleted -> all myCompleted==false in creation order, then myCompleted==true in creation order
        assertEquals(
            listOf("p_done", "m_todo_1", "p_todo_1", "m_todo_2", "s_todo", "p_todo_2", "m_done_1", "s_done"),
            PlanFiltering.filterTasks(response, "u_me", PlanFilter.ALL).map { it.id }
        )
    }

    @Test
    fun optimisticPlanToggleUpdatesAndRollsBackPlansAndLinkedSummary() {
        val myTask = PlanTask("p_1", null, "u_me", "personal", "背单词", "英语", 25, "2026-12-31", "", myCompleted = false, partnerCompleted = false, createdAt = 1.0)
        val sharedTask = PlanTask("p_2", "c_1", "u_me", "shared", "共同高数", "专业课", 45, "2026-12-31", "", myCompleted = false, partnerCompleted = true, createdAt = 2.0)
        val session = FocusSession("f_1", "u_me", "c_1", "p_2", "共同高数", "pomodoro", 45, "completed", 1.0, 1.0, 2700, 2700, 2.0, 55, "")
        val finish = FinishFocusResult(
            session = session, earnedPoints = 55, coStudyBonus = 0, starlightPoints = 200,
            treeLevel = 1, treeStageName = "嫩芽萌动",
            linkedPlan = LinkedPlanSummary("p_2", "共同高数", "shared", "pomodoro", 45, myCompleted = false, myFocusedMinutes = 45)
        )
        val initial = AppUiState(
            isAuthenticated = true,
            plans = PlansResponse("2026-12-31", listOf(myTask), emptyList(), listOf(sharedTask)),
            lastFinishResult = finish
        )

        // Optimistic toggle p_2 to completed -> updates sharedTasks AND lastFinishResult.linkedPlan, leaves p_1 & partnerCompleted untouched
        val toggled = AppStateReducer.withPlanMyCompleted(initial, "p_2", myCompleted = true)
        assertTrue(toggled.plans!!.sharedTasks.first().myCompleted)
        assertTrue(toggled.plans!!.sharedTasks.first().partnerCompleted)
        assertFalse(toggled.plans!!.myTasks.first().myCompleted)
        assertTrue(toggled.lastFinishResult!!.linkedPlan!!.myCompleted)

        // Rollback on API error restores false cleanly
        val rolledBack = AppStateReducer.withPlanMyCompleted(toggled, "p_2", myCompleted = false)
        assertFalse(rolledBack.plans!!.sharedTasks.first().myCompleted)
        assertTrue(rolledBack.plans!!.sharedTasks.first().partnerCompleted)
        assertFalse(rolledBack.lastFinishResult!!.linkedPlan!!.myCompleted)
    }

    @Test
    fun oneShotPomodoroPresetConsumesCleanlyWithoutRevisitOverwrite() {
        val base = AppUiState(isAuthenticated = true)
        assertEquals(0, base.pendingPomodoroPresetVersion)

        val nowMs = 1_700_000_000_000L
        val br1 = PomodoroBreakState("b_1", 300, nowMs + 300_000L, false, 1, "英语", 45)
        val started = AppStateReducer.onBreakStarted(base, br1, nextCycleCount = 1, nowEpochMs = nowMs)
        assertEquals(1, started.pendingPomodoroPresetVersion)
        assertEquals("英语", started.lastCompletedPomodoroSubject)
        assertEquals(45, started.lastCompletedPomodoroMinutes)

        // Stale version token does NOT consume newer version
        val wrongVersion = AppStateReducer.consumePendingPomodoroPreset(started, version = 99)
        assertEquals(1, wrongVersion.pendingPomodoroPresetVersion)

        // Matching version consumes once -> resets to 0 so tab revisits never overwrite
        val consumed = AppStateReducer.consumePendingPomodoroPreset(started, version = 1)
        assertEquals(0, consumed.pendingPomodoroPresetVersion)
        // Consuming again is idempotent
        assertEquals(0, AppStateReducer.consumePendingPomodoroPreset(consumed, version = 1).pendingPomodoroPresetVersion)

        // A second natural pomodoro break increments again to 1
        val br2 = PomodoroBreakState("b_2", 300, nowMs + 600_000L, false, 2, "高数", 60)
        val started2 = AppStateReducer.onBreakStarted(consumed, br2, nextCycleCount = 2, nowEpochMs = nowMs)
        assertEquals(1, started2.pendingPomodoroPresetVersion)
        assertEquals("高数", started2.lastCompletedPomodoroSubject)
        assertEquals(60, started2.lastCompletedPomodoroMinutes)

        // 401 also clears pendingPomodoroPresetVersion
        assertEquals(0, AppStateReducer.onUnauthorized(started2).pendingPomodoroPresetVersion)
    }

    @Test
    fun liveStarlightEstimateMatchesBackendMilestones() {
        val underOneMin = TimerMath.estimateLiveStarlight(45)
        assertEquals(0, underOneMin.elapsedMinutes)
        assertEquals(0, underOneMin.estimatedPersonalPoints)
        assertEquals(25, underOneMin.nextMilestoneMinutes)
        assertEquals(5, underOneMin.nextMilestoneBonus)

        val tenMin = TimerMath.estimateLiveStarlight(600)
        assertEquals(10, tenMin.elapsedMinutes)
        assertEquals(10, tenMin.estimatedPersonalPoints)
        assertEquals(15, tenMin.minutesToNextMilestone)
        assertEquals(5, tenMin.nextMilestoneBonus)

        val twentyFiveMin = TimerMath.estimateLiveStarlight(25 * 60)
        assertEquals(30, twentyFiveMin.estimatedPersonalPoints)
        assertEquals(5, twentyFiveMin.currentBonus)
        assertEquals(20, twentyFiveMin.minutesToNextMilestone)
        assertEquals(10, twentyFiveMin.nextMilestoneBonus)

        val fortyFiveMin = TimerMath.estimateLiveStarlight(45 * 60)
        assertEquals(55, fortyFiveMin.estimatedPersonalPoints)
        assertEquals(10, fortyFiveMin.currentBonus)
        assertEquals(15, fortyFiveMin.minutesToNextMilestone)
        assertEquals(15, fortyFiveMin.nextMilestoneBonus)

        val sixtyMin = TimerMath.estimateLiveStarlight(60 * 60)
        assertEquals(75, sixtyMin.estimatedPersonalPoints)
        assertEquals(15, sixtyMin.currentBonus)
        assertNull(sixtyMin.nextMilestoneMinutes)
        assertNull(sixtyMin.minutesToNextMilestone)
    }
}
