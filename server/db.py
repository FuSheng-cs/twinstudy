import hashlib
import hmac
import re
import secrets
import sqlite3
import time
from contextlib import contextmanager
from datetime import date, datetime, time as day_time, timedelta
from uuid import uuid4

from fastapi import HTTPException, Request

from . import config

SCHEMA = """
CREATE TABLE IF NOT EXISTS couples (
    id TEXT PRIMARY KEY, created_at REAL NOT NULL,
    status TEXT NOT NULL DEFAULT 'active' CHECK(status IN ('active','unbound')),
    starlight_points INTEGER NOT NULL DEFAULT 0 CHECK(starlight_points >= 0),
    total_starlight_earned INTEGER NOT NULL DEFAULT 0 CHECK(total_starlight_earned >= 0),
    co_study_total_seconds REAL NOT NULL DEFAULT 0 CHECK(co_study_total_seconds >= 0),
    co_study_credited_minutes INTEGER NOT NULL DEFAULT 0 CHECK(co_study_credited_minutes >= 0)
);
CREATE TABLE IF NOT EXISTS users (
    id TEXT PRIMARY KEY, username TEXT NOT NULL UNIQUE COLLATE NOCASE,
    password_hash TEXT NOT NULL, display_name TEXT NOT NULL, avatar_emoji TEXT NOT NULL,
    study_goal TEXT NOT NULL, daily_target_minutes INTEGER NOT NULL DEFAULT 60,
    couple_id TEXT REFERENCES couples(id), created_at REAL NOT NULL,
    starlight_points INTEGER NOT NULL DEFAULT 0 CHECK(starlight_points >= 0),
    total_starlight_earned INTEGER NOT NULL DEFAULT 0 CHECK(total_starlight_earned >= 0)
);
CREATE INDEX IF NOT EXISTS ix_users_couple ON users(couple_id);
CREATE TABLE IF NOT EXISTS tokens (
    token_hash TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id),
    created_at REAL NOT NULL
);
CREATE TABLE IF NOT EXISTS invites (
    code TEXT PRIMARY KEY, creator_id TEXT NOT NULL REFERENCES users(id),
    expires_at REAL NOT NULL, used_at REAL
);
CREATE INDEX IF NOT EXISTS ix_invites_creator ON invites(creator_id);
CREATE TABLE IF NOT EXISTS plans (
    id TEXT PRIMARY KEY, couple_id TEXT REFERENCES couples(id),
    creator_id TEXT NOT NULL REFERENCES users(id), scope TEXT NOT NULL,
    title TEXT NOT NULL, category TEXT NOT NULL, target_minutes INTEGER NOT NULL,
    due_date TEXT NOT NULL, note TEXT NOT NULL, created_at REAL NOT NULL,
    timer_mode TEXT NOT NULL DEFAULT 'pomodoro' CHECK(timer_mode IN ('pomodoro','free'))
);
CREATE INDEX IF NOT EXISTS ix_plans_creator_date ON plans(creator_id,due_date);
CREATE INDEX IF NOT EXISTS ix_plans_couple_date ON plans(couple_id,due_date);
CREATE TABLE IF NOT EXISTS plan_checkins (
    plan_id TEXT NOT NULL REFERENCES plans(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL REFERENCES users(id), created_at REAL NOT NULL,
    awarded_points INTEGER NOT NULL, awarded_couple_id TEXT REFERENCES couples(id),
    PRIMARY KEY(plan_id,user_id)
);
CREATE INDEX IF NOT EXISTS ix_checkins_user_time ON plan_checkins(user_id,created_at);
CREATE TABLE IF NOT EXISTS focus_sessions (
    id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id),
    couple_id TEXT REFERENCES couples(id), plan_id TEXT REFERENCES plans(id) ON DELETE SET NULL,
    subject TEXT NOT NULL, mode TEXT NOT NULL, planned_minutes INTEGER NOT NULL,
    status TEXT NOT NULL, started_at REAL NOT NULL, last_resumed_at REAL NOT NULL,
    accumulated_seconds INTEGER NOT NULL DEFAULT 0, ended_at REAL,
    duration_minutes INTEGER NOT NULL DEFAULT 0, earned_points INTEGER NOT NULL DEFAULT 0,
    co_study_minutes INTEGER NOT NULL DEFAULT 0, shared_points_earned INTEGER NOT NULL DEFAULT 0,
    note TEXT NOT NULL DEFAULT ''
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_active_focus_user ON focus_sessions(user_id)
    WHERE status IN ('running', 'paused');
CREATE INDEX IF NOT EXISTS ix_focus_user_end ON focus_sessions(user_id,ended_at);
CREATE INDEX IF NOT EXISTS ix_focus_user_start ON focus_sessions(user_id,started_at);
CREATE INDEX IF NOT EXISTS ix_focus_plan_user ON focus_sessions(plan_id, user_id, status);
CREATE TABLE IF NOT EXISTS focus_segments (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    session_id TEXT NOT NULL REFERENCES focus_sessions(id) ON DELETE CASCADE,
    user_id TEXT NOT NULL REFERENCES users(id),
    started_at REAL NOT NULL,
    ended_at REAL
);
CREATE INDEX IF NOT EXISTS ix_focus_segments_user_time ON focus_segments(user_id,started_at,ended_at);
CREATE INDEX IF NOT EXISTS ix_focus_segments_session ON focus_segments(session_id);
CREATE TABLE IF NOT EXISTS couple_co_study_intervals (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    couple_id TEXT NOT NULL REFERENCES couples(id),
    start_ts REAL NOT NULL,
    end_ts REAL NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_co_study_intervals_couple ON couple_co_study_intervals(couple_id,start_ts,end_ts);
CREATE TABLE IF NOT EXISTS couple_daily_bonuses (
    couple_id TEXT NOT NULL REFERENCES couples(id), date TEXT NOT NULL,
    awarded_at REAL NOT NULL, PRIMARY KEY(couple_id,date)
);
CREATE TABLE IF NOT EXISTS nudges (
    id TEXT PRIMARY KEY, couple_id TEXT NOT NULL REFERENCES couples(id),
    sender_id TEXT NOT NULL REFERENCES users(id), receiver_id TEXT NOT NULL REFERENCES users(id),
    kind TEXT NOT NULL, preset_key TEXT, message TEXT NOT NULL, created_at REAL NOT NULL,
    read_at REAL, ack_reply TEXT
);
CREATE INDEX IF NOT EXISTS ix_nudges_sender_time ON nudges(sender_id,created_at);
CREATE INDEX IF NOT EXISTS ix_nudges_couple_time ON nudges(couple_id,created_at);
CREATE TABLE IF NOT EXISTS rewards (
    id TEXT PRIMARY KEY, couple_id TEXT NOT NULL REFERENCES couples(id),
    creator_id TEXT NOT NULL REFERENCES users(id), title TEXT NOT NULL, description TEXT NOT NULL,
    cost_points INTEGER NOT NULL,
    pool_type TEXT NOT NULL DEFAULT 'personal' CHECK(pool_type IN ('personal','shared')),
    status TEXT NOT NULL DEFAULT 'available',
    redeemed_by TEXT REFERENCES users(id), redeemed_at REAL, fulfilled_at REAL, created_at REAL NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS ix_rewards_couple_time ON rewards(couple_id,created_at);
"""


def now() -> float:
    return time.time()


def new_id() -> str:
    return uuid4().hex


@contextmanager
def connect():
    path = config.database_path()
    path.parent.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(path, timeout=15, check_same_thread=False)
    try:
        conn.row_factory = sqlite3.Row
        conn.execute("PRAGMA busy_timeout=15000")
        conn.execute("PRAGMA foreign_keys=ON")
        conn.execute("PRAGMA journal_mode=WAL")
        with conn:
            yield conn
    finally:
        conn.close()


def initialize():
    with connect() as conn:
        existing_tables = {
            row[0] for row in conn.execute("SELECT name FROM sqlite_master WHERE type='table'")
        }
        existing_couple_cols = (
            {row["name"] for row in conn.execute("PRAGMA table_info(couples)")}
            if "couples" in existing_tables
            else set()
        )
        existing_reward_cols = (
            {row["name"] for row in conn.execute("PRAGMA table_info(rewards)")}
            if "rewards" in existing_tables
            else set()
        )
        was_pre_dual_pool = (
            "couples" in existing_tables
            and "co_study_credited_minutes" not in existing_couple_cols
        )
        was_pre_reward_replenish = (
            "rewards" in existing_tables
            and "sort_order" not in existing_reward_cols
        )

        conn.executescript("BEGIN IMMEDIATE;\n" + SCHEMA + "\nCOMMIT;")

        conn.execute("BEGIN IMMEDIATE")
        couple_cols = {row["name"] for row in conn.execute("PRAGMA table_info(couples)")}
        if "total_starlight_earned" not in couple_cols:
            conn.execute(
                "ALTER TABLE couples ADD COLUMN total_starlight_earned INTEGER NOT NULL DEFAULT 0"
            )
            conn.execute("UPDATE couples SET total_starlight_earned=starlight_points")
        if "co_study_total_seconds" not in couple_cols:
            conn.execute(
                "ALTER TABLE couples ADD COLUMN co_study_total_seconds REAL NOT NULL DEFAULT 0"
            )
        if "co_study_credited_minutes" not in couple_cols:
            conn.execute(
                "ALTER TABLE couples ADD COLUMN co_study_credited_minutes INTEGER NOT NULL DEFAULT 0"
            )

        user_cols = {row["name"] for row in conn.execute("PRAGMA table_info(users)")}
        if "starlight_points" not in user_cols:
            conn.execute(
                "ALTER TABLE users ADD COLUMN starlight_points INTEGER NOT NULL DEFAULT 0"
            )
        if "total_starlight_earned" not in user_cols:
            conn.execute(
                "ALTER TABLE users ADD COLUMN total_starlight_earned INTEGER NOT NULL DEFAULT 0"
            )

        focus_cols = {row["name"] for row in conn.execute("PRAGMA table_info(focus_sessions)")}
        if "co_study_minutes" not in focus_cols:
            conn.execute(
                "ALTER TABLE focus_sessions ADD COLUMN co_study_minutes INTEGER NOT NULL DEFAULT 0"
            )
        if "shared_points_earned" not in focus_cols:
            conn.execute(
                "ALTER TABLE focus_sessions ADD COLUMN shared_points_earned INTEGER NOT NULL DEFAULT 0"
            )
        conn.execute(
            "CREATE INDEX IF NOT EXISTS ix_focus_plan_user ON focus_sessions(plan_id, user_id, status)"
        )

        plan_cols = {row["name"] for row in conn.execute("PRAGMA table_info(plans)")}
        if "timer_mode" not in plan_cols:
            conn.execute(
                "ALTER TABLE plans ADD COLUMN timer_mode TEXT NOT NULL DEFAULT 'pomodoro'"
            )
            conn.execute(
                """UPDATE plans
                   SET timer_mode='free', target_minutes=0,
                       note=TRIM(REPLACE(note, '[free]', ''))
                   WHERE note LIKE '%[free]%'"""
            )

        reward_cols = {row["name"] for row in conn.execute("PRAGMA table_info(rewards)")}
        if "pool_type" not in reward_cols:
            conn.execute(
                "ALTER TABLE rewards ADD COLUMN pool_type TEXT NOT NULL DEFAULT 'personal'"
            )
        if "sort_order" not in reward_cols:
            conn.execute(
                "ALTER TABLE rewards ADD COLUMN sort_order INTEGER NOT NULL DEFAULT 0"
            )
        conn.execute(
            "CREATE INDEX IF NOT EXISTS ix_rewards_couple_sort ON rewards(couple_id,sort_order DESC,created_at DESC)"
        )

        if was_pre_reward_replenish:
            # One-time migration: assign deterministic slot order preserving prior created_at DESC order,
            # and backfill one fresh available voucher at the original slot for previously redeemed/fulfilled
            # vouchers on active couples (deduplicated by title + pool_type so existing available items are not duplicated).
            couple_ids = [
                r["couple_id"]
                for r in conn.execute("SELECT DISTINCT couple_id FROM rewards").fetchall()
            ]
            for cid in couple_ids:
                ordered = conn.execute(
                    "SELECT id FROM rewards WHERE couple_id=? ORDER BY created_at ASC, id DESC",
                    (cid,),
                ).fetchall()
                for idx, row in enumerate(ordered, start=1):
                    conn.execute(
                        "UPDATE rewards SET sort_order=? WHERE id=?",
                        (idx, row["id"]),
                    )
            active_cids = {
                r["id"]
                for r in conn.execute("SELECT id FROM couples WHERE status='active'").fetchall()
            }
            for cid in couple_ids:
                if cid not in active_cids:
                    continue
                rows = conn.execute(
                    """SELECT id, creator_id, title, description, cost_points, pool_type,
                              status, created_at, sort_order
                       FROM rewards WHERE couple_id=?
                       ORDER BY sort_order DESC, created_at DESC, id ASC""",
                    (cid,),
                ).fetchall()
                available_keys = {
                    (r["title"], r["pool_type"])
                    for r in rows
                    if r["status"] == "available"
                }
                for r in rows:
                    if r["status"] not in ("redeemed", "fulfilled"):
                        continue
                    key = (r["title"], r["pool_type"])
                    if key in available_keys:
                        continue
                    conn.execute(
                        """INSERT INTO rewards(
                               id, couple_id, creator_id, title, description,
                               cost_points, pool_type, status, created_at, sort_order
                           ) VALUES (?,?,?,?,?,?,?,'available',?,?)""",
                        (
                            new_id(),
                            cid,
                            r["creator_id"],
                            r["title"],
                            r["description"],
                            r["cost_points"],
                            r["pool_type"],
                            r["created_at"],
                            r["sort_order"],
                        ),
                    )
                    available_keys.add(key)

        if was_pre_dual_pool:
            # One-time migration: split each active couple's legacy starlight_points evenly
            # into both partners' personal pools, reset shared pool to 0, preserve tree XP.
            legacy_couples = conn.execute(
                "SELECT id, starlight_points FROM couples WHERE status='active' AND starlight_points>0"
            ).fetchall()
            for row in legacy_couples:
                cid = row["id"]
                balance = row["starlight_points"]
                members = [
                    u["id"]
                    for u in conn.execute(
                        "SELECT id FROM users WHERE couple_id=? ORDER BY created_at, id",
                        (cid,),
                    )
                ]
                if len(members) >= 2:
                    share = (balance + 1) // 2
                    for uid in members:
                        conn.execute(
                            """UPDATE users SET starlight_points=starlight_points+?,
                               total_starlight_earned=total_starlight_earned+? WHERE id=?""",
                            (share, share, uid),
                        )
                elif len(members) == 1:
                    conn.execute(
                        """UPDATE users SET starlight_points=starlight_points+?,
                           total_starlight_earned=total_starlight_earned+? WHERE id=?""",
                        (balance, balance, members[0]),
                    )
                conn.execute("UPDATE couples SET starlight_points=0 WHERE id=?", (cid,))


def connection(request: Request):
    with connect() as conn:
        conn.execute("BEGIN" if request.method == "GET" else "BEGIN IMMEDIATE")
        yield conn


def digest(value: str) -> str:
    return hashlib.sha256(value.encode()).hexdigest()


def password_hash(password: str) -> str:
    salt = secrets.token_hex(16)
    hashed = hashlib.pbkdf2_hmac("sha256", password.encode(), bytes.fromhex(salt), 310_000)
    return f"{salt}${hashed.hex()}"


def check_password(password: str, stored: str) -> bool:
    try:
        salt, expected = stored.split("$")
        hashed = hashlib.pbkdf2_hmac("sha256", password.encode(), bytes.fromhex(salt), 310_000)
        return hmac.compare_digest(hashed.hex(), expected)
    except ValueError:
        return False


def local_date(timestamp: float) -> date:
    return datetime.fromtimestamp(timestamp, config.timezone()).date()


def parse_date(value: str) -> date:
    try:
        if re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2}", value):
            return date.fromisoformat(value)
    except ValueError:
        pass
    raise HTTPException(422, "请输入有效的日期，格式为 YYYY-MM-DD")


def requested_date(value: str | None) -> date:
    return local_date(now()) if value is None else parse_date(value)


def day_bounds(day: date) -> tuple[float, float]:
    tz = config.timezone()
    # Ordinal arithmetic also supports a query for 9999-12-31.
    epoch = date(1970, 1, 1)

    def midnight(d):
        offset = datetime.combine(d, day_time.min, tz).utcoffset()
        return (d - epoch).days * 86400.0 - offset.total_seconds()

    start = midnight(day)
    end = start + 86400 if day == date.max else midnight(day + timedelta(days=1))
    return start, end


def partner(conn, user):
    return conn.execute(
        "SELECT * FROM users WHERE couple_id=? AND id<>?", (user["couple_id"], user["id"])
    ).fetchone()


TREE = (
    (0, "嫩芽萌动"),
    (300, "晨露小苗"),
    (1500, "向阳枝桠"),
    (5000, "繁花初绽"),
    (12000, "星光树冠"),
    (24000, "双星守望树"),
)
TREE_RING_BASE = TREE[-1][0]
TREE_RING_STEP = 8000


def tree_stage(earned: int) -> tuple[int, str, int, int]:
    """Return (level, stage_name, current_stage_min_points, next_level_points)."""
    safe = max(0, int(earned))
    if safe >= TREE_RING_BASE:
        extra_rings = (safe - TREE_RING_BASE) // TREE_RING_STEP
        level = len(TREE) + extra_rings
        stage_name = TREE[-1][1] if extra_rings == 0 else f"守望年轮·第{extra_rings}圈"
        current_min = TREE_RING_BASE + extra_rings * TREE_RING_STEP
        return level, stage_name, current_min, current_min + TREE_RING_STEP
    level = sum(safe >= threshold for threshold, _ in TREE)
    current_min, stage_name = TREE[level - 1]
    return level, stage_name, current_min, TREE[level][0]


def user_points(conn, user_id) -> int:
    if not user_id:
        return 0
    row = conn.execute("SELECT starlight_points FROM users WHERE id=?", (user_id,)).fetchone()
    return row["starlight_points"] if row else 0


def adjust_user_points(conn, user_id, delta):
    if not user_id or not delta:
        return
    conn.execute(
        """UPDATE users SET starlight_points=MAX(0,starlight_points+?),
           total_starlight_earned=MAX(0,total_starlight_earned+?) WHERE id=?""",
        (delta, delta, user_id),
    )


def adjust_tree_growth(conn, couple_id, delta):
    if not couple_id or not delta:
        return
    conn.execute(
        "UPDATE couples SET total_starlight_earned=MAX(0,total_starlight_earned+?) WHERE id=?",
        (delta, couple_id),
    )


def adjust_shared_points(conn, couple_id, delta):
    if not couple_id or not delta:
        return
    conn.execute(
        """UPDATE couples SET starlight_points=MAX(0,starlight_points+?),
           total_starlight_earned=MAX(0,total_starlight_earned+?) WHERE id=?""",
        (delta, delta, couple_id),
    )


def adjust_points(conn, couple_id, delta):
    adjust_shared_points(conn, couple_id, delta)


def growth(conn, couple_id):
    row = conn.execute("SELECT * FROM couples WHERE id=? AND status='active'", (couple_id,)).fetchone()
    earned = row["total_starlight_earned"] if row else 0
    shared = row["starlight_points"] if row else 0
    level, stage_name, _, next_points = tree_stage(earned)
    return {
        "starlight_points": shared,
        "shared_starlight_points": shared,
        "tree_level": level,
        "tree_stage_name": stage_name,
        "next_level_points": next_points,
    }


def today_co_study_minutes(conn, couple_id, day) -> int:
    if not couple_id:
        return 0
    lower, upper = day_bounds(day)
    rows = conn.execute(
        """SELECT start_ts, end_ts FROM couple_co_study_intervals
           WHERE couple_id=? AND end_ts>? AND start_ts<?""",
        (couple_id, lower, upper),
    ).fetchall()
    total_sec = sum(
        max(0.0, min(r["end_ts"], upper) - max(r["start_ts"], lower))
        for r in rows
    )
    return int(total_sec + 1e-6) // 60


def tree_details(conn, couple_id, user_id=None, partner_id=None):
    row = conn.execute(
        "SELECT total_starlight_earned FROM couples WHERE id=? AND status='active'",
        (couple_id,),
    ).fetchone()
    earned = row["total_starlight_earned"] if row else 0
    _, _, current_stage_min_points, next_level_points = tree_stage(earned)
    points_to_next_level = max(0, next_level_points - earned)

    def focus_minutes_for(uid):
        if not couple_id or uid is None:
            return 0
        return conn.execute(
            """SELECT COALESCE(SUM(duration_minutes),0) FROM focus_sessions
               WHERE couple_id=? AND user_id=? AND status='completed'""",
            (couple_id, uid),
        ).fetchone()[0]

    my_minutes = focus_minutes_for(user_id)
    partner_minutes = focus_minutes_for(partner_id)
    return {
        "current_stage_min_points": current_stage_min_points,
        "points_to_next_level": points_to_next_level,
        "my_tree_focus_minutes": my_minutes,
        "partner_tree_focus_minutes": partner_minutes,
        "total_tree_focus_minutes": my_minutes + partner_minutes,
    }
