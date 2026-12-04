package top.tiantaishiju.twinstudy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import top.tiantaishiju.twinstudy.data.AppStateReducer
import top.tiantaishiju.twinstudy.data.AppUiState
import top.tiantaishiju.twinstudy.data.FocusSession
import top.tiantaishiju.twinstudy.data.FocusStateResponse
import top.tiantaishiju.twinstudy.data.NudgeDeduplicator
import top.tiantaishiju.twinstudy.data.NudgeItem
import top.tiantaishiju.twinstudy.data.PlanFilter
import top.tiantaishiju.twinstudy.data.PlanFiltering
import top.tiantaishiju.twinstudy.data.PlanTask
import top.tiantaishiju.twinstudy.data.PlansResponse
import top.tiantaishiju.twinstudy.data.RewardCatalog
import top.tiantaishiju.twinstudy.data.RewardCoupon
import top.tiantaishiju.twinstudy.data.RewardFilter
import top.tiantaishiju.twinstudy.data.UrlSanitizer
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
        val fulfilled = RewardCoupon("r_f", "c", "u1", "A", "电影", "", 150, "fulfilled", "u2", "B", 200.0, 210.0, 300.0)
        val availOld = RewardCoupon("r_a1", "c", "u1", "A", "奶茶", "", 80, "available", null, null, null, null, 100.0)
        val availNew = RewardCoupon("r_a2", "c", "u2", "B", "散步", "", 50, "available", null, null, null, null, 400.0)
        val redeemed = RewardCoupon("r_r", "c", "u1", "A", "请吃饭", "", 500, "redeemed", "u2", "B", 250.0, null, 150.0)

        val all = RewardCatalog.filterAndSort(listOf(fulfilled, availOld, availNew, redeemed), RewardFilter.ALL)
        assertEquals(listOf("r_r", "r_a2", "r_a1", "r_f"), all.map { it.id })
        assertEquals(listOf("r_a2", "r_a1"), RewardCatalog.filterAndSort(all, RewardFilter.AVAILABLE).map { it.id })
        assertEquals(listOf("r_r"), RewardCatalog.filterAndSort(all, RewardFilter.REDEEMED).map { it.id })
        assertEquals(listOf("r_f"), RewardCatalog.filterAndSort(all, RewardFilter.FULFILLED).map { it.id })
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
}
