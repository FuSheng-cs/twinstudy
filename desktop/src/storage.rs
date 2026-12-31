use std::fs::{self, File};
use std::io::{self, Write};
use std::path::{Path, PathBuf};

use serde::de::DeserializeOwned;
use serde::Serialize;
use uuid::Uuid;

use crate::models::{
    AuthSession, BreakState, LocalSettings, PendingFocusSettlement, TodoItem, WindowGeometry,
};

pub const ENV_DESKTOP_DIR: &str = "TWINSTUDY_DESKTOP_DIR";
pub const APP_DIR_NAME: &str = "TwinStudyDesktop";

const FILE_SETTINGS: &str = "settings.json";
const FILE_AUTH: &str = "auth.json";
const FILE_BREAK_STATE: &str = "break_state.json";
const FILE_LOCAL_TODOS: &str = "local_todos.json";
const FILE_PENDING_SETTLEMENT: &str = "pending_settlement.json";
const FILE_GEOMETRY: &str = "geometry.json";

pub fn resolve_data_dir_with(
    override_dir: Option<&str>,
    appdata_dir: Option<&str>,
) -> io::Result<PathBuf> {
    if let Some(raw) = override_dir {
        let trimmed = raw.trim();
        if !trimmed.is_empty() {
            return Ok(PathBuf::from(trimmed));
        }
    }
    if let Some(appdata) = appdata_dir {
        let trimmed = appdata.trim();
        if !trimmed.is_empty() {
            return Ok(PathBuf::from(trimmed).join(APP_DIR_NAME));
        }
    }
    Err(io::Error::new(
        io::ErrorKind::NotFound,
        "neither TWINSTUDY_DESKTOP_DIR nor APPDATA is set",
    ))
}

pub fn resolve_data_dir() -> io::Result<PathBuf> {
    let override_val = std::env::var(ENV_DESKTOP_DIR).ok();
    let appdata_val = std::env::var("APPDATA").ok();
    resolve_data_dir_with(override_val.as_deref(), appdata_val.as_deref())
}

#[derive(Debug, Clone)]
pub struct StorageStore {
    root: PathBuf,
}

impl StorageStore {
    pub fn from_env() -> io::Result<Self> {
        let dir = resolve_data_dir()?;
        Ok(Self::with_dir(dir))
    }

    pub fn with_dir(root: impl Into<PathBuf>) -> Self {
        Self { root: root.into() }
    }

    pub fn root_dir(&self) -> &Path {
        &self.root
    }

    pub fn path_for(&self, filename: &str) -> PathBuf {
        self.root.join(filename)
    }

    pub fn load_settings(&self) -> LocalSettings {
        self.read_json_or_default::<LocalSettings>(FILE_SETTINGS)
            .clamped()
    }

    pub fn save_settings(&self, settings: &LocalSettings) -> io::Result<()> {
        let normalized = settings.clone().clamped();
        self.write_json_atomic(FILE_SETTINGS, &normalized)
    }

    pub fn load_auth(&self) -> Option<AuthSession> {
        self.read_json_opt(FILE_AUTH)
    }

    pub fn save_auth(&self, auth: &AuthSession) -> io::Result<()> {
        self.write_json_atomic(FILE_AUTH, auth)
    }

    pub fn clear_auth(&self) -> io::Result<()> {
        self.remove_if_exists(FILE_AUTH)
    }

    pub fn load_break_state(&self) -> Option<BreakState> {
        self.read_json_opt(FILE_BREAK_STATE)
    }

    pub fn save_break_state(&self, state: &BreakState) -> io::Result<()> {
        self.write_json_atomic(FILE_BREAK_STATE, state)
    }

    pub fn clear_break_state(&self) -> io::Result<()> {
        self.remove_if_exists(FILE_BREAK_STATE)
    }

    pub fn load_local_todos(&self) -> Vec<TodoItem> {
        let items: Vec<TodoItem> = self.read_json_or_default(FILE_LOCAL_TODOS);
        items
            .into_iter()
            .map(|mut item| {
                item.is_local_only = true;
                item.normalize_flags()
            })
            .collect()
    }

    pub fn save_local_todos(&self, todos: &[TodoItem]) -> io::Result<()> {
        self.write_json_atomic(FILE_LOCAL_TODOS, todos)
    }

    pub fn load_pending_settlement(&self) -> Option<PendingFocusSettlement> {
        self.read_json_opt(FILE_PENDING_SETTLEMENT)
    }

    pub fn save_pending_settlement(&self, pending: &PendingFocusSettlement) -> io::Result<()> {
        self.write_json_atomic(FILE_PENDING_SETTLEMENT, pending)
    }

    pub fn clear_pending_settlement(&self) -> io::Result<()> {
        self.remove_if_exists(FILE_PENDING_SETTLEMENT)
    }

    pub fn load_geometry(&self) -> WindowGeometry {
        self.read_json_or_default(FILE_GEOMETRY)
    }

    pub fn save_geometry(&self, geometry: &WindowGeometry) -> io::Result<()> {
        self.write_json_atomic(FILE_GEOMETRY, geometry)
    }

    fn read_json_opt<T: DeserializeOwned>(&self, filename: &str) -> Option<T> {
        let path = self.path_for(filename);
        let content = fs::read_to_string(path).ok()?;
        serde_json::from_str(&content).ok()
    }

    fn read_json_or_default<T: DeserializeOwned + Default>(&self, filename: &str) -> T {
        self.read_json_opt(filename).unwrap_or_default()
    }

    fn remove_if_exists(&self, filename: &str) -> io::Result<()> {
        let path = self.path_for(filename);
        match fs::remove_file(path) {
            Ok(()) => Ok(()),
            Err(e) if e.kind() == io::ErrorKind::NotFound => Ok(()),
            Err(e) => Err(e),
        }
    }

    fn write_json_atomic<T: Serialize + ?Sized>(&self, filename: &str, value: &T) -> io::Result<()> {
        let bytes = serde_json::to_vec_pretty(value)
            .map_err(|e| io::Error::new(io::ErrorKind::InvalidData, e))?;
        self.write_bytes_atomic(filename, &bytes)
    }

    pub fn write_bytes_atomic(&self, filename: &str, bytes: &[u8]) -> io::Result<()> {
        fs::create_dir_all(&self.root)?;
        let target = self.path_for(filename);
        let tmp_name = format!(".{filename}.{}.tmp", Uuid::new_v4().simple());
        let tmp_path = self.root.join(tmp_name);

        let write_result = (|| -> io::Result<()> {
            let mut file = File::create(&tmp_path)?;
            file.write_all(bytes)?;
            file.sync_all()?;
            Ok(())
        })();

        if let Err(err) = write_result {
            let _ = fs::remove_file(&tmp_path);
            return Err(err);
        }

        if let Err(err) = fs::rename(&tmp_path, &target) {
            let _ = fs::remove_file(&tmp_path);
            return Err(err);
        }

        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::models::{AuthUser, SettlementAction, ThemeId};

    struct TempDirGuard {
        path: PathBuf,
    }

    impl TempDirGuard {
        fn new(label: &str) -> Self {
            let path = std::env::temp_dir()
                .join(format!("twinstudy_storage_test_{}_{}", label, Uuid::new_v4().simple()));
            Self { path }
        }
    }

    impl Drop for TempDirGuard {
        fn drop(&mut self) {
            let _ = fs::remove_dir_all(&self.path);
        }
    }

    #[test]
    fn resolve_data_dir_prefers_override_over_appdata() {
        let dir = resolve_data_dir_with(Some("C:\\Custom\\Profile"), Some("C:\\Users\\A\\AppData\\Roaming"))
            .unwrap();
        assert_eq!(dir, PathBuf::from("C:\\Custom\\Profile"));

        let fallback = resolve_data_dir_with(Some("   "), Some("C:\\Users\\A\\AppData\\Roaming"))
            .unwrap();
        assert_eq!(
            fallback,
            PathBuf::from("C:\\Users\\A\\AppData\\Roaming").join(APP_DIR_NAME)
        );

        assert!(resolve_data_dir_with(None, None).is_err());
    }

    #[test]
    fn settings_auth_break_todos_pending_and_geometry_roundtrip() {
        let guard = TempDirGuard::new("roundtrip");
        let store = StorageStore::with_dir(&guard.path);

        // Settings clamp & roundtrip
        let settings = LocalSettings {
            server_url: " http://127.0.0.1:47870/ ".to_string(),
            theme_id: ThemeId::SkyBlue,
            font_style: crate::models::FontStyle::DengXian,
            always_on_top: true,
            opacity: 0.1, // should clamp to 0.40
            locked: true,
            scale: 2.0, // should clamp to 1.40
            animations_enabled: false,
            sound_enabled: true,
            notifications_enabled: false,
            close_to_tray: false,
            auto_mini_on_focus: true,
            pomodoro_cycle_count: 3,
            pomodoro_cycle_date: Some("2026-12-06".to_string()),
        };
        store.save_settings(&settings).unwrap();
        let loaded_settings = store.load_settings();
        assert_eq!(loaded_settings.server_url, "http://127.0.0.1:47870");
        assert_eq!(loaded_settings.theme_id, ThemeId::SkyBlue);
        assert!((loaded_settings.opacity - 0.40).abs() < 0.001);
        assert!((loaded_settings.scale - 1.40).abs() < 0.001);
        assert_eq!(loaded_settings.pomodoro_cycle_count, 3);

        // Auth roundtrip + clear
        assert!(store.load_auth().is_none());
        let auth = AuthSession {
            token: "tok_abc".to_string(),
            user: AuthUser {
                id: "u1".to_string(),
                username: "alice".to_string(),
                display_name: "Alice".to_string(),
                avatar_emoji: "🌱".to_string(),
                study_goal: "考研".to_string(),
                daily_target_minutes: 120,
                couple_id: None,
                starlight_points: 0,
                total_starlight_earned: 0,
            },
        };
        store.save_auth(&auth).unwrap();
        assert_eq!(store.load_auth(), Some(auth));
        store.clear_auth().unwrap();
        assert!(store.load_auth().is_none());

        // BreakState roundtrip + clear
        let br = BreakState {
            id: "b1".to_string(),
            total_seconds: 900,
            end_epoch_ms: 1_700_000_900_000,
            is_long_break: true,
            completed_round_in_cycle: 4,
            last_subject: "线代".to_string(),
            last_planned_minutes: 25,
        };
        store.save_break_state(&br).unwrap();
        assert_eq!(store.load_break_state(), Some(br));
        store.clear_break_state().unwrap();
        assert!(store.load_break_state().is_none());

        // Local todos roundtrip (legacy [free] note + first-class timer_mode)
        let todo = TodoItem {
            id: "local-123".to_string(),
            couple_id: None,
            creator_id: "local".to_string(),
            scope: "personal".to_string(),
            title: "英语阅读".to_string(),
            category: "英语".to_string(),
            target_minutes: 25,
            due_date: "2026-12-06".to_string(),
            note: "[free]".to_string(),
            my_completed: false,
            partner_completed: false,
            my_focused_minutes: 0,
            partner_focused_minutes: 0,
            created_at: 100.0,
            is_local_only: true,
            prefer_free_mode: false,
            timer_mode: "pomodoro".to_string(),
        };
        let todo_first_class = TodoItem {
            id: "local-456".to_string(),
            couple_id: None,
            creator_id: "local".to_string(),
            scope: "personal".to_string(),
            title: "自由复盘".to_string(),
            category: "其他".to_string(),
            target_minutes: 0,
            due_date: "2026-12-06".to_string(),
            note: String::new(),
            my_completed: false,
            partner_completed: false,
            my_focused_minutes: 0,
            partner_focused_minutes: 0,
            created_at: 101.0,
            is_local_only: true,
            prefer_free_mode: true,
            timer_mode: "free".to_string(),
        };
        store.save_local_todos(&[todo, todo_first_class]).unwrap();
        let todos = store.load_local_todos();
        assert_eq!(todos.len(), 2);
        assert!(todos[0].is_local_only);
        assert!(todos[0].prefer_free_mode);
        assert_eq!(todos[0].timer_mode, "free");
        assert!(todos[1].prefer_free_mode);
        assert_eq!(todos[1].timer_mode, "free");

        // Pending settlement roundtrip + clear
        let pending = PendingFocusSettlement {
            session_id: "f1".to_string(),
            action: SettlementAction::Finish,
            note: String::new(),
            is_natural_pomodoro: true,
            subject: "高数".to_string(),
            planned_minutes: 25,
        };
        store.save_pending_settlement(&pending).unwrap();
        assert_eq!(store.load_pending_settlement(), Some(pending));
        store.clear_pending_settlement().unwrap();
        assert!(store.load_pending_settlement().is_none());

        // Geometry roundtrip
        let geom = WindowGeometry {
            x: Some(120.0),
            y: Some(80.0),
            main_height: 450.0,
        };
        store.save_geometry(&geom).unwrap();
        assert_eq!(store.load_geometry(), geom);

        // Verify no stray .tmp files left behind
        let tmp_count = fs::read_dir(&guard.path)
            .unwrap()
            .filter_map(Result::ok)
            .filter(|e| e.file_name().to_string_lossy().ends_with(".tmp"))
            .count();
        assert_eq!(tmp_count, 0);
    }

    #[test]
    fn corrupt_json_falls_back_gracefully() {
        let guard = TempDirGuard::new("corrupt");
        let store = StorageStore::with_dir(&guard.path);
        store.write_bytes_atomic(FILE_SETTINGS, b"{not valid json").unwrap();
        let s = store.load_settings();
        assert_eq!(s, LocalSettings::default());
    }
}
