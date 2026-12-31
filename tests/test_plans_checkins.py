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
    assert rows2 == rows
