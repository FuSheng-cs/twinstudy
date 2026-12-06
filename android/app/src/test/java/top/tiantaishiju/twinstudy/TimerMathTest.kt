package top.tiantaishiju.twinstudy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import top.tiantaishiju.twinstudy.data.FocusSession
import top.tiantaishiju.twinstudy.data.PomodoroBreakCycle
import top.tiantaishiju.twinstudy.data.PomodoroBreakState
import top.tiantaishiju.twinstudy.data.TimerMath

class TimerMathTest {

    private fun sampleSession(
        mode: String = "pomodoro",
        plannedMinutes: Int = 25,
        status: String = "running",
        elapsedSeconds: Int = 0
    ) = FocusSession(
        id = "f_1",
        userId = "u_1",
        coupleId = "c_1",
        planId = null,
        subject = "高数",
        mode = mode,
        plannedMinutes = plannedMinutes,
        status = status,
        startedAt = 1000.0,
        lastResumedAt = 1000.0,
        accumulatedSeconds = elapsedSeconds,
        elapsedSeconds = elapsedSeconds,
        endedAt = null,
        earnedPoints = 0,
        note = ""
    )

    @Test
    fun pomodoroElapsedAndCountdownClampProperly() {
        val session = sampleSession(mode = "pomodoro", plannedMinutes = 25, status = "running", elapsedSeconds = 120)
        val live = TimerMath.computeLiveElapsedSeconds(
            session = session,
            nowElapsedRealtimeMs = 130_000L,
            anchorElapsedRealtimeMs = 100_000L,
            anchorBaseSeconds = 120
        )
        assertEquals(150, live)
        assertEquals(1350, TimerMath.computeRemainingSeconds(session, live))
        assertEquals(1350, TimerMath.computeDisplaySeconds(session, live))
        assertFalse(TimerMath.isPomodoroReachedZero(session, live))

        // Overshoot clamps to 25 * 60 = 1500
        val capped = TimerMath.computeLiveElapsedSeconds(
            session = session,
            nowElapsedRealtimeMs = 3_000_000L,
            anchorElapsedRealtimeMs = 100_000L,
            anchorBaseSeconds = 120
        )
        assertEquals(1500, capped)
        assertEquals(0, TimerMath.computeRemainingSeconds(session, capped))
        assertTrue(TimerMath.isPomodoroReachedZero(session, capped))
    }

    @Test
    fun pausedSessionDoesNotAdvanceWithClock() {
        val paused = sampleSession(mode = "pomodoro", plannedMinutes = 25, status = "paused", elapsedSeconds = 600)
        val live = TimerMath.computeLiveElapsedSeconds(
            session = paused,
            nowElapsedRealtimeMs = 999_000L,
            anchorElapsedRealtimeMs = 100_000L,
            anchorBaseSeconds = 600
        )
        assertEquals(600, live)
        assertFalse(TimerMath.isPomodoroReachedZero(paused, live))
    }

    @Test
    fun freeTimerCountsUpAndClampsAt240Minutes() {
        val free = sampleSession(mode = "free", plannedMinutes = 0, status = "running", elapsedSeconds = 0)
        val live = TimerMath.computeLiveElapsedSeconds(
            session = free,
            nowElapsedRealtimeMs = 365_000L,
            anchorElapsedRealtimeMs = 5_000L,
            anchorBaseSeconds = 0
        )
        assertEquals(360, live)
        assertEquals(360, TimerMath.computeDisplaySeconds(free, live))
        assertFalse(TimerMath.isPomodoroReachedZero(free, live))

        val huge = TimerMath.computeLiveElapsedSeconds(
            session = free,
            nowElapsedRealtimeMs = 99_999_000L,
            anchorElapsedRealtimeMs = 0L,
            anchorBaseSeconds = 0
        )
        assertEquals(TimerMath.MAX_FREE_SECONDS, huge)
    }

    @Test
    fun formatClockAndProgressFraction() {
        assertEquals("00:00", TimerMath.formatClock(0))
        assertEquals("24:59", TimerMath.formatClock(1499))
        assertEquals("01:05:09", TimerMath.formatClock(3909))

        val pomo = sampleSession(mode = "pomodoro", plannedMinutes = 25)
        assertEquals(0.5f, TimerMath.progressFraction(pomo, 750), 0.001f)

        val free = sampleSession(mode = "free", plannedMinutes = 0)
        assertEquals(0.25f, TimerMath.progressFraction(free, 900), 0.001f)
        assertEquals(1.0f, TimerMath.progressFraction(free, 3600), 0.001f)
    }

    @Test
    fun pomodoroBreakCycleHandlesShortLongAndMidnightReset() {
        val today = "2026-12-05"
        val r1 = PomodoroBreakCycle.advanceOnNaturalCompletion(0, null, today)
        assertEquals(1, r1.completedRoundInCycle)
        assertFalse(r1.isLongBreak)
        assertEquals(300, r1.durationSeconds)
        assertEquals(1, r1.nextStoredCount)

        val r2 = PomodoroBreakCycle.advanceOnNaturalCompletion(r1.nextStoredCount, today, today)
        assertEquals(2, r2.completedRoundInCycle)
        assertFalse(r2.isLongBreak)
        assertEquals(300, r2.durationSeconds)
        assertEquals(2, r2.nextStoredCount)

        val r3 = PomodoroBreakCycle.advanceOnNaturalCompletion(r2.nextStoredCount, today, today)
        assertEquals(3, r3.completedRoundInCycle)
        assertFalse(r3.isLongBreak)
        assertEquals(300, r3.durationSeconds)
        assertEquals(3, r3.nextStoredCount)

        val r4 = PomodoroBreakCycle.advanceOnNaturalCompletion(r3.nextStoredCount, today, today)
        assertEquals(4, r4.completedRoundInCycle)
        assertTrue(r4.isLongBreak)
        assertEquals(900, r4.durationSeconds)
        assertEquals(0, r4.nextStoredCount)

        // Round 5 on same day starts a fresh 1..4 cycle
        val r5 = PomodoroBreakCycle.advanceOnNaturalCompletion(r4.nextStoredCount, today, today)
        assertEquals(1, r5.completedRoundInCycle)
        assertFalse(r5.isLongBreak)
        assertEquals(300, r5.durationSeconds)
        assertEquals(1, r5.nextStoredCount)

        // Next local day resets accumulated count back to 0 before advancing
        assertEquals(0, PomodoroBreakCycle.normalizedCountForDate(3, today, "2026-12-06"))
        val nextDay = PomodoroBreakCycle.advanceOnNaturalCompletion(3, today, "2026-12-06")
        assertEquals(1, nextDay.completedRoundInCycle)
        assertFalse(nextDay.isLongBreak)
        assertEquals(300, nextDay.durationSeconds)
    }

    @Test
    fun pomodoroBreakStateComputesRemainingElapsedAndProgress() {
        val startMs = 1_700_000_000_000L
        val br = PomodoroBreakState(
            id = "b_1",
            totalSeconds = 300,
            endEpochMs = startMs + 300_000L,
            isLongBreak = false,
            completedRoundInCycle = 2,
            lastSubject = "高数",
            lastPlannedMinutes = 25
        )
        assertEquals(5, br.plannedMinutes)
        assertEquals(300, br.remainingSeconds(startMs))
        assertEquals(0, br.elapsedSeconds(startMs))
        assertEquals(0f, br.progressFraction(startMs), 0.001f)

        val midMs = startMs + 150_000L
        assertEquals(150, br.remainingSeconds(midMs))
        assertEquals(150, br.elapsedSeconds(midMs))
        assertEquals(0.5f, br.progressFraction(midMs), 0.001f)

        val pastMs = startMs + 350_000L
        assertEquals(0, br.remainingSeconds(pastMs))
        assertEquals(300, br.elapsedSeconds(pastMs))
        assertEquals(1f, br.progressFraction(pastMs), 0.001f)
    }
}
