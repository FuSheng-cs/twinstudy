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
    coupon = {"title": "一杯奶茶", "description": "周末一起喝", "cost_points": 100}
    assert api("GET", "/rewards", a) == {"starlight_points": 0, "tree_level": 1,
        "tree_stage_name": "嫩芽萌动", "next_level_points": 100, "rewards": []}
    api("POST", "/rewards", a, coupon, 409)
    a, b = pair(a)
    c, _ = pair()
    reward = api("POST", "/rewards", a, coupon, 201)["reward"]
    path = "/rewards/" + reward["id"]
    assert reward["creator_name"] == a["user"]["display_name"] and reward["status"] == "available"
    api("POST", path + "/fulfill", b, status=409)
    api("POST", path + "/redeem", b, status=409)
    api("POST", path + "/redeem", c, status=403)
    sid = start(a)["id"]
    clock.advance(6000)
    api("POST", f"/focus/{sid}/finish", a)
    redeemed = api("POST", path + "/redeem", b)
    assert redeemed["starlight_points"] == 0
    assert redeemed["reward"]["redeemed_by_name"] == b["user"]["display_name"]
    assert redeemed["reward"]["redeemed_at"] == clock.value
    relationship = api("GET", "/couple/overview", a)["couple"]
    assert relationship["starlight_points"] == 0
    assert relationship["total_starlight_earned"] == 100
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
                      "next_level_points": 300, "rewards": [fulfilled]}


def test_tree_thresholds(api, pair):
    a, _ = pair()
    thresholds = [(0,"嫩芽萌动"), (100,"晨露小苗"), (300,"向阳枝桠"), (650,"繁花初绽"),
                  (1200,"星光树冠"), (2000,"双星守望树")]
    for index, (threshold, name) in enumerate(thresholds):
        for value in (threshold, thresholds[index+1][0]-1 if index < 5 else 9999):
            with db.connect() as conn:
                conn.execute("UPDATE couples SET total_starlight_earned=?", (value,))
            result = api("GET", "/rewards", a)
            assert (result["tree_level"], result["tree_stage_name"]) == (index+1, name)
            assert result["next_level_points"] == (thresholds[index+1][0] if index < 5 else 0)


@pytest.mark.parametrize("same_coupon", [True, False])
def test_atomic_reward_redemption(api, pair, plan, race, client, same_coupon):
    a, b = pair()
    # Give the same-coupon race enough funds to expose an accidental second debit.
    for _ in range(2 if same_coupon else 1):
        task = plan(a)
        api("POST", "/plans/" + task["id"] + "/toggle", a)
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
