use egui::{
    self, Align, Align2, Color32, CornerRadius, Frame, Layout, Margin, Pos2, Rect, Sense, Stroke,
    StrokeKind, TextEdit, Ui, Vec2,
};

use crate::models::{
    AppAction, AppView, DesktopState, TodoItem, PLAN_CATEGORIES, PLAN_TARGET_PRESETS,
};
use crate::ui::{
    animate_flag, compact_pill, designer_slider_f32, font_bold, font_regular, icon_button,
    paint_icon, paint_semibold_centered, primary_capsule_button, regular_rich,
    render_pending_settlement_bar, render_toast_banner, render_top_bar, rounded_card_frame,
    secondary_capsule_button, semibold_label, truncate_chars, VectorIcon,
};

pub const MAX_TODO_TITLE_CHARS: usize = 40;
pub const MIN_TODO_MINUTES: i32 = 5;
pub const MAX_TODO_MINUTES: i32 = 240;

pub fn clamp_todo_title(raw: &str) -> String {
    raw.trim().chars().take(MAX_TODO_TITLE_CHARS).collect()
}

pub fn filter_todos<'a>(todos: &'a [TodoItem], query: &str) -> Vec<&'a TodoItem> {
    let q = query.trim().to_lowercase();
    let mut matched: Vec<&'a TodoItem> = if q.is_empty() {
        todos.iter().collect()
    } else {
        todos
            .iter()
            .filter(|t| {
                t.title.to_lowercase().contains(&q) || t.category.to_lowercase().contains(&q)
            })
            .collect()
    };
    matched.sort_by_key(|t| t.my_completed);
    matched
}

pub fn format_duration_badge(todo: &TodoItem) -> String {
    if todo.prefer_free_mode {
        "正计时".to_string()
    } else {
        format!(
            "{}min",
            todo.target_minutes.clamp(MIN_TODO_MINUTES, MAX_TODO_MINUTES)
        )
    }
}

pub fn format_todo_subtitle(todo: &TodoItem) -> String {
    let dur = if todo.prefer_free_mode {
        if todo.my_focused_minutes > 0 {
            format!("自由正计时 · 已专注 {} 分钟", todo.my_focused_minutes)
        } else {
            "自由正计时".to_string()
        }
    } else {
        let target = todo.target_minutes.clamp(MIN_TODO_MINUTES, MAX_TODO_MINUTES);
        if todo.my_focused_minutes > 0 {
            format!("已专注 {}/{target} 分钟", todo.my_focused_minutes)
        } else {
            format!("{target} 分钟")
        }
    };
    let cat = todo.category.trim();
    if !cat.is_empty() && cat != "其他" {
        format!("{dur} · {cat}")
    } else {
        dur
    }
}

pub fn render_todo_view(
    ui: &mut Ui,
    ctx: &egui::Context,
    state: &mut DesktopState,
    actions: &mut Vec<AppAction>,
) {
    let palette = state.settings.theme_id.palette();

    render_top_bar(ui, ctx, state, &palette, actions, true);

    Frame::NONE
        .inner_margin(Margin::symmetric(14, 4))
        .show(ui, |ui| {
            if state.pending_settlement.is_some() {
                render_pending_settlement_bar(ui, state, &palette, actions);
                ui.add_space(4.0);
            }
            if state.toast.is_some() {
                render_toast_banner(ui, state, &palette);
                ui.add_space(4.0);
            }

            if state.view == AppView::AddTodo {
                render_add_edit_todo_panel(ui, state, &palette, actions);
            } else {
                render_todo_list_panel(ui, ctx, state, &palette, actions);
            }
        });
}

fn render_todo_list_panel(
    ui: &mut Ui,
    ctx: &egui::Context,
    state: &mut DesktopState,
    palette: &crate::models::ThemePalette,
    actions: &mut Vec<AppAction>,
) {
    // Header: Bold "待办" + subtle count pill + Search + Add(+)
    ui.horizontal(|ui| {
        ui.spacing_mut().item_spacing.x = 7.0;
        semibold_label(ui, "待办", 21.0, palette.text_primary);

        let total = state.todos.len();
        if total > 0 {
            let done = state.todos.iter().filter(|t| t.my_completed).count();
            let count_label = if done > 0 {
                format!("{done}/{total}")
            } else {
                format!("{total}")
            };
            compact_pill(
                ui,
                &count_label,
                10.5,
                false,
                palette.pill_bg.gamma_multiply(0.85),
                Stroke::NONE,
                palette.text_secondary,
                7.0,
                2.0,
            );
        }

        if state.settings.pomodoro_cycle_count > 0 {
            let accent = palette.accent_text();
            compact_pill(
                ui,
                &format!("今日 {}/4 轮", state.settings.pomodoro_cycle_count),
                10.0,
                false,
                accent.gamma_multiply(if palette.is_dark() { 0.16 } else { 0.11 }),
                Stroke::NONE,
                accent,
                7.0,
                2.0,
            );
        }

        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
            ui.spacing_mut().item_spacing.x = 5.0;

            let (add_rect, add_resp) = ui.allocate_exact_size(Vec2::splat(27.0), Sense::click());
            let add_bg = if add_resp.hovered() {
                palette.button_pressed_bg
            } else {
                palette.button_bg
            };
            ui.painter()
                .rect_filled(add_rect, CornerRadius::same(9), add_bg);
            paint_icon(
                ui.painter(),
                add_rect.shrink(6.8),
                VectorIcon::Plus,
                palette.button_text,
                1.75,
            );
            if add_resp.on_hover_text("添加待办").clicked() {
                actions.push(AppAction::OpenAddTodo);
            }

            if icon_button(
                ui,
                "todo_search_toggle",
                27.0,
                VectorIcon::Search,
                if state.search_open {
                    palette.accent_text()
                } else {
                    palette.text_secondary
                },
                palette.pill_bg,
                state
                    .search_open
                    .then_some(palette.accent_text().gamma_multiply(0.15)),
                "搜索待办",
            )
            .clicked()
            {
                state.search_open = !state.search_open;
                if !state.search_open {
                    state.search_query.clear();
                }
            }
        });
    });

    if state.search_open {
        ui.add_space(6.0);
        let search_focus_id = egui::Id::new("todo_search_focused");
        let focused: bool = ctx.data(|d| d.get_temp(search_focus_id).unwrap_or(false));
        let stroke = if focused {
            Stroke::new(1.2_f32, palette.button_bg)
        } else {
            Stroke::new(1.0_f32, palette.border)
        };
        Frame::NONE
            .fill(palette.card_bg)
            .stroke(stroke)
            .corner_radius(CornerRadius::same(11))
            .inner_margin(Margin::symmetric(9, 4))
            .show(ui, |ui| {
                ui.horizontal(|ui| {
                    let (icon_rect, _) = ui.allocate_exact_size(Vec2::splat(15.0), Sense::hover());
                    paint_icon(
                        ui.painter(),
                        icon_rect.shrink(1.5),
                        VectorIcon::Search,
                        palette.text_secondary,
                        1.4,
                    );
                    let resp = ui.add(
                        TextEdit::singleline(&mut state.search_query)
                            .hint_text("搜索待办标题或分类…")
                            .font(font_regular(12.0))
                            .frame(Frame::NONE)
                            .desired_width((ui.available_width() - 22.0).max(80.0)),
                    );
                    let is_focused = resp.has_focus();
                    ctx.data_mut(|d| d.insert_temp(search_focus_id, is_focused));

                    if !state.search_query.is_empty()
                        && icon_button(
                            ui,
                            "clear_search_btn",
                            18.0,
                            VectorIcon::Close,
                            palette.text_secondary,
                            palette.pill_bg,
                            None,
                            "清空搜索",
                        )
                        .clicked()
                    {
                        state.search_query.clear();
                    }
                });
            });
    }

    ui.add_space(8.0);

    // Clean inner white card container with symmetric bottom breathing room
    let remaining_h = (ui.available_height() - 12.0).max(160.0);
    rounded_card_frame(palette, palette.card_bg, 14.0)
        .inner_margin(Margin::symmetric(6, 6))
        .show(ui, |ui| {
            ui.set_min_size(Vec2::new(ui.available_width(), remaining_h));

            let filtered: Vec<TodoItem> = filter_todos(&state.todos, &state.search_query)
                .into_iter()
                .cloned()
                .collect();

            if state.todos.is_empty() {
                render_empty_todo_state(ui, palette, actions, &mut state.search_query, false);
                return;
            }
            if filtered.is_empty() {
                render_empty_todo_state(ui, palette, actions, &mut state.search_query, true);
                return;
            }

            let active_plan_id: Option<String> = state
                .active_focus
                .as_ref()
                .filter(|s| s.status.is_active())
                .and_then(|s| s.plan_id.clone());

            egui::ScrollArea::vertical()
                .id_salt("todo_list_scroll")
                .auto_shrink([false, false])
                .max_height(remaining_h - 12.0)
                .show(ui, |ui| {
                    ui.spacing_mut().item_spacing.y = 2.0;
                    let total_rows = filtered.len();
                    for (idx, todo) in filtered.iter().enumerate() {
                        render_todo_row(
                            ui,
                            ctx,
                            todo,
                            active_plan_id.as_deref(),
                            idx + 1 < total_rows,
                            state.settings.locked,
                            state.settings.animations_enabled,
                            palette,
                            actions,
                        );
                    }
                });
        });
}

fn render_empty_todo_state(
    ui: &mut Ui,
    palette: &crate::models::ThemePalette,
    actions: &mut Vec<AppAction>,
    search_query: &mut String,
    is_search_empty: bool,
) {
    ui.vertical_centered(|ui| {
        ui.add_space(52.0);
        let (icon_rect, _) = ui.allocate_exact_size(Vec2::splat(44.0), Sense::hover());
        ui.painter()
            .circle_filled(icon_rect.center(), 22.0, palette.pill_bg.gamma_multiply(0.8));
        paint_icon(
            ui.painter(),
            icon_rect.shrink(11.0),
            if is_search_empty {
                VectorIcon::Search
            } else {
                VectorIcon::Clock
            },
            palette.text_secondary,
            1.5,
        );
        ui.add_space(12.0);
        semibold_label(
            ui,
            if is_search_empty {
                "没有匹配的待办"
            } else {
                "此刻静好，暂无待办"
            },
            13.5,
            palette.text_primary,
        );
        ui.add_space(4.0);
        ui.label(regular_rich(
            if is_search_empty {
                "试试换个关键词，或查看全部待办"
            } else {
                "新建一项任务，轻点即可开启专注"
            },
            11.5,
            palette.text_secondary,
        ));
        ui.add_space(14.0);
        if is_search_empty {
            if secondary_capsule_button(ui, "显示全部待办", palette, Vec2::new(112.0, 30.0))
                .clicked()
            {
                search_query.clear();
            }
        } else if primary_capsule_button(ui, "+ 添加待办", palette, Vec2::new(112.0, 32.0))
            .clicked()
        {
            actions.push(AppAction::OpenAddTodo);
        }
    });
}

#[allow(clippy::too_many_arguments)]
fn render_todo_row(
    ui: &mut Ui,
    ctx: &egui::Context,
    todo: &TodoItem,
    active_plan_id: Option<&str>,
    show_divider: bool,
    locked: bool,
    animations_enabled: bool,
    palette: &crate::models::ThemePalette,
    actions: &mut Vec<AppAction>,
) {
    let is_active_plan = active_plan_id == Some(todo.id.as_str());
    let row_width = ui.available_width();
    let row_height = 50.0;
    let row_rect = ui
        .allocate_space(Vec2::new(row_width, row_height))
        .1;

    let row_hovered = ui.rect_contains_pointer(row_rect);
    let hover_t = animate_flag(
        ctx,
        ui.make_persistent_id(("todo_row_hover", &todo.id)),
        row_hovered,
        animations_enabled,
    );

    if hover_t > 0.01 {
        let alpha = (hover_t * 0.52 * 255.0).round() as u8;
        let bg = Color32::from_rgba_unmultiplied(
            palette.pill_bg.r(),
            palette.pill_bg.g(),
            palette.pill_bg.b(),
            alpha,
        );
        ui.painter().rect_filled(row_rect, CornerRadius::same(10), bg);
    } else if is_active_plan {
        let tint = palette
            .accent_text()
            .gamma_multiply(if palette.is_dark() { 0.09 } else { 0.055 });
        ui.painter()
            .rect_filled(row_rect, CornerRadius::same(10), tint);
    }

    // Subtle hairline divider between rows when not hovered
    if show_divider && hover_t < 0.25 {
        let y = row_rect.bottom();
        ui.painter().line_segment(
            [
                Pos2::new(row_rect.left() + 34.0, y),
                Pos2::new(row_rect.right() - 10.0, y),
            ],
            Stroke::new(0.8_f32, palette.border.gamma_multiply(0.55)),
        );
    }

    let inner = row_rect.shrink2(Vec2::new(8.0, 6.0));

    // 1. Left: 18x18 rounded checkbox (vertically centered)
    let cb_rect = Rect::from_center_size(
        Pos2::new(inner.left() + 9.0, inner.center().y),
        Vec2::splat(18.0),
    );
    let cb_resp = ui.interact(
        cb_rect.expand(3.0),
        ui.id().with(("todo_cb", &todo.id)),
        Sense::click(),
    );
    if todo.my_completed {
        ui.painter()
            .rect_filled(cb_rect, CornerRadius::same(6), palette.button_bg);
        paint_icon(
            ui.painter(),
            cb_rect.shrink(3.5),
            VectorIcon::Check,
            palette.button_text,
            1.7,
        );
    } else {
        let stroke_col = if cb_resp.hovered() {
            palette.button_bg
        } else {
            palette.border
        };
        ui.painter().rect_stroke(
            cb_rect,
            CornerRadius::same(6),
            Stroke::new(1.5_f32, stroke_col),
            StrokeKind::Inside,
        );
    }
    if cb_resp.on_hover_text("切换完成状态").clicked() {
        actions.push(AppAction::ToggleTodo {
            id: todo.id.clone(),
        });
    }

    // 2. Right: Fixed-position soft "开始" / "专注中" capsule (zero layout jitter!) + subtle hover "⋯"
    let start_w = if is_active_plan { 52.0 } else { 46.0 };
    let start_h = 25.0;
    let start_rect = Rect::from_center_size(
        Pos2::new(inner.right() - start_w * 0.5, inner.center().y),
        Vec2::new(start_w, start_h),
    );
    let start_resp = ui.interact(
        start_rect,
        ui.id().with(("todo_start", &todo.id)),
        Sense::click(),
    );
    let accent = palette.accent_text();
    let (start_fill, start_fg, start_label, start_tip) = if is_active_plan {
        let fill = if start_resp.is_pointer_button_down_on() || start_resp.hovered() {
            palette.button_pressed_bg
        } else {
            palette.button_bg
        };
        (fill, palette.button_text, "专注中", "返回当前专注")
    } else {
        let fill = if start_resp.is_pointer_button_down_on() {
            palette.button_pressed_bg
        } else if start_resp.hovered() || hover_t > 0.5 {
            palette.button_bg
        } else {
            accent.gamma_multiply(if palette.is_dark() { 0.16 } else { 0.11 })
        };
        let fg = if start_resp.hovered() || hover_t > 0.5 {
            palette.button_text
        } else {
            accent
        };
        (fill, fg, "开始", "开始该待办番茄钟")
    };
    ui.painter()
        .rect_filled(start_rect, CornerRadius::same(12), start_fill);
    paint_semibold_centered(ui.painter(), start_rect.center(), start_label, 11.0, start_fg);
    if start_resp.on_hover_text(start_tip).clicked() {
        if is_active_plan {
            actions.push(AppAction::SwitchView(AppView::FocusExpanded));
        } else {
            actions.push(AppAction::StartFocusFromTodo {
                todo_id: todo.id.clone(),
            });
        }
    }

    let ctx_menu_id = egui::Id::new("twinstudy_todo_row_context_menu");
    let mut text_right_edge = start_rect.left() - 8.0;

    // Quiet overflow "⋯" trigger on hover when unlocked (never shifts title when reserved subtly)
    if !locked && hover_t > 0.2 {
        let more_rect = Rect::from_center_size(
            Pos2::new(start_rect.left() - 14.0, inner.center().y),
            Vec2::splat(20.0),
        );
        let more_resp = ui.interact(
            more_rect,
            ui.id().with(("todo_more", &todo.id)),
            Sense::click(),
        );
        if more_resp.hovered() {
            ui.painter()
                .circle_filled(more_rect.center(), 10.0, palette.pill_bg);
        }
        paint_icon(
            ui.painter(),
            more_rect.shrink(4.0),
            VectorIcon::MoreDots,
            palette.text_secondary,
            1.4,
        );
        if more_resp.on_hover_text("编辑或删除").clicked() {
            ctx.data_mut(|d| {
                d.insert_temp(
                    ctx_menu_id,
                    (
                        todo.id.clone(),
                        Pos2::new(more_rect.left() - 88.0, more_rect.bottom() + 2.0),
                    ),
                )
            });
        }
        text_right_edge = more_rect.left() - 4.0;
    }

    // 3. Center: Strictly LEFT-ALIGNED title + quiet subtitle (duration · category)
    let text_left = cb_rect.right() + 10.0;
    let text_w = (text_right_edge - text_left).max(60.0);
    let max_chars = ((text_w / 12.8).floor() as usize).clamp(6, 16);
    let display_title = truncate_chars(&todo.title, max_chars);

    let title_color = if todo.my_completed {
        palette.text_secondary.gamma_multiply(0.82)
    } else {
        palette.text_primary
    };
    let title_galley = ui
        .painter()
        .layout_no_wrap(display_title, font_regular(13.5), title_color);
    let title_pos = Pos2::new(text_left, inner.top() + 2.0);
    let mesh_bounds = title_galley.mesh_bounds;
    ui.painter().galley(title_pos, title_galley, title_color);

    if todo.my_completed {
        let strike_y = title_pos.y + mesh_bounds.center().y + 2.3;
        ui.painter().line_segment(
            [
                Pos2::new(title_pos.x + mesh_bounds.left(), strike_y),
                Pos2::new(title_pos.x + mesh_bounds.right(), strike_y),
            ],
            Stroke::new(1.1_f32, palette.text_secondary.gamma_multiply(0.68)),
        );
    }

    // Quiet subtitle row (e.g. "已专注 25/45 分钟 · 专业课" or "自由正计时")
    let sub_text = format_todo_subtitle(todo);
    let sub_pos = Pos2::new(text_left, inner.bottom() - 14.0);
    let sub_clip = Rect::from_min_max(
        Pos2::new(text_left, inner.top()),
        Pos2::new(text_right_edge.max(text_left + 1.0), inner.bottom() + 2.0),
    );
    ui.painter().with_clip_rect(sub_clip).text(
        sub_pos,
        Align2::LEFT_TOP,
        sub_text,
        font_regular(10.5),
        palette.text_secondary.gamma_multiply(0.88),
    );

    if todo.title.chars().count() > max_chars {
        let hover_text_rect = Rect::from_min_max(
            Pos2::new(text_left, inner.top()),
            Pos2::new(text_right_edge, inner.bottom()),
        );
        let tip_resp = ui.interact(
            hover_text_rect,
            ui.id().with(("todo_tip", &todo.id)),
            Sense::hover(),
        );
        tip_resp.on_hover_text(&todo.title);
    }

    // 4. Right-click context menu on row (zero click stealing on primary buttons)
    let secondary_pos = ui.input(|i| {
        if i.pointer.secondary_clicked() {
            i.pointer.interact_pos().filter(|p| row_rect.contains(*p))
        } else {
            None
        }
    });
    if let Some(pos) = secondary_pos {
        ctx.data_mut(|d| d.insert_temp(ctx_menu_id, (todo.id.clone(), pos)));
    }

    let open_menu: Option<(String, Pos2)> = ctx.data(|d| d.get_temp(ctx_menu_id));
    if let Some((menu_todo_id, menu_pos)) = open_menu {
        if menu_todo_id == todo.id {
            let screen = ctx.content_rect();
            let menu_w = 114.0;
            let menu_h = if locked { 74.0 } else { 132.0 };
            let clamped_pos = Pos2::new(
                menu_pos
                    .x
                    .clamp(screen.left() + 8.0, (screen.right() - menu_w - 8.0).max(screen.left() + 8.0)),
                menu_pos
                    .y
                    .clamp(screen.top() + 8.0, (screen.bottom() - menu_h - 8.0).max(screen.top() + 8.0)),
            );
            let area_resp = egui::Area::new(ctx_menu_id.with(&todo.id))
                .order(egui::Order::Foreground)
                .fixed_pos(clamped_pos)
                .show(ctx, |ui| {
                    Frame::NONE
                        .fill(palette.card_bg)
                        .stroke(Stroke::new(1.0_f32, palette.border))
                        .corner_radius(CornerRadius::same(11))
                        .inner_margin(Margin::same(5))
                        .shadow(egui::Shadow {
                            offset: [0, 4],
                            blur: 14,
                            spread: 0,
                            color: Color32::from_black_alpha(32),
                        })
                        .show(ui, |ui| {
                            ui.set_min_width(menu_w - 10.0);
                            ui.spacing_mut().item_spacing.y = 2.0;
                            let mut close_menu = false;

                            if menu_action_item(
                                ui,
                                if is_active_plan { "返回专注" } else { "开始专注" },
                                if is_active_plan { VectorIcon::Clock } else { VectorIcon::Play },
                                palette.button_bg,
                                palette,
                            )
                            .clicked()
                            {
                                if is_active_plan {
                                    actions.push(AppAction::SwitchView(AppView::FocusExpanded));
                                } else {
                                    actions.push(AppAction::StartFocusFromTodo {
                                        todo_id: todo.id.clone(),
                                    });
                                }
                                close_menu = true;
                            }
                            if menu_action_item(
                                ui,
                                if todo.my_completed { "取消完成" } else { "标记完成" },
                                VectorIcon::Check,
                                palette.text_primary,
                                palette,
                            )
                            .clicked()
                            {
                                actions.push(AppAction::ToggleTodo {
                                    id: todo.id.clone(),
                                });
                                close_menu = true;
                            }
                            if !locked {
                                if menu_action_item(
                                    ui,
                                    "编辑待办",
                                    VectorIcon::Edit,
                                    palette.text_primary,
                                    palette,
                                )
                                .clicked()
                                {
                                    actions.push(AppAction::OpenEditTodo {
                                        id: todo.id.clone(),
                                    });
                                    close_menu = true;
                                }
                                if menu_action_item(
                                    ui,
                                    "删除待办",
                                    VectorIcon::Trash,
                                    palette.danger,
                                    palette,
                                )
                                .clicked()
                                {
                                    actions.push(AppAction::RequestDeleteTodo {
                                        id: todo.id.clone(),
                                        title: todo.title.clone(),
                                    });
                                    close_menu = true;
                                }
                            }
                            if close_menu || ui.input(|i| i.key_pressed(egui::Key::Escape)) {
                                ctx.data_mut(|d| d.remove::<(String, Pos2)>(ctx_menu_id));
                            }
                        });
                });
            let clicked_outside = secondary_pos.is_none()
                && ui.input(|i| {
                    i.pointer.any_pressed()
                        && i.pointer
                            .interact_pos()
                            .is_some_and(|p| !area_resp.response.rect.contains(p))
                });
            if clicked_outside {
                ctx.data_mut(|d| d.remove::<(String, Pos2)>(ctx_menu_id));
            }
        }
    }
}

fn menu_action_item(
    ui: &mut Ui,
    label: &str,
    icon: VectorIcon,
    color: Color32,
    palette: &crate::models::ThemePalette,
) -> egui::Response {
    let w = ui.available_width().max(100.0);
    let (rect, resp) = ui.allocate_exact_size(Vec2::new(w, 26.0), Sense::click());
    if resp.hovered() {
        ui.painter()
            .rect_filled(rect, CornerRadius::same(7), palette.pill_bg);
    }
    let icon_rect = Rect::from_center_size(
        Pos2::new(rect.left() + 14.0, rect.center().y),
        Vec2::splat(12.0),
    );
    paint_icon(ui.painter(), icon_rect, icon, color, 1.4);
    ui.painter().text(
        Pos2::new(rect.left() + 26.0, rect.center().y),
        Align2::LEFT_CENTER,
        label,
        font_regular(12.0),
        color,
    );
    resp
}

fn render_add_edit_todo_panel(
    ui: &mut Ui,
    state: &mut DesktopState,
    palette: &crate::models::ThemePalette,
    actions: &mut Vec<AppAction>,
) {
    let is_editing = state.editing_todo.editing_id.is_some();
    let trimmed_title = clamp_todo_title(&state.editing_todo.title);
    let can_save = !trimmed_title.is_empty() && !state.busy_flags.saving_todo;

    // Proper 3-zone header: left × / centered Bold title / right ✓ (NEVER clipped off-screen!)
    let header_rect = ui
        .allocate_space(Vec2::new(ui.available_width(), 30.0))
        .1;

    let cancel_rect = Rect::from_min_size(
        Pos2::new(header_rect.left(), header_rect.center().y - 14.0),
        Vec2::splat(28.0),
    );
    let cancel_resp = ui.interact(
        cancel_rect,
        ui.id().with("add_todo_cancel"),
        Sense::click(),
    );
    if cancel_resp.hovered() {
        ui.painter()
            .circle_filled(cancel_rect.center(), 13.5, palette.pill_bg);
    }
    paint_icon(
        ui.painter(),
        cancel_rect.shrink(7.0),
        VectorIcon::Close,
        palette.text_secondary,
        1.5,
    );
    if cancel_resp.on_hover_text("取消 (Esc)").clicked() {
        actions.push(AppAction::CancelTodoEditor);
    }

    paint_semibold_centered(
        ui.painter(),
        header_rect.center(),
        if is_editing { "编辑待办" } else { "添加待办" },
        15.5,
        palette.text_primary,
    );

    let ok_rect = Rect::from_min_size(
        Pos2::new(header_rect.right() - 28.0, header_rect.center().y - 14.0),
        Vec2::splat(28.0),
    );
    let ok_resp = ui.interact(ok_rect, ui.id().with("add_todo_save_top"), Sense::click());
    let ok_bg = if can_save {
        if ok_resp.hovered() {
            palette.button_pressed_bg
        } else {
            palette.button_bg
        }
    } else {
        palette.pill_bg
    };
    ui.painter()
        .rect_filled(ok_rect, CornerRadius::same(9), ok_bg);
    paint_icon(
        ui.painter(),
        ok_rect.shrink(7.0),
        VectorIcon::Check,
        if can_save {
            palette.button_text
        } else {
            palette.text_secondary
        },
        1.8,
    );
    if ok_resp
        .on_hover_text(if can_save { "保存待办" } else { "请输入待办名称" })
        .clicked()
        && can_save
    {
        state.editing_todo.title = trimmed_title.clone();
        actions.push(AppAction::SaveTodoEditor);
    }

    ui.add_space(6.0);

    let card_h = (ui.available_height() - 10.0).max(200.0);
    rounded_card_frame(palette, palette.card_bg, 14.0)
        .inner_margin(Margin::symmetric(13, 10))
        .show(ui, |ui| {
            ui.set_width(ui.available_width());
            egui::ScrollArea::vertical()
                .id_salt("add_todo_scroll")
                .auto_shrink([false, false])
                .max_height((card_h - 20.0).max(160.0))
                .show(ui, |ui| {
                    ui.set_width(ui.available_width());

                    // 1. Title field with focus-highlighted border
                    semibold_label(ui, "事项名称", 11.5, palette.text_secondary);
                    ui.add_space(4.0);

                    let title_focus_id = egui::Id::new("add_todo_title_focus");
                    let title_focused: bool = ui.ctx().data(|d| d.get_temp(title_focus_id).unwrap_or(false));
                    Frame::NONE
                        .fill(palette.canvas_bg)
                        .stroke(Stroke::new(
                            if title_focused { 1.4_f32 } else { 1.0_f32 },
                            if title_focused {
                                palette.button_bg
                            } else {
                                palette.border
                            },
                        ))
                        .corner_radius(CornerRadius::same(10))
                        .inner_margin(Margin::symmetric(10, 6))
                        .show(ui, |ui| {
                            let resp = ui.add(
                                TextEdit::singleline(&mut state.editing_todo.title)
                                    .hint_text("输入待办名称（1–40 字）")
                                    .font(font_regular(12.5))
                                    .char_limit(MAX_TODO_TITLE_CHARS)
                                    .frame(Frame::NONE)
                                    .desired_width(ui.available_width()),
                            );
                            let is_focused = resp.has_focus();
                            ui.ctx()
                                .data_mut(|d| d.insert_temp(title_focus_id, is_focused));
                            if resp.lost_focus()
                                && ui.input(|i| i.key_pressed(egui::Key::Enter))
                                && can_save
                            {
                                state.editing_todo.title =
                                    clamp_todo_title(&state.editing_todo.title);
                                actions.push(AppAction::SaveTodoEditor);
                            }
                        });

                    ui.add_space(8.0);

                    // 2. Segmented control: Pomodoro vs Free
                    semibold_label(ui, "计时模式", 11.5, palette.text_secondary);
                    ui.add_space(4.0);
                    Frame::NONE
                        .fill(palette.pill_bg.gamma_multiply(0.85))
                        .corner_radius(CornerRadius::same(10))
                        .inner_margin(Margin::same(3))
                        .show(ui, |ui| {
                            let total_w = ui.available_width();
                            let half_w = ((total_w - 4.0) * 0.5).max(80.0);
                            let is_free = state.editing_todo.is_free_mode;

                            ui.horizontal(|ui| {
                                ui.spacing_mut().item_spacing.x = 4.0;
                                if segmented_pill(
                                    ui,
                                    "倒计时 · 番茄钟",
                                    !is_free,
                                    Vec2::new(half_w, 24.0),
                                    palette,
                                )
                                .clicked()
                                {
                                    state.editing_todo.is_free_mode = false;
                                }
                                if segmented_pill(
                                    ui,
                                    "正计时 · 自由专注",
                                    is_free,
                                    Vec2::new(half_w, 24.0),
                                    palette,
                                )
                                .clicked()
                                {
                                    state.editing_todo.is_free_mode = true;
                                }
                            });
                        });

                    ui.add_space(8.0);

                    // 3. Duration slider + presets
                    let is_free = state.editing_todo.is_free_mode;
                    state.editing_todo.target_minutes = state
                        .editing_todo
                        .target_minutes
                        .clamp(MIN_TODO_MINUTES, MAX_TODO_MINUTES);

                    ui.horizontal(|ui| {
                        semibold_label(ui, "计划时长", 11.5, palette.text_secondary);
                        ui.with_layout(Layout::right_to_left(Align::Center), |ui| {
                            let bubble_text = if is_free {
                                "不限时长".to_string()
                            } else {
                                format!("{} 分钟", state.editing_todo.target_minutes)
                            };
                            let accent = palette.accent_text();
                            compact_pill(
                                ui,
                                &bubble_text,
                                10.5,
                                true,
                                if is_free {
                                    palette.pill_bg
                                } else {
                                    accent.gamma_multiply(if palette.is_dark() { 0.17 } else { 0.13 })
                                },
                                Stroke::NONE,
                                if is_free {
                                    palette.text_secondary
                                } else {
                                    accent
                                },
                                8.0,
                                1.5,
                            );
                        });
                    });

                    ui.add_space(2.0);
                    ui.add_enabled_ui(!is_free, |ui| {
                        let mut mins_f = state.editing_todo.target_minutes as f32;
                        if designer_slider_f32(
                            ui,
                            "todo_duration_slider",
                            &mut mins_f,
                            (MIN_TODO_MINUTES as f32)..=(MAX_TODO_MINUTES as f32),
                            5.0,
                            palette,
                        )
                        .changed()
                        {
                            state.editing_todo.target_minutes =
                                (mins_f.round() as i32).clamp(MIN_TODO_MINUTES, MAX_TODO_MINUTES);
                        }

                        ui.add_space(3.0);
                        ui.horizontal(|ui| {
                            ui.spacing_mut().item_spacing.x = 6.0;
                            let preset_w = ((ui.available_width() - 18.0) / 4.0).max(40.0);
                            for &mins in PLAN_TARGET_PRESETS {
                                let active = !is_free && state.editing_todo.target_minutes == mins;
                                let (rect, resp) = ui
                                    .allocate_exact_size(Vec2::new(preset_w, 23.0), Sense::click());
                                let fill = if active {
                                    palette.button_bg
                                } else if resp.hovered() {
                                    palette.border.gamma_multiply(0.7)
                                } else {
                                    palette.pill_bg
                                };
                                ui.painter()
                                    .rect_filled(rect, CornerRadius::same(9), fill);
                                ui.painter().text(
                                    rect.center(),
                                    Align2::CENTER_CENTER,
                                    format!("{mins}m"),
                                    if active { font_bold(11.0) } else { font_regular(11.0) },
                                    if active {
                                        palette.button_text
                                    } else {
                                        palette.text_primary
                                    },
                                );
                                if resp.clicked() {
                                    state.editing_todo.target_minutes = mins;
                                }
                            }
                        });
                    });

                    ui.add_space(8.0);

                    // 4. Category chips
                    semibold_label(ui, "分类标签", 11.5, palette.text_secondary);
                    ui.add_space(4.0);
                    ui.horizontal_wrapped(|ui| {
                        ui.spacing_mut().item_spacing = Vec2::new(5.0, 5.0);
                        for &cat in PLAN_CATEGORIES {
                            let selected = state.editing_todo.category == cat;
                            let galley = ui.painter().layout_no_wrap(
                                cat.to_string(),
                                if selected { font_bold(11.0) } else { font_regular(11.0) },
                                if selected {
                                    palette.button_text
                                } else {
                                    palette.text_primary
                                },
                            );
                            let sz = Vec2::new((galley.size().x + 15.0).ceil(), 21.0);
                            let (rect, resp) = ui.allocate_exact_size(sz, Sense::click());
                            let fill = if selected {
                                palette.button_bg
                            } else if resp.hovered() {
                                palette.border.gamma_multiply(0.7)
                            } else {
                                palette.pill_bg
                            };
                            ui.painter()
                                .rect_filled(rect, CornerRadius::same(10), fill);
                            let pos = Pos2::new(
                                rect.center().x - galley.size().x * 0.5,
                                rect.center().y - galley.size().y * 0.5,
                            );
                            ui.painter().galley(
                                pos,
                                galley,
                                if selected {
                                    palette.button_text
                                } else {
                                    palette.text_primary
                                },
                            );
                            if resp.clicked() {
                                state.editing_todo.category = cat.to_string();
                            }
                        }
                    });

                    ui.add_space(10.0);

                    // 5. Clear bottom primary save button (visible without scrolling!)
                    let save_label = if is_editing { "保存修改" } else { "创建待办" };
                    ui.add_enabled_ui(can_save, |ui| {
                        let w = ui.available_width();
                        if primary_capsule_button(ui, save_label, palette, Vec2::new(w, 32.0))
                            .clicked()
                            && can_save
                        {
                            state.editing_todo.title = trimmed_title;
                            actions.push(AppAction::SaveTodoEditor);
                        }
                    });
                });
        });
}

fn segmented_pill(
    ui: &mut Ui,
    label: &str,
    selected: bool,
    size: Vec2,
    palette: &crate::models::ThemePalette,
) -> egui::Response {
    let (rect, resp) = ui.allocate_exact_size(size, Sense::click());
    let fill = if selected {
        palette.card_bg
    } else if resp.hovered() {
        palette.card_bg.gamma_multiply(0.45)
    } else {
        Color32::TRANSPARENT
    };
    let stroke = if selected {
        Stroke::new(0.8_f32, palette.border.gamma_multiply(0.7))
    } else {
        Stroke::NONE
    };
    ui.painter()
        .rect(rect, CornerRadius::same(8), fill, stroke, StrokeKind::Inside);
    ui.painter().text(
        rect.center(),
        Align2::CENTER_CENTER,
        label,
        if selected { font_bold(11.0) } else { font_regular(11.0) },
        if selected {
            palette.accent_text()
        } else {
            palette.text_secondary
        },
    );
    resp
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample_todo(id: &str, title: &str, category: &str, free: bool, mins: i32) -> TodoItem {
        TodoItem {
            id: id.to_string(),
            couple_id: None,
            creator_id: "u1".to_string(),
            scope: "personal".to_string(),
            title: title.to_string(),
            category: category.to_string(),
            target_minutes: mins,
            due_date: "2026-12-06".to_string(),
            note: if free { "[free]".to_string() } else { String::new() },
            my_completed: false,
            partner_completed: false,
            my_focused_minutes: 0,
            partner_focused_minutes: 0,
            created_at: 0.0,
            is_local_only: true,
            prefer_free_mode: free,
            timer_mode: if free { "free" } else { "pomodoro" }.to_string(),
        }
    }

    #[test]
    fn filter_todos_matches_title_and_category_case_insensitively() {
        let items = vec![
            sample_todo("1", "高数极限练习", "专业课", false, 25),
            sample_todo("2", "English Reading", "英语", true, 25),
            sample_todo("3", "LeetCode 刷题", "刷题", false, 45),
        ];

        assert_eq!(filter_todos(&items, "").len(), 3);
        let english = filter_todos(&items, "english");
        assert_eq!(english.len(), 1);
        assert_eq!(english[0].id, "2");

        let by_cat = filter_todos(&items, "刷题");
        assert_eq!(by_cat.len(), 1);
        assert_eq!(by_cat[0].id, "3");
    }

    #[test]
    fn filter_todos_orders_uncompleted_before_completed() {
        let mut done1 = sample_todo("1", "英语单词", "英语", false, 25);
        done1.my_completed = true;
        let open1 = sample_todo("2", "英语阅读", "英语", true, 0);
        let mut done2 = sample_todo("3", "英语听力", "英语", false, 30);
        done2.my_completed = true;
        let open2 = sample_todo("4", "高数习题", "专业课", false, 45);
        let items = vec![done1, open1, done2, open2];

        let all_ids: Vec<&str> = filter_todos(&items, "").iter().map(|t| t.id.as_str()).collect();
        assert_eq!(all_ids, vec!["2", "4", "1", "3"]);

        let eng_ids: Vec<&str> = filter_todos(&items, "英语").iter().map(|t| t.id.as_str()).collect();
        assert_eq!(eng_ids, vec!["2", "1", "3"]);
    }

    #[test]
    fn format_todo_subtitle_shows_focused_minutes_progress() {
        let mut pomo = sample_todo("1", "高数", "专业课", false, 45);
        assert_eq!(format_todo_subtitle(&pomo), "45 分钟 · 专业课");
        pomo.my_focused_minutes = 25;
        assert_eq!(format_todo_subtitle(&pomo), "已专注 25/45 分钟 · 专业课");

        let mut pomo_other = sample_todo("2", "复盘", "其他", false, 30);
        pomo_other.my_focused_minutes = 10;
        assert_eq!(format_todo_subtitle(&pomo_other), "已专注 10/30 分钟");

        let mut free = sample_todo("3", "泛读", "阅读", true, 0);
        assert_eq!(format_todo_subtitle(&free), "自由正计时 · 阅读");
        free.my_focused_minutes = 12;
        assert_eq!(format_todo_subtitle(&free), "自由正计时 · 已专注 12 分钟 · 阅读");

        let mut free_other = sample_todo("4", "自习", "其他", true, 0);
        assert_eq!(format_todo_subtitle(&free_other), "自由正计时");
        free_other.my_focused_minutes = 8;
        assert_eq!(format_todo_subtitle(&free_other), "自由正计时 · 已专注 8 分钟");
    }

    #[test]
    fn title_clamping_and_duration_badge_formatting() {
        let long =
            "一二三四五六七八九十一二三四五六七八九十一二三四五六七八九十一二三四五六七八九十EXTRA";
        let clamped = clamp_todo_title(long);
        assert_eq!(clamped.chars().count(), 40);
        assert!(!clamped.contains("EXTRA"));

        let pomo = sample_todo("1", "A", "其他", false, 45);
        assert_eq!(format_duration_badge(&pomo), "45min");
        let free = sample_todo("2", "B", "其他", true, 25);
        assert_eq!(format_duration_badge(&free), "正计时");
    }
}
