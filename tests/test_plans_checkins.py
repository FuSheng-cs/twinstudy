import pytest

from server import db


def test_personal_shared_plans_and_permissions(api, register, pair, plan):
    a = register()
    plan(a, "shared", 409)
    personal = plan(a)
    assert personal["target_minutes"] == 45 and personal["couple_id"] is None
    solo_toggle = api("POST", f"/plans/{personal['id']}/toggle", a)
    assert solo_toggle["points_delta"] == 5 and solo_toggle["my_starlight_points"] == 5
    assert solo_toggle["shared_starlight_points"] == 0
    a, b = pair(a)
    mine, theirs, shared = plan(a), plan(b), plan(b, "shared")
    result = api("GET", "/plans", a)
    assert {t["id"] for t in result["my_tasks"]} == {personal["id"], mine["id"]}
    assert [t["id"] for t in result["partner_tasks"]] == [theirs["id"]]
    assert [t["id"] for t in result["shared_tasks"]] == [shared["id"]]
    path = "/plans/" + theirs["id"]
    api("POST", path + "/toggle", a, status=403)
    api("DELETE", path, a, status=403)
    api("PATCH", path, a, {"title": "无权"}, 403)
    path = "/plans/" + shared["id"]
    changes = {"title": "看书", "category": "英语", "target_minutes": 55, "note": "精读"}
    updated = api("PATCH", path, a, changes)["task"]
    assert all(updated[k] == v for k, v in changes.items())
    stranger = register()
    api("PATCH", path, stranger, changes, 403)
    assert api("DELETE", path, a) == {"ok": True}
    api("POST", path + "/toggle", b, status=404)


def test_independent_shared_checkins_and_retry(api, pair, plan):
    a, b = pair()
    path = "/plans/" + plan(a, "shared")["id"] + "/toggle"
    first = api("POST", path, a, {"completed": True})
    assert (first["points_delta"], first["starlight_points"], first["my_starlight_points"]) == (5, 5, 5)
    assert first["shared_starlight_points"] == 0
    assert first["task"]["my_completed"] and not first["task"]["partner_completed"]
    assert api("POST", path, a, {"completed": True})["points_delta"] == 0
    assert api("GET", "/plans", b)["shared_tasks"][0]["partner_completed"]
    second = api("POST", path, b)
    assert second["task"]["my_completed"] and second["task"]["partner_completed"]
    # Independent pools: B has 5 personal points, shared pool remains 0.
    assert (second["starlight_points"], second["my_starlight_points"], second["shared_starlight_points"]) == (5, 5, 0)
    undo = api("POST", path, a, {"completed": False})
    assert (undo["points_delta"], undo["starlight_points"], undo["my_starlight_points"]) == (-5, 0, 0)
    assert not undo["task"]["my_completed"] and undo["task"]["partner_completed"]
    assert api("POST", path, a, {"completed": False})["points_delta"] == 0
    overview = api("GET", "/couple/overview", a)
    assert [overview[k]["today_tasks_done"] for k in ("me", "partner")] == [0, 1]
    assert [overview[k]["today_tasks_total"] for k in ("me", "partner")] == [1, 1]
    assert overview["couple"]["my_starlight_points"] == 0
    assert overview["couple"]["partner_starlight_points"] == 5
    assert overview["couple"]["shared_starlight_points"] == 0
    assert overview["couple"]["total_starlight_earned"] == 5


def test_undo_after_spending_clamps_balance(api, pair, plan):
    a, b = pair()
    first = "/plans/" + plan(a)["id"] + "/toggle"
    second = "/plans/" + plan(a)["id"] + "/toggle"
    api("POST", first, a, {"completed": True})
    api("POST", second, a, {"completed": True})
    reward = api("POST", "/rewards", b, {"title": "约会", "cost_points": 10, "pool_type": "personal"}, 201)["reward"]
    api("POST", f"/rewards/{reward['id']}/redeem", a)
    assert api("POST", first, a, {"completed": False})["starlight_points"] == 0
    assert api("POST", second, a, {"completed": False})["starlight_points"] == 0
    with db.connect() as conn:
        assert tuple(conn.execute("SELECT starlight_points,total_starlight_earned FROM couples").fetchone()) == (0, 0)
        assert tuple(conn.execute("SELECT starlight_points,total_starlight_earned FROM users WHERE id=?", (a["user"]["id"],)).fetchone()) == (0, 0)
        assert conn.execute("SELECT COUNT(*) FROM plan_checkins").fetchone()[0] == 0


def test_concurrent_checkin_retries_award_once(api, pair, plan, race):
    a, _ = pair()
    path = "/plans/" + plan(a)["id"] + "/toggle"
    def complete():
        return api("POST", path, a, {"completed": True})
    results = race(complete, complete)
    assert sorted(result["points_delta"] for result in results) == [0, 5]
    assert all(result["starlight_points"] == 5 for result in results)


def test_plan_checkin_daily_reward_cap_and_next_day_reset(api, pair, plan, clock):
    a, b = pair()
    tasks = [plan(a, title=f"任务{i}") for i in range(5)]
    for i in range(3):
        res = api("POST", f"/plans/{tasks[i]['id']}/toggle", a, {"completed": True})
        assert res["points_delta"] == 5
    # 4th check-in on same day succeeds visually but awards 0 points.
    fourth = api("POST", f"/plans/{tasks[3]['id']}/toggle", a, {"completed": True})
    assert fourth["task"]["my_completed"] is True
    assert (fourth["points_delta"], fourth["starlight_points"]) == (0, 15)

    # Unchecking the non-rewarded 4th plan does not deduct points.
    undo_fourth = api("POST", f"/plans/{tasks[3]['id']}/toggle", a, {"completed": False})
    assert (undo_fourth["points_delta"], undo_fourth["starlight_points"]) == (0, 15)

    # Unchecking a rewarded plan frees one daily reward slot for another plan.
    undo_first = api("POST", f"/plans/{tasks[0]['id']}/toggle", a, {"completed": False})
    assert (undo_first["points_delta"], undo_first["starlight_points"]) == (-5, 10)
    fifth = api("POST", f"/plans/{tasks[4]['id']}/toggle", a, {"completed": True})
    assert (fifth["points_delta"], fifth["starlight_points"]) == (5, 15)

    # Partner has an independent daily quota of 3 rewarded check-ins and an independent pool.
    partner_task = plan(b, title="伴侣计划")
    partner_res = api("POST", f"/plans/{partner_task['id']}/toggle", b, {"completed": True})
    assert (partner_res["points_delta"], partner_res["my_starlight_points"], partner_res["shared_starlight_points"]) == (5, 5, 0)

    # Next local day resets user A's daily cap.
    clock.advance(24 * 3600)
    next_day_task = plan(a, title="次日计划", due_date=clock.day)
    next_day_res = api("POST", f"/plans/{next_day_task['id']}/toggle", a, {"completed": True})
    assert (next_day_res["points_delta"], next_day_res["my_starlight_points"]) == (5, 20)


@pytest.mark.parametrize("bad", ["2026-02-29", "20261204", "2026-13-01", "2026-1-01", "", "2026-W01-1"])
def test_real_calendar_dates(api, register, plan, bad):
    a = register()
    plan(a, due_date=bad, status=422)
    for path in ("/plans", "/couple/overview"):
        api("GET", path, a, params={"date": bad}, status=422)
    assert api("GET", "/plans", a, params={"date": "2024-02-29"})["date"] == "2024-02-29"


def test_retried_plan_creation_is_scoped_to_user_and_content(api, pair):
    a, b = pair()
    headers = {"Idempotency-Key": "00565ee3-ec85-41bd-97de-591403c03c8b"}
    data = {"title": "复习网络协议", "category": "专业课", "scope": "shared", "target_minutes": 45}

    def create(actor):
        return api("POST", "/plans", actor, data, status=201, headers=headers)["task"]

    original = create(a)
    assert create(a)["id"] == original["id"]
    assert len(api("GET", "/plans", b)["shared_tasks"]) == 1
    assert create(b)["id"] != original["id"]
    api("POST", "/plans", a, {**data, "title": "另一项计划"}, status=409, headers=headers)
    api("POST", "/plans", a, {**data, "timer_mode": "free", "target_minutes": 0}, status=409, headers=headers)


def test_free_timer_plans_lifecycle_and_permissions(api, register, pair, clock):
    a = register()
    # Solo user creates free-timer plan omitting target_minutes -> normalized to 0.
    solo_free = api("POST", "/plans", a, {
        "title": "自由阅读",
        "category": "阅读",
        "scope": "personal",
        "timer_mode": "free",
        "due_date": clock.day,
    }, 201)["task"]
    assert solo_free["timer_mode"] == "free"
    assert solo_free["target_minutes"] == 0

    # Pomodoro plan with target_minutes < 5 rejected with 422.
    api("POST", "/plans", a, {
        "title": "无效番茄",
        "category": "阅读",
        "scope": "personal",
        "timer_mode": "pomodoro",
        "target_minutes": 0,
        "due_date": clock.day,
    }, 422)

    # Free-timer plan passing target_minutes=45 normalizes to 0.
    a, b = pair(a)
    paired_free = api("POST", "/plans", a, {
        "title": "个人自由复习",
        "category": "数学",
        "scope": "personal",
        "timer_mode": "free",
        "due_date": clock.day,
    }, 201)["task"]
    shared_free = api("POST", "/plans", a, {
        "title": "自由刷题",
        "category": "刷题",
        "scope": "shared",
        "timer_mode": "free",
        "target_minutes": 45,
        "due_date": clock.day,
    }, 201)["task"]
    assert shared_free["timer_mode"] == "free"
    assert shared_free["target_minutes"] == 0

    # Visible to partner in shared_tasks and partner_tasks (pre-pair solo plan remains private).
    plans_b = api("GET", "/plans", b)
    assert any(t["id"] == shared_free["id"] and t["timer_mode"] == "free" for t in plans_b["shared_tasks"])
    assert any(t["id"] == paired_free["id"] and t["timer_mode"] == "free" for t in plans_b["partner_tasks"])
    assert all(t["id"] != solo_free["id"] for t in plans_b["partner_tasks"])

    # Check-in awards +5 personal points and focus/start in free mode links plan cleanly.
    checked = api("POST", f"/plans/{shared_free['id']}/toggle", a, {"completed": True})
    assert checked["points_delta"] == 5 and checked["my_starlight_points"] == 5
    session = api("POST", "/focus/start", a, {
        "subject": "自由刷题",
        "mode": "free",
        "planned_minutes": 0,
        "plan_id": shared_free["id"],
    }, 201)["session"]
    assert session["mode"] == "free" and session["plan_id"] == shared_free["id"]

    # Editing title on free plan preserves free mode & target_minutes=0.
    edited_title = api("PATCH", f"/plans/{shared_free['id']}", b, {"title": "自由刷题二轮"})["task"]
    assert edited_title["timer_mode"] == "free" and edited_title["target_minutes"] == 0

    # Switching free -> pomodoro requires valid target_minutes (5..480).
    api("PATCH", f"/plans/{shared_free['id']}", a, {"timer_mode": "pomodoro"}, 422)
    to_pomo = api("PATCH", f"/plans/{shared_free['id']}", a, {"timer_mode": "pomodoro", "target_minutes": 30})["task"]
    assert to_pomo["timer_mode"] == "pomodoro" and to_pomo["target_minutes"] == 30

    # Switching pomodoro -> free clears target_minutes back to 0.
    back_free = api("PATCH", f"/plans/{shared_free['id']}", b, {"timer_mode": "free"})["task"]
    assert back_free["timer_mode"] == "free" and back_free["target_minutes"] == 0

    # Unbind hides shared plan, preserves personal free plans.
    api("POST", "/couple/unbind", a)
    plans_a_after = api("GET", "/plans", a)
    assert {t["id"] for t in plans_a_after["my_tasks"]} == {solo_free["id"], paired_free["id"]}
    assert all(t["timer_mode"] == "free" for t in plans_a_after["my_tasks"])
    assert not api("GET", "/plans", b)["shared_tasks"]


def test_initialize_migrates_legacy_plans_timer_mode(tmp_path, monkeypatch):
    import sqlite3
    from contextlib import closing
    from server import config

    legacy = tmp_path / "legacy_plans.db"
    monkeypatch.setattr(config, "TWINSTUDY_DB", legacy)
    with closing(sqlite3.connect(legacy)) as conn:
        conn.executescript(
            """
            CREATE TABLE couples (
                id TEXT PRIMARY KEY, created_at REAL NOT NULL,
                status TEXT NOT NULL DEFAULT 'active',
                starlight_points INTEGER NOT NULL DEFAULT 0,
                total_starlight_earned INTEGER NOT NULL DEFAULT 0,
                co_study_total_seconds REAL NOT NULL DEFAULT 0,
                co_study_credited_minutes INTEGER NOT NULL DEFAULT 0
            );
            CREATE TABLE users (
                id TEXT PRIMARY KEY, username TEXT NOT NULL UNIQUE COLLATE NOCASE,
                password_hash TEXT NOT NULL, display_name TEXT NOT NULL, avatar_emoji TEXT NOT NULL,
                study_goal TEXT NOT NULL, daily_target_minutes INTEGER NOT NULL DEFAULT 60,
                couple_id TEXT REFERENCES couples(id), created_at REAL NOT NULL,
                starlight_points INTEGER NOT NULL DEFAULT 0,
                total_starlight_earned INTEGER NOT NULL DEFAULT 0
            );
            CREATE TABLE plans (
                id TEXT PRIMARY KEY, couple_id TEXT REFERENCES couples(id),
                creator_id TEXT NOT NULL REFERENCES users(id), scope TEXT NOT NULL,
                title TEXT NOT NULL, category TEXT NOT NULL, target_minutes INTEGER NOT NULL,
                due_date TEXT NOT NULL, note TEXT NOT NULL, created_at REAL NOT NULL
            );
            """
        )
        conn.execute("INSERT INTO users VALUES ('u1', 'a', 'h', 'A', '🦊', '', 60, NULL, 1000.0, 0, 0)")
        conn.execute("INSERT INTO plans VALUES ('p_pomo', NULL, 'u1', 'personal', '高数', '数学', 45, '2026-12-10', '普通备注', 1001.0)")
        conn.execute("INSERT INTO plans VALUES ('p_free', NULL, 'u1', 'personal', '读书', '阅读', 25, '2026-12-10', '[free] 慢慢看', 1002.0)")
        conn.commit()

    db.initialize()
    with db.connect() as conn:
        rows = {
            r["id"]: (r["timer_mode"], r["target_minutes"], r["note"])
            for r in conn.execute("SELECT id, timer_mode, target_minutes, note FROM plans").fetchall()
        }
    assert rows == {
        "p_pomo": ("pomodoro", 45, "普通备注"),
        "p_free": ("free", 0, "慢慢看"),
    }
    # Re-running initialize() is strictly idempotent.
    db.initialize()
    with db.connect() as conn:
        rows2 = {
            r["id"]: (r["timer_mode"], r["target_minutes"], r["note"])
            for r in conn.execute("SELECT id, timer_mode, target_minutes, note FROM plans").fetchall()
        }
        idx_cols = [r["name"] for r in conn.execute("PRAGMA index_info(ix_focus_plan_user)").fetchall()]
    assert rows2 == rows
    assert idx_cols == ["plan_id", "user_id", "status"]


def test_plan_focused_minutes_across_endpoints_and_perspectives(api, register, pair, plan, start, clock):
    # 1. Unpaired perspective: cumulative minutes across completed sessions, ignoring running/paused/abandoned.
    a = register()
    solo_plan = plan(a, title="独学高数", target_minutes=45)
    assert solo_plan["my_focused_minutes"] == 0
    assert solo_plan["partner_focused_minutes"] == 0

    # Completed 12m session
    s1 = start(a, mode="pomodoro", minutes=25, plan_id=solo_plan["id"])
    clock.advance(12 * 60)
    api("POST", f"/focus/{s1['id']}/finish", a)

    # Abandoned 10m session must be ignored
    s_abandoned = start(a, mode="free", plan_id=solo_plan["id"])
    clock.advance(10 * 60)
    api("POST", f"/focus/{s_abandoned['id']}/abandon", a)

    # Running and paused sessions must be ignored until completed
    s2 = start(a, mode="free", plan_id=solo_plan["id"])
    clock.advance(8 * 60)
    assert api("GET", "/plans", a)["my_tasks"][0]["my_focused_minutes"] == 12
    assert api("GET", "/plans", a)["my_tasks"][0]["partner_focused_minutes"] == 0
    api("POST", f"/focus/{s2['id']}/heartbeat", a, {"action": "pause"})
    assert api("PATCH", f"/plans/{solo_plan['id']}", a, {"note": "进行中"})["task"]["my_focused_minutes"] == 12
    toggle_on = api("POST", f"/plans/{solo_plan['id']}/toggle", a, {"completed": True})["task"]
    assert (toggle_on["my_focused_minutes"], toggle_on["partner_focused_minutes"]) == (12, 0)
    toggle_off = api("POST", f"/plans/{solo_plan['id']}/toggle", a, {"completed": False})["task"]
    assert (toggle_off["my_focused_minutes"], toggle_off["partner_focused_minutes"]) == (12, 0)

    # Finish s2 (8m accumulated) -> total 20m
    api("POST", f"/focus/{s2['id']}/finish", a)
    assert api("GET", "/plans", a)["my_tasks"][0]["my_focused_minutes"] == 20

    # Idempotent POST /plans replay also includes focused-minutes fields
    idem = {"Idempotency-Key": "7f3f9f60-6a96-4f6a-99cc-6b1ef6d776a1"}
    idem_body = {"title": "幂等计划", "category": "英语", "scope": "personal", "target_minutes": 30, "due_date": clock.day}
    created_idem = api("POST", "/plans", a, idem_body, status=201, headers=idem)["task"]
    replayed_idem = api("POST", "/plans", a, idem_body, status=201, headers=idem)["task"]
    assert (created_idem["my_focused_minutes"], created_idem["partner_focused_minutes"]) == (0, 0)
    assert (replayed_idem["my_focused_minutes"], replayed_idem["partner_focused_minutes"]) == (0, 0)

    # 2. Paired perspectives (self A & partner B)
    a, b = pair(a)
    a_personal = plan(a, title="A个人计划", target_minutes=30)
    b_personal = plan(b, title="B个人计划", target_minutes=25)
    shared = plan(a, scope="shared", title="共同刷题", timer_mode="free", target_minutes=0)
    assert (shared["my_focused_minutes"], shared["partner_focused_minutes"]) == (0, 0)

    # A: 15m + 10m completed + 20m abandoned + 30s (<1m) completed on shared = 25m
    sa1 = start(a, mode="free", plan_id=shared["id"])
    clock.advance(15 * 60)
    api("POST", f"/focus/{sa1['id']}/finish", a)
    sa2 = start(a, mode="free", plan_id=shared["id"])
    clock.advance(10 * 60)
    api("POST", f"/focus/{sa2['id']}/finish", a)
    sa_ab = start(a, mode="free", plan_id=shared["id"])
    clock.advance(20 * 60)
    api("POST", f"/focus/{sa_ab['id']}/abandon", a)
    sa_short = start(a, mode="free", plan_id=shared["id"])
    clock.advance(30)
    api("POST", f"/focus/{sa_short['id']}/finish", a)

    # B: 7m + 13m completed + 5m still running on shared = 20m (running 5m excluded)
    sb1 = start(b, mode="free", plan_id=shared["id"])
    clock.advance(7 * 60)
    api("POST", f"/focus/{sb1['id']}/finish", b)
    sb2 = start(b, mode="free", plan_id=shared["id"])
    clock.advance(13 * 60)
    api("POST", f"/focus/{sb2['id']}/finish", b)
    sb_run = start(b, mode="free", plan_id=shared["id"])
    clock.advance(5 * 60)

    # Personal plans while paired
    sa_p = start(a, mode="pomodoro", minutes=30, plan_id=a_personal["id"])
    clock.advance(18 * 60)
    api("POST", f"/focus/{sa_p['id']}/finish", a)
    # Wait: B already has sb_run active, finish sb_run AFTER checking running exclusion!

    plans_a = api("GET", "/plans", a)
    by_id_a = {t["id"]: t for group in ("my_tasks", "partner_tasks", "shared_tasks") for t in plans_a[group]}
    assert (by_id_a[solo_plan["id"]]["my_focused_minutes"], by_id_a[solo_plan["id"]]["partner_focused_minutes"]) == (20, 0)
    assert (by_id_a[a_personal["id"]]["my_focused_minutes"], by_id_a[a_personal["id"]]["partner_focused_minutes"]) == (18, 0)
    assert (by_id_a[b_personal["id"]]["my_focused_minutes"], by_id_a[b_personal["id"]]["partner_focused_minutes"]) == (0, 0)
    assert (by_id_a[shared["id"]]["my_focused_minutes"], by_id_a[shared["id"]]["partner_focused_minutes"]) == (25, 20)

    plans_b = api("GET", "/plans", b)
    by_id_b = {t["id"]: t for group in ("my_tasks", "partner_tasks", "shared_tasks") for t in plans_b[group]}
    assert solo_plan["id"] not in by_id_b
    assert (by_id_b[a_personal["id"]]["my_focused_minutes"], by_id_b[a_personal["id"]]["partner_focused_minutes"]) == (0, 18)
    assert (by_id_b[shared["id"]]["my_focused_minutes"], by_id_b[shared["id"]]["partner_focused_minutes"]) == (20, 25)

    # PATCH and toggle return consistent focused minutes from both self and partner views
    patched_a = api("PATCH", f"/plans/{shared['id']}", a, {"note": "冲刺"})["task"]
    assert (patched_a["my_focused_minutes"], patched_a["partner_focused_minutes"]) == (25, 20)
    toggled_b = api("POST", f"/plans/{shared['id']}/toggle", b, {"completed": True})["task"]
    assert (toggled_b["my_focused_minutes"], toggled_b["partner_focused_minutes"]) == (20, 25)

    # Finish B's running session (5m + 18m = 23m elapsed) and add 9m on B's personal plan
    api("POST", f"/focus/{sb_run['id']}/finish", b)
    sb_p = start(b, mode="pomodoro", minutes=25, plan_id=b_personal["id"])
    clock.advance(9 * 60)
    api("POST", f"/focus/{sb_p['id']}/finish", b)

    plans_a2 = api("GET", "/plans", a)
    by_id_a2 = {t["id"]: t for group in ("my_tasks", "partner_tasks", "shared_tasks") for t in plans_a2[group]}
    assert (by_id_a2[shared["id"]]["my_focused_minutes"], by_id_a2[shared["id"]]["partner_focused_minutes"]) == (25, 43)
    assert (by_id_a2[b_personal["id"]]["my_focused_minutes"], by_id_a2[b_personal["id"]]["partner_focused_minutes"]) == (0, 9)

    # 3. Unbound perspective: shared & partner tasks hidden; personal focused minutes preserved with partner=0
    api("POST", "/couple/unbind", a)
    after_a = api("GET", "/plans", a)
    assert after_a["partner_tasks"] == [] and after_a["shared_tasks"] == []
    my_after_a = {t["id"]: t for t in after_a["my_tasks"]}
    assert (my_after_a[solo_plan["id"]]["my_focused_minutes"], my_after_a[solo_plan["id"]]["partner_focused_minutes"]) == (20, 0)
    assert (my_after_a[a_personal["id"]]["my_focused_minutes"], my_after_a[a_personal["id"]]["partner_focused_minutes"]) == (18, 0)
    patched_unbound = api("PATCH", f"/plans/{a_personal['id']}", a, {"note": "解绑后继续"})["task"]
    assert (patched_unbound["my_focused_minutes"], patched_unbound["partner_focused_minutes"]) == (18, 0)
    toggled_unbound = api("POST", f"/plans/{a_personal['id']}/toggle", a, {"completed": True})["task"]
    assert (toggled_unbound["my_focused_minutes"], toggled_unbound["partner_focused_minutes"]) == (18, 0)

    after_b = api("GET", "/plans", b)
    assert after_b["partner_tasks"] == [] and after_b["shared_tasks"] == []
    assert [(t["id"], t["my_focused_minutes"], t["partner_focused_minutes"]) for t in after_b["my_tasks"]] == [
        (b_personal["id"], 9, 0)
    ]

    # Re-pairing A with a new partner C keeps A's historical personal minutes private & partner_focused_minutes=0
    a, c = pair(a)
    c_plans = api("GET", "/plans", c)
    assert c_plans["partner_tasks"] == [] and c_plans["shared_tasks"] == []
    a_with_c = {t["id"]: t for t in api("GET", "/plans", a)["my_tasks"]}
    assert (a_with_c[a_personal["id"]]["my_focused_minutes"], a_with_c[a_personal["id"]]["partner_focused_minutes"]) == (18, 0)
