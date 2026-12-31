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
    solo_res = api("POST", f"/focus/{sid}/finish", a)
    assert solo_res["earned_points"] == 1
    assert solo_res["my_starlight_points"] == 1
    assert solo_res["shared_starlight_points"] == 0
    assert api("GET", "/focus/state", a)["today_total_minutes"] == 1


@pytest.mark.parametrize("partner_state", ["running", "paused", "completed"])
def test_co_study_overlap_at_minute_boundary(api, pair, start, clock, partner_state):
    a, b = pair()
    pa, pb = "/focus/" + start(a)["id"], "/focus/" + start(b)["id"]
    clock.advance(59)
    quick = api("POST", pa + "/finish", a)
    assert (quick["earned_points"], quick["co_study_points"], quick["co_study_bonus"], quick["shared_starlight_points"]) == (0, 0, 0, 0)
    assert api("GET", "/couple/overview", a)["me"]["streak_days"] == 0
    clock.advance(1)
    # Now t=60: B has been running for 60s ([0, 60]).
    if partner_state == "paused":
        # B pauses at t=60 -> B was NOT active during A's second session [60, 120].
        api("POST", pb + "/heartbeat", b, {"action": "pause"})
    elif partner_state == "completed":
        # B completes at t=60 -> non-overlapping with A's second session [60, 120].
        b_done = api("POST", pb + "/finish", b)
        assert (b_done["earned_points"], b_done["co_study_points"], b_done["co_study_bonus"]) == (1, 0, 0)
    pa = "/focus/" + start(a)["id"]
    clock.advance(60)
    result = api("POST", pa + "/finish", a)
    if partner_state == "running":
        # A [60, 120] overlapped B [0, 120] for 60s -> +1 overlap + 20 daily bonus = 21 shared!
        assert (result["earned_points"], result["co_study_minutes"], result["co_study_points"], result["co_study_bonus"]) == (1, 1, 1, 20)
        assert result["shared_points_earned"] == 21
        b_done = api("POST", pb + "/finish", b)
        # B's finish sees the 1m overlap already credited -> no double counting!
        assert (b_done["earned_points"], b_done["co_study_minutes"], b_done["co_study_points"], b_done["co_study_bonus"]) == (2, 1, 0, 0)
    else:
        # No real-time overlap with B during [60, 120] -> shared pool stays 0!
        assert (result["earned_points"], result["co_study_minutes"], result["co_study_points"], result["co_study_bonus"]) == (1, 0, 0, 0)
        if partner_state == "paused":
            assert api("POST", pb + "/finish", b)["co_study_bonus"] == 0
    overview = api("GET", "/couple/overview", b)
    assert overview["couple"]["co_study_bonus_unlocked"] is (partner_state == "running")
    assert overview["couple"]["shared_starlight_points"] == (21 if partner_state == "running" else 0)
    assert overview["couple"]["my_starlight_points"] == (2 if partner_state == "running" else 1)
    assert overview["couple"]["partner_starlight_points"] == 1
    assert overview["daily_card"]["combined_minutes"] == (3 if partner_state == "running" else 2)
    with db.connect() as conn:
        assert conn.execute("SELECT COUNT(*) FROM couple_daily_bonuses").fetchone()[0] == (
            1 if partner_state == "running" else 0
        )


def test_midnight_and_streak_with_focus_and_checkin(api, pair, plan, start, clock):
    a, b = pair()
    clock.advance(12*3600 - 120)  # 23:58 Shanghai; still afternoon UTC.
    first_day = clock.day
    left, right = start(a)["id"], start(b)["id"]
    clock.advance(60)
    first_res = api("POST", f"/focus/{left}/finish", a)
    assert (first_res["co_study_points"], first_res["co_study_bonus"]) == (1, 20)
    api("POST", f"/focus/{right}/finish", b)
    clock.advance(60)
    assert clock.day != first_day
    second_day = clock.day
    assert api("GET", "/couple/overview", a)["me"]["streak_days"] == 1
    assert api("GET", "/couple/overview", a)["couple"]["co_study_bonus_unlocked"] is False
    # Day 2: A studies solo first, then B studies simultaneously with A's second session
    left = start(a)["id"]
    clock.advance(60)
    assert api("POST", f"/focus/{left}/finish", a)["co_study_bonus"] == 0
    # Non-overlapping solo session by B does NOT unlock shared pool bonus
    right_solo = start(b)["id"]
    clock.advance(60)
    solo_b_res = api("POST", f"/focus/{right_solo}/finish", b)
    assert (solo_b_res["co_study_points"], solo_b_res["co_study_bonus"]) == (0, 0)
    # Simultaneous Day 2 session unlocks Day 2 shared pool bonus!
    left2, right2 = start(a)["id"], start(b)["id"]
    clock.advance(60)
    co_b_res = api("POST", f"/focus/{right2}/finish", b)
    assert (co_b_res["co_study_points"], co_b_res["co_study_bonus"]) == (1, 20)
    assert api("POST", f"/focus/{left2}/finish", a)["shared_points_earned"] == 0
    clock.advance(86400)
    task = plan(a)
    api("POST", f"/plans/{task['id']}/toggle", a)
    assert api("GET", "/couple/overview", a)["me"]["streak_days"] == 3
    clock.advance(86400)
    assert api("GET", "/couple/overview", a)["me"]["streak_days"] == 3
    clock.advance(86400)
    assert api("GET", "/couple/overview", a)["me"]["streak_days"] == 0
    report = api("GET", "/focus/history?days=7", a)
    assert len(report["days"]) == 7 and len(report["recent_sessions"]) == 3
    assert next(row for row in report["days"] if row["date"] == first_day) == {
        "date": first_day, "my_minutes": 1, "partner_minutes": 1, "sessions_count": 1}
    assert next(row for row in report["days"] if row["date"] == second_day) == {
        "date": second_day, "my_minutes": 2, "partner_minutes": 2, "sessions_count": 2}
    assert api("GET", "/focus/history?days=1", a)["recent_sessions"] == []


def test_paused_partner_under_one_minute_cannot_unlock_bonus(api, pair, start, clock):
    a, b = pair()
    left, right = start(a)["id"], start(b)["id"]
    clock.advance(59)
    api("POST", f"/focus/{right}/heartbeat", b, {"action": "pause"})
    clock.advance(61)
    finished = api("POST", f"/focus/{left}/finish", a)
    assert (finished["earned_points"], finished["co_study_points"], finished["co_study_bonus"]) == (2, 0, 0)
    assert api("GET", "/couple/overview", b)["couple"]["co_study_bonus_unlocked"] is False
    assert api("GET", "/couple/overview", b)["couple"]["shared_starlight_points"] == 0


def test_real_time_overlap_pauses_dedup_and_overdue_clamping(api, pair, start, clock):
    a, b = pair()
    # A studies [0..30m] with a 10m pause at [10..20m] (active: [0..10m], [20..30m] = 20m).
    # B studies continuously [5..35m] (active: [5..35m] = 30m).
    # True simultaneous overlap: [5..10m] (5m) + [20..30m] (10m) = 15m!
    sa = start(a, mode="free")["id"]
    clock.advance(5 * 60)
    sb = start(b, mode="free")["id"]
    clock.advance(5 * 60)  # t = 10m
    api("POST", f"/focus/{sa}/heartbeat", a, {"action": "pause"})
    clock.advance(10 * 60)  # t = 20m
    api("POST", f"/focus/{sa}/heartbeat", a, {"action": "resume"})
    clock.advance(10 * 60)  # t = 30m
    fa = api("POST", f"/focus/{sa}/finish", a)
    assert fa["earned_points"] == 20  # 20m active, no 25m bonus
    assert (fa["co_study_minutes"], fa["co_study_points"], fa["co_study_bonus"]) == (15, 15, 20)
    assert fa["shared_points_earned"] == 35
    assert fa["shared_starlight_points"] == 35

    # A starts a second session at t = 32m..40m while B finishes at t = 35m -> extra 3m overlap [32..35m]!
    clock.advance(2 * 60)  # t = 32m
    sa2 = start(a, mode="free")["id"]
    clock.advance(3 * 60)  # t = 35m
    fb = api("POST", f"/focus/{sb}/finish", b)
    assert fb["earned_points"] == 35  # 30m + 5 bonus
    assert fb["co_study_minutes"] == 18  # 15m with sa + 3m with sa2
    assert (fb["co_study_points"], fb["co_study_bonus"]) == (3, 0)  # only the new 3m credited!
    assert fb["shared_starlight_points"] == 38

    clock.advance(5 * 60)  # t = 40m
    fa2 = api("POST", f"/focus/{sa2}/finish", a)
    assert fa2["earned_points"] == 8
    assert (fa2["co_study_minutes"], fa2["co_study_points"], fa2["shared_points_earned"]) == (3, 0, 0)
    assert fa2["shared_starlight_points"] == 38

    # Overdue pomodoro clamping: A starts 5m pomodoro at t=40m (ends at t=45m) and forgets to finish.
    # B starts at t=50m..60m -> MUST have 0 overlap with A's overdue pomodoro!
    s_overdue = start(a, mode="pomodoro", planned_minutes=5)["id"]
    clock.advance(10 * 60)  # t = 50m
    sb2 = start(b, mode="free")["id"]
    clock.advance(10 * 60)  # t = 60m
    fb2 = api("POST", f"/focus/{sb2}/finish", b)
    assert (fb2["co_study_minutes"], fb2["co_study_points"], fb2["shared_points_earned"]) == (0, 0, 0)
    fa_overdue = api("POST", f"/focus/{s_overdue}/finish", a)
    assert (fa_overdue["earned_points"], fa_overdue["co_study_minutes"], fa_overdue["shared_points_earned"]) == (5, 0, 0)
    assert fa_overdue["shared_starlight_points"] == 38

    # Midnight finish of already-credited overlap must NOT unlock next-day bonus.
    clock.advance(12 * 3600)  # jump past midnight
    day_before = clock.day
    # Start near 23:55
    s_night_a = start(a, mode="free")["id"]
    s_night_b = start(b, mode="free")["id"]
    clock.advance(5 * 60)
    api("POST", f"/focus/{s_night_a}/finish", a)
    # Advance to next day, then B finishes without overlapping on the new day
    clock.advance(24 * 3600)
    assert clock.day != day_before
    # Note: B ran for >240m so clamped to 240m ending on day_before+something; overlap was already credited
    fb_late = api("POST", f"/focus/{s_night_b}/finish", b)
    assert fb_late["co_study_points"] == 0 and fb_late["co_study_bonus"] == 0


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
    # Simultaneous 10m study -> overlap (10) + daily bonus (20) = 30 shared points credited exactly once!
    assert sorted(r.json()["co_study_points"] for r in results) == [0, 10]
    assert sorted(r.json()["co_study_bonus"] for r in results) == [0, 20]
    assert sorted(r.json()["shared_points_earned"] for r in results) == [0, 30]
    rewards_a = api("GET", "/rewards", a)
    assert rewards_a["shared_starlight_points"] == 30
    assert rewards_a["my_starlight_points"] == 10
    assert rewards_a["partner_starlight_points"] == 10


def test_finish_returns_linked_plan_across_perspectives(api, register, pair, plan, start, clock):
    # 1. Unpaired perspective: unlinked -> None; linked -> cumulative summary including current session
    a = register()
    s_unlinked = start(a, mode="free")
    clock.advance(5 * 60)
    res_unlinked = api("POST", f"/focus/{s_unlinked['id']}/finish", a)
    assert res_unlinked["linked_plan"] is None

    p_solo = plan(a, title="高数真题", scope="personal", timer_mode="pomodoro", target_minutes=45)
    s1 = start(a, mode="pomodoro", minutes=25, plan_id=p_solo["id"])
    clock.advance(15 * 60)
    res1 = api("POST", f"/focus/{s1['id']}/finish", a)
    assert res1["linked_plan"] == {
        "id": p_solo["id"],
        "title": "高数真题",
        "scope": "personal",
        "timer_mode": "pomodoro",
        "target_minutes": 45,
        "my_completed": False,
        "my_focused_minutes": 15,
    }

    # Second session accumulates on top of the first; sub-minute session adds 0
    s2 = start(a, mode="pomodoro", minutes=25, plan_id=p_solo["id"])
    clock.advance(10 * 60)
    res2 = api("POST", f"/focus/{s2['id']}/finish", a)
    assert res2["linked_plan"]["my_focused_minutes"] == 25
    assert res2["linked_plan"]["my_completed"] is False

    s_short = start(a, mode="free", plan_id=p_solo["id"])
    clock.advance(30)
    res_short = api("POST", f"/focus/{s_short['id']}/finish", a)
    assert res_short["linked_plan"]["my_focused_minutes"] == 25

    # After check-in, linked_plan reflects my_completed=True
    api("POST", f"/plans/{p_solo['id']}/toggle", a, {"completed": True})
    s3 = start(a, mode="free", plan_id=p_solo["id"])
    clock.advance(5 * 60)
    res3 = api("POST", f"/focus/{s3['id']}/finish", a)
    assert res3["linked_plan"]["my_completed"] is True
    assert res3["linked_plan"]["my_focused_minutes"] == 30

    # 2. Paired perspectives (self & partner)
    a, b = pair(a)
    s_paired_unlinked = start(a, mode="free")
    clock.advance(3 * 60)
    assert api("POST", f"/focus/{s_paired_unlinked['id']}/finish", a)["linked_plan"] is None

    p_shared = plan(a, title="英语精读", scope="shared", timer_mode="free", target_minutes=0)
    sa = start(a, mode="free", plan_id=p_shared["id"])
    clock.advance(20 * 60)
    res_a = api("POST", f"/focus/{sa['id']}/finish", a)
    assert res_a["linked_plan"] == {
        "id": p_shared["id"],
        "title": "英语精读",
        "scope": "shared",
        "timer_mode": "free",
        "target_minutes": 0,
        "my_completed": False,
        "my_focused_minutes": 20,
    }

    # Partner B sees B's own completion and focused minutes (independent of A)
    api("POST", f"/plans/{p_shared['id']}/toggle", b, {"completed": True})
    sb = start(b, mode="free", plan_id=p_shared["id"])
    clock.advance(12 * 60)
    res_b = api("POST", f"/focus/{sb['id']}/finish", b)
    assert res_b["linked_plan"] == {
        "id": p_shared["id"],
        "title": "英语精读",
        "scope": "shared",
        "timer_mode": "free",
        "target_minutes": 0,
        "my_completed": True,
        "my_focused_minutes": 12,
    }

    # Mid-session edit reflects latest plan metadata on finish
    sa2 = start(a, mode="free", plan_id=p_shared["id"])
    api("PATCH", f"/plans/{p_shared['id']}", b, {"title": "英语精读·二轮"})
    clock.advance(6 * 60)
    res_a2 = api("POST", f"/focus/{sa2['id']}/finish", a)
    assert res_a2["linked_plan"]["title"] == "英语精读·二轮"
    assert res_a2["linked_plan"]["my_focused_minutes"] == 26
    assert res_a2["linked_plan"]["my_completed"] is False

    # 3. Deleted linked plan mid-session -> finish succeeds with linked_plan=None
    p_del = plan(a, title="临时共享", scope="shared", target_minutes=20)
    sa_del = start(a, mode="pomodoro", minutes=20, plan_id=p_del["id"])
    api("DELETE", f"/plans/{p_del['id']}", b)
    clock.advance(5 * 60)
    res_del = api("POST", f"/focus/{sa_del['id']}/finish", a)
    assert res_del["earned_points"] == 5
    assert res_del["linked_plan"] is None

    # 4. Unbound mid-session:
    #    - A focusing on shared plan -> unwritable after unbind -> linked_plan=None
    #    - B focusing on B's personal plan -> still writable after unbind -> linked_plan populated
    p_b_personal = plan(b, title="B独享计划", scope="personal", timer_mode="pomodoro", target_minutes=30)
    sa_shared_mid = start(a, mode="free", plan_id=p_shared["id"])
    sb_personal_mid = start(b, mode="pomodoro", minutes=30, plan_id=p_b_personal["id"])
    api("POST", "/couple/unbind", a)
    clock.advance(8 * 60)

    res_a_unbound = api("POST", f"/focus/{sa_shared_mid['id']}/finish", a)
    assert res_a_unbound["earned_points"] == 8
    assert res_a_unbound["linked_plan"] is None

    res_b_unbound = api("POST", f"/focus/{sb_personal_mid['id']}/finish", b)
    assert res_b_unbound["earned_points"] == 8
    assert res_b_unbound["linked_plan"] == {
        "id": p_b_personal["id"],
        "title": "B独享计划",
        "scope": "personal",
        "timer_mode": "pomodoro",
        "target_minutes": 30,
        "my_completed": False,
        "my_focused_minutes": 8,
    }
    assert api("GET", "/plans", b)["my_tasks"][0]["my_focused_minutes"] == 8
