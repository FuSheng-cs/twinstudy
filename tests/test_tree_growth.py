import sqlite3
from contextlib import closing

import pytest

from server import config, db


@pytest.mark.parametrize(
    ("seconds", "expected_earned", "expected_bonus"),
    [
        (59, 0, 0),
        (60, 1, 0),
        (24 * 60, 24, 0),
        (25 * 60, 30, 5),
        (44 * 60, 49, 5),
        (45 * 60, 55, 10),
        (59 * 60, 69, 10),
        (60 * 60, 75, 15),
        (90 * 60, 105, 15),
    ],
)
def test_focus_duration_bonuses_and_linear_scoring(api, pair, start, clock, seconds, expected_earned, expected_bonus):
    a, _ = pair()
    sid = start(a, mode="free")["id"]
    clock.advance(seconds)
    finished = api("POST", f"/focus/{sid}/finish", a)
    assert finished["earned_points"] == expected_earned
    assert finished["focus_bonus"] == expected_bonus
    assert finished["co_study_points"] == 0
    assert finished["co_study_bonus"] == 0
    assert finished["my_starlight_points"] == expected_earned
    assert finished["shared_starlight_points"] == 0
    assert finished["starlight_points"] == 0
    assert finished["total_starlight_earned"] == expected_earned


def test_watering_endpoint_removed(api, pair):
    a, _ = pair()
    api("POST", "/couple/tree/water", a, status=404)


def test_focus_progression_across_stage_boundaries_and_annual_rings(api, register, pair, start, clock):
    solo = register()
    solo_sid = start(solo)["id"]
    clock.advance(120)
    solo_finish = api("POST", f"/focus/{solo_sid}/finish", solo)
    # Solo unpaired user earns personal starlight points; shared pool & tree stay at baseline.
    assert solo_finish["earned_points"] == 2
    assert solo_finish["focus_bonus"] == 0
    assert solo_finish["co_study_points"] == 0
    assert solo_finish["co_study_bonus"] == 0
    assert solo_finish["my_starlight_points"] == 2
    assert solo_finish["shared_starlight_points"] == 0
    assert solo_finish["starlight_points"] == 0
    assert solo_finish["tree_level"] == 1
    assert solo_finish["tree_stage_name"] == "嫩芽萌动"
    assert solo_finish["previous_tree_level"] == 1
    assert solo_finish["leveled_up"] is False
    assert solo_finish["next_level_points"] == 300
    assert solo_finish["total_starlight_earned"] == 0
    assert api("GET", "/rewards", solo) == {
        "starlight_points": 0,
        "shared_starlight_points": 0,
        "my_starlight_points": 2,
        "partner_starlight_points": 0,
        "tree_level": 1,
        "tree_stage_name": "嫩芽萌动",
        "next_level_points": 300,
        "rewards": [],
    }

    a, b = pair()
    # 240m max free session earns 240 + 15 = 255 -> still Lv.1 (next 300)
    first_sid = start(a, mode="free")["id"]
    clock.advance(240 * 60)
    first_finish = api("POST", f"/focus/{first_sid}/finish", a)
    assert first_finish["earned_points"] == 255
    assert first_finish["focus_bonus"] == 15
    assert first_finish["previous_tree_level"] == 1
    assert first_finish["tree_level"] == 1
    assert first_finish["leveled_up"] is False
    assert first_finish["next_level_points"] == 300
    assert first_finish["total_starlight_earned"] == 255

    overview_before = api("GET", "/couple/overview", a)["couple"]
    assert overview_before["current_stage_min_points"] == 0
    assert overview_before["points_to_next_level"] == 45
    assert overview_before["my_tree_focus_minutes"] == 240
    assert overview_before["partner_tree_focus_minutes"] == 0
    assert overview_before["total_tree_focus_minutes"] == 240
    for removed in ("my_watered_today", "partner_watered_today", "both_watered_today"):
        assert removed not in overview_before

    # 40m (+5 bonus = 45) -> crosses 300 -> Lv.2 晨露小苗 (next 1500)
    second_sid = start(a, mode="free")["id"]
    clock.advance(40 * 60)
    level_up = api("POST", f"/focus/{second_sid}/finish", a)
    assert level_up["earned_points"] == 45
    assert level_up["focus_bonus"] == 5
    assert level_up["previous_tree_level"] == 1
    assert level_up["tree_level"] == 2
    assert level_up["tree_stage_name"] == "晨露小苗"
    assert level_up["leveled_up"] is True
    assert level_up["next_level_points"] == 1500
    assert level_up["total_starlight_earned"] == 300

    overview_after = api("GET", "/couple/overview", a)["couple"]
    assert overview_after["current_stage_min_points"] == 300
    assert overview_after["points_to_next_level"] == 1200
    assert overview_after["my_tree_focus_minutes"] == 280
    assert overview_after["total_tree_focus_minutes"] == 280

    # Cross Lv.5 -> Lv.6 双星守望树 (24000, next 32000) via simultaneous co-study
    with db.connect() as conn:
        conn.execute("UPDATE couples SET total_starlight_earned=23980 WHERE id=?", (overview_after["id"],))
    lv6_a = start(a, mode="free")["id"]
    lv6_sid = start(b, mode="free")["id"]
    clock.advance(10 * 60)
    lv6_finish = api("POST", f"/focus/{lv6_sid}/finish", b)
    assert lv6_finish["previous_tree_level"] == 5
    assert lv6_finish["tree_level"] == 6
    assert lv6_finish["tree_stage_name"] == "双星守望树"
    assert lv6_finish["leveled_up"] is True
    assert lv6_finish["co_study_points"] == 10
    assert lv6_finish["co_study_bonus"] == 20
    assert lv6_finish["shared_points_earned"] == 30
    assert lv6_finish["next_level_points"] == 32000
    # 23980 + 10 personal + 10 overlap + 20 co-study bonus = 24020
    assert lv6_finish["total_starlight_earned"] == 24020
    api("POST", f"/focus/{lv6_a}/abandon", a)

    lv6_overview = api("GET", "/couple/overview", b)["couple"]
    assert lv6_overview["current_stage_min_points"] == 24000
    assert lv6_overview["points_to_next_level"] == 7980
    assert lv6_overview["my_tree_focus_minutes"] == 10
    assert lv6_overview["partner_tree_focus_minutes"] == 280
    assert lv6_overview["total_tree_focus_minutes"] == 290

    # Cross Lv.6 -> Lv.7 infinite annual ring (32000, next 40000)
    with db.connect() as conn:
        conn.execute("UPDATE couples SET total_starlight_earned=31990 WHERE id=?", (overview_after["id"],))
    ring_sid = start(a, mode="free")["id"]
    clock.advance(10 * 60)
    ring_finish = api("POST", f"/focus/{ring_sid}/finish", a)
    assert ring_finish["previous_tree_level"] == 6
    assert ring_finish["tree_level"] == 7
    assert ring_finish["tree_stage_name"] == "守望年轮·第1圈"
    assert ring_finish["leveled_up"] is True
    assert ring_finish["next_level_points"] == 40000
    assert ring_finish["total_starlight_earned"] == 32000

    ring_overview = api("GET", "/couple/overview", a)["couple"]
    assert ring_overview["current_stage_min_points"] == 32000
    assert ring_overview["points_to_next_level"] == 8000


def test_partner_overview_and_start_solo_bind_finish_alignment(api, register, start, clock):
    a = register()
    b = register()
    solo_session = start(a)
    assert solo_session["couple_id"] is None
    clock.advance(10 * 60)

    code = api("POST", "/couple/invite", a)["code"]
    bound_couple = api("POST", "/couple/bind", b, {"code": code})["couple"]
    assert api("GET", "/me", a)["couple"] == bound_couple
    assert bound_couple["my_tree_focus_minutes"] == 0
    assert bound_couple["partner_tree_focus_minutes"] == 0
    assert bound_couple["total_tree_focus_minutes"] == 0
    assert bound_couple["next_level_points"] == 300

    finished = api("POST", f"/focus/{solo_session['id']}/finish", a)
    assert finished["earned_points"] == 10
    assert finished["total_starlight_earned"] == 10
    assert finished["session"]["couple_id"] == bound_couple["id"]

    overview_a = api("GET", "/couple/overview", a)["couple"]
    overview_b = api("GET", "/couple/overview", b)["couple"]
    assert overview_a["my_tree_focus_minutes"] == 10
    assert overview_a["partner_tree_focus_minutes"] == 0
    assert overview_a["total_tree_focus_minutes"] == 10
    assert overview_b["my_tree_focus_minutes"] == 0
    assert overview_b["partner_tree_focus_minutes"] == 10
    assert overview_b["total_tree_focus_minutes"] == 10
    assert overview_b["total_starlight_earned"] == 10


def test_unbind_and_rebind_tree_isolation(api, register, pair, start, clock):
    a, b = pair()
    sid = start(a)["id"]
    clock.advance(25 * 60)
    finished = api("POST", f"/focus/{sid}/finish", a)
    assert finished["earned_points"] == 30 and finished["focus_bonus"] == 5

    api("POST", "/couple/unbind", b)
    for actor in (a, b):
        me = api("GET", "/me", actor)
        assert me["couple"] is None
        ov = api("GET", "/couple/overview", actor)
        assert ov["couple"] is None and ov["partner"] is None

    # Personal focus history remains intact after unbind.
    assert api("GET", "/focus/state", a)["today_total_minutes"] == 25
    assert api("GET", "/focus/history", a)["days"][-1]["my_minutes"] == 25

    # Rebind A with new partner C -> fresh Lv.1 tree & 0 shared pool, while A keeps personal 30 pts!
    c = register()
    code = api("POST", "/couple/invite", a)["code"]
    new_couple = api("POST", "/couple/bind", c, {"code": code})["couple"]
    a_couple = api("GET", "/me", a)["couple"]
    assert a_couple["id"] == new_couple["id"]
    assert a_couple["my_starlight_points"] == 30 and a_couple["partner_starlight_points"] == 0
    assert new_couple["my_starlight_points"] == 0 and new_couple["partner_starlight_points"] == 30
    assert new_couple["shared_starlight_points"] == 0
    assert new_couple["tree_level"] == 1
    assert new_couple["next_level_points"] == 300
    assert new_couple["total_starlight_earned"] == 0
    assert new_couple["my_tree_focus_minutes"] == 0
    assert new_couple["partner_tree_focus_minutes"] == 0
    assert new_couple["total_tree_focus_minutes"] == 0


def test_schema_without_watering_table_and_db_guards(tmp_path, monkeypatch):
    fresh = tmp_path / "v220_clean.db"
    monkeypatch.setattr(config, "TWINSTUDY_DB", fresh)
    db.initialize()
    db.initialize()  # idempotent
    with db.connect() as conn:
        tables = {r[0] for r in conn.execute("SELECT name FROM sqlite_master WHERE type='table'")}
        assert "couple_tree_care" not in tables
        assert db.tree_details(conn, None) == {
            "current_stage_min_points": 0,
            "points_to_next_level": 300,
            "my_tree_focus_minutes": 0,
            "partner_tree_focus_minutes": 0,
            "total_tree_focus_minutes": 0,
        }
