use std::fs;
use std::net::TcpListener;
use std::path::{Path, PathBuf};
use std::process::{Child, Command, Stdio};
use std::thread;
use std::time::{Duration, Instant};

use egui::{self, Event, Modifiers, PointerButton, Pos2, RawInput, Rect, Vec2};
use twinstudy_desktop::api::ApiClient;
use twinstudy_desktop::models::{
    AppAction, AppView, CreatePlanRequest, DesktopState, DialogState, FocusMode, FocusStatus,
    ThemeId, TodoItem, UpdatePlanRequest,
};
use twinstudy_desktop::timer::{shanghai_today, PomodoroEngine};
use twinstudy_desktop::ui;
use uuid::Uuid;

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
            "twinstudy_challenger_{}.db",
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

fn click_at(ctx: &egui::Context, state: &mut DesktopState, screen_size: Vec2, pos: Pos2) -> Vec<AppAction> {
    let mut actions = Vec::new();
    let now_ms = 1_765_000_000_000;

    // Frame 1: move pointer to target
    let input_move = RawInput {
        screen_rect: Some(Rect::from_min_size(Pos2::ZERO, screen_size)),
        events: vec![Event::PointerMoved(pos)],
        ..Default::default()
    };
    let _ = ctx.run(input_move, |ctx| {
        actions.clear();
        ui::render_app_contents(ctx, state, now_ms, &mut actions);
    });

    // Frame 2: press
    let input_press = RawInput {
        screen_rect: Some(Rect::from_min_size(Pos2::ZERO, screen_size)),
        events: vec![
            Event::PointerMoved(pos),
            Event::PointerButton {
                pos,
                button: PointerButton::Primary,
                pressed: true,
                modifiers: Modifiers::NONE,
            },
        ],
        ..Default::default()
    };
    let _ = ctx.run(input_press, |ctx| {
        actions.clear();
        ui::render_app_contents(ctx, state, now_ms, &mut actions);
    });

    // Frame 3: release
    let input_release = RawInput {
        screen_rect: Some(Rect::from_min_size(Pos2::ZERO, screen_size)),
        events: vec![
            Event::PointerMoved(pos),
            Event::PointerButton {
                pos,
                button: PointerButton::Primary,
                pressed: false,
                modifiers: Modifiers::NONE,
            },
        ],
        ..Default::default()
    };
    let _ = ctx.run(input_release, |ctx| {
        actions.clear();
        ui::render_app_contents(ctx, state, now_ms, &mut actions);
    });

    actions
}

#[test]
fn probe_modal_dialog_buttons_are_clickable_above_backdrop() {
    let ctx = egui::Context::default();
    let mut state = DesktopState::default();
    let session = PomodoroEngine::new_local_session(
        "local-1".to_string(),
        "测试任务".to_string(),
        FocusMode::Pomodoro,
        25,
        None,
        1_765_000_000_000,
    );
    state.active_focus = Some(session);
    state.focus_anchor_ms = 1_765_000_000_000;
    state.focus_anchor_base_seconds = 10;
    state.view = AppView::FocusExpanded;
    state.dialog = DialogState::StopPomodoroConfirm;

    let screen_size = Vec2::new(332.0, 412.0);

    // Warm up layout for 2 frames so Window finishes sizing & centering
    for _ in 0..2 {
        let mut dummy = Vec::new();
        let _ = ctx.run(
            RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, screen_size)),
                ..Default::default()
            },
            |ctx| ui::render_app_contents(ctx, &mut state, 1_765_000_000_000, &mut dummy),
        );
    }

    // Sweep across the dialog button row (centered at x=166, y around 220..260)
    let mut triggered = Vec::new();
    for y in (180..=270).step_by(8) {
        for x in (40..=292).step_by(20) {
            let acts = click_at(&ctx, &mut state, screen_size, Pos2::new(x as f32, y as f32));
            triggered.extend(acts);
        }
    }

    assert!(
        triggered.iter().any(|a| matches!(
            a,
            AppAction::DismissDialog
                | AppAction::ConfirmFinishFocusEarly
                | AppAction::RequestAbandonFocus
        )),
        "Modal dialog buttons could NOT be clicked anywhere! Backdrop (Order::Foreground) steals clicks from modal Window (Order::Middle). triggered={triggered:?}"
    );
}

#[test]
fn probe_mini_bar_buttons_are_clickable() {
    let ctx = egui::Context::default();
    let mut state = DesktopState::default();
    let session = PomodoroEngine::new_local_session(
        "local-1".to_string(),
        "测试任务".to_string(),
        FocusMode::Pomodoro,
        25,
        None,
        1_765_000_000_000,
    );
    state.active_focus = Some(session);
    state.focus_anchor_ms = 1_765_000_000_000;
    state.focus_anchor_base_seconds = 10;
    state.view = AppView::FocusMini;
    state.mini_collapsed = false;
    state.last_mini_hover_ms = 1_765_000_000_000;

    let screen_size = Vec2::new(332.0, 92.0);
    for _ in 0..2 {
        let mut dummy = Vec::new();
        let _ = ctx.run(
            RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, screen_size)),
                ..Default::default()
            },
            |ctx| ui::render_app_contents(ctx, &mut state, 1_765_000_000_000, &mut dummy),
        );
    }

    // Click around right-side buttons in FocusMini (x=200..320, y=47)
    let mut triggered = Vec::new();
    for x in (190..=320).step_by(10) {
        let acts = click_at(&ctx, &mut state, screen_size, Pos2::new(x as f32, 47.0));
        triggered.extend(acts);
    }

    assert!(
        triggered.contains(&AppAction::RequestStopFocus),
        "Mini stop button not clickable: {triggered:?}"
    );
    assert!(
        triggered.contains(&AppAction::TogglePauseResume),
        "Mini pause/resume button not clickable: {triggered:?}"
    );
    assert!(
        triggered.contains(&AppAction::SwitchView(AppView::FocusExpanded)),
        "Mini expand button not clickable: {triggered:?}"
    );
    assert!(
        triggered.contains(&AppAction::ToggleAlwaysOnTop),
        "Mini pin button not clickable: {triggered:?}"
    );
}

#[test]
fn probe_top_bar_buttons_are_clickable() {
    let ctx = egui::Context::default();
    let mut state = DesktopState::default();
    state.view = AppView::TodoList;

    let screen_size = Vec2::new(332.0, 412.0);
    for _ in 0..2 {
        let mut dummy = Vec::new();
        let _ = ctx.run(
            RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, screen_size)),
                ..Default::default()
            },
            |ctx| ui::render_app_contents(ctx, &mut state, 1_765_000_000_000, &mut dummy),
        );
    }

    let mut triggered = Vec::new();
    for x in (20..=324).step_by(12) {
        let acts = click_at(&ctx, &mut state, screen_size, Pos2::new(x as f32, 16.0));
        triggered.extend(acts);
    }

    assert!(
        triggered.contains(&AppAction::ToggleAlwaysOnTop),
        "Top bar pin button not clickable: {triggered:?}"
    );
    assert!(
        triggered.contains(&AppAction::ToggleLocked),
        "Top bar lock button not clickable: {triggered:?}"
    );
    assert!(
        triggered.contains(&AppAction::OpenSettings(true)),
        "Top bar settings button not clickable: {triggered:?}"
    );
    assert!(
        triggered.contains(&AppAction::HideToTray),
        "Top bar hide/minimize button not clickable: {triggered:?}"
    );
}

#[test]
fn probe_todo_row_controls_are_clickable_despite_context_menu() {
    let ctx = egui::Context::default();
    let mut state = DesktopState::default();
    state.view = AppView::TodoList;
    state.todos = vec![TodoItem {
        id: "t_probe_1".to_string(),
        couple_id: None,
        creator_id: "local".to_string(),
        scope: "personal".to_string(),
        title: "探针待办".to_string(),
        category: "专业课".to_string(),
        target_minutes: 25,
        due_date: "2026-12-06".to_string(),
        note: String::new(),
        my_completed: false,
        partner_completed: false,
        my_focused_minutes: 0,
        partner_focused_minutes: 0,
        created_at: 1.0,
        is_local_only: true,
        prefer_free_mode: false,
        timer_mode: "pomodoro".to_string(),
    }];
    let screen_size = Vec2::new(332.0, 412.0);
    for _ in 0..2 {
        let mut dummy = Vec::new();
        let _ = ctx.run(
            RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, screen_size)),
                ..Default::default()
            },
            |ctx| ui::render_app_contents(ctx, &mut state, 1_765_000_000_000, &mut dummy),
        );
    }
    let mut todo_actions = Vec::new();
    for y in (70..=220).step_by(8) {
        for x in (18..=312).step_by(12) {
            let acts = click_at(&ctx, &mut state, screen_size, Pos2::new(x as f32, y as f32));
            todo_actions.extend(acts);
        }
    }
    assert!(
        todo_actions.contains(&AppAction::ToggleTodo {
            id: "t_probe_1".to_string()
        }),
        "Todo checkbox NOT clickable! row_frame.response.context_menu() steals clicks: {todo_actions:?}"
    );
    assert!(
        todo_actions.contains(&AppAction::StartFocusFromTodo {
            todo_id: "t_probe_1".to_string()
        }),
        "Todo hover-reveal Start button NOT clickable! row_frame.response.context_menu() steals clicks: {todo_actions:?}"
    );
}

#[test]
fn probe_active_plan_row_switches_to_focus_instead_of_restarting() {
    let ctx = egui::Context::default();
    let mut state = DesktopState::default();
    state.view = AppView::TodoList;
    state.todos = vec![TodoItem {
        id: "t_active_1".to_string(),
        couple_id: None,
        creator_id: "u1".to_string(),
        scope: "personal".to_string(),
        title: "专注中待办".to_string(),
        category: "专业课".to_string(),
        target_minutes: 45,
        due_date: "2026-12-06".to_string(),
        note: String::new(),
        my_completed: false,
        partner_completed: false,
        my_focused_minutes: 25,
        partner_focused_minutes: 0,
        created_at: 1.0,
        is_local_only: false,
        prefer_free_mode: false,
        timer_mode: "pomodoro".to_string(),
    }];
    state.active_focus = Some(PomodoroEngine::new_local_session(
        "s_active".to_string(),
        "专注中待办".to_string(),
        FocusMode::Pomodoro,
        45,
        Some("t_active_1".to_string()),
        1_765_000_000_000,
    ));

    let screen_size = Vec2::new(332.0, 412.0);
    for _ in 0..2 {
        let mut dummy = Vec::new();
        let _ = ctx.run(
            RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, screen_size)),
                ..Default::default()
            },
            |ctx| ui::render_app_contents(ctx, &mut state, 1_765_000_000_000, &mut dummy),
        );
    }

    let mut actions = Vec::new();
    for y in (70..=220).step_by(8) {
        for x in (235..=312).step_by(10) {
            actions.extend(click_at(
                &ctx,
                &mut state,
                screen_size,
                Pos2::new(x as f32, y as f32),
            ));
        }
    }
    assert!(
        actions.contains(&AppAction::SwitchView(AppView::FocusExpanded)),
        "Clicking active running plan capsule must switch to FocusExpanded: {actions:?}"
    );
    assert!(
        !actions.contains(&AppAction::StartFocusFromTodo {
            todo_id: "t_active_1".to_string()
        }),
        "Clicking active running plan capsule must NOT restart focus: {actions:?}"
    );

    // Paused active session must also switch to FocusExpanded instead of restarting
    state.active_focus.as_mut().unwrap().status = FocusStatus::Paused;
    let mut paused_actions = Vec::new();
    for y in (70..=220).step_by(8) {
        for x in (235..=312).step_by(10) {
            paused_actions.extend(click_at(
                &ctx,
                &mut state,
                screen_size,
                Pos2::new(x as f32, y as f32),
            ));
        }
    }
    assert!(
        paused_actions.contains(&AppAction::SwitchView(AppView::FocusExpanded)),
        "Clicking active paused plan capsule must switch to FocusExpanded: {paused_actions:?}"
    );
    assert!(
        !paused_actions.contains(&AppAction::StartFocusFromTodo {
            todo_id: "t_active_1".to_string()
        }),
        "Clicking active paused plan capsule must NOT restart focus: {paused_actions:?}"
    );
}

#[test]
fn probe_break_and_settings_interactions() {
    let screen_size = Vec2::new(332.0, 412.0);

    // 1. BreakView skip button
    let ctx_b = egui::Context::default();
    let mut state_b = DesktopState::default();
    state_b.view = AppView::BreakView;
    state_b.break_state = Some(twinstudy_desktop::models::BreakState {
        id: "b1".to_string(),
        total_seconds: 300,
        end_epoch_ms: 1_765_000_300_000,
        is_long_break: false,
        completed_round_in_cycle: 1,
        last_subject: "探针".to_string(),
        last_planned_minutes: 25,
    });
    for _ in 0..2 {
        let mut dummy = Vec::new();
        let _ = ctx_b.run(
            RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, screen_size)),
                ..Default::default()
            },
            |ctx| ui::render_app_contents(ctx, &mut state_b, 1_765_000_000_000, &mut dummy),
        );
    }
    let mut break_actions = Vec::new();
    for y in (280..=390).step_by(10) {
        let acts = click_at(&ctx_b, &mut state_b, screen_size, Pos2::new(166.0, y as f32));
        break_actions.extend(acts);
    }
    assert!(
        break_actions.contains(&AppAction::SkipBreak),
        "BreakView skip button not clickable: {break_actions:?}"
    );

    // 2. Settings drawer theme switch
    let ctx_s = egui::Context::default();
    let mut state_s = DesktopState::default();
    state_s.settings_open = true;
    for _ in 0..2 {
        let mut dummy = Vec::new();
        let _ = ctx_s.run(
            RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, screen_size)),
                ..Default::default()
            },
            |ctx| ui::render_app_contents(ctx, &mut state_s, 1_765_000_000_000, &mut dummy),
        );
    }
    let mut settings_actions = Vec::new();
    for x in (130..=290).step_by(40) {
        let acts = click_at(&ctx_s, &mut state_s, screen_size, Pos2::new(x as f32, 100.0));
        settings_actions.extend(acts);
    }
    assert!(
        state_s.settings.theme_id != ThemeId::TwinWarm
            || settings_actions
                .iter()
                .any(|a| matches!(a, AppAction::UpdateSettings(_))),
        "Settings theme swatch not clickable: {settings_actions:?}"
    );

    // 3. FocusExpanded Pause & Stop buttons
    let ctx_f = egui::Context::default();
    let mut state_f = DesktopState::default();
    state_f.view = AppView::FocusExpanded;
    state_f.active_focus = Some(PomodoroEngine::new_local_session(
        "local-f".to_string(),
        "展开计时探针".to_string(),
        FocusMode::Pomodoro,
        25,
        None,
        1_765_000_000_000,
    ));
    state_f.focus_anchor_ms = 1_765_000_000_000;
    state_f.focus_anchor_base_seconds = 10;
    for _ in 0..2 {
        let mut dummy = Vec::new();
        let _ = ctx_f.run(
            RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, screen_size)),
                ..Default::default()
            },
            |ctx| ui::render_app_contents(ctx, &mut state_f, 1_765_000_000_000, &mut dummy),
        );
    }
    let mut focus_actions = Vec::new();
    for y in (260..=340).step_by(12) {
        for x in [90.0_f32, 240.0_f32] {
            let acts = click_at(&ctx_f, &mut state_f, screen_size, Pos2::new(x, y as f32));
            focus_actions.extend(acts);
        }
    }
    assert!(
        focus_actions.contains(&AppAction::TogglePauseResume),
        "FocusExpanded pause button not clickable: {focus_actions:?}"
    );
    assert!(
        focus_actions.contains(&AppAction::RequestStopFocus),
        "FocusExpanded stop button not clickable: {focus_actions:?}"
    );
}

#[test]
fn probe_server_differential_boundaries_and_rate_limits() {
    let server = TestServerGuard::start();
    let client = ApiClient::new(&server.base_url);
    let today = shanghai_today();

    let username = format!("probe_{}", &Uuid::new_v4().simple().to_string()[..10]);
    let password = "ProbePass123!";
    let auth = client
        .register(&username, password, "边界探测", "🌱", "")
        .expect("register should succeed");

    // 1. Unpaired user creating "shared" scope plan must fail with 409 Chinese error
    let shared_err = client
        .create_plan(
            &auth.token,
            &CreatePlanRequest {
                title: "共享计划".to_string(),
                category: "其他".to_string(),
                scope: "shared".to_string(),
                target_minutes: 25,
                timer_mode: None,
                due_date: today.clone(),
                note: String::new(),
            },
            None,
        )
        .expect_err("unpaired user creating shared plan must get 409");
    assert_eq!(shared_err.status, Some(409));
    assert!(shared_err.detail.contains("配对"), "unexpected detail: {}", shared_err.detail);

    // 2. target_minutes edge values: 4 -> 422, 5 -> 201, 480 -> 201
    let min_err = client
        .create_plan(
            &auth.token,
            &CreatePlanRequest {
                title: "太短".to_string(),
                category: "其他".to_string(),
                scope: "personal".to_string(),
                target_minutes: 4,
                timer_mode: None,
                due_date: today.clone(),
                note: String::new(),
            },
            None,
        )
        .expect_err("target_minutes=4 must fail 422");
    assert_eq!(min_err.status, Some(422));

    let p5 = client
        .create_plan(
            &auth.token,
            &CreatePlanRequest {
                title: "边界5分".to_string(),
                category: "其他".to_string(),
                scope: "personal".to_string(),
                target_minutes: 5,
                timer_mode: None,
                due_date: today.clone(),
                note: String::new(),
            },
            None,
        )
        .expect("target_minutes=5 must succeed");
    assert_eq!(p5.target_minutes, 5);

    let p480 = client
        .create_plan(
            &auth.token,
            &CreatePlanRequest {
                title: "边界480分".to_string(),
                category: "其他".to_string(),
                scope: "personal".to_string(),
                target_minutes: 480,
                timer_mode: None,
                due_date: today.clone(),
                note: String::new(),
            },
            None,
        )
        .expect("target_minutes=480 must succeed");
    assert_eq!(p480.target_minutes, 480);
    // Desktop clamps 480 -> 240 when starting focus so /focus/start (le=240) succeeds
    assert_eq!(p480.focus_planned_minutes(), 240);

    // 3. Duplicate plan names allowed cleanly & preserved in merge_visible_plans
    let dup1 = client
        .create_plan(
            &auth.token,
            &CreatePlanRequest {
                title: "重复待办".to_string(),
                category: "刷题".to_string(),
                scope: "personal".to_string(),
                target_minutes: 25,
                timer_mode: None,
                due_date: today.clone(),
                note: String::new(),
            },
            None,
        )
        .expect("dup1");
    let dup2 = client
        .create_plan(
            &auth.token,
            &CreatePlanRequest {
                title: "重复待办".to_string(),
                category: "刷题".to_string(),
                scope: "personal".to_string(),
                target_minutes: 25,
                timer_mode: None,
                due_date: today.clone(),
                note: String::new(),
            },
            None,
        )
        .expect("dup2");
    assert_ne!(dup1.id, dup2.id);

    // 4. Idempotency-Key reused with modified payload must return 409
    let idem = Uuid::new_v4().to_string();
    let _ = client
        .create_plan(
            &auth.token,
            &CreatePlanRequest {
                title: "幂等原始".to_string(),
                category: "其他".to_string(),
                scope: "personal".to_string(),
                target_minutes: 25,
                timer_mode: None,
                due_date: today.clone(),
                note: String::new(),
            },
            Some(&idem),
        )
        .expect("first idem create");
    let idem_conflict = client
        .create_plan(
            &auth.token,
            &CreatePlanRequest {
                title: "幂等篡改".to_string(),
                category: "其他".to_string(),
                scope: "personal".to_string(),
                target_minutes: 25,
                timer_mode: None,
                due_date: today.clone(),
                note: String::new(),
            },
            Some(&idem),
        )
        .expect_err("reused idempotency key with different body must fail 409");
    assert_eq!(idem_conflict.status, Some(409));

    // 5. Empty UpdatePlanRequest is accepted
    let unchanged = client
        .update_plan(&auth.token, &p5.id, &UpdatePlanRequest::default())
        .expect("empty patch should succeed");
    assert_eq!(unchanged.title, "边界5分");

    // 6. Focus from 480-min plan uses clamped 240m; <60s finish records 0 minutes & 0 points
    let sess = client
        .focus_start(
            &auth.token,
            &p480.focus_subject(),
            p480.focus_mode(),
            p480.focus_planned_minutes(),
            Some(&p480.id),
        )
        .expect("focus_start with clamped 240m must succeed");
    assert_eq!(sess.planned_minutes, 240);
    let fin = client
        .focus_finish(&auth.token, &sess.id, "")
        .expect("finish <60s must succeed");
    assert_eq!(fin.session.status, FocusStatus::Completed);
    assert_eq!(fin.earned_points, 0);

    // 7. Login rate limiter: 10 attempts per minute, 11th returns 429 Chinese error
    let mut got_429 = false;
    for _ in 0..12 {
        match client.login(&username, "wrong_password") {
            Ok(_) => panic!("wrong password should not succeed"),
            Err(err) if err.status == Some(429) => {
                assert!(err.detail.contains("频繁"), "unexpected 429 detail: {}", err.detail);
                got_429 = true;
                break;
            }
            Err(err) => {
                assert_eq!(err.status, Some(401));
            }
        }
    }
    assert!(got_429, "expected 429 rate limit after 10 login attempts");
}

#[test]
fn probe_labels_are_non_selectable_and_add_todo_save_button_is_inside_window() {
    let ctx = egui::Context::default();
    let mut state = DesktopState::default();
    state.view = AppView::TodoList;
    state.todos = vec![TodoItem {
        id: "t_sel_1".to_string(),
        couple_id: None,
        creator_id: "local".to_string(),
        scope: "personal".to_string(),
        title: "测试禁止误选文字".to_string(),
        category: "专业课".to_string(),
        target_minutes: 25,
        due_date: "2026-12-06".to_string(),
        note: String::new(),
        my_completed: false,
        partner_completed: false,
        my_focused_minutes: 0,
        partner_focused_minutes: 0,
        created_at: 1.0,
        is_local_only: true,
        prefer_free_mode: false,
        timer_mode: "pomodoro".to_string(),
    }];
    let screen_size = Vec2::new(332.0, 412.0);
    let mut dummy = Vec::new();
    let _ = ctx.run(
        RawInput {
            screen_rect: Some(Rect::from_min_size(Pos2::ZERO, screen_size)),
            ..Default::default()
        },
        |ctx| ui::render_app_contents(ctx, &mut state, 1_765_000_000_000, &mut dummy),
    );
    assert!(
        !ctx.global_style().interaction.selectable_labels,
        "UI labels must be non-selectable so moving cursor never highlights static text"
    );

    // Switch to AddTodo with non-empty title and verify top-right ✓ button is clickable inside bounds
    state.view = AppView::AddTodo;
    state.editing_todo.title = "完成高数作业".to_string();
    for _ in 0..2 {
        let mut d = Vec::new();
        let _ = ctx.run(
            RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, screen_size)),
                ..Default::default()
            },
            |ctx| ui::render_app_contents(ctx, &mut state, 1_765_000_000_000, &mut d),
        );
    }

    // Top-right ✓ sits around x=304, y=51
    let mut save_actions = Vec::new();
    for x in (286..=318).step_by(6) {
        for y in (42..=64).step_by(6) {
            save_actions.extend(click_at(&ctx, &mut state, screen_size, Pos2::new(x as f32, y as f32)));
        }
    }
    assert!(
        save_actions.contains(&AppAction::SaveTodoEditor),
        "AddTodo top-right save (✓) button must stay inside window and remain clickable: {save_actions:?}"
    );
}

#[test]
fn probe_settings_font_style_switch_and_draggable_header() {
    let ctx = egui::Context::default();
    let mut state = DesktopState::default();
    state.settings_open = true;
    let screen_size = Vec2::new(332.0, 412.0);

    for _ in 0..2 {
        let mut dummy = Vec::new();
        let _ = ctx.run(
            RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, screen_size)),
                ..Default::default()
            },
            |ctx| ui::render_app_contents(ctx, &mut state, 1_765_000_000_000, &mut dummy),
        );
    }

    // Click across the 4-pill FontStyle segmented row (including 书韵宋 EditorialSerif)
    let mut font_actions = Vec::new();
    for y in (140..=216).step_by(8) {
        for x in [130.0_f32, 200.0_f32, 268.0_f32] {
            font_actions.extend(click_at(&ctx, &mut state, screen_size, Pos2::new(x, y as f32)));
        }
    }
    assert!(
        state.settings.font_style == twinstudy_desktop::models::FontStyle::EditorialSerif
            || font_actions
                .iter()
                .any(|a| matches!(a, AppAction::UpdateSettings(_))),
        "Settings font style switcher (incl. EditorialSerif) should respond to clicks: {font_actions:?}"
    );

    // Drag across settings header (y=18) and confirm ViewportCommand::StartDrag is emitted
    let start_pos = Pos2::new(110.0, 18.0);
    let end_pos = Pos2::new(140.0, 22.0);
    let mut saw_drag_cmd = false;
    for events in [
        vec![Event::PointerMoved(start_pos)],
        vec![
            Event::PointerMoved(start_pos),
            Event::PointerButton {
                pos: start_pos,
                button: PointerButton::Primary,
                pressed: true,
                modifiers: Modifiers::NONE,
            },
        ],
        vec![Event::PointerMoved(end_pos)],
    ] {
        let mut dummy = Vec::new();
        let out = ctx.run(
            RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, screen_size)),
                events,
                ..Default::default()
            },
            |ctx| ui::render_app_contents(ctx, &mut state, 1_765_000_000_000, &mut dummy),
        );
        for (_, vp) in out.viewport_output {
            if vp
                .commands
                .iter()
                .any(|c| matches!(c, egui::ViewportCommand::StartDrag))
            {
                saw_drag_cmd = true;
            }
        }
    }
    assert!(
        saw_drag_cmd,
        "Settings drawer top header must support window dragging when unlocked"
    );
}

#[test]
fn probe_focus_to_mini_micro_drag_never_triggers_start_drag() {
    let ctx = egui::Context::default();
    let mut state = DesktopState::default();
    state.active_focus = Some(twinstudy_desktop::models::FocusSessionDto {
        id: "focus-drag-guard".to_string(),
        user_id: "local".to_string(),
        couple_id: None,
        plan_id: None,
        subject: "sdn学习".to_string(),
        mode: FocusMode::Pomodoro,
        planned_minutes: 25,
        status: twinstudy_desktop::models::FocusStatus::Running,
        started_at: 1_765_000_000.0,
        last_resumed_at: 1_765_000_000.0,
        accumulated_seconds: 0,
        elapsed_seconds: 0,
        ended_at: None,
        earned_points: 0,
        co_study_minutes: 0,
        shared_points_earned: 0,
        note: String::new(),
    });
    state.focus_anchor_ms = 1_765_000_000_000;
    state.view = AppView::FocusExpanded;
    let screen_size = Vec2::new(332.0, 412.0);

    for _ in 0..2 {
        let mut dummy = Vec::new();
        let _ = ctx.run(
            RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, screen_size)),
                ..Default::default()
            },
            |ctx| ui::render_app_contents(ctx, &mut state, 1_765_000_000_000, &mut dummy),
        );
    }

    // Press on focus_to_mini button (x=215, y=16), jitter +3px while clicking, release inside button
    let p0 = Pos2::new(215.0, 16.0);
    let p1 = Pos2::new(218.0, 17.0);
    let mut actions = Vec::new();
    let mut saw_drag_cmd = false;

    for events in [
        vec![Event::PointerMoved(p0)],
        vec![
            Event::PointerMoved(p0),
            Event::PointerButton {
                pos: p0,
                button: PointerButton::Primary,
                pressed: true,
                modifiers: Modifiers::NONE,
            },
        ],
        vec![Event::PointerMoved(p1)],
        vec![
            Event::PointerMoved(p1),
            Event::PointerButton {
                pos: p1,
                button: PointerButton::Primary,
                pressed: false,
                modifiers: Modifiers::NONE,
            },
        ],
    ] {
        let out = ctx.run(
            RawInput {
                screen_rect: Some(Rect::from_min_size(Pos2::ZERO, screen_size)),
                events,
                ..Default::default()
            },
            |ctx| ui::render_app_contents(ctx, &mut state, 1_765_000_000_000, &mut actions),
        );
        for (_, vp) in out.viewport_output {
            if vp
                .commands
                .iter()
                .any(|c| matches!(c, egui::ViewportCommand::StartDrag))
            {
                saw_drag_cmd = true;
            }
        }
    }

    assert!(
        !saw_drag_cmd,
        "Clicking focus_to_mini with small pointer jitter must NOT emit ViewportCommand::StartDrag"
    );
    assert!(
        actions.contains(&AppAction::SwitchView(AppView::FocusMini)),
        "focus_to_mini click with small pointer jitter must still switch to FocusMini: {actions:?}"
    );
}
