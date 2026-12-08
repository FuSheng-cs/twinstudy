use chrono::Utc;
use chrono_tz::Asia::Shanghai;

use crate::models::{BreakState, CycleAdvanceResult, FocusMode, FocusSessionDto, FocusStatus};

pub fn shanghai_today() -> String {
    Utc::now()
        .with_timezone(&Shanghai)
        .format("%Y-%m-%d")
        .to_string()
}

pub fn shanghai_date_from_epoch_ms(epoch_ms: i64) -> String {
    chrono::DateTime::from_timestamp_millis(epoch_ms)
        .unwrap_or_else(Utc::now)
        .with_timezone(&Shanghai)
        .format("%Y-%m-%d")
        .to_string()
}

pub fn format_clock(total_seconds: i32) -> String {
    let safe = total_seconds.max(0);
    let hours = safe / 3600;
    let minutes = (safe % 3600) / 60;
    let seconds = safe % 60;
    if hours > 0 {
        format!("{hours:02}:{minutes:02}:{seconds:02}")
    } else {
        format!("{minutes:02}:{seconds:02}")
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum EarlyStopOutcome {
    AbandonUnderFiveSeconds,
    PromptPomodoro,
    PromptFree,
}

#[derive(Debug, Clone, PartialEq)]
pub struct TakeoverState {
    pub session: FocusSessionDto,
    pub anchor_ms: i64,
    pub anchor_base_seconds: i32,
    pub remaining_seconds: i32,
    pub immediately_completed: bool,
}

pub struct PomodoroEngine;

impl PomodoroEngine {
    pub const MAX_FREE_SECONDS: i32 = 240 * 60; // 14400 seconds (4 hours)
    pub const HEARTBEAT_INTERVAL_SECONDS: i64 = 15;
    pub const MIN_STOP_RECORD_SECONDS: i32 = 5;
    pub const MIN_CREDITED_SECONDS: i32 = 60;

    pub fn max_seconds_for(session: &FocusSessionDto) -> i32 {
        if session.mode.is_countdown() {
            (session.planned_minutes.saturating_mul(60)).max(60)
        } else {
            Self::MAX_FREE_SECONDS
        }
    }

    pub fn compute_live_elapsed_seconds(
        session: &FocusSessionDto,
        now_ms: i64,
        anchor_ms: i64,
        anchor_base_seconds: i32,
    ) -> i32 {
        let cap = Self::max_seconds_for(session);
        if !session.status.is_running() {
            return session.elapsed_seconds.clamp(0, cap);
        }
        let delta_seconds = ((now_ms - anchor_ms).max(0) / 1000).min(i64::from(i32::MAX)) as i32;
        anchor_base_seconds
            .saturating_add(delta_seconds)
            .clamp(0, cap)
    }

    pub fn compute_remaining_seconds(session: &FocusSessionDto, live_elapsed_seconds: i32) -> i32 {
        if !session.mode.is_countdown() {
            return 0;
        }
        let target = (session.planned_minutes.saturating_mul(60)).max(60);
        target.saturating_sub(live_elapsed_seconds.max(0)).max(0)
    }

    pub fn compute_display_seconds(session: &FocusSessionDto, live_elapsed_seconds: i32) -> i32 {
        if session.mode.is_countdown() {
            Self::compute_remaining_seconds(session, live_elapsed_seconds)
        } else {
            live_elapsed_seconds.clamp(0, Self::MAX_FREE_SECONDS)
        }
    }

    pub fn is_pomodoro_reached_zero(session: &FocusSessionDto, live_elapsed_seconds: i32) -> bool {
        session.mode.is_pomodoro()
            && session.status.is_running()
            && session.planned_minutes > 0
            && live_elapsed_seconds >= session.planned_minutes.saturating_mul(60)
    }

    pub fn progress_fraction(session: &FocusSessionDto, live_elapsed_seconds: i32) -> f32 {
        let safe_elapsed = live_elapsed_seconds.max(0);
        if session.mode.is_countdown() {
            let total = (session.planned_minutes.saturating_mul(60)).max(1) as f32;
            (safe_elapsed as f32 / total).clamp(0.0, 1.0)
        } else {
            let cycle_seconds = safe_elapsed % 3600;
            if safe_elapsed > 0 && cycle_seconds == 0 {
                1.0
            } else {
                (cycle_seconds as f32 / 3600.0).clamp(0.0, 1.0)
            }
        }
    }

    pub fn evaluate_early_stop(
        session: &FocusSessionDto,
        live_elapsed_seconds: i32,
    ) -> EarlyStopOutcome {
        if live_elapsed_seconds < Self::MIN_STOP_RECORD_SECONDS {
            EarlyStopOutcome::AbandonUnderFiveSeconds
        } else if session.mode.is_pomodoro() {
            EarlyStopOutcome::PromptPomodoro
        } else {
            EarlyStopOutcome::PromptFree
        }
    }

    pub fn is_under_one_minute(live_elapsed_seconds: i32) -> bool {
        live_elapsed_seconds < Self::MIN_CREDITED_SECONDS
    }

    pub fn takeover_remote_session(mut session: FocusSessionDto, now_ms: i64) -> TakeoverState {
        let cap = Self::max_seconds_for(&session);
        session.elapsed_seconds = session.elapsed_seconds.clamp(0, cap);
        session.accumulated_seconds = session.accumulated_seconds.clamp(0, cap);
        let remaining = Self::compute_remaining_seconds(&session, session.elapsed_seconds);
        let immediately_completed =
            Self::is_pomodoro_reached_zero(&session, session.elapsed_seconds);
        TakeoverState {
            anchor_ms: now_ms,
            anchor_base_seconds: session.elapsed_seconds,
            remaining_seconds: remaining,
            immediately_completed,
            session,
        }
    }

    pub fn pause_session(
        session: &mut FocusSessionDto,
        now_ms: i64,
        anchor_ms: i64,
        anchor_base_seconds: i32,
    ) -> (i64, i32) {
        let live =
            Self::compute_live_elapsed_seconds(session, now_ms, anchor_ms, anchor_base_seconds);
        session.status = FocusStatus::Paused;
        session.elapsed_seconds = live;
        session.accumulated_seconds = live;
        (now_ms, live)
    }

    pub fn resume_session(session: &mut FocusSessionDto, now_ms: i64) -> (i64, i32) {
        let cap = Self::max_seconds_for(session);
        let base = session.elapsed_seconds.clamp(0, cap);
        session.status = FocusStatus::Running;
        session.elapsed_seconds = base;
        session.last_resumed_at = (now_ms as f64) / 1000.0;
        (now_ms, base)
    }

    pub fn new_local_session(
        id: String,
        subject: String,
        mode: FocusMode,
        planned_minutes: i32,
        plan_id: Option<String>,
        now_ms: i64,
    ) -> FocusSessionDto {
        let effective_planned = if mode == FocusMode::Free {
            0
        } else {
            planned_minutes.clamp(1, 240)
        };
        let now_sec = (now_ms as f64) / 1000.0;
        FocusSessionDto {
            id,
            user_id: "local".to_string(),
            couple_id: None,
            plan_id,
            subject,
            mode,
            planned_minutes: effective_planned,
            status: FocusStatus::Running,
            started_at: now_sec,
            last_resumed_at: now_sec,
            accumulated_seconds: 0,
            elapsed_seconds: 0,
            ended_at: None,
            earned_points: 0,
            co_study_minutes: 0,
            shared_points_earned: 0,
            note: String::new(),
        }
    }
}

impl BreakState {
    pub fn planned_minutes(&self) -> i32 {
        (self.total_seconds / 60).max(1)
    }

    pub fn remaining_seconds(&self, now_ms: i64) -> i32 {
        if self.end_epoch_ms <= now_ms {
            return 0;
        }
        let diff_ms = self.end_epoch_ms - now_ms;
        ((diff_ms + 999) / 1000).clamp(0, i64::from(self.total_seconds.max(0))) as i32
    }

    pub fn elapsed_seconds(&self, now_ms: i64) -> i32 {
        let rem = self.remaining_seconds(now_ms);
        self.total_seconds.saturating_sub(rem).clamp(0, self.total_seconds.max(0))
    }

    pub fn progress_fraction(&self, now_ms: i64) -> f32 {
        if self.total_seconds <= 0 {
            return 1.0;
        }
        (self.elapsed_seconds(now_ms) as f32 / self.total_seconds as f32).clamp(0.0, 1.0)
    }

    pub fn is_finished(&self, now_ms: i64) -> bool {
        self.remaining_seconds(now_ms) == 0
    }

    pub fn round_badge_text(&self) -> String {
        if self.is_long_break {
            format!(
                "第 {}/{} 轮 · 深度长休",
                self.completed_round_in_cycle,
                PomodoroBreakCycle::ROUNDS_PER_LONG_BREAK
            )
        } else {
            format!(
                "第 {}/{} 轮 · 课间短休",
                self.completed_round_in_cycle,
                PomodoroBreakCycle::ROUNDS_PER_LONG_BREAK
            )
        }
    }
}

pub struct PomodoroBreakCycle;

impl PomodoroBreakCycle {
    pub const SHORT_BREAK_SECONDS: i32 = 5 * 60; // 300s
    pub const LONG_BREAK_SECONDS: i32 = 15 * 60; // 900s
    pub const ROUNDS_PER_LONG_BREAK: u8 = 4;

    pub fn normalized_count_for_date(
        stored_count: u8,
        stored_date: Option<&str>,
        today_shanghai: &str,
    ) -> u8 {
        if stored_date != Some(today_shanghai) {
            return 0;
        }
        stored_count.min(Self::ROUNDS_PER_LONG_BREAK - 1)
    }

    pub fn advance_on_natural_completion(
        stored_count: u8,
        stored_date: Option<&str>,
        today_shanghai: &str,
    ) -> CycleAdvanceResult {
        let current = Self::normalized_count_for_date(stored_count, stored_date, today_shanghai);
        let completed_round = current + 1;
        let is_long = completed_round >= Self::ROUNDS_PER_LONG_BREAK;
        CycleAdvanceResult {
            next_stored_count: if is_long { 0 } else { completed_round },
            completed_round_in_cycle: completed_round,
            is_long_break: is_long,
            duration_seconds: if is_long {
                Self::LONG_BREAK_SECONDS
            } else {
                Self::SHORT_BREAK_SECONDS
            },
        }
    }

    pub fn advance_on_manual_stop_or_free(
        stored_count: u8,
        stored_date: Option<&str>,
        today_shanghai: &str,
    ) -> u8 {
        Self::normalized_count_for_date(stored_count, stored_date, today_shanghai)
    }

    pub fn on_skip_break(
        stored_count: u8,
        stored_date: Option<&str>,
        today_shanghai: &str,
    ) -> u8 {
        Self::normalized_count_for_date(stored_count, stored_date, today_shanghai)
    }

    pub fn start_break_from_completion(
        id: String,
        stored_count: u8,
        stored_date: Option<&str>,
        today_shanghai: &str,
        now_ms: i64,
        last_subject: String,
        last_planned_minutes: i32,
    ) -> (BreakState, CycleAdvanceResult) {
        let result =
            Self::advance_on_natural_completion(stored_count, stored_date, today_shanghai);
        let br = BreakState {
            id,
            total_seconds: result.duration_seconds,
            end_epoch_ms: now_ms.saturating_add(i64::from(result.duration_seconds) * 1000),
            is_long_break: result.is_long_break,
            completed_round_in_cycle: result.completed_round_in_cycle,
            last_subject,
            last_planned_minutes,
        };
        (br, result)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample_session(
        mode: FocusMode,
        planned_minutes: i32,
        status: FocusStatus,
        elapsed_seconds: i32,
    ) -> FocusSessionDto {
        FocusSessionDto {
            id: "s_1".to_string(),
            user_id: "u_1".to_string(),
            couple_id: None,
            plan_id: Some("p_1".to_string()),
            subject: "高数练习".to_string(),
            mode,
            planned_minutes,
            status,
            started_at: 1_700_000_000.0,
            last_resumed_at: 1_700_000_000.0,
            accumulated_seconds: elapsed_seconds,
            elapsed_seconds,
            ended_at: None,
            earned_points: 0,
            co_study_minutes: 0,
            shared_points_earned: 0,
            note: String::new(),
        }
    }

    #[test]
    fn start_pause_resume_lifecycle() {
        let mut session = PomodoroEngine::new_local_session(
            "local-1".to_string(),
            "背单词".to_string(),
            FocusMode::Pomodoro,
            25,
            None,
            10_000,
        );
        assert_eq!(session.status, FocusStatus::Running);
        assert_eq!(session.planned_minutes, 25);

        let anchor_ms = 10_000;
        let anchor_base = 0;

        // Run for 45 seconds
        let live = PomodoroEngine::compute_live_elapsed_seconds(
            &session,
            55_000,
            anchor_ms,
            anchor_base,
        );
        assert_eq!(live, 45);
        assert_eq!(PomodoroEngine::compute_remaining_seconds(&session, live), 1455);

        // Pause at t=55s; clock keeps ticking to t=200s, elapsed must NOT advance
        let (paused_anchor, paused_base) =
            PomodoroEngine::pause_session(&mut session, 55_000, anchor_ms, anchor_base);
        assert_eq!(session.status, FocusStatus::Paused);
        assert_eq!(paused_base, 45);
        let while_paused = PomodoroEngine::compute_live_elapsed_seconds(
            &session,
            200_000,
            paused_anchor,
            paused_base,
        );
        assert_eq!(while_paused, 45);
        assert!(!PomodoroEngine::is_pomodoro_reached_zero(&session, while_paused));

        // Resume at t=200s and advance 15s -> 60s total
        let (resumed_anchor, resumed_base) = PomodoroEngine::resume_session(&mut session, 200_000);
        assert_eq!(session.status, FocusStatus::Running);
        assert_eq!(resumed_base, 45);
        let after_resume = PomodoroEngine::compute_live_elapsed_seconds(
            &session,
            215_000,
            resumed_anchor,
            resumed_base,
        );
        assert_eq!(after_resume, 60);
        assert_eq!(
            PomodoroEngine::compute_remaining_seconds(&session, after_resume),
            1440
        );
    }

    #[test]
    fn elapsed_clamping_for_pomodoro_and_free() {
        let pomo = sample_session(FocusMode::Pomodoro, 25, FocusStatus::Running, 120);
        let capped = PomodoroEngine::compute_live_elapsed_seconds(&pomo, 5_000_000, 100_000, 120);
        assert_eq!(capped, 1500);
        assert_eq!(PomodoroEngine::compute_remaining_seconds(&pomo, capped), 0);
        assert!(PomodoroEngine::is_pomodoro_reached_zero(&pomo, capped));

        let free = sample_session(FocusMode::Free, 0, FocusStatus::Running, 0);
        let free_live = PomodoroEngine::compute_live_elapsed_seconds(&free, 365_000, 5_000, 0);
        assert_eq!(free_live, 360);
        assert_eq!(PomodoroEngine::compute_display_seconds(&free, free_live), 360);
        assert!(!PomodoroEngine::is_pomodoro_reached_zero(&free, free_live));

        let free_capped =
            PomodoroEngine::compute_live_elapsed_seconds(&free, 99_999_000, 0, 0);
        assert_eq!(free_capped, PomodoroEngine::MAX_FREE_SECONDS);
        assert_eq!(free_capped, 14400);
    }

    #[test]
    fn takeover_overtime_pomodoro_clamps_remaining_without_underflow() {
        // Server still reports status="running" but elapsed_seconds exceeds planned_minutes*60
        let overtime = sample_session(FocusMode::Pomodoro, 25, FocusStatus::Running, 1900);
        let taken = PomodoroEngine::takeover_remote_session(overtime, 1_700_000_000_000);
        assert_eq!(taken.session.elapsed_seconds, 1500);
        assert_eq!(taken.remaining_seconds, 0);
        assert!(taken.immediately_completed);
    }

    #[test]
    fn early_stop_rules_cover_under_5s_under_60s_and_normal() {
        let pomo = sample_session(FocusMode::Pomodoro, 25, FocusStatus::Running, 0);
        assert_eq!(
            PomodoroEngine::evaluate_early_stop(&pomo, 0),
            EarlyStopOutcome::AbandonUnderFiveSeconds
        );
        assert_eq!(
            PomodoroEngine::evaluate_early_stop(&pomo, 4),
            EarlyStopOutcome::AbandonUnderFiveSeconds
        );
        assert_eq!(
            PomodoroEngine::evaluate_early_stop(&pomo, 5),
            EarlyStopOutcome::PromptPomodoro
        );
        assert!(PomodoroEngine::is_under_one_minute(5));
        assert!(PomodoroEngine::is_under_one_minute(59));
        assert!(!PomodoroEngine::is_under_one_minute(60));

        let free = sample_session(FocusMode::Free, 0, FocusStatus::Running, 0);
        assert_eq!(
            PomodoroEngine::evaluate_early_stop(&free, 4),
            EarlyStopOutcome::AbandonUnderFiveSeconds
        );
        assert_eq!(
            PomodoroEngine::evaluate_early_stop(&free, 10),
            EarlyStopOutcome::PromptFree
        );
    }

    #[test]
    fn break_cycle_1_to_4_short_long_skip_manual_and_cross_midnight() {
        let day1 = "2026-12-05";
        let day2 = "2026-12-06";

        // Round 1 -> 5m short break, stored=1
        let r1 = PomodoroBreakCycle::advance_on_natural_completion(0, None, day1);
        assert_eq!(r1.completed_round_in_cycle, 1);
        assert!(!r1.is_long_break);
        assert_eq!(r1.duration_seconds, 300);
        assert_eq!(r1.next_stored_count, 1);

        // Skipping break does NOT reset cycle count
        let after_skip = PomodoroBreakCycle::on_skip_break(r1.next_stored_count, Some(day1), day1);
        assert_eq!(after_skip, 1);

        // Manual finish / abandon / free mode do NOT advance or reset cycle count
        let after_manual =
            PomodoroBreakCycle::advance_on_manual_stop_or_free(after_skip, Some(day1), day1);
        assert_eq!(after_manual, 1);

        // Round 2 -> 5m short break, stored=2
        let r2 = PomodoroBreakCycle::advance_on_natural_completion(after_manual, Some(day1), day1);
        assert_eq!(r2.completed_round_in_cycle, 2);
        assert!(!r2.is_long_break);
        assert_eq!(r2.duration_seconds, 300);
        assert_eq!(r2.next_stored_count, 2);

        // Round 3 -> 5m short break, stored=3
        let r3 =
            PomodoroBreakCycle::advance_on_natural_completion(r2.next_stored_count, Some(day1), day1);
        assert_eq!(r3.completed_round_in_cycle, 3);
        assert!(!r3.is_long_break);
        assert_eq!(r3.duration_seconds, 300);
        assert_eq!(r3.next_stored_count, 3);

        // Round 4 -> 15m long break, stored resets to 0
        let (br4, r4) = PomodoroBreakCycle::start_break_from_completion(
            "b4".to_string(),
            r3.next_stored_count,
            Some(day1),
            day1,
            1_700_000_000_000,
            "高数".to_string(),
            25,
        );
        assert_eq!(r4.completed_round_in_cycle, 4);
        assert!(r4.is_long_break);
        assert_eq!(r4.duration_seconds, 900);
        assert_eq!(r4.next_stored_count, 0);
        assert!(br4.is_long_break);
        assert_eq!(br4.completed_round_in_cycle, 4);
        assert_eq!(br4.round_badge_text(), "第 4/4 轮 · 深度长休");

        // Even if midnight passes during break 4 (day1 -> day2), stored cycle count resets to 0,
        // while active BreakState preserves its own is_long_break=true & completed_round_in_cycle=4!
        assert_eq!(
            PomodoroBreakCycle::normalized_count_for_date(3, Some(day1), day2),
            0
        );
        assert_eq!(
            PomodoroBreakCycle::advance_on_manual_stop_or_free(3, Some(day1), day2),
            0
        );
        assert!(br4.is_long_break);
        assert_eq!(br4.completed_round_in_cycle, 4);
        assert_eq!(br4.remaining_seconds(1_700_000_000_000), 900);
        assert_eq!(br4.remaining_seconds(1_700_000_450_000), 450);
        assert_eq!(br4.elapsed_seconds(1_700_000_450_000), 450);
        assert!((br4.progress_fraction(1_700_000_450_000) - 0.5).abs() < 0.001);
        assert!(br4.is_finished(1_700_000_900_000));

        // Next round after day rollover starts at round 1
        let next_day_r1 =
            PomodoroBreakCycle::advance_on_natural_completion(3, Some(day1), day2);
        assert_eq!(next_day_r1.completed_round_in_cycle, 1);
        assert!(!next_day_r1.is_long_break);
        assert_eq!(next_day_r1.duration_seconds, 300);
    }

    #[test]
    fn clock_formatting_and_shanghai_date() {
        assert_eq!(format_clock(-5), "00:00");
        assert_eq!(format_clock(0), "00:00");
        assert_eq!(format_clock(1499), "24:59");
        assert_eq!(format_clock(3909), "01:05:09");
        // 2026-12-05T16:30:00Z = 2026-12-06 00:30:00 Asia/Shanghai
        let utc_ms = chrono::DateTime::parse_from_rfc3339("2026-12-05T16:30:00Z")
            .unwrap()
            .timestamp_millis();
        assert_eq!(shanghai_date_from_epoch_ms(utc_ms), "2026-12-06");
    }
}
