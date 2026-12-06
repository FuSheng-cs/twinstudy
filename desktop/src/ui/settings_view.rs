use egui::{
    self, Align, Align2, Color32, CornerRadius, Frame, Layout, Margin, Pos2, Rect, Sense, Stroke,
    StrokeKind, TextEdit, Ui, Vec2,
};

use crate::models::{AppAction, DesktopState, FontStyle, ThemeId, ThemePalette};
use crate::theme::relative_luminance;
use crate::ui::{
    animate_flag, bold_rich, compact_pill, designer_slider_f32, font_bold, font_clock,
    font_regular, paint_avatar_badge, paint_icon, primary_capsule_button, regular_rich,
    render_drawer_drag_header, rounded_card_frame, secondary_capsule_button, semibold_label,
    VectorIcon,
};

pub fn validate_auth_inputs(
    is_register: bool,
    username: &str,
    password: &str,
    display_name: &str,
) -> Result<(), String> {
    let u = username.trim();
    if u.chars().count() < 3 || u.chars().count() > 32 {
        return Err("用户名需为 3–32 个字符".to_string());
    }
    if password.chars().count() < 6 {
        return Err("密码至少需要 6 个字符".to_string());
    }
    if is_register {
        let d = display_name.trim();
        if d.is_empty() || d.chars().count() > 24 {
            return Err("昵称需为 1–24 个字符".to_string());
        }
    }
    Ok(())
}

pub fn render_settings_drawer(
    ui: &mut Ui,
    ctx: &egui::Context,
    state: &mut DesktopState,
    actions: &mut Vec<AppAction>,
) {
    let palette = state.settings.theme_id.palette();

    render_drawer_drag_header(
        ui,
        ctx,
        state,
        &palette,
        "设置与同步",
        "close_settings_drawer",
        || {
            actions.push(AppAction::OpenSettings(false));
            actions.push(AppAction::OpenAuthPanel(false));
        },
    );

    Frame::NONE
        .inner_margin(Margin::symmetric(14, 4))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            let max_h = (ui.available_height() - 6.0).max(200.0);
            egui::ScrollArea::vertical()
                .id_salt("settings_drawer_scroll")
                .auto_shrink([false, false])
                .max_height(max_h)
                .show(ui, |ui| {
                    ui.spacing_mut().item_spacing.y = 10.0;

                    // 1. Appearance: Circular Theme Swatches + Curated Font Style
                    render_appearance_section(ui, state, &palette, actions);

                    // 2. Window & Interaction Controls
                    render_window_controls_section(ui, ctx, state, &palette, actions);

                    // 3. Server & Account Sync Section
                    render_auth_panel(ui, ctx, state, actions);

                    ui.add_space(6.0);
                });
        });
}

fn render_appearance_section(
    ui: &mut Ui,
    state: &mut DesktopState,
    palette: &ThemePalette,
    actions: &mut Vec<AppAction>,
) {
    rounded_card_frame(palette, palette.card_bg, 14.0)
        .inner_margin(Margin::same(12))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());

            // Theme header: label on left, active theme name + mood pill on right
            ui.horizontal(|ui| {
                semibold_label(ui, "主题色调", 12.0, palette.text_primary);
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    compact_pill(
                        ui,
                        state.settings.theme_id.mood_badge(),
                        10.0,
                        false,
                        palette.pill_bg.gamma_multiply(0.85),
                        Stroke::NONE,
                        palette.text_secondary,
                        7.0,
                        1.5,
                    );
                });
            });

            ui.add_space(8.0);

            // Single balanced row of 8 circular designer swatches (6 daytime + EditorialPaper + InkNight)
            let themes = ThemeId::all();
            let row_w = ui.available_width();
            let count = themes.len() as f32;
            let cell_w = (row_w / count).max(28.0);
            let row_h = 30.0;

            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = 0.0;
                for &theme_id in themes {
                    let p = theme_id.palette();
                    let selected = state.settings.theme_id == theme_id;
                    let (rect, resp) =
                        ui.allocate_exact_size(Vec2::new(cell_w, row_h), Sense::click());
                    let c = rect.center();
                    let ring_color = p.accent_text();

                    if selected {
                        ui.painter().circle_stroke(
                            c,
                            12.4,
                            Stroke::new(1.7_f32, ring_color),
                        );
                    } else if resp.hovered() {
                        ui.painter().circle_stroke(
                            c,
                            12.0,
                            Stroke::new(1.2_f32, palette.border),
                        );
                    }

                    // Soft circular swatch body + crisp theme-aware outline
                    let dot_r = if selected { 9.2 } else { 9.8 };
                    ui.painter().circle_filled(c, dot_r, p.accent);
                    let edge_col = if p.is_dark() {
                        p.success.gamma_multiply(0.65)
                    } else {
                        p.button_bg.gamma_multiply(0.35)
                    };
                    ui.painter()
                        .circle_stroke(c, dot_r, Stroke::new(1.0_f32, edge_col));

                    if selected {
                        let check_rect = Rect::from_center_size(c, Vec2::splat(8.8));
                        let check_col = if relative_luminance(p.accent) < 0.28 {
                            Color32::from_rgb(0xFA, 0xF7, 0xF2)
                        } else {
                            p.button_bg
                        };
                        paint_icon(ui.painter(), check_rect, VectorIcon::Check, check_col, 1.75);
                    }

                    if resp.on_hover_text(theme_id.mood_badge()).clicked() && !selected {
                        let mut next = state.settings.clone();
                        next.theme_id = theme_id;
                        state.settings = next.clone();
                        actions.push(AppAction::UpdateSettings(next));
                    }
                }
            });

            ui.add_space(10.0);
            paint_subtle_divider(ui, palette);
            ui.add_space(10.0);

            // Font style segmented selector (4 curated typography families)
            ui.horizontal(|ui| {
                semibold_label(ui, "字体风格", 12.0, palette.text_primary);
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    ui.label(regular_rich(
                        state.settings.font_style.specimen_caption(),
                        10.0,
                        palette.text_secondary,
                    ));
                });
            });
            ui.add_space(6.0);
            Frame::NONE
                .fill(palette.pill_bg.gamma_multiply(0.85))
                .corner_radius(CornerRadius::same(10))
                .inner_margin(Margin::same(3))
                .show(ui, |ui| {
                    let styles = FontStyle::ALL;
                    let gap = 3.0;
                    let total_w = ui.available_width();
                    let pill_w = ((total_w - gap * (styles.len() as f32 - 1.0)) / styles.len() as f32)
                        .max(48.0);

                    ui.horizontal(|ui| {
                        ui.spacing_mut().item_spacing.x = gap;
                        for font_style in styles {
                            let selected = state.settings.font_style == font_style;
                            let (rect, resp) =
                                ui.allocate_exact_size(Vec2::new(pill_w, 25.0), Sense::click());
                            let fill = if selected {
                                palette.card_bg
                            } else if resp.hovered() {
                                palette.card_bg.gamma_multiply(0.45)
                            } else {
                                Color32::TRANSPARENT
                            };
                            let stroke = if selected {
                                Stroke::new(0.8_f32, palette.border.gamma_multiply(0.75))
                            } else {
                                Stroke::NONE
                            };
                            ui.painter().rect(
                                rect,
                                CornerRadius::same(7),
                                fill,
                                stroke,
                                StrokeKind::Inside,
                            );
                            ui.painter().text(
                                rect.center(),
                                Align2::CENTER_CENTER,
                                font_style.label(),
                                if selected { font_bold(11.0) } else { font_regular(11.0) },
                                if selected {
                                    palette.accent_text()
                                } else {
                                    palette.text_secondary
                                },
                            );
                            if resp.clicked() && !selected {
                                let mut next = state.settings.clone();
                                next.font_style = font_style;
                                state.settings = next.clone();
                                actions.push(AppAction::UpdateSettings(next));
                            }
                        }
                    });
                });

            // Live typography + surface specimen bar so every theme/font choice previews immediately
            ui.add_space(7.0);
            Frame::NONE
                .fill(palette.canvas_bg)
                .stroke(Stroke::new(0.8_f32, palette.border))
                .corner_radius(CornerRadius::same(9))
                .inner_margin(Margin::symmetric(10, 6))
                .show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    ui.horizontal(|ui| {
                        ui.spacing_mut().item_spacing.x = 8.0;
                        ui.label(
                            egui::RichText::new("25:00")
                                .font(font_clock(14.5))
                                .color(palette.accent_text()),
                        );
                        ui.label(regular_rich(
                            "专注当下 · 双影共学",
                            11.5,
                            palette.text_primary,
                        ));
                    });
                });
        });
}

fn render_window_controls_section(
    ui: &mut Ui,
    ctx: &egui::Context,
    state: &mut DesktopState,
    palette: &ThemePalette,
    actions: &mut Vec<AppAction>,
) {
    rounded_card_frame(palette, palette.card_bg, 14.0)
        .inner_margin(Margin::same(12))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            semibold_label(ui, "窗口与交互", 12.0, palette.text_primary);
            ui.add_space(8.0);

            let mut next = state.settings.clone();
            let anim_enabled = next.animations_enabled;
            let mut changed = false;

            ui.spacing_mut().item_spacing.y = 7.0;

            changed |= setting_toggle_row(
                ui,
                ctx,
                "setting_top",
                "窗口置顶",
                &mut next.always_on_top,
                anim_enabled,
                palette,
            );
            changed |= setting_toggle_row(
                ui,
                ctx,
                "setting_locked",
                "位置与防误删锁定",
                &mut next.locked,
                anim_enabled,
                palette,
            );
            changed |= setting_toggle_row(
                ui,
                ctx,
                "setting_auto_mini",
                "专注启动自动切迷你小窗",
                &mut next.auto_mini_on_focus,
                anim_enabled,
                palette,
            );
            changed |= setting_toggle_row(
                ui,
                ctx,
                "setting_anim",
                "界面微动画",
                &mut next.animations_enabled,
                anim_enabled,
                palette,
            );
            changed |= setting_toggle_row(
                ui,
                ctx,
                "setting_sound",
                "计时结束提示音",
                &mut next.sound_enabled,
                anim_enabled,
                palette,
            );
            changed |= setting_toggle_row(
                ui,
                ctx,
                "setting_notifications",
                "计时结束弹窗提醒",
                &mut next.notifications_enabled,
                anim_enabled,
                palette,
            );

            ui.add_space(4.0);
            paint_subtle_divider(ui, palette);
            ui.add_space(4.0);

            // Opacity custom pill slider (40% - 100%, silky live feedback)
            ui.horizontal(|ui| {
                ui.label(regular_rich("窗口透明度", 12.0, palette.text_primary));
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    ui.label(bold_rich(
                        format!("{}%", (next.opacity * 100.0).round() as i32),
                        11.5,
                        palette.button_bg,
                    ));
                });
            });
            if designer_slider_f32(
                ui,
                "setting_opacity_slider",
                &mut next.opacity,
                0.40..=1.00,
                0.05,
                palette,
            )
            .changed()
            {
                changed = true;
            }

            ui.add_space(2.0);

            // Scale slider (80% - 140%): previews value while dragging and applies cleanly on release
            // so the window NEVER jumps around under your mouse while dragging the knob!
            let scale_draft_id = egui::Id::new("setting_scale_drag_draft");
            let mut draft_scale: f32 = ctx
                .data(|d| d.get_temp::<f32>(scale_draft_id))
                .unwrap_or(next.scale);

            ui.horizontal(|ui| {
                ui.label(regular_rich("界面缩放", 12.0, palette.text_primary));
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    ui.label(bold_rich(
                        format!("{}%", (draft_scale * 100.0).round() as i32),
                        11.5,
                        palette.button_bg,
                    ));
                });
            });

            let scale_resp = designer_slider_f32(
                ui,
                "setting_scale_slider",
                &mut draft_scale,
                0.80..=1.40,
                0.05,
                palette,
            );
            if scale_resp.dragged() {
                ctx.data_mut(|d| d.insert_temp(scale_draft_id, draft_scale));
            } else if scale_resp.drag_stopped() || scale_resp.clicked() {
                ctx.data_mut(|d| d.remove::<f32>(scale_draft_id));
                if (draft_scale - next.scale).abs() > 0.001 {
                    next.scale = draft_scale;
                    changed = true;
                }
            } else if (draft_scale - next.scale).abs() > 0.001 {
                ctx.data_mut(|d| d.remove::<f32>(scale_draft_id));
            }

            ui.add_space(4.0);

            // Close button behavior segmented pill
            ui.horizontal(|ui| {
                ui.label(regular_rich("关闭按钮行为", 12.0, palette.text_primary));
                ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                    Frame::NONE
                        .fill(palette.pill_bg.gamma_multiply(0.85))
                        .corner_radius(CornerRadius::same(9))
                        .inner_margin(Margin::same(2))
                        .show(ui, |ui| {
                            ui.horizontal(|ui| {
                                ui.spacing_mut().item_spacing.x = 2.0;
                                if mini_segment_btn(ui, "托盘", next.close_to_tray, palette)
                                    .clicked()
                                    && !next.close_to_tray
                                {
                                    next.close_to_tray = true;
                                    changed = true;
                                }
                                if mini_segment_btn(ui, "退出", !next.close_to_tray, palette)
                                    .clicked()
                                    && next.close_to_tray
                                {
                                    next.close_to_tray = false;
                                    changed = true;
                                }
                            });
                        });
                });
            });

            if changed {
                let normalized = next.clamped();
                state.settings = normalized.clone();
                actions.push(AppAction::UpdateSettings(normalized));
            }
        });
}

fn mini_segment_btn(
    ui: &mut Ui,
    label: &str,
    selected: bool,
    palette: &ThemePalette,
) -> egui::Response {
    let (rect, resp) = ui.allocate_exact_size(Vec2::new(42.0, 20.0), Sense::click());
    if selected {
        ui.painter().rect(
            rect,
            CornerRadius::same(7),
            palette.card_bg,
            Stroke::new(0.8_f32, palette.border.gamma_multiply(0.75)),
            StrokeKind::Inside,
        );
    }
    ui.painter().text(
        rect.center(),
        Align2::CENTER_CENTER,
        label,
        if selected { font_bold(10.5) } else { font_regular(10.5) },
        if selected {
            palette.button_bg
        } else {
            palette.text_secondary
        },
    );
    resp
}

fn paint_subtle_divider(ui: &mut Ui, palette: &ThemePalette) {
    let rect = ui.allocate_space(Vec2::new(ui.available_width(), 1.0)).1;
    ui.painter().line_segment(
        [rect.left_center(), rect.right_center()],
        Stroke::new(0.8_f32, palette.border.gamma_multiply(0.6)),
    );
}

fn setting_toggle_row(
    ui: &mut Ui,
    ctx: &egui::Context,
    id_key: &str,
    label: &str,
    value: &mut bool,
    animations_enabled: bool,
    palette: &ThemePalette,
) -> bool {
    let mut toggled = false;
    ui.horizontal(|ui| {
        ui.label(regular_rich(label, 12.0, palette.text_primary));
        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
            let (rect, resp) = ui.allocate_exact_size(Vec2::new(34.0, 19.0), Sense::click());
            let t = animate_flag(ctx, ui.make_persistent_id(id_key), *value, animations_enabled);
            let off_col = palette.border;
            let on_col = palette.button_bg;
            let track_color = Color32::from_rgb(
                (off_col.r() as f32 * (1.0 - t) + on_col.r() as f32 * t).round() as u8,
                (off_col.g() as f32 * (1.0 - t) + on_col.g() as f32 * t).round() as u8,
                (off_col.b() as f32 * (1.0 - t) + on_col.b() as f32 * t).round() as u8,
            );
            ui.painter()
                .rect_filled(rect, CornerRadius::same(10), track_color);
            let knob_x = rect.left() + 9.5 + t * (rect.width() - 19.0);
            let knob_r = if resp.hovered() { 7.5 } else { 7.0 };
            ui.painter().circle_filled(
                Pos2::new(knob_x, rect.center().y),
                knob_r,
                palette.button_text,
            );
            if resp.clicked() {
                *value = !*value;
                toggled = true;
            }
        });
    });
    toggled
}

/// Renders TwinStudy server URL settings and Login/Register/Account panel.
pub fn render_auth_panel(
    ui: &mut Ui,
    ctx: &egui::Context,
    state: &mut DesktopState,
    actions: &mut Vec<AppAction>,
) {
    let palette = state.settings.theme_id.palette();

    rounded_card_frame(&palette, palette.card_bg, 14.0)
        .inner_margin(Margin::same(12))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());

            semibold_label(ui, "TwinStudy 同步账户", 12.0, palette.text_primary);
            ui.add_space(7.0);

            // Server URL input with focus ring
            ui.label(regular_rich("服务端地址", 11.0, palette.text_secondary));
            ui.add_space(3.0);
            auth_field(
                ui,
                ctx,
                "auth_server_url_focus",
                &palette,
                "https://tiantaishiju.top/twinstudy",
                &mut state.server_url_draft,
                false,
            );

            ui.add_space(6.0);
            let url_dirty = state.server_url_draft.trim().trim_end_matches('/')
                != state.settings.server_url.trim().trim_end_matches('/');

            ui.horizontal(|ui| {
                ui.spacing_mut().item_spacing.x = 6.0;
                let test_label = if state.busy_flags.health_checking {
                    "检测中…"
                } else {
                    "测试连接"
                };
                ui.add_enabled_ui(!state.busy_flags.health_checking, |ui| {
                    if secondary_capsule_button(ui, test_label, &palette, Vec2::new(78.0, 26.0))
                        .clicked()
                    {
                        actions.push(AppAction::TestConnection {
                            server_url: state.server_url_draft.clone(),
                        });
                    }
                });

                if url_dirty
                    && primary_capsule_button(ui, "保存并切换", &palette, Vec2::new(86.0, 26.0))
                        .clicked()
                {
                    actions.push(AppAction::SaveServerUrl {
                        server_url: state.server_url_draft.clone(),
                    });
                }
            });

            if let Some(status) = &state.health_status {
                ui.add_space(5.0);
                ui.label(regular_rich(status, 11.0, palette.text_secondary));
            }

            ui.add_space(10.0);
            paint_subtle_divider(ui, &palette);
            ui.add_space(10.0);

            if let Some(session) = state.auth.clone() {
                let display = if session.user.display_name.trim().is_empty() {
                    session.user.username.clone()
                } else {
                    session.user.display_name.clone()
                };
                ui.horizontal(|ui| {
                    paint_avatar_badge(
                        ui,
                        36.0,
                        &session.user.avatar_emoji,
                        &display,
                        &palette,
                    );
                    ui.vertical(|ui| {
                        ui.spacing_mut().item_spacing.y = 1.0;
                        ui.label(bold_rich(&display, 13.0, palette.text_primary));
                        ui.label(regular_rich(
                            format!("@{}", session.user.username),
                            11.0,
                            palette.text_secondary,
                        ));
                    });
                    ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                        if secondary_capsule_button(
                            ui,
                            "退出登录",
                            &palette,
                            Vec2::new(74.0, 26.0),
                        )
                        .clicked()
                        {
                            actions.push(AppAction::Logout);
                        }
                    });
                });
            } else {
                // Login / Register segmented bar
                Frame::NONE
                    .fill(palette.pill_bg.gamma_multiply(0.85))
                    .corner_radius(CornerRadius::same(10))
                    .inner_margin(Margin::same(3))
                    .show(ui, |ui| {
                        let half_w = ((ui.available_width() - 4.0) * 0.5).max(80.0);
                        let is_reg = state.auth_form.is_register;
                        ui.horizontal(|ui| {
                            ui.spacing_mut().item_spacing.x = 4.0;
                            for (label, target_reg) in [("登录", false), ("注册新账号", true)] {
                                let selected = is_reg == target_reg;
                                let (rect, resp) = ui
                                    .allocate_exact_size(Vec2::new(half_w, 24.0), Sense::click());
                                if selected {
                                    ui.painter().rect(
                                        rect,
                                        CornerRadius::same(7),
                                        palette.card_bg,
                                        Stroke::new(0.8_f32, palette.border.gamma_multiply(0.75)),
                                        StrokeKind::Inside,
                                    );
                                }
                                ui.painter().text(
                                    rect.center(),
                                    Align2::CENTER_CENTER,
                                    label,
                                    if selected { font_bold(11.5) } else { font_regular(11.5) },
                                    if selected {
                                        palette.accent_text()
                                    } else {
                                        palette.text_secondary
                                    },
                                );
                                if resp.clicked() {
                                    state.auth_form.is_register = target_reg;
                                    state.auth_form.error = None;
                                }
                            }
                        });
                    });

                ui.add_space(8.0);

                auth_field(
                    ui,
                    ctx,
                    "auth_user_focus",
                    &palette,
                    "用户名（3–32 字符）",
                    &mut state.auth_form.username,
                    false,
                );
                ui.add_space(6.0);
                auth_field(
                    ui,
                    ctx,
                    "auth_pass_focus",
                    &palette,
                    "密码（至少 6 位）",
                    &mut state.auth_form.password,
                    true,
                );

                if state.auth_form.is_register {
                    ui.add_space(6.0);
                    auth_field(
                        ui,
                        ctx,
                        "auth_nick_focus",
                        &palette,
                        "显示昵称",
                        &mut state.auth_form.display_name,
                        false,
                    );
                }

                if let Some(err) = &state.auth_form.error {
                    ui.add_space(5.0);
                    ui.label(regular_rich(err, 11.0, palette.danger));
                }

                ui.add_space(10.0);
                let submit_text = if state.busy_flags.auth_in_flight {
                    "请求中…"
                } else if state.auth_form.is_register {
                    "注册并同步"
                } else {
                    "登录并同步"
                };

                let submit_clicked = ui
                    .add_enabled_ui(!state.busy_flags.auth_in_flight, |ui| {
                        let w = ui.available_width();
                        primary_capsule_button(ui, submit_text, &palette, Vec2::new(w, 32.0))
                            .clicked()
                    })
                    .inner;

                if submit_clicked {
                    match validate_auth_inputs(
                        state.auth_form.is_register,
                        &state.auth_form.username,
                        &state.auth_form.password,
                        &state.auth_form.display_name,
                    ) {
                        Ok(()) => {
                            state.auth_form.error = None;
                            if url_dirty {
                                actions.push(AppAction::SaveServerUrl {
                                    server_url: state.server_url_draft.clone(),
                                });
                            }
                            if state.auth_form.is_register {
                                actions.push(AppAction::Register {
                                    username: state.auth_form.username.trim().to_string(),
                                    password: state.auth_form.password.clone(),
                                    display_name: state.auth_form.display_name.trim().to_string(),
                                });
                            } else {
                                actions.push(AppAction::Login {
                                    username: state.auth_form.username.trim().to_string(),
                                    password: state.auth_form.password.clone(),
                                });
                            }
                        }
                        Err(msg) => {
                            state.auth_form.error = Some(msg);
                        }
                    }
                }
            }
        });
}

fn auth_field(
    ui: &mut Ui,
    ctx: &egui::Context,
    focus_key: &str,
    palette: &ThemePalette,
    hint: &str,
    value: &mut String,
    password: bool,
) {
    let focus_id = egui::Id::new(focus_key);
    let focused: bool = ctx.data(|d| d.get_temp(focus_id).unwrap_or(false));
    Frame::NONE
        .fill(palette.canvas_bg)
        .stroke(Stroke::new(
            if focused { 1.3_f32 } else { 1.0_f32 },
            if focused {
                palette.button_bg
            } else {
                palette.border
            },
        ))
        .corner_radius(CornerRadius::same(9))
        .inner_margin(Margin::symmetric(9, 6))
        .show(ui, |ui| {
            let resp = ui.add(
                TextEdit::singleline(value)
                    .hint_text(hint)
                    .font(font_regular(12.0))
                    .password(password)
                    .frame(Frame::NONE)
                    .desired_width(ui.available_width()),
            );
            let is_focused = resp.has_focus();
            ctx.data_mut(|d| d.insert_temp(focus_id, is_focused));
        });
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn auth_form_validation_enforces_server_constraints() {
        assert!(validate_auth_inputs(false, "ab", "123456", "").is_err());
        assert!(validate_auth_inputs(false, "alice", "123", "").is_err());
        assert!(validate_auth_inputs(false, "alice", "123456", "").is_ok());
        assert!(validate_auth_inputs(true, "alice", "123456", "  ").is_err());
        assert!(validate_auth_inputs(true, "alice", "123456", "Alice").is_ok());
    }
}
