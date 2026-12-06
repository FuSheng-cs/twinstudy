import sqlite3
from datetime import timedelta
from typing import Annotated, Literal

from fastapi import APIRouter, HTTPException, Query
from pydantic import Field, StringConstraints, model_validator

from . import db, plans
from .auth import Conn, Me, Model

router = APIRouter(prefix="/api/v1/focus")


class Start(Model):
    subject: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=40)]
    mode: Literal["pomodoro", "free"]
    planned_minutes: int = Field(ge=0, le=240)
    plan_id: str | None = None

    @model_validator(mode="after")
    def timer_length(self):
        if self.mode == "pomodoro" and self.planned_minutes == 0:
            raise ValueError("番茄钟至少需要一分钟")
        if self.mode == "free":
            self.planned_minutes = 0
        return self


class Heartbeat(Model):
    action: Literal["tick", "pause", "resume"]


class Finish(Model):
    note: str = ""


def elapsed(row, now):
    seconds = row["accumulated_seconds"]
    if row["status"] == "running":
        seconds += max(0, int(now - row["last_resumed_at"]))
    limit = row["planned_minutes"] if row["mode"] == "pomodoro" else 240
    return max(0, min(seconds, limit * 60))


def view(row, now):
    if row is None:
        return None
    result = dict(row)
    result.pop("duration_minutes")
    result["elapsed_seconds"] = elapsed(row, now)
    return result


def active(conn, uid, now):
    row = conn.execute("SELECT * FROM focus_sessions WHERE user_id=? AND status IN ('running','paused')",
                       (uid,)).fetchone()
    return view(row, now)


def total(conn, uid, day):
    return conn.execute(
        """SELECT COALESCE(SUM(duration_minutes),0) FROM focus_sessions WHERE user_id=?
           AND status='completed' AND ended_at>=? AND ended_at<?""",
        (uid, *db.day_bounds(day)),
    ).fetchone()[0]


def sessions_in(conn, uid, start, end):
    return conn.execute(
        """SELECT * FROM focus_sessions WHERE user_id=?
           AND COALESCE(ended_at,started_at)>=? AND COALESCE(ended_at,started_at)<?
           ORDER BY started_at DESC,id""", (uid, start, end),
    )


@router.get("/state")
def state(conn: Conn, me: Me):
    now = db.now()
    day = db.local_date(now)
    other = db.partner(conn, me)
    pid = other["id"] if other else None
    return {"active": active(conn, me["id"], now), "partner_active": active(conn, pid, now),
            "today_sessions": [view(r, now) for r in sessions_in(conn, me["id"], *db.day_bounds(day))],
            "today_total_minutes": total(conn, me["id"], day), "partner_today_minutes": total(conn, pid, day)}


def owned(conn, me, sid):
    row = conn.execute("SELECT * FROM focus_sessions WHERE id=?", (sid,)).fetchone()
    if row is None:
        raise HTTPException(404, "专注记录不存在")
    if row["user_id"] != me["id"]:
        raise HTTPException(403, "只能操作自己的专注记录")
    return row


def ongoing(row):
    if row["status"] not in ("running", "paused"):
        raise HTTPException(409, "本次专注已结束")


@router.post("/start", status_code=201)
def start(data: Start, conn: Conn, me: Me):
    if data.plan_id is not None:
        plans.writable(conn, me, data.plan_id)
    sid, now = db.new_id(), db.now()
    try:
        conn.execute(
            """INSERT INTO focus_sessions(id,user_id,couple_id,plan_id,subject,mode,planned_minutes,
               status,started_at,last_resumed_at) VALUES (?,?,?,?,?,?,?,'running',?,?)""",
            (sid, me["id"], me["couple_id"], data.plan_id, data.subject, data.mode,
             data.planned_minutes, now, now),
        )
    except sqlite3.IntegrityError as exc:
        if exc.sqlite_errorcode != sqlite3.SQLITE_CONSTRAINT_UNIQUE:
            raise
        raise HTTPException(409, "已经有进行中的专注") from exc
    return {"session": view(owned(conn, me, sid), now)}


@router.post("/{session_id}/heartbeat")
def heartbeat(session_id: str, data: Heartbeat, conn: Conn, me: Me):
    row = owned(conn, me, session_id)
    ongoing(row)
    now = db.now()
    if data.action == "pause":
        if row["status"] != "running":
            raise HTTPException(409, "本次专注已暂停")
        conn.execute("UPDATE focus_sessions SET status='paused',accumulated_seconds=? WHERE id=?",
                     (elapsed(row, now), session_id))
    elif data.action == "resume":
        if row["status"] != "paused":
            raise HTTPException(409, "本次专注正在进行")
        conn.execute("UPDATE focus_sessions SET status='running',last_resumed_at=? WHERE id=?",
                     (now, session_id))
    other = db.partner(conn, me)
    return {"session": view(owned(conn, me, session_id), now),
            "partner_active": active(conn, other["id"], now) if other else None}


CO_STUDY_DAILY_BONUS = 20


def focus_duration_bonus(minutes: int) -> int:
    if minutes >= 60:
        return 15
    if minutes >= 45:
        return 10
    if minutes >= 25:
        return 5
    return 0


def daily_bonus(conn, cid, partner_id, now):
    day = db.local_date(now)
    lower, upper = db.day_bounds(day)
    qualified = conn.execute(
        """SELECT 1 FROM focus_sessions WHERE user_id=? AND status='completed'
           AND duration_minutes>=1 AND ended_at>=? AND ended_at<? LIMIT 1""",
        (partner_id, lower, upper),
    ).fetchone()
    if not qualified:
        session = active(conn, partner_id, now)
        if not session or session["elapsed_seconds"] < 60 or not lower <= session["started_at"] < upper:
            return 0
    inserted = conn.execute("INSERT OR IGNORE INTO couple_daily_bonuses VALUES (?,?,?)",
                            (cid, day.isoformat(), now))
    return CO_STUDY_DAILY_BONUS * inserted.rowcount


@router.post("/{session_id}/finish")
def finish(session_id: str, conn: Conn, me: Me, data: Finish | None = None):
    row = owned(conn, me, session_id)
    ongoing(row)
    now = db.now()
    seconds = elapsed(row, now)
    minutes = seconds // 60
    other = db.partner(conn, me)
    paired = bool(me["couple_id"] and other)
    before_level = db.growth(conn, me["couple_id"])["tree_level"] if paired else 1
    duration_bonus = focus_duration_bonus(minutes) if (minutes and paired) else 0
    earned = (minutes + duration_bonus) if (minutes and paired) else 0
    bonus = daily_bonus(conn, me["couple_id"], other["id"], now) if earned else 0
    session_couple_id = me["couple_id"] if earned > 0 else row["couple_id"]
    conn.execute(
        """UPDATE focus_sessions SET status='completed',couple_id=?,accumulated_seconds=?,ended_at=?,
           duration_minutes=?,earned_points=?,note=? WHERE id=?""",
        (session_couple_id, seconds, now, minutes, earned, data.note if data else "", session_id),
    )
    if not paired:
        return {
            "session": view(owned(conn, me, session_id), now),
            "earned_points": earned,
            "focus_bonus": 0,
            "co_study_bonus": bonus,
            "starlight_points": 0,
            "tree_level": 1,
            "tree_stage_name": db.TREE[0][1],
            "previous_tree_level": 1,
            "leveled_up": False,
            "next_level_points": db.TREE[1][0],
            "total_starlight_earned": 0,
        }
    db.adjust_points(conn, me["couple_id"], earned + bonus)
    growth = db.growth(conn, me["couple_id"])
    earned_row = conn.execute(
        "SELECT total_starlight_earned FROM couples WHERE id=? AND status='active'",
        (me["couple_id"],),
    ).fetchone()
    total_earned = earned_row["total_starlight_earned"] if earned_row else 0
    return {
        "session": view(owned(conn, me, session_id), now),
        "earned_points": earned,
        "focus_bonus": duration_bonus,
        "co_study_bonus": bonus,
        "starlight_points": growth["starlight_points"],
        "tree_level": growth["tree_level"],
        "tree_stage_name": growth["tree_stage_name"],
        "previous_tree_level": before_level,
        "leveled_up": growth["tree_level"] > before_level,
        "next_level_points": growth["next_level_points"],
        "total_starlight_earned": total_earned,
    }


@router.post("/{session_id}/abandon")
def abandon(session_id: str, conn: Conn, me: Me):
    row = owned(conn, me, session_id)
    ongoing(row)
    now = db.now()
    conn.execute("UPDATE focus_sessions SET status='abandoned',accumulated_seconds=?,ended_at=? WHERE id=?",
                 (elapsed(row, now), now, session_id))
    return {"session": view(owned(conn, me, session_id), now)}


@router.get("/history")
def history(conn: Conn, me: Me, days: Annotated[int, Query(ge=1, le=365)] = 7):
    now = db.now()
    today = db.local_date(now)
    first = today - timedelta(days=days - 1)
    start_ts, end_ts = db.day_bounds(first)[0], db.day_bounds(today)[1]
    buckets = {}
    for offset in range(days):
        key = (first + timedelta(days=offset)).isoformat()
        buckets[key] = {"date": key, "my_minutes": 0, "partner_minutes": 0, "sessions_count": 0}
    recent = []
    for row in sessions_in(conn, me["id"], start_ts, end_ts):
        recent.append(view(row, now))
        if row["status"] == "completed":
            bucket = buckets[db.local_date(row["ended_at"]).isoformat()]
            bucket["my_minutes"] += row["duration_minutes"]
            bucket["sessions_count"] += 1
    other = db.partner(conn, me)
    if other:
        for row in sessions_in(conn, other["id"], start_ts, end_ts):
            if row["status"] == "completed":
                buckets[db.local_date(row["ended_at"]).isoformat()]["partner_minutes"] += row["duration_minutes"]
    return {"days": list(buckets.values()), "recent_sessions": recent}
