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
    coupon = {"title": "一杯奶茶", "description": "周末一起喝", "cost_points": 300}
    assert api("GET", "/rewards", a) == {"starlight_points": 0, "tree_level": 1,
        "tree_stage_name": "嫩芽萌动", "next_level_points": 300, "rewards": []}
    api("POST", "/rewards", a, coupon, 409)
    a, b = pair(a)
    c, _ = pair()
    reward = api("POST", "/rewards", a, coupon, 201)["reward"]
    path = "/rewards/" + reward["id"]
    assert reward["creator_name"] == a["user"]["display_name"] and reward["status"] == "available"
    api("POST", path + "/fulfill", b, status=409)
    api("POST", path + "/redeem", b, status=409)
    api("POST", path + "/redeem", c, status=403)
    # 180m (+15 bonus = 195) + 90m (+15 bonus = 105) = 300 points -> crosses Lv.2
    sid1 = start(a)["id"]
    clock.advance(180 * 60)
    api("POST", f"/focus/{sid1}/finish", a)
    sid2 = start(a)["id"]
    clock.advance(90 * 60)
    api("POST", f"/focus/{sid2}/finish", a)
    redeemed = api("POST", path + "/redeem", b)
    assert redeemed["starlight_points"] == 0
    assert redeemed["reward"]["redeemed_by_name"] == b["user"]["display_name"]
    assert redeemed["reward"]["redeemed_at"] == clock.value
    relationship = api("GET", "/couple/overview", a)["couple"]
    assert relationship["starlight_points"] == 0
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
    assert result == {"starlight_points": 0, "tree_level": 2, "tree_stage_name": "晨露小苗",
                      "next_level_points": 1500, "rewards": [fulfilled]}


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
                {"description": "长" * 121}, {"status": "fulfilled"}):
        api("PATCH", path, a, bad, 422)

    edited = api("PATCH", path, b, {
        "title": "  周末热奶茶  ",
        "description": "  去冰七分糖  ",
        "cost_points": 10,
    })["reward"]
    assert edited["title"] == "周末热奶茶"
    assert edited["description"] == "去冰七分糖"
    assert edited["cost_points"] == 10
    # Partial patch keeps untouched fields.
    partial = api("PATCH", path, a, {"cost_points": 10})["reward"]
    assert partial["title"] == "周末热奶茶" and partial["description"] == "去冰七分糖"

    # Deleting an available reward succeeds for either partner; stranger/solo forbidden.
    disposable = api("POST", "/rewards", a, {"title": "草稿券", "cost_points": 20}, 201)["reward"]
    api("DELETE", "/rewards/" + disposable["id"], stranger, status=403)
    api("DELETE", "/rewards/" + disposable["id"], solo, status=403)
    api("DELETE", "/rewards/missing", a, status=404)
    assert api("DELETE", "/rewards/" + disposable["id"], b) == {"ok": True}
    assert [r["id"] for r in api("GET", "/rewards", a)["rewards"]] == [reward["id"]]

    # Earn 10 points (2 plan check-ins * 5), redeem -> cannot edit or delete while redeemed.
    for _ in range(2):
        task = plan(a)
        api("POST", "/plans/" + task["id"] + "/toggle", a)
    api("POST", path + "/redeem", b)
    api("PATCH", path, a, {"title": "已兑换不可改"}, 409)
    api("DELETE", path, a, status=409)
    api("DELETE", path, b, status=409)

    # Once fulfilled, still cannot edit, but history record can be cleaned up without altering growth.
    api("POST", path + "/fulfill", a)
    api("PATCH", path, a, {"title": "已兑现不可改"}, 409)
    assert api("DELETE", path, b) == {"ok": True}
    after = api("GET", "/rewards", a)
    assert after["rewards"] == [] and after["starlight_points"] == 0

    # After unbinding, former members can no longer edit or delete rewards from the old couple.
    leftover = api("POST", "/rewards", a, {"title": "解绑测试", "cost_points": 50}, 201)["reward"]
    api("POST", "/couple/unbind", a)
    api("PATCH", "/rewards/" + leftover["id"], a, {"title": "无权"}, 403)
    api("DELETE", "/rewards/" + leftover["id"], b, status=403)


def test_initialize_migrates_legacy_couples_table(tmp_path, monkeypatch):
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
        conn.execute("INSERT INTO couples VALUES ('c1', 1000.0, 'active', 237)")
        conn.commit()
    db.initialize()
    with db.connect() as conn:
        row = conn.execute("SELECT starlight_points, total_starlight_earned FROM couples WHERE id='c1'").fetchone()
        assert (row["starlight_points"], row["total_starlight_earned"]) == (237, 237)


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


@pytest.mark.parametrize("same_coupon", [True, False])
def test_atomic_reward_redemption(api, pair, plan, race, client, same_coupon):
    a, b = pair()
    # Give the same-coupon race enough funds (20 pts) to expose an accidental second debit.
    for _ in range(2):
        api("POST", "/plans/" + plan(a)["id"] + "/toggle", a)
    if same_coupon:
        for _ in range(2):
            api("POST", "/plans/" + plan(b)["id"] + "/toggle", b)
    def coupon():
        return api("POST", "/rewards", a, {"title": "冰淇淋", "cost_points": 10}, 201)["reward"]["id"]
    first = coupon()
    second = first if same_coupon else coupon()
    def redeem(actor, rid):
        return client.post(f"/api/v1/rewards/{rid}/redeem",
                           headers={"Authorization": "Bearer " + actor["token"]}).status_code
    assert sorted(race(lambda: redeem(a, first), lambda: redeem(b, second))) == [200, 409]
    result = api("GET", "/rewards", b)
    assert result["starlight_points"] == (10 if same_coupon else 0)
    assert sum(r["status"] == "redeemed" for r in result["rewards"]) == 1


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
