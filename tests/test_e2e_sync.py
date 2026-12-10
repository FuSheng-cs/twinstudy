import asyncio
import json

import pytest

from server import db


def test_two_user_journey(api, register, login, plan, start, clock):
    a, b = register("alice"), register("bobby")
    b = login("bobby")
    invite = api("POST", "/couple/invite", a)
    couple = api("POST", "/couple/bind", b, {"code": invite["code"]})["couple"]
    api("PATCH", "/me", b, {"display_name": "小博", "avatar_emoji": "🌙"})
    task = plan(a, "shared")
    pa = "/focus/" + start(a, "pomodoro", 25, plan_id=task["id"])["id"]
    pb = "/focus/" + start(b, plan_id=task["id"])["id"]
    clock.advance(300)
    live = api("GET", "/couple/overview", b)
    assert live["couple"]["id"] == couple["id"]
    assert live["partner"]["active_focus"]["elapsed_seconds"] == 300
    heartbeat = api("POST", pb + "/heartbeat", b, {"action": "pause"})
    assert heartbeat["partner_active"]["subject"] == "线性代数"
    assert api("POST", pa + "/finish", a, {"note": "掌握了"})["co_study_bonus"] == 20
    assert api("POST", pb + "/finish", b)["co_study_bonus"] == 0
    for student in (a, b):
        api("POST", "/plans/" + task["id"] + "/toggle", student, {"completed": True})
    nudge = api("POST", "/nudges", b, {"kind": "cheer", "message": "明天继续"}, 201)["nudge"]
    assert nudge["sender_name"] == "小博" and nudge["sender_avatar"] == "🌙"
    assert api("GET", "/nudges?unread_only=true", a)["items"] == [nudge]
    api("POST", "/nudges/" + nudge["id"] + "/ack", a, {"reply": "好"})
    # Ordinary reward uses redeemer's personal pool (A & B each have 5 focus + 5 plan = 10 personal).
    personal_reward = api("POST", "/rewards", a, {"title": "独自甜品", "cost_points": 10, "pool_type": "personal"}, 201)["reward"]
    redeemed_personal = api("POST", "/rewards/" + personal_reward["id"] + "/redeem", a)
    assert redeemed_personal["my_starlight_points"] == 0 and redeemed_personal["shared_starlight_points"] == 25
    assert redeemed_personal["replacement_reward"]["status"] == "available"
    assert redeemed_personal["replacement_reward"]["id"] != personal_reward["id"]
    assert redeemed_personal["replacement_reward"]["sort_order"] == personal_reward["sort_order"]
    # Special reward uses the shared co-study pool (5 overlap + 20 daily bonus = 25).
    reward = api("POST", "/rewards", a, {"title": "一起散步", "cost_points": 20, "pool_type": "shared"}, 201)["reward"]
    redeemed_shared = api("POST", "/rewards/" + reward["id"] + "/redeem", b)
    assert redeemed_shared["starlight_points"] == 5 and redeemed_shared["shared_starlight_points"] == 5
    assert redeemed_shared["my_starlight_points"] == 10
    assert redeemed_shared["replacement_reward"]["status"] == "available"
    assert redeemed_shared["replacement_reward"]["sort_order"] == reward["sort_order"]
    api("POST", "/rewards/" + reward["id"] + "/fulfill", a)
    for actor in (a, b):
        overview = api("GET", "/couple/overview", actor)
        assert overview["couple"]["today_combined_minutes"] == overview["daily_card"]["combined_minutes"] == 10
        assert overview["couple"]["today_co_study_minutes"] == overview["daily_card"]["co_study_minutes"] == 5
        assert overview["daily_card"]["my_tasks_done"] == overview["daily_card"]["partner_tasks_done"] == 1
        assert overview["unread_nudges"] == []
        assert overview["couple"]["starlight_points"] == 5
        assert overview["couple"]["shared_starlight_points"] == 5
        all_rewards = api("GET", "/rewards", actor)["rewards"]
        assert len(all_rewards) == 4
        assert [r["title"] for r in all_rewards if r["status"] == "available"] == ["一起散步", "独自甜品"]
        assert sorted(r["status"] for r in all_rewards if r["status"] != "available") == ["fulfilled", "redeemed"]
        assert api("GET", "/focus/history", actor)["days"][-1] == {
            "date": clock.day, "my_minutes": 5, "partner_minutes": 5, "sessions_count": 1}
    api("POST", "/couple/unbind", b)
    assert api("GET", "/me", a)["user"]["starlight_points"] == 0
    assert api("GET", "/me", b)["user"]["starlight_points"] == 10
    assert api("GET", "/focus/state", a)["today_total_minutes"] == 5
    assert not api("GET", "/plans", b)["shared_tasks"]
    api("POST", "/auth/logout", a)
    api("GET", "/me", a, status=401)


def test_health_headers_and_protected_routes(client, api):
    health = client.get("/healthz")
    assert health.json() == {"ok": True, "service": "twinstudy", "version": "2.5.0", "db_ok": True}
    assert health.headers["content-type"] == "application/json; charset=utf-8"
    assert health.headers["x-content-type-options"] == "nosniff"
    for path in ("/me", "/couple/overview", "/plans", "/focus/state", "/focus/history", "/nudges", "/rewards"):
        api("GET", path, status=401)
    response = client.post("/api/v1/couple/invite", headers={"Authorization": "Basic wrong"})
    assert response.status_code == 401
    assert response.headers["cache-control"] == "no-store"
    assert response.headers["www-authenticate"] == "Bearer"
    api("POST", "/auth/login", content=b"{", headers={"content-type": "application/json"}, status=422)
    with db.connect() as conn:
        assert conn.execute("PRAGMA foreign_keys").fetchone()[0] == 1
        assert conn.execute("PRAGMA busy_timeout").fetchone()[0] == 15000


@pytest.mark.parametrize("number", ["NaN", "Infinity", "-Infinity", "1e1000"])
def test_nonfinite_inputs_return_chinese_error(api, register, number):
    actor = register()
    api("POST", "/focus/start", actor, content='{"subject":"x","mode":"pomodoro","planned_minutes":'+number+'}',
        headers={"content-type": "application/json"}, status=422)


def test_malformed_and_boundary_fields(api, register, plan):
    a = register()
    for fields in ({"title": ""}, {"title": "长"*61}, {"category": ""}, {"category": "长"*21},
                   {"target_minutes": 4}, {"target_minutes": 481}, {"note": "长"*201},
                   {"scope": "public"}, {"due_date": "2026-04-31"}, {"due_date": None}):
        plan(a, status=422, **fields)
    for minutes in (5, 480):
        assert plan(a, title="字"*60, note="文"*200, target_minutes=minutes)["target_minutes"] == minutes
    for update in ({"display_name": None}, {"daily_target_minutes": -1}, {"couple_id": "other"}):
        api("PATCH", "/me", a, update, 422)
    api("GET", "/focus/history?days=0", a, status=422)
    api("GET", "/couple/overview?date=not-a-date", a, status=422)
    api("POST", "/nudges", a, {"message": "字"*121, "kind": "cheer"}, 422)
    api("POST", "/rewards", a, {"title": "跑步", "cost_points": 5001}, 422)


def test_http_size_limit_bytes_and_security_headers(client):
    path = "/api/v1/auth/login"
    raw = json.dumps({"username": "absent", "password": "x"}).encode().ljust(1_000_000)
    headers = {"content-type": "application/json"}
    assert client.post(path, content=raw, headers=headers).status_code == 401
    oversized = client.post(path, content=raw + b" ", headers=headers)
    assert oversized.status_code == 413 and isinstance(oversized.json()["detail"], str)
    assert oversized.headers["cache-control"] == "no-store"
    assert oversized.headers["x-content-type-options"] == "nosniff"
    assert oversized.headers["content-type"] == "application/json; charset=utf-8"


def test_multichunk_request_without_length(client):
    # Exercise ASGI framing directly: TestClient can coalesce a streamed upload.
    async def upload():
        chunks = iter((b" " * 750_000, b" " * 250_001))
        messages = []
        async def receive():
            return {"type": "http.request", "body": next(chunks), "more_body": True}
        async def send(message):
            messages.append(message)
        await client.app({"type": "http", "method": "POST", "path": "/api/v1/auth/login",
                          "headers": [], "query_string": b""}, receive, send)
        return messages
    start, body = asyncio.run(upload())
    assert start["status"] == 413
    assert json.loads(body["body"]) == {"detail": "请求体超过大小限制"}
