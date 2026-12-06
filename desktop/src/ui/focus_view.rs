use std::f32::consts::{FRAC_PI_2, TAU};

use egui::{
    self, Align, Align2, Color32, CornerRadius, Frame, Layout, Margin, Pos2, Rect, Sense, Shape,
    Stroke, StrokeKind, Ui, Vec2,
};

use crate::models::{
    AppAction, AppView, BreakState, DesktopState, DialogState, FocusMode, FocusSessionDto,
    ThemePalette,
};
use crate::timer::{format_clock, PomodoroEngine};
use crate::ui::{
    compact_pill, font_bold, icon_button, paint_icon, paint_semibold_centered,
    paint_semibold_galley, paint_tabular_clock, regular_rich, render_pending_settlement_bar,
    render_toast_banner, semibold_label, should_start_window_drag, truncate_chars, VectorIcon,
    TITLEBAR_DRAG_HEIGHT,
};

pub const MINI_COLLAPSE_DELAY_MS: i64 = 2500;
pub const MINI_DIALOG_WIDTH: f32 = 332.0;
pub const MINI_DIALOG_HEIGHT: f32 = 204.0;

pub fn break_compact_id() -> egui::Id {
    egui::Id::new("twinstudy_break_compact_mode")
}

pub fn is_break_compact(ctx: &egui::Context) -> bool {
    ctx.data(|d| d.get_temp::<bool>(break_compact_id()).unwrap_or(false))
}

pub fn set_break_compact(ctx: &egui::Context, compact: bool) {
    ctx.data_mut(|d| d.insert_temp(break_compact_id(), compact));
}

/// Updates the mini floating window auto-collapse state based on pointer presence,
/// click events, and open modal/drawer state.
pub fn update_mini_collapse_state(
    state: &mut DesktopState,
    pointer_inside: bool,
    pointer_clicked: bool,
    now_ms: i64,
) {
    if state.view != AppView::FocusMini {
        state.mini_collapsed = false;
        return;
    }
    if state.dialog != DialogState::None || state.settings_open || state.auth_panel_open {
        state.mini_collapsed = false;
        state.last_mini_hover_ms = now_ms;
        return;
    }
    if state.last_mini_hover_ms <= 0 {
        state.last_mini_hover_ms = now_ms;
    }
    if pointer_inside || pointer_clicked {
        state.last_mini_hover_ms = now_ms;
        state.mini_collapsed = false;
    } else if now_ms.saturating_sub(state.last_mini_hover_ms) >= MINI_COLLAPSE_DELAY_MS {
        state.mini_collapsed = true;
    }
}

/// Computes the logical window size (dp at `scale = 1.0`) for the current state.
pub fn target_logical_window_size(state: &DesktopState, break_compact: bool) -> Vec2 {
    if state.settings_open || state.auth_panel_open {
        return Vec2::new(
            crate::ui::MAIN_CARD_WIDTH,
            state.geometry.main_height.clamp(360.0, 760.0),
        );
    }
    match state.view {
        AppView::TodoList | AppView::AddTodo | AppView::FocusExpanded => Vec2::new(
            crate::ui::MAIN_CARD_WIDTH,
            state.geometry.main_height.clamp(360.0, 760.0),
        ),
        AppView::FocusMini => {
            if state.dialog != DialogState::None {
                Vec2::new(MINI_DIALOG_WIDTH, MINI_DIALOG_HEIGHT)
            } else if state.mini_collapsed {
                Vec2::new(
                    crate::ui::MINI_COLLAPSED_WIDTH,
                    crate::ui::MINI_COLLAPSED_HEIGHT,
                )
            } else {
                Vec2::new(
                    crate::ui::MINI_EXPANDED_WIDTH,
                    crate::ui::MINI_EXPANDED_HEIGHT,
                )
            }
        }
        AppView::BreakView => {
            if state.dialog != DialogState::None && break_compact {
                Vec2::new(MINI_DIALOG_WIDTH, MINI_DIALOG_HEIGHT)
            } else if break_compact {
                Vec2::new(
                    crate::ui::MINI_EXPANDED_WIDTH,
                    crate::ui::MINI_EXPANDED_HEIGHT,
                )
            } else {
                Vec2::new(
                    crate::ui::MAIN_CARD_WIDTH,
                    state.geometry.main_height.clamp(360.0, 760.0),
                )
            }
        }
    }
}

pub fn live_focus_metrics(
    session: &FocusSessionDto,
    state: &DesktopState,
    now_ms: i64,
) -> (i32, i32, f32) {
    let elapsed = PomodoroEngine::compute_live_elapsed_seconds(
        session,
        now_ms,
        state.focus_anchor_ms,
        state.focus_anchor_base_seconds,
    );
    let display = PomodoroEngine::compute_display_seconds(session, elapsed);
    let progress = PomodoroEngine::progress_fraction(session, elapsed);
    (elapsed, display, progress)
}

pub fn render_focus_view(
    ui: &mut Ui,
    ctx: &egui::Context,
    state: &mut DesktopState,
    now_ms: i64,
    actions: &mut Vec<AppAction>,
) {
    let palette = state.settings.theme_id.palette();
    let Some(session) = state.active_focus.clone() else {
        ui.vertical_centered(|ui| {
            ui.add_space(40.0);
            ui.label(regular_rich("暂无进行中的专注", 13.0, palette.text_secondary));
        });
        return;
    };

    let (_elapsed, display_secs, raw_progress) = live_focus_metrics(&session, state, now_ms);
    let smooth_progress = if state.settings.animations_enabled {
        ctx.animate_value_with_time(
            egui::Id::new(("focus_ring_progress", &session.id)),
            raw_progress,
            0.22,
        )
    } else {
        raw_progress
    };

    if state.view == AppView::FocusMini {
        render_focus_mini(
            ui,
            ctx,
            state,
            &session,
            display_secs,
            smooth_progress,
            &palette,
            now_ms,
            actions,
        );
    } else {
        render_focus_expanded(
            ui,
            ctx,
            state,
            &session,
            display_secs,
            smooth_progress,
            &palette,
            actions,
        );
    }
}

#[allow(clippy::too_many_arguments)]
fn render_focus_expanded(
    ui: &mut Ui,
    ctx: &egui::Context,
    state: &DesktopState,
    session: &FocusSessionDto,
    display_secs: i32,
    progress: f32,
    palette: &ThemePalette,
    actions: &mut Vec<AppAction>,
) {
    render_focus_top_bar(ui, ctx, state, palette, actions, true, false);

    Frame::NONE
        .inner_margin(Margin::symmetric(18, 4))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());

            if state.pending_settlement.is_some() {
                render_pending_settlement_bar(ui, state, palette, actions);
                ui.add_space(4.0);
            }
            if state.toast.is_some() {
                render_toast_banner(ui, state, palette);
                ui.add_space(4.0);
            }

            ui.add_space(12.0);

            // Central 208px designer progress ring
            let ring_size = 208.0;
            let is_paused = session.status.is_paused();
            ui.vertical_centered(|ui| {
                let (ring_rect, _) = ui.allocate_exact_size(Vec2::splat(ring_size), Sense::hover());
                let center = ring_rect.center();
                let radius = ring_size * 0.5 - 10.0;
                let stroke_w = 7.5;

                // Soft serene inner surface disk for clean visual lift
                ui.painter().circle_filled(
                    center,
                    radius - stroke_w * 0.5 - 3.0,
                    palette.card_bg.gamma_multiply(0.55),
                );

                let track_color = palette.pill_bg.gamma_multiply(0.9);
                let active_color = if is_paused {
                    palette.amber
                } else {
                    palette.accent_text()
                };

                paint_progress_ring(
                    ui.painter(),
                    center,
                    radius,
                    stroke_w,
                    progress,
                    track_color,
                    active_color,
                    session.mode == FocusMode::Free,
                );

                // Optically centered content inside ring
                let inner_rect = ring_rect.shrink(28.0);
                let mut inner_ui = ui.new_child(
                    egui::UiBuilder::new()
                        .max_rect(inner_rect)
                        .layout(Layout::top_down(Align::Center)),
                );
                inner_ui.spacing_mut().item_spacing.y = 4.0;
                inner_ui.add_space(20.0);

                // Compact auto-sized status pill (never stretches!)
                let accent = palette.accent_text();
                let (pill_bg, pill_fg, status_text) = if is_paused {
                    (palette.amber.gamma_multiply(0.16), palette.amber, "已暂停")
                } else {
                    (
                        accent.gamma_multiply(if palette.is_dark() { 0.16 } else { 0.12 }),
                        accent,
                        "专注中",
                    )
                };
                compact_pill(
                    &mut inner_ui,
                    status_text,
                    10.5,
                    true,
                    pill_bg,
                    Stroke::NONE,
                    pill_fg,
                    10.0,
                    2.5,
                );

                inner_ui.add_space(4.0);

                // Crisp tabular sans-serif timer clock
                let clock_str = format_clock(display_secs);
                let clock_size = if clock_str.len() > 5 { 30.0 } else { 40.0 };
                paint_tabular_clock(
                    &mut inner_ui,
                    &clock_str,
                    clock_size,
                    if is_paused {
                        palette.amber
                    } else {
                        palette.text_primary
                    },
                    true,
                );

                inner_ui.add_space(2.0);

                // Task title (Semibold, crisp truncation + hover tooltip)
                let short_title = truncate_chars(&session.subject, 10);
                let title_resp = semibold_label(&mut inner_ui, &short_title, 13.0, palette.text_primary);
                if session.subject.chars().count() > 10 {
                    title_resp.on_hover_text(&session.subject);
                }

                let mode_sub = if session.mode == FocusMode::Free {
                    "自由正计时".to_string()
                } else {
                    format!(
                        "番茄 {}m · 今日 {}/4 轮",
                        session.planned_minutes, state.settings.pomodoro_cycle_count
                    )
                };
                inner_ui.label(regular_rich(mode_sub, 10.5, palette.text_secondary));
            });

            ui.add_space(24.0);

            // Bottom balanced 2-button control row (暂停/继续 + 停止)
            ui.horizontal(|ui| {
                let total_w = ui.available_width();
                let gap = 12.0;
                let btn_w = ((total_w - gap) * 0.5).max(100.0);
                let btn_h = 38.0;

                let pause_label = if is_paused { "继续" } else { "暂停" };
                let pause_icon = if is_paused {
                    VectorIcon::Play
                } else {
                    VectorIcon::Pause
                };

                if icon_text_capsule_button(
                    ui,
                    "focus_pause_resume",
                    Vec2::new(btn_w, btn_h),
                    pause_icon,
                    pause_label,
                    palette.button_bg,
                    palette.button_pressed_bg,
                    palette.button_text,
                    Stroke::NONE,
                )
                .clicked()
                {
                    actions.push(AppAction::TogglePauseResume);
                }

                ui.add_space(gap);

                if icon_text_capsule_button(
                    ui,
                    "focus_stop",
                    Vec2::new(btn_w, btn_h),
                    VectorIcon::Stop,
                    "停止",
                    palette.card_bg,
                    palette.coral.gamma_multiply(0.12),
                    palette.coral,
                    Stroke::new(1.2_f32, palette.coral.gamma_multiply(0.5)),
                )
                .clicked()
                {
                    actions.push(AppAction::RequestStopFocus);
                }
            });
        });
}

#[allow(clippy::too_many_arguments)]
fn render_focus_mini(
    ui: &mut Ui,
    ctx: &egui::Context,
    state: &mut DesktopState,
    session: &FocusSessionDto,
    display_secs: i32,
    progress: f32,
    palette: &ThemePalette,
    now_ms: i64,
    actions: &mut Vec<AppAction>,
) {
    let pointer_inside = ctx.input(|i| i.pointer.hover_pos().is_some());
    let pointer_clicked = ctx.input(|i| i.pointer.any_pressed() || i.pointer.any_released());
    update_mini_collapse_state(state, pointer_inside, pointer_clicked, now_ms);

    let full_rect = ui.max_rect();

    // Background drag surface when unlocked (clicking when collapsed also expands immediately)
    let bg_resp = ui.interact(
        full_rect,
        ui.id().with("mini_bg_drag"),
        Sense::click_and_drag(),
    );
    if bg_resp.clicked() && state.mini_collapsed {
        state.last_mini_hover_ms = now_ms;
        state.mini_collapsed = false;
    }
    let mut interactive_rects: Vec<Rect> = Vec::with_capacity(4);

    let is_paused = session.status.is_paused();
    let clock_str = format_clock(display_secs);

    // Whisper-quiet inset bottom progress hairline (never clashes with Win11 rounded corners
    // and stays anchored to the mini bar height even during transient resize or modal frames)
    if session.mode != FocusMode::Free {
        let inset_x = if state.mini_collapsed { 16.0 } else { 14.0 };
        let bar_h = 3.0;
        let max_bar_y = full_rect.top() + if state.mini_collapsed { 67.5 } else { 83.5 };
        let bar_y = (full_rect.bottom() - 8.5).min(max_bar_y);
        let bar_rect = Rect::from_min_max(
            Pos2::new(full_rect.left() + inset_x, bar_y),
            Pos2::new(full_rect.right() - inset_x, bar_y + bar_h),
        );
        ui.painter()
            .rect_filled(bar_rect, CornerRadius::same(2), palette.pill_bg);
        let fill_w = (bar_rect.width() * progress.clamp(0.0, 1.0)).max(0.0);
        if fill_w > 1.0 {
            let fill_rect = Rect::from_min_size(bar_rect.min, Vec2::new(fill_w, bar_h));
            let bar_color = if is_paused {
                palette.amber
            } else {
                palette.accent_text()
            };
            ui.painter()
                .rect_filled(fill_rect, CornerRadius::same(2), bar_color);
        }
    }

    if state.mini_collapsed {
        // Ultra-low-presence collapsed pill (172x76 dp): centered crisp clock + subtle task label
        let content_rect = Rect::from_min_max(
            Pos2::new(full_rect.left() + 10.0, full_rect.top() + 8.0),
            Pos2::new(full_rect.right() - 10.0, full_rect.bottom() - 12.0),
        );
        let mut child = ui.new_child(
            egui::UiBuilder::new()
                .max_rect(content_rect)
                .layout(Layout::top_down(Align::Center)),
        );
        child.spacing_mut().item_spacing.y = 3.0;
        child.add_space(4.0);
        let font_sz = if clock_str.len() > 5 { 21.0 } else { 27.0 };
        paint_tabular_clock(
            &mut child,
            &clock_str,
            font_sz,
            if is_paused {
                palette.amber
            } else {
                palette.text_primary
            },
            true,
        );
        let sub_text = if is_paused {
            format!("已暂停 · {}", truncate_chars(&session.subject, 6))
        } else {
            truncate_chars(&session.subject, 10)
        };
        child.label(regular_rich(
            sub_text,
            10.5,
            if is_paused {
                palette.amber
            } else {
                palette.text_secondary
            },
        ));
    } else {
        // Expanded floating mini bar (332x92 dp): left clock + task, right crisp controls
        let content_rect = Rect::from_min_max(
            Pos2::new(full_rect.left() + 16.0, full_rect.top() + 10.0),
            Pos2::new(full_rect.right() - 14.0, full_rect.top() + 78.0),
        );
        let mut child = ui.new_child(
            egui::UiBuilder::new()
                .max_rect(content_rect)
                .layout(Layout::left_to_right(Align::Center)),
        );

        // Left: sleek tabular clock + clean task title
        child.vertical(|ui| {
            ui.spacing_mut().item_spacing.y = 2.0;
            let clock_font_sz = if clock_str.len() > 5 { 22.0 } else { 28.0 };
            paint_tabular_clock(
                ui,
                &clock_str,
                clock_font_sz,
                if is_paused {
                    palette.amber
                } else {
                    palette.text_primary
                },
                false,
            );
            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = 5.0;
                let title_short = truncate_chars(&session.subject, 10);
                let title_resp =
                    ui.label(regular_rich(title_short, 11.5, palette.text_secondary));
                if session.subject.chars().count() > 10 {
                    title_resp.on_hover_text(&session.subject);
                }
                if is_paused {
                    compact_pill(
                        ui,
                        "暂停",
                        9.5,
                        true,
                        palette.amber.gamma_multiply(0.15),
                        Stroke::NONE,
                        palette.amber,
                        5.0,
                        1.0,
                    );
                }
            });
        });

        // Right: pin, expand-to-card, pause/resume, stop (vertically centered around y=44)
        child.with_layout(Layout::right_to_left(Align::Center), |ui| {
            ui.spacing_mut().item_spacing.x = 6.0;

            let stop_resp = circle_vector_action_button(
                ui,
                "mini_stop",
                30.0,
                VectorIcon::Stop,
                palette.coral,
                palette.coral.gamma_multiply(0.12),
                palette.coral.gamma_multiply(0.22),
                "停止计时",
            );
            interactive_rects.push(stop_resp.rect);
            if stop_resp.clicked() {
                actions.push(AppAction::RequestStopFocus);
            }

            let pr_icon = if is_paused {
                VectorIcon::Play
            } else {
                VectorIcon::Pause
            };
            let pr_tip = if is_paused { "继续计时" } else { "暂停计时" };
            let pr_resp = circle_vector_action_button(
                ui,
                "mini_pause_resume",
                30.0,
                pr_icon,
                palette.button_text,
                palette.button_bg,
                palette.button_pressed_bg,
                pr_tip,
            );
            interactive_rects.push(pr_resp.rect);
            if pr_resp.clicked() {
                actions.push(AppAction::TogglePauseResume);
            }

            let expand_resp = icon_button(
                ui,
                "mini_expand_card",
                26.0,
                VectorIcon::Expand,
                palette.text_secondary,
                palette.pill_bg,
                None,
                "展开计时卡片",
            );
            interactive_rects.push(expand_resp.rect);
            if expand_resp.clicked() {
                actions.push(AppAction::SwitchView(AppView::FocusExpanded));
            }

            let pin_icon = if state.settings.always_on_top {
                VectorIcon::PinFilled
            } else {
                VectorIcon::Pin
            };
            let pin_resp = icon_button(
                ui,
                "mini_pin",
                26.0,
                pin_icon,
                if state.settings.always_on_top {
                    palette.accent_text()
                } else {
                    palette.text_secondary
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
    }

    if should_start_window_drag(ctx, &bg_resp, state.settings.locked, &interactive_rects) {
        ctx.send_viewport_cmd(egui::ViewportCommand::StartDrag);
    }
}

pub fn render_break_view(
    ui: &mut Ui,
    ctx: &egui::Context,
    state: &DesktopState,
    now_ms: i64,
    actions: &mut Vec<AppAction>,
) {
    let palette = state.settings.theme_id.palette();
    let Some(br) = state.break_state.as_ref() else {
        ui.vertical_centered(|ui| {
            ui.add_space(40.0);
            ui.label(regular_rich("休息已结束", 13.0, palette.text_secondary));
            ui.add_space(12.0);
            if crate::ui::secondary_capsule_button(
                ui,
                "返回待办",
                &palette,
                Vec2::new(108.0, 30.0),
            )
            .clicked()
            {
                actions.push(AppAction::SwitchView(AppView::TodoList));
            }
        });
        return;
    };

    let compact = is_break_compact(ctx);
    let rem_secs = br.remaining_seconds(now_ms);
    let raw_progress = br.progress_fraction(now_ms);
    let smooth_progress = if state.settings.animations_enabled {
        ctx.animate_value_with_time(
            egui::Id::new(("break_ring_progress", &br.id)),
            raw_progress,
            0.22,
        )
    } else {
        raw_progress
    };

    if compact {
        render_break_compact(ui, ctx, state, br, rem_secs, smooth_progress, &palette, actions);
    } else {
        render_break_expanded(ui, ctx, state, br, rem_secs, smooth_progress, &palette, actions);
    }
}

#[allow(clippy::too_many_arguments)]
fn render_break_expanded(
    ui: &mut Ui,
    ctx: &egui::Context,
    state: &DesktopState,
    br: &BreakState,
    rem_secs: i32,
    progress: f32,
    palette: &ThemePalette,
    actions: &mut Vec<AppAction>,
) {
    render_focus_top_bar(ui, ctx, state, palette, actions, false, true);

    Frame::NONE
        .inner_margin(Margin::symmetric(18, 6))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());

            if state.pending_settlement.is_some() {
                render_pending_settlement_bar(ui, state, palette, actions);
                ui.add_space(4.0);
            }

            ui.vertical_centered(|ui| {
                ui.add_space(8.0);

                // Compact auto-sized round pill (never stretches full-width!)
                compact_pill(
                    ui,
                    &br.round_badge_text(),
                    11.5,
                    true,
                    palette.break_accent.gamma_multiply(0.15),
                    Stroke::new(1.0_f32, palette.break_accent.gamma_multiply(0.32)),
                    palette.break_accent,
                    12.0,
                    4.0,
                );

                ui.add_space(16.0);

                // Serene warm amber progress ring
                let ring_size = 196.0;
                let (ring_rect, _) = ui.allocate_exact_size(Vec2::splat(ring_size), Sense::hover());
                let center = ring_rect.center();
                let radius = ring_size * 0.5 - 10.0;
                let stroke_w = 7.5;

                ui.painter().circle_filled(
                    center,
                    radius - stroke_w * 0.5 - 3.0,
                    if palette.is_dark() {
                        palette.card_bg.gamma_multiply(0.78)
                    } else {
                        Color32::from_rgba_unmultiplied(255, 255, 255, 110)
                    },
                );

                paint_progress_ring(
                    ui.painter(),
                    center,
                    radius,
                    stroke_w,
                    progress,
                    palette.break_accent.gamma_multiply(0.16),
                    palette.break_accent,
                    false,
                );

                let mut inner_ui = ui.new_child(
                    egui::UiBuilder::new()
                        .max_rect(ring_rect.shrink(22.0))
                        .layout(Layout::top_down(Align::Center)),
                );
                inner_ui.add_space(44.0);
                paint_tabular_clock(
                    &mut inner_ui,
                    &format_clock(rem_secs),
                    38.0,
                    palette.text_primary,
                    true,
                );
                inner_ui.add_space(6.0);
                inner_ui.label(regular_rich(
                    "起身活动、远眺或喝口水",
                    11.5,
                    palette.text_secondary,
                ));

                ui.add_space(24.0);

                // Minimalist break view: single refined "跳过休息" capsule button
                let (btn_rect, btn_resp) =
                    ui.allocate_exact_size(Vec2::new(148.0, 38.0), Sense::click());
                let fill = if btn_resp.hovered() {
                    palette.break_accent.gamma_multiply(0.88)
                } else {
                    palette.break_accent
                };
                ui.painter()
                    .rect_filled(btn_rect, CornerRadius::same(19), fill);
                paint_semibold_centered(
                    ui.painter(),
                    btn_rect.center(),
                    "跳过休息",
                    13.0,
                    palette.break_button_text(),
                );
                if btn_resp.clicked() {
                    actions.push(AppAction::SkipBreak);
                }
            });
        });
}

#[allow(clippy::too_many_arguments)]
fn render_break_compact(
    ui: &mut Ui,
    ctx: &egui::Context,
    state: &DesktopState,
    br: &BreakState,
    rem_secs: i32,
    progress: f32,
    palette: &ThemePalette,
    actions: &mut Vec<AppAction>,
) {
    let full_rect = ui.max_rect();
    let drag_resp = ui.interact(full_rect, ui.id().with("break_compact_drag"), Sense::drag());
    let mut interactive_rects: Vec<Rect> = Vec::with_capacity(2);

    // Inset thin amber progress hairline at bottom
    let bar_y = (full_rect.bottom() - 8.5).min(full_rect.top() + 83.5);
    let bar_rect = Rect::from_min_max(
        Pos2::new(full_rect.left() + 14.0, bar_y),
        Pos2::new(full_rect.right() - 14.0, bar_y + 3.0),
    );
    ui.painter().rect_filled(
        bar_rect,
        CornerRadius::same(2),
        palette.break_accent.gamma_multiply(0.18),
    );
    let fill_w = (bar_rect.width() * progress.clamp(0.0, 1.0)).max(0.0);
    if fill_w > 1.0 {
        ui.painter().rect_filled(
            Rect::from_min_size(bar_rect.min, Vec2::new(fill_w, 3.0)),
            CornerRadius::same(2),
            palette.break_accent,
        );
    }

    let content_rect = Rect::from_min_max(
        Pos2::new(full_rect.left() + 16.0, full_rect.top() + 10.0),
        Pos2::new(full_rect.right() - 14.0, full_rect.top() + 78.0),
    );
    let mut child = ui.new_child(
        egui::UiBuilder::new()
            .max_rect(content_rect)
            .layout(Layout::left_to_right(Align::Center)),
    );

    child.vertical(|ui| {
        ui.spacing_mut().item_spacing.y = 2.0;
        paint_tabular_clock(ui, &format_clock(rem_secs), 28.0, palette.text_primary, false);
        ui.label(regular_rich(br.round_badge_text(), 11.0, palette.break_accent));
    });

    child.with_layout(Layout::right_to_left(Align::Center), |ui| {
        ui.spacing_mut().item_spacing.x = 6.0;

        let (skip_rect, skip_resp) = ui.allocate_exact_size(Vec2::new(76.0, 28.0), Sense::click());
        interactive_rects.push(skip_rect);
        let fill = if skip_resp.hovered() {
            palette.break_accent.gamma_multiply(0.88)
        } else {
            palette.break_accent
        };
        ui.painter()
            .rect_filled(skip_rect, CornerRadius::same(14), fill);
        ui.painter().text(
            skip_rect.center(),
            Align2::CENTER_CENTER,
            "跳过休息",
            font_bold(11.5),
            palette.break_button_text(),
        );
        if skip_resp.clicked() {
            actions.push(AppAction::SkipBreak);
        }

        let expand_resp = icon_button(
            ui,
            "break_expand_btn",
            26.0,
            VectorIcon::Expand,
            palette.text_secondary,
            palette.break_accent.gamma_multiply(0.16),
            None,
            "展开休息视图",
        );
        interactive_rects.push(expand_resp.rect);
        if expand_resp.clicked() {
            set_break_compact(ctx, false);
        }
    });

    if should_start_window_drag(ctx, &drag_resp, state.settings.locked, &interactive_rects) {
        ctx.send_viewport_cmd(egui::ViewportCommand::StartDrag);
    }
}

/// Top bar for FocusExpanded and BreakView (pin, switch-to-mini/compact, lock, settings, minimize, close).
fn render_focus_top_bar(
    ui: &mut Ui,
    ctx: &egui::Context,
    state: &DesktopState,
    palette: &ThemePalette,
    actions: &mut Vec<AppAction>,
    is_focus: bool,
    is_break: bool,
) {
    let bar_rect = ui
        .allocate_space(Vec2::new(ui.available_width(), TITLEBAR_DRAG_HEIGHT))
        .1;

    let drag_resp = ui.interact(
        bar_rect,
        ui.id().with("focus_top_drag_zone"),
        Sense::drag(),
    );
    let mut interactive_rects: Vec<Rect> = Vec::with_capacity(6);

    let mut bar_ui = ui.new_child(
        egui::UiBuilder::new()
            .max_rect(bar_rect.shrink2(Vec2::new(10.0, 4.0)))
            .layout(Layout::left_to_right(Align::Center)),
    );
    bar_ui.spacing_mut().item_spacing.x = 4.0;

    let label = if is_break { "自动休息" } else { "专注计时" };
    compact_pill(
        &mut bar_ui,
        label,
        10.5,
        true,
        if is_break {
            palette.break_accent.gamma_multiply(0.14)
        } else {
            palette.pill_bg.gamma_multiply(0.8)
        },
        Stroke::NONE,
        if is_break {
            palette.break_accent
        } else {
            palette.text_secondary
        },
        9.0,
        2.5,
    );

    let hover_bg = if is_break {
        palette.break_accent.gamma_multiply(0.15)
    } else {
        palette.pill_bg
    };
    let muted_icon = palette.text_secondary.gamma_multiply(0.82);

    bar_ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
        ui.spacing_mut().item_spacing.x = 2.0;

        let close_resp = icon_button(
            ui,
            "focus_top_close",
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
            "focus_top_min",
            22.0,
            VectorIcon::Minimize,
            muted_icon,
            hover_bg,
            None,
            "最小化到系统托盘",
        );
        interactive_rects.push(min_resp.rect);
        if min_resp.clicked() {
            actions.push(AppAction::HideToTray);
        }

        if !is_break {
            let settings_active = state.settings_open || state.auth_panel_open;
            let gear_resp = icon_button(
                ui,
                "focus_top_settings",
                22.0,
                VectorIcon::Gear,
                if settings_active {
                    palette.accent_text()
                } else {
                    muted_icon
                },
                hover_bg,
                settings_active.then_some(hover_bg),
                "设置与账户同步",
            );
            interactive_rects.push(gear_resp.rect);
            if gear_resp.clicked() {
                actions.push(AppAction::OpenSettings(!state.settings_open));
            }
        }

        let lock_icon = if state.settings.locked {
            VectorIcon::Lock
        } else {
            VectorIcon::Unlock
        };
        let lock_resp = icon_button(
            ui,
            "focus_top_lock",
            22.0,
            lock_icon,
            if state.settings.locked {
                palette.amber
            } else {
                muted_icon
            },
            hover_bg,
            state
                .settings
                .locked
                .then_some(palette.amber.gamma_multiply(0.15)),
            if state.settings.locked {
                "已锁定位置（点击解锁）"
            } else {
                "锁定窗口位置"
            },
        );
        interactive_rects.push(lock_resp.rect);
        if lock_resp.clicked() {
            actions.push(AppAction::ToggleLocked);
        }

        if is_focus {
            let mini_resp = icon_button(
                ui,
                "focus_to_mini",
                22.0,
                VectorIcon::Collapse,
                muted_icon,
                hover_bg,
                None,
                "切换为悬浮迷你小窗",
            );
            interactive_rects.push(mini_resp.rect);
            if mini_resp.clicked() {
                actions.push(AppAction::SwitchView(AppView::FocusMini));
            }
        } else if is_break {
            let mini_resp = icon_button(
                ui,
                "break_to_mini",
                22.0,
                VectorIcon::Collapse,
                muted_icon,
                hover_bg,
                None,
                "切换为紧凑休息条",
            );
            interactive_rects.push(mini_resp.rect);
            if mini_resp.clicked() {
                set_break_compact(ctx, true);
            }
        }

        let pin_icon = if state.settings.always_on_top {
            VectorIcon::PinFilled
        } else {
            VectorIcon::Pin
        };
        let pin_resp = icon_button(
            ui,
            "focus_top_pin",
            22.0,
            pin_icon,
            if state.settings.always_on_top {
                palette.accent_text()
            } else {
                muted_icon
            },
            hover_bg,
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

#[allow(clippy::too_many_arguments)]
fn paint_progress_ring(
    painter: &egui::Painter,
    center: Pos2,
    radius: f32,
    stroke_width: f32,
    progress: f32,
    track_color: Color32,
    active_color: Color32,
    free_breathing: bool,
) {
    painter.circle_stroke(center, radius, Stroke::new(stroke_width, track_color));

    let clamped = progress.clamp(0.0, 1.0);
    let start_angle = -FRAC_PI_2;

    if clamped <= 0.002 && !free_breathing {
        // Subtle calm starting anchor dot at 12 o'clock instead of empty ring
        let top_pt = Pos2::new(center.x, center.y - radius);
        painter.circle_filled(top_pt, stroke_width * 0.48, active_color);
        return;
    }

    let span = if free_breathing && clamped <= 0.002 {
        0.03 * TAU
    } else {
        clamped * TAU
    };
    let steps = ((span / TAU) * 128.0).ceil().clamp(12.0, 128.0) as usize;
    let mut pts = Vec::with_capacity(steps + 1);
    for i in 0..=steps {
        let a = start_angle + (i as f32 / steps as f32) * span;
        pts.push(Pos2::new(
            center.x + a.cos() * radius,
            center.y + a.sin() * radius,
        ));
    }

    painter.add(Shape::line(pts.clone(), Stroke::new(stroke_width, active_color)));

    let cap_r = stroke_width * 0.5;
    if let Some(&first) = pts.first() {
        painter.circle_filled(first, cap_r, active_color);
    }
    if let Some(&last) = pts.last() {
        painter.circle_filled(last, cap_r, active_color);
        // Subtle soft luminous inner dot at leading tip
        painter.circle_filled(last, (cap_r * 0.42).max(1.5), Color32::from_white_alpha(200));
    }
}

#[allow(clippy::too_many_arguments)]
fn circle_vector_action_button(
    ui: &mut Ui,
    id_source: &str,
    size: f32,
    icon: VectorIcon,
    icon_color: Color32,
    bg_color: Color32,
    hover_bg: Color32,
    tooltip: &str,
) -> egui::Response {
    let _ = id_source;
    let (rect, resp) = ui.allocate_exact_size(Vec2::splat(size), Sense::click());
    let fill = if resp.hovered() { hover_bg } else { bg_color };
    ui.painter().circle_filled(rect.center(), size * 0.5, fill);
    paint_icon(ui.painter(), rect.shrink(size * 0.27), icon, icon_color, 1.55);
    resp.on_hover_text(tooltip)
}

#[allow(clippy::too_many_arguments)]
fn icon_text_capsule_button(
    ui: &mut Ui,
    id_source: &str,
    size: Vec2,
    icon: VectorIcon,
    label: &str,
    bg_color: Color32,
    hover_bg: Color32,
    fg_color: Color32,
    stroke: Stroke,
) -> egui::Response {
    let _ = id_source;
    let (rect, resp) = ui.allocate_exact_size(size, Sense::click());
    let fill = if resp.hovered() { hover_bg } else { bg_color };
    let radius = (size.y * 0.5).round().clamp(8.0, 22.0) as u8;
    ui.painter()
        .rect(rect, CornerRadius::same(radius), fill, stroke, StrokeKind::Inside);

    let galley = ui
        .painter()
        .layout_no_wrap(label.to_string(), font_bold(13.0), fg_color);
    let icon_size = 13.0;
    let gap = 6.0;
    let total_w = icon_size + gap + galley.size().x;
    let start_x = rect.center().x - total_w * 0.5;
    let icon_rect = Rect::from_center_size(
        Pos2::new(start_x + icon_size * 0.5, rect.center().y),
        Vec2::splat(icon_size),
    );
    paint_icon(ui.painter(), icon_rect, icon, fg_color, 1.6);
    let text_pos = Pos2::new(
        start_x + icon_size + gap,
        rect.center().y - galley.size().y * 0.5,
    );
    paint_semibold_galley(ui.painter(), text_pos, galley, fg_color);
    resp
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn mini_auto_collapse_triggers_after_2500ms_and_expands_on_hover_or_click_even_when_locked() {
        let mut state = DesktopState::default();
        state.view = AppView::FocusMini;
        state.settings.locked = true;
        state.last_mini_hover_ms = 10_000;

        update_mini_collapse_state(&mut state, false, false, 12_499);
        assert!(!state.mini_collapsed);

        update_mini_collapse_state(&mut state, false, false, 12_500);
        assert!(state.mini_collapsed);

        update_mini_collapse_state(&mut state, true, false, 12_600);
        assert!(!state.mini_collapsed);
        assert_eq!(state.last_mini_hover_ms, 12_600);

        update_mini_collapse_state(&mut state, false, false, 15_200);
        assert!(state.mini_collapsed);
        update_mini_collapse_state(&mut state, false, true, 15_300);
        assert!(!state.mini_collapsed);
    }

    #[test]
    fn mini_dialog_temporarily_resizes_window_to_prevent_clipping_and_restores_on_dismiss() {
        let mut state = DesktopState::default();
        state.view = AppView::FocusMini;
        state.mini_collapsed = true;

        assert_eq!(
            target_logical_window_size(&state, false),
            Vec2::new(172.0, 76.0)
        );

        state.dialog = DialogState::StopPomodoroConfirm;
        update_mini_collapse_state(&mut state, false, false, 20_000);
        assert!(!state.mini_collapsed);
        assert_eq!(
            target_logical_window_size(&state, false),
            Vec2::new(MINI_DIALOG_WIDTH, MINI_DIALOG_HEIGHT)
        );

        state.dialog = DialogState::None;
        assert_eq!(
            target_logical_window_size(&state, false),
            Vec2::new(332.0, 92.0)
        );

        state.settings_open = true;
        assert_eq!(
            target_logical_window_size(&state, false),
            Vec2::new(332.0, 412.0)
        );
    }
}
