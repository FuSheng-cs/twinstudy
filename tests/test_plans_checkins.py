import pytest

from server import db


def test_personal_shared_plans_and_permissions(api, register, pair, plan):
    a = register()
    plan(a, "shared", 409)
    personal = plan(a)
    assert personal["target_minutes"] == 45 and personal["couple_id"] is None
    assert api("POST", f"/plans/{personal['id']}/toggle", a)["points_delta"] == 0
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
    assert (first["points_delta"], first["starlight_points"]) == (10, 10)
    assert first["task"]["my_completed"] and not first["task"]["partner_completed"]
    assert api("POST", path, a, {"completed": True})["points_delta"] == 0
    assert api("GET", "/plans", b)["shared_tasks"][0]["partner_completed"]
    second = api("POST", path, b)
    assert second["task"]["my_completed"] and second["task"]["partner_completed"]
    assert second["starlight_points"] == 20
    undo = api("POST", path, a, {"completed": False})
    assert (undo["points_delta"], undo["starlight_points"]) == (-10, 10)
    assert not undo["task"]["my_completed"] and undo["task"]["partner_completed"]
    assert api("POST", path, a, {"completed": False})["points_delta"] == 0
    overview = api("GET", "/couple/overview", a)
    assert [overview[k]["today_tasks_done"] for k in ("me", "partner")] == [0, 1]
    assert [overview[k]["today_tasks_total"] for k in ("me", "partner")] == [1, 1]


def test_undo_after_spending_clamps_balance(api, pair, plan):
    a, b = pair()
    path = "/plans/" + plan(a)["id"] + "/toggle"
    api("POST", path, a, {"completed": True})
    reward = api("POST", "/rewards", b, {"title": "约会", "cost_points": 10}, 201)["reward"]
    api("POST", f"/rewards/{reward['id']}/redeem", a)
    assert api("POST", path, a, {"completed": False})["starlight_points"] == 0
    with db.connect() as conn:
        assert tuple(conn.execute("SELECT starlight_points,total_starlight_earned FROM couples").fetchone()) == (0, 0)
        assert conn.execute("SELECT COUNT(*) FROM plan_checkins").fetchone()[0] == 0


def test_concurrent_checkin_retries_award_once(api, pair, plan, race):
    a, _ = pair()
    path = "/plans/" + plan(a)["id"] + "/toggle"
    def complete():
        return api("POST", path, a, {"completed": True})
    results = race(complete, complete)
    assert sorted(result["points_delta"] for result in results) == [0, 10]
    assert all(result["starlight_points"] == 10 for result in results)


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
