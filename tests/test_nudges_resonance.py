import re
import sqlite3
from contextlib import closing
from datetime import datetime, timedelta, timezone

import pytest

from server import config, db, manage
from tools import backup


def test_nudges_cooldown_unread_and_ack(api, pair, register, clock):
    a = register()
    payload = {"kind": "cheer", "preset_key": "support", "message": "加油呀"}
    assert api("GET", "/nudges", a) == {"items": [], "unread_count": 0}
    api("POST", "/nudges", a, payload, 409)
    _, b = pair(a)
    first = api("POST", "/nudges", a, payload, 201)["nudge"]
    assert first["sender_name"] == a["user"]["display_name"] and first["receiver_id"] == b["user"]["id"]
    assert first["sender_avatar"] == a["user"]["avatar_emoji"] and first["preset_key"] == "support"
    clock.advance(14.99)
    api("POST", "/nudges", a, payload, 429)
    clock.advance(0.02)
    second = api("POST", "/nudges", a, payload, 201)["nudge"]
    api("POST", "/nudges", b, payload, 201)
    assert api("GET", "/nudges?limit=1&unread_only=true", b) == {"items": [second], "unread_count": 2}
    path = f"/nudges/{first['id']}/ack"
    api("POST", path, a, status=403)
    read_at = api("POST", path, b)["nudge"]["read_at"]
    assert read_at == clock.value
    clock.advance(10)
    reply = api("POST", path, b, {"reply": "收到"})["nudge"]
    assert reply["read_at"] == read_at and reply["ack_reply"] == "收到"
    assert api("POST", path, b, {"reply": " "})["nudge"] == reply
    assert api("POST", path, b, {"reply": "已开始"})["nudge"]["ack_reply"] == "已开始"
    assert api("GET", "/nudges?unread_only=true", b) == {"items": [second], "unread_count": 1}
    assert api("GET", "/couple/overview", b)["unread_nudges"] == [second]


def test_rewards_balance_tree_and_fulfill(api, register, pair, start, clock):
    a = register()
    coupon = {"title": "一杯奶茶", "description": "周末一起喝", "cost_points": 300, "pool_type": "personal"}
    assert api("GET", "/rewards", a) == {
        "starlight_points": 0,
        "shared_starlight_points": 0,
        "my_starlight_points": 0,
        "partner_starlight_points": 0,
        "tree_level": 1,
        "tree_stage_name": "嫩芽萌动",
        "next_level_points": 300,
        "rewards": [],
    }
    api("POST", "/rewards", a, coupon, 409)
    a, b = pair(a)
    c, _ = pair()
    reward = api("POST", "/rewards", a, coupon, 201)["reward"]
    path = "/rewards/" + reward["id"]
    assert reward["creator_name"] == a["user"]["display_name"] and reward["status"] == "available"
    assert reward["pool_type"] == "personal"
    api("POST", path + "/fulfill", b, status=409)
    api("POST", path + "/redeem", b, status=409)
    api("POST", path + "/redeem", c, status=403)
    # A earns 300 personal points: 180m (+15 bonus = 195) + 90m (+15 bonus = 105) = 300 -> crosses Lv.2
    sid1 = start(a)["id"]
    clock.advance(180 * 60)
    api("POST", f"/focus/{sid1}/finish", a)
    sid2 = start(a)["id"]
    clock.advance(90 * 60)
    api("POST", f"/focus/{sid2}/finish", a)
    # B has 0 personal points so B CANNOT redeem ordinary personal reward using A's points!
    api("POST", path + "/redeem", b, status=409)
    # A redeems ordinary personal reward -> deducts from A's personal pool & replenishes a new one in-place.
    redeemed = api("POST", path + "/redeem", a)
    assert redeemed["starlight_points"] == 0
    assert redeemed["my_starlight_points"] == 0
    assert redeemed["shared_starlight_points"] == 0
    assert redeemed["reward"]["redeemed_by_name"] == a["user"]["display_name"]
    assert redeemed["reward"]["redeemed_at"] == clock.value
    repl = redeemed["replacement_reward"]
    assert repl["id"] != reward["id"]
    assert repl["status"] == "available"
    assert repl["title"] == reward["title"]
    assert repl["description"] == reward["description"]
    assert repl["cost_points"] == reward["cost_points"]
    assert repl["pool_type"] == reward["pool_type"]
    assert repl["sort_order"] == reward["sort_order"]
    assert repl["created_at"] == reward["created_at"]
    relationship = api("GET", "/couple/overview", a)["couple"]
    assert relationship["starlight_points"] == 0
    assert relationship["my_starlight_points"] == 0
    assert relationship["partner_starlight_points"] == 0
    assert relationship["total_starlight_earned"] == 300
    assert relationship["pending_reward_count"] == 1
    api("POST", path + "/redeem", a, status=409)
    api("POST", path + "/fulfill", c, status=403)
    clock.advance(5)
    fulfilled = api("POST", path + "/fulfill", b)["reward"]
    assert fulfilled["status"] == "fulfilled" and fulfilled["fulfilled_at"] == clock.value
    assert api("GET", "/couple/overview", a)["couple"]["pending_reward_count"] == 0
    api("POST", path + "/fulfill", a, status=409)
    result = api("GET", "/rewards", a)
    assert result["starlight_points"] == 0
    assert result["shared_starlight_points"] == 0
    assert result["my_starlight_points"] == 0
    assert result["partner_starlight_points"] == 0
    assert (result["tree_level"], result["tree_stage_name"], result["next_level_points"]) == (2, "晨露小苗", 1500)
    assert {r["id"]: r for r in result["rewards"]} == {fulfilled["id"]: fulfilled, repl["id"]: repl}

    # Special reward (pool_type='shared') requires the shared co-study pool ONLY.
    special = api("POST", "/rewards", a, {
        "title": "周末双人电影",
        "description": "共同星光限定",
        "cost_points": 30,
        "pool_type": "shared",
    }, 201)["reward"]
    assert special["pool_type"] == "shared"
    # Even if A has personal points, special reward cannot be redeemed without shared co-study points.
    sa_solo = start(a, mode="free")["id"]
    clock.advance(60 * 60)
    api("POST", f"/focus/{sa_solo}/finish", a)
    assert api("GET", "/me", a)["user"]["starlight_points"] == 75
    api("POST", f"/rewards/{special['id']}/redeem", a, status=409)
    # Study together for 10m -> shared pool gets 10 overlap + 20 daily bonus = 30!
    sa_co = start(a, mode="free")["id"]
    sb_co = start(b, mode="free")["id"]
    clock.advance(10 * 60)
    api("POST", f"/focus/{sa_co}/finish", a)
    api("POST", f"/focus/{sb_co}/finish", b)
    # Now B (or A) can redeem the special reward from the shared pool without touching personal pools!
    redeemed_special = api("POST", f"/rewards/{special['id']}/redeem", b)
    assert redeemed_special["shared_starlight_points"] == 0
    assert redeemed_special["my_starlight_points"] == 10  # B's personal 10 pts untouched!
    assert api("GET", "/me", a)["user"]["starlight_points"] == 85  # A's 75 + 10 personal pts untouched!


def test_reward_edit_and_delete_lifecycle(api, register, pair, plan):
    a, b = pair()
    stranger, _ = pair()
    solo = register()
    reward = api("POST", "/rewards", a, {
        "title": "周末奶茶",
        "description": "  任意口味  ",
        "cost_points": 80,
    }, 201)["reward"]
    assert reward["description"] == "任意口味"
    path = "/rewards/" + reward["id"]

    # Both partners in the couple can edit an available voucher; stranger and solo cannot.
    api("PATCH", path, stranger, {"title": "越权修改"}, 403)
    api("PATCH", path, solo, {"title": "未配对"}, 403)
    api("PATCH", "/rewards/missing", a, {"title": "不存在"}, 404)
    for bad in ({"title": ""}, {"title": None}, {"cost_points": 9}, {"cost_points": 5001},
                {"description": "长" * 121}, {"pool_type": "invalid"}, {"status": "fulfilled"}):
        api("PATCH", path, a, bad, 422)

    edited = api("PATCH", path, b, {
        "title": "  周末热奶茶  ",
        "description": "  去冰七分糖  ",
        "cost_points": 10,
        "pool_type": "shared",
    })["reward"]
    assert edited["title"] == "周末热奶茶"
    assert edited["description"] == "去冰七分糖"
    assert edited["cost_points"] == 10
    assert edited["pool_type"] == "shared"
    # Partial patch keeps untouched fields and can switch pool_type back to personal.
    partial = api("PATCH", path, a, {"cost_points": 10, "pool_type": "personal"})["reward"]
    assert partial["title"] == "周末热奶茶" and partial["description"] == "去冰七分糖" and partial["pool_type"] == "personal"

    # Deleting an available reward succeeds for either partner; stranger/solo forbidden.
    disposable = api("POST", "/rewards", a, {"title": "草稿券", "cost_points": 20}, 201)["reward"]
    api("DELETE", "/rewards/" + disposable["id"], stranger, status=403)
    api("DELETE", "/rewards/" + disposable["id"], solo, status=403)
    api("DELETE", "/rewards/missing", a, status=404)
    assert api("DELETE", "/rewards/" + disposable["id"], b) == {"ok": True}
    assert [r["id"] for r in api("GET", "/rewards", a)["rewards"]] == [reward["id"]]

    # Earn 10 personal points for B (2 plan check-ins * 5), redeem -> cannot edit or delete while redeemed.
    for _ in range(2):
        task = plan(b)
        api("POST", "/plans/" + task["id"] + "/toggle", b)
    redeemed_resp = api("POST", path + "/redeem", b)
    repl = redeemed_resp["replacement_reward"]
    assert repl["status"] == "available" and repl["id"] != reward["id"]
    api("PATCH", path, a, {"title": "已兑换不可改"}, 409)
    api("DELETE", path, a, status=409)
    api("DELETE", path, b, status=409)

    # Editing the auto-replenished shelf copy does NOT mutate the redeemed voucher in the vault.
    edited_repl = api("PATCH", "/rewards/" + repl["id"], a, {"title": "新版热奶茶"})["reward"]
    assert edited_repl["title"] == "新版热奶茶"
    assert edited_repl["sort_order"] == reward["sort_order"]

    # Once fulfilled, still cannot edit, but history record can be cleaned up without altering growth or the shelf copy.
    fulfilled_orig = api("POST", path + "/fulfill", a)["reward"]
    assert fulfilled_orig["title"] == "周末热奶茶"
    api("PATCH", path, a, {"title": "已兑现不可改"}, 409)
    assert api("DELETE", path, b) == {"ok": True}
    after = api("GET", "/rewards", b)
    assert [r["id"] for r in after["rewards"]] == [repl["id"]]
    assert after["my_starlight_points"] == 0 and after["shared_starlight_points"] == 0
    # Deleting the shelf copy leaves rewards completely empty.
    assert api("DELETE", "/rewards/" + repl["id"], a) == {"ok": True}
    assert api("GET", "/rewards", b)["rewards"] == []

    # After unbinding, former members can no longer edit or delete rewards from the old couple.
    leftover = api("POST", "/rewards", a, {"title": "解绑测试", "cost_points": 50}, 201)["reward"]
    api("POST", "/couple/unbind", a)
    api("PATCH", "/rewards/" + leftover["id"], a, {"title": "无权"}, 403)
    api("DELETE", "/rewards/" + leftover["id"], b, status=403)


def test_reward_redeem_replenishes_in_original_position_repeatedly(api, pair, start, clock):
    a, b = pair()
    # Create three vouchers in order (even within the same timestamp) -> shelf order is [C, B, A].
    r_a = api("POST", "/rewards", a, {"title": "第一张·零食", "cost_points": 10, "pool_type": "personal"}, 201)["reward"]
    r_b = api("POST", "/rewards", a, {"title": "第二张·奶茶", "description": "加双倍小料", "cost_points": 10, "pool_type": "personal"}, 201)["reward"]
    r_c = api("POST", "/rewards", b, {"title": "第三张·电影", "cost_points": 10, "pool_type": "shared"}, 201)["reward"]
    assert [r["title"] for r in api("GET", "/rewards", a)["rewards"]] == ["第三张·电影", "第二张·奶茶", "第一张·零食"]

    # Give A enough personal points (25m + 5 = 30) and shared points (25m overlap + 20 = 45) for multiple redemptions.
    sa, sb = start(a)["id"], start(b)["id"]
    clock.advance(25 * 60)
    api("POST", f"/focus/{sa}/finish", a)
    api("POST", f"/focus/{sb}/finish", b)

    # Redeem the middle voucher B twice in a row -> each time B stays strictly at index 1 on the shelf!
    clock.advance(60)
    red1 = api("POST", f"/rewards/{r_b['id']}/redeem", a)
    b_repl1 = red1["replacement_reward"]
    assert b_repl1["sort_order"] == r_b["sort_order"]
    assert b_repl1["id"] != r_b["id"]
    shelf_after_1 = [r for r in api("GET", "/rewards", b)["rewards"] if r["status"] == "available"]
    assert [(r["title"], r["id"]) for r in shelf_after_1] == [
        ("第三张·电影", r_c["id"]),
        ("第二张·奶茶", b_repl1["id"]),
        ("第一张·零食", r_a["id"]),
    ]

    clock.advance(60)
    red2 = api("POST", f"/rewards/{b_repl1['id']}/redeem", a)
    b_repl2 = red2["replacement_reward"]
    assert b_repl2["sort_order"] == r_b["sort_order"]
    # Also redeem the top shared voucher C -> stays strictly at index 0!
    clock.advance(60)
    red_c = api("POST", f"/rewards/{r_c['id']}/redeem", b)
    c_repl = red_c["replacement_reward"]

    all_after = api("GET", "/rewards", a)["rewards"]
    shelf_after_2 = [r for r in all_after if r["status"] == "available"]
    vault_after_2 = [r for r in all_after if r["status"] != "available"]
    assert [(r["title"], r["id"]) for r in shelf_after_2] == [
        ("第三张·电影", c_repl["id"]),
        ("第二张·奶茶", b_repl2["id"]),
        ("第一张·零食", r_a["id"]),
    ]
    assert {r["id"] for r in vault_after_2} == {r_b["id"], b_repl1["id"], r_c["id"]}
    assert all(r["status"] == "redeemed" for r in vault_after_2)
    assert api("GET", "/couple/overview", a)["couple"]["pending_reward_count"] == 3


def test_initialize_migrates_legacy_redeemed_rewards_to_replenished_slots(tmp_path, monkeypatch):
    legacy = tmp_path / "legacy_v240.db"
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
            CREATE TABLE rewards (
                id TEXT PRIMARY KEY, couple_id TEXT NOT NULL REFERENCES couples(id),
                creator_id TEXT NOT NULL REFERENCES users(id), title TEXT NOT NULL, description TEXT NOT NULL,
                cost_points INTEGER NOT NULL,
                pool_type TEXT NOT NULL DEFAULT 'personal',
                status TEXT NOT NULL DEFAULT 'available',
                redeemed_by TEXT REFERENCES users(id), redeemed_at REAL, fulfilled_at REAL, created_at REAL NOT NULL
            );
            """
        )
        conn.execute("INSERT INTO couples VALUES ('c_active', 1000.0, 'active', 50, 200, 0, 0)")
        conn.execute("INSERT INTO couples VALUES ('c_unbound', 900.0, 'unbound', 0, 100, 0, 0)")
        conn.execute("INSERT INTO users VALUES ('u1', 'a', 'h', 'A', '🦊', '', 60, 'c_active', 1000.0, 100, 100)")
        conn.execute("INSERT INTO users VALUES ('u2', 'b', 'h', 'B', '🐰', '', 60, 'c_active', 1001.0, 80, 80)")
        conn.execute("INSERT INTO users VALUES ('u3', 'c', 'h', 'C', '🐻', '', 60, NULL, 900.0, 0, 0)")
        # Legacy active couple vouchers (oldest to newest):
        # 1. r_old_milk: fulfilled "奶茶" (personal)
        # 2. r_movie: redeemed "双人电影" (shared)
        # 3. r_dup_milk: redeemed "奶茶" (personal) -> same title+pool as r_old_milk, should only backfill ONCE at newest slot!
        # 4. r_snack_done: fulfilled "零食" (personal) AND r_snack_avail already exists -> should NOT duplicate "零食"!
        # 5. r_snack_avail: available "零食" (personal)
        conn.execute("INSERT INTO rewards VALUES ('r_old_milk', 'c_active', 'u1', '奶茶', '旧口味', 100, 'personal', 'fulfilled', 'u2', 1100.0, 1200.0, 1001.0)")
        conn.execute("INSERT INTO rewards VALUES ('r_movie', 'c_active', 'u2', '双人电影', '周末场', 180, 'shared', 'redeemed', 'u1', 1300.0, NULL, 1002.0)")
        conn.execute("INSERT INTO rewards VALUES ('r_dup_milk', 'c_active', 'u1', '奶茶', '加双倍小料', 120, 'personal', 'redeemed', 'u2', 1400.0, NULL, 1003.0)")
        conn.execute("INSERT INTO rewards VALUES ('r_snack_done', 'c_active', 'u1', '零食', '', 50, 'personal', 'fulfilled', 'u1', 1450.0, 1460.0, 1004.0)")
        conn.execute("INSERT INTO rewards VALUES ('r_snack_avail', 'c_active', 'u1', '零食', '新版', 60, 'personal', 'available', NULL, NULL, NULL, 1005.0)")
        # Unbound couple historical redeemed voucher -> should get sort_order but NOT backfill.
        conn.execute("INSERT INTO rewards VALUES ('r_unbound', 'c_unbound', 'u3', '旧约', '', 50, 'personal', 'redeemed', 'u3', 950.0, NULL, 910.0)")
        conn.commit()

    db.initialize()
    with db.connect() as conn:
        active_avail = conn.execute(
            """SELECT title, description, cost_points, pool_type, sort_order
               FROM rewards WHERE couple_id='c_active' AND status='available'
               ORDER BY sort_order DESC, created_at DESC, id ASC"""
        ).fetchall()
        # Exact original order preserved: 零食 (5), 奶茶 (3, from newer r_dup_milk), 双人电影 (2)!
        assert [(r["title"], r["description"], r["cost_points"], r["pool_type"], r["sort_order"]) for r in active_avail] == [
            ("零食", "新版", 60, "personal", 5),
            ("奶茶", "加双倍小料", 120, "personal", 3),
            ("双人电影", "周末场", 180, "shared", 2),
        ]
        # Historical redeemed/fulfilled rows remain intact in the redeemed pool.
        vault_ids = {
            r["id"]
            for r in conn.execute(
                "SELECT id FROM rewards WHERE couple_id='c_active' AND status IN ('redeemed','fulfilled')"
            ).fetchall()
        }
        assert vault_ids == {"r_old_milk", "r_movie", "r_dup_milk", "r_snack_done"}
        # Unbound couple untouched (no backfill).
        unbound_rows = conn.execute("SELECT id, status, sort_order FROM rewards WHERE couple_id='c_unbound'").fetchall()
        assert [(r["id"], r["status"], r["sort_order"]) for r in unbound_rows] == [("r_unbound", "redeemed", 1)]
        # Delete backfilled "双人电影" and re-run initialize() -> strict no-op, must NOT resurrect it!
        conn.execute("DELETE FROM rewards WHERE couple_id='c_active' AND title='双人电影' AND status='available'")

    db.initialize()
    with db.connect() as conn:
        titles_after = [
            r["title"]
            for r in conn.execute(
                "SELECT title FROM rewards WHERE couple_id='c_active' AND status='available' ORDER BY sort_order DESC"
            ).fetchall()
        ]
        assert titles_after == ["零食", "奶茶"]


def test_initialize_migrates_legacy_couples_table_and_splits_balance(tmp_path, monkeypatch):
    legacy = tmp_path / "legacy.db"
    monkeypatch.setattr(config, "TWINSTUDY_DB", legacy)
    with closing(sqlite3.connect(legacy)) as conn:
        conn.execute(
            """CREATE TABLE couples (
                id TEXT PRIMARY KEY, created_at REAL NOT NULL,
                status TEXT NOT NULL DEFAULT 'active',
                starlight_points INTEGER NOT NULL DEFAULT 0
            )"""
        )
        conn.execute(
            """CREATE TABLE users (
                id TEXT PRIMARY KEY, username TEXT NOT NULL UNIQUE COLLATE NOCASE,
                password_hash TEXT NOT NULL, display_name TEXT NOT NULL, avatar_emoji TEXT NOT NULL,
                study_goal TEXT NOT NULL, daily_target_minutes INTEGER NOT NULL DEFAULT 60,
                couple_id TEXT REFERENCES couples(id), created_at REAL NOT NULL
            )"""
        )
        conn.execute(
            """CREATE TABLE rewards (
                id TEXT PRIMARY KEY, couple_id TEXT NOT NULL REFERENCES couples(id),
                creator_id TEXT NOT NULL REFERENCES users(id), title TEXT NOT NULL, description TEXT NOT NULL,
                cost_points INTEGER NOT NULL, status TEXT NOT NULL DEFAULT 'available',
                redeemed_by TEXT REFERENCES users(id), redeemed_at REAL, fulfilled_at REAL, created_at REAL NOT NULL
            )"""
        )
        conn.execute("INSERT INTO couples VALUES ('c1', 1000.0, 'active', 237)")
        conn.execute("INSERT INTO users VALUES ('u1', 'alice', 'h', 'A', '🦊', '', 60, 'c1', 1000.0)")
        conn.execute("INSERT INTO users VALUES ('u2', 'bob', 'h', 'B', '🐰', '', 60, 'c1', 1001.0)")
        conn.execute("INSERT INTO rewards VALUES ('r1', 'c1', 'u1', '奶茶', '', 100, 'available', NULL, NULL, NULL, 1002.0)")
        conn.commit()
    db.initialize()
    with db.connect() as conn:
        row = conn.execute("SELECT starlight_points, total_starlight_earned FROM couples WHERE id='c1'").fetchone()
        # Shared pool starts from 0, tree XP preserved at 237!
        assert (row["starlight_points"], row["total_starlight_earned"]) == (0, 237)
        # Legacy balance 237 split equally (ceil(237/2)=119 each) into both users' personal pools.
        users = {
            r["id"]: (r["starlight_points"], r["total_starlight_earned"])
            for r in conn.execute("SELECT id, starlight_points, total_starlight_earned FROM users")
        }
        assert users == {"u1": (119, 119), "u2": (119, 119)}
        assert conn.execute("SELECT pool_type FROM rewards WHERE id='r1'").fetchone()[0] == "personal"
        # Simulate earning new shared points and verify re-running initialize() is a strict no-op.
        conn.execute("UPDATE couples SET starlight_points=45 WHERE id='c1'")
    db.initialize()
    with db.connect() as conn:
        assert conn.execute("SELECT starlight_points FROM couples WHERE id='c1'").fetchone()[0] == 45
        assert conn.execute("SELECT starlight_points FROM users WHERE id='u1'").fetchone()[0] == 119


def test_tree_thresholds(api, pair):
    a, _ = pair()
    thresholds = [
        (0, 1, "嫩芽萌动", 300),
        (300, 2, "晨露小苗", 1500),
        (1500, 3, "向阳枝桠", 5000),
        (5000, 4, "繁花初绽", 12000),
        (12000, 5, "星光树冠", 24000),
        (24000, 6, "双星守望树", 32000),
        (32000, 7, "守望年轮·第1圈", 40000),
        (40000, 8, "守望年轮·第2圈", 48000),
    ]
    for threshold, level, name, next_pts in thresholds:
        for value in (threshold, next_pts - 1):
            with db.connect() as conn:
                conn.execute("UPDATE couples SET total_starlight_earned=?", (value,))
            result = api("GET", "/rewards", a)
            assert (result["tree_level"], result["tree_stage_name"]) == (level, name)
            assert result["next_level_points"] == next_pts


@pytest.mark.parametrize("pool_type", ["personal", "shared"])
@pytest.mark.parametrize("same_coupon", [True, False])
def test_atomic_reward_redemption(api, pair, plan, start, clock, race, client, pool_type, same_coupon):
    a, b = pair()
    if pool_type == "personal":
        # Give A (and B if racing on same coupon) 10 personal points.
        for _ in range(2):
            api("POST", "/plans/" + plan(a)["id"] + "/toggle", a)
        if same_coupon:
            for _ in range(2):
                api("POST", "/plans/" + plan(b)["id"] + "/toggle", b)
    else:
        # Fund shared pool via simultaneous study: 1m overlap + 20 daily bonus = 21 shared points.
        sa, sb = start(a)["id"], start(b)["id"]
        clock.advance(60)
        api("POST", f"/focus/{sa}/finish", a)
        api("POST", f"/focus/{sb}/finish", b)
        if not same_coupon:
            # Trim shared pool to exact 10 points so only one of two shared coupons can succeed.
            with db.connect() as conn:
                conn.execute("UPDATE couples SET starlight_points=10")
        else:
            with db.connect() as conn:
                conn.execute("UPDATE couples SET starlight_points=20")

    def coupon():
        return api("POST", "/rewards", a, {"title": "冰淇淋", "cost_points": 10, "pool_type": pool_type}, 201)["reward"]["id"]

    first = coupon()
    second = first if same_coupon else coupon()

    def redeem(actor, rid):
        return client.post(f"/api/v1/rewards/{rid}/redeem",
                           headers={"Authorization": "Bearer " + actor["token"]}).status_code

    second_actor = b if (same_coupon or pool_type == "shared") else a
    assert sorted(race(lambda: redeem(a, first), lambda: redeem(second_actor, second))) == [200, 409]
    result = api("GET", "/rewards", a)
    assert sum(r["status"] == "redeemed" for r in result["rewards"]) == 1
    if pool_type == "shared":
        assert result["shared_starlight_points"] == (10 if same_coupon else 0)
    else:
        if same_coupon:
            # Exactly one partner paid 10 and the loser kept their 10 personal points!
            assert sorted([result["my_starlight_points"], result["partner_starlight_points"]]) == [0, 10]
        else:
            assert result["my_starlight_points"] == 0


def test_online_backup_rotation_and_failed_snapshot(client, tmp_path):
    source = config.database_path()
    directory = tmp_path / "备份"
    directory.mkdir()
    today = datetime.now(timezone.utc)
    def dated(age):
        return directory / ("twinstudy-" + (today - timedelta(days=age)).strftime(backup.STAMP) + ".db")
    old, recent = dated(15), dated(13)
    keep_files = [recent, directory / "twinstudy-20261399T000000000000Z.db", directory / "notes.db"]
    for file in [old, *keep_files]:
        file.write_bytes(b"fixture")
    with db.connect() as writer:
        assert writer.execute("PRAGMA journal_mode").fetchone()[0] == "wal"
        writer.execute("CREATE TABLE sample(value INTEGER)")
        writer.execute("INSERT INTO sample VALUES (1)")
        writer.commit()
        writer.execute("INSERT INTO sample VALUES (2)")
        snapshot = backup.backup(source, directory)
    assert re.fullmatch(r"twinstudy-\d{8}T\d{12}Z\.db", snapshot.name)
    with closing(sqlite3.connect(snapshot)) as conn:
        assert conn.execute("PRAGMA integrity_check").fetchall() == [("ok",)]
        assert conn.execute("SELECT * FROM sample").fetchall() == [(1,)]
    assert not old.exists() and all(path.exists() for path in keep_files)
    before = set(directory.iterdir())
    damaged = tmp_path / "damaged.db"
    damaged.write_bytes(b"invalid sqlite database")
    with pytest.raises(sqlite3.DatabaseError):
        backup.backup(damaged, directory)
    assert set(directory.iterdir()) == before


def test_management_commands_idempotent(client, tmp_path, login, api, monkeypatch):
    demo_password = "local-test-demo-password"
    monkeypatch.setattr(manage, "getpass", lambda _prompt: demo_password)
    for _ in range(2):
        manage.main(["init-db"])
        manage.main(["seed-demo"])
    demo = login("demo_sun", demo_password)
    assert api("GET", "/me", demo)["couple"]["id"]
    assert len(api("GET", "/plans", demo)["shared_tasks"]) == 1
    output = tmp_path / "snapshots"
    manage.main(["backup", "--source", str(config.database_path()), "--directory", str(output), "--keep", "1"])
    assert len(list(output.glob("*.db"))) == 1


def test_reward_withdraw_refunds_original_payer_without_changing_tree_xp(api, register, pair, start, clock):
    a, b = pair()
    stranger, _ = pair()
    solo = register()

    # Give A 40 personal points (35m + 5 bonus), B 40 personal points (35m + 5 bonus),
    # and shared pool 55 points (35m simultaneous overlap + 20 daily bonus).
    sa, sb = start(a)["id"], start(b)["id"]
    clock.advance(35 * 60)
    api("POST", f"/focus/{sa}/finish", a)
    api("POST", f"/focus/{sb}/finish", b)
    tree_xp_before = api("GET", "/couple/overview", a)["couple"]["total_starlight_earned"]
    assert tree_xp_before == 40 + 40 + 55

    personal_coupon = api("POST", "/rewards", a, {"title": "个人奶茶", "cost_points": 25, "pool_type": "personal"}, 201)["reward"]
    shared_coupon = api("POST", "/rewards", b, {"title": "双人电影", "cost_points": 30, "pool_type": "shared"}, 201)["reward"]

    # Cannot withdraw an unredeemed (available) voucher.
    api("POST", f"/rewards/{personal_coupon['id']}/withdraw", a, status=409)
    api("POST", "/rewards/missing/withdraw", a, status=404)

    # A redeems personal voucher -> A drops 40 -> 15, replacement appears on shelf.
    red_p = api("POST", f"/rewards/{personal_coupon['id']}/redeem", a)
    assert red_p["my_starlight_points"] == 15
    repl_p = red_p["replacement_reward"]

    # Stranger & solo cannot withdraw.
    api("POST", f"/rewards/{personal_coupon['id']}/withdraw", stranger, status=403)
    api("POST", f"/rewards/{personal_coupon['id']}/withdraw", solo, status=403)

    # Partner B withdraws A's personal voucher -> refunds EXACTLY A (15 -> 40), B stays 40!
    wd_p = api("POST", f"/rewards/{personal_coupon['id']}/withdraw", b)
    assert wd_p["ok"] is True
    assert wd_p["refunded_points"] == 25
    assert wd_p["pool_type"] == "personal"
    assert wd_p["my_starlight_points"] == 40  # B unchanged
    assert wd_p["partner_starlight_points"] == 40  # A refunded
    assert wd_p["shared_starlight_points"] == 55
    assert api("GET", "/couple/overview", a)["couple"]["pending_reward_count"] == 0
    assert api("GET", "/couple/overview", a)["couple"]["total_starlight_earned"] == tree_xp_before
    # Shelf replacement remains untouched at original sort_order.
    assert [r["id"] for r in api("GET", "/rewards", a)["rewards"] if r["status"] == "available"] == [
        shared_coupon["id"],
        repl_p["id"],
    ]

    # A redeems personal voucher again and withdraws it directly -> still refunds A, tree XP unchanged.
    red_p2 = api("POST", f"/rewards/{repl_p['id']}/redeem", a)
    assert red_p2["my_starlight_points"] == 15
    wd_p2 = api("POST", f"/rewards/{repl_p['id']}/withdraw", a)
    assert wd_p2["my_starlight_points"] == 40
    assert api("GET", "/couple/overview", a)["couple"]["total_starlight_earned"] == tree_xp_before

    # B redeems shared voucher -> shared pool 55 -> 25; A withdraws -> shared pool 25 -> 55.
    red_s = api("POST", f"/rewards/{shared_coupon['id']}/redeem", b)
    assert red_s["shared_starlight_points"] == 25
    assert red_s["my_starlight_points"] == 40
    wd_s = api("POST", f"/rewards/{shared_coupon['id']}/withdraw", a)
    assert wd_s["ok"] is True and wd_s["pool_type"] == "shared" and wd_s["refunded_points"] == 30
    assert wd_s["shared_starlight_points"] == 55
    assert wd_s["my_starlight_points"] == 40 and wd_s["partner_starlight_points"] == 40
    assert api("GET", "/couple/overview", a)["couple"]["total_starlight_earned"] == tree_xp_before

    # Fulfilled voucher CANNOT be withdrawn (409).
    s_repl = red_s["replacement_reward"]
    api("POST", f"/rewards/{s_repl['id']}/redeem", b)
    api("POST", f"/rewards/{s_repl['id']}/fulfill", a)
    api("POST", f"/rewards/{s_repl['id']}/withdraw", b, status=409)

    # After unbinding, former members cannot withdraw old couple's pending vouchers.
    pending_before_unbind = api("POST", f"/rewards/{red_p2['replacement_reward']['id']}/redeem", a)["reward"]
    api("POST", "/couple/unbind", a)
    api("POST", f"/rewards/{pending_before_unbind['id']}/withdraw", a, status=403)
    api("POST", f"/rewards/{pending_before_unbind['id']}/withdraw", b, status=403)


def test_atomic_reward_withdraw_races(api, pair, plan, client, race):
    a, b = pair()
    for _ in range(2):
        api("POST", "/plans/" + plan(a)["id"] + "/toggle", a)
    r1 = api("POST", "/rewards", a, {"title": "双撤回", "cost_points": 10, "pool_type": "personal"}, 201)["reward"]
    r2 = api("POST", "/rewards", a, {"title": "撤回兑现竞态", "cost_points": 10, "pool_type": "personal"}, 201)["reward"]

    api("POST", f"/rewards/{r1['id']}/redeem", a)
    assert api("GET", "/me", a)["user"]["starlight_points"] == 0

    def post_action(actor, rid, action):
        return client.post(
            f"/api/v1/rewards/{rid}/{action}",
            headers={"Authorization": "Bearer " + actor["token"]},
        ).status_code

    # Concurrent double withdraw -> first deletes & refunds once, second sees 404 (never double refunds!).
    assert sorted(race(lambda: post_action(a, r1["id"], "withdraw"), lambda: post_action(b, r1["id"], "withdraw"))) == [200, 404]
    assert api("GET", "/me", a)["user"]["starlight_points"] == 10

    # Concurrent withdraw vs fulfill -> exactly one succeeds and balance stays consistent.
    api("POST", f"/rewards/{r2['id']}/redeem", a)
    assert api("GET", "/me", a)["user"]["starlight_points"] == 0
    results = sorted(race(lambda: post_action(a, r2["id"], "withdraw"), lambda: post_action(b, r2["id"], "fulfill")))
    assert results[0] == 200 and results[1] in (404, 409)
    rows = [r for r in api("GET", "/rewards", a)["rewards"] if r["id"] == r2["id"]]
    bal = api("GET", "/me", a)["user"]["starlight_points"]
    if rows:
        assert rows[0]["status"] == "fulfilled" and bal == 0
    else:
        assert bal == 10


def test_reward_reorder_full_subset_and_validation(api, register, pair, start, clock):
    solo = register()
    a, b = pair()
    stranger, _ = pair()

    # Unpaired cannot reorder.
    api("POST", "/rewards/reorder", solo, {"reward_ids": ["x"]}, 409)

    r1 = api("POST", "/rewards", a, {"title": "P1", "cost_points": 10, "pool_type": "personal"}, 201)["reward"]
    r2 = api("POST", "/rewards", a, {"title": "S1", "cost_points": 10, "pool_type": "shared"}, 201)["reward"]
    r3 = api("POST", "/rewards", b, {"title": "P2", "cost_points": 10, "pool_type": "personal"}, 201)["reward"]
    r4 = api("POST", "/rewards", b, {"title": "S2", "cost_points": 10, "pool_type": "shared"}, 201)["reward"]
    # Initial order (DESC): [S2, P2, S1, P1]
    assert [r["title"] for r in api("GET", "/rewards", a)["rewards"]] == ["S2", "P2", "S1", "P1"]

    # Validation errors.
    api("POST", "/rewards/reorder", a, {"reward_ids": []}, 422)
    api("POST", "/rewards/reorder", a, {"reward_ids": [r1["id"], r1["id"]]}, 422)
    api("POST", "/rewards/reorder", a, {"reward_ids": ["missing"]}, 404)
    api("POST", "/rewards/reorder", stranger, {"reward_ids": [r1["id"]]}, 403)

    # Full-shelf reorder -> [P1, S2, P2, S1] visible identically to both partners.
    reordered = api("POST", "/rewards/reorder", a, {"reward_ids": [r1["id"], r4["id"], r3["id"], r2["id"]]})
    assert [r["title"] for r in reordered["rewards"] if r["status"] == "available"] == ["P1", "S2", "P2", "S1"]
    assert [r["title"] for r in api("GET", "/rewards", b)["rewards"] if r["status"] == "available"] == ["P1", "S2", "P2", "S1"]

    # Filtered subset reorder (swap only personal items [P1, P2] -> [P2, P1]) preserves shared items' exact positions!
    subset = api("POST", "/rewards/reorder", b, {"reward_ids": [r3["id"], r1["id"]]})
    assert [r["title"] for r in subset["rewards"] if r["status"] == "available"] == ["P2", "S2", "P1", "S1"]

    # Redeeming a reordered voucher replenishes in its NEW slot, and creating a new voucher goes to top.
    sa = start(a)["id"]
    clock.advance(10 * 60)
    api("POST", f"/focus/{sa}/finish", a)
    red = api("POST", f"/rewards/{r1['id']}/redeem", a)
    assert red["replacement_reward"]["sort_order"] == 2
    # Redeemed voucher cannot be passed to reorder.
    api("POST", "/rewards/reorder", a, {"reward_ids": [r1["id"]]}, 409)
    newest = api("POST", "/rewards", a, {"title": "NEW", "cost_points": 10, "pool_type": "personal"}, 201)["reward"]
    shelf = [r["title"] for r in api("GET", "/rewards", a)["rewards"] if r["status"] == "available"]
    assert shelf == ["NEW", "P2", "S2", "P1", "S1"]
    assert newest["sort_order"] == 5

    # Unbound caller cannot reorder.
    api("POST", "/couple/unbind", a)
    api("POST", "/rewards/reorder", a, {"reward_ids": [r2["id"]]}, 409)
