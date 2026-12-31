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


def session_limit_seconds(row) -> int:
    return (row["planned_minutes"] if row["mode"] == "pomodoro" else 240) * 60


def elapsed(row, now):
    seconds = row["accumulated_seconds"]
    if row["status"] == "running":
        seconds += max(0, int(now - row["last_resumed_at"]))
    return max(0, min(seconds, session_limit_seconds(row)))


def merge_intervals(intervals: list[tuple[float, float]]) -> list[tuple[float, float]]:
    cleaned = sorted((s, e) for s, e in intervals if e > s + 1e-9)
    if not cleaned:
        return []
    merged = [cleaned[0]]
    for s, e in cleaned[1:]:
        prev_s, prev_e = merged[-1]
        if s <= prev_e + 1e-6:
            merged[-1] = (prev_s, max(prev_e, e))
        else:
            merged.append((s, e))
    return merged


def intersect_intervals(
    first: list[tuple[float, float]],
    second: list[tuple[float, float]],
) -> list[tuple[float, float]]:
    a = merge_intervals(first)
    b = merge_intervals(second)
    i = j = 0
    out: list[tuple[float, float]] = []
    while i < len(a) and j < len(b):
        start = max(a[i][0], b[j][0])
        end = min(a[i][1], b[j][1])
        if end > start + 1e-9:
            out.append((start, end))
        if a[i][1] < b[j][1]:
            i += 1
        else:
            j += 1
    return out


def clip_intervals(
    intervals: list[tuple[float, float]],
    lower: float,
    upper: float,
) -> list[tuple[float, float]]:
    out = []
    for s, e in intervals:
        cs, ce = max(s, lower), min(e, upper)
        if ce > cs + 1e-9:
            out.append((cs, ce))
    return out


def close_open_segment(conn, row, now):
    cap = session_limit_seconds(row)
    remaining = max(0, cap - row["accumulated_seconds"])
    seg_end = min(now, row["last_resumed_at"] + remaining)
    conn.execute(
        "UPDATE focus_segments SET ended_at=MAX(started_at, ?) WHERE session_id=? AND ended_at IS NULL",
        (seg_end, row["id"]),
    )


def session_active_intervals(conn, row, now) -> list[tuple[float, float]]:
    cap = float(session_limit_seconds(row))
    segs = conn.execute(
        "SELECT started_at, ended_at FROM focus_segments WHERE session_id=? ORDER BY id",
        (row["id"],),
    ).fetchall()
    if not segs:
        dur = float(elapsed(row, now))
        if dur <= 0:
            return []
        end_ts = row["ended_at"] if row["ended_at"] is not None else now
        if row["started_at"] + dur <= end_ts + 1e-6:
            return [(row["started_at"], row["started_at"] + dur)]
        return [(max(0.0, end_ts - dur), end_ts)]
    out: list[tuple[float, float]] = []
    used = 0.0
    for seg in segs:
        s = seg["started_at"]
        e = seg["ended_at"] if seg["ended_at"] is not None else now
        if e <= s + 1e-9:
            continue
        allow = cap - used
        if allow <= 1e-9:
            break
        clamped_e = min(e, s + allow)
        out.append((s, clamped_e))
        used += clamped_e - s
    return merge_intervals(out)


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
        conn.execute(
            "INSERT INTO focus_segments(session_id,user_id,started_at,ended_at) VALUES (?,?,?,NULL)",
            (sid, me["id"], now),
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
        close_open_segment(conn, row, now)
        conn.execute("UPDATE focus_sessions SET status='paused',accumulated_seconds=? WHERE id=?",
                     (elapsed(row, now), session_id))
    elif data.action == "resume":
        if row["status"] != "paused":
            raise HTTPException(409, "本次专注正在进行")
        conn.execute("UPDATE focus_sessions SET status='running',last_resumed_at=? WHERE id=?",
                     (now, session_id))
        conn.execute(
            "INSERT INTO focus_segments(session_id,user_id,started_at,ended_at) VALUES (?,?,?,NULL)",
            (session_id, me["id"], now),
        )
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


def settle_co_study_overlap(conn, cid, row, partner_id, now) -> tuple[int, int, int]:
    """Compute real-time simultaneous study overlap with partner and credit deduplicated shared pool points.

    Returns (session_co_study_minutes, overlap_points_awarded, daily_bonus_awarded).
    """
    couple_row = conn.execute(
        """SELECT created_at, co_study_total_seconds, co_study_credited_minutes
           FROM couples WHERE id=? AND status='active'""",
        (cid,),
    ).fetchone()
    if couple_row is None:
        return 0, 0, 0

    paired_since = couple_row["created_at"]
    my_intervals = clip_intervals(session_active_intervals(conn, row, now), paired_since, float("inf"))
    if not my_intervals:
        return 0, 0, 0

    min_start, max_end = my_intervals[0][0], my_intervals[-1][1]
    partner_rows = conn.execute(
        """SELECT * FROM focus_sessions
           WHERE user_id=? AND (status IN ('running','paused') OR (status='completed' AND duration_minutes>=1))
             AND started_at<? AND (ended_at IS NULL OR ended_at>?)""",
        (partner_id, max_end, min_start),
    ).fetchall()
    partner_intervals: list[tuple[float, float]] = []
    for p_row in partner_rows:
        partner_intervals.extend(
            clip_intervals(session_active_intervals(conn, p_row, now), paired_since, float("inf"))
        )
    if not partner_intervals:
        return 0, 0, 0

    overlaps = intersect_intervals(my_intervals, partner_intervals)
    session_overlap_seconds = sum(e - s for s, e in overlaps)
    session_co_study_minutes = int(session_overlap_seconds + 1e-6) // 60
    if session_overlap_seconds + 1e-6 < 60.0:
        return 0, 0, 0

    ov_min, ov_max = overlaps[0][0], overlaps[-1][1]
    existing = conn.execute(
        """SELECT id, start_ts, end_ts FROM couple_co_study_intervals
           WHERE couple_id=? AND end_ts>=? AND start_ts<=?""",
        (cid, ov_min - 1e-6, ov_max + 1e-6),
    ).fetchall()
    old_len = sum(r["end_ts"] - r["start_ts"] for r in existing)
    merged = merge_intervals([(r["start_ts"], r["end_ts"]) for r in existing] + overlaps)
    new_len = sum(e - s for s, e in merged)
    delta_seconds = max(0.0, new_len - old_len)

    overlap_points = 0
    if delta_seconds > 1e-6:
        if existing:
            placeholders = ",".join("?" for _ in existing)
            conn.execute(
                f"DELETE FROM couple_co_study_intervals WHERE id IN ({placeholders})",
                [r["id"] for r in existing],
            )
        conn.executemany(
            "INSERT INTO couple_co_study_intervals(couple_id,start_ts,end_ts) VALUES (?,?,?)",
            [(cid, s, e) for s, e in merged],
        )
        new_total_seconds = couple_row["co_study_total_seconds"] + delta_seconds
        new_credited_minutes = int(new_total_seconds + 1e-6) // 60
        overlap_points = max(0, new_credited_minutes - couple_row["co_study_credited_minutes"])
        conn.execute(
            "UPDATE couples SET co_study_total_seconds=?, co_study_credited_minutes=? WHERE id=?",
            (new_total_seconds, new_credited_minutes, cid),
        )

    daily_bonus = 0
    if overlap_points > 0:
        day = db.local_date(now)
        inserted = conn.execute(
            "INSERT OR IGNORE INTO couple_daily_bonuses VALUES (?,?,?)",
            (cid, day.isoformat(), now),
        )
        daily_bonus = CO_STUDY_DAILY_BONUS * inserted.rowcount
    return session_co_study_minutes, overlap_points, daily_bonus


def linked_plan_summary(conn, me, plan_id):
    if not plan_id:
        return None
    try:
        plan = plans.writable(conn, me, plan_id)
    except HTTPException:
        return None
    view_data = plans.task_view(conn, plan, me["id"], None)
    return {
        "id": view_data["id"],
        "title": view_data["title"],
        "scope": view_data["scope"],
        "timer_mode": view_data["timer_mode"],
        "target_minutes": view_data["target_minutes"],
        "my_completed": view_data["my_completed"],
        "my_focused_minutes": view_data["my_focused_minutes"],
    }


@router.post("/{session_id}/finish")
def finish(session_id: str, conn: Conn, me: Me, data: Finish | None = None):
    row = owned(conn, me, session_id)
    ongoing(row)
    now = db.now()
    close_open_segment(conn, row, now)
    seconds = elapsed(row, now)
    minutes = seconds // 60
    other = db.partner(conn, me)
    paired = bool(me["couple_id"] and other)
    cid = me["couple_id"] if paired else None
    before_level = db.growth(conn, cid)["tree_level"] if paired else 1

    # Personal pool: always earns points when >= 1 minute (independent of pairing).
    duration_bonus = focus_duration_bonus(minutes) if minutes else 0
    earned = (minutes + duration_bonus) if minutes else 0
    if earned > 0:
        db.adjust_user_points(conn, me["id"], earned)

    # Shared pool: ONLY earns when paired AND real simultaneous overlap >= 1 minute.
    co_study_minutes = 0
    co_study_points = 0
    co_study_bonus = 0
    if paired and minutes > 0:
        co_study_minutes, co_study_points, co_study_bonus = settle_co_study_overlap(
            conn, cid, row, other["id"], now
        )
    shared_points_earned = co_study_points + co_study_bonus

    session_couple_id = cid if (paired and minutes > 0) else row["couple_id"]
    conn.execute(
        """UPDATE focus_sessions SET status='completed',couple_id=?,accumulated_seconds=?,ended_at=?,
           duration_minutes=?,earned_points=?,co_study_minutes=?,shared_points_earned=?,note=?
           WHERE id=?""",
        (session_couple_id, seconds, now, minutes, earned, co_study_minutes, shared_points_earned,
         data.note if data else "", session_id),
    )

    linked_plan = linked_plan_summary(conn, me, row["plan_id"])
    my_balance = db.user_points(conn, me["id"])
    if not paired:
        return {
            "session": view(owned(conn, me, session_id), now),
            "earned_points": earned,
            "focus_bonus": duration_bonus,
            "co_study_minutes": 0,
            "co_study_points": 0,
            "co_study_bonus": 0,
            "shared_points_earned": 0,
            "my_starlight_points": my_balance,
            "shared_starlight_points": 0,
            "starlight_points": 0,
            "tree_level": 1,
            "tree_stage_name": db.TREE[0][1],
            "previous_tree_level": 1,
            "leveled_up": False,
            "next_level_points": db.TREE[1][0],
            "total_starlight_earned": 0,
            "linked_plan": linked_plan,
        }

    # Tree growth accumulates both personal output during pairing and shared co-study gains.
    if earned > 0:
        db.adjust_tree_growth(conn, cid, earned)
    if shared_points_earned > 0:
        db.adjust_shared_points(conn, cid, shared_points_earned)

    growth = db.growth(conn, cid)
    earned_row = conn.execute(
        "SELECT total_starlight_earned FROM couples WHERE id=? AND status='active'",
        (cid,),
    ).fetchone()
    total_earned = earned_row["total_starlight_earned"] if earned_row else 0
    return {
        "session": view(owned(conn, me, session_id), now),
        "earned_points": earned,
        "focus_bonus": duration_bonus,
        "co_study_minutes": co_study_minutes,
        "co_study_points": co_study_points,
        "co_study_bonus": co_study_bonus,
        "shared_points_earned": shared_points_earned,
        "my_starlight_points": my_balance,
        "shared_starlight_points": growth["shared_starlight_points"],
        "starlight_points": growth["starlight_points"],
        "tree_level": growth["tree_level"],
        "tree_stage_name": growth["tree_stage_name"],
        "previous_tree_level": before_level,
        "leveled_up": growth["tree_level"] > before_level,
        "next_level_points": growth["next_level_points"],
        "total_starlight_earned": total_earned,
        "linked_plan": linked_plan,
    }


@router.post("/{session_id}/abandon")
def abandon(session_id: str, conn: Conn, me: Me):
    row = owned(conn, me, session_id)
    ongoing(row)
    now = db.now()
    close_open_segment(conn, row, now)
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
