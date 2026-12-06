pub mod focus_view;
pub mod settings_view;
pub mod todo_view;

use std::cell::Cell;
use std::f32::consts::{FRAC_PI_2, PI, TAU};
use std::ops::RangeInclusive;

use egui::epaint::{Mesh, Vertex};
use egui::{
    self, Align, Align2, Color32, CornerRadius, FontFamily, FontId, Frame, Layout, Margin, Painter,
    Pos2, Rect, Response, Sense, Shape, Stroke, StrokeKind, Ui, Vec2,
};

use crate::models::{AppAction, AppView, DesktopState, DialogState, ThemePalette, ToastKind};
use crate::timer::PomodoroEngine;

pub const MAIN_CARD_WIDTH: f32 = 332.0;
pub const MAIN_CARD_HEIGHT: f32 = 412.0;
pub const MINI_EXPANDED_WIDTH: f32 = 332.0;
pub const MINI_EXPANDED_HEIGHT: f32 = 92.0;
pub const MINI_COLLAPSED_WIDTH: f32 = 172.0;
pub const MINI_COLLAPSED_HEIGHT: f32 = 76.0;
pub const MAIN_CORNER_RADIUS: f32 = 12.0;
pub const TITLEBAR_DRAG_HEIGHT: f32 = 32.0;

pub fn bold_font_family() -> FontFamily {
    FontFamily::Name("Bold".into())
}

pub fn clock_font_family() -> FontFamily {
    FontFamily::Name("Clock".into())
}

thread_local! {
    static ACTIVE_HAS_BOLD: Cell<bool> = const { Cell::new(false) };
    static ACTIVE_HAS_CLOCK: Cell<bool> = const { Cell::new(false) };
}

pub fn font_regular(size: f32) -> FontId {
    FontId::new(size, FontFamily::Proportional)
}

pub fn font_bold(size: f32) -> FontId {
    let family = if ACTIVE_HAS_BOLD.with(Cell::get) {
        bold_font_family()
    } else {
        FontFamily::Proportional
    };
    FontId::new(size, family)
}

pub fn font_clock(size: f32) -> FontId {
    let family = if ACTIVE_HAS_CLOCK.with(Cell::get) {
        clock_font_family()
    } else {
        FontFamily::Proportional
    };
    FontId::new(size, family)
}

pub fn bold_rich(text: impl Into<String>, size: f32, color: Color32) -> egui::RichText {
    egui::RichText::new(text).font(font_bold(size)).color(color)
}

/// Paints a crisp synthetic-semibold galley (`0.45px` subpixel horizontal reinforcement)
/// so CJK headings & primary buttons achieve refined Medium/Semibold weight with 0 MB extra RAM.
pub fn paint_semibold_galley(
    painter: &Painter,
    pos: Pos2,
    galley: std::sync::Arc<egui::Galley>,
    color: Color32,
) {
    let reinforce = Color32::from_rgba_unmultiplied(
        color.r(),
        color.g(),
        color.b(),
        ((f32::from(color.a())) * 0.62).round().clamp(0.0, 255.0) as u8,
    );
    painter.galley(Pos2::new(pos.x + 0.45, pos.y), std::sync::Arc::clone(&galley), reinforce);
    painter.galley(pos, galley, color);
}

/// Paints centered crisp synthetic-semibold text inside a rect/point.
pub fn paint_semibold_centered(
    painter: &Painter,
    center: Pos2,
    text: &str,
    size: f32,
    color: Color32,
) {
    let galley = painter.layout_no_wrap(text.to_string(), font_bold(size), color);
    let pos = Pos2::new(
        center.x - galley.size().x * 0.5,
        center.y - galley.size().y * 0.5,
    );
    paint_semibold_galley(painter, pos, galley, color);
}

/// Renders a non-selectable semibold label widget with crisp weight across all CJK font presets.
pub fn semibold_label(ui: &mut Ui, text: &str, size: f32, color: Color32) -> Response {
    let galley = ui
        .painter()
        .layout_no_wrap(text.to_string(), font_bold(size), color);
    let (rect, resp) = ui.allocate_exact_size(galley.size(), Sense::hover());
    paint_semibold_galley(ui.painter(), rect.min, galley, color);
    resp
}

pub fn regular_rich(text: impl Into<String>, size: f32, color: Color32) -> egui::RichText {
    egui::RichText::new(text)
        .font(font_regular(size))
        .color(color)
}

/// Refreshes per-thread font availability flags and ensures UI defaults
/// (non-selectable labels, floating scrollbars) are always active.
fn ensure_runtime_ui_defaults(ctx: &egui::Context) {
    let (has_bold, has_clock) = ctx.fonts_mut(|f| {
        let fams = f.families();
        (
            fams.contains(&bold_font_family()),
            fams.contains(&clock_font_family()),
        )
    });
    ACTIVE_HAS_BOLD.with(|c| c.set(has_bold));
    ACTIVE_HAS_CLOCK.with(|c| c.set(has_clock));

    let init_id = egui::Id::new("twinstudy_ui_defaults_initialized");
    let already_init: bool = ctx.data(|d| d.get_temp(init_id).unwrap_or(false));
    if !already_init {
        ctx.global_style_mut(|style| {
            style.interaction.selectable_labels = false;
            style.spacing.scroll = egui::style::ScrollStyle::floating();
            style.visuals.interact_cursor = Some(egui::CursorIcon::PointingHand);
        });
        if !has_bold || !has_clock {
            let mut defs = egui::FontDefinitions::default();
            let prop = defs
                .families
                .get(&FontFamily::Proportional)
                .cloned()
                .unwrap_or_default();
            defs.families
                .entry(bold_font_family())
                .or_insert_with(|| prop.clone());
            defs.families.entry(clock_font_family()).or_insert(prop);
            ctx.set_fonts(defs);
        }
        ctx.data_mut(|d| d.insert_temp(init_id, true));
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum VectorIcon {
    Search,
    Pin,
    PinFilled,
    Lock,
    Unlock,
    Gear,
    Refresh,
    Play,
    Pause,
    Stop,
    Expand,
    Collapse,
    Plus,
    Close,
    Check,
    Edit,
    Trash,
    Minimize,
    User,
    Clock,
    MoreDots,
}

/// Smoothly interpolates a boolean state respecting `animations_enabled`.
pub fn animate_flag(ctx: &egui::Context, id: egui::Id, active: bool, animations_enabled: bool) -> f32 {
    if !animations_enabled {
        return if active { 1.0 } else { 0.0 };
    }
    ctx.animate_bool_with_time(id, active, 0.16)
}

pub fn truncate_chars(text: &str, max_chars: usize) -> String {
    let trimmed = text.trim();
    if trimmed.chars().count() <= max_chars {
        return trimmed.to_string();
    }
    let keep = max_chars.saturating_sub(1);
    let mut out: String = trimmed.chars().take(keep).collect();
    out.push('…');
    out
}

/// Paints a true smooth linear vertical gradient with zero seam.
pub fn paint_vertical_gradient(
    painter: &Painter,
    rect: Rect,
    top_color: Color32,
    bottom_color: Color32,
) {
    let mut mesh = Mesh::default();
    let uv = egui::epaint::WHITE_UV;
    mesh.vertices.push(Vertex {
        pos: rect.left_top(),
        uv,
        color: top_color,
    });
    mesh.vertices.push(Vertex {
        pos: rect.right_top(),
        uv,
        color: top_color,
    });
    mesh.vertices.push(Vertex {
        pos: rect.right_bottom(),
        uv,
        color: bottom_color,
    });
    mesh.vertices.push(Vertex {
        pos: rect.left_bottom(),
        uv,
        color: bottom_color,
    });
    mesh.indices.extend_from_slice(&[0, 1, 2, 0, 2, 3]);
    painter.add(Shape::mesh(mesh));
}

/// Measures and paints crisp tabular-aligned clock numerals (`MM:SS` / `HH:MM:SS`)
/// with an optically centered subtle colon so digits never jitter horizontally.
pub fn paint_tabular_clock(
    ui: &mut Ui,
    text: &str,
    size: f32,
    color: Color32,
    align_center: bool,
) -> Rect {
    let digit_w = size * 0.57;
    let colon_w = size * 0.28;
    let total_w: f32 = text
        .chars()
        .map(|ch| if ch == ':' { colon_w } else { digit_w })
        .sum();
    let height = size * 1.08;

    let (rect, _) = ui.allocate_exact_size(Vec2::new(total_w, height), Sense::hover());
    let start_x = if align_center {
        rect.center().x - total_w * 0.5
    } else {
        rect.left()
    };
    let center_y = rect.center().y;
    let font = font_clock(size);
    let colon_color = Color32::from_rgba_unmultiplied(
        color.r(),
        color.g(),
        color.b(),
        ((f32::from(color.a())) * 0.60).round() as u8,
    );

    let mut x = start_x;
    let mut buf = [0u8; 4];
    for ch in text.chars() {
        let cell_w = if ch == ':' { colon_w } else { digit_w };
        let y_off = if ch == ':' { -size * 0.06 } else { 0.0 };
        let s = ch.encode_utf8(&mut buf);
        ui.painter().text(
            Pos2::new(x + cell_w * 0.5, center_y + y_off),
            Align2::CENTER_CENTER,
            s,
            font.clone(),
            if ch == ':' { colon_color } else { color },
        );
        x += cell_w;
    }
    rect
}

/// Auto-sized compact pill badge that strictly hugs its text content and never stretches full-width.
pub fn compact_pill(
    ui: &mut Ui,
    text: &str,
    font_size: f32,
    bold: bool,
    bg: Color32,
    stroke: Stroke,
    fg: Color32,
    pad_x: f32,
    pad_y: f32,
) -> Rect {
    let font = if bold {
        font_bold(font_size)
    } else {
        font_regular(font_size)
    };
    let galley = ui
        .painter()
        .layout_no_wrap(text.to_string(), font, fg);
    let size = Vec2::new(
        (galley.size().x + pad_x * 2.0).ceil(),
        (galley.size().y + pad_y * 2.0).ceil(),
    );
    let (rect, _) = ui.allocate_exact_size(size, Sense::hover());
    let radius = (size.y * 0.5).round().clamp(4.0, 20.0) as u8;
    ui.painter()
        .rect(rect, CornerRadius::same(radius), bg, stroke, StrokeKind::Inside);
    let text_pos = Pos2::new(
        rect.center().x - galley.size().x * 0.5,
        rect.center().y - galley.size().y * 0.5,
    );
    if bold {
        paint_semibold_galley(ui.painter(), text_pos, galley, fg);
    } else {
        ui.painter().galley(text_pos, galley, fg);
    }
    rect
}

/// Custom refined Win11 thin pill slider (replaces egui's chunky default gray slider).
pub fn designer_slider_f32(
    ui: &mut Ui,
    id_source: impl std::hash::Hash,
    value: &mut f32,
    range: RangeInclusive<f32>,
    step: f32,
    palette: &ThemePalette,
) -> Response {
    let width = ui.available_width().max(80.0);
    let height = 22.0;
    let (rect, mut resp) = ui.allocate_exact_size(Vec2::new(width, height), Sense::click_and_drag());
    let _id = ui.make_persistent_id(id_source);

    let min_v = *range.start();
    let max_v = *range.end();
    let span = (max_v - min_v).max(f32::EPSILON);

    let track_inset = 7.0;
    let track_left = rect.left() + track_inset;
    let track_right = rect.right() - track_inset;
    let track_w = (track_right - track_left).max(1.0);

    if resp.clicked() || resp.dragged() {
        if let Some(pos) = resp.interact_pointer_pos() {
            let t = ((pos.x - track_left) / track_w).clamp(0.0, 1.0);
            let mut next = min_v + t * span;
            if step > 0.0 {
                next = (next / step).round() * step;
            }
            next = next.clamp(min_v, max_v);
            if (next - *value).abs() > 1e-4 {
                *value = next;
                resp.mark_changed();
            }
        }
    }

    let t = ((*value - min_v) / span).clamp(0.0, 1.0);
    let cy = rect.center().y;
    let knob_x = track_left + t * track_w;

    // Background rail
    let rail_rect = Rect::from_min_max(
        Pos2::new(track_left, cy - 2.0),
        Pos2::new(track_right, cy + 2.0),
    );
    ui.painter()
        .rect_filled(rail_rect, CornerRadius::same(2), palette.pill_bg);

    // Active filled track
    if knob_x > track_left + 1.0 {
        let fill_rect = Rect::from_min_max(
            Pos2::new(track_left, cy - 2.0),
            Pos2::new(knob_x, cy + 2.0),
        );
        ui.painter()
            .rect_filled(fill_rect, CornerRadius::same(2), palette.button_bg);
    }

    // Soft hover halo + crisp thumb
    let active = resp.hovered() || resp.dragged();
    let knob_r = if resp.dragged() {
        7.5
    } else if active {
        7.0
    } else {
        6.2
    };
    if active {
        ui.painter().circle_filled(
            Pos2::new(knob_x, cy),
            knob_r + 3.0,
            palette.accent_text().gamma_multiply(0.18),
        );
    }
    ui.painter()
        .circle_filled(Pos2::new(knob_x, cy), knob_r, palette.button_text);
    ui.painter().circle_stroke(
        Pos2::new(knob_x, cy),
        knob_r,
        Stroke::new(1.8_f32, palette.accent_text()),
    );

    resp
}

pub fn paint_icon(
    painter: &Painter,
    rect: Rect,
    icon: VectorIcon,
    color: Color32,
    stroke_width: f32,
) {
    if matches!(icon, VectorIcon::Refresh) {
        paint_refresh_icon(painter, rect, color, stroke_width, 0.0);
        return;
    }

    let c = rect.center();
    let s = rect.width().min(rect.height()) * 0.5;
    let stroke = Stroke::new(stroke_width, color);

    match icon {
        VectorIcon::Search => {
            let r = s * 0.46;
            let lens_center = Pos2::new(c.x - s * 0.14, c.y - s * 0.14);
            painter.circle_stroke(lens_center, r, stroke);
            let dir = Vec2::new(0.707, 0.707);
            let start = lens_center + dir * r;
            let end = lens_center + dir * (r + s * 0.52);
            painter.line_segment([start, end], stroke);
        }
        VectorIcon::Pin | VectorIcon::PinFilled => {
            let filled = matches!(icon, VectorIcon::PinFilled);
            let head_top = Pos2::new(c.x - s * 0.28, c.y - s * 0.58);
            let head_right = Pos2::new(c.x + s * 0.28, c.y - s * 0.58);
            let neck_left = Pos2::new(c.x - s * 0.20, c.y - s * 0.14);
            let neck_right = Pos2::new(c.x + s * 0.20, c.y - s * 0.14);
            let brim_left = Pos2::new(c.x - s * 0.48, c.y + s * 0.14);
            let brim_right = Pos2::new(c.x + s * 0.48, c.y + s * 0.14);
            let body = vec![
                head_top,
                head_right,
                neck_right,
                brim_right,
                brim_left,
                neck_left,
            ];
            if filled {
                painter.add(Shape::convex_polygon(body, color, Stroke::NONE));
            } else {
                painter.add(Shape::closed_line(body, stroke));
            }
            painter.line_segment(
                [Pos2::new(c.x, c.y + s * 0.14), Pos2::new(c.x, c.y + s * 0.72)],
                stroke,
            );
        }
        VectorIcon::Lock | VectorIcon::Unlock => {
            let unlocked = matches!(icon, VectorIcon::Unlock);
            let body_rect = Rect::from_min_max(
                Pos2::new(c.x - s * 0.48, c.y - s * 0.06),
                Pos2::new(c.x + s * 0.48, c.y + s * 0.62),
            );
            painter.rect_stroke(
                body_rect,
                CornerRadius::same((s * 0.22).round().max(1.0) as u8),
                stroke,
                StrokeKind::Inside,
            );
            painter.circle_filled(Pos2::new(c.x, c.y + s * 0.28), (s * 0.11).max(1.1), color);

            let arch_r = s * 0.29;
            let arch_center = if unlocked {
                Pos2::new(c.x + s * 0.14, c.y - s * 0.34)
            } else {
                Pos2::new(c.x, c.y - s * 0.30)
            };
            let steps = 10;
            let mut pts = Vec::with_capacity(steps + 3);
            if !unlocked {
                pts.push(Pos2::new(arch_center.x - arch_r, c.y - s * 0.06));
            }
            for i in 0..=steps {
                let a = PI + (i as f32 / steps as f32) * PI;
                pts.push(Pos2::new(
                    arch_center.x + a.cos() * arch_r,
                    arch_center.y + a.sin() * arch_r,
                ));
            }
            pts.push(Pos2::new(arch_center.x + arch_r, c.y - s * 0.06));
            painter.add(Shape::line(pts, stroke));
        }
        VectorIcon::Gear => {
            let inner_r = s * 0.24;
            let outer_r = s * 0.50;
            let tooth_r = s * 0.70;
            painter.circle_stroke(c, inner_r, stroke);
            painter.circle_stroke(c, outer_r, stroke);
            for i in 0..8 {
                let a = (i as f32) * (TAU / 8.0);
                let p1 = Pos2::new(c.x + a.cos() * outer_r, c.y + a.sin() * outer_r);
                let p2 = Pos2::new(c.x + a.cos() * tooth_r, c.y + a.sin() * tooth_r);
                painter.line_segment([p1, p2], Stroke::new(stroke_width * 1.1, color));
            }
        }
        VectorIcon::Refresh => {}
        VectorIcon::Play => {
            let pts = vec![
                Pos2::new(c.x - s * 0.34, c.y - s * 0.52),
                Pos2::new(c.x + s * 0.54, c.y),
                Pos2::new(c.x - s * 0.34, c.y + s * 0.52),
            ];
            painter.add(Shape::convex_polygon(pts, color, Stroke::NONE));
        }
        VectorIcon::Pause => {
            let bar_w = (s * 0.30).max(2.2);
            let half_h = s * 0.52;
            let left = Rect::from_center_size(
                Pos2::new(c.x - s * 0.30, c.y),
                Vec2::new(bar_w, half_h * 2.0),
            );
            let right = Rect::from_center_size(
                Pos2::new(c.x + s * 0.30, c.y),
                Vec2::new(bar_w, half_h * 2.0),
            );
            painter.rect_filled(left, CornerRadius::same(1), color);
            painter.rect_filled(right, CornerRadius::same(1), color);
        }
        VectorIcon::Stop => {
            // Crisp rounded square stop glyph (never collapsing into a circle)
            let side = (s * 1.18).max(7.0);
            let box_rect = Rect::from_center_size(c, Vec2::splat(side));
            painter.rect_filled(box_rect, CornerRadius::same(2), color);
        }
        VectorIcon::Expand => {
            let d = s * 0.56;
            let tip = s * 0.34;
            let tr = Pos2::new(c.x + d, c.y - d);
            painter.line_segment([Pos2::new(c.x + s * 0.10, c.y - s * 0.10), tr], stroke);
            painter.line_segment([tr, Pos2::new(tr.x - tip, tr.y)], stroke);
            painter.line_segment([tr, Pos2::new(tr.x, tr.y + tip)], stroke);
            let bl = Pos2::new(c.x - d, c.y + d);
            painter.line_segment([Pos2::new(c.x - s * 0.10, c.y + s * 0.10), bl], stroke);
            painter.line_segment([bl, Pos2::new(bl.x + tip, bl.y)], stroke);
            painter.line_segment([bl, Pos2::new(bl.x, bl.y - tip)], stroke);
        }
        VectorIcon::Collapse => {
            let d = s * 0.62;
            let in_pt = s * 0.14;
            let tip = s * 0.32;
            let tr_tip = Pos2::new(c.x + in_pt, c.y - in_pt);
            painter.line_segment([Pos2::new(c.x + d, c.y - d), tr_tip], stroke);
            painter.line_segment([tr_tip, Pos2::new(tr_tip.x + tip, tr_tip.y)], stroke);
            painter.line_segment([tr_tip, Pos2::new(tr_tip.x, tr_tip.y - tip)], stroke);
            let bl_tip = Pos2::new(c.x - in_pt, c.y + in_pt);
            painter.line_segment([Pos2::new(c.x - d, c.y + d), bl_tip], stroke);
            painter.line_segment([bl_tip, Pos2::new(bl_tip.x - tip, bl_tip.y)], stroke);
            painter.line_segment([bl_tip, Pos2::new(bl_tip.x, bl_tip.y + tip)], stroke);
        }
        VectorIcon::Plus => {
            let r = s * 0.56;
            painter.line_segment([Pos2::new(c.x - r, c.y), Pos2::new(c.x + r, c.y)], stroke);
            painter.line_segment([Pos2::new(c.x, c.y - r), Pos2::new(c.x, c.y + r)], stroke);
        }
        VectorIcon::Close => {
            let r = s * 0.44;
            painter.line_segment(
                [Pos2::new(c.x - r, c.y - r), Pos2::new(c.x + r, c.y + r)],
                stroke,
            );
            painter.line_segment(
                [Pos2::new(c.x + r, c.y - r), Pos2::new(c.x - r, c.y + r)],
                stroke,
            );
        }
        VectorIcon::Check => {
            let p1 = Pos2::new(c.x - s * 0.48, c.y + s * 0.04);
            let p2 = Pos2::new(c.x - s * 0.12, c.y + s * 0.42);
            let p3 = Pos2::new(c.x + s * 0.52, c.y - s * 0.38);
            painter.add(Shape::line(vec![p1, p2, p3], stroke));
        }
        VectorIcon::Edit => {
            let tip = Pos2::new(c.x - s * 0.48, c.y + s * 0.48);
            let shaft_b = Pos2::new(c.x - s * 0.24, c.y + s * 0.44);
            let shaft_t = Pos2::new(c.x + s * 0.42, c.y - s * 0.22);
            let top_l = Pos2::new(c.x + s * 0.22, c.y - s * 0.42);
            let shaft_l = Pos2::new(c.x - s * 0.44, c.y + s * 0.24);
            painter.add(Shape::closed_line(
                vec![tip, shaft_b, shaft_t, top_l, shaft_l],
                stroke,
            ));
        }
        VectorIcon::Trash => {
            painter.line_segment(
                [
                    Pos2::new(c.x - s * 0.54, c.y - s * 0.34),
                    Pos2::new(c.x + s * 0.54, c.y - s * 0.34),
                ],
                stroke,
            );
            painter.line_segment(
                [
                    Pos2::new(c.x - s * 0.20, c.y - s * 0.54),
                    Pos2::new(c.x + s * 0.20, c.y - s * 0.54),
                ],
                stroke,
            );
            let bin = vec![
                Pos2::new(c.x - s * 0.40, c.y - s * 0.22),
                Pos2::new(c.x - s * 0.32, c.y + s * 0.56),
                Pos2::new(c.x + s * 0.32, c.y + s * 0.56),
                Pos2::new(c.x + s * 0.40, c.y - s * 0.22),
            ];
            painter.add(Shape::line(bin, stroke));
            painter.line_segment(
                [
                    Pos2::new(c.x - s * 0.14, c.y - s * 0.04),
                    Pos2::new(c.x - s * 0.12, c.y + s * 0.38),
                ],
                stroke,
            );
            painter.line_segment(
                [
                    Pos2::new(c.x + s * 0.14, c.y - s * 0.04),
                    Pos2::new(c.x + s * 0.12, c.y + s * 0.38),
                ],
                stroke,
            );
        }
        VectorIcon::Minimize => {
            painter.line_segment(
                [
                    Pos2::new(c.x - s * 0.44, c.y + s * 0.16),
                    Pos2::new(c.x + s * 0.44, c.y + s * 0.16),
                ],
                stroke,
            );
        }
        VectorIcon::User => {
            painter.circle_stroke(Pos2::new(c.x, c.y - s * 0.28), s * 0.26, stroke);
            let steps = 10;
            let mut pts = Vec::with_capacity(steps + 1);
            for i in 0..=steps {
                let a = PI + (i as f32 / steps as f32) * PI;
                pts.push(Pos2::new(
                    c.x + a.cos() * (s * 0.52),
                    c.y + s * 0.58 + a.sin() * (s * 0.42),
                ));
            }
            painter.add(Shape::line(pts, stroke));
        }
        VectorIcon::Clock => {
            let r = s * 0.66;
            painter.circle_stroke(c, r, stroke);
            painter.line_segment([c, Pos2::new(c.x, c.y - r * 0.52)], stroke);
            painter.line_segment([c, Pos2::new(c.x + r * 0.42, c.y + r * 0.18)], stroke);
        }
        VectorIcon::MoreDots => {
            let r = (s * 0.16).max(1.25);
            let dx = s * 0.48;
            painter.circle_filled(Pos2::new(c.x - dx, c.y), r, color);
            painter.circle_filled(c, r, color);
            painter.circle_filled(Pos2::new(c.x + dx, c.y), r, color);
        }
    }
}

pub fn paint_refresh_icon(
    painter: &Painter,
    rect: Rect,
    color: Color32,
    stroke_width: f32,
    angle_rad: f32,
) {
    let c = rect.center();
    let r = rect.width().min(rect.height()) * 0.34;
    let stroke = Stroke::new(stroke_width, color);

    for arc_idx in 0..2 {
        let base_a = angle_rad + (arc_idx as f32) * PI + 0.25;
        let span = PI * 0.70;
        let steps = 10;
        let mut pts = Vec::with_capacity(steps + 1);
        for i in 0..=steps {
            let a = base_a + (i as f32 / steps as f32) * span;
            pts.push(Pos2::new(c.x + a.cos() * r, c.y + a.sin() * r));
        }
        if let Some(&tip) = pts.last() {
            let end_a = base_a + span;
            let tangent = Vec2::new(-end_a.sin(), end_a.cos());
            let radial = Vec2::new(end_a.cos(), end_a.sin());
            let arrow_len = (r * 0.42).max(2.4);
            let wing1 = tip - tangent * arrow_len + radial * (arrow_len * 0.45);
            let wing2 = tip - tangent * arrow_len - radial * (arrow_len * 0.45);
            painter.add(Shape::line(pts, stroke));
            painter.line_segment([tip, wing1], stroke);
            painter.line_segment([tip, wing2], stroke);
        }
    }
}

#[allow(clippy::too_many_arguments)]
pub fn icon_button(
    ui: &mut Ui,
    id_source: impl std::hash::Hash,
    size: f32,
    icon: VectorIcon,
    color: Color32,
    hover_bg: Color32,
    active_bg: Option<Color32>,
    tooltip: &str,
) -> Response {
    let (rect, resp) = ui.allocate_exact_size(Vec2::splat(size), Sense::click());
    let _id = ui.make_persistent_id(id_source);
    if resp.hovered() || active_bg.is_some() {
        let bg = if resp.hovered() {
            hover_bg
        } else {
            active_bg.unwrap_or(Color32::TRANSPARENT)
        };
        ui.painter().circle_filled(rect.center(), size * 0.48, bg);
    }
    let icon_rect = rect.shrink(size * 0.23);
    paint_icon(ui.painter(), icon_rect, icon, color, 1.45);
    if !tooltip.is_empty() {
        resp.clone().on_hover_text(tooltip)
    } else {
        resp
    }
}

/// Renders a user avatar badge without ever showing missing-glyph `□` boxes.
pub fn paint_avatar_badge(
    ui: &mut Ui,
    size: f32,
    avatar_emoji: &str,
    display_name: &str,
    palette: &ThemePalette,
) {
    let (rect, _) = ui.allocate_exact_size(Vec2::splat(size), Sense::hover());
    let painter = ui.painter();
    painter.circle_filled(rect.center(), size * 0.48, palette.pill_bg);
    painter.circle_stroke(
        rect.center(),
        size * 0.48,
        Stroke::new(1.0_f32, palette.border),
    );

    let trimmed_emoji = avatar_emoji.trim();
    let emoji_font = font_regular(size * 0.52);
    let can_render_emoji = !trimmed_emoji.is_empty()
        && trimmed_emoji.chars().all(|c| !c.is_control())
        && ui.fonts_mut(|f| f.has_glyphs(&emoji_font, trimmed_emoji));

    if can_render_emoji {
        painter.text(
            rect.center(),
            Align2::CENTER_CENTER,
            trimmed_emoji,
            emoji_font,
            palette.text_primary,
        );
        return;
    }

    let initial: Option<String> = display_name
        .trim()
        .chars()
        .find(|c| !c.is_whitespace())
        .map(|c| c.to_uppercase().to_string());
    let initial_font = font_bold(size * 0.44);

    if let Some(ch) = initial {
        if ui.fonts_mut(|f| f.has_glyphs(&initial_font, &ch)) {
            painter.text(
                rect.center(),
                Align2::CENTER_CENTER,
                ch,
                initial_font,
                palette.button_bg,
            );
            return;
        }
    }

    paint_icon(
        painter,
        rect.shrink(size * 0.25),
        VectorIcon::User,
        palette.button_bg,
        1.5,
    );
}

pub fn rounded_card_frame(palette: &ThemePalette, fill: Color32, corner_radius: f32) -> Frame {
    Frame::NONE
        .fill(fill)
        .stroke(Stroke::new(1.0_f32, palette.border.gamma_multiply(0.85)))
        .corner_radius(CornerRadius::same(
            corner_radius.round().clamp(0.0, 255.0) as u8
        ))
}

pub fn primary_capsule_button(
    ui: &mut Ui,
    text: &str,
    palette: &ThemePalette,
    min_size: Vec2,
) -> Response {
    let galley = ui
        .painter()
        .layout_no_wrap(text.to_string(), font_bold(12.5), palette.button_text);
    let size = Vec2::new(
        min_size.x.max(galley.size().x + 24.0),
        min_size.y.max(30.0),
    );
    let (rect, resp) = ui.allocate_exact_size(size, Sense::click());
    let fill = if resp.is_pointer_button_down_on() || resp.hovered() {
        palette.button_pressed_bg
    } else {
        palette.button_bg
    };
    let radius = (size.y * 0.5).round().clamp(8.0, 22.0) as u8;
    ui.painter()
        .rect_filled(rect, CornerRadius::same(radius), fill);
    let pos = Pos2::new(
        rect.center().x - galley.size().x * 0.5,
        rect.center().y - galley.size().y * 0.5,
    );
    paint_semibold_galley(ui.painter(), pos, galley, palette.button_text);
    resp
}

pub fn secondary_capsule_button(
    ui: &mut Ui,
    text: &str,
    palette: &ThemePalette,
    min_size: Vec2,
) -> Response {
    let galley = ui
        .painter()
        .layout_no_wrap(text.to_string(), font_regular(12.0), palette.text_primary);
    let size = Vec2::new(
        min_size.x.max(galley.size().x + 22.0),
        min_size.y.max(28.0),
    );
    let (rect, resp) = ui.allocate_exact_size(size, Sense::click());
    let fill = if resp.hovered() {
        palette.border.gamma_multiply(0.75)
    } else {
        palette.pill_bg
    };
    let radius = (size.y * 0.5).round().clamp(8.0, 22.0) as u8;
    ui.painter().rect(
        rect,
        CornerRadius::same(radius),
        fill,
        Stroke::new(1.0_f32, palette.border.gamma_multiply(0.85)),
        StrokeKind::Inside,
    );
    let pos = Pos2::new(
        rect.center().x - galley.size().x * 0.5,
        rect.center().y - galley.size().y * 0.5,
    );
    ui.painter().galley(pos, galley, palette.text_primary);
    resp
}

/// Returns `true` only when a drag started on a background drag surface AND
/// the pointer press did not originate inside any interactive child control rect.
pub fn should_start_window_drag(
    ctx: &egui::Context,
    drag_resp: &Response,
    locked: bool,
    excluded_rects: &[Rect],
) -> bool {
    if locked || !drag_resp.drag_started() {
        return false;
    }
    if let Some(origin) = ctx.input(|i| i.pointer.press_origin()) {
        if excluded_rects.iter().any(|r| r.expand(2.0).contains(origin)) {
            return false;
        }
    }
    true
}

/// Top whisper-quiet minimal chrome bar (`32px` height): drag region,
/// clean ghost sync status pill, refresh icon, quick pin/lock/settings/minimize/close.
pub fn render_top_bar(
    ui: &mut Ui,
    ctx: &egui::Context,
    state: &DesktopState,
    palette: &ThemePalette,
    actions: &mut Vec<AppAction>,
    show_sync_pill: bool,
) {
    let bar_rect = ui
        .allocate_space(Vec2::new(ui.available_width(), TITLEBAR_DRAG_HEIGHT))
        .1;

    let drag_resp = ui.interact(bar_rect, ui.id().with("top_drag_zone"), Sense::drag());
    let mut interactive_rects: Vec<Rect> = Vec::with_capacity(8);

    let mut bar_ui = ui.new_child(
        egui::UiBuilder::new()
            .max_rect(bar_rect.shrink2(Vec2::new(10.0, 4.0)))
            .layout(Layout::left_to_right(Align::Center)),
    );
    bar_ui.spacing_mut().item_spacing.x = 4.0;

    if show_sync_pill {
        let (dot_color, pill_label) = match &state.auth {
            Some(session) => {
                let name = if session.user.display_name.trim().is_empty() {
                    &session.user.username
                } else {
                    &session.user.display_name
                };
                (
                    palette.success,
                    format!("已同步 · {}", truncate_chars(name, 6)),
                )
            }
            None => (palette.text_secondary.gamma_multiply(0.75), "本地 · 登录".to_string()),
        };

        // Custom-measured ghost status pill (generous internal padding, zero text clipping)
        let galley = bar_ui.painter().layout_no_wrap(
            pill_label,
            font_regular(11.0),
            palette.text_secondary,
        );
        let pill_size = Vec2::new((galley.size().x + 26.0).ceil(), 22.0);
        let (pill_rect, pill_resp) = bar_ui.allocate_exact_size(pill_size, Sense::click());
        interactive_rects.push(pill_rect);
        let pill_bg = if pill_resp.hovered() {
            palette.card_bg
        } else {
            palette.card_bg.gamma_multiply(0.65)
        };
        let pill_stroke = if pill_resp.hovered() {
            Stroke::new(1.0_f32, palette.border)
        } else {
            Stroke::new(1.0_f32, palette.border.gamma_multiply(0.65))
        };
        bar_ui.painter().rect(
            pill_rect,
            CornerRadius::same(11),
            pill_bg,
            pill_stroke,
            StrokeKind::Inside,
        );
        let dot_pos = Pos2::new(pill_rect.left() + 9.0, pill_rect.center().y);
        bar_ui.painter().circle_filled(dot_pos, 3.0, dot_color);
        let text_pos = Pos2::new(
            pill_rect.left() + 17.0,
            pill_rect.center().y - galley.size().y * 0.5,
        );
        bar_ui.painter().galley(
            text_pos,
            galley,
            if pill_resp.hovered() {
                palette.text_primary
            } else {
                palette.text_secondary
            },
        );
        if pill_resp.on_hover_text("账户与服务端同步设置").clicked() {
            actions.push(AppAction::OpenAuthPanel(true));
        }

        // Subtle refresh button with smooth spin when syncing
        let (refresh_rect, refresh_resp) =
            bar_ui.allocate_exact_size(Vec2::splat(22.0), Sense::click());
        interactive_rects.push(refresh_rect);
        if refresh_resp.hovered() {
            bar_ui
                .painter()
                .circle_filled(refresh_rect.center(), 10.5, palette.pill_bg);
        }
        let spin_angle = if state.busy_flags.syncing && state.settings.animations_enabled {
            ctx.request_repaint();
            (ctx.input(|i| i.time) as f32 * 5.0) % TAU
        } else {
            0.0
        };
        paint_refresh_icon(
            bar_ui.painter(),
            refresh_rect.shrink(4.5),
            if state.busy_flags.syncing {
                palette.button_bg
            } else if refresh_resp.hovered() {
                palette.text_primary
            } else {
                palette.text_secondary.gamma_multiply(0.8)
            },
            1.35,
            spin_angle,
        );
        if refresh_resp
            .on_hover_text("刷新待办与专注状态")
            .clicked()
        {
            actions.push(AppAction::RefreshSync);
        }
    }

    let muted_icon = palette.text_secondary.gamma_multiply(0.82);

    // Right-aligned low-presence window controls
    bar_ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
        ui.spacing_mut().item_spacing.x = 2.0;

        let close_resp = icon_button(
            ui,
            "top_close",
            22.0,
            VectorIcon::Close,
            muted_icon,
            palette.danger.gamma_multiply(0.15),
            None,
            if state.settings.close_to_tray {
                "隐藏到托盘"
            } else {
                "退出"
            },
        );
        interactive_rects.push(close_resp.rect);
        if close_resp.clicked() {
            if state.settings.close_to_tray {
                actions.push(AppAction::HideToTray);
            } else {
                actions.push(AppAction::QuitApp);
            }
        }

        let min_resp = icon_button(
            ui,
            "top_min",
            22.0,
            VectorIcon::Minimize,
            muted_icon,
            palette.pill_bg,
            None,
            "最小化到系统托盘",
        );
        interactive_rects.push(min_resp.rect);
        if min_resp.clicked() {
            actions.push(AppAction::HideToTray);
        }

        let settings_active = state.settings_open || state.auth_panel_open;
        let gear_resp = icon_button(
            ui,
            "top_settings",
            22.0,
            VectorIcon::Gear,
            if settings_active {
                palette.accent_text()
            } else {
                muted_icon
            },
            palette.pill_bg,
            settings_active.then_some(palette.accent_text().gamma_multiply(0.14)),
            "设置与账户同步",
        );
        interactive_rects.push(gear_resp.rect);
        if gear_resp.clicked() {
            actions.push(AppAction::OpenSettings(!state.settings_open));
        }

        let lock_icon = if state.settings.locked {
            VectorIcon::Lock
        } else {
            VectorIcon::Unlock
        };
        let lock_resp = icon_button(
            ui,
            "top_lock",
            22.0,
            lock_icon,
            if state.settings.locked {
                palette.amber
            } else {
                muted_icon
            },
            palette.pill_bg,
            state.settings.locked.then_some(palette.amber.gamma_multiply(0.14)),
            if state.settings.locked {
                "已锁定位置与防误删（点击解锁）"
            } else {
                "锁定窗口位置与待办"
            },
        );
        interactive_rects.push(lock_resp.rect);
        if lock_resp.clicked() {
            actions.push(AppAction::ToggleLocked);
        }

        let pin_icon = if state.settings.always_on_top {
            VectorIcon::PinFilled
        } else {
            VectorIcon::Pin
        };
        let pin_resp = icon_button(
            ui,
            "top_pin",
            22.0,
            pin_icon,
            if state.settings.always_on_top {
                palette.accent_text()
            } else {
                muted_icon
            },
            palette.pill_bg,
            state
                .settings
                .always_on_top
                .then_some(palette.accent_text().gamma_multiply(0.15)),
            if state.settings.always_on_top {
                "取消置顶"
            } else {
                "窗口置顶"
            },
        );
        interactive_rects.push(pin_resp.rect);
        if pin_resp.clicked() {
            actions.push(AppAction::ToggleAlwaysOnTop);
        }
    });

    if should_start_window_drag(ctx, &drag_resp, state.settings.locked, &interactive_rects) {
        ctx.send_viewport_cmd(egui::ViewportCommand::StartDrag);
    }
}

/// Draggable top header for Settings / Auth drawers so the window can ALWAYS be moved.
pub fn render_drawer_drag_header(
    ui: &mut Ui,
    ctx: &egui::Context,
    state: &DesktopState,
    palette: &ThemePalette,
    title: &str,
    close_id: &str,
    on_close: impl FnOnce(),
) {
    let bar_rect = ui
        .allocate_space(Vec2::new(ui.available_width(), 38.0))
        .1;

    let drag_resp = ui.interact(
        bar_rect,
        ui.id().with(("drawer_drag", close_id)),
        Sense::drag(),
    );
    let mut excluded = Vec::with_capacity(1);

    let mut header_ui = ui.new_child(
        egui::UiBuilder::new()
            .max_rect(bar_rect.shrink2(Vec2::new(14.0, 6.0)))
            .layout(Layout::left_to_right(Align::Center)),
    );
    semibold_label(&mut header_ui, title, 15.5, palette.text_primary);
    header_ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
        let close_resp = icon_button(
            ui,
            close_id,
            24.0,
            VectorIcon::Close,
            palette.text_secondary,
            palette.pill_bg,
            None,
            "返回主界面 (Esc)",
        );
        excluded.push(close_resp.rect);
        if close_resp.clicked() {
            on_close();
        }
    });

    if should_start_window_drag(ctx, &drag_resp, state.settings.locked, &excluded) {
        ctx.send_viewport_cmd(egui::ViewportCommand::StartDrag);
    }
}

/// Renders an inline compact toast banner if active.
pub fn render_toast_banner(ui: &mut Ui, state: &DesktopState, palette: &ThemePalette) {
    let Some(toast) = &state.toast else {
        return;
    };
    let (bg, fg) = match toast.kind {
        ToastKind::Info => (palette.pill_bg, palette.text_primary),
        ToastKind::Success => (palette.success.gamma_multiply(0.12), palette.success),
        ToastKind::Warning => (palette.amber.gamma_multiply(0.14), palette.amber),
        ToastKind::Error => (palette.danger.gamma_multiply(0.13), palette.danger),
    };
    Frame::NONE
        .fill(bg)
        .stroke(Stroke::new(1.0_f32, fg.gamma_multiply(0.28)))
        .corner_radius(CornerRadius::same(10))
        .inner_margin(Margin::symmetric(10, 5))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            ui.label(regular_rich(&toast.text, 11.5, fg));
        });
}

/// Renders pending settlement retry strip when offline/5xx occurred during focus settlement.
pub fn render_pending_settlement_bar(
    ui: &mut Ui,
    state: &DesktopState,
    palette: &ThemePalette,
    actions: &mut Vec<AppAction>,
) {
    let Some(pending) = &state.pending_settlement else {
        return;
    };
    Frame::NONE
        .fill(palette.amber.gamma_multiply(0.13))
        .stroke(Stroke::new(1.0_f32, palette.amber.gamma_multiply(0.35)))
        .corner_radius(CornerRadius::same(10))
        .inner_margin(Margin::symmetric(8, 5))
        .show(ui, |ui| {
            ui.horizontal(|ui| {
                ui.label(regular_rich(
                    format!("待同步专注 · {}", truncate_chars(&pending.subject, 9)),
                    11.0,
                    palette.text_primary,
                ));
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    let (rect, resp) = ui.allocate_exact_size(Vec2::new(56.0, 20.0), Sense::click());
                    ui.painter()
                        .rect_filled(rect, CornerRadius::same(10), palette.amber);
                    ui.painter().text(
                        rect.center(),
                        Align2::CENTER_CENTER,
                        "重试同步",
                        font_bold(10.5),
                        palette.button_text,
                    );
                    if resp.clicked() {
                        actions.push(AppAction::RetryPendingSettlement);
                    }
                });
            });
        });
}

/// Renders the full root window content (background, smooth top wash, active view,
/// draggable settings/auth drawers, and modal dialogs).
#[allow(deprecated)]
pub fn render_app_contents(
    ctx: &egui::Context,
    state: &mut DesktopState,
    now_ms: i64,
    actions: &mut Vec<AppAction>,
) {
    ensure_runtime_ui_defaults(ctx);

    let palette = state.settings.theme_id.palette();
    let is_break_view =
        state.view == AppView::BreakView && !state.settings_open && !state.auth_panel_open;
    let bg_color = if is_break_view {
        palette.break_bg
    } else {
        palette.canvas_bg
    };

    // Global Escape shortcut for crisp desktop ergonomics
    if ctx.input(|i| i.key_pressed(egui::Key::Escape)) {
        if state.dialog != DialogState::None {
            actions.push(AppAction::DismissDialog);
        } else if state.settings_open || state.auth_panel_open {
            actions.push(AppAction::OpenSettings(false));
            actions.push(AppAction::OpenAuthPanel(false));
        } else if state.view == AppView::AddTodo {
            actions.push(AppAction::CancelTodoEditor);
        } else if state.search_open {
            state.search_open = false;
            state.search_query.clear();
        }
    }

    // Native Win11 DWM handles anti-aliased rounded corners & subtle border;
    // fill the full framebuffer cleanly with zero corner black-fringe artifacts.
    let frame = Frame::NONE
        .fill(bg_color)
        .stroke(Stroke::NONE)
        .corner_radius(CornerRadius::ZERO);

    egui::CentralPanel::default().frame(frame).show(ctx, |ui| {
        let full_rect = ui.max_rect();

        // Seamless smooth vertical gradient wash at top (zero horizontal cut seam)
        if state.view != AppView::FocusMini {
            let wash_h = 104.0_f32.min(full_rect.height());
            let wash_rect = Rect::from_min_size(full_rect.min, Vec2::new(full_rect.width(), wash_h));
            if is_break_view {
                let warm_top = if palette.is_dark() {
                    Color32::from_rgb(
                        palette.break_bg.r().saturating_add(12),
                        palette.break_bg.g().saturating_add(9),
                        palette.break_bg.b().saturating_add(5),
                    )
                } else {
                    Color32::from_rgb(
                        palette.break_bg.r().saturating_sub(4),
                        palette.break_bg.g().saturating_sub(9),
                        palette.break_bg.b().saturating_sub(16),
                    )
                };
                paint_vertical_gradient(ui.painter(), wash_rect, warm_top, palette.break_bg);
            } else {
                paint_vertical_gradient(
                    ui.painter(),
                    wash_rect,
                    palette.header_gradient_top,
                    palette.canvas_bg,
                );
            }
        }

        if state.settings_open {
            settings_view::render_settings_drawer(ui, ctx, state, actions);
        } else if state.auth_panel_open {
            render_drawer_drag_header(
                ui,
                ctx,
                state,
                &palette,
                "账户同步",
                "close_auth_drawer_header",
                || actions.push(AppAction::OpenAuthPanel(false)),
            );
            Frame::NONE
                .inner_margin(Margin::symmetric(14, 4))
                .show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    egui::ScrollArea::vertical()
                        .id_salt("auth_only_scroll")
                        .auto_shrink([false, false])
                        .show(ui, |ui| {
                            settings_view::render_auth_panel(ui, ctx, state, actions);
                        });
                });
        } else {
            match state.view {
                AppView::TodoList | AppView::AddTodo => {
                    todo_view::render_todo_view(ui, ctx, state, actions);
                }
                AppView::FocusExpanded | AppView::FocusMini => {
                    focus_view::render_focus_view(ui, ctx, state, now_ms, actions);
                }
                AppView::BreakView => {
                    focus_view::render_break_view(ui, ctx, state, now_ms, actions);
                }
            }
        }
    });

    render_dialog_overlay_at(ctx, state, &palette, now_ms, actions);
}

/// Renders active confirmation dialogs (backward-compatible signature).
pub fn render_dialog_overlay(
    ctx: &egui::Context,
    state: &DesktopState,
    palette: &ThemePalette,
    actions: &mut Vec<AppAction>,
) {
    let now_ms = chrono::Utc::now().timestamp_millis();
    render_dialog_overlay_at(ctx, state, palette, now_ms, actions);
}

/// Renders active confirmation dialogs with explicit timestamp for live `<60s` warning checks.
pub fn render_dialog_overlay_at(
    ctx: &egui::Context,
    state: &DesktopState,
    palette: &ThemePalette,
    now_ms: i64,
    actions: &mut Vec<AppAction>,
) {
    if matches!(state.dialog, DialogState::None) {
        return;
    }

    let screen_rect = ctx.content_rect();
    egui::Area::new(egui::Id::new("twinstudy_dialog_backdrop"))
        .order(egui::Order::Middle)
        .fixed_pos(screen_rect.min)
        .show(ctx, |ui| {
            ui.allocate_rect(screen_rect, Sense::click());
            ui.painter().rect_filled(
                screen_rect,
                CornerRadius::ZERO,
                Color32::from_black_alpha(if palette.is_dark() { 145 } else { 78 }),
            );
        });

    let dialog_w = (screen_rect.width() - 28.0).clamp(184.0, 292.0);
    egui::Window::new("twinstudy_dialog_modal")
        .order(egui::Order::Foreground)
        .fade_in(false)
        .title_bar(false)
        .resizable(false)
        .collapsible(false)
        .anchor(Align2::CENTER_CENTER, Vec2::ZERO)
        .fixed_size(Vec2::new(dialog_w, 0.0))
        .frame(
            Frame::NONE
                .fill(palette.card_bg)
                .stroke(Stroke::new(1.0_f32, palette.border))
                .corner_radius(CornerRadius::same(16))
                .inner_margin(Margin::same(16))
                .shadow(egui::Shadow {
                    offset: [0, 6],
                    blur: 18,
                    spread: 0,
                    color: Color32::from_black_alpha(38),
                }),
        )
        .show(ctx, |ui| match &state.dialog {
            DialogState::DeleteTodoConfirm { id, title } => {
                semibold_label(ui, "删除待办", 14.5, palette.text_primary);
                ui.add_space(5.0);
                ui.label(regular_rich(
                    format!("确认删除「{}」吗？删除后无法恢复。", truncate_chars(title, 16)),
                    12.0,
                    palette.text_secondary,
                ));
                ui.add_space(14.0);
                ui.horizontal(|ui| {
                    if secondary_capsule_button(ui, "取消", palette, Vec2::new(82.0, 30.0))
                        .clicked()
                    {
                        actions.push(AppAction::DismissDialog);
                    }
                    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                        let (rect, resp) =
                            ui.allocate_exact_size(Vec2::new(92.0, 30.0), Sense::click());
                        let fill = if resp.hovered() {
                            palette.danger.gamma_multiply(0.88)
                        } else {
                            palette.danger
                        };
                        ui.painter()
                            .rect_filled(rect, CornerRadius::same(15), fill);
                        ui.painter().text(
                            rect.center(),
                            Align2::CENTER_CENTER,
                            "确认删除",
                            font_bold(12.0),
                            Color32::WHITE,
                        );
                        if resp.clicked() {
                            actions.push(AppAction::ConfirmDeleteTodo { id: id.clone() });
                        }
                    });
                });
            }
            DialogState::StopPomodoroConfirm => {
                let under_one_min = state.active_focus.as_ref().is_some_and(|s| {
                    let elapsed = PomodoroEngine::compute_live_elapsed_seconds(
                        s,
                        now_ms,
                        state.focus_anchor_ms,
                        state.focus_anchor_base_seconds,
                    );
                    PomodoroEngine::is_under_one_minute(elapsed)
                });

                semibold_label(ui, "结束本次专注？", 14.5, palette.text_primary);
                if under_one_min {
                    ui.add_space(4.0);
                    ui.label(regular_rich(
                        "当前不足 1 分钟，提前完成不计入今日统计时长",
                        11.5,
                        palette.amber,
                    ));
                }
                ui.add_space(12.0);
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 6.0;
                    let btn_w = ((ui.available_width() - 12.0) / 3.0).clamp(64.0, 86.0);
                    if secondary_capsule_button(ui, "放弃计时", palette, Vec2::new(btn_w, 30.0))
                        .clicked()
                    {
                        actions.push(AppAction::RequestAbandonFocus);
                    }
                    if secondary_capsule_button(ui, "提前完成", palette, Vec2::new(btn_w, 30.0))
                        .clicked()
                    {
                        actions.push(AppAction::ConfirmFinishFocusEarly);
                    }
                    if primary_capsule_button(ui, "继续计时", palette, Vec2::new(btn_w, 30.0))
                        .clicked()
                    {
                        actions.push(AppAction::DismissDialog);
                    }
                });
            }
            DialogState::StopFreeConfirm => {
                let under_one_min = state.active_focus.as_ref().is_some_and(|s| {
                    let elapsed = PomodoroEngine::compute_live_elapsed_seconds(
                        s,
                        now_ms,
                        state.focus_anchor_ms,
                        state.focus_anchor_base_seconds,
                    );
                    PomodoroEngine::is_under_one_minute(elapsed)
                });

                semibold_label(ui, "结束自由专注", 14.5, palette.text_primary);
                if under_one_min {
                    ui.add_space(4.0);
                    ui.label(regular_rich(
                        "当前不足 1 分钟，完成计时不计入今日统计时长",
                        11.5,
                        palette.amber,
                    ));
                }
                ui.add_space(12.0);
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    let btn_w = ((ui.available_width() - 8.0) * 0.5).clamp(80.0, 126.0);
                    if secondary_capsule_button(ui, "完成计时", palette, Vec2::new(btn_w, 30.0))
                        .clicked()
                    {
                        actions.push(AppAction::ConfirmFinishFocusEarly);
                    }
                    if primary_capsule_button(ui, "继续计时", palette, Vec2::new(btn_w, 30.0))
                        .clicked()
                    {
                        actions.push(AppAction::DismissDialog);
                    }
                });
            }
            DialogState::AbandonConfirm => {
                semibold_label(ui, "确认放弃此次计时？", 14.5, palette.text_primary);
                ui.add_space(4.0);
                ui.label(regular_rich("不会记录本次专注时长", 12.0, palette.text_secondary));
                ui.add_space(14.0);
                ui.horizontal(|ui| {
                    if secondary_capsule_button(ui, "返回", palette, Vec2::new(82.0, 30.0))
                        .clicked()
                    {
                        actions.push(AppAction::DismissDialog);
                    }
                    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                        let (rect, resp) =
                            ui.allocate_exact_size(Vec2::new(92.0, 30.0), Sense::click());
                        let fill = if resp.hovered() {
                            palette.danger.gamma_multiply(0.88)
                        } else {
                            palette.danger
                        };
                        ui.painter()
                            .rect_filled(rect, CornerRadius::same(15), fill);
                        ui.painter().text(
                            rect.center(),
                            Align2::CENTER_CENTER,
                            "确认放弃",
                            font_bold(12.0),
                            Color32::WHITE,
                        );
                        if resp.clicked() {
                            actions.push(AppAction::ConfirmAbandonFocus);
                        }
                    });
                });
            }
            DialogState::SkipBreakConfirm => {
                semibold_label(ui, "跳过本次休息？", 14.5, palette.text_primary);
                ui.add_space(12.0);
                ui.horizontal(|ui| {
                    ui.spacing_mut().item_spacing.x = 8.0;
                    let btn_w = ((ui.available_width() - 8.0) * 0.5).clamp(80.0, 126.0);
                    if secondary_capsule_button(ui, "继续休息", palette, Vec2::new(btn_w, 30.0))
                        .clicked()
                    {
                        actions.push(AppAction::DismissDialog);
                    }
                    if primary_capsule_button(ui, "跳过休息", palette, Vec2::new(btn_w, 30.0))
                        .clicked()
                    {
                        actions.push(AppAction::SkipBreak);
                    }
                });
            }
            DialogState::None => {}
        });
}

pub fn ring_start_angle() -> f32 {
    -FRAC_PI_2
}
