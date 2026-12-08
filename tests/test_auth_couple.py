import re

import pytest

from server import db


def test_registration_login_logout_and_profile(api, register, login):
    user = register("alice")
    assert set(user["user"]) == {"id", "username", "display_name", "avatar_emoji", "study_goal",
                                 "daily_target_minutes", "couple_id", "starlight_points",
                                 "total_starlight_earned"}
    assert user["user"]["couple_id"] is None
    assert user["user"]["starlight_points"] == 0
    assert user["user"]["total_starlight_earned"] == 0
    with db.connect() as conn:
        hashed = conn.execute("SELECT password_hash FROM users").fetchone()[0]
        assert conn.execute("SELECT token_hash FROM tokens").fetchone()[0] == db.digest(user["token"])
        assert len(hashed.split("$")[0]) == 32 and db.check_password("study123", hashed)
    api("POST", "/auth/register", body={"username": "ALICE", "password": "abcdef", "display_name": "A"}, status=409)
    login("alice", "wrong", 401)
    other_token = login("alice")
    assert user["token"] != other_token["token"]
    changes = {"display_name": "小明", "avatar_emoji": "🌙", "study_goal": "考研", "daily_target_minutes": 90}
    updated = api("PATCH", "/me", user, changes)["user"]
    assert all(updated[k] == v for k, v in changes.items())
    assert api("GET", "/me", other_token) == {"user": updated, "couple": None}
    assert api("POST", "/auth/logout", user) == {"ok": True}
    api("GET", "/me", user, status=401)
    assert api("GET", "/me", other_token)["user"] == updated


@pytest.mark.parametrize("change", [{"username": "aa"}, {"username": "x"*33}, {"password": "12345"},
                                    {"display_name": " "}, {"display_name": "界"*25}])
def test_registration_validation(api, change):
    api("POST", "/auth/register", body={"username": "alice", "password": "abcdef",
        "display_name": "A", **change}, status=422)


def test_sliding_login_limit(login, monkeypatch):
    from server import auth
    from types import SimpleNamespace

    # Patch only the limiter's clock; the ASGI event loop uses the real monotonic clock.
    timestamp = [100.0]
    monkeypatch.setattr(auth, "time", SimpleNamespace(monotonic=lambda: timestamp[0]))
    for _ in range(10):
        login("nobody", "invalid", 401)
    timestamp[0] += 59
    login("nobody", "invalid", 429)
    timestamp[0] += 1
    login("nobody", "invalid", 401)


def test_invite_lifecycle(api, register, clock):
    a, b, c = register(), register(), register()
    api("POST", "/couple/unbind", a, status=404)
    make = lambda actor: api("POST", "/couple/invite", actor)
    first = make(a)
    assert re.fullmatch("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{6}", first["code"])
    assert first["expires_at"] == clock.value + 86400
    second = make(a)
    api("POST", "/couple/bind", b, {"code": first["code"]}, 404)
    api("POST", "/couple/bind", a, {"code": second["code"]}, 400)
    clock.advance(86400)
    api("POST", "/couple/bind", b, {"code": second["code"]}, 404)
    api("POST", "/couple/bind", b, {"code": "invalid"}, 404)
    third, other = make(a), make(c)
    result = api("POST", "/couple/bind", b, {"code": " "+third["code"].lower()+" "})["couple"]
    assert result["paired_days"] == result["tree_level"] == 1
    assert api("GET", "/me", a)["couple"] == result
    api("POST", "/couple/invite", b, status=409)
    api("POST", "/couple/bind", a, {"code": other["code"]}, 409)
    api("POST", "/couple/bind", c, {"code": third["code"]}, 409)
    api("POST", "/couple/unbind", b)
    assert api("GET", "/me", a)["user"]["couple_id"] is None
    api("POST", "/couple/bind", c, {"code": third["code"]}, 404)


def test_unbind_rebind_separates_records_and_preserves_personal_history(api, pair, register, plan, start, clock):
    a, b = pair()
    own, old_shared = plan(a), plan(b, "shared")
    plan(b)
    api("POST", f"/plans/{own['id']}/toggle", a)
    nudge = api("POST", "/nudges", b, {"kind": "cheer", "message": "加油"}, 201)["nudge"]
    coupon = api("POST", "/rewards", a, {"title": "甜点", "cost_points": 10}, 201)["reward"]
    sid = start(a)["id"]
    clock.advance(125)
    api("POST", f"/focus/{sid}/finish", a)
    api("POST", "/couple/unbind", a)
    overview = api("GET", "/couple/overview", a)
    assert all(overview[k] is None for k in ("couple", "partner", "daily_card"))
    assert overview["unread_nudges"] == []
    assert (overview["me"]["today_focus_minutes"], overview["me"]["today_tasks_done"]) == (2, 1)
    c = register()
    pair(a, c)
    assert [t["id"] for t in api("GET", "/plans", a)["my_tasks"]] == [own["id"]]
    assert api("GET", "/plans", c)["partner_tasks"] == []
    assert api("GET", "/plans", a)["shared_tasks"] == []
    assert api("GET", "/nudges", a) == {"items": [], "unread_count": 0}
    assert api("GET", "/rewards", a)["rewards"] == []
    assert api("GET", "/focus/state", c)["partner_today_minutes"] == 2
    assert api("GET", "/focus/history", a)["days"][-1]["my_minutes"] == 2
    assert api("GET", "/couple/overview", a)["me"]["streak_days"] == 1
    api("POST", f"/nudges/{nudge['id']}/ack", a, status=403)
    api("POST", f"/rewards/{coupon['id']}/redeem", a, status=403)
    api("PATCH", f"/plans/{old_shared['id']}", b, {"title": "旧计划"}, 403)
    new = plan(c, "shared")
    checked_new = api("POST", f"/plans/{new['id']}/toggle", a)
    assert checked_new["my_starlight_points"] == 12 and checked_new["points_delta"] == 5
    undo = api("POST", f"/plans/{own['id']}/toggle", a, {"completed": False})
    assert undo["starlight_points"] == 7 and undo["my_starlight_points"] == 7 and undo["points_delta"] == -5
    # Undoing a check-in from the previous couple must not deduct from the new couple's tree XP.
    assert api("GET", "/couple/overview", a)["couple"]["total_starlight_earned"] == 5


def test_two_users_race_to_bind_one_invite(api, client, register, race):
    owner, a, b = register(), register(), register()
    code = api("POST", "/couple/invite", owner)["code"]

    def bind(actor):
        return client.post("/api/v1/couple/bind", json={"code": code},
                           headers={"Authorization": "Bearer " + actor["token"]}).status_code

    assert sorted(race(lambda: bind(a), lambda: bind(b))) == [200, 409]
    with db.connect() as conn:
        assert conn.execute("SELECT count(*) FROM users WHERE couple_id IS NOT NULL").fetchone()[0] == 2
