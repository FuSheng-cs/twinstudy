#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use std::collections::HashSet;
use std::num::NonZeroU32;
use std::path::Path;
use std::sync::atomic::{AtomicBool, AtomicIsize, Ordering};
use std::sync::{mpsc, Arc, Mutex};
use std::thread;
use std::time::{Duration, Instant};

use chrono::Utc;
use egui::{
    Color32, FontData, FontDefinitions, FontFamily, FontTweak, Vec2, ViewportBuilder,
    ViewportCommand, ViewportId, ViewportInfo,
};
use egui_software_backend::{BufferMutRef, ColorFieldOrder, EguiSoftwareRender};
use raw_window_handle::{HasWindowHandle, RawWindowHandle};
use twinstudy_desktop::api::{ApiClient, ApiError};
use twinstudy_desktop::models::{
    AppAction, AppView, AuthSession, BreakState, CreatePlanRequest, DesktopState, DialogState,
    FocusMode, FocusSessionDto, FocusStateDto, FontStyle, LinkedPlanSummaryDto, LocalSettings,
    PendingFocusSettlement, SettlementAction, ThemeId, ToastKind, ToastMessage, TodoItem,
    UpdatePlanRequest,
};
use twinstudy_desktop::single_instance::{self, AcquireOutcome, SingleInstanceGuard};
use twinstudy_desktop::sound::{self, ChimeKind};
use twinstudy_desktop::storage::StorageStore;
use twinstudy_desktop::timer::{shanghai_today, PomodoroBreakCycle, PomodoroEngine};
use twinstudy_desktop::tray::{self, TrayCommand, TrayController};
use twinstudy_desktop::ui;
use twinstudy_desktop::ui::focus_view;
use twinstudy_desktop::ui::todo_view::clamp_todo_title;
use uuid::Uuid;
use winit::application::ApplicationHandler;
use winit::event::WindowEvent;
use winit::event_loop::{ActiveEventLoop, ControlFlow, EventLoop, EventLoopProxy, OwnedDisplayHandle};
use winit::window::{UserAttentionType, Window, WindowId, WindowLevel};

const APP_WINDOW_TITLE: &str = "同桌 Deskmate";
const ONE_PIXEL: NonZeroU32 = NonZeroU32::new(1).unwrap();

#[derive(Debug, Clone, Copy)]
enum UserWakeEvent {
    Wake,
    ShowWindow,
    RequestRepaint { when: Instant },
    Quit,
}

struct SharedRuntime {
    state: DesktopState,
    store: StorageStore,
    last_heartbeat_ms: i64,
    hidden_to_tray: bool,
    quit_requested: bool,
    session_gen: u64,
    completed_session_ids: HashSet<String>,
    pending_attention: bool,
}

#[derive(Debug)]
enum NetRequest {
    StartupSync {
        gen: u64,
        server_url: String,
        token: String,
        pending: Option<PendingFocusSettlement>,
    },
    Login {
        gen: u64,
        server_url: String,
        username: String,
        password: String,
        local_todos: Vec<TodoItem>,
    },
    Register {
        gen: u64,
        server_url: String,
        username: String,
        password: String,
        display_name: String,
        local_todos: Vec<TodoItem>,
    },
    Logout {
        gen: u64,
        server_url: String,
        token: String,
    },
    TestHealth {
        server_url: String,
    },
    RefreshSync {
        gen: u64,
        server_url: String,
        token: String,
        pending: Option<PendingFocusSettlement>,
    },
    CreateTodo {
        gen: u64,
        server_url: String,
        token: String,
        req: CreatePlanRequest,
        idempotency_key: String,
    },
    UpdateTodo {
        gen: u64,
        server_url: String,
        token: String,
        plan_id: String,
        patch: UpdatePlanRequest,
    },
    ToggleTodo {
        gen: u64,
        server_url: String,
        token: String,
        plan_id: String,
        completed: bool,
        previous_completed: bool,
    },
    DeleteTodo {
        gen: u64,
        server_url: String,
        token: String,
        plan_id: String,
    },
    StartFocus {
        gen: u64,
        server_url: String,
        token: String,
        subject: String,
        mode: FocusMode,
        planned_minutes: i32,
        plan_id: Option<String>,
        pending: Option<PendingFocusSettlement>,
    },
    Heartbeat {
        gen: u64,
        server_url: String,
        token: String,
        session_id: String,
        action: String,
    },
    FinishFocus {
        gen: u64,
        server_url: String,
        token: String,
        session_id: String,
        note: String,
        is_natural_pomodoro: bool,
        subject: String,
        planned_minutes: i32,
    },
    AbandonFocus {
        gen: u64,
        server_url: String,
        token: String,
        session_id: String,
        subject: String,
        planned_minutes: i32,
    },
    FlushPendingSettlement {
        gen: u64,
        server_url: String,
        token: String,
        pending: PendingFocusSettlement,
    },
}

#[derive(Debug)]
enum NetResult {
    StartupSynced {
        gen: u64,
        me: twinstudy_desktop::models::MeResponse,
        plans: Vec<TodoItem>,
        focus_state: FocusStateDto,
        cleared_pending: bool,
        pending_flush_ok: bool,
    },
    AuthSucceeded {
        gen: u64,
        session: AuthSession,
        couple: Option<twinstudy_desktop::models::CoupleSummary>,
        plans: Vec<TodoItem>,
        focus_state: FocusStateDto,
        uploaded_local_ids: Vec<String>,
        is_register: bool,
    },
    AuthFailed {
        gen: u64,
        message: String,
    },
    HealthChecked {
        server_url: String,
        result: Result<twinstudy_desktop::models::HealthStatus, ApiError>,
    },
    Refreshed {
        gen: u64,
        plans: Vec<TodoItem>,
        focus_state: FocusStateDto,
        cleared_pending: bool,
        pending_flush_ok: bool,
    },
    TodoSaved {
        gen: u64,
        task: TodoItem,
        is_edit: bool,
    },
    TodoToggled {
        gen: u64,
        task: TodoItem,
        points_delta: i32,
        my_starlight_points: i32,
    },
    TodoToggleFailed {
        gen: u64,
        plan_id: String,
        previous_completed: bool,
        error: ApiError,
    },
    TodoDeleted {
        gen: u64,
        plan_id: String,
    },
    FocusStarted {
        gen: u64,
        session: FocusSessionDto,
        took_over_conflict: bool,
        cleared_pending: bool,
    },
    HeartbeatSynced {
        gen: u64,
        session: FocusSessionDto,
    },
    FocusFinished {
        gen: u64,
        session_id: String,
        earned_points: i32,
        shared_points_earned: i32,
        co_study_minutes: i32,
        my_starlight_points: i32,
        shared_starlight_points: i32,
        is_natural_pomodoro: bool,
        linked_plan: Option<LinkedPlanSummaryDto>,
    },
    FocusAbandoned {
        gen: u64,
        session_id: String,
    },
    PendingSettled {
        gen: u64,
        session_id: String,
    },
    PendingSettlementFailed {
        gen: u64,
        pending: PendingFocusSettlement,
        error: ApiError,
    },
    Unauthorized {
        gen: u64,
        detail: String,
    },
    ActionError {
        gen: u64,
        context: String,
        error: ApiError,
    },
}

impl NetResult {
    fn session_gen(&self) -> Option<u64> {
        match self {
            NetResult::HealthChecked { .. } => None,
            NetResult::StartupSynced { gen, .. }
            | NetResult::AuthSucceeded { gen, .. }
            | NetResult::AuthFailed { gen, .. }
            | NetResult::Refreshed { gen, .. }
            | NetResult::TodoSaved { gen, .. }
            | NetResult::TodoToggled { gen, .. }
            | NetResult::TodoToggleFailed { gen, .. }
            | NetResult::TodoDeleted { gen, .. }
            | NetResult::FocusStarted { gen, .. }
            | NetResult::HeartbeatSynced { gen, .. }
            | NetResult::FocusFinished { gen, .. }
            | NetResult::FocusAbandoned { gen, .. }
            | NetResult::PendingSettled { gen, .. }
            | NetResult::PendingSettlementFailed { gen, .. }
            | NetResult::Unauthorized { gen, .. }
            | NetResult::ActionError { gen, .. } => Some(*gen),
        }
    }
}

#[cfg(windows)]
mod win32 {
    use std::ffi::c_void;
    use std::mem::size_of;

    use egui::Color32;
    use windows_sys::Win32::Foundation::{HWND, RECT};
    use windows_sys::Win32::Graphics::Dwm::{
        DwmSetWindowAttribute, DWMWA_BORDER_COLOR, DWMWA_USE_IMMERSIVE_DARK_MODE,
        DWMWA_WINDOW_CORNER_PREFERENCE, DWMWCP_ROUND,
    };
    use windows_sys::Win32::Graphics::Gdi::{
        GetMonitorInfoW, MonitorFromWindow, MONITORINFO, MONITOR_DEFAULTTONEAREST,
    };
    use windows_sys::Win32::System::LibraryLoader::GetModuleHandleW;
    use windows_sys::Win32::UI::WindowsAndMessaging::{
        BringWindowToTop, GetClientRect, GetSystemMetrics, GetWindowLongPtrW, GetWindowRect,
        IsIconic, IsZoomed, LoadImageW, SendMessageW, SetForegroundWindow,
        SetLayeredWindowAttributes, SetWindowLongPtrW, SetWindowPos, ShowWindow, GWL_EXSTYLE,
        HWND_NOTOPMOST, HWND_TOPMOST, ICON_BIG, ICON_SMALL, IMAGE_ICON, LR_DEFAULTCOLOR, LR_SHARED,
        LWA_ALPHA, SM_CXICON, SM_CXSMICON, SM_CYICON, SM_CYSMICON, SWP_NOACTIVATE, SWP_NOMOVE,
        SWP_NOOWNERZORDER, SWP_NOSIZE, SWP_NOZORDER, SW_HIDE, SW_RESTORE, SW_SHOW, WM_SETICON,
        WS_EX_LAYERED,
    };

    pub fn has_layered_style(hwnd_raw: isize) -> bool {
        if hwnd_raw == 0 {
            return false;
        }
        let hwnd = hwnd_raw as HWND;
        unsafe { (GetWindowLongPtrW(hwnd, GWL_EXSTYLE) & (WS_EX_LAYERED as isize)) != 0 }
    }

    pub fn apply_layered_opacity(hwnd_raw: isize, opacity: f32) {
        if hwnd_raw == 0 {
            return;
        }
        let hwnd = hwnd_raw as HWND;
        let alpha = (opacity.clamp(0.40, 1.0) * 255.0).round() as u8;
        unsafe {
            let style = GetWindowLongPtrW(hwnd, GWL_EXSTYLE);
            if (style & (WS_EX_LAYERED as isize)) == 0 {
                SetWindowLongPtrW(hwnd, GWL_EXSTYLE, style | (WS_EX_LAYERED as isize));
            }
            let _ = SetLayeredWindowAttributes(hwnd, 0, alpha, LWA_ALPHA);
        }
    }

    pub fn apply_always_on_top(hwnd_raw: isize, always_on_top: bool) {
        if hwnd_raw == 0 {
            return;
        }
        let hwnd = hwnd_raw as HWND;
        let insert_after = if always_on_top {
            HWND_TOPMOST
        } else {
            HWND_NOTOPMOST
        };
        unsafe {
            let _ = SetWindowPos(
                hwnd,
                insert_after,
                0,
                0,
                0,
                0,
                SWP_NOMOVE | SWP_NOSIZE | SWP_NOACTIVATE,
            );
        }
    }

    /// Applies authentic Windows 11 DWM hardware-antialiased rounded corners,
    /// subtle native elevation shadow, dark/light immersive mode, and a theme-matched 1px hairline border.
    /// Deliberately avoids `SetWindowRgn` which disables DWM shadows and produces
    /// jagged 1-bit clipped edges.
    pub fn apply_win11_chrome(hwnd_raw: isize, border_color: Color32, is_dark: bool) {
        if hwnd_raw == 0 {
            return;
        }
        let hwnd = hwnd_raw as HWND;
        let pref: i32 = DWMWCP_ROUND;
        let dark_val: i32 = if is_dark { 1 } else { 0 };
        let colorref: u32 = u32::from(border_color.r())
            | (u32::from(border_color.g()) << 8)
            | (u32::from(border_color.b()) << 16);
        unsafe {
            let _ = DwmSetWindowAttribute(
                hwnd,
                DWMWA_USE_IMMERSIVE_DARK_MODE as u32,
                (&dark_val as *const i32).cast::<c_void>(),
                size_of::<i32>() as u32,
            );
            let _ = DwmSetWindowAttribute(
                hwnd,
                DWMWA_WINDOW_CORNER_PREFERENCE as u32,
                (&pref as *const i32).cast::<c_void>(),
                size_of::<i32>() as u32,
            );
            let _ = DwmSetWindowAttribute(
                hwnd,
                DWMWA_BORDER_COLOR as u32,
                (&colorref as *const u32).cast::<c_void>(),
                size_of::<u32>() as u32,
            );
        }
    }

    pub fn is_iconic(hwnd_raw: isize) -> bool {
        if hwnd_raw == 0 {
            return false;
        }
        unsafe { IsIconic(hwnd_raw as HWND) != 0 }
    }

    pub fn is_zoomed(hwnd_raw: isize) -> bool {
        if hwnd_raw == 0 {
            return false;
        }
        unsafe { IsZoomed(hwnd_raw as HWND) != 0 }
    }

    pub fn restore_normal(hwnd_raw: isize) {
        if hwnd_raw == 0 {
            return;
        }
        unsafe {
            let _ = ShowWindow(hwnd_raw as HWND, SW_RESTORE);
        }
    }

    pub fn get_window_rect(hwnd_raw: isize) -> Option<RECT> {
        if hwnd_raw == 0 {
            return None;
        }
        let hwnd = hwnd_raw as HWND;
        let mut rect = RECT {
            left: 0,
            top: 0,
            right: 0,
            bottom: 0,
        };
        unsafe {
            if GetWindowRect(hwnd, &mut rect) != 0 {
                Some(rect)
            } else {
                None
            }
        }
    }

    pub fn get_client_size(hwnd_raw: isize) -> Option<(i32, i32)> {
        if hwnd_raw == 0 {
            return None;
        }
        let hwnd = hwnd_raw as HWND;
        let mut rect = RECT {
            left: 0,
            top: 0,
            right: 0,
            bottom: 0,
        };
        unsafe {
            if GetClientRect(hwnd, &mut rect) != 0 {
                Some((
                    (rect.right - rect.left).max(0),
                    (rect.bottom - rect.top).max(0),
                ))
            } else {
                None
            }
        }
    }

    pub fn apply_size_with_workarea_clamp(
        hwnd_raw: isize,
        target_phys_w: i32,
        target_phys_h: i32,
    ) -> Option<(i32, i32)> {
        if hwnd_raw == 0 || target_phys_w <= 0 || target_phys_h <= 0 || is_iconic(hwnd_raw) {
            return None;
        }
        let hwnd = hwnd_raw as HWND;
        if is_zoomed(hwnd_raw) {
            restore_normal(hwnd_raw);
        }
        let prev = get_window_rect(hwnd_raw)?;
        let (nc_w, nc_h) = get_client_size(hwnd_raw)
            .map(|(cw, ch)| {
                (
                    ((prev.right - prev.left) - cw).max(0),
                    ((prev.bottom - prev.top) - ch).max(0),
                )
            })
            .unwrap_or((0, 0));
        let outer_w = target_phys_w + nc_w;
        let outer_h = target_phys_h + nc_h;
        let swp_flags = SWP_NOZORDER | SWP_NOACTIVATE | SWP_NOOWNERZORDER;

        unsafe {
            let hmon = MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST);
            let mut mi = MONITORINFO {
                cbSize: size_of::<MONITORINFO>() as u32,
                rcMonitor: RECT {
                    left: 0,
                    top: 0,
                    right: 0,
                    bottom: 0,
                },
                rcWork: RECT {
                    left: 0,
                    top: 0,
                    right: 0,
                    bottom: 0,
                },
                dwFlags: 0,
            };
            if GetMonitorInfoW(hmon, &mut mi) == 0 {
                let _ = SetWindowPos(
                    hwnd,
                    std::ptr::null_mut(),
                    prev.left,
                    prev.top,
                    outer_w,
                    outer_h,
                    swp_flags,
                );
                return Some((prev.left, prev.top));
            }
            let rc = mi.rcWork;
            let (new_x, new_y) = super::compute_clamped_window_pos(
                (prev.left, prev.top, prev.right, prev.bottom),
                (rc.left, rc.top, rc.right, rc.bottom),
                outer_w,
                outer_h,
            );

            let _ = SetWindowPos(
                hwnd,
                std::ptr::null_mut(),
                new_x,
                new_y,
                outer_w,
                outer_h,
                swp_flags,
            );
            Some((new_x, new_y))
        }
    }

    pub fn show_and_focus(hwnd_raw: isize) {
        if hwnd_raw == 0 {
            return;
        }
        let hwnd = hwnd_raw as HWND;
        unsafe {
            let cmd = if IsIconic(hwnd) != 0 {
                SW_RESTORE
            } else {
                SW_SHOW
            };
            let _ = ShowWindow(hwnd, cmd);
            let _ = BringWindowToTop(hwnd);
            let _ = SetForegroundWindow(hwnd);
        }
    }

    /// Applies the embedded Win32 PE icon resource (`IDI_ICON = 1`) as both `ICON_BIG`
    /// (Taskbar / Alt+Tab) and `ICON_SMALL` (title / caption), matching the `.exe` icon.
    pub fn apply_embedded_window_icons(hwnd_raw: isize) {
        if hwnd_raw == 0 {
            return;
        }
        let hwnd = hwnd_raw as HWND;
        unsafe {
            let hinst = GetModuleHandleW(std::ptr::null());
            if hinst.is_null() {
                return;
            }
            let res_id = 1_usize as *const u16;
            let big_w = GetSystemMetrics(SM_CXICON).max(32);
            let big_h = GetSystemMetrics(SM_CYICON).max(32);
            let sm_w = GetSystemMetrics(SM_CXSMICON).max(16);
            let sm_h = GetSystemMetrics(SM_CYSMICON).max(16);
            let big_icon = LoadImageW(
                hinst,
                res_id,
                IMAGE_ICON,
                big_w,
                big_h,
                LR_DEFAULTCOLOR | LR_SHARED,
            );
            if !big_icon.is_null() {
                let _ = SendMessageW(hwnd, WM_SETICON, ICON_BIG as usize, big_icon as isize);
            }
            let small_icon = LoadImageW(
                hinst,
                res_id,
                IMAGE_ICON,
                sm_w,
                sm_h,
                LR_DEFAULTCOLOR | LR_SHARED,
            );
            if !small_icon.is_null() {
                let _ = SendMessageW(hwnd, WM_SETICON, ICON_SMALL as usize, small_icon as isize);
            }
        }
    }

    pub fn hide_to_tray(hwnd_raw: isize) {
        if hwnd_raw == 0 {
            return;
        }
        let hwnd = hwnd_raw as HWND;
        unsafe {
            let _ = ShowWindow(hwnd, SW_HIDE);
        }
    }
}

#[cfg(not(windows))]
mod win32 {
    use egui::Color32;

    pub fn has_layered_style(_hwnd_raw: isize) -> bool {
        true
    }
    pub fn is_iconic(_hwnd_raw: isize) -> bool {
        false
    }
    pub fn is_zoomed(_hwnd_raw: isize) -> bool {
        false
    }
    pub fn restore_normal(_hwnd_raw: isize) {}
    pub fn apply_layered_opacity(_hwnd_raw: isize, _opacity: f32) {}
    pub fn apply_always_on_top(_hwnd_raw: isize, _always_on_top: bool) {}
    pub fn apply_win11_chrome(_hwnd_raw: isize, _border_color: Color32, _is_dark: bool) {}
    pub fn apply_size_with_workarea_clamp(
        _hwnd_raw: isize,
        _target_phys_w: i32,
        _target_phys_h: i32,
    ) -> Option<(i32, i32)> {
        None
    }
    pub fn show_and_focus(_hwnd_raw: isize) {}
    pub fn apply_embedded_window_icons(_hwnd_raw: isize) {}
    pub fn hide_to_tray(_hwnd_raw: isize) {}
}

fn load_font_file(path: &str, index: u32, tweak: &FontTweak) -> Option<Arc<FontData>> {
    let bytes = std::fs::read(Path::new(path)).ok()?;
    let mut data = FontData::from_owned(bytes);
    data.index = index;
    data.tweak = tweak.clone();
    Some(Arc::new(data))
}

/// Builds a designer-curated Windows 11 typography system:
/// - `Proportional`: Segoe UI (crisp Fluent Latin & numerals) + selected CJK UI Regular
/// - `Name("Bold")`: Segoe UI Bold + selected CJK UI Bold (true bold weight, not fake color)
/// - `Name("Clock")`: Bahnschrift / Segoe UI Semilight for sleek non-slashed timer numerals
/// - `Monospace`: mapped cleanly to Clock + CJK Regular (no programmer Hack-Regular dotted `0`)
fn build_typography_fonts(font_style: FontStyle) -> FontDefinitions {
    let mut fonts = FontDefinitions::empty();

    let mut reg_list: Vec<String> = Vec::new();
    let mut bold_list: Vec<String> = Vec::new();
    let mut clock_list: Vec<String> = Vec::new();

    // 1. Curated Latin UI fonts matching the selected typography family:
    //    - EditorialSerif: Georgia (screen-optimized editorial serif) + Georgia Bold
    //    - Sans/Rounded presets: Segoe UI (crisp Win11 Fluent) + Segoe UI Bold
    let latin_tweak = FontTweak {
        scale: if font_style == FontStyle::EditorialSerif {
            0.98
        } else {
            1.0
        },
        y_offset_factor: 0.0,
        ..Default::default()
    };
    let (latin_reg_candidates, latin_bold_candidates): (&[&str], &[&str]) = match font_style {
        FontStyle::EditorialSerif => (
            &[r"C:\Windows\Fonts\georgia.ttf", r"C:\Windows\Fonts\segoeui.ttf"],
            &[r"C:\Windows\Fonts\georgiab.ttf", r"C:\Windows\Fonts\segoeuib.ttf"],
        ),
        _ => (
            &[r"C:\Windows\Fonts\segoeui.ttf"],
            &[r"C:\Windows\Fonts\segoeuib.ttf"],
        ),
    };
    for &path in latin_reg_candidates {
        if let Some(fd) = load_font_file(path, 0, &latin_tweak) {
            fonts.font_data.insert("latin_reg".to_owned(), fd);
            reg_list.push("latin_reg".to_owned());
            break;
        }
    }
    for &path in latin_bold_candidates {
        if let Some(fd) = load_font_file(path, 0, &latin_tweak) {
            fonts.font_data.insert("latin_bold".to_owned(), fd);
            bold_list.push("latin_bold".to_owned());
            break;
        }
    }

    // 2. Clean lining numerals for Pomodoro / Break timers (zero dotted `0`, zero oldstyle jump):
    //    - EditorialSerif: Segoe UI Semilight for whisper-thin Swiss-watch elegance
    //    - Sans/Rounded presets: Bahnschrift for crisp architectural tabular digits
    let (clock_tweak, clock_candidates): (FontTweak, &[&str]) = match font_style {
        FontStyle::EditorialSerif => (
            FontTweak {
                scale: 1.04,
                y_offset_factor: -0.02,
                ..Default::default()
            },
            &[
                r"C:\Windows\Fonts\segoeuisl.ttf",
                r"C:\Windows\Fonts\bahnschrift.ttf",
            ],
        ),
        _ => (
            FontTweak {
                scale: 1.02,
                y_offset_factor: 0.02,
                ..Default::default()
            },
            &[
                r"C:\Windows\Fonts\bahnschrift.ttf",
                r"C:\Windows\Fonts\segoeuisl.ttf",
            ],
        ),
    };
    for &path in clock_candidates {
        if let Some(fd) = load_font_file(path, 0, &clock_tweak) {
            fonts.font_data.insert("clock_num".to_owned(), fd);
            clock_list.push("clock_num".to_owned());
            break;
        }
    }
    if clock_list.is_empty() {
        if fonts.font_data.contains_key("latin_bold") {
            clock_list.push("latin_bold".to_owned());
        } else if fonts.font_data.contains_key("latin_reg") {
            clock_list.push("latin_reg".to_owned());
        }
    }

    // 3. Single lightweight CJK UI font per preset (calibrated to Latin baseline).
    // Avoiding a second 17 MB CJK bold file saves ~35 MB RAM; CJK headings use
    // crisp subpixel semibold reinforcement while Latin/digits use real Bold.
    let cjk_tweak = FontTweak {
        scale: if font_style == FontStyle::EditorialSerif {
            1.02
        } else {
            1.0
        },
        y_offset_factor: if font_style == FontStyle::EditorialSerif {
            -0.01
        } else {
            -0.02
        },
        ..Default::default()
    };
    let reg_candidates: &[(&str, u32)] = match font_style {
        FontStyle::YaHei => &[
            (r"C:\Windows\Fonts\msyh.ttc", 1), // Microsoft YaHei UI
            (r"C:\Windows\Fonts\msyh.ttc", 0),
            (r"C:\Windows\Fonts\Deng.ttf", 0),
            (r"C:\Windows\Fonts\simhei.ttf", 0),
        ],
        FontStyle::DengXian => &[
            (r"C:\Windows\Fonts\Deng.ttf", 0),
            (r"C:\Windows\Fonts\msyh.ttc", 1),
            (r"C:\Windows\Fonts\simhei.ttf", 0),
        ],
        FontStyle::Rounded => &[
            (r"C:\Windows\Fonts\SIMYOU.TTF", 0),
            (r"C:\Windows\Fonts\msyh.ttc", 1),
            (r"C:\Windows\Fonts\simhei.ttf", 0),
        ],
        FontStyle::EditorialSerif => &[
            (r"C:\Windows\Fonts\STZHONGS.TTF", 0), // 华文中宋 (refined medium Songti)
            (r"C:\Windows\Fonts\STSONG.TTF", 0),
            (r"C:\Windows\Fonts\NotoSerifSC-VF.ttf", 0),
            (r"C:\Windows\Fonts\simsun.ttc", 0),
            (r"C:\Windows\Fonts\msyh.ttc", 1),
        ],
    };

    for &(path, idx) in reg_candidates {
        if let Some(fd) = load_font_file(path, idx, &cjk_tweak) {
            fonts.font_data.insert("cjk_reg".to_owned(), fd);
            reg_list.push("cjk_reg".to_owned());
            bold_list.push("cjk_reg".to_owned());
            clock_list.push("cjk_reg".to_owned());
            break;
        }
    }

    if fonts.font_data.is_empty() {
        return FontDefinitions::default();
    }

    fonts
        .families
        .insert(FontFamily::Proportional, reg_list.clone());
    fonts
        .families
        .insert(ui::bold_font_family(), if bold_list.is_empty() { reg_list.clone() } else { bold_list });
    fonts
        .families
        .insert(ui::clock_font_family(), if clock_list.is_empty() { reg_list.clone() } else { clock_list.clone() });
    fonts
        .families
        .insert(FontFamily::Monospace, if clock_list.is_empty() { reg_list } else { clock_list });

    fonts
}

fn build_viewport_icon() -> Option<egui::IconData> {
    let rgba = tray::generate_tray_rgba(tray::WINDOW_ICON_SIZE);
    Some(egui::IconData {
        rgba,
        width: tray::WINDOW_ICON_SIZE,
        height: tray::WINDOW_ICON_SIZE,
    })
}

fn show_toast(state: &mut DesktopState, text: impl Into<String>, kind: ToastKind, now_ms: i64) {
    state.toast = Some(ToastMessage {
        text: text.into(),
        kind,
        expires_at_ms: now_ms + 3200,
    });
}

fn set_visuals_for_theme(ctx: &egui::Context, settings: &LocalSettings) {
    let p = settings.theme_id.palette();
    ctx.global_style_mut(|style| {
        // Designer desktop widget behavior: UI labels are NEVER accidentally text-selected
        style.interaction.selectable_labels = false;
        style.interaction.tooltip_delay = 0.35;
        style.interaction.show_tooltips_only_when_still = true;
        style.spacing.scroll = egui::style::ScrollStyle::floating();
        style.spacing.tooltip_width = 220.0;

        let is_dark = p.is_dark();
        let mut visuals = if is_dark {
            egui::Visuals::dark()
        } else {
            egui::Visuals::light()
        };
        visuals.interact_cursor = Some(egui::CursorIcon::PointingHand);
        visuals.panel_fill = p.canvas_bg;
        visuals.window_fill = p.card_bg;
        visuals.window_stroke = egui::Stroke::new(1.0_f32, p.border);
        visuals.window_corner_radius = egui::CornerRadius::same(10);
        visuals.window_shadow = egui::Shadow {
            offset: [0, 4],
            blur: if is_dark { 14 } else { 10 },
            spread: 0,
            color: Color32::from_black_alpha(if is_dark { 96 } else { 26 }),
        };
        visuals.popup_shadow = visuals.window_shadow;
        visuals.extreme_bg_color = p.canvas_bg;
        visuals.faint_bg_color = p.pill_bg;
        visuals.override_text_color = Some(p.text_primary);
        visuals.selection.bg_fill = p.accent_text().gamma_multiply(if is_dark { 0.30 } else { 0.22 });
        visuals.selection.stroke = egui::Stroke::new(1.0_f32, p.accent_text());
        visuals.widgets.noninteractive.bg_fill = p.card_bg;
        visuals.widgets.noninteractive.bg_stroke = egui::Stroke::new(1.0_f32, p.border);
        visuals.widgets.noninteractive.fg_stroke = egui::Stroke::new(1.0_f32, p.text_primary);
        visuals.widgets.inactive.bg_fill = p.pill_bg;
        visuals.widgets.inactive.bg_stroke = egui::Stroke::NONE;
        visuals.widgets.inactive.fg_stroke = egui::Stroke::new(1.0_f32, p.text_primary);
        visuals.widgets.hovered.bg_fill = if is_dark {
            p.border
        } else {
            p.pill_bg.gamma_multiply(0.92)
        };
        visuals.widgets.hovered.bg_stroke = egui::Stroke::new(1.0_f32, p.border);
        visuals.widgets.hovered.fg_stroke = egui::Stroke::new(1.0_f32, p.text_primary);
        visuals.widgets.active.bg_fill = p.button_bg;
        visuals.widgets.active.bg_stroke = egui::Stroke::NONE;
        visuals.widgets.active.fg_stroke = egui::Stroke::new(1.0_f32, p.button_text);
        visuals.text_cursor.stroke = egui::Stroke::new(1.5_f32, p.accent_text());
        style.visuals = visuals;
    });
}

fn color32_to_bgra_u32(c: Color32) -> u32 {
    u32::from_le_bytes([c.b(), c.g(), c.r(), 0xFF])
}

fn extract_hwnd(window: &Window) -> isize {
    match window.window_handle() {
        Ok(handle) => match handle.as_raw() {
            RawWindowHandle::Win32(win32_handle) => win32_handle.hwnd.get(),
            _ => 0,
        },
        Err(_) => 0,
    }
}

struct WindowHost {
    // Field drop order: `surface` MUST drop before `window`.
    surface: softbuffer::Surface<OwnedDisplayHandle, Arc<Window>>,
    egui_winit: egui_winit::State,
    window: Arc<Window>,
    viewport_info: ViewportInfo,
    renderer: EguiSoftwareRender,
    _tray: Option<TrayController>,
    pending_synthetic_events: Vec<egui::Event>,
    last_opacity: f32,
    last_always_on_top: bool,
    last_scale: f32,
    last_theme: ThemeId,
    last_font_style: FontStyle,
    last_border_color: Color32,
    last_phys_size: (i32, i32),
    resize_retry_count: u8,
    last_surface_size: (u32, u32),
    last_saved_pos: Option<(f32, f32)>,
    pending_geometry_save: Option<Instant>,
}

struct TwinStudyApp {
    egui_ctx: egui::Context,
    softbuffer_context: softbuffer::Context<OwnedDisplayHandle>,
    viewport_builder: ViewportBuilder,
    event_proxy: EventLoopProxy<UserWakeEvent>,
    shared: Arc<Mutex<SharedRuntime>>,
    net_tx: mpsc::Sender<NetRequest>,
    res_rx: mpsc::Receiver<NetResult>,
    hwnd_raw: Arc<AtomicIsize>,
    stop_flag: Arc<AtomicBool>,
    ticker_spawned: bool,
    startup_synced: bool,
    next_repaint_at: Option<Instant>,
    single_instance: Option<SingleInstanceGuard>,
    host: Option<WindowHost>,
}

impl TwinStudyApp {
    #[allow(clippy::too_many_arguments)]
    fn new(
        egui_ctx: egui::Context,
        softbuffer_context: softbuffer::Context<OwnedDisplayHandle>,
        viewport_builder: ViewportBuilder,
        event_proxy: EventLoopProxy<UserWakeEvent>,
        shared: Arc<Mutex<SharedRuntime>>,
        net_tx: mpsc::Sender<NetRequest>,
        res_rx: mpsc::Receiver<NetResult>,
        hwnd_raw: Arc<AtomicIsize>,
        stop_flag: Arc<AtomicBool>,
        single_instance: Option<SingleInstanceGuard>,
    ) -> Self {
        let settings = {
            let guard = shared.lock().expect("shared lock");
            guard.state.settings.clone()
        };
        egui_ctx.set_fonts(build_typography_fonts(settings.font_style));
        egui_ctx.set_zoom_factor(settings.scale);
        set_visuals_for_theme(&egui_ctx, &settings);

        Self {
            egui_ctx,
            softbuffer_context,
            viewport_builder,
            event_proxy,
            shared,
            net_tx,
            res_rx,
            hwnd_raw,
            stop_flag,
            ticker_spawned: false,
            startup_synced: false,
            next_repaint_at: None,
            single_instance,
            host: None,
        }
    }

    fn process_net_results(&self, now_ms: i64) {
        while let Ok(res) = self.res_rx.try_recv() {
            let mut guard = self.shared.lock().expect("shared lock");
            if let Some(res_gen) = res.session_gen() {
                if res_gen != guard.session_gen {
                    continue;
                }
            }
            let store = guard.store.clone();

            match res {
                NetResult::StartupSynced {
                    me,
                    plans,
                    focus_state,
                    cleared_pending,
                    pending_flush_ok,
                    ..
                } => {
                    guard.state.busy_flags.syncing = false;
                    if let Some(auth) = &mut guard.state.auth {
                        auth.user = me.user;
                        let _ = store.save_auth(auth);
                    }
                    guard.state.couple = me.couple;
                    guard.state.todos = plans;
                    if cleared_pending {
                        guard.state.pending_settlement = None;
                        let _ = store.clear_pending_settlement();
                    }
                    apply_synced_focus_state(
                        &mut guard,
                        focus_state,
                        pending_flush_ok,
                        now_ms,
                        &self.net_tx,
                    );
                }
                NetResult::AuthSucceeded {
                    session,
                    couple,
                    plans,
                    focus_state,
                    uploaded_local_ids,
                    is_register,
                    ..
                } => {
                    guard.state.busy_flags.auth_in_flight = false;
                    guard.state.busy_flags.syncing = false;
                    guard.state.auth = Some(session.clone());
                    guard.state.couple = couple;
                    guard.state.auth_form.password.clear();
                    guard.state.auth_form.error = None;
                    guard.state.auth_panel_open = false;
                    let _ = store.save_auth(&session);

                    if !uploaded_local_ids.is_empty() {
                        let uploaded_set: HashSet<String> = uploaded_local_ids.into_iter().collect();
                        guard.state.local_todos.retain(|t| !uploaded_set.contains(&t.id));
                        let _ = store.save_local_todos(&guard.state.local_todos);
                    }
                    guard.state.todos = plans;
                    apply_synced_focus_state(&mut guard, focus_state, true, now_ms, &self.net_tx);

                    let msg = if is_register {
                        "注册成功并已同步待办"
                    } else {
                        "登录成功并已同步待办"
                    };
                    show_toast(&mut guard.state, msg, ToastKind::Success, now_ms);
                }
                NetResult::AuthFailed { message, .. } => {
                    guard.state.busy_flags.auth_in_flight = false;
                    guard.state.auth_form.error = Some(message);
                }
                NetResult::HealthChecked { server_url, result } => {
                    guard.state.busy_flags.health_checking = false;
                    match result {
                        Ok(h) if h.ok && h.db_ok => {
                            guard.state.health_status = Some(format!(
                                "连接正常 · v{} ({server_url})",
                                if h.version.is_empty() { "2.3.0" } else { &h.version }
                            ));
                        }
                        Ok(h) => {
                            guard.state.health_status =
                                Some(format!("服务响应异常: ok={}, db_ok={}", h.ok, h.db_ok));
                        }
                        Err(e) => {
                            guard.state.health_status = Some(format!("连接失败: {}", e.detail));
                        }
                    }
                }
                NetResult::Refreshed {
                    plans,
                    focus_state,
                    cleared_pending,
                    pending_flush_ok,
                    ..
                } => {
                    guard.state.busy_flags.syncing = false;
                    guard.state.todos = plans;
                    if cleared_pending {
                        guard.state.pending_settlement = None;
                        let _ = store.clear_pending_settlement();
                    }
                    apply_synced_focus_state(
                        &mut guard,
                        focus_state,
                        pending_flush_ok,
                        now_ms,
                        &self.net_tx,
                    );
                    show_toast(
                        &mut guard.state,
                        "已同步最新待办与专注状态",
                        ToastKind::Success,
                        now_ms,
                    );
                }
                NetResult::TodoSaved { task, is_edit, .. } => {
                    let state = &mut guard.state;
                    state.busy_flags.saving_todo = false;
                    if is_edit {
                        if let Some(existing) = state.todos.iter_mut().find(|t| t.id == task.id) {
                            *existing = task;
                        }
                    } else {
                        state.todos.push(task);
                    }
                    state.view = AppView::TodoList;
                    state.editing_todo = Default::default();
                    show_toast(
                        state,
                        if is_edit { "已更新待办" } else { "已添加待办" },
                        ToastKind::Success,
                        now_ms,
                    );
                }
                NetResult::TodoToggled {
                    task,
                    points_delta,
                    my_starlight_points,
                    ..
                } => {
                    let state = &mut guard.state;
                    if let Some(existing) = state.todos.iter_mut().find(|t| t.id == task.id) {
                        *existing = task.clone();
                    }
                    if let Some(auth) = state.auth.as_mut() {
                        auth.user.starlight_points = my_starlight_points;
                    }
                    if task.my_completed && points_delta > 0 {
                        show_toast(
                            state,
                            format!("已完成打卡 · 个人星光 +{points_delta} ✨"),
                            ToastKind::Success,
                            now_ms,
                        );
                    }
                }
                NetResult::TodoToggleFailed {
                    plan_id,
                    previous_completed,
                    error,
                    ..
                } => {
                    let state = &mut guard.state;
                    if let Some(existing) = state.todos.iter_mut().find(|t| t.id == plan_id) {
                        existing.my_completed = previous_completed;
                    }
                    show_toast(
                        state,
                        format!("切换打卡状态失败: {}", error.detail),
                        ToastKind::Error,
                        now_ms,
                    );
                }
                NetResult::TodoDeleted { plan_id, .. } => {
                    let state = &mut guard.state;
                    state.todos.retain(|t| t.id != plan_id);
                    if !plan_id.is_empty() {
                        show_toast(state, "已删除待办", ToastKind::Info, now_ms);
                    }
                }
                NetResult::FocusStarted {
                    session,
                    took_over_conflict,
                    cleared_pending,
                    ..
                } => {
                    if cleared_pending {
                        guard.state.pending_settlement = None;
                        let _ = store.clear_pending_settlement();
                    }
                    guard.state.busy_flags.focus_in_flight = false;
                    guard.state.break_state = None;
                    let _ = store.clear_break_state();
                    let taken = PomodoroEngine::takeover_remote_session(session, now_ms);
                    guard.state.active_focus = Some(taken.session);
                    guard.state.focus_anchor_ms = taken.anchor_ms;
                    guard.state.focus_anchor_base_seconds = taken.anchor_base_seconds;
                    guard.state.focus_is_local = false;
                    guard.last_heartbeat_ms = now_ms;
                    guard.state.last_mini_hover_ms = now_ms;
                    guard.state.mini_collapsed = false;
                    guard.state.view = if guard.state.settings.auto_mini_on_focus {
                        AppView::FocusMini
                    } else {
                        AppView::FocusExpanded
                    };
                    if took_over_conflict {
                        show_toast(
                            &mut guard.state,
                            "已接管服务端进行中的专注会话",
                            ToastKind::Info,
                            now_ms,
                        );
                    }
                }
                NetResult::HeartbeatSynced { session, .. } => {
                    if let Some(cur) = &mut guard.state.active_focus {
                        if cur.id == session.id {
                            cur.status = session.status;
                        }
                    }
                }
                NetResult::FocusFinished {
                    session_id,
                    earned_points,
                    shared_points_earned,
                    co_study_minutes,
                    my_starlight_points,
                    shared_starlight_points,
                    is_natural_pomodoro,
                    linked_plan,
                    ..
                } => {
                    let state = &mut guard.state;
                    if let Some(lp) = linked_plan {
                        if let Some(existing) = state.todos.iter_mut().find(|t| t.id == lp.id) {
                            existing.my_focused_minutes = lp.my_focused_minutes;
                            existing.my_completed = lp.my_completed;
                        }
                    }
                    if state
                        .pending_settlement
                        .as_ref()
                        .is_some_and(|p| p.session_id == session_id)
                    {
                        state.pending_settlement = None;
                        let _ = store.clear_pending_settlement();
                    }
                    if let Some(auth) = state.auth.as_mut() {
                        auth.user.starlight_points = my_starlight_points;
                    }
                    if let Some(couple) = state.couple.as_mut() {
                        couple.starlight_points = shared_starlight_points;
                        couple.shared_starlight_points = shared_starlight_points;
                        couple.my_starlight_points = my_starlight_points;
                    }
                    let reward_suffix = if shared_points_earned > 0 {
                        format!("个人 +{earned_points} · 共同池 +{shared_points_earned} ✨")
                    } else if co_study_minutes > 0 {
                        format!("个人 +{earned_points} ✨（共学 {co_study_minutes}m）")
                    } else {
                        format!("个人 +{earned_points} 星光")
                    };
                    if is_natural_pomodoro {
                        if state.settings.notifications_enabled
                            && (earned_points > 0 || shared_points_earned > 0)
                        {
                            show_toast(
                                state,
                                format!("完成一轮专注 ✨ {reward_suffix}"),
                                ToastKind::Success,
                                now_ms,
                            );
                        }
                    } else if earned_points > 0 || shared_points_earned > 0 {
                        show_toast(
                            state,
                            format!("已提前完成专注 · {reward_suffix}"),
                            ToastKind::Success,
                            now_ms,
                        );
                    }
                }
                NetResult::FocusAbandoned { session_id, .. } => {
                    let state = &mut guard.state;
                    if state
                        .pending_settlement
                        .as_ref()
                        .is_some_and(|p| p.session_id == session_id)
                    {
                        state.pending_settlement = None;
                        let _ = store.clear_pending_settlement();
                    }
                }
                NetResult::PendingSettled { session_id, .. } => {
                    let state = &mut guard.state;
                    if state
                        .pending_settlement
                        .as_ref()
                        .is_some_and(|p| p.session_id == session_id)
                    {
                        state.pending_settlement = None;
                        let _ = store.clear_pending_settlement();
                    }
                    show_toast(state, "待同步专注记录已补传完成", ToastKind::Success, now_ms);
                }
                NetResult::PendingSettlementFailed { pending, error, .. } => {
                    let state = &mut guard.state;
                    state.pending_settlement = Some(pending.clone());
                    let _ = store.save_pending_settlement(&pending);
                    show_toast(
                        state,
                        format!("专注结算待重试: {}", error.detail),
                        ToastKind::Warning,
                        now_ms,
                    );
                }
                NetResult::Unauthorized { detail, .. } => {
                    let state = &mut guard.state;
                    state.busy_flags = Default::default();
                    state.auth = None;
                    state.couple = None;
                    let _ = store.clear_auth();
                    state.todos = state.local_todos.clone();
                    if !state.focus_is_local && state.active_focus.is_some() {
                        state.active_focus = None;
                        state.view = AppView::TodoList;
                    }
                    show_toast(
                        state,
                        format!("登录失效 ({detail})，已切回本地离线模式"),
                        ToastKind::Warning,
                        now_ms,
                    );
                }
                NetResult::ActionError { context, error, .. } => {
                    let state = &mut guard.state;
                    state.busy_flags.syncing = false;
                    state.busy_flags.saving_todo = false;
                    state.busy_flags.focus_in_flight = false;
                    show_toast(
                        state,
                        format!("{context}: {}", error.detail),
                        ToastKind::Error,
                        now_ms,
                    );
                }
            }
        }
    }

    fn handle_actions(&self, ctx: &egui::Context, actions: Vec<AppAction>, now_ms: i64) {
        if actions.is_empty() {
            return;
        }
        let today = shanghai_today();
        let mut guard = self.shared.lock().expect("shared lock");
        let store = guard.store.clone();

        for action in actions {
            match action {
                AppAction::Login { username, password } => {
                    guard.session_gen = guard.session_gen.saturating_add(1);
                    let gen = guard.session_gen;
                    guard.state.busy_flags.auth_in_flight = true;
                    guard.state.auth_form.error = None;
                    let _ = self.net_tx.send(NetRequest::Login {
                        gen,
                        server_url: guard.state.settings.server_url.clone(),
                        username,
                        password,
                        local_todos: guard.state.local_todos.clone(),
                    });
                }
                AppAction::Register {
                    username,
                    password,
                    display_name,
                } => {
                    guard.session_gen = guard.session_gen.saturating_add(1);
                    let gen = guard.session_gen;
                    guard.state.busy_flags.auth_in_flight = true;
                    guard.state.auth_form.error = None;
                    let _ = self.net_tx.send(NetRequest::Register {
                        gen,
                        server_url: guard.state.settings.server_url.clone(),
                        username,
                        password,
                        display_name,
                        local_todos: guard.state.local_todos.clone(),
                    });
                }
                AppAction::Logout => {
                    guard.session_gen = guard.session_gen.saturating_add(1);
                    let gen = guard.session_gen;
                    if let Some(auth) = guard.state.auth.take() {
                        let _ = self.net_tx.send(NetRequest::Logout {
                            gen,
                            server_url: guard.state.settings.server_url.clone(),
                            token: auth.token,
                        });
                    }
                    guard.state.couple = None;
                    guard.state.busy_flags = Default::default();
                    let _ = store.clear_auth();
                    guard.state.pending_settlement = None;
                    let _ = store.clear_pending_settlement();
                    guard.state.todos = guard.state.local_todos.clone();
                    if !guard.state.focus_is_local && guard.state.active_focus.is_some() {
                        guard.state.active_focus = None;
                        guard.state.view = AppView::TodoList;
                    }
                    show_toast(&mut guard.state, "已退出登录", ToastKind::Info, now_ms);
                }
                AppAction::TestConnection { server_url } => {
                    let normalized = server_url.trim().trim_end_matches('/').to_string();
                    if !normalized.is_empty() {
                        guard.state.busy_flags.health_checking = true;
                        let _ = self.net_tx.send(NetRequest::TestHealth {
                            server_url: normalized,
                        });
                    }
                }
                AppAction::SaveServerUrl { server_url } => {
                    let normalized = server_url.trim().trim_end_matches('/').to_string();
                    let old_url = guard.state.settings.server_url.clone();
                    if !normalized.is_empty() && normalized != old_url {
                        guard.session_gen = guard.session_gen.saturating_add(1);
                        guard.state.settings.server_url = normalized;
                        guard.state.settings = guard.state.settings.clone().clamped();
                        let _ = store.save_settings(&guard.state.settings);
                        guard.state.server_url_draft = guard.state.settings.server_url.clone();
                        guard.state.auth = None;
                        guard.state.couple = None;
                        guard.state.busy_flags = Default::default();
                        let _ = store.clear_auth();
                        guard.state.pending_settlement = None;
                        let _ = store.clear_pending_settlement();
                        if !guard.state.focus_is_local && guard.state.active_focus.is_some() {
                            guard.state.active_focus = None;
                            guard.state.view = AppView::TodoList;
                        }
                        guard.state.todos = guard.state.local_todos.clone();
                        guard.state.health_status = None;
                        show_toast(
                            &mut guard.state,
                            "已切换服务器并清理旧账号会话",
                            ToastKind::Info,
                            now_ms,
                        );
                    }
                }
                AppAction::RefreshSync => {
                    let gen = guard.session_gen;
                    if let Some(token) = guard.state.auth.as_ref().map(|a| a.token.clone()) {
                        guard.state.busy_flags.syncing = true;
                        let _ = self.net_tx.send(NetRequest::RefreshSync {
                            gen,
                            server_url: guard.state.settings.server_url.clone(),
                            token,
                            pending: guard.state.pending_settlement.clone(),
                        });
                    } else {
                        show_toast(
                            &mut guard.state,
                            "当前为本地离线模式，登录后可同步",
                            ToastKind::Info,
                            now_ms,
                        );
                    }
                }
                AppAction::OpenAddTodo => {
                    guard.state.editing_todo = Default::default();
                    guard.state.view = AppView::AddTodo;
                }
                AppAction::OpenEditTodo { id } => {
                    if !guard.state.settings.locked {
                        if let Some(todo) = guard.state.todos.iter().find(|t| t.id == id).cloned() {
                            guard.state.editing_todo = twinstudy_desktop::models::TodoEditorState {
                                editing_id: Some(todo.id),
                                title: todo.title,
                                category: todo.category,
                                target_minutes: if todo.target_minutes < 5 {
                                    25
                                } else {
                                    todo.target_minutes.clamp(5, 240)
                                },
                                is_free_mode: todo.prefer_free_mode,
                                was_free_mode: todo.prefer_free_mode,
                                note: todo.note,
                            };
                            guard.state.view = AppView::AddTodo;
                        }
                    }
                }
                AppAction::CancelTodoEditor => {
                    guard.state.editing_todo = Default::default();
                    guard.state.view = AppView::TodoList;
                }
                AppAction::SaveTodoEditor => {
                    let title = clamp_todo_title(&guard.state.editing_todo.title);
                    if title.is_empty() {
                        continue;
                    }
                    let ed = guard.state.editing_todo.clone();
                    let note = ed.note.replace("[free]", "").trim().to_string();
                    let target_minutes = if ed.is_free_mode {
                        0
                    } else {
                        ed.target_minutes.clamp(5, 240)
                    };
                    let timer_mode_str = if ed.is_free_mode { "free" } else { "pomodoro" };
                    let timer_mode_opt = if ed.is_free_mode || ed.was_free_mode {
                        Some(timer_mode_str.to_string())
                    } else {
                        None
                    };

                    let gen = guard.session_gen;
                    if let Some(token) = guard.state.auth.as_ref().map(|a| a.token.clone()) {
                        if let Some(edit_id) = ed.editing_id.filter(|id| !id.starts_with("local-"))
                        {
                            guard.state.busy_flags.saving_todo = true;
                            let _ = self.net_tx.send(NetRequest::UpdateTodo {
                                gen,
                                server_url: guard.state.settings.server_url.clone(),
                                token,
                                plan_id: edit_id,
                                patch: UpdatePlanRequest {
                                    title: Some(title),
                                    category: Some(ed.category),
                                    target_minutes: Some(target_minutes),
                                    timer_mode: timer_mode_opt,
                                    note: Some(note),
                                },
                            });
                        } else {
                            guard.state.busy_flags.saving_todo = true;
                            let _ = self.net_tx.send(NetRequest::CreateTodo {
                                gen,
                                server_url: guard.state.settings.server_url.clone(),
                                token,
                                req: CreatePlanRequest {
                                    title,
                                    category: ed.category,
                                    scope: "personal".to_string(),
                                    target_minutes,
                                    timer_mode: if ed.is_free_mode {
                                        Some("free".to_string())
                                    } else {
                                        None
                                    },
                                    due_date: today.clone(),
                                    note,
                                },
                                idempotency_key: Uuid::new_v4().to_string(),
                            });
                        }
                    } else {
                        if let Some(edit_id) = ed.editing_id {
                            if let Some(t) =
                                guard.state.local_todos.iter_mut().find(|t| t.id == edit_id)
                            {
                                t.title = title;
                                t.category = ed.category;
                                t.target_minutes = target_minutes;
                                t.prefer_free_mode = ed.is_free_mode;
                                t.timer_mode = timer_mode_str.to_string();
                                t.note = note;
                            }
                        } else {
                            let new_item = TodoItem {
                                id: format!("local-{}", Uuid::new_v4().simple()),
                                couple_id: None,
                                creator_id: "local".to_string(),
                                scope: "personal".to_string(),
                                title,
                                category: ed.category,
                                target_minutes,
                                due_date: today.clone(),
                                note,
                                my_completed: false,
                                partner_completed: false,
                                my_focused_minutes: 0,
                                partner_focused_minutes: 0,
                                created_at: (now_ms as f64) / 1000.0,
                                is_local_only: true,
                                prefer_free_mode: ed.is_free_mode,
                                timer_mode: timer_mode_str.to_string(),
                            };
                            guard.state.local_todos.push(new_item);
                        }
                        let _ = store.save_local_todos(&guard.state.local_todos);
                        guard.state.todos = guard.state.local_todos.clone();
                        guard.state.editing_todo = Default::default();
                        guard.state.view = AppView::TodoList;
                        show_toast(&mut guard.state, "已保存本地待办", ToastKind::Success, now_ms);
                    }
                }
                AppAction::ToggleTodo { id } => {
                    if let Some(idx) = guard.state.todos.iter().position(|t| t.id == id) {
                        let prev_completed = guard.state.todos[idx].my_completed;
                        let next_completed = !prev_completed;
                        let is_local =
                            guard.state.todos[idx].is_local_only || guard.state.auth.is_none();
                        if is_local {
                            guard.state.todos[idx].my_completed = next_completed;
                            if let Some(loc) =
                                guard.state.local_todos.iter_mut().find(|t| t.id == id)
                            {
                                loc.my_completed = next_completed;
                            }
                            let _ = store.save_local_todos(&guard.state.local_todos);
                        } else if let Some(token) =
                            guard.state.auth.as_ref().map(|a| a.token.clone())
                        {
                            let gen = guard.session_gen;
                            guard.state.todos[idx].my_completed = next_completed;
                            let _ = self.net_tx.send(NetRequest::ToggleTodo {
                                gen,
                                server_url: guard.state.settings.server_url.clone(),
                                token,
                                plan_id: id,
                                completed: next_completed,
                                previous_completed: prev_completed,
                            });
                        }
                    }
                }
                AppAction::RequestDeleteTodo { id, title } => {
                    if !guard.state.settings.locked {
                        guard.state.dialog = DialogState::DeleteTodoConfirm { id, title };
                    }
                }
                AppAction::ConfirmDeleteTodo { id } => {
                    guard.state.dialog = DialogState::None;
                    let is_local = id.starts_with("local-") || guard.state.auth.is_none();
                    if is_local {
                        guard.state.local_todos.retain(|t| t.id != id);
                        let _ = store.save_local_todos(&guard.state.local_todos);
                        guard.state.todos.retain(|t| t.id != id);
                        show_toast(&mut guard.state, "已删除待办", ToastKind::Info, now_ms);
                    } else if let Some(token) =
                        guard.state.auth.as_ref().map(|a| a.token.clone())
                    {
                        let gen = guard.session_gen;
                        let _ = self.net_tx.send(NetRequest::DeleteTodo {
                            gen,
                            server_url: guard.state.settings.server_url.clone(),
                            token,
                            plan_id: id,
                        });
                    }
                }
                AppAction::StartFocusFromTodo { todo_id } => {
                    if guard.state.active_focus.as_ref().is_some_and(|s| {
                        s.status.is_active() && s.plan_id.as_deref() == Some(todo_id.as_str())
                    }) {
                        guard.state.view = AppView::FocusExpanded;
                    } else if let Some(todo) =
                        guard.state.todos.iter().find(|t| t.id == todo_id).cloned()
                    {
                        let subject = todo.focus_subject();
                        let mode = todo.focus_mode();
                        let planned_minutes = todo.focus_planned_minutes();
                        let plan_id = if todo.is_local_only && guard.state.auth.is_some() {
                            None
                        } else {
                            Some(todo.id)
                        };
                        start_focus_session(
                            &mut guard,
                            &self.net_tx,
                            subject,
                            mode,
                            planned_minutes,
                            plan_id,
                            now_ms,
                        );
                    }
                }
                AppAction::StartQuickFocus {
                    subject,
                    mode,
                    planned_minutes,
                } => {
                    start_focus_session(
                        &mut guard,
                        &self.net_tx,
                        subject,
                        mode,
                        planned_minutes,
                        None,
                        now_ms,
                    );
                }
                AppAction::TogglePauseResume => {
                    if let Some(mut session) = guard.state.active_focus.clone() {
                        let is_local = guard.state.focus_is_local;
                        let gen = guard.session_gen;
                        if session.status.is_running() {
                            let (am, ab) = PomodoroEngine::pause_session(
                                &mut session,
                                now_ms,
                                guard.state.focus_anchor_ms,
                                guard.state.focus_anchor_base_seconds,
                            );
                            guard.state.focus_anchor_ms = am;
                            guard.state.focus_anchor_base_seconds = ab;
                            guard.state.active_focus = Some(session.clone());
                            if !is_local {
                                if let Some(auth) = &guard.state.auth {
                                    let _ = self.net_tx.send(NetRequest::Heartbeat {
                                        gen,
                                        server_url: guard.state.settings.server_url.clone(),
                                        token: auth.token.clone(),
                                        session_id: session.id,
                                        action: "pause".to_string(),
                                    });
                                }
                            }
                        } else if session.status.is_paused() {
                            let (am, ab) = PomodoroEngine::resume_session(&mut session, now_ms);
                            guard.state.focus_anchor_ms = am;
                            guard.state.focus_anchor_base_seconds = ab;
                            guard.state.active_focus = Some(session.clone());
                            guard.last_heartbeat_ms = now_ms;
                            if !is_local {
                                if let Some(auth) = &guard.state.auth {
                                    let _ = self.net_tx.send(NetRequest::Heartbeat {
                                        gen,
                                        server_url: guard.state.settings.server_url.clone(),
                                        token: auth.token.clone(),
                                        session_id: session.id,
                                        action: "resume".to_string(),
                                    });
                                }
                            }
                        }
                    }
                }
                AppAction::RequestStopFocus => {
                    if let Some(session) = guard.state.active_focus.clone() {
                        let live_elapsed = PomodoroEngine::compute_live_elapsed_seconds(
                            &session,
                            now_ms,
                            guard.state.focus_anchor_ms,
                            guard.state.focus_anchor_base_seconds,
                        );
                        match PomodoroEngine::evaluate_early_stop(&session, live_elapsed) {
                            twinstudy_desktop::timer::EarlyStopOutcome::AbandonUnderFiveSeconds => {
                                abandon_active_focus(&mut guard, &self.net_tx);
                                show_toast(
                                    &mut guard.state,
                                    "专注不足5秒，不记录",
                                    ToastKind::Info,
                                    now_ms,
                                );
                            }
                            twinstudy_desktop::timer::EarlyStopOutcome::PromptPomodoro => {
                                guard.state.dialog = DialogState::StopPomodoroConfirm;
                                guard.state.mini_collapsed = false;
                            }
                            twinstudy_desktop::timer::EarlyStopOutcome::PromptFree => {
                                guard.state.dialog = DialogState::StopFreeConfirm;
                                guard.state.mini_collapsed = false;
                            }
                        }
                    }
                }
                AppAction::ConfirmFinishFocusEarly => {
                    guard.state.dialog = DialogState::None;
                    if let Some(session) = guard.state.active_focus.take() {
                        let is_local = guard.state.focus_is_local;
                        let gen = guard.session_gen;
                        guard.state.view = AppView::TodoList;
                        // Manual early finish does NOT advance or reset 4-round break cycle
                        let next_count = PomodoroBreakCycle::advance_on_manual_stop_or_free(
                            guard.state.settings.pomodoro_cycle_count,
                            guard.state.settings.pomodoro_cycle_date.as_deref(),
                            &today,
                        );
                        guard.state.settings.pomodoro_cycle_count = next_count;
                        guard.state.settings.pomodoro_cycle_date = Some(today.clone());
                        let _ = store.save_settings(&guard.state.settings);

                        if !is_local {
                            if let Some(auth) = &guard.state.auth {
                                let _ = self.net_tx.send(NetRequest::FinishFocus {
                                    gen,
                                    server_url: guard.state.settings.server_url.clone(),
                                    token: auth.token.clone(),
                                    session_id: session.id,
                                    note: String::new(),
                                    is_natural_pomodoro: false,
                                    subject: session.subject,
                                    planned_minutes: session.planned_minutes,
                                });
                            }
                        }
                        show_toast(
                            &mut guard.state,
                            "已提前完成本次专注",
                            ToastKind::Success,
                            now_ms,
                        );
                    }
                }
                AppAction::RequestAbandonFocus => {
                    guard.state.dialog = DialogState::AbandonConfirm;
                }
                AppAction::ConfirmAbandonFocus => {
                    guard.state.dialog = DialogState::None;
                    abandon_active_focus(&mut guard, &self.net_tx);
                    show_toast(&mut guard.state, "已放弃本次计时", ToastKind::Info, now_ms);
                }
                AppAction::DismissDialog => {
                    guard.state.dialog = DialogState::None;
                    guard.state.last_mini_hover_ms = now_ms;
                }
                AppAction::RetryPendingSettlement => {
                    let gen = guard.session_gen;
                    if let (Some(auth), Some(pending)) = (
                        guard.state.auth.as_ref(),
                        guard.state.pending_settlement.clone(),
                    ) {
                        let _ = self.net_tx.send(NetRequest::FlushPendingSettlement {
                            gen,
                            server_url: guard.state.settings.server_url.clone(),
                            token: auth.token.clone(),
                            pending,
                        });
                    }
                }
                AppAction::RequestSkipBreak => {
                    guard.state.dialog = DialogState::SkipBreakConfirm;
                }
                AppAction::SkipBreak => {
                    guard.state.dialog = DialogState::None;
                    guard.state.break_state = None;
                    let _ = store.clear_break_state();
                    focus_view::set_break_compact(ctx, false);
                    let kept_count = PomodoroBreakCycle::on_skip_break(
                        guard.state.settings.pomodoro_cycle_count,
                        guard.state.settings.pomodoro_cycle_date.as_deref(),
                        &today,
                    );
                    guard.state.settings.pomodoro_cycle_count = kept_count;
                    guard.state.settings.pomodoro_cycle_date = Some(today.clone());
                    let _ = store.save_settings(&guard.state.settings);
                    guard.state.view = AppView::TodoList;
                    show_toast(&mut guard.state, "已跳过休息", ToastKind::Info, now_ms);
                }
                AppAction::SwitchView(target) => {
                    guard.state.view = target;
                    if target == AppView::FocusMini {
                        guard.state.mini_collapsed = false;
                        guard.state.last_mini_hover_ms = now_ms;
                    }
                }
                AppAction::UpdateSettings(next) => {
                    let normalized = next.clamped();
                    guard.state.settings = normalized.clone();
                    let _ = store.save_settings(&normalized);
                }
                AppAction::ToggleAlwaysOnTop => {
                    guard.state.settings.always_on_top = !guard.state.settings.always_on_top;
                    let _ = store.save_settings(&guard.state.settings);
                }
                AppAction::ToggleLocked => {
                    guard.state.settings.locked = !guard.state.settings.locked;
                    let _ = store.save_settings(&guard.state.settings);
                }
                AppAction::OpenSettings(open) => {
                    guard.state.settings_open = open;
                    if !open {
                        guard.state.auth_panel_open = false;
                    }
                }
                AppAction::OpenAuthPanel(open) => {
                    guard.state.auth_panel_open = open;
                }
                AppAction::ShowWindow => {
                    guard.hidden_to_tray = false;
                    let hwnd = self.hwnd_raw.load(Ordering::Relaxed);
                    win32::show_and_focus(hwnd);
                }
                AppAction::HideToTray => {
                    guard.hidden_to_tray = true;
                    let hwnd = self.hwnd_raw.load(Ordering::Relaxed);
                    win32::hide_to_tray(hwnd);
                }
                AppAction::QuitApp => {
                    guard.quit_requested = true;
                    guard.hidden_to_tray = false;
                    ctx.send_viewport_cmd(ViewportCommand::Close);
                }
            }
        }
    }

    fn sync_window_properties(&mut self, ctx: &egui::Context) -> bool {
        let Some(host) = self.host.as_mut() else {
            return false;
        };
        let hwnd = self.hwnd_raw.load(Ordering::Relaxed);
        let mut needs_redraw = false;

        let (settings, target_logical, want_attention, was_hidden, border_color) = {
            let mut guard = self.shared.lock().expect("shared lock");
            let break_compact = focus_view::is_break_compact(ctx);
            let target = focus_view::target_logical_window_size(&guard.state, break_compact);
            let attn = guard.pending_attention;
            guard.pending_attention = false;
            let p = guard.state.settings.theme_id.palette();
            let is_break_view = guard.state.view == AppView::BreakView
                && !guard.state.settings_open
                && !guard.state.auth_panel_open;
            let border = if is_break_view {
                p.break_accent.gamma_multiply(0.35)
            } else {
                p.border
            };
            (
                guard.state.settings.clone(),
                target,
                attn,
                guard.hidden_to_tray,
                border,
            )
        };

        if want_attention && settings.notifications_enabled {
            if was_hidden {
                if let Ok(mut guard) = self.shared.lock() {
                    guard.hidden_to_tray = false;
                }
                win32::show_and_focus(hwnd);
            }
            host.window
                .request_user_attention(Some(UserAttentionType::Informational));
        }

        if settings.font_style != host.last_font_style {
            ctx.set_fonts(build_typography_fonts(settings.font_style));
            host.last_font_style = settings.font_style;
            needs_redraw = true;
        }

        if settings.theme_id != host.last_theme {
            set_visuals_for_theme(ctx, &settings);
            host.last_theme = settings.theme_id;
            needs_redraw = true;
        }

        let is_dark_theme = settings.theme_id.palette().is_dark();
        if hwnd != 0 && border_color != host.last_border_color {
            win32::apply_win11_chrome(hwnd, border_color, is_dark_theme);
            host.last_border_color = border_color;
        }

        if (settings.scale - host.last_scale).abs() > 0.001 {
            ctx.set_zoom_factor(settings.scale);
            host.last_scale = settings.scale;
            needs_redraw = true;
        }

        if settings.always_on_top != host.last_always_on_top {
            host.window.set_window_level(if settings.always_on_top {
                WindowLevel::AlwaysOnTop
            } else {
                WindowLevel::Normal
            });
            win32::apply_always_on_top(hwnd, settings.always_on_top);
            host.last_always_on_top = settings.always_on_top;
        }

        if hwnd != 0
            && ((settings.opacity - host.last_opacity).abs() > 0.005
                || !win32::has_layered_style(hwnd))
        {
            win32::apply_layered_opacity(hwnd, settings.opacity);
            host.last_opacity = settings.opacity;
        }

        let os_scale = (host.window.scale_factor() as f32).max(0.5);
        let ppp = (os_scale * settings.scale).max(0.5);
        let target_phys_w = (target_logical.x * ppp).round().max(1.0) as i32;
        let target_phys_h = (target_logical.y * ppp).round().max(1.0) as i32;

        let actual_inner = host.window.inner_size();
        let actual_phys = (actual_inner.width as i32, actual_inner.height as i32);
        let window_ready_for_resize = !was_hidden && !win32::is_iconic(hwnd);

        let target_changed = (target_phys_w, target_phys_h) != host.last_phys_size;
        if target_changed {
            host.resize_retry_count = 0;
        }

        if window_ready_for_resize
            && should_apply_window_resize(
                (target_phys_w, target_phys_h),
                host.last_phys_size,
                actual_phys,
                host.resize_retry_count,
            )
        {
            if hwnd != 0 {
                let _ = win32::apply_size_with_workarea_clamp(hwnd, target_phys_w, target_phys_h);
                let after = host.window.inner_size();
                if (after.width as i32 - target_phys_w).abs() > 1
                    || (after.height as i32 - target_phys_h).abs() > 1
                {
                    let _ = host
                        .window
                        .request_inner_size(winit::dpi::PhysicalSize::new(
                            target_phys_w as u32,
                            target_phys_h as u32,
                        ));
                }
                win32::apply_win11_chrome(hwnd, border_color, is_dark_theme);
            } else {
                let _ = host
                    .window
                    .request_inner_size(winit::dpi::PhysicalSize::new(
                        target_phys_w as u32,
                        target_phys_h as u32,
                    ));
            }
            let verified = host.window.inner_size();
            let verified_matches = (verified.width as i32 - target_phys_w).abs() <= 1
                && (verified.height as i32 - target_phys_h).abs() <= 1;
            host.last_phys_size = (target_phys_w, target_phys_h);
            if verified_matches {
                host.resize_retry_count = 0;
            } else {
                host.resize_retry_count = host.resize_retry_count.saturating_add(1);
                ctx.request_repaint_after(Duration::from_millis(32));
            }
            needs_redraw = true;
        }

        // Persist window position using OS DPI scale (not egui zoom) with write debounce
        if window_ready_for_resize && !win32::is_zoomed(hwnd) {
            if let Ok(phys_pos) = host.window.outer_position() {
                let lx = (phys_pos.x as f32) / os_scale;
                let ly = (phys_pos.y as f32) / os_scale;
                let moved = host.last_saved_pos.map_or(true, |(ox, oy)| {
                    (ox - lx).abs() > 2.0 || (oy - ly).abs() > 2.0
                });
                if moved && lx.is_finite() && ly.is_finite() {
                    host.last_saved_pos = Some((lx, ly));
                    host.pending_geometry_save = Some(Instant::now() + Duration::from_millis(400));
                    let mut guard = self.shared.lock().expect("shared lock");
                    guard.state.geometry.x = Some(lx);
                    guard.state.geometry.y = Some(ly);
                }
            }
        }
        if let Some(due) = host.pending_geometry_save {
            if Instant::now() >= due {
                host.pending_geometry_save = None;
                let guard = self.shared.lock().expect("shared lock");
                let _ = guard.store.save_geometry(&guard.state.geometry);
            }
        }

        needs_redraw
    }

    #[allow(deprecated)]
    fn render_frame(&mut self, event_loop: &ActiveEventLoop) {
        let now_ms = Utc::now().timestamp_millis();
        self.process_net_results(now_ms);
        let _ = self.sync_window_properties(&self.egui_ctx.clone());

        let (hidden, locked, bg_color) = {
            let guard = self.shared.lock().expect("shared lock");
            let p = guard.state.settings.theme_id.palette();
            let is_break_view = guard.state.view == AppView::BreakView
                && !guard.state.settings_open
                && !guard.state.auth_panel_open;
            let bg = if is_break_view {
                p.break_bg
            } else {
                p.canvas_bg
            };
            (guard.hidden_to_tray, guard.state.settings.locked, bg)
        };
        if hidden {
            return;
        }

        let Some(host) = self.host.as_mut() else {
            return;
        };

        let size = host.window.inner_size();
        let width = NonZeroU32::new(size.width).unwrap_or(ONE_PIXEL);
        let height = NonZeroU32::new(size.height).unwrap_or(ONE_PIXEL);
        if (width.get(), height.get()) != host.last_surface_size {
            let _ = host.surface.resize(width, height);
            host.last_surface_size = (width.get(), height.get());
        }

        egui_winit::update_viewport_info(&mut host.viewport_info, &self.egui_ctx, &host.window, false);
        let mut raw_input = host.egui_winit.take_egui_input(&host.window);
        if !host.pending_synthetic_events.is_empty() {
            let mut merged = std::mem::take(&mut host.pending_synthetic_events);
            merged.extend(raw_input.events);
            raw_input.events = merged;
        }
        raw_input
            .viewports
            .insert(ViewportId::ROOT, host.viewport_info.clone());

        let mut pending_actions = Vec::new();
        let shared_ref = &self.shared;
        let full_output = self.egui_ctx.run(raw_input, |ctx| {
            let mut guard = shared_ref.lock().expect("shared lock");
            if guard.state.toast.as_ref().is_some_and(|t| now_ms >= t.expires_at_ms) {
                guard.state.toast = None;
            }
            ui::render_app_contents(ctx, &mut guard.state, now_ms, &mut pending_actions);
            if guard.state.view == AppView::FocusMini
                && !guard.state.mini_collapsed
                && guard.state.dialog == DialogState::None
                && !guard.state.settings_open
                && !guard.state.auth_panel_open
            {
                ctx.request_repaint_after(Duration::from_millis(250));
            }
        });

        let had_actions = !pending_actions.is_empty();
        self.handle_actions(&self.egui_ctx, pending_actions, now_ms);

        let mut started_drag = false;
        let mut close_requested_by_cmd = false;
        let mut remaining_cmds = Vec::new();

        {
            let Some(host) = self.host.as_mut() else {
                return;
            };

            host.egui_winit
                .handle_platform_output(&host.window, full_output.platform_output);

            for (_vp_id, vp_out) in full_output.viewport_output {
                for cmd in vp_out.commands {
                    match cmd {
                        ViewportCommand::Close => {
                            close_requested_by_cmd = true;
                        }
                        ViewportCommand::CancelClose => {
                            close_requested_by_cmd = false;
                        }
                        ViewportCommand::StartDrag => {
                            if !locked && !had_actions {
                                let _ = host.window.drag_window();
                                started_drag = true;
                            }
                        }
                        other => remaining_cmds.push(other),
                    }
                }
            }
            if !remaining_cmds.is_empty() {
                let mut actions_req = Vec::new();
                egui_winit::process_viewport_commands(
                    &self.egui_ctx,
                    &mut host.viewport_info,
                    remaining_cmds,
                    &host.window,
                    &mut actions_req,
                );
            }

            if started_drag {
                // Windows `drag_window()` (WM_NCLBUTTONDOWN HTCAPTION) consumes WM_LBUTTONUP.
                // Inject an explicit Primary release + PointerGone so egui never gets stuck
                // in a dragged/pressed state when the cursor moves afterwards.
                let pos = self
                    .egui_ctx
                    .input(|i| i.pointer.latest_pos())
                    .unwrap_or(egui::Pos2::ZERO);
                host.pending_synthetic_events.push(egui::Event::PointerButton {
                    pos,
                    button: egui::PointerButton::Primary,
                    pressed: false,
                    modifiers: egui::Modifiers::NONE,
                });
                host.pending_synthetic_events.push(egui::Event::PointerGone);
                host.resize_retry_count = 0;
                host.window.request_redraw();
            }

            if close_requested_by_cmd {
                if host.pending_geometry_save.take().is_some() {
                    if let Ok(guard) = self.shared.lock() {
                        let _ = guard.store.save_geometry(&guard.state.geometry);
                    }
                }
                self.stop_flag.store(true, Ordering::Relaxed);
                host.window.set_visible(false);
                event_loop.exit();
                return;
            }

            let clipped_primitives = self
                .egui_ctx
                .tessellate(full_output.shapes, full_output.pixels_per_point);

            if let Ok(mut buffer) = host.surface.buffer_mut() {
                buffer.fill(color32_to_bgra_u32(bg_color));
                let mut buffer_ref = BufferMutRef::new(
                    bytemuck::cast_slice_mut(&mut buffer),
                    width.get() as usize,
                    height.get() as usize,
                );
                host.renderer.render(
                    &mut buffer_ref,
                    &clipped_primitives,
                    &full_output.textures_delta,
                    full_output.pixels_per_point,
                );
                let _ = buffer.present();
            }
        }

        // Sync window size/theme/font immediately after actions so view switches never lag 1 frame
        let prop_changed = self.sync_window_properties(&self.egui_ctx.clone());
        if had_actions || prop_changed {
            if let Some(host) = &self.host {
                host.window.request_redraw();
            }
        }
    }
}

impl ApplicationHandler<UserWakeEvent> for TwinStudyApp {
    fn resumed(&mut self, event_loop: &ActiveEventLoop) {
        if self.host.is_none() {
            if self.viewport_builder.position.is_none() {
                if let Some(primary) = event_loop.primary_monitor() {
                    let scale = self.shared.lock().map(|g| g.state.settings.scale).unwrap_or(1.0);
                    let init_h = self
                        .viewport_builder
                        .inner_size
                        .map_or(ui::MAIN_CARD_HEIGHT, |s| s.y);
                    let mon_size = primary.size().to_logical::<f32>(primary.scale_factor());
                    let cx = ((mon_size.width - ui::MAIN_CARD_WIDTH * scale) * 0.5).max(0.0);
                    let cy = ((mon_size.height - init_h * scale) * 0.5).max(0.0);
                    self.viewport_builder = self.viewport_builder.clone().with_position([cx, cy]);
                }
            }
            let window = match egui_winit::create_window(
                &self.egui_ctx,
                event_loop,
                &self.viewport_builder,
            ) {
                Ok(w) => Arc::new(w),
                Err(_) => {
                    event_loop.exit();
                    return;
                }
            };

            let hwnd = extract_hwnd(&window);
            self.hwnd_raw.store(hwnd, Ordering::Relaxed);

            let (settings, startup_sync_req, target_logical) = {
                let guard = self.shared.lock().expect("shared lock");
                let s = guard.state.settings.clone();
                let req = guard.state.auth.as_ref().map(|auth| NetRequest::StartupSync {
                    gen: guard.session_gen,
                    server_url: s.server_url.clone(),
                    token: auth.token.clone(),
                    pending: guard.state.pending_settlement.clone(),
                });
                let target = focus_view::target_logical_window_size(&guard.state, false);
                (s, req, target)
            };

            let init_palette = settings.theme_id.palette();
            let init_border = init_palette.border;
            win32::apply_embedded_window_icons(hwnd);
            win32::apply_layered_opacity(hwnd, settings.opacity);
            win32::apply_always_on_top(hwnd, settings.always_on_top);
            let ppp = egui_winit::pixels_per_point(&self.egui_ctx, &window);
            let phys_w = (target_logical.x * ppp).round().max(1.0) as i32;
            let phys_h = (target_logical.y * ppp).round().max(1.0) as i32;
            let _ = win32::apply_size_with_workarea_clamp(hwnd, phys_w, phys_h);
            win32::apply_win11_chrome(hwnd, init_border, init_palette.is_dark());

            let surface = match softbuffer::Surface::new(&self.softbuffer_context, Arc::clone(&window)) {
                Ok(s) => s,
                Err(_) => {
                    event_loop.exit();
                    return;
                }
            };

            let egui_winit = egui_winit::State::new(
                self.egui_ctx.clone(),
                ViewportId::ROOT,
                &window,
                Some(window.scale_factor() as f32),
                None,
                None,
            );
            let mut viewport_info = ViewportInfo::default();
            egui_winit::update_viewport_info(&mut viewport_info, &self.egui_ctx, &window, true);

            let tray_ctrl = TrayController::new().ok();

            if !self.startup_synced {
                self.startup_synced = true;
                if let Some(req) = startup_sync_req {
                    let _ = self.net_tx.send(req);
                }
            }

            if !self.ticker_spawned {
                self.ticker_spawned = true;
                spawn_background_ticker(
                    self.egui_ctx.clone(),
                    self.event_proxy.clone(),
                    Arc::clone(&self.shared),
                    self.net_tx.clone(),
                    Arc::clone(&self.hwnd_raw),
                    Arc::clone(&self.stop_flag),
                );
            }

            if let Some(guard) = self.single_instance.as_mut() {
                let wake_proxy = self.event_proxy.clone();
                guard.start_wake_listener(move || {
                    let _ = wake_proxy.send_event(UserWakeEvent::ShowWindow);
                });
            }

            window.request_redraw();

            self.host = Some(WindowHost {
                surface,
                egui_winit,
                window,
                viewport_info,
                renderer: EguiSoftwareRender::new(ColorFieldOrder::Bgra),
                _tray: tray_ctrl,
                pending_synthetic_events: Vec::new(),
                last_opacity: settings.opacity,
                last_always_on_top: settings.always_on_top,
                last_scale: settings.scale,
                last_theme: settings.theme_id,
                last_font_style: settings.font_style,
                last_border_color: init_border,
                last_phys_size: (phys_w, phys_h),
                resize_retry_count: 0,
                last_surface_size: (0, 0),
                last_saved_pos: None,
                pending_geometry_save: None,
            });
        }
    }

    fn user_event(&mut self, event_loop: &ActiveEventLoop, event: UserWakeEvent) {
        if event_loop.exiting() {
            return;
        }
        match event {
            UserWakeEvent::Quit => {
                if let Some(host) = &mut self.host {
                    if host.pending_geometry_save.take().is_some() {
                        if let Ok(guard) = self.shared.lock() {
                            let _ = guard.store.save_geometry(&guard.state.geometry);
                        }
                    }
                }
                self.stop_flag.store(true, Ordering::Relaxed);
                event_loop.exit();
            }
            UserWakeEvent::ShowWindow => {
                let always_on_top = {
                    let mut guard = self.shared.lock().expect("shared lock");
                    guard.hidden_to_tray = false;
                    guard.state.last_mini_hover_ms = Utc::now().timestamp_millis();
                    guard.state.settings.always_on_top
                };
                let hwnd = self.hwnd_raw.load(Ordering::Relaxed);
                win32::show_and_focus(hwnd);
                if always_on_top {
                    win32::apply_always_on_top(hwnd, true);
                }
                if let Some(host) = &mut self.host {
                    host.last_phys_size = (0, 0);
                    host.resize_retry_count = 0;
                }
                let _ = self.sync_window_properties(&self.egui_ctx.clone());
                if let Some(host) = &self.host {
                    host.window.request_redraw();
                }
            }
            UserWakeEvent::Wake => {
                let now_ms = Utc::now().timestamp_millis();
                self.process_net_results(now_ms);
                let _ = self.sync_window_properties(&self.egui_ctx.clone());
                if let Some(host) = &self.host {
                    host.window.request_redraw();
                }
            }
            UserWakeEvent::RequestRepaint { when } => {
                let now = Instant::now();
                if when <= now {
                    self.next_repaint_at = None;
                    if let Some(host) = &self.host {
                        host.window.request_redraw();
                    }
                } else {
                    self.next_repaint_at = Some(
                        self.next_repaint_at
                            .map_or(when, |existing| existing.min(when)),
                    );
                    if let Some(t) = self.next_repaint_at {
                        event_loop.set_control_flow(ControlFlow::WaitUntil(t));
                    }
                }
            }
        }
    }

    fn window_event(
        &mut self,
        event_loop: &ActiveEventLoop,
        window_id: WindowId,
        event: WindowEvent,
    ) {
        if event_loop.exiting() {
            return;
        }
        let Some(host) = self.host.as_mut() else {
            return;
        };
        if window_id != host.window.id() {
            return;
        }

        match event {
            WindowEvent::CloseRequested => {
                if host.pending_geometry_save.take().is_some() {
                    if let Ok(guard) = self.shared.lock() {
                        let _ = guard.store.save_geometry(&guard.state.geometry);
                    }
                }
                let (should_hide, hwnd) = {
                    let mut guard = self.shared.lock().expect("shared lock");
                    if !guard.quit_requested && guard.state.settings.close_to_tray {
                        guard.hidden_to_tray = true;
                        (true, self.hwnd_raw.load(Ordering::Relaxed))
                    } else {
                        (false, 0)
                    }
                };
                if should_hide {
                    win32::hide_to_tray(hwnd);
                } else {
                    self.stop_flag.store(true, Ordering::Relaxed);
                    event_loop.exit();
                }
            }
            WindowEvent::Focused(false) => {
                if self.egui_ctx.input(|i| i.pointer.primary_down()) {
                    let pos = self
                        .egui_ctx
                        .input(|i| i.pointer.latest_pos())
                        .unwrap_or(egui::Pos2::ZERO);
                    host.pending_synthetic_events.push(egui::Event::PointerButton {
                        pos,
                        button: egui::PointerButton::Primary,
                        pressed: false,
                        modifiers: egui::Modifiers::NONE,
                    });
                    host.pending_synthetic_events.push(egui::Event::PointerGone);
                    host.window.request_redraw();
                }
                let resp = host.egui_winit.on_window_event(&host.window, &event);
                if resp.repaint {
                    host.window.request_redraw();
                }
            }
            WindowEvent::Focused(true) => {
                host.resize_retry_count = 0;
                let _ = host.egui_winit.on_window_event(&host.window, &event);
                host.window.request_redraw();
            }
            WindowEvent::Resized(_) | WindowEvent::ScaleFactorChanged { .. } => {
                host.resize_retry_count = 0;
                let _ = host.egui_winit.on_window_event(&host.window, &event);
                host.window.request_redraw();
            }
            WindowEvent::RedrawRequested => {
                self.render_frame(event_loop);
            }
            other => {
                let resp = host.egui_winit.on_window_event(&host.window, &other);
                if resp.repaint {
                    host.window.request_redraw();
                }
            }
        }
    }

    fn about_to_wait(&mut self, event_loop: &ActiveEventLoop) {
        if event_loop.exiting() {
            return;
        }
        if let Some(t) = self.next_repaint_at {
            if Instant::now() >= t {
                self.next_repaint_at = None;
                if let Some(host) = &self.host {
                    host.window.request_redraw();
                }
                event_loop.set_control_flow(ControlFlow::Wait);
            } else {
                event_loop.set_control_flow(ControlFlow::WaitUntil(t));
            }
        } else {
            event_loop.set_control_flow(ControlFlow::Wait);
        }
    }

    fn exiting(&mut self, _event_loop: &ActiveEventLoop) {
        if let Some(host) = &mut self.host {
            if host.pending_geometry_save.take().is_some() {
                if let Ok(guard) = self.shared.lock() {
                    let _ = guard.store.save_geometry(&guard.state.geometry);
                }
            }
        }
        self.stop_flag.store(true, Ordering::Relaxed);
        // Drop WindowHost (including TrayController) while the Win32 loop is tearing down
        // so Shell_NotifyIconW(NIM_DELETE) removes the tray icon immediately.
        self.host = None;
        if let Some(guard) = self.single_instance.as_mut() {
            guard.shutdown();
        }
    }
}

fn start_focus_session(
    guard: &mut SharedRuntime,
    net_tx: &mpsc::Sender<NetRequest>,
    subject: String,
    mode: FocusMode,
    planned_minutes: i32,
    plan_id: Option<String>,
    now_ms: i64,
) {
    let store = guard.store.clone();
    guard.state.break_state = None;
    let _ = store.clear_break_state();

    if let Some(auth) = &guard.state.auth {
        let gen = guard.session_gen;
        guard.state.busy_flags.focus_in_flight = true;
        let _ = net_tx.send(NetRequest::StartFocus {
            gen,
            server_url: guard.state.settings.server_url.clone(),
            token: auth.token.clone(),
            subject,
            mode,
            planned_minutes,
            plan_id,
            pending: guard.state.pending_settlement.clone(),
        });
    } else {
        let local_id = format!("local-focus-{}", Uuid::new_v4().simple());
        let session = PomodoroEngine::new_local_session(
            local_id,
            subject,
            mode,
            planned_minutes,
            plan_id,
            now_ms,
        );
        guard.state.active_focus = Some(session);
        guard.state.focus_anchor_ms = now_ms;
        guard.state.focus_anchor_base_seconds = 0;
        guard.state.focus_is_local = true;
        guard.last_heartbeat_ms = now_ms;
        guard.state.last_mini_hover_ms = now_ms;
        guard.state.mini_collapsed = false;
        guard.state.view = if guard.state.settings.auto_mini_on_focus {
            AppView::FocusMini
        } else {
            AppView::FocusExpanded
        };
    }
}

fn abandon_active_focus(guard: &mut SharedRuntime, net_tx: &mpsc::Sender<NetRequest>) {
    if let Some(session) = guard.state.active_focus.take() {
        let is_local = guard.state.focus_is_local;
        let gen = guard.session_gen;
        guard.state.view = AppView::TodoList;
        if !is_local {
            if let Some(auth) = &guard.state.auth {
                let _ = net_tx.send(NetRequest::AbandonFocus {
                    gen,
                    server_url: guard.state.settings.server_url.clone(),
                    token: auth.token.clone(),
                    session_id: session.id,
                    subject: session.subject,
                    planned_minutes: session.planned_minutes,
                });
            }
        }
    }
}

fn apply_synced_focus_state(
    guard: &mut SharedRuntime,
    focus_state: FocusStateDto,
    pending_flush_ok: bool,
    now_ms: i64,
    net_tx: &mpsc::Sender<NetRequest>,
) {
    let store = guard.store.clone();
    guard.state.today_total_minutes = focus_state.today_total_minutes;
    if let Some(active) = focus_state.active {
        let taken = PomodoroEngine::takeover_remote_session(active, now_ms);
        if taken.immediately_completed {
            if guard.completed_session_ids.contains(&taken.session.id) {
                return;
            }
            if !pending_flush_ok || guard.state.pending_settlement.is_some() {
                // Do not clear an active break or double-settle while an older pending settlement failed
                if guard.state.break_state.is_none() {
                    guard.state.active_focus = Some(taken.session);
                    guard.state.focus_anchor_ms = taken.anchor_ms;
                    guard.state.focus_anchor_base_seconds = taken.anchor_base_seconds;
                    guard.state.focus_is_local = false;
                    if !matches!(guard.state.view, AppView::FocusExpanded | AppView::FocusMini) {
                        guard.state.view = if guard.state.settings.auto_mini_on_focus {
                            AppView::FocusMini
                        } else {
                            AppView::FocusExpanded
                        };
                    }
                }
                return;
            }
            // Safe new overtime completion -> clear any stale local break_state and settle
            guard.state.break_state = None;
            let _ = store.clear_break_state();
            let session = taken.session;
            guard.state.active_focus = None;
            guard.state.focus_is_local = false;
            trigger_natural_pomodoro_completion(guard, &session, now_ms, net_tx);
        } else {
            // Active running/paused server session takes precedence over any stale local break_state.json
            guard.state.break_state = None;
            let _ = store.clear_break_state();
            guard.state.active_focus = Some(taken.session);
            guard.state.focus_anchor_ms = taken.anchor_ms;
            guard.state.focus_anchor_base_seconds = taken.anchor_base_seconds;
            guard.state.focus_is_local = false;
            if !matches!(guard.state.view, AppView::FocusExpanded | AppView::FocusMini) {
                guard.state.view = if guard.state.settings.auto_mini_on_focus {
                    AppView::FocusMini
                } else {
                    AppView::FocusExpanded
                };
            }
        }
    } else if !guard.state.focus_is_local && guard.state.active_focus.is_some() {
        guard.state.active_focus = None;
        if matches!(guard.state.view, AppView::FocusExpanded | AppView::FocusMini) {
            guard.state.view = AppView::TodoList;
        }
    }
}

fn trigger_natural_pomodoro_completion(
    guard: &mut SharedRuntime,
    session: &FocusSessionDto,
    now_ms: i64,
    net_tx: &mpsc::Sender<NetRequest>,
) {
    if guard.completed_session_ids.contains(&session.id) {
        return;
    }
    if guard.completed_session_ids.len() >= 64 {
        guard.completed_session_ids.clear();
    }
    guard.completed_session_ids.insert(session.id.clone());

    let store = guard.store.clone();
    let state = &mut guard.state;
    sound::play_chime(state.settings.sound_enabled, ChimeKind::FocusComplete);

    let today = shanghai_today();
    let (br, cycle_res) = PomodoroBreakCycle::start_break_from_completion(
        format!("break-{}", Uuid::new_v4().simple()),
        state.settings.pomodoro_cycle_count,
        state.settings.pomodoro_cycle_date.as_deref(),
        &today,
        now_ms,
        session.subject.clone(),
        session.planned_minutes,
    );
    state.settings.pomodoro_cycle_count = cycle_res.next_stored_count;
    state.settings.pomodoro_cycle_date = Some(today);
    let _ = store.save_settings(&state.settings);

    state.break_state = Some(br.clone());
    let _ = store.save_break_state(&br);

    state.active_focus = None;
    state.dialog = DialogState::None;
    state.mini_collapsed = false;
    state.view = AppView::BreakView;

    if !state.focus_is_local {
        let gen = guard.session_gen;
        if let Some(auth) = &state.auth {
            let _ = net_tx.send(NetRequest::FinishFocus {
                gen,
                server_url: state.settings.server_url.clone(),
                token: auth.token.clone(),
                session_id: session.id.clone(),
                note: String::new(),
                is_natural_pomodoro: true,
                subject: session.subject.clone(),
                planned_minutes: session.planned_minutes,
            });
        }
    }

    if state.settings.notifications_enabled {
        show_toast(
            state,
            "完成一轮专注 ✨ 进入自动休息",
            ToastKind::Success,
            now_ms,
        );
        guard.pending_attention = true;
    }
}

fn spawn_background_ticker(
    ctx: egui::Context,
    event_proxy: EventLoopProxy<UserWakeEvent>,
    shared: Arc<Mutex<SharedRuntime>>,
    net_tx: mpsc::Sender<NetRequest>,
    _hwnd_raw: Arc<AtomicIsize>,
    stop_flag: Arc<AtomicBool>,
) {
    thread::spawn(move || {
        let mut last_second_bucket: i64 = 0;
        let mut last_pending_retry_ms: i64 = 0;

        while !stop_flag.load(Ordering::Relaxed) {
            thread::sleep(Duration::from_millis(250));
            let now_ms = Utc::now().timestamp_millis();
            let second_bucket = now_ms / 1000;
            let today = shanghai_today();
            let mut need_wake = false;

            {
                let mut guard = shared.lock().expect("shared lock");
                let store = guard.store.clone();
                let gen = guard.session_gen;

                // 1. Asia/Shanghai midnight rollover
                if guard.state.current_shanghai_date != today {
                    guard.state.current_shanghai_date = today.clone();
                    guard.state.settings.pomodoro_cycle_count = 0;
                    guard.state.settings.pomodoro_cycle_date = Some(today.clone());
                    let _ = store.save_settings(&guard.state.settings);
                    if let Some(auth) = &guard.state.auth {
                        let _ = net_tx.send(NetRequest::RefreshSync {
                            gen,
                            server_url: guard.state.settings.server_url.clone(),
                            token: auth.token.clone(),
                            pending: guard.state.pending_settlement.clone(),
                        });
                    }
                    need_wake = true;
                }

                // 2. Active Focus timer tick & 15s heartbeat & 00:00 natural completion
                if let Some(session) = guard.state.active_focus.clone() {
                    if session.status.is_running() {
                        let live_elapsed = PomodoroEngine::compute_live_elapsed_seconds(
                            &session,
                            now_ms,
                            guard.state.focus_anchor_ms,
                            guard.state.focus_anchor_base_seconds,
                        );
                        if PomodoroEngine::is_pomodoro_reached_zero(&session, live_elapsed) {
                            trigger_natural_pomodoro_completion(
                                &mut guard,
                                &session,
                                now_ms,
                                &net_tx,
                            );
                            need_wake = true;
                        } else if !guard.state.focus_is_local
                            && (now_ms - guard.last_heartbeat_ms)
                                >= PomodoroEngine::HEARTBEAT_INTERVAL_SECONDS * 1000
                        {
                            guard.last_heartbeat_ms = now_ms;
                            if let Some(auth) = &guard.state.auth {
                                let _ = net_tx.send(NetRequest::Heartbeat {
                                    gen,
                                    server_url: guard.state.settings.server_url.clone(),
                                    token: auth.token.clone(),
                                    session_id: session.id,
                                    action: "tick".to_string(),
                                });
                            }
                        }
                        if second_bucket != last_second_bucket && !guard.hidden_to_tray {
                            need_wake = true;
                        }
                    }
                }

                // 3. Active Break countdown tick
                if let Some(br) = guard.state.break_state.clone() {
                    if br.is_finished(now_ms) {
                        sound::play_chime(
                            guard.state.settings.sound_enabled,
                            ChimeKind::BreakComplete,
                        );
                        guard.state.break_state = None;
                        let _ = store.clear_break_state();
                        focus_view::set_break_compact(&ctx, false);
                        if guard.state.view == AppView::BreakView {
                            guard.state.view = AppView::TodoList;
                        }
                        guard.state.dialog = DialogState::None;
                        if guard.state.settings.notifications_enabled {
                            show_toast(
                                &mut guard.state,
                                "休息结束，可以开启下一轮专注啦",
                                ToastKind::Success,
                                now_ms,
                            );
                            guard.pending_attention = true;
                        }
                        need_wake = true;
                    } else if second_bucket != last_second_bucket && !guard.hidden_to_tray {
                        need_wake = true;
                    }
                }

                // 4. Periodic retry of pending_settlement every 30s when online
                if let (Some(auth), Some(pending)) = (
                    guard.state.auth.as_ref(),
                    guard.state.pending_settlement.clone(),
                ) {
                    if now_ms - last_pending_retry_ms >= 30_000 {
                        last_pending_retry_ms = now_ms;
                        let _ = net_tx.send(NetRequest::FlushPendingSettlement {
                            gen,
                            server_url: guard.state.settings.server_url.clone(),
                            token: auth.token.clone(),
                            pending,
                        });
                    }
                }
            }

            // 5. Poll system tray commands even while hidden in tray
            if let Some(cmd) = tray::poll_tray_action() {
                match cmd {
                    TrayCommand::ShowWindow => {
                        let _ = event_proxy.send_event(UserWakeEvent::ShowWindow);
                        continue;
                    }
                    TrayCommand::QuitApp => {
                        {
                            let mut guard = shared.lock().expect("shared lock");
                            guard.quit_requested = true;
                            guard.hidden_to_tray = false;
                        }
                        let _ = event_proxy.send_event(UserWakeEvent::Quit);
                        continue;
                    }
                }
            }

            last_second_bucket = second_bucket;
            if need_wake {
                let _ = event_proxy.send_event(UserWakeEvent::Wake);
            }
        }
    });
}

fn spawn_http_worker(
    event_proxy: EventLoopProxy<UserWakeEvent>,
) -> (mpsc::Sender<NetRequest>, mpsc::Receiver<NetResult>) {
    let (req_tx, req_rx) = mpsc::channel::<NetRequest>();
    let (res_tx, res_rx) = mpsc::channel::<NetResult>();

    thread::spawn(move || {
        while let Ok(req) = req_rx.recv() {
            let result = execute_net_request(req);
            let _ = res_tx.send(result);
            let _ = event_proxy.send_event(UserWakeEvent::Wake);
        }
    });

    (req_tx, res_rx)
}

fn flush_pending_on_worker(
    client: &ApiClient,
    token: &str,
    pending: Option<PendingFocusSettlement>,
) -> Result<bool, ApiError> {
    let Some(p) = pending else {
        return Ok(false);
    };
    let state = client.focus_state(token)?;
    let still_active = state
        .active
        .as_ref()
        .is_some_and(|s| s.id == p.session_id);
    if !still_active {
        return Ok(true);
    }
    match p.action {
        SettlementAction::Finish => {
            client.focus_finish(token, &p.session_id, &p.note)?;
        }
        SettlementAction::Abandon => {
            client.focus_abandon(token, &p.session_id)?;
        }
    }
    Ok(true)
}

fn upload_local_todos(
    client: &ApiClient,
    token: &str,
    local_todos: &[TodoItem],
    today: &str,
) -> Vec<String> {
    let mut uploaded = Vec::new();
    for item in local_todos {
        let req = CreatePlanRequest {
            title: clamp_todo_title(&item.title),
            category: item.category.clone(),
            scope: "personal".to_string(),
            target_minutes: if item.prefer_free_mode {
                0
            } else {
                item.target_minutes.clamp(5, 240)
            },
            timer_mode: if item.prefer_free_mode {
                Some("free".to_string())
            } else {
                None
            },
            due_date: if item.due_date.is_empty() {
                today.to_string()
            } else {
                item.due_date.clone()
            },
            note: item.note.replace("[free]", "").trim().to_string(),
        };
        let idem = Uuid::new_v4().to_string();
        if client.create_plan(token, &req, Some(&idem)).is_ok() {
            uploaded.push(item.id.clone());
        }
    }
    uploaded
}

fn execute_net_request(req: NetRequest) -> NetResult {
    match req {
        NetRequest::StartupSync {
            gen,
            server_url,
            token,
            pending,
        } => {
            let client = ApiClient::new(server_url);
            let had_pending = pending.is_some();
            let (cleared_pending, pending_flush_ok) = if had_pending {
                match flush_pending_on_worker(&client, &token, pending) {
                    Ok(cleared) => (cleared, true),
                    Err(_) => (false, false),
                }
            } else {
                (false, true)
            };
            let me = match client.me(&token) {
                Ok(m) => m,
                Err(e) if e.is_unauthorized() => {
                    return NetResult::Unauthorized {
                        gen,
                        detail: e.detail,
                    };
                }
                Err(e) => {
                    return NetResult::ActionError {
                        gen,
                        context: "启动同步失败".to_string(),
                        error: e,
                    };
                }
            };
            let plans = match client.list_plans(&token, None) {
                Ok(p) => ApiClient::merge_visible_plans(p),
                Err(e) if e.is_unauthorized() => {
                    return NetResult::Unauthorized {
                        gen,
                        detail: e.detail,
                    };
                }
                Err(e) => {
                    return NetResult::ActionError {
                        gen,
                        context: "拉取待办失败".to_string(),
                        error: e,
                    };
                }
            };
            let focus_state = match client.focus_state(&token) {
                Ok(f) => f,
                Err(e) if e.is_unauthorized() => {
                    return NetResult::Unauthorized {
                        gen,
                        detail: e.detail,
                    };
                }
                Err(e) => {
                    return NetResult::ActionError {
                        gen,
                        context: "同步专注状态失败".to_string(),
                        error: e,
                    };
                }
            };
            NetResult::StartupSynced {
                gen,
                me,
                plans,
                focus_state,
                cleared_pending,
                pending_flush_ok,
            }
        }
        NetRequest::Login {
            gen,
            server_url,
            username,
            password,
            local_todos,
        } => {
            let client = ApiClient::new(server_url);
            let session = match client.login(&username, &password) {
                Ok(s) => s,
                Err(e) => {
                    return NetResult::AuthFailed {
                        gen,
                        message: e.detail,
                    };
                }
            };
            let today = shanghai_today();
            let uploaded_local_ids =
                upload_local_todos(&client, &session.token, &local_todos, &today);
            let couple = client.me(&session.token).ok().and_then(|m| m.couple);
            let plans = client
                .list_plans(&session.token, None)
                .map(ApiClient::merge_visible_plans)
                .unwrap_or_default();
            let focus_state = client.focus_state(&session.token).unwrap_or(FocusStateDto {
                active: None,
                partner_active: None,
                today_sessions: Vec::new(),
                today_total_minutes: 0,
                partner_today_minutes: 0,
            });
            NetResult::AuthSucceeded {
                gen,
                session,
                couple,
                plans,
                focus_state,
                uploaded_local_ids,
                is_register: false,
            }
        }
        NetRequest::Register {
            gen,
            server_url,
            username,
            password,
            display_name,
            local_todos,
        } => {
            let client = ApiClient::new(server_url);
            let session = match client.register(&username, &password, &display_name, "🌱", "") {
                Ok(s) => s,
                Err(e) => {
                    return NetResult::AuthFailed {
                        gen,
                        message: e.detail,
                    };
                }
            };
            let today = shanghai_today();
            let uploaded_local_ids =
                upload_local_todos(&client, &session.token, &local_todos, &today);
            let couple = client.me(&session.token).ok().and_then(|m| m.couple);
            let plans = client
                .list_plans(&session.token, None)
                .map(ApiClient::merge_visible_plans)
                .unwrap_or_default();
            let focus_state = client.focus_state(&session.token).unwrap_or(FocusStateDto {
                active: None,
                partner_active: None,
                today_sessions: Vec::new(),
                today_total_minutes: 0,
                partner_today_minutes: 0,
            });
            NetResult::AuthSucceeded {
                gen,
                session,
                couple,
                plans,
                focus_state,
                uploaded_local_ids,
                is_register: true,
            }
        }
        NetRequest::Logout {
            gen,
            server_url,
            token,
        } => {
            let client = ApiClient::new(server_url);
            let _ = client.logout(&token);
            NetResult::TodoDeleted {
                gen,
                plan_id: String::new(),
            }
        }
        NetRequest::TestHealth { server_url } => {
            let client = ApiClient::new(server_url.clone());
            let result = client.healthz();
            NetResult::HealthChecked { server_url, result }
        }
        NetRequest::RefreshSync {
            gen,
            server_url,
            token,
            pending,
        } => {
            let client = ApiClient::new(server_url);
            let had_pending = pending.is_some();
            let (cleared_pending, pending_flush_ok) = if had_pending {
                match flush_pending_on_worker(&client, &token, pending) {
                    Ok(cleared) => (cleared, true),
                    Err(_) => (false, false),
                }
            } else {
                (false, true)
            };
            let plans = match client.list_plans(&token, None) {
                Ok(p) => ApiClient::merge_visible_plans(p),
                Err(e) if e.is_unauthorized() => {
                    return NetResult::Unauthorized {
                        gen,
                        detail: e.detail,
                    };
                }
                Err(e) => {
                    return NetResult::ActionError {
                        gen,
                        context: "刷新待办失败".to_string(),
                        error: e,
                    };
                }
            };
            let focus_state = match client.focus_state(&token) {
                Ok(f) => f,
                Err(e) if e.is_unauthorized() => {
                    return NetResult::Unauthorized {
                        gen,
                        detail: e.detail,
                    };
                }
                Err(e) => {
                    return NetResult::ActionError {
                        gen,
                        context: "刷新专注失败".to_string(),
                        error: e,
                    };
                }
            };
            NetResult::Refreshed {
                gen,
                plans,
                focus_state,
                cleared_pending,
                pending_flush_ok,
            }
        }
        NetRequest::CreateTodo {
            gen,
            server_url,
            token,
            req,
            idempotency_key,
        } => {
            let client = ApiClient::new(server_url);
            match client.create_plan(&token, &req, Some(&idempotency_key)) {
                Ok(task) => NetResult::TodoSaved {
                    gen,
                    task,
                    is_edit: false,
                },
                Err(e) if e.is_unauthorized() => NetResult::Unauthorized {
                    gen,
                    detail: e.detail,
                },
                Err(e) => NetResult::ActionError {
                    gen,
                    context: "创建待办失败".to_string(),
                    error: e,
                },
            }
        }
        NetRequest::UpdateTodo {
            gen,
            server_url,
            token,
            plan_id,
            patch,
        } => {
            let client = ApiClient::new(server_url);
            match client.update_plan(&token, &plan_id, &patch) {
                Ok(task) => NetResult::TodoSaved {
                    gen,
                    task,
                    is_edit: true,
                },
                Err(e) if e.is_unauthorized() => NetResult::Unauthorized {
                    gen,
                    detail: e.detail,
                },
                Err(e) => NetResult::ActionError {
                    gen,
                    context: "编辑待办失败".to_string(),
                    error: e,
                },
            }
        }
        NetRequest::ToggleTodo {
            gen,
            server_url,
            token,
            plan_id,
            completed,
            previous_completed,
        } => {
            let client = ApiClient::new(server_url);
            match client.toggle_plan(&token, &plan_id, Some(completed)) {
                Ok(resp) => NetResult::TodoToggled {
                    gen,
                    task: resp.task,
                    points_delta: resp.points_delta,
                    my_starlight_points: resp.my_starlight_points,
                },
                Err(e) if e.is_unauthorized() => NetResult::Unauthorized {
                    gen,
                    detail: e.detail,
                },
                Err(e) => NetResult::TodoToggleFailed {
                    gen,
                    plan_id,
                    previous_completed,
                    error: e,
                },
            }
        }
        NetRequest::DeleteTodo {
            gen,
            server_url,
            token,
            plan_id,
        } => {
            let client = ApiClient::new(server_url);
            match client.delete_plan(&token, &plan_id) {
                Ok(()) => NetResult::TodoDeleted { gen, plan_id },
                Err(e) if e.is_unauthorized() => NetResult::Unauthorized {
                    gen,
                    detail: e.detail,
                },
                Err(e) => NetResult::ActionError {
                    gen,
                    context: "删除待办失败".to_string(),
                    error: e,
                },
            }
        }
        NetRequest::StartFocus {
            gen,
            server_url,
            token,
            subject,
            mode,
            planned_minutes,
            plan_id,
            pending,
        } => {
            let client = ApiClient::new(server_url);
            let cleared_pending = flush_pending_on_worker(&client, &token, pending).unwrap_or(false);
            match client.focus_start(&token, &subject, mode, planned_minutes, plan_id.as_deref()) {
                Ok(session) => NetResult::FocusStarted {
                    gen,
                    session,
                    took_over_conflict: false,
                    cleared_pending,
                },
                Err(e) if e.is_unauthorized() => NetResult::Unauthorized {
                    gen,
                    detail: e.detail,
                },
                Err(e) if e.is_conflict() => match client.focus_state(&token) {
                    Ok(st) => {
                        if let Some(active) = st.active {
                            NetResult::FocusStarted {
                                gen,
                                session: active,
                                took_over_conflict: true,
                                cleared_pending,
                            }
                        } else {
                            NetResult::ActionError {
                                gen,
                                context: "开启专注冲突".to_string(),
                                error: e,
                            }
                        }
                    }
                    Err(st_err) => NetResult::ActionError {
                        gen,
                        context: "同步专注冲突失败".to_string(),
                        error: st_err,
                    },
                },
                Err(e) => NetResult::ActionError {
                    gen,
                    context: "开启专注失败".to_string(),
                    error: e,
                },
            }
        }
        NetRequest::Heartbeat {
            gen,
            server_url,
            token,
            session_id,
            action,
        } => {
            let client = ApiClient::new(server_url);
            match client.focus_heartbeat(&token, &session_id, &action) {
                Ok(session) => NetResult::HeartbeatSynced { gen, session },
                Err(e) if e.is_unauthorized() => NetResult::Unauthorized {
                    gen,
                    detail: e.detail,
                },
                Err(e) => NetResult::ActionError {
                    gen,
                    context: "同步专注心跳失败".to_string(),
                    error: e,
                },
            }
        }
        NetRequest::FinishFocus {
            gen,
            server_url,
            token,
            session_id,
            note,
            is_natural_pomodoro,
            subject,
            planned_minutes,
        } => {
            let client = ApiClient::new(server_url);
            match client.focus_finish(&token, &session_id, &note) {
                Ok(dto) => NetResult::FocusFinished {
                    gen,
                    session_id,
                    earned_points: dto.earned_points,
                    shared_points_earned: dto.shared_points_earned,
                    co_study_minutes: dto.co_study_minutes,
                    my_starlight_points: dto.my_starlight_points,
                    shared_starlight_points: dto.shared_starlight_points,
                    is_natural_pomodoro,
                    linked_plan: dto.linked_plan,
                },
                Err(e) if e.is_unauthorized() => NetResult::Unauthorized {
                    gen,
                    detail: e.detail,
                },
                Err(e) if e.is_network_or_5xx() => NetResult::PendingSettlementFailed {
                    gen,
                    pending: PendingFocusSettlement {
                        session_id,
                        action: SettlementAction::Finish,
                        note,
                        is_natural_pomodoro,
                        subject,
                        planned_minutes,
                    },
                    error: e,
                },
                Err(e) => NetResult::ActionError {
                    gen,
                    context: "结算专注失败".to_string(),
                    error: e,
                },
            }
        }
        NetRequest::AbandonFocus {
            gen,
            server_url,
            token,
            session_id,
            subject,
            planned_minutes,
        } => {
            let client = ApiClient::new(server_url);
            match client.focus_abandon(&token, &session_id) {
                Ok(_) => NetResult::FocusAbandoned { gen, session_id },
                Err(e) if e.is_unauthorized() => NetResult::Unauthorized {
                    gen,
                    detail: e.detail,
                },
                Err(e) if e.is_network_or_5xx() => NetResult::PendingSettlementFailed {
                    gen,
                    pending: PendingFocusSettlement {
                        session_id,
                        action: SettlementAction::Abandon,
                        note: String::new(),
                        is_natural_pomodoro: false,
                        subject,
                        planned_minutes,
                    },
                    error: e,
                },
                Err(e) => NetResult::ActionError {
                    gen,
                    context: "放弃专注失败".to_string(),
                    error: e,
                },
            }
        }
        NetRequest::FlushPendingSettlement {
            gen,
            server_url,
            token,
            pending,
        } => {
            let client = ApiClient::new(server_url);
            let sid = pending.session_id.clone();
            match flush_pending_on_worker(&client, &token, Some(pending.clone())) {
                Ok(_) => NetResult::PendingSettled {
                    gen,
                    session_id: sid,
                },
                Err(e) if e.is_unauthorized() => NetResult::Unauthorized {
                    gen,
                    detail: e.detail,
                },
                Err(e) => NetResult::PendingSettlementFailed {
                    gen,
                    pending,
                    error: e,
                },
            }
        }
    }
}

fn should_apply_window_resize(
    target_phys: (i32, i32),
    last_phys: (i32, i32),
    actual_phys: (i32, i32),
    retry_count: u8,
) -> bool {
    if target_phys != last_phys {
        return true;
    }
    let actual_matches =
        (actual_phys.0 - target_phys.0).abs() <= 1 && (actual_phys.1 - target_phys.1).abs() <= 1;
    !actual_matches && retry_count < 8
}

fn compute_clamped_window_pos(
    prev: (i32, i32, i32, i32),
    work_area: (i32, i32, i32, i32),
    target_w: i32,
    target_h: i32,
) -> (i32, i32) {
    let (prev_left, prev_top, prev_right, prev_bottom) = prev;
    let (rc_left, rc_top, rc_right, rc_bottom) = work_area;
    let edge_snap_px = 48;

    let near_right =
        (rc_right - prev_right).abs() <= edge_snap_px || prev_left + target_w > rc_right;
    let near_bottom =
        (rc_bottom - prev_bottom).abs() <= edge_snap_px || prev_top + target_h > rc_bottom;

    let desired_x = if near_right {
        prev_right - target_w
    } else {
        prev_left
    };
    let desired_y = if near_bottom {
        prev_bottom - target_h
    } else {
        prev_top
    };

    let max_x = (rc_right - target_w).max(rc_left);
    let max_y = (rc_bottom - target_h).max(rc_top);
    (desired_x.clamp(rc_left, max_x), desired_y.clamp(rc_top, max_y))
}

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let store = StorageStore::from_env().unwrap_or_else(|_| {
        let fallback = std::env::temp_dir().join("TwinStudyDesktop");
        StorageStore::with_dir(fallback)
    });
    let _ = std::fs::create_dir_all(store.root_dir());

    let single_instance_guard = match single_instance::acquire_or_notify(store.root_dir()) {
        AcquireOutcome::Primary(guard) => guard,
        AcquireOutcome::SecondaryNotified => return Ok(()),
    };

    let mut settings = store.load_settings();
    let today = shanghai_today();
    settings.pomodoro_cycle_count = PomodoroBreakCycle::normalized_count_for_date(
        settings.pomodoro_cycle_count,
        settings.pomodoro_cycle_date.as_deref(),
        &today,
    );
    settings.pomodoro_cycle_date = Some(today.clone());

    let auth = store.load_auth();
    let local_todos = store.load_local_todos();
    let geometry = store.load_geometry();
    let pending_settlement = store.load_pending_settlement();

    let now_ms = Utc::now().timestamp_millis();
    let mut break_state: Option<BreakState> = store.load_break_state();
    if let Some(br) = &break_state {
        if br.is_finished(now_ms) {
            break_state = None;
            let _ = store.clear_break_state();
        }
    }

    let initial_view = if break_state.is_some() {
        AppView::BreakView
    } else {
        AppView::TodoList
    };

    let mut state = DesktopState {
        settings: settings.clone(),
        auth: auth.clone(),
        couple: None,
        todos: if auth.is_none() {
            local_todos.clone()
        } else {
            Vec::new()
        },
        local_todos,
        break_state,
        pending_settlement,
        view: initial_view,
        server_url_draft: settings.server_url.clone(),
        geometry,
        current_shanghai_date: today,
        last_mini_hover_ms: now_ms,
        ..Default::default()
    };
    state.todos.sort_by(|a, b| {
        a.created_at
            .partial_cmp(&b.created_at)
            .unwrap_or(std::cmp::Ordering::Equal)
            .then_with(|| a.id.cmp(&b.id))
    });

    let shared = Arc::new(Mutex::new(SharedRuntime {
        state,
        store,
        last_heartbeat_ms: now_ms,
        hidden_to_tray: false,
        quit_requested: false,
        session_gen: 1,
        completed_session_ids: HashSet::new(),
        pending_attention: false,
    }));

    let event_loop = EventLoop::<UserWakeEvent>::with_user_event().build()?;
    let event_proxy = event_loop.create_proxy();

    let softbuffer_context = softbuffer::Context::new(event_loop.owned_display_handle())?;
    let egui_ctx = egui::Context::default();

    let repaint_proxy = event_proxy.clone();
    egui_ctx.set_request_repaint_callback(move |info| {
        let when = Instant::now() + info.delay;
        let _ = repaint_proxy.send_event(UserWakeEvent::RequestRepaint { when });
    });

    let (net_tx, res_rx) = spawn_http_worker(event_proxy.clone());

    let init_height = geometry.main_height.clamp(360.0, 760.0);
    let mut viewport = ViewportBuilder::default()
        .with_title(APP_WINDOW_TITLE)
        .with_app_id("com.twinstudy.desktop")
        .with_decorations(false)
        .with_transparent(false)
        .with_resizable(false)
        .with_maximize_button(false)
        .with_active(true)
        .with_inner_size(Vec2::new(ui::MAIN_CARD_WIDTH, init_height));

    if let Some(icon) = build_viewport_icon() {
        viewport = viewport.with_icon(Arc::new(icon));
    }
    if settings.always_on_top {
        viewport = viewport.with_window_level(egui::WindowLevel::AlwaysOnTop);
    }
    if let (Some(x), Some(y)) = (geometry.x, geometry.y) {
        if x.is_finite() && y.is_finite() {
            viewport = viewport.with_position([x, y]);
        }
    }

    let hwnd_raw = Arc::new(AtomicIsize::new(0));
    let stop_flag = Arc::new(AtomicBool::new(false));

    let mut app = TwinStudyApp::new(
        egui_ctx,
        softbuffer_context,
        viewport,
        event_proxy,
        shared,
        net_tx,
        res_rx,
        Arc::clone(&hwnd_raw),
        Arc::clone(&stop_flag),
        Some(single_instance_guard),
    );

    event_loop.run_app(&mut app)?;
    stop_flag.store(true, Ordering::Relaxed);
    Ok(())
}

#[cfg(test)]
mod tests {
    use std::collections::HashSet;
    use std::sync::mpsc;

    use twinstudy_desktop::models::{
        AppView, BreakState, DesktopState, FocusMode, FocusSessionDto, FocusStateDto,
        FocusStatus, PendingFocusSettlement, SettlementAction,
    };
    use twinstudy_desktop::storage::StorageStore;
    use uuid::Uuid;

    use super::{
        apply_synced_focus_state, compute_clamped_window_pos, should_apply_window_resize,
        SharedRuntime,
    };

    fn make_test_runtime(view: AppView, br: Option<BreakState>) -> (SharedRuntime, std::path::PathBuf) {
        let dir = std::env::temp_dir()
            .join(format!("twinstudy_main_test_{}", Uuid::new_v4().simple()));
        let store = StorageStore::with_dir(&dir);
        if let Some(b) = &br {
            store.save_break_state(b).expect("save break state");
        }
        let mut state = DesktopState::default();
        state.view = view;
        state.break_state = br;
        let runtime = SharedRuntime {
            state,
            store,
            last_heartbeat_ms: 0,
            hidden_to_tray: false,
            quit_requested: false,
            session_gen: 1,
            completed_session_ids: HashSet::new(),
            pending_attention: false,
        };
        (runtime, dir)
    }

    fn overtime_session(id: &str) -> FocusSessionDto {
        FocusSessionDto {
            id: id.to_string(),
            user_id: "u1".to_string(),
            couple_id: None,
            plan_id: None,
            subject: "高数".to_string(),
            mode: FocusMode::Pomodoro,
            planned_minutes: 25,
            status: FocusStatus::Running,
            started_at: 1_700_000_000.0,
            last_resumed_at: 1_700_000_000.0,
            accumulated_seconds: 1600,
            elapsed_seconds: 1600,
            ended_at: None,
            earned_points: 0,
            co_study_minutes: 0,
            shared_points_earned: 0,
            note: String::new(),
        }
    }

    fn sample_break() -> BreakState {
        BreakState {
            id: "brk-1".to_string(),
            total_seconds: 300,
            end_epoch_ms: 1_765_000_300_000,
            is_long_break: false,
            completed_round_in_cycle: 1,
            last_subject: "高数".to_string(),
            last_planned_minutes: 25,
        }
    }

    #[test]
    fn synced_overtime_already_completed_preserves_active_break_view() {
        let br = sample_break();
        let (mut runtime, dir) = make_test_runtime(AppView::BreakView, Some(br.clone()));
        runtime.completed_session_ids.insert("sess-done-1".to_string());

        let (tx, rx) = mpsc::channel();
        let focus_state = FocusStateDto {
            active: Some(overtime_session("sess-done-1")),
            partner_active: None,
            today_sessions: Vec::new(),
            today_total_minutes: 25,
            partner_today_minutes: 0,
        };

        apply_synced_focus_state(&mut runtime, focus_state, true, 1_765_000_050_000, &tx);

        assert_eq!(runtime.state.view, AppView::BreakView);
        assert_eq!(runtime.state.break_state, Some(br));
        assert!(runtime.state.active_focus.is_none());
        assert!(runtime.store.load_break_state().is_some());
        assert!(rx.try_recv().is_err());

        let _ = std::fs::remove_dir_all(dir);
    }

    #[test]
    fn synced_overtime_with_failed_pending_flush_preserves_break_and_never_strands_view() {
        // Case 1: Active BreakView with break_state=Some -> break_state is preserved untouched
        let br = sample_break();
        let (mut runtime, dir) = make_test_runtime(AppView::BreakView, Some(br.clone()));
        runtime.state.pending_settlement = Some(PendingFocusSettlement {
            session_id: "sess-old".to_string(),
            action: SettlementAction::Finish,
            note: String::new(),
            is_natural_pomodoro: true,
            subject: "高数".to_string(),
            planned_minutes: 25,
        });

        let (tx, _rx) = mpsc::channel();
        let focus_state = FocusStateDto {
            active: Some(overtime_session("sess-old")),
            partner_active: None,
            today_sessions: Vec::new(),
            today_total_minutes: 0,
            partner_today_minutes: 0,
        };

        apply_synced_focus_state(&mut runtime, focus_state.clone(), false, 1_765_000_050_000, &tx);

        assert_eq!(runtime.state.view, AppView::BreakView);
        assert_eq!(runtime.state.break_state, Some(br));
        assert!(runtime.store.load_break_state().is_some());
        let _ = std::fs::remove_dir_all(dir);

        // Case 2: No break_state yet, stranded in BreakView or TodoList -> transitions to FocusExpanded
        let (mut runtime2, dir2) = make_test_runtime(AppView::BreakView, None);
        runtime2.state.pending_settlement = Some(PendingFocusSettlement {
            session_id: "sess-old".to_string(),
            action: SettlementAction::Finish,
            note: String::new(),
            is_natural_pomodoro: true,
            subject: "高数".to_string(),
            planned_minutes: 25,
        });
        apply_synced_focus_state(&mut runtime2, focus_state, false, 1_765_000_050_000, &tx);
        assert_eq!(runtime2.state.view, AppView::FocusExpanded);
        assert!(runtime2.state.active_focus.is_some());
        let _ = std::fs::remove_dir_all(dir2);
    }

    #[test]
    fn workarea_clamp_anchors_right_bottom_edges_on_mini_expansion() {
        let rc = (0, 0, 1920, 1040);
        // Collapsed pill (172x76) docked near bottom-right corner
        let collapsed_rect = (1732, 948, 1904, 1024);

        // Expand to 332x92 -> right and bottom edges stay anchored without overflowing rcWork
        let (x, y) = compute_clamped_window_pos(collapsed_rect, rc, 332, 92);
        assert_eq!(x + 332, 1904);
        assert_eq!(y + 92, 1024);
        assert!(x >= rc.0 && x + 332 <= rc.2);
        assert!(y >= rc.1 && y + 92 <= rc.3);

        // Open dialog in mini mode (332x204) -> expands upward keeping bottom anchored
        let (dx, dy) = compute_clamped_window_pos((x, y, x + 332, y + 92), rc, 332, 204);
        assert_eq!(dx + 332, 1904);
        assert_eq!(dy + 204, 1024);
        assert!(dy >= rc.1);

        // Expand to main card (332x412) -> clamps cleanly inside rcWork
        let (mx, my) = compute_clamped_window_pos((dx, dy, dx + 332, dy + 204), rc, 332, 412);
        assert!(mx >= rc.0 && mx + 332 <= rc.2);
        assert!(my >= rc.1 && my + 412 <= rc.3);
    }

    #[test]
    fn resize_self_heals_when_actual_os_size_diverges_from_cached_target() {
        // FocusExpanded -> FocusMini: target changes (498x618 -> 498x138)
        assert!(should_apply_window_resize((498, 138), (498, 618), (498, 618), 0));
        // Even if last_phys was already updated to (498, 138), if actual OS window stayed (498, 618),
        // sync_window_properties MUST keep self-healing until actual matches target!
        assert!(should_apply_window_resize((498, 138), (498, 138), (498, 618), 0));
        assert!(should_apply_window_resize((498, 138), (498, 138), (498, 618), 3));
        // Once actual OS window matches target (within 1px rounding), no redundant resize fires
        assert!(!should_apply_window_resize((498, 138), (498, 138), (498, 138), 0));
        assert!(!should_apply_window_resize((498, 138), (498, 138), (498, 139), 0));
        // Retry budget prevents infinite loops if OS refuses a size
        assert!(!should_apply_window_resize((498, 138), (498, 138), (498, 618), 8));
    }
}
