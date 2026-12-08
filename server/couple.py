import secrets

from fastapi import APIRouter, HTTPException

from . import db, focus, nudges, plans
from .auth import Conn, Me, Model, profile

router = APIRouter(prefix="/api/v1")
ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"


class Bind(Model):
    code: str


def create_pair(conn, first, second, now):
    cid = db.new_id()
    conn.execute("INSERT INTO couples(id,created_at) VALUES (?,?)", (cid, now))
    conn.execute("UPDATE users SET couple_id=? WHERE id IN (?,?)", (cid, first, second))
    return cid


def summary(conn, cid, day, combined, me_id=None, partner_id=None):
    row = conn.execute(
        """SELECT created_at, total_starlight_earned, co_study_credited_minutes
           FROM couples WHERE id=? AND status='active'""",
        (cid,),
    ).fetchone()
    if row is None:
        return None
    unlocked = conn.execute("SELECT 1 FROM couple_daily_bonuses WHERE couple_id=? AND date=?",
                            (cid, day.isoformat())).fetchone()
    shared = conn.execute("SELECT COUNT(*) FROM plans WHERE couple_id=? AND scope='shared'", (cid,)).fetchone()[0]
    pending = conn.execute("SELECT COUNT(*) FROM rewards WHERE couple_id=? AND status='redeemed'", (cid,)).fetchone()[0]
    today_co = db.today_co_study_minutes(conn, cid, day)
    return {
        "id": cid,
        **db.growth(conn, cid),
        "my_starlight_points": db.user_points(conn, me_id),
        "partner_starlight_points": db.user_points(conn, partner_id),
        "shared_plan_count": shared,
        "pending_reward_count": pending,
        "total_starlight_earned": row["total_starlight_earned"],
        "paired_days": max(0, (day - db.local_date(row["created_at"])).days + 1),
        "today_combined_minutes": combined,
        "today_co_study_minutes": today_co,
        "total_co_study_minutes": row["co_study_credited_minutes"],
        "co_study_bonus_unlocked": bool(unlocked),
        **db.tree_details(conn, cid, me_id, partner_id),
    }


def couple_today(conn, me):
    day = db.local_date(db.now())
    other = db.partner(conn, me)
    if other is None:
        return None
    combined = focus.total(conn, me["id"], day) + focus.total(conn, other["id"], day)
    return summary(conn, me["couple_id"], day, combined, me["id"], other["id"])


@router.get("/me")
def get_me(conn: Conn, me: Me):
    return {"user": profile(me), "couple": couple_today(conn, me)}


@router.post("/couple/invite")
def invite(conn: Conn, me: Me):
    if me["couple_id"]:
        raise HTTPException(409, "你已经有学习伙伴了")
    conn.execute("DELETE FROM invites WHERE creator_id=? AND used_at IS NULL", (me["id"],))
    expires = db.now() + 86400
    while True:
        code = "".join(secrets.choice(ALPHABET) for _ in range(6))
        inserted = conn.execute("INSERT OR IGNORE INTO invites(code,creator_id,expires_at) VALUES (?,?,?)",
                                (code, me["id"], expires))
        if inserted.rowcount:
            return {"code": code, "expires_at": expires}


@router.post("/couple/bind")
def bind(data: Bind, conn: Conn, me: Me):
    now = db.now()
    code = data.code.strip().upper()
    row = conn.execute("SELECT * FROM invites WHERE code=?", (code,)).fetchone()
    if row is None or row["expires_at"] <= now:
        raise HTTPException(404, "邀请码无效或已过期")
    if row["creator_id"] == me["id"]:
        raise HTTPException(400, "不能与自己配对")
    owner = conn.execute("SELECT couple_id FROM users WHERE id=?", (row["creator_id"],)).fetchone()
    if me["couple_id"] or owner["couple_id"]:
        raise HTTPException(409, "其中一方已经配对")
    if row["used_at"] is not None:
        raise HTTPException(404, "邀请码已使用")
    create_pair(conn, me["id"], row["creator_id"], now)
    conn.execute("UPDATE invites SET used_at=? WHERE code=?", (now, code))
    me = conn.execute("SELECT * FROM users WHERE id=?", (me["id"],)).fetchone()
    return {"couple": couple_today(conn, me)}


@router.post("/couple/unbind")
def unbind(conn: Conn, me: Me):
    if not me["couple_id"]:
        raise HTTPException(404, "当前没有学习伙伴")
    conn.execute("UPDATE couples SET status='unbound' WHERE id=?", (me["couple_id"],))
    conn.execute("UPDATE users SET couple_id=NULL WHERE couple_id=?", (me["couple_id"],))
    return {"ok": True}


def streak(conn, uid, day):
    _, until = db.day_bounds(day)
    dates = {db.local_date(r[0]).toordinal() for r in conn.execute(
        """SELECT ended_at FROM focus_sessions WHERE user_id=? AND status='completed'
           AND duration_minutes>=1 AND ended_at<? UNION ALL
           SELECT created_at FROM plan_checkins WHERE user_id=? AND created_at<?""",
        (uid, until, uid, until),
    )}
    ordinal = day.toordinal()
    if ordinal not in dates:
        ordinal -= 1
    end = ordinal
    while ordinal in dates:
        ordinal -= 1
    return end - ordinal


def stats(conn, user, day, tasks, completion_key, now):
    session = focus.active(conn, user["id"], now)
    text = "等待开始学习"
    if session:
        text = f"正在专注：{session['subject']}" if session["status"] == "running" else "专注已暂停"
    return {"profile": profile(user), "today_focus_minutes": focus.total(conn, user["id"], day),
            "today_tasks_done": sum(t[completion_key] for t in tasks), "today_tasks_total": len(tasks),
            "streak_days": streak(conn, user["id"], day), "active_focus": session, "live_status_text": text}


@router.get("/couple/overview")
def overview(conn: Conn, me: Me, date: str | None = None):
    day, now = db.requested_date(date), db.now()
    other = db.partner(conn, me)
    tasks = plans.tasks_on(conn, me, other, day)
    mine = stats(conn, me, day, tasks["my_tasks"] + tasks["shared_tasks"], "my_completed", now)
    result = {"date": day.isoformat(), "me": mine, "partner": None, "couple": None,
              "unread_nudges": [], "daily_card": None}
    if other:
        theirs = stats(conn, other, day, tasks["partner_tasks"] + tasks["shared_tasks"], "partner_completed", now)
        combined = mine["today_focus_minutes"] + theirs["today_focus_minutes"]
        co_study_mins = db.today_co_study_minutes(conn, me["couple_id"], day)
        highlight = (
            f"今天累计专注 {combined} 分钟，并肩同频共学 {co_study_mins} 分钟 ✨"
            if co_study_mins > 0
            else f"今天一起专注了 {combined} 分钟"
        )
        card = {"date": day.isoformat(), "headline": "同桌共学日报", "my_minutes": mine["today_focus_minutes"],
                "partner_minutes": theirs["today_focus_minutes"], "combined_minutes": combined,
                "co_study_minutes": co_study_mins,
                "my_tasks_done": mine["today_tasks_done"], "partner_tasks_done": theirs["today_tasks_done"],
                "highlight_text": highlight}
        result.update(partner=theirs, couple=summary(conn, me["couple_id"], day, combined, me["id"], other["id"]),
                      unread_nudges=nudges.inbox(conn, me, True), daily_card=card)
    return result
