import pytest

from server import db


def test_pomodoro_pause_resume_and_clamping(api, pair, start, clock):
    a, b = pair()
    start(a, "pomodoro", 0, 422)
    session = start(a, "pomodoro", 2)
    path = "/focus/" + session["id"]
    start(a, status=409)
    assert api("GET", "/focus/state", b)["partner_active"] == session
    heartbeat = lambda action, status=200: api("POST", path + "/heartbeat", a, {"action": action}, status)
    heartbeat("resume", 409)
    clock.advance(-10)
    assert heartbeat("tick")["session"]["elapsed_seconds"] == 0
    clock.advance(40)
    assert heartbeat("pause")["session"]["accumulated_seconds"] == 30
    start(a, status=409)
    heartbeat("pause", 409)
    clock.advance(500)
    assert heartbeat("tick")["session"]["elapsed_seconds"] == 30
    assert heartbeat("resume")["session"]["last_resumed_at"] == clock.value
    clock.advance(150)
    assert heartbeat("tick")["session"]["elapsed_seconds"] == 120
    finished = api("POST", path + "/finish", a, {"note": "完成"})
    assert finished["earned_points"] == 2 and finished["focus_bonus"] == 0 and finished["session"]["note"] == "完成"
    assert finished["session"]["ended_at"] == clock.value
    for action in ("tick", "pause", "resume"):
        heartbeat(action, 409)
    api("POST", path + "/finish", a, status=409)
    api("POST", path + "/abandon", a, status=409)
    assert api("GET", "/focus/state", a)["today_total_minutes"] == 2


def test_free_limit_and_abandon_excluded(api, register, start, clock):
    a = register()
    session = start(a, "free", 10)
    assert session["planned_minutes"] == 0
    path = "/focus/" + session["id"]
    clock.advance(241 * 60)
    abandoned = api("POST", path + "/abandon", a)["session"]
    assert (abandoned["elapsed_seconds"], abandoned["earned_points"], abandoned["status"]) == (14400, 0, "abandoned")
    assert abandoned["ended_at"] == clock.value
    api("POST", path + "/heartbeat", a, {"action": "tick"}, 409)
    api("POST", path + "/finish", a, status=409)
    state = api("GET", "/focus/state", a)
    assert state["active"] is None and state["today_total_minutes"] == 0
    assert state["today_sessions"] == [abandoned]
    assert api("GET", "/couple/overview", a)["me"]["streak_days"] == 0
    sid = start(a)["id"]
    clock.advance(60)
    assert api("POST", f"/focus/{sid}/finish", a)["earned_points"] == 0
    assert api("GET", "/focus/state", a)["today_total_minutes"] == 1


@pytest.mark.parametrize("partner_state", ["running", "paused", "completed"])
def test_daily_bonus_at_minute_boundary(api, pair, start, clock, partner_state):
    a, b = pair()
    pa, pb = "/focus/" + start(a)["id"], "/focus/" + start(b)["id"]
    clock.advance(59)
    quick = api("POST", pa + "/finish", a)
    assert (quick["earned_points"], quick["co_study_bonus"], quick["starlight_points"]) == (0, 0, 0)
    assert api("GET", "/couple/overview", a)["me"]["streak_days"] == 0
    clock.advance(1)
    if partner_state == "paused":
        api("POST", pb + "/heartbeat", b, {"action": "pause"})
    elif partner_state == "completed":
        assert api("POST", pb + "/finish", b)["co_study_bonus"] == 0
    pa = "/focus/" + start(a)["id"]
    clock.advance(60)
    result = api("POST", pa + "/finish", a)
    assert (result["earned_points"], result["co_study_bonus"]) == (1, 20)
    if partner_state != "completed":
        assert api("POST", pb + "/finish", b)["co_study_bonus"] == 0
    overview = api("GET", "/couple/overview", b)
    assert overview["couple"]["co_study_bonus_unlocked"] is True
    assert overview["couple"]["starlight_points"] == (23 if partner_state == "running" else 22)
    assert overview["daily_card"]["combined_minutes"] == (3 if partner_state == "running" else 2)
    with db.connect() as conn:
        assert conn.execute("SELECT COUNT(*) FROM couple_daily_bonuses").fetchone()[0] == 1


def test_midnight_and_streak_with_focus_and_checkin(api, pair, plan, start, clock):
    a, b = pair()
    clock.advance(12*3600 - 120)  # 23:58 Shanghai; still afternoon UTC.
    first_day = clock.day
    left, right = start(a)["id"], start(b)["id"]
    clock.advance(60)
    assert api("POST", f"/focus/{left}/finish", a)["co_study_bonus"] == 20
    api("POST", f"/focus/{right}/finish", b)
    clock.advance(60)
    assert clock.day != first_day
    second_day = clock.day
    assert api("GET", "/couple/overview", a)["me"]["streak_days"] == 1
    assert api("GET", "/couple/overview", a)["couple"]["co_study_bonus_unlocked"] is False
    left = start(a)["id"]
    clock.advance(60)
    assert api("POST", f"/focus/{left}/finish", a)["co_study_bonus"] == 0
    right = start(b)["id"]
    clock.advance(60)
    assert api("POST", f"/focus/{right}/finish", b)["co_study_bonus"] == 20
    clock.advance(86400)
    task = plan(a)
    api("POST", f"/plans/{task['id']}/toggle", a)
    assert api("GET", "/couple/overview", a)["me"]["streak_days"] == 3
    clock.advance(86400)
    assert api("GET", "/couple/overview", a)["me"]["streak_days"] == 3
    clock.advance(86400)
    assert api("GET", "/couple/overview", a)["me"]["streak_days"] == 0
    report = api("GET", "/focus/history?days=7", a)
    assert len(report["days"]) == 7 and len(report["recent_sessions"]) == 2
    for day in (first_day, second_day):
        assert next(row for row in report["days"] if row["date"] == day) == {
            "date": day, "my_minutes": 1, "partner_minutes": 1, "sessions_count": 1}
    assert api("GET", "/focus/history?days=1", a)["recent_sessions"] == []


def test_paused_partner_under_one_minute_cannot_unlock_bonus(api, pair, start, clock):
    a, b = pair()
    left, right = start(a)["id"], start(b)["id"]
    clock.advance(59)
    api("POST", f"/focus/{right}/heartbeat", b, {"action": "pause"})
    clock.advance(61)
    finished = api("POST", f"/focus/{left}/finish", a)
    assert (finished["earned_points"], finished["co_study_bonus"]) == (2, 0)
    assert api("GET", "/couple/overview", b)["couple"]["co_study_bonus_unlocked"] is False


def test_focus_ownership_and_plan_reference(api, pair, plan, start):
    a, b = pair()
    start(a, plan_id="absent", status=404)
    start(a, plan_id=plan(b)["id"], status=403)
    shared = plan(b, "shared")
    session = start(a, plan_id=shared["id"])
    assert session["plan_id"] == shared["id"]
    for suffix, data in [("heartbeat", {"action": "tick"}), ("finish", None), ("abandon", None)]:
        api("POST", f"/focus/{session['id']}/{suffix}", b, data, 403)
        api("POST", f"/focus/missing/{suffix}", b, data, 404)


def test_concurrent_starts_and_finishes(client, api, pair, start, race, clock):
    a, b = pair()

    def post(path, actor, data=None):
        return client.post("/api/v1" + path, headers={"Authorization": "Bearer " + actor["token"]}, json=data)

    payload = {"subject": "数学", "mode": "free", "planned_minutes": 0}
    responses = race(lambda: post("/focus/start", a, payload), lambda: post("/focus/start", a, payload))
    assert sorted(r.status_code for r in responses) == [201, 409]
    pa = "/focus/" + next(r.json()["session"]["id"] for r in responses if r.status_code == 201) + "/finish"
    pb = "/focus/" + start(b)["id"] + "/finish"
    clock.advance(600)
    results = race(lambda: post(pa, a), lambda: post(pb, b))
    assert [r.status_code for r in results] == [200, 200]
    assert sorted(r.json()["co_study_bonus"] for r in results) == [0, 20]
    assert api("GET", "/rewards", a)["starlight_points"] == 40
