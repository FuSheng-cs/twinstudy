from typing import Annotated, Literal
from uuid import UUID, uuid5

from fastapi import APIRouter, Header, HTTPException
from pydantic import Field, StringConstraints, model_validator

from . import db
from .auth import Conn, Me, Model, Patch

router = APIRouter(prefix="/api/v1/plans")
Title = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=60)]
Category = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=20)]
Minutes = Annotated[int, Field(ge=0, le=480)]
Note = Annotated[str, Field(max_length=200)]
PlanTimerMode = Literal["pomodoro", "free"]


class NewPlan(Model):
    title: Title
    category: Category
    scope: Literal["personal", "shared"]
    target_minutes: Minutes = 45
    timer_mode: PlanTimerMode = "pomodoro"
    due_date: str = Field(default_factory=lambda: db.local_date(db.now()).isoformat())
    note: Note = ""

    @model_validator(mode="after")
    def validate_timer_mode(self):
        if self.timer_mode == "free":
            self.target_minutes = 0
        elif self.target_minutes < 5 or self.target_minutes > 480:
            raise ValueError("番茄任务的目标时长需在 5 到 480 分钟之间")
        return self


class PlanPatch(Patch):
    title: Title | None = None
    category: Category | None = None
    target_minutes: Minutes | None = None
    timer_mode: PlanTimerMode | None = None
    note: Note | None = None


class Checkin(Model):
    completed: bool | None = None


def lookup(conn, plan_id):
    row = conn.execute("SELECT * FROM plans WHERE id=?", (plan_id,)).fetchone()
    if row is None:
        raise HTTPException(404, "计划不存在")
    return row


def writable(conn, me, plan_id):
    plan = lookup(conn, plan_id)
    if plan["scope"] == "personal":
        allowed = plan["creator_id"] == me["id"]
    else:
        allowed = me["couple_id"] and plan["couple_id"] == me["couple_id"]
    if not allowed:
        raise HTTPException(403, "无权操作此计划")
    return plan


def focused_minutes(conn, plan_id, user_id) -> int:
    if not user_id:
        return 0
    return int(
        conn.execute(
            """SELECT COALESCE(SUM(duration_minutes), 0) FROM focus_sessions
               WHERE plan_id=? AND user_id=? AND status='completed'""",
            (plan_id, user_id),
        ).fetchone()[0]
    )


def task_view(conn, plan, uid, partner_id):
    completed = {r[0] for r in conn.execute(
        "SELECT user_id FROM plan_checkins WHERE plan_id=?", (plan["id"],))}
    return {
        **dict(plan),
        "my_completed": uid in completed,
        "partner_completed": partner_id in completed,
        "my_focused_minutes": focused_minutes(conn, plan["id"], uid),
        "partner_focused_minutes": focused_minutes(conn, plan["id"], partner_id),
    }


def tasks_on(conn, me, other, day):
    pid = other["id"] if other else None
    groups = {"my_tasks": [], "partner_tasks": [], "shared_tasks": []}
    rows = conn.execute(
        """SELECT p.*,
               EXISTS(SELECT 1 FROM plan_checkins c WHERE c.plan_id=p.id AND c.user_id=?) AS my_completed,
               EXISTS(SELECT 1 FROM plan_checkins c WHERE c.plan_id=p.id AND c.user_id=?) AS partner_completed,
               (SELECT COALESCE(SUM(f.duration_minutes), 0) FROM focus_sessions f
                WHERE f.plan_id=p.id AND f.user_id=? AND f.status='completed') AS my_focused_minutes,
               (SELECT COALESCE(SUM(f.duration_minutes), 0) FROM focus_sessions f
                WHERE f.plan_id=p.id AND f.user_id=? AND f.status='completed') AS partner_focused_minutes
           FROM plans p WHERE due_date=? AND
           ((scope='personal' AND creator_id=?) OR (couple_id=? AND
           (scope='shared' OR creator_id=?))) ORDER BY created_at,id""",
        (me["id"], pid, me["id"], pid, day.isoformat(), me["id"], me["couple_id"], pid),
    )
    for row in rows:
        task = dict(row)
        task["my_completed"] = bool(task["my_completed"])
        task["partner_completed"] = bool(task["partner_completed"])
        task["my_focused_minutes"] = int(task["my_focused_minutes"])
        task["partner_focused_minutes"] = int(task["partner_focused_minutes"])
        key = "shared_tasks" if task["scope"] == "shared" else (
            "my_tasks" if task["creator_id"] == me["id"] else "partner_tasks")
        groups[key].append(task)
    return groups


def for_caller(conn, me, plan):
    other = db.partner(conn, me)
    return task_view(conn, plan, me["id"], other["id"] if other else None)


@router.get("")
def list_plans(conn: Conn, me: Me, date: str | None = None):
    day = db.requested_date(date)
    return {"date": day.isoformat(), **tasks_on(conn, me, db.partner(conn, me), day)}


@router.post("", status_code=201)
def create(data: NewPlan, conn: Conn, me: Me,
           request_key: Annotated[UUID | None, Header(alias="Idempotency-Key")] = None):
    day = db.requested_date(data.due_date)
    if data.scope == "shared" and me["couple_id"] is None:
        raise HTTPException(409, "请先与学习伙伴配对")
    pid = uuid5(UUID(me["id"]), str(request_key)).hex if request_key else db.new_id()
    if request_key:
        previous = conn.execute("SELECT * FROM plans WHERE id=?", (pid,)).fetchone()
        if previous:
            writable(conn, me, pid)
            fields = ("title", "category", "scope", "note", "target_minutes", "due_date", "timer_mode")
            if any(previous[key] != getattr(data, key) for key in fields):
                raise HTTPException(409, "本次提交已保存，请重新创建修改后的计划")
            return {"task": for_caller(conn, me, previous)}
    conn.execute(
        """INSERT INTO plans(
               id, couple_id, creator_id, scope, title, category,
               target_minutes, due_date, note, created_at, timer_mode
           ) VALUES (?,?,?,?,?,?,?,?,?,?,?)""",
        (pid, me["couple_id"], me["id"], data.scope, data.title, data.category,
         data.target_minutes, day.isoformat(), data.note, db.now(), data.timer_mode),
    )
    return {"task": for_caller(conn, me, lookup(conn, pid))}


@router.patch("/{plan_id}")
def edit(plan_id: str, data: PlanPatch, conn: Conn, me: Me):
    plan = writable(conn, me, plan_id)
    changes = data.model_dump(exclude_unset=True)
    if changes:
        next_mode = changes.get("timer_mode", plan["timer_mode"])
        if next_mode == "free":
            changes["target_minutes"] = 0
        else:
            next_minutes = changes.get("target_minutes", plan["target_minutes"])
            if next_minutes < 5 or next_minutes > 480:
                raise HTTPException(422, "番茄任务的目标时长需在 5 到 480 分钟之间")
        columns = ", ".join(f"{key}=?" for key in changes)
        conn.execute(f"UPDATE plans SET {columns} WHERE id=?", (*changes.values(), plan_id))
    return {"task": for_caller(conn, me, lookup(conn, plan_id))}


PLAN_CHECKIN_POINTS = 5
PLAN_DAILY_REWARD_LIMIT = 3


@router.post("/{plan_id}/toggle")
def toggle(plan_id: str, conn: Conn, me: Me, data: Checkin | None = None):
    plan = writable(conn, me, plan_id)
    cid = me["couple_id"]
    before = db.user_points(conn, me["id"])
    check = conn.execute("SELECT * FROM plan_checkins WHERE plan_id=? AND user_id=?",
                         (plan_id, me["id"])).fetchone()
    desired = data.completed if data and data.completed is not None else check is None
    now = db.now()
    if desired and check is None:
        points = 0
        day_start, day_end = db.day_bounds(db.local_date(now))
        rewarded_today = conn.execute(
            """SELECT COUNT(*) FROM plan_checkins
               WHERE user_id=? AND awarded_points>0 AND created_at>=? AND created_at<?""",
            (me["id"], day_start, day_end),
        ).fetchone()[0]
        if rewarded_today < PLAN_DAILY_REWARD_LIMIT:
            points = PLAN_CHECKIN_POINTS
        awarded_cid = cid if (cid and points > 0) else None
        conn.execute("INSERT INTO plan_checkins VALUES (?,?,?,?,?)",
                     (plan_id, me["id"], now, points, awarded_cid))
        if points:
            db.adjust_user_points(conn, me["id"], points)
            if awarded_cid:
                db.adjust_tree_growth(conn, awarded_cid, points)
    elif not desired and check:
        conn.execute("DELETE FROM plan_checkins WHERE plan_id=? AND user_id=?", (plan_id, me["id"]))
        if check["awarded_points"]:
            db.adjust_user_points(conn, me["id"], -check["awarded_points"])
            if check["awarded_couple_id"]:
                db.adjust_tree_growth(conn, check["awarded_couple_id"], -check["awarded_points"])
    my_balance = db.user_points(conn, me["id"])
    shared_balance = db.growth(conn, cid)["shared_starlight_points"]
    return {
        "task": for_caller(conn, me, plan),
        "starlight_points": my_balance,
        "my_starlight_points": my_balance,
        "shared_starlight_points": shared_balance,
        "points_delta": my_balance - before,
    }


@router.delete("/{plan_id}")
def delete(plan_id: str, conn: Conn, me: Me):
    writable(conn, me, plan_id)
    conn.execute("DELETE FROM plans WHERE id=?", (plan_id,))
    return {"ok": True}
