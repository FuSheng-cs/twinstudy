use tray_icon::menu::{Menu, MenuEvent, MenuId, MenuItem};
use tray_icon::{Icon, MouseButton, MouseButtonState, TrayIcon, TrayIconBuilder, TrayIconEvent};

pub const TRAY_MENU_SHOW_ID: &str = "twinstudy_show";
pub const TRAY_MENU_QUIT_ID: &str = "twinstudy_quit";
pub const TRAY_ICON_SIZE: u32 = 32;
pub const WINDOW_ICON_SIZE: u32 = 48;

const EMBEDDED_ICO: &[u8] = include_bytes!("../assets/twinstudy.ico");

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TrayCommand {
    ShowWindow,
    QuitApp,
}

pub struct TrayController {
    _tray_icon: TrayIcon,
    show_id: MenuId,
    quit_id: MenuId,
}

impl TrayController {
    /// Creates the system tray icon and context menu on the UI/event-loop thread.
    pub fn new() -> Result<Self, String> {
        let icon = build_default_tray_icon()?;
        let menu = Menu::new();
        let show_item = MenuItem::with_id(TRAY_MENU_SHOW_ID, "显示主窗口", true, None);
        let quit_item = MenuItem::with_id(TRAY_MENU_QUIT_ID, "退出", true, None);
        let show_id = show_item.id().clone();
        let quit_id = quit_item.id().clone();

        menu.append(&show_item)
            .map_err(|e| format!("添加托盘菜单项失败: {e}"))?;
        menu.append(&quit_item)
            .map_err(|e| format!("添加托盘菜单项失败: {e}"))?;

        let tray_icon = TrayIconBuilder::new()
            .with_menu(Box::new(menu))
            .with_menu_on_left_click(false)
            .with_tooltip("双影共学 TwinStudy · Todo & 番茄钟")
            .with_icon(icon)
            .build()
            .map_err(|e| format!("创建系统托盘失败: {e}"))?;

        Ok(Self {
            _tray_icon: tray_icon,
            show_id,
            quit_id,
        })
    }

    pub fn update_tooltip(&self, tooltip: &str) {
        let _ = self._tray_icon.set_tooltip(Some(tooltip));
    }

    pub fn poll_action(&self) -> Option<TrayCommand> {
        if let Ok(event) = MenuEvent::receiver().try_recv() {
            if event.id == self.show_id {
                return Some(TrayCommand::ShowWindow);
            }
            if event.id == self.quit_id {
                return Some(TrayCommand::QuitApp);
            }
        }
        poll_tray_click_event()
    }
}

/// Polls pending tray menu and click events without needing a `TrayController` reference.
pub fn poll_tray_action() -> Option<TrayCommand> {
    if let Ok(event) = MenuEvent::receiver().try_recv() {
        if event.id.0 == TRAY_MENU_SHOW_ID {
            return Some(TrayCommand::ShowWindow);
        }
        if event.id.0 == TRAY_MENU_QUIT_ID {
            return Some(TrayCommand::QuitApp);
        }
    }
    poll_tray_click_event()
}

fn poll_tray_click_event() -> Option<TrayCommand> {
    while let Ok(event) = TrayIconEvent::receiver().try_recv() {
        match event {
            TrayIconEvent::Click {
                button: MouseButton::Left,
                button_state: MouseButtonState::Up,
                ..
            }
            | TrayIconEvent::DoubleClick {
                button: MouseButton::Left,
                ..
            } => {
                return Some(TrayCommand::ShowWindow);
            }
            _ => {}
        }
    }
    None
}

/// Decodes a matching 32-bit BGRA DIB entry from the embedded TwinStudy brand `.ico`.
fn decode_embedded_ico_rgba(size: u32) -> Option<Vec<u8>> {
    if EMBEDDED_ICO.len() < 6 {
        return None;
    }
    let count = u16::from_le_bytes([EMBEDDED_ICO[4], EMBEDDED_ICO[5]]) as usize;
    for idx in 0..count {
        let entry_off = 6 + idx * 16;
        if entry_off + 16 > EMBEDDED_ICO.len() {
            break;
        }
        let w = match EMBEDDED_ICO[entry_off] {
            0 => 256_u32,
            v => u32::from(v),
        };
        let h = match EMBEDDED_ICO[entry_off + 1] {
            0 => 256_u32,
            v => u32::from(v),
        };
        if w != size || h != size {
            continue;
        }
        let data_len = u32::from_le_bytes(
            EMBEDDED_ICO[entry_off + 8..entry_off + 12]
                .try_into()
                .ok()?,
        ) as usize;
        let data_off = u32::from_le_bytes(
            EMBEDDED_ICO[entry_off + 12..entry_off + 16]
                .try_into()
                .ok()?,
        ) as usize;
        if data_off + data_len > EMBEDDED_ICO.len() || data_len < 40 {
            continue;
        }
        let payload = &EMBEDDED_ICO[data_off..data_off + data_len];
        // Skip PNG-compressed frames; decode uncompressed 32-bit DIB directly
        if payload.starts_with(b"\x89PNG") {
            continue;
        }
        let header_size = u32::from_le_bytes(payload[0..4].try_into().ok()?) as usize;
        let bpp = u16::from_le_bytes(payload[14..16].try_into().ok()?);
        let pixel_bytes = (size * size * 4) as usize;
        if bpp != 32 || header_size + pixel_bytes > payload.len() {
            continue;
        }
        let src = &payload[header_size..header_size + pixel_bytes];
        let mut rgba = vec![0_u8; pixel_bytes];
        let row_stride = (size * 4) as usize;
        for y in 0..(size as usize) {
            // DIB rows are bottom-up, BGRA order
            let src_row = (size as usize - 1 - y) * row_stride;
            let dst_row = y * row_stride;
            for x in 0..(size as usize) {
                let s = src_row + x * 4;
                let d = dst_row + x * 4;
                rgba[d] = src[s + 2];
                rgba[d + 1] = src[s + 1];
                rgba[d + 2] = src[s];
                rgba[d + 3] = src[s + 3];
            }
        }
        return Some(rgba);
    }
    None
}

/// Generates an RGBA icon matching TwinStudy Warm (`#FAF7F2` / `#2F6F5E` / `#D96B52` / `#C98A2C`).
/// Prefers the exact multi-resolution embedded TwinStudy brand `.ico` frame for crisp consistency
/// across File Explorer, Taskbar, Alt+Tab, and System Tray.
pub fn generate_tray_rgba(size: u32) -> Vec<u8> {
    if let Some(decoded) = decode_embedded_ico_rgba(size) {
        return decoded;
    }
    let mut rgba = vec![0_u8; (size * size * 4) as usize];
    let bg = [0x2F_u8, 0x6F_u8, 0x5E_u8]; // #2F6F5E pine green
    let fg = [0xFA_u8, 0xF7_u8, 0xF2_u8]; // #FAF7F2 warm cream
    let coral = [0xD9_u8, 0x6B_u8, 0x52_u8]; // #D96B52 coral dot

    let s = size as f32;
    let center = (s - 1.0) * 0.5;
    let half = s * 0.44;
    let corner_r = s * 0.22;

    let ring_r = s * 0.25;
    let ring_thickness = (s * 0.065).max(1.5);

    for y in 0..size {
        for x in 0..size {
            let px = x as f32;
            let py = y as f32;

            // Signed distance to rounded square
            let dx = (px - center).abs() - (half - corner_r);
            let dy = (py - center).abs() - (half - corner_r);
            let outside_dist = dx.max(0.0).hypot(dy.max(0.0)) + dx.max(dy).min(0.0) - corner_r;
            let bg_alpha = (0.5 - outside_dist).clamp(0.0, 1.0);

            if bg_alpha <= 0.0 {
                continue;
            }

            let dist_c = (px - center).hypot(py - center);
            let ring_dist = (dist_c - ring_r).abs();
            let ring_cov = (1.0 - (ring_dist - ring_thickness * 0.5).clamp(0.0, 1.0)).clamp(0.0, 1.0);

            // Subtle clock hand / check accent inside the ring
            let hand_v = (px - center).abs() < 1.15 && py >= center - ring_r * 0.55 && py <= center + 0.8;
            let hand_h = (py - center).abs() < 1.15 && px >= center - 0.5 && px <= center + ring_r * 0.45;
            let hand_cov = if hand_v || hand_h { 0.95 } else { 0.0 };

            // Top-right warm coral tomato leaf/dot accent
            let dot_x = center + ring_r * 0.72;
            let dot_y = center - ring_r * 0.72;
            let dot_dist = (px - dot_x).hypot(py - dot_y);
            let dot_cov = (1.0 - (dot_dist - (s * 0.075)).clamp(0.0, 1.0)).clamp(0.0, 1.0);

            let mut r = bg[0] as f32;
            let mut g = bg[1] as f32;
            let mut b = bg[2] as f32;

            let cream_cov = ring_cov.max(hand_cov);
            if cream_cov > 0.0 {
                r = r * (1.0 - cream_cov) + fg[0] as f32 * cream_cov;
                g = g * (1.0 - cream_cov) + fg[1] as f32 * cream_cov;
                b = b * (1.0 - cream_cov) + fg[2] as f32 * cream_cov;
            }
            if dot_cov > 0.0 {
                r = r * (1.0 - dot_cov) + coral[0] as f32 * dot_cov;
                g = g * (1.0 - dot_cov) + coral[1] as f32 * dot_cov;
                b = b * (1.0 - dot_cov) + coral[2] as f32 * dot_cov;
            }

            let idx = ((y * size + x) * 4) as usize;
            rgba[idx] = r.round().clamp(0.0, 255.0) as u8;
            rgba[idx + 1] = g.round().clamp(0.0, 255.0) as u8;
            rgba[idx + 2] = b.round().clamp(0.0, 255.0) as u8;
            rgba[idx + 3] = (bg_alpha * 255.0).round().clamp(0.0, 255.0) as u8;
        }
    }

    rgba
}

pub fn build_default_tray_icon() -> Result<Icon, String> {
    let rgba = generate_tray_rgba(TRAY_ICON_SIZE);
    Icon::from_rgba(rgba, TRAY_ICON_SIZE, TRAY_ICON_SIZE)
        .map_err(|e| format!("构造托盘图标失败: {e}"))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn tray_rgba_has_expected_dimensions_and_colors() {
        let rgba = generate_tray_rgba(TRAY_ICON_SIZE);
        assert_eq!(rgba.len(), (TRAY_ICON_SIZE * TRAY_ICON_SIZE * 4) as usize);

        // Corner pixel should be transparent
        assert_eq!(rgba[3], 0);

        // Center pixel should be opaque (cream hand over pine green)
        let mid = ((TRAY_ICON_SIZE / 2 * TRAY_ICON_SIZE + TRAY_ICON_SIZE / 2) * 4) as usize;
        assert_eq!(rgba[mid + 3], 255);

        // Icon::from_rgba should succeed
        assert!(build_default_tray_icon().is_ok());
    }

    #[test]
    fn poll_tray_action_returns_none_when_idle() {
        assert_eq!(poll_tray_action(), None);
    }
}
