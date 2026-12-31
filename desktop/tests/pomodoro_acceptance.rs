use std::fs;
use std::net::TcpListener;
use std::path::{Path, PathBuf};
use std::process::{Child, Command, Stdio};
use std::sync::Mutex;
use std::thread;
use std::time::{Duration, Instant};

use twinstudy_desktop::api::ApiClient;
use twinstudy_desktop::models::{
    AuthSession, AuthUser, BreakState, CreatePlanRequest, FocusMode, FocusSessionDto,
    FocusStatus, LocalSettings, PendingFocusSettlement, SettlementAction, ThemeId, TodoItem,
    WindowGeometry, DEFAULT_SERVER_URL,
};
use twinstudy_desktop::storage::{resolve_data_dir, StorageStore, ENV_DESKTOP_DIR};
use twinstudy_desktop::theme::{color_to_hex, contrast_ratio};
use twinstudy_desktop::timer::{
    format_clock, shanghai_date_from_epoch_ms, shanghai_today, EarlyStopOutcome,
    PomodoroBreakCycle, PomodoroEngine,
};
use uuid::Uuid;

static ENV_MUTEX: Mutex<()> = Mutex::new(());

struct TempDirGuard {
    path: PathBuf,
}

impl TempDirGuard {
    fn new(label: &str) -> Self {
        let path = std::env::temp_dir().join(format!(
            "twinstudy_acceptance_{}_{}",
            label,
            Uuid::new_v4().simple()
        ));
        Self { path }
    }
}

impl Drop for TempDirGuard {
    fn drop(&mut self) {
        let _ = fs::remove_dir_all(&self.path);
    }
}

struct EnvVarGuard {
    key: &'static str,
    previous: Option<String>,
}

impl EnvVarGuard {
    fn set(key: &'static str, val: &Path) -> Self {
        let previous = std::env::var(key).ok();
        std::env::set_var(key, val);
        Self { key, previous }
    }
}

impl Drop for EnvVarGuard {
    fn drop(&mut self) {
        match &self.previous {
            Some(prev) => std::env::set_var(self.key, prev),
            None => std::env::remove_var(self.key),
        }
    }
}

fn locate_python(repo_root: &Path) -> String {
    if let Ok(explicit) = std::env::var("TWINSTUDY_PYTHON") {
        let trimmed = explicit.trim();
        if !trimmed.is_empty() {
            return trimmed.to_string();
        }
    }
    let venv_python = repo_root.join(".venv").join("Scripts").join("python.exe");
    if venv_python.exists() {
        return venv_python.to_string_lossy().into_owned();
    }
    "python".to_string()
}

struct TestServerGuard {
    child: Child,
    db_path: PathBuf,
    base_url: String,
}

impl TestServerGuard {
    fn start() -> Self {
        let manifest_dir = Path::new(env!("CARGO_MANIFEST_DIR"));
        let repo_root = manifest_dir
            .parent()
            .expect("desktop crate must live inside repo root");
        let python = locate_python(repo_root);

        let listener =
            TcpListener::bind("127.0.0.1:0").expect("failed to bind ephemeral localhost port");
        let port = listener
            .local_addr()
            .expect("failed to read ephemeral port")
            .port();
        drop(listener);

        let db_path = std::env::temp_dir().join(format!(
            "twinstudy_acceptance_db_{}.db",
            Uuid::new_v4().simple()
        ));
        let base_url = format!("http://127.0.0.1:{port}");

        let mut child = Command::new(&python)
            .args([
                "-m",
                "uvicorn",
                "server.app:app",
                "--host",
                "127.0.0.1",
                "--port",
                &port.to_string(),
                "--log-level",
                "warning",
            ])
            .current_dir(repo_root)
            .env("TWINSTUDY_DB", &db_path)
            .stdout(Stdio::null())
            .stderr(Stdio::piped())
            .spawn()
            .unwrap_or_else(|e| {
                panic!("failed to spawn uvicorn via python '{python}': {e}");
            });

        let client = ApiClient::new(&base_url);
        let deadline = Instant::now() + Duration::from_secs(20);
        loop {
            if let Some(status) = child.try_wait().expect("failed to poll child process") {
                let mut stderr_msg = String::new();
                if let Some(mut err) = child.stderr.take() {
                    use std::io::Read;
                    let _ = err.read_to_string(&mut stderr_msg);
                }
                panic!("uvicorn exited prematurely ({status}): {stderr_msg}");
            }
            if let Ok(health) = client.healthz() {
                if health.ok && health.db_ok {
                    break;
                }
            }
            if Instant::now() >= deadline {
                let _ = child.kill();
                let _ = child.wait();
                panic!("timed out waiting for uvicorn /healthz at {base_url}");
            }
            thread::sleep(Duration::from_millis(120));
        }

        Self {
            child,
            db_path,
            base_url,
        }
    }
}

impl Drop for TestServerGuard {
    fn drop(&mut self) {
        let _ = self.child.kill();
        let _ = self.child.wait();
        let _ = fs::remove_file(&self.db_path);
        let wal = PathBuf::from(format!("{}-wal", self.db_path.display()));
        let shm = PathBuf::from(format!("{}-shm", self.db_path.display()));
        let _ = fs::remove_file(wal);
        let _ = fs::remove_file(shm);
    }
}

fn epoch_ms_rfc3339(ts: &str) -> i64 {
    chrono::DateTime::parse_from_rfc3339(ts)
        .expect("valid RFC3339 timestamp")
        .timestamp_millis()
}

fn make_remote_session(
    mode: FocusMode,
    planned_minutes: i32,
    status: FocusStatus,
    elapsed_seconds: i32,
) -> FocusSessionDto {
    FocusSessionDto {
        id: format!("sess_{}", Uuid::new_v4().simple()),
        user_id: "user_1".to_string(),
        couple_id: None,
        plan_id: Some("plan_1".to_string()),
        subject: "数据结构复习".to_string(),
        mode,
        planned_minutes,
        status,
        started_at: 1_765_000_000.0,
        last_resumed_at: 1_765_000_000.0,
        accumulated_seconds: elapsed_seconds,
        elapsed_seconds,
        ended_at: None,
        earned_points: 0,
        co_study_minutes: 0,
        shared_points_earned: 0,
        note: String::new(),
    }
}

// ============================================================================
// 1. Pomodoro & Auto-Break Full Cycle State Machine (R2)
// ============================================================================

#[test]
fn acceptance_pomodoro_start_tick_pause_resume_natural_completion_and_short_break() {
    let t0 = epoch_ms_rfc3339("2026-12-06T09:00:00+08:00");
    let today = shanghai_date_from_epoch_ms(t0);
    assert_eq!(today, "2026-12-06");

    let mut session = PomodoroEngine::new_local_session(
        "local-pomo-1".to_string(),
        "高数第一章".to_string(),
        FocusMode::Pomodoro,
        25,
        Some("local-todo-1".to_string()),
        t0,
    );
    assert_eq!(session.status, FocusStatus::Running);
    assert_eq!(session.planned_minutes, 25);

    let mut anchor_ms = t0;
    let mut anchor_base = 0;

    // Tick 10 seconds
    let t_tick = t0 + 10_000;
    let elapsed_tick =
        PomodoroEngine::compute_live_elapsed_seconds(&session, t_tick, anchor_ms, anchor_base);
    assert_eq!(elapsed_tick, 10);
    let rem_tick = PomodoroEngine::compute_remaining_seconds(&session, elapsed_tick);
    assert_eq!(rem_tick, 25 * 60 - 10);
    assert_eq!(format_clock(rem_tick), "24:50");
    assert!(!PomodoroEngine::is_pomodoro_reached_zero(&session, elapsed_tick));

    // Pause at +10s and advance clock by 5 minutes; elapsed must stay frozen at 10s
    (anchor_ms, anchor_base) =
        PomodoroEngine::pause_session(&mut session, t_tick, anchor_ms, anchor_base);
    assert_eq!(session.status, FocusStatus::Paused);
    assert_eq!(anchor_base, 10);

    let t_while_paused = t_tick + 300_000;
    let elapsed_paused = PomodoroEngine::compute_live_elapsed_seconds(
        &session,
        t_while_paused,
        anchor_ms,
        anchor_base,
    );
    assert_eq!(elapsed_paused, 10);
    assert_eq!(
        PomodoroEngine::compute_remaining_seconds(&session, elapsed_paused),
        1490
    );
    assert!(!PomodoroEngine::is_pomodoro_reached_zero(
        &session,
        elapsed_paused
    ));

    // Resume and advance remaining 1490 seconds to reach planned_minutes * 60 = 1500s
    (anchor_ms, anchor_base) = PomodoroEngine::resume_session(&mut session, t_while_paused);
    assert_eq!(session.status, FocusStatus::Running);
    assert_eq!(anchor_base, 10);

    let t_natural_end = t_while_paused + 1_490_000;
    let elapsed_end = PomodoroEngine::compute_live_elapsed_seconds(
        &session,
        t_natural_end,
        anchor_ms,
        anchor_base,
    );
    assert_eq!(elapsed_end, 25 * 60);
    assert_eq!(
        PomodoroEngine::compute_remaining_seconds(&session, elapsed_end),
        0
    );
    assert!(PomodoroEngine::is_pomodoro_reached_zero(
        &session,
        elapsed_end
    ));
    assert!((PomodoroEngine::progress_fraction(&session, elapsed_end) - 1.0).abs() < 1e-6);

    // Natural completion triggers 5m (300s) short break, round 1/4, is_long_break = false
    let (br, advance) = PomodoroBreakCycle::start_break_from_completion(
        "brk-1".to_string(),
        0,
        None,
        &today,
        t_natural_end,
        session.subject.clone(),
        session.planned_minutes,
    );
    assert_eq!(advance.completed_round_in_cycle, 1);
    assert_eq!(advance.next_stored_count, 1);
    assert!(!advance.is_long_break);
    assert_eq!(advance.duration_seconds, 300);

    assert!(!br.is_long_break);
    assert_eq!(br.completed_round_in_cycle, 1);
    assert_eq!(br.total_seconds, 300);
    assert_eq!(br.round_badge_text(), "第 1/4 轮 · 课间短休");
    assert_eq!(br.remaining_seconds(t_natural_end), 300);
    assert!(!br.is_finished(t_natural_end + 299_000));
    assert!(br.is_finished(t_natural_end + 300_000));
}

#[test]
fn acceptance_full_four_round_cycle_long_break_and_round_five_restart() {
    let day = "2026-12-06";
    let mut stored_count = 0u8;
    let mut stored_date: Option<String> = None;
    let base_ms = epoch_ms_rfc3339("2026-12-06T10:00:00+08:00");

    // Rounds 1, 2, 3 -> 5m (300s) short breaks
    for expected_round in 1u8..=3u8 {
        let (br, res) = PomodoroBreakCycle::start_break_from_completion(
            format!("brk-{expected_round}"),
            stored_count,
            stored_date.as_deref(),
            day,
            base_ms + i64::from(expected_round) * 2_000_000,
            "专注任务".to_string(),
            25,
        );
        assert_eq!(res.completed_round_in_cycle, expected_round);
        assert!(!res.is_long_break);
        assert_eq!(res.duration_seconds, 300);
        assert_eq!(res.next_stored_count, expected_round);
        assert!(!br.is_long_break);
        assert_eq!(br.completed_round_in_cycle, expected_round);
        assert_eq!(br.total_seconds, 300);
        assert_eq!(
            br.round_badge_text(),
            format!("第 {expected_round}/4 轮 · 课间短休")
        );

        stored_count = res.next_stored_count;
        stored_date = Some(day.to_string());
    }

    // Round 4 -> 15m (900s) long break, stored cycle counter resets to 0
    let (br4, res4) = PomodoroBreakCycle::start_break_from_completion(
        "brk-4".to_string(),
        stored_count,
        stored_date.as_deref(),
        day,
        base_ms + 8_000_000,
        "专注任务".to_string(),
        25,
    );
    assert_eq!(res4.completed_round_in_cycle, 4);
    assert!(res4.is_long_break);
    assert_eq!(res4.duration_seconds, 900);
    assert_eq!(res4.next_stored_count, 0);
    assert!(br4.is_long_break);
    assert_eq!(br4.completed_round_in_cycle, 4);
    assert_eq!(br4.total_seconds, 900);
    assert_eq!(br4.round_badge_text(), "第 4/4 轮 · 深度长休");

    stored_count = res4.next_stored_count;
    assert_eq!(stored_count, 0);

    // Round 5 restarts cleanly at round 1/4 short break
    let (br5, res5) = PomodoroBreakCycle::start_break_from_completion(
        "brk-5".to_string(),
        stored_count,
        stored_date.as_deref(),
        day,
        base_ms + 10_000_000,
        "专注任务".to_string(),
        25,
    );
    assert_eq!(res5.completed_round_in_cycle, 1);
    assert!(!res5.is_long_break);
    assert_eq!(res5.duration_seconds, 300);
    assert_eq!(res5.next_stored_count, 1);
    assert_eq!(br5.round_badge_text(), "第 1/4 轮 · 课间短休");
}

#[test]
fn acceptance_early_stop_under_5s_and_5s_plus_and_free_mode_rules() {
    let day = "2026-12-06";
    let stored_count = 2u8;

    let pomo = make_remote_session(FocusMode::Pomodoro, 25, FocusStatus::Running, 0);

    // Early stop < 5s -> AbandonUnderFiveSeconds, no break, no cycle advance
    assert_eq!(
        PomodoroEngine::evaluate_early_stop(&pomo, 0),
        EarlyStopOutcome::AbandonUnderFiveSeconds
    );
    assert_eq!(
        PomodoroEngine::evaluate_early_stop(&pomo, 4),
        EarlyStopOutcome::AbandonUnderFiveSeconds
    );
    assert_eq!(
        PomodoroBreakCycle::advance_on_manual_stop_or_free(stored_count, Some(day), day),
        2
    );

    // Early stop >= 5s -> PromptPomodoro, finish early does not trigger break or advance cycle
    assert_eq!(
        PomodoroEngine::evaluate_early_stop(&pomo, 5),
        EarlyStopOutcome::PromptPomodoro
    );
    assert!(PomodoroEngine::is_under_one_minute(5));
    assert!(PomodoroEngine::is_under_one_minute(59));
    assert!(!PomodoroEngine::is_under_one_minute(60));
    assert_eq!(
        PomodoroBreakCycle::advance_on_manual_stop_or_free(stored_count, Some(day), day),
        2
    );

    // Free mode -> finish does NOT trigger auto-break or advance cycle; elapsed capped at 14400s
    let free = PomodoroEngine::new_local_session(
        "local-free".to_string(),
        "自由阅读".to_string(),
        FocusMode::Free,
        25, // ignored for Free -> becomes 0
        None,
        1_000,
    );
    assert_eq!(free.planned_minutes, 0);
    assert_eq!(
        PomodoroEngine::evaluate_early_stop(&free, 4),
        EarlyStopOutcome::AbandonUnderFiveSeconds
    );
    assert_eq!(
        PomodoroEngine::evaluate_early_stop(&free, 5),
        EarlyStopOutcome::PromptFree
    );
    assert_eq!(
        PomodoroEngine::evaluate_early_stop(&free, 3600),
        EarlyStopOutcome::PromptFree
    );

    // Elapsed capping at 14400s (4h)
    let free_live =
        PomodoroEngine::compute_live_elapsed_seconds(&free, 1_000 + 20_000_000, 1_000, 0);
    assert_eq!(free_live, 14400);
    assert_eq!(PomodoroEngine::compute_display_seconds(&free, free_live), 14400);
    assert_eq!(format_clock(free_live), "04:00:00");
    assert_eq!(PomodoroEngine::compute_remaining_seconds(&free, free_live), 0);
    assert!(!PomodoroEngine::is_pomodoro_reached_zero(&free, free_live));
    assert_eq!(
        PomodoroBreakCycle::advance_on_manual_stop_or_free(stored_count, Some(day), day),
        2
    );
}

#[test]
fn acceptance_skip_break_preserves_cycle_count_one_to_two() {
    let day = "2026-12-06";

    // Complete round 1 -> stored = 1
    let r1 = PomodoroBreakCycle::advance_on_natural_completion(0, None, day);
    assert_eq!(r1.completed_round_in_cycle, 1);
    assert_eq!(r1.next_stored_count, 1);

    // Skip break -> count remains 1 (not reset to 0, not incremented to 2)
    let after_skip = PomodoroBreakCycle::on_skip_break(r1.next_stored_count, Some(day), day);
    assert_eq!(after_skip, 1);

    // Next natural pomodoro completes -> round 2/4
    let r2 = PomodoroBreakCycle::advance_on_natural_completion(after_skip, Some(day), day);
    assert_eq!(r2.completed_round_in_cycle, 2);
    assert!(!r2.is_long_break);
    assert_eq!(r2.duration_seconds, 300);
    assert_eq!(r2.next_stored_count, 2);
}

#[test]
fn acceptance_cross_midnight_resets_cycle_while_preserving_active_break() {
    // 2026-12-05 23:55:00 Asia/Shanghai
    let before_midnight = epoch_ms_rfc3339("2026-12-05T23:55:00+08:00");
    let day1 = shanghai_date_from_epoch_ms(before_midnight);
    assert_eq!(day1, "2026-12-05");

    // Round 4 natural completion starts 15m (900s) long break spanning midnight until 00:10:00
    let (long_break, res4) = PomodoroBreakCycle::start_break_from_completion(
        "brk-midnight-4".to_string(),
        3,
        Some(&day1),
        &day1,
        before_midnight,
        "英语真题".to_string(),
        25,
    );
    assert!(res4.is_long_break);
    assert_eq!(res4.completed_round_in_cycle, 4);
    assert_eq!(res4.next_stored_count, 0);

    // Also test a short break (round 2) started at 23:58:00 crossing midnight until 00:03:00
    let before_midnight_short = epoch_ms_rfc3339("2026-12-05T23:58:00+08:00");
    let (short_break_r2, res2) = PomodoroBreakCycle::start_break_from_completion(
        "brk-midnight-2".to_string(),
        1,
        Some(&day1),
        &day1,
        before_midnight_short,
        "英语作文".to_string(),
        25,
    );
    assert!(!res2.is_long_break);
    assert_eq!(res2.completed_round_in_cycle, 2);
    assert_eq!(res2.next_stored_count, 2);

    // Cross midnight to 2026-12-06 00:02:00 Asia/Shanghai
    let after_midnight = epoch_ms_rfc3339("2026-12-06T00:02:00+08:00");
    let day2 = shanghai_date_from_epoch_ms(after_midnight);
    assert_eq!(day2, "2026-12-06");

    // Stored cycle count for day1 resets to 0 on day2
    assert_eq!(
        PomodoroBreakCycle::normalized_count_for_date(2, Some(&day1), &day2),
        0
    );
    assert_eq!(
        PomodoroBreakCycle::normalized_count_for_date(3, Some(&day1), &day2),
        0
    );

    // Active BreakState still preserves its own is_long_break & completed_round_in_cycle across midnight!
    assert!(long_break.is_long_break);
    assert_eq!(long_break.completed_round_in_cycle, 4);
    assert_eq!(long_break.round_badge_text(), "第 4/4 轮 · 深度长休");
    assert_eq!(long_break.remaining_seconds(after_midnight), 480);
    assert!(!long_break.is_finished(after_midnight));

    assert!(!short_break_r2.is_long_break);
    assert_eq!(short_break_r2.completed_round_in_cycle, 2);
    assert_eq!(short_break_r2.round_badge_text(), "第 2/4 轮 · 课间短休");
    assert_eq!(short_break_r2.remaining_seconds(after_midnight), 60);
    assert!(!short_break_r2.is_finished(after_midnight));

    // At 00:10:00 Asia/Shanghai (before_midnight + 900s), break finishes
    let end_ms = epoch_ms_rfc3339("2026-12-06T00:10:00+08:00");
    assert_eq!(long_break.remaining_seconds(end_ms), 0);
    assert!(long_break.is_finished(end_ms));

    // Next natural pomodoro on day2 starts from round 1/4 regardless of day1's stored count
    let next_on_day2 = PomodoroBreakCycle::advance_on_natural_completion(2, Some(&day1), &day2);
    assert_eq!(next_on_day2.completed_round_in_cycle, 1);
    assert!(!next_on_day2.is_long_break);
}

#[test]
fn acceptance_takeover_remote_overtime_session_no_underflow() {
    let now_ms = epoch_ms_rfc3339("2026-12-06T12:00:00+08:00");

    // Exact boundary: elapsed == planned_minutes * 60
    let exact = make_remote_session(FocusMode::Pomodoro, 25, FocusStatus::Running, 1500);
    let taken_exact = PomodoroEngine::takeover_remote_session(exact, now_ms);
    assert_eq!(taken_exact.session.elapsed_seconds, 1500);
    assert_eq!(taken_exact.remaining_seconds, 0);
    assert!(taken_exact.immediately_completed);

    // Overtime while running: elapsed > planned_minutes * 60
    let overtime = make_remote_session(FocusMode::Pomodoro, 25, FocusStatus::Running, 4200);
    let taken_overtime = PomodoroEngine::takeover_remote_session(overtime, now_ms);
    assert_eq!(taken_overtime.session.elapsed_seconds, 1500);
    assert_eq!(taken_overtime.session.accumulated_seconds, 1500);
    assert_eq!(taken_overtime.remaining_seconds, 0);
    assert!(taken_overtime.immediately_completed);

    // Overtime while paused: remaining is 0 without underflow, not immediately_completed because paused
    let overtime_paused = make_remote_session(FocusMode::Pomodoro, 25, FocusStatus::Paused, 2000);
    let taken_paused = PomodoroEngine::takeover_remote_session(overtime_paused, now_ms);
    assert_eq!(taken_paused.session.elapsed_seconds, 1500);
    assert_eq!(taken_paused.remaining_seconds, 0);
    assert!(!taken_paused.immediately_completed);

    // Extreme elapsed passed to compute_remaining_seconds never underflows
    assert_eq!(
        PomodoroEngine::compute_remaining_seconds(&taken_overtime.session, i32::MAX),
        0
    );
}

// ============================================================================
// 2. Offline / Unauthenticated & Storage Isolation (R1, Boundary)
// ============================================================================

#[test]
fn acceptance_storage_isolation_env_override_and_all_six_files_atomic() {
    let _env_lock = ENV_MUTEX.lock().expect("env mutex should not be poisoned");
    let dir_guard = TempDirGuard::new("env_profile");
    let _env_guard = EnvVarGuard::set(ENV_DESKTOP_DIR, &dir_guard.path);

    let resolved = resolve_data_dir().expect("TWINSTUDY_DESKTOP_DIR should resolve");
    assert_eq!(resolved, dir_guard.path);

    let store = StorageStore::from_env().expect("StorageStore::from_env should succeed");
    assert_eq!(store.root_dir(), dir_guard.path.as_path());

    // 1. local_todos.json (pomodoro + [free] offline todos)
    let local_pomo = TodoItem {
        id: format!("local-{}", Uuid::new_v4()),
        couple_id: None,
        creator_id: "local".to_string(),
        scope: "personal".to_string(),
        title: "离线背单词".to_string(),
        category: "英语".to_string(),
        target_minutes: 30,
        due_date: "2026-12-06".to_string(),
        note: String::new(),
        my_completed: false,
        partner_completed: false,
        my_focused_minutes: 0,
        partner_focused_minutes: 0,
        created_at: 100.0,
        is_local_only: true,
        prefer_free_mode: false,
        timer_mode: "pomodoro".to_string(),
    };
    let local_free = TodoItem {
        id: format!("local-{}", Uuid::new_v4()),
        couple_id: None,
        creator_id: "local".to_string(),
        scope: "personal".to_string(),
        title: "离线论文泛读".to_string(),
        category: "论文".to_string(),
        target_minutes: 25,
        due_date: "2026-12-06".to_string(),
        note: "[free]".to_string(),
        my_completed: true,
        partner_completed: false,
        my_focused_minutes: 0,
        partner_focused_minutes: 0,
        created_at: 200.0,
        is_local_only: true,
        prefer_free_mode: false,
        timer_mode: "pomodoro".to_string(),
    };
    store
        .save_local_todos(&[local_pomo.clone(), local_free.clone()])
        .expect("save_local_todos should succeed");
    let loaded_todos = store.load_local_todos();
    assert_eq!(loaded_todos.len(), 2);
    assert!(loaded_todos[0].is_local_only);
    assert!(!loaded_todos[0].prefer_free_mode);
    assert_eq!(loaded_todos[0].focus_mode(), FocusMode::Pomodoro);
    assert_eq!(loaded_todos[0].focus_planned_minutes(), 30);
    assert!(loaded_todos[1].is_local_only);
    assert!(loaded_todos[1].prefer_free_mode);
    assert_eq!(loaded_todos[1].focus_mode(), FocusMode::Free);
    assert_eq!(loaded_todos[1].focus_planned_minutes(), 0);

    assert_eq!(LocalSettings::default().server_url, DEFAULT_SERVER_URL);
    assert_eq!(DEFAULT_SERVER_URL, "https://tiantaishiju.top/twinstudy");

    // 2. settings.json
    let settings = LocalSettings {
        server_url: "http://127.0.0.1:47870/".to_string(),
        theme_id: ThemeId::MintGreen,
        font_style: twinstudy_desktop::models::FontStyle::YaHei,
        always_on_top: true,
        opacity: 0.75,
        locked: true,
        scale: 1.15,
        animations_enabled: true,
        sound_enabled: false,
        notifications_enabled: true,
        close_to_tray: true,
        auto_mini_on_focus: true,
        pomodoro_cycle_count: 2,
        pomodoro_cycle_date: Some("2026-12-06".to_string()),
    };
    store
        .save_settings(&settings)
        .expect("save_settings should succeed");
    let loaded_settings = store.load_settings();
    assert_eq!(loaded_settings.server_url, "http://127.0.0.1:47870");
    assert_eq!(loaded_settings.theme_id, ThemeId::MintGreen);
    assert!(loaded_settings.always_on_top);
    assert!((loaded_settings.opacity - 0.75).abs() < 1e-6);
    assert!((loaded_settings.scale - 1.15).abs() < 1e-6);
    assert_eq!(loaded_settings.pomodoro_cycle_count, 2);

    // 3. auth.json
    let auth = AuthSession {
        token: "tok_offline_test".to_string(),
        user: AuthUser {
            id: "u_local".to_string(),
            username: "tester".to_string(),
            display_name: "测试用户".to_string(),
            avatar_emoji: "🌱".to_string(),
            study_goal: "考研".to_string(),
            daily_target_minutes: 90,
            couple_id: None,
            starlight_points: 0,
            total_starlight_earned: 0,
        },
    };
    store.save_auth(&auth).expect("save_auth should succeed");
    assert_eq!(store.load_auth(), Some(auth));

    // 4. break_state.json
    let br = BreakState {
        id: "brk_saved".to_string(),
        total_seconds: 900,
        end_epoch_ms: 1_765_001_000_000,
        is_long_break: true,
        completed_round_in_cycle: 4,
        last_subject: "离线背单词".to_string(),
        last_planned_minutes: 30,
    };
    store
        .save_break_state(&br)
        .expect("save_break_state should succeed");
    assert_eq!(store.load_break_state(), Some(br));

    // 5. pending_settlement.json
    let pending = PendingFocusSettlement {
        session_id: "sess_pending_1".to_string(),
        action: SettlementAction::Finish,
        note: "断网兜底".to_string(),
        is_natural_pomodoro: true,
        subject: "高数".to_string(),
        planned_minutes: 25,
    };
    store
        .save_pending_settlement(&pending)
        .expect("save_pending_settlement should succeed");
    assert_eq!(store.load_pending_settlement(), Some(pending));

    // 6. geometry.json
    let geom = WindowGeometry {
        x: Some(320.0),
        y: Some(180.0),
        main_height: 440.0,
    };
    store
        .save_geometry(&geom)
        .expect("save_geometry should succeed");
    assert_eq!(store.load_geometry(), geom);

    // Verify all 6 JSON files exist and atomic write left zero stray .tmp files
    for expected in [
        "local_todos.json",
        "settings.json",
        "auth.json",
        "break_state.json",
        "pending_settlement.json",
        "geometry.json",
    ] {
        assert!(
            store.path_for(expected).exists(),
            "expected {expected} to exist in isolated temp dir"
        );
    }

    // Re-save settings multiple times to ensure replacement leaves no .tmp files
    store.save_settings(&LocalSettings::default()).unwrap();
    let stray_tmp: Vec<String> = fs::read_dir(&dir_guard.path)
        .unwrap()
        .filter_map(Result::ok)
        .map(|e| e.file_name().to_string_lossy().into_owned())
        .filter(|name| name.ends_with(".tmp"))
        .collect();
    assert!(
        stray_tmp.is_empty(),
        "atomic write left stray .tmp files: {stray_tmp:?}"
    );

    // Clear operations remove auth, break_state, pending_settlement cleanly
    store.clear_auth().unwrap();
    store.clear_break_state().unwrap();
    store.clear_pending_settlement().unwrap();
    assert!(store.load_auth().is_none());
    assert!(store.load_break_state().is_none());
    assert!(store.load_pending_settlement().is_none());
}

// ============================================================================
// 3. Live Server Sync Edge Cases (uvicorn + temp TWINSTUDY_DB on ephemeral port)
// ============================================================================

#[test]
fn acceptance_live_server_offline_upload_idempotency_free_todo_409_recovery_and_token_invalidation()
{
    let server = TestServerGuard::start();
    let store_guard = TempDirGuard::new("sync_store");
    let store = StorageStore::with_dir(&store_guard.path);
    let mut client = ApiClient::new(&server.base_url);

    let today = shanghai_today();

    // Create offline local todos before login (including a free-mode todo)
    let offline_todos = vec![
        TodoItem {
            id: format!("local-{}", Uuid::new_v4()),
            couple_id: None,
            creator_id: "local".to_string(),
            scope: "personal".to_string(),
            title: "离线新建番茄待办".to_string(),
            category: "专业课".to_string(),
            target_minutes: 30,
            due_date: today.clone(),
            note: String::new(),
            my_completed: false,
            partner_completed: false,
            my_focused_minutes: 0,
            partner_focused_minutes: 0,
            created_at: 1.0,
            is_local_only: true,
            prefer_free_mode: false,
            timer_mode: "pomodoro".to_string(),
        },
        TodoItem {
            id: format!("local-{}", Uuid::new_v4()),
            couple_id: None,
            creator_id: "local".to_string(),
            scope: "personal".to_string(),
            title: "自由正计时阅读".to_string(),
            category: "阅读".to_string(),
            target_minutes: 25, // satisfies server ge=5, le=480 even for free-mode todo
            due_date: today.clone(),
            note: "[free]".to_string(),
            my_completed: false,
            partner_completed: false,
            my_focused_minutes: 0,
            partner_focused_minutes: 0,
            created_at: 2.0,
            is_local_only: true,
            prefer_free_mode: true,
            timer_mode: "free".to_string(),
        },
    ];
    store.save_local_todos(&offline_todos).unwrap();

    // Register user
    let username = format!("acc_{}", &Uuid::new_v4().simple().to_string()[..10]);
    let password = "AcceptPass123!";
    let auth = client
        .register(&username, password, "验收测试号", "🌱", "验收同步")
        .expect("register should succeed");
    store.save_auth(&auth).unwrap();

    // Upload offline local todos with Idempotency-Key (and replay same Idempotency-Key)
    let mut uploaded_ids = Vec::new();
    for local_todo in store.load_local_todos() {
        let idem_key = Uuid::new_v4().to_string();
        let req = CreatePlanRequest {
            title: local_todo.title.clone(),
            category: local_todo.category.clone(),
            scope: "personal".to_string(),
            target_minutes: if local_todo.prefer_free_mode {
                0
            } else {
                local_todo.target_minutes.clamp(5, 480)
            },
            timer_mode: if local_todo.prefer_free_mode {
                Some("free".to_string())
            } else {
                None
            },
            due_date: local_todo.due_date.clone(),
            note: local_todo.note.clone(),
        };
        let first = client
            .create_plan(&auth.token, &req, Some(&idem_key))
            .expect("upload local todo should succeed with 201");
        let duplicate = client
            .create_plan(&auth.token, &req, Some(&idem_key))
            .expect("duplicate Idempotency-Key should return same todo without creating duplicate");
        assert_eq!(first.id, duplicate.id);
        assert_ne!(first.id, local_todo.id);
        uploaded_ids.push(first.id);
    }
    store.save_local_todos(&[]).unwrap();
    assert!(store.load_local_todos().is_empty());

    // Fetch plans and verify exactly 2 todos exist (no duplicates) & [free] round-trips cleanly
    let plans = client
        .list_plans(&auth.token, Some(&today))
        .expect("list_plans should succeed");
    let visible = ApiClient::merge_visible_plans(plans);
    assert_eq!(visible.len(), 2);

    let free_todo = visible
        .iter()
        .find(|t| t.title == "自由正计时阅读")
        .expect("free-mode todo should round-trip");
    assert_eq!(free_todo.target_minutes, 0);
    assert_eq!(free_todo.timer_mode, "free");
    assert!(free_todo.prefer_free_mode);
    assert_eq!(free_todo.focus_mode(), FocusMode::Free);
    assert_eq!(free_todo.focus_planned_minutes(), 0);

    // Start focus from the free-mode todo and finish cleanly
    let free_session = client
        .focus_start(
            &auth.token,
            &free_todo.focus_subject(),
            free_todo.focus_mode(),
            free_todo.focus_planned_minutes(),
            Some(&free_todo.id),
        )
        .expect("free focus start should succeed");
    assert_eq!(free_session.mode, FocusMode::Free);
    assert_eq!(free_session.planned_minutes, 0);
    assert_eq!(
        free_session.plan_id.as_deref(),
        Some(free_todo.id.as_str())
    );
    client
        .focus_finish(&auth.token, &free_session.id, "")
        .expect("finish free session should succeed");

    // 409 active focus conflict handling:
    // Start session 1 -> starting session 2 returns 409 -> GET /focus/state recovers session 1 -> finish -> start session 3 succeeds
    let pomo_todo = visible
        .iter()
        .find(|t| t.title == "离线新建番茄待办")
        .expect("pomodoro todo should round-trip");
    let session_1 = client
        .focus_start(
            &auth.token,
            &pomo_todo.focus_subject(),
            pomo_todo.focus_mode(),
            pomo_todo.focus_planned_minutes(),
            Some(&pomo_todo.id),
        )
        .expect("first focus start should succeed");

    let conflict_err = client
        .focus_start(&auth.token, "并发冲突测试", FocusMode::Pomodoro, 25, None)
        .expect_err("second concurrent focus start must fail with 409");
    assert!(conflict_err.is_conflict());
    assert_eq!(conflict_err.status, Some(409));

    let recovered = client
        .focus_state(&auth.token)
        .expect("focus_state recovery should succeed");
    let active_recovered = recovered
        .active
        .expect("active session must be recovered on 409");
    assert_eq!(active_recovered.id, session_1.id);
    assert_eq!(active_recovered.subject, "离线新建番茄待办");
    assert_eq!(active_recovered.planned_minutes, 30);

    client
        .focus_finish(&auth.token, &active_recovered.id, "冲突恢复后结算")
        .expect("finishing recovered session should succeed");

    let session_3 = client
        .focus_start(&auth.token, "恢复后新番茄", FocusMode::Pomodoro, 25, None)
        .expect("new session after finishing recovered session must succeed");
    client
        .focus_abandon(&auth.token, &session_3.id)
        .expect("abandoning cleanup session should succeed");

    // Bad token -> 401
    let bad_token_err = client
        .me("bad-invalid-token")
        .expect_err("invalid token must return 401");
    assert!(bad_token_err.is_unauthorized());
    assert_eq!(bad_token_err.status, Some(401));

    // Logout -> token invalidated (401) & local auth cleared
    client
        .logout(&auth.token)
        .expect("logout should succeed");
    let after_logout_err = client
        .me(&auth.token)
        .expect_err("token after logout must return 401");
    assert!(after_logout_err.is_unauthorized());
    assert_eq!(after_logout_err.status, Some(401));

    store.clear_auth().unwrap();
    assert!(store.load_auth().is_none());

    // Changing server_url trims trailing slash & updates client cleanly
    client.set_base_url(format!("{DEFAULT_SERVER_URL}///"));
    assert_eq!(client.base_url(), DEFAULT_SERVER_URL);
    client.set_base_url("http://127.0.0.1:47870///");
    assert_eq!(client.base_url(), "http://127.0.0.1:47870");
}

// ============================================================================
// 4. Theme Completeness (R3)
// ============================================================================

#[test]
fn acceptance_theme_twin_warm_hexes_and_all_six_themes_contrast() {
    let warm = ThemeId::TwinWarm.palette();
    assert_eq!(color_to_hex(warm.canvas_bg), "#FAF7F2");
    assert_eq!(color_to_hex(warm.card_bg), "#FFFFFF");
    assert_eq!(color_to_hex(warm.accent), "#2F6F5E");
    assert_eq!(color_to_hex(warm.button_bg), "#2F6F5E");
    assert_eq!(color_to_hex(warm.coral), "#D96B52");
    assert_eq!(color_to_hex(warm.amber), "#C98A2C");

    let all = ThemeId::all();
    assert_eq!(all.len(), 8);
    assert!(all.contains(&ThemeId::TwinWarm));
    assert!(all.contains(&ThemeId::SkyBlue));
    assert!(all.contains(&ThemeId::SakuraPink));
    assert!(all.contains(&ThemeId::MintGreen));
    assert!(all.contains(&ThemeId::Lavender));
    assert!(all.contains(&ThemeId::Slate));
    assert!(all.contains(&ThemeId::EditorialPaper));
    assert!(all.contains(&ThemeId::InkNight));
    assert!(ThemeId::InkNight.palette().is_dark());
    assert!(!ThemeId::EditorialPaper.palette().is_dark());

    for &theme_id in all {
        let p = theme_id.palette();
        assert_eq!(p.id, theme_id);
        assert!(!theme_id.label().is_empty());
        assert!(!p.name.is_empty());

        assert!(
            contrast_ratio(p.button_text, p.button_bg) >= 4.5,
            "button contrast failed for {:?}: {}",
            theme_id,
            contrast_ratio(p.button_text, p.button_bg)
        );
        assert!(
            contrast_ratio(p.text_primary, p.card_bg) >= 7.0,
            "card primary text contrast failed for {:?}",
            theme_id
        );
        assert!(
            contrast_ratio(p.text_primary, p.canvas_bg) >= 7.0,
            "canvas primary text contrast failed for {:?}",
            theme_id
        );
        assert!(
            contrast_ratio(p.text_primary, p.break_bg) >= 7.0,
            "break primary text contrast failed for {:?}",
            theme_id
        );
        assert!(
            contrast_ratio(p.text_secondary, p.card_bg) >= 4.5,
            "secondary text contrast failed for {:?}",
            theme_id
        );
    }
}
