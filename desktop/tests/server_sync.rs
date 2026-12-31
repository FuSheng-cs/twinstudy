use std::fs;
use std::net::TcpListener;
use std::path::{Path, PathBuf};
use std::process::{Child, Command, Stdio};
use std::thread;
use std::time::{Duration, Instant};

use twinstudy_desktop::api::ApiClient;
use twinstudy_desktop::models::{
    CreatePlanRequest, FocusMode, FocusStatus, UpdatePlanRequest,
};
use twinstudy_desktop::timer::shanghai_today;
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

        let db_path = std::env::temp_dir()
            .join(format!("twinstudy_desktop_sync_{}.db", Uuid::new_v4().simple()));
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

#[test]
fn end_to_end_server_sync_lifecycle() {
    let server = TestServerGuard::start();
    let client = ApiClient::new(&server.base_url);

    // 1. Health check
    let health = client.healthz().expect("healthz should succeed");
    assert!(health.ok);
    assert!(health.db_ok);

    // 2. Register & /me
    let username = format!("desk_{}", &Uuid::new_v4().simple().to_string()[..10]);
    let password = "Pass123456!";
    let auth = client
        .register(&username, password, "桌面测试员", "🌱", "完成今日待办")
        .expect("register should succeed");
    assert!(!auth.token.is_empty());
    assert_eq!(auth.user.username, username);
    assert_eq!(auth.user.display_name, "桌面测试员");

    let dup_err = client
        .register(&username, password, "重复", "🌱", "")
        .expect_err("duplicate username must fail with 409");
    assert!(dup_err.is_conflict());
    assert!(dup_err.detail.contains("用户名"));

    let me = client.me(&auth.token).expect("/me should succeed");
    assert_eq!(me.user.id, auth.user.id);
    assert!(me.couple.is_none());

    // 3. Create todo with Idempotency-Key + list + idempotency replay
    let idem_key = Uuid::new_v4().to_string();
    let today = shanghai_today();
    let create_req = CreatePlanRequest {
        title: "高数刷题".to_string(),
        category: "专业课".to_string(),
        scope: "personal".to_string(),
        target_minutes: 25,
        timer_mode: None,
        due_date: today.clone(),
        note: String::new(),
    };
    let created = client
        .create_plan(&auth.token, &create_req, Some(&idem_key))
        .expect("create_plan should succeed");
    assert_eq!(created.title, "高数刷题");
    assert_eq!(created.target_minutes, 25);
    assert!(!created.my_completed);

    let replayed = client
        .create_plan(&auth.token, &create_req, Some(&idem_key))
        .expect("identical idempotency replay should succeed");
    assert_eq!(replayed.id, created.id);

    let plans = client
        .list_plans(&auth.token, Some(&today))
        .expect("list_plans should succeed");
    let visible = ApiClient::merge_visible_plans(plans);
    assert_eq!(visible.len(), 1);
    assert_eq!(visible[0].id, created.id);

    // 4. Toggle todo & update todo (independent personal starlight works even unpaired)
    let toggled = client
        .toggle_plan(&auth.token, &created.id, Some(true))
        .expect("toggle_plan to true should succeed");
    assert!(toggled.task.my_completed);
    assert_eq!(toggled.points_delta, 5);
    assert_eq!(toggled.my_starlight_points, 5);
    assert_eq!(toggled.shared_starlight_points, 0);

    let untoggled = client
        .toggle_plan(&auth.token, &created.id, Some(false))
        .expect("toggle_plan to false should succeed");
    assert!(!untoggled.task.my_completed);
    assert_eq!(untoggled.points_delta, -5);
    assert_eq!(untoggled.my_starlight_points, 0);

    let updated = client
        .update_plan(
            &auth.token,
            &created.id,
            &UpdatePlanRequest {
                title: Some("线代强化练习".to_string()),
                target_minutes: Some(45),
                ..Default::default()
            },
        )
        .expect("update_plan should succeed");
    assert_eq!(updated.title, "线代强化练习");
    assert_eq!(updated.target_minutes, 45);

    // 5. Start focus from todo -> heartbeat tick/pause/resume -> finish
    let started = client
        .focus_start(
            &auth.token,
            &updated.focus_subject(),
            updated.focus_mode(),
            updated.focus_planned_minutes(),
            Some(&updated.id),
        )
        .expect("focus_start should succeed");
    assert_eq!(started.status, FocusStatus::Running);
    assert_eq!(started.mode, FocusMode::Pomodoro);
    assert_eq!(started.planned_minutes, 45);
    assert_eq!(started.plan_id.as_deref(), Some(updated.id.as_str()));

    // Concurrent focus start must return 409
    let conflict = client
        .focus_start(&auth.token, "另一个任务", FocusMode::Pomodoro, 25, None)
        .expect_err("second concurrent focus must return 409");
    assert!(conflict.is_conflict());

    let state_running = client
        .focus_state(&auth.token)
        .expect("focus_state while running should succeed");
    assert_eq!(
        state_running.active.as_ref().map(|s| s.id.as_str()),
        Some(started.id.as_str())
    );

    let ticked = client
        .focus_heartbeat(&auth.token, &started.id, "tick")
        .expect("heartbeat tick should succeed");
    assert_eq!(ticked.status, FocusStatus::Running);

    let paused = client
        .focus_heartbeat(&auth.token, &started.id, "pause")
        .expect("heartbeat pause should succeed");
    assert_eq!(paused.status, FocusStatus::Paused);

    let resumed = client
        .focus_heartbeat(&auth.token, &started.id, "resume")
        .expect("heartbeat resume should succeed");
    assert_eq!(resumed.status, FocusStatus::Running);

    // Finish (<60s early finish still completes cleanly with 0 credited minutes)
    let finished = client
        .focus_finish(&auth.token, &started.id, "提前结束测试")
        .expect("focus_finish should succeed");
    assert_eq!(finished.session.status, FocusStatus::Completed);
    assert_eq!(finished.session.note, "提前结束测试");
    let linked = finished
        .linked_plan
        .as_ref()
        .expect("linked_plan should be populated for linked session");
    assert_eq!(linked.id, updated.id);
    assert_eq!(linked.title, "线代强化练习");
    assert_eq!(linked.scope, "personal");
    assert_eq!(linked.timer_mode, "pomodoro");
    assert_eq!(linked.target_minutes, 45);
    assert!(!linked.my_completed);
    assert_eq!(linked.my_focused_minutes, 0);

    let state_after_finish = client
        .focus_state(&auth.token)
        .expect("focus_state after finish should succeed");
    assert!(state_after_finish.active.is_none());
    assert_eq!(state_after_finish.today_total_minutes, 0);
    assert!(state_after_finish
        .today_sessions
        .iter()
        .any(|s| s.id == started.id && s.status == FocusStatus::Completed));

    // 6. Abandon path (simulating <5s stop)
    let free_session = client
        .focus_start(&auth.token, "自由阅读", FocusMode::Free, 0, None)
        .expect("free focus_start should succeed");
    assert_eq!(free_session.mode, FocusMode::Free);
    assert_eq!(free_session.planned_minutes, 0);

    let abandoned = client
        .focus_abandon(&auth.token, &free_session.id)
        .expect("focus_abandon should succeed");
    assert_eq!(abandoned.status, FocusStatus::Abandoned);

    let state_after_abandon = client
        .focus_state(&auth.token)
        .expect("focus_state after abandon should succeed");
    assert!(state_after_abandon.active.is_none());
    assert!(state_after_abandon
        .today_sessions
        .iter()
        .any(|s| s.id == free_session.id && s.status == FocusStatus::Abandoned));

    // 7. Delete todo
    client
        .delete_plan(&auth.token, &created.id)
        .expect("delete_plan should succeed");
    let plans_after_delete = client
        .list_plans(&auth.token, Some(&today))
        .expect("list_plans after delete should succeed");
    assert!(ApiClient::merge_visible_plans(plans_after_delete).is_empty());

    // 8. Logout invalidates token, login issues working token
    client
        .logout(&auth.token)
        .expect("logout should succeed");
    let unauth_err = client
        .me(&auth.token)
        .expect_err("logged-out token must fail with 401");
    assert!(unauth_err.is_unauthorized());

    let relogin = client
        .login(&username, password)
        .expect("login should succeed");
    let me2 = client
        .me(&relogin.token)
        .expect("/me with new token should succeed");
    assert_eq!(me2.user.id, auth.user.id);
}
