use egui::Color32;
use serde::{Deserialize, Serialize};

pub const DEFAULT_SERVER_URL: &str = "https://tiantaishiju.top/twinstudy";
pub const PLAN_CATEGORIES: &[&str] = &["专业课", "英语", "刷题", "阅读", "论文", "其他"];
pub const PLAN_TARGET_PRESETS: &[i32] = &[15, 25, 45, 60];

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum ThemeId {
    #[default]
    TwinWarm,
    SkyBlue,
    SakuraPink,
    MintGreen,
    Lavender,
    Slate,
    EditorialPaper,
    InkNight,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct ThemePalette {
    pub id: ThemeId,
    pub name: &'static str,
    pub canvas_bg: Color32,
    pub header_gradient_top: Color32,
    pub card_bg: Color32,
    pub accent: Color32,
    pub button_bg: Color32,
    pub button_pressed_bg: Color32,
    pub button_text: Color32,
    pub coral: Color32,
    pub amber: Color32,
    pub text_primary: Color32,
    pub text_secondary: Color32,
    pub border: Color32,
    pub break_bg: Color32,
    pub break_accent: Color32,
    pub danger: Color32,
    pub success: Color32,
    pub pill_bg: Color32,
}

impl ThemePalette {
    /// Returns `true` for nocturnal / dark surface palettes (e.g. `InkNight`).
    pub fn is_dark(&self) -> bool {
        let luma = 0.2126 * f32::from(self.canvas_bg.r())
            + 0.7152 * f32::from(self.canvas_bg.g())
            + 0.0722 * f32::from(self.canvas_bg.b());
        luma < 110.0
    }

    /// Accent color tuned for legibility on `card_bg` / `canvas_bg`
    /// (luminous jade in dark mode, primary `button_bg` in light themes).
    pub fn accent_text(&self) -> Color32 {
        if self.is_dark() {
            self.success
        } else {
            self.button_bg
        }
    }

    /// High-contrast text color placed on top of `break_accent` filled buttons.
    pub fn break_button_text(&self) -> Color32 {
        if self.is_dark() {
            self.break_bg
        } else {
            self.button_text
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum FontStyle {
    #[default]
    YaHei,
    DengXian,
    Rounded,
    EditorialSerif,
}

impl FontStyle {
    pub const ALL: [FontStyle; 4] = [
        FontStyle::YaHei,
        FontStyle::DengXian,
        FontStyle::Rounded,
        FontStyle::EditorialSerif,
    ];

    pub fn label(self) -> &'static str {
        match self {
            FontStyle::YaHei => "雅黑",
            FontStyle::DengXian => "等线",
            FontStyle::Rounded => "圆体",
            FontStyle::EditorialSerif => "书韵宋",
        }
    }

    pub fn specimen_caption(self) -> &'static str {
        match self {
            FontStyle::YaHei => "清晰现代 · 微软雅黑",
            FontStyle::DengXian => "轻盈克制 · 现代等线",
            FontStyle::Rounded => "柔和亲切 · 温润幼圆",
            FontStyle::EditorialSerif => "书卷气质 · 华文中宋 + 细体时钟",
        }
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct LocalSettings {
    pub server_url: String,
    pub theme_id: ThemeId,
    pub font_style: FontStyle,
    pub always_on_top: bool,
    pub opacity: f32,
    pub locked: bool,
    pub scale: f32,
    pub animations_enabled: bool,
    pub sound_enabled: bool,
    pub notifications_enabled: bool,
    pub close_to_tray: bool,
    pub auto_mini_on_focus: bool,
    pub pomodoro_cycle_count: u8,
    pub pomodoro_cycle_date: Option<String>,
}

impl Default for LocalSettings {
    fn default() -> Self {
        Self {
            server_url: DEFAULT_SERVER_URL.to_string(),
            theme_id: ThemeId::TwinWarm,
            font_style: FontStyle::YaHei,
            always_on_top: false,
            opacity: 1.0,
            locked: false,
            scale: 1.0,
            animations_enabled: true,
            sound_enabled: true,
            notifications_enabled: true,
            close_to_tray: true,
            auto_mini_on_focus: false,
            pomodoro_cycle_count: 0,
            pomodoro_cycle_date: None,
        }
    }
}

impl LocalSettings {
    pub fn clamped(mut self) -> Self {
        self.opacity = self.opacity.clamp(0.40, 1.00);
        self.scale = self.scale.clamp(0.80, 1.40);
        self.pomodoro_cycle_count = self.pomodoro_cycle_count.min(3);
        let trimmed = self.server_url.trim().trim_end_matches('/').to_string();
        self.server_url = if trimmed.is_empty() {
            DEFAULT_SERVER_URL.to_string()
        } else {
            trimmed
        };
        self
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct AuthUser {
    pub id: String,
    pub username: String,
    pub display_name: String,
    #[serde(default = "default_avatar_emoji")]
    pub avatar_emoji: String,
    #[serde(default)]
    pub study_goal: String,
    #[serde(default = "default_daily_target")]
    pub daily_target_minutes: i32,
    #[serde(default)]
    pub couple_id: Option<String>,
    #[serde(default)]
    pub starlight_points: i32,
    #[serde(default)]
    pub total_starlight_earned: i32,
}

fn default_avatar_emoji() -> String {
    "🌱".to_string()
}

fn default_daily_target() -> i32 {
    60
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct AuthSession {
    pub token: String,
    pub user: AuthUser,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct CoupleSummary {
    pub id: String,
    #[serde(default)]
    pub starlight_points: i32,
    #[serde(default)]
    pub shared_starlight_points: i32,
    #[serde(default)]
    pub my_starlight_points: i32,
    #[serde(default)]
    pub partner_starlight_points: i32,
    #[serde(default = "default_tree_level")]
    pub tree_level: i32,
    #[serde(default)]
    pub tree_stage_name: String,
    #[serde(default)]
    pub paired_days: i32,
    #[serde(default)]
    pub today_combined_minutes: i32,
    #[serde(default)]
    pub today_co_study_minutes: i32,
}

fn default_tree_level() -> i32 {
    1
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct MeResponse {
    pub user: AuthUser,
    #[serde(default)]
    pub couple: Option<CoupleSummary>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct HealthStatus {
    pub ok: bool,
    #[serde(default)]
    pub service: Option<String>,
    #[serde(default)]
    pub version: String,
    #[serde(default)]
    pub db_ok: bool,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct TodoItem {
    pub id: String,
    #[serde(default)]
    pub couple_id: Option<String>,
    #[serde(default)]
    pub creator_id: String,
    #[serde(default = "default_scope")]
    pub scope: String,
    pub title: String,
    #[serde(default = "default_category")]
    pub category: String,
    #[serde(default = "default_target_minutes")]
    pub target_minutes: i32,
    #[serde(default)]
    pub due_date: String,
    #[serde(default)]
    pub note: String,
    #[serde(default)]
    pub my_completed: bool,
    #[serde(default)]
    pub partner_completed: bool,
    #[serde(default)]
    pub my_focused_minutes: i32,
    #[serde(default)]
    pub partner_focused_minutes: i32,
    #[serde(default)]
    pub created_at: f64,
    #[serde(default)]
    pub is_local_only: bool,
    #[serde(default)]
    pub prefer_free_mode: bool,
    #[serde(default = "default_timer_mode")]
    pub timer_mode: String,
}

fn default_scope() -> String {
    "personal".to_string()
}

fn default_category() -> String {
    "其他".to_string()
}

fn default_target_minutes() -> i32 {
    25
}

fn default_timer_mode() -> String {
    "pomodoro".to_string()
}

impl TodoItem {
    pub fn normalize_flags(mut self) -> Self {
        if self.timer_mode.eq_ignore_ascii_case("free") || self.note.contains("[free]") {
            self.prefer_free_mode = true;
            self.timer_mode = "free".to_string();
        } else {
            self.timer_mode = "pomodoro".to_string();
        }
        self
    }

    pub fn focus_subject(&self) -> String {
        let trimmed = self.title.trim();
        let taken: String = trimmed.chars().take(40).collect();
        if taken.is_empty() {
            "专注学习".to_string()
        } else {
            taken
        }
    }

    pub fn focus_mode(&self) -> FocusMode {
        if self.prefer_free_mode {
            FocusMode::Free
        } else {
            FocusMode::Pomodoro
        }
    }

    pub fn focus_planned_minutes(&self) -> i32 {
        if self.prefer_free_mode {
            0
        } else {
            self.target_minutes.clamp(5, 240)
        }
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct PlansResponseDto {
    pub date: String,
    #[serde(default)]
    pub my_tasks: Vec<TodoItem>,
    #[serde(default)]
    pub partner_tasks: Vec<TodoItem>,
    #[serde(default)]
    pub shared_tasks: Vec<TodoItem>,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct PlanWrapperDto {
    pub task: TodoItem,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct TogglePlanResponse {
    pub task: TodoItem,
    #[serde(default)]
    pub starlight_points: i32,
    #[serde(default)]
    pub my_starlight_points: i32,
    #[serde(default)]
    pub shared_starlight_points: i32,
    #[serde(default)]
    pub points_delta: i32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct CreatePlanRequest {
    pub title: String,
    pub category: String,
    pub scope: String,
    pub target_minutes: i32,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub timer_mode: Option<String>,
    pub due_date: String,
    pub note: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, Default)]
pub struct UpdatePlanRequest {
    #[serde(skip_serializing_if = "Option::is_none")]
    pub title: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub category: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub target_minutes: Option<i32>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub timer_mode: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub note: Option<String>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum FocusMode {
    #[default]
    Pomodoro,
    Free,
    Break,
}

impl FocusMode {
    pub fn is_pomodoro(self) -> bool {
        matches!(self, FocusMode::Pomodoro)
    }

    pub fn is_countdown(self) -> bool {
        matches!(self, FocusMode::Pomodoro | FocusMode::Break)
    }

    pub fn as_str(self) -> &'static str {
        match self {
            FocusMode::Pomodoro => "pomodoro",
            FocusMode::Free => "free",
            FocusMode::Break => "break",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum FocusStatus {
    #[default]
    Running,
    Paused,
    Completed,
    Abandoned,
}

impl FocusStatus {
    pub fn is_running(self) -> bool {
        matches!(self, FocusStatus::Running)
    }

    pub fn is_paused(self) -> bool {
        matches!(self, FocusStatus::Paused)
    }

    pub fn is_active(self) -> bool {
        self.is_running() || self.is_paused()
    }
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct FocusSessionDto {
    pub id: String,
    #[serde(default)]
    pub user_id: String,
    #[serde(default)]
    pub couple_id: Option<String>,
    #[serde(default)]
    pub plan_id: Option<String>,
    pub subject: String,
    pub mode: FocusMode,
    #[serde(default)]
    pub planned_minutes: i32,
    pub status: FocusStatus,
    #[serde(default)]
    pub started_at: f64,
    #[serde(default)]
    pub last_resumed_at: f64,
    #[serde(default)]
    pub accumulated_seconds: i32,
    #[serde(default)]
    pub elapsed_seconds: i32,
    #[serde(default)]
    pub ended_at: Option<f64>,
    #[serde(default)]
    pub earned_points: i32,
    #[serde(default)]
    pub co_study_minutes: i32,
    #[serde(default)]
    pub shared_points_earned: i32,
    #[serde(default)]
    pub note: String,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct FocusSessionWrapperDto {
    pub session: FocusSessionDto,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct FocusStateDto {
    #[serde(default)]
    pub active: Option<FocusSessionDto>,
    #[serde(default)]
    pub partner_active: Option<FocusSessionDto>,
    #[serde(default)]
    pub today_sessions: Vec<FocusSessionDto>,
    #[serde(default)]
    pub today_total_minutes: i32,
    #[serde(default)]
    pub partner_today_minutes: i32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct LinkedPlanSummaryDto {
    pub id: String,
    #[serde(default)]
    pub title: String,
    #[serde(default = "default_scope")]
    pub scope: String,
    #[serde(default = "default_timer_mode")]
    pub timer_mode: String,
    #[serde(default)]
    pub target_minutes: i32,
    #[serde(default)]
    pub my_completed: bool,
    #[serde(default)]
    pub my_focused_minutes: i32,
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct FinishFocusDto {
    pub session: FocusSessionDto,
    #[serde(default)]
    pub earned_points: i32,
    #[serde(default)]
    pub focus_bonus: i32,
    #[serde(default)]
    pub co_study_minutes: i32,
    #[serde(default)]
    pub co_study_points: i32,
    #[serde(default)]
    pub co_study_bonus: i32,
    #[serde(default)]
    pub shared_points_earned: i32,
    #[serde(default)]
    pub my_starlight_points: i32,
    #[serde(default)]
    pub shared_starlight_points: i32,
    #[serde(default)]
    pub starlight_points: i32,
    #[serde(default = "default_tree_level")]
    pub tree_level: i32,
    #[serde(default)]
    pub tree_stage_name: String,
    #[serde(default = "default_tree_level")]
    pub previous_tree_level: i32,
    #[serde(default)]
    pub leveled_up: bool,
    #[serde(default)]
    pub next_level_points: i32,
    #[serde(default)]
    pub total_starlight_earned: i32,
    #[serde(default)]
    pub linked_plan: Option<LinkedPlanSummaryDto>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum SettlementAction {
    Finish,
    Abandon,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct PendingFocusSettlement {
    pub session_id: String,
    pub action: SettlementAction,
    #[serde(default)]
    pub note: String,
    #[serde(default)]
    pub is_natural_pomodoro: bool,
    #[serde(default)]
    pub subject: String,
    #[serde(default)]
    pub planned_minutes: i32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
pub struct BreakState {
    pub id: String,
    pub total_seconds: i32,
    pub end_epoch_ms: i64,
    pub is_long_break: bool,
    pub completed_round_in_cycle: u8,
    pub last_subject: String,
    pub last_planned_minutes: i32,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct CycleAdvanceResult {
    pub next_stored_count: u8,
    pub completed_round_in_cycle: u8,
    pub is_long_break: bool,
    pub duration_seconds: i32,
}

#[derive(Debug, Clone, Copy, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct WindowGeometry {
    pub x: Option<f32>,
    pub y: Option<f32>,
    pub main_height: f32,
}

impl Default for WindowGeometry {
    fn default() -> Self {
        Self {
            x: None,
            y: None,
            main_height: 412.0,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub enum AppView {
    #[default]
    TodoList,
    AddTodo,
    FocusExpanded,
    FocusMini,
    BreakView,
}

#[derive(Debug, Clone, PartialEq, Eq, Default)]
pub enum DialogState {
    #[default]
    None,
    StopPomodoroConfirm,
    StopFreeConfirm,
    AbandonConfirm,
    DeleteTodoConfirm {
        id: String,
        title: String,
    },
    SkipBreakConfirm,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct TodoEditorState {
    pub editing_id: Option<String>,
    pub title: String,
    pub category: String,
    pub target_minutes: i32,
    pub is_free_mode: bool,
    pub was_free_mode: bool,
    pub note: String,
}

impl Default for TodoEditorState {
    fn default() -> Self {
        Self {
            editing_id: None,
            title: String::new(),
            category: "其他".to_string(),
            target_minutes: 25,
            is_free_mode: false,
            was_free_mode: false,
            note: String::new(),
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ToastKind {
    Info,
    Success,
    Warning,
    Error,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct ToastMessage {
    pub text: String,
    pub kind: ToastKind,
    pub expires_at_ms: i64,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub struct BusyFlags {
    pub syncing: bool,
    pub auth_in_flight: bool,
    pub saving_todo: bool,
    pub focus_in_flight: bool,
    pub health_checking: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Default)]
pub struct AuthFormState {
    pub is_register: bool,
    pub username: String,
    pub password: String,
    pub display_name: String,
    pub error: Option<String>,
}

#[derive(Debug, Clone)]
pub struct DesktopState {
    pub settings: LocalSettings,
    pub auth: Option<AuthSession>,
    pub couple: Option<CoupleSummary>,
    pub todos: Vec<TodoItem>,
    pub local_todos: Vec<TodoItem>,
    pub active_focus: Option<FocusSessionDto>,
    pub focus_anchor_ms: i64,
    pub focus_anchor_base_seconds: i32,
    pub focus_is_local: bool,
    pub today_total_minutes: i32,
    pub break_state: Option<BreakState>,
    pub pending_settlement: Option<PendingFocusSettlement>,
    pub view: AppView,
    pub dialog: DialogState,
    pub search_open: bool,
    pub search_query: String,
    pub settings_open: bool,
    pub auth_panel_open: bool,
    pub auth_form: AuthFormState,
    pub server_url_draft: String,
    pub health_status: Option<String>,
    pub editing_todo: TodoEditorState,
    pub toast: Option<ToastMessage>,
    pub busy_flags: BusyFlags,
    pub geometry: WindowGeometry,
    pub mini_collapsed: bool,
    pub last_mini_hover_ms: i64,
    pub current_shanghai_date: String,
}

impl Default for DesktopState {
    fn default() -> Self {
        Self {
            settings: LocalSettings::default(),
            auth: None,
            couple: None,
            todos: Vec::new(),
            local_todos: Vec::new(),
            active_focus: None,
            focus_anchor_ms: 0,
            focus_anchor_base_seconds: 0,
            focus_is_local: false,
            today_total_minutes: 0,
            break_state: None,
            pending_settlement: None,
            view: AppView::TodoList,
            dialog: DialogState::None,
            search_open: false,
            search_query: String::new(),
            settings_open: false,
            auth_panel_open: false,
            auth_form: AuthFormState::default(),
            server_url_draft: DEFAULT_SERVER_URL.to_string(),
            health_status: None,
            editing_todo: TodoEditorState::default(),
            toast: None,
            busy_flags: BusyFlags::default(),
            geometry: WindowGeometry::default(),
            mini_collapsed: false,
            last_mini_hover_ms: 0,
            current_shanghai_date: String::new(),
        }
    }
}

#[derive(Debug, Clone, PartialEq)]
pub enum AppAction {
    Login {
        username: String,
        password: String,
    },
    Register {
        username: String,
        password: String,
        display_name: String,
    },
    Logout,
    TestConnection {
        server_url: String,
    },
    SaveServerUrl {
        server_url: String,
    },
    RefreshSync,
    OpenAddTodo,
    OpenEditTodo {
        id: String,
    },
    CancelTodoEditor,
    SaveTodoEditor,
    ToggleTodo {
        id: String,
    },
    RequestDeleteTodo {
        id: String,
        title: String,
    },
    ConfirmDeleteTodo {
        id: String,
    },
    StartFocusFromTodo {
        todo_id: String,
    },
    StartQuickFocus {
        subject: String,
        mode: FocusMode,
        planned_minutes: i32,
    },
    TogglePauseResume,
    RequestStopFocus,
    ConfirmFinishFocusEarly,
    RequestAbandonFocus,
    ConfirmAbandonFocus,
    DismissDialog,
    RetryPendingSettlement,
    RequestSkipBreak,
    SkipBreak,
    SwitchView(AppView),
    UpdateSettings(LocalSettings),
    ToggleAlwaysOnTop,
    ToggleLocked,
    OpenSettings(bool),
    OpenAuthPanel(bool),
    ShowWindow,
    HideToTray,
    QuitApp,
}
