from typing import Annotated, Literal

from fastapi import APIRouter, HTTPException, Query
from pydantic import Field, StringConstraints

from . import db
from .auth import Conn, Me, Model, Patch

router = APIRouter(prefix="/api/v1")
NUDGE = """SELECT n.*,u.display_name AS sender_name,u.avatar_emoji AS sender_avatar
           FROM nudges n JOIN users u ON n.sender_id=u.id"""
REWARD = """SELECT r.*,c.display_name AS creator_name,b.display_name AS redeemed_by_name
            FROM rewards r JOIN users c ON r.creator_id=c.id LEFT JOIN users b ON r.redeemed_by=b.id"""


class NewNudge(Model):
    kind: Literal["nudge", "cheer", "remind"]
    preset_key: str | None = None
    message: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=120)]


class Ack(Model):
    reply: Annotated[str, StringConstraints(strip_whitespace=True, max_length=40)] = ""


RewardTitle = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=40)]
RewardDescription = Annotated[str, StringConstraints(strip_whitespace=True, max_length=120)]
RewardCost = Annotated[int, Field(ge=10, le=5000)]
RewardPool = Literal["personal", "shared"]


class NewReward(Model):
    title: RewardTitle
    description: RewardDescription = ""
    cost_points: RewardCost
    pool_type: RewardPool = "personal"


class RewardPatch(Patch):
    title: RewardTitle | None = None
    description: RewardDescription | None = None
    cost_points: RewardCost | None = None
    pool_type: RewardPool | None = None


class ReorderRewards(Model):
    reward_ids: list[
        Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=64)]
    ] = Field(min_length=1, max_length=200)


def require_pair(me):
    if not me["couple_id"]:
        raise HTTPException(409, "请先与学习伙伴配对")


def nudge_row(conn, nid):
    row = conn.execute(NUDGE + " WHERE n.id=?", (nid,)).fetchone()
    if row is None:
        raise HTTPException(404, "互动消息不存在")
    return dict(row)


def inbox(conn, me, unread_only, limit=None):
    query = NUDGE + " WHERE n.couple_id=?"
    args = [me["couple_id"]]
    if unread_only:
        query += " AND n.receiver_id=? AND n.read_at IS NULL"
        args.append(me["id"])
    query += " ORDER BY n.created_at DESC,n.id"
    if limit is not None:
        query += " LIMIT ?"
        args.append(limit)
    return [dict(row) for row in conn.execute(query, args)]


@router.get("/nudges")
def list_nudges(conn: Conn, me: Me, limit: Annotated[int, Query(ge=1, le=100)] = 30,
                unread_only: bool = False):
    count = conn.execute(
        "SELECT COUNT(*) FROM nudges WHERE couple_id=? AND receiver_id=? AND read_at IS NULL",
        (me["couple_id"], me["id"]),
    ).fetchone()[0]
    return {"items": inbox(conn, me, unread_only, limit), "unread_count": count}


@router.post("/nudges", status_code=201)
def send(data: NewNudge, conn: Conn, me: Me):
    require_pair(me)
    now = db.now()
    last = conn.execute("SELECT MAX(created_at) FROM nudges WHERE sender_id=?", (me["id"],)).fetchone()[0]
    if last is not None and now - last < 15:
        raise HTTPException(429, "互动太频繁，请稍后再试")
    nid = db.new_id()
    conn.execute(
        """INSERT INTO nudges(id,couple_id,sender_id,receiver_id,kind,preset_key,message,created_at)
           VALUES (?,?,?,?,?,?,?,?)""",
        (nid, me["couple_id"], me["id"], db.partner(conn, me)["id"], data.kind, data.preset_key,
         data.message, now),
    )
    return {"nudge": nudge_row(conn, nid)}


@router.post("/nudges/{nudge_id}/ack")
def acknowledge(nudge_id: str, conn: Conn, me: Me, data: Ack | None = None):
    nudge = nudge_row(conn, nudge_id)
    if nudge["couple_id"] != me["couple_id"] or nudge["receiver_id"] != me["id"]:
        raise HTTPException(403, "只有当前配对的接收者可以回复")
    conn.execute(
        """UPDATE nudges SET read_at=COALESCE(read_at,?),
           ack_reply=COALESCE(NULLIF(?,''),ack_reply) WHERE id=?""",
        (db.now(), data.reply if data else "", nudge_id),
    )
    return {"nudge": nudge_row(conn, nudge_id)}


def reward_row(conn, me, rid):
    row = conn.execute(REWARD + " WHERE r.id=?", (rid,)).fetchone()
    if row is None:
        raise HTTPException(404, "约定券不存在")
    if row["couple_id"] != me["couple_id"]:
        raise HTTPException(403, "无权操作此约定券")
    return dict(row)


@router.get("/rewards")
def rewards(conn: Conn, me: Me):
    other = db.partner(conn, me)
    rows = conn.execute(
        REWARD + " WHERE r.couple_id=? ORDER BY r.sort_order DESC,r.created_at DESC,r.id",
        (me["couple_id"],),
    )
    return {
        **db.growth(conn, me["couple_id"]),
        "my_starlight_points": db.user_points(conn, me["id"]),
        "partner_starlight_points": db.user_points(conn, other["id"]) if other else 0,
        "rewards": [dict(row) for row in rows],
    }


@router.post("/rewards", status_code=201)
def create_reward(data: NewReward, conn: Conn, me: Me):
    require_pair(me)
    rid = db.new_id()
    next_order = conn.execute(
        "SELECT COALESCE(MAX(sort_order), 0) + 1 FROM rewards WHERE couple_id=?",
        (me["couple_id"],),
    ).fetchone()[0]
    conn.execute(
        """INSERT INTO rewards(id,couple_id,creator_id,title,description,cost_points,pool_type,created_at,sort_order)
           VALUES (?,?,?,?,?,?,?,?,?)""",
        (rid, me["couple_id"], me["id"], data.title, data.description, data.cost_points,
         data.pool_type, db.now(), next_order),
    )
    return {"reward": reward_row(conn, me, rid)}


@router.post("/rewards/reorder")
def reorder_rewards(data: ReorderRewards, conn: Conn, me: Me):
    require_pair(me)
    requested_ids = data.reward_ids
    if len(set(requested_ids)) != len(requested_ids):
        raise HTTPException(422, "排序列表中存在重复的约定券")
    placeholders = ",".join("?" for _ in requested_ids)
    found_rows = conn.execute(
        f"SELECT id, couple_id, status FROM rewards WHERE id IN ({placeholders})",
        requested_ids,
    ).fetchall()
    found_map = {row["id"]: row for row in found_rows}
    for rid in requested_ids:
        row = found_map.get(rid)
        if row is None:
            raise HTTPException(404, "约定券不存在")
        if row["couple_id"] != me["couple_id"]:
            raise HTTPException(403, "无权操作此约定券")
        if row["status"] != "available":
            raise HTTPException(409, "只能调整尚未兑换的约定券顺序")
    current_ids = [
        row["id"]
        for row in conn.execute(
            """SELECT id FROM rewards
               WHERE couple_id=? AND status='available'
               ORDER BY sort_order DESC, created_at DESC, id ASC""",
            (me["couple_id"],),
        ).fetchall()
    ]
    id_set = set(requested_ids)
    positions = [idx for idx, rid in enumerate(current_ids) if rid in id_set]
    new_order = list(current_ids)
    for pos, rid in zip(positions, requested_ids):
        new_order[pos] = rid
    total = len(new_order)
    for idx, rid in enumerate(new_order):
        conn.execute(
            "UPDATE rewards SET sort_order=? WHERE id=? AND couple_id=? AND status='available'",
            (total - idx, rid, me["couple_id"]),
        )
    return rewards(conn, me)


@router.patch("/rewards/{reward_id}")
def edit_reward(reward_id: str, data: RewardPatch, conn: Conn, me: Me):
    reward = reward_row(conn, me, reward_id)
    if reward["status"] != "available":
        raise HTTPException(409, "只能修改尚未兑换的约定券")
    changes = data.model_dump(exclude_unset=True)
    if changes:
        columns = ", ".join(f"{key}=?" for key in changes)
        changed = conn.execute(
            f"UPDATE rewards SET {columns} WHERE id=? AND status='available'",
            (*changes.values(), reward_id),
        )
        if changed.rowcount == 0:
            raise HTTPException(409, "只能修改尚未兑换的约定券")
    return {"reward": reward_row(conn, me, reward_id)}


@router.delete("/rewards/{reward_id}")
def delete_reward(reward_id: str, conn: Conn, me: Me):
    reward = reward_row(conn, me, reward_id)
    if reward["status"] == "redeemed":
        raise HTTPException(409, "待兑现的约定券请先确认兑现或撤回")
    changed = conn.execute(
        "DELETE FROM rewards WHERE id=? AND status IN ('available','fulfilled')",
        (reward_id,),
    )
    if changed.rowcount == 0:
        raise HTTPException(409, "待兑现的约定券请先确认兑现或撤回")
    return {"ok": True}


@router.post("/rewards/{reward_id}/redeem")
def redeem(reward_id: str, conn: Conn, me: Me):
    reward = reward_row(conn, me, reward_id)
    if reward["status"] != "available":
        raise HTTPException(409, "约定券已被兑换")
    cost = reward["cost_points"]
    if reward["pool_type"] == "shared":
        debit = conn.execute(
            "UPDATE couples SET starlight_points=starlight_points-? WHERE id=? AND starlight_points>=?",
            (cost, me["couple_id"], cost),
        )
        if debit.rowcount == 0:
            raise HTTPException(409, "共同星光点数不足")
    else:
        debit = conn.execute(
            "UPDATE users SET starlight_points=starlight_points-? WHERE id=? AND starlight_points>=?",
            (cost, me["id"], cost),
        )
        if debit.rowcount == 0:
            raise HTTPException(409, "个人星光点数不足")
    changed = conn.execute(
        """UPDATE rewards SET status='redeemed',redeemed_by=?,redeemed_at=?
           WHERE id=? AND status='available'""", (me["id"], db.now(), reward_id),
    )
    if changed.rowcount == 0:
        raise HTTPException(409, "约定券已被兑换")
    # Automatically replenish a fresh available voucher in the exact original slot.
    replacement_id = db.new_id()
    conn.execute(
        """INSERT INTO rewards(
               id,couple_id,creator_id,title,description,cost_points,pool_type,status,created_at,sort_order
           ) VALUES (?,?,?,?,?,?,?,'available',?,?)""",
        (
            replacement_id,
            reward["couple_id"],
            reward["creator_id"],
            reward["title"],
            reward["description"],
            reward["cost_points"],
            reward["pool_type"],
            reward["created_at"],
            reward["sort_order"],
        ),
    )
    my_balance = db.user_points(conn, me["id"])
    shared_balance = db.growth(conn, me["couple_id"])["shared_starlight_points"]
    return {
        "reward": reward_row(conn, me, reward_id),
        "replacement_reward": reward_row(conn, me, replacement_id),
        "starlight_points": shared_balance if reward["pool_type"] == "shared" else my_balance,
        "my_starlight_points": my_balance,
        "shared_starlight_points": shared_balance,
    }


@router.post("/rewards/{reward_id}/withdraw")
def withdraw(reward_id: str, conn: Conn, me: Me):
    reward = reward_row(conn, me, reward_id)
    if reward["status"] == "fulfilled":
        raise HTTPException(409, "已确认兑现的约定券无法撤回")
    if reward["status"] != "redeemed":
        raise HTTPException(409, "只能撤回待兑现的约定券")
    if reward["pool_type"] == "personal" and not reward["redeemed_by"]:
        raise HTTPException(409, "该约定券缺少兑换人信息，无法撤回")
    removed = conn.execute(
        "DELETE FROM rewards WHERE id=? AND couple_id=? AND status='redeemed'",
        (reward_id, me["couple_id"]),
    )
    if removed.rowcount == 0:
        raise HTTPException(409, "只能撤回待兑现的约定券")
    cost = reward["cost_points"]
    if reward["pool_type"] == "shared":
        conn.execute(
            "UPDATE couples SET starlight_points=starlight_points+? WHERE id=?",
            (cost, me["couple_id"]),
        )
    else:
        conn.execute(
            "UPDATE users SET starlight_points=starlight_points+? WHERE id=?",
            (cost, reward["redeemed_by"]),
        )
    other = db.partner(conn, me)
    my_balance = db.user_points(conn, me["id"])
    partner_balance = db.user_points(conn, other["id"]) if other else 0
    shared_balance = db.growth(conn, me["couple_id"])["shared_starlight_points"]
    return {
        "ok": True,
        "withdrawn_reward": reward,
        "refunded_points": cost,
        "pool_type": reward["pool_type"],
        "starlight_points": shared_balance if reward["pool_type"] == "shared" else my_balance,
        "my_starlight_points": my_balance,
        "partner_starlight_points": partner_balance,
        "shared_starlight_points": shared_balance,
    }


@router.post("/rewards/{reward_id}/fulfill")
def fulfill(reward_id: str, conn: Conn, me: Me):
    reward_row(conn, me, reward_id)
    changed = conn.execute(
        "UPDATE rewards SET status='fulfilled',fulfilled_at=? WHERE id=? AND status='redeemed'",
        (db.now(), reward_id),
    )
    if changed.rowcount == 0:
        raise HTTPException(409, "只能履行已兑换的约定券")
    return {"reward": reward_row(conn, me, reward_id)}
