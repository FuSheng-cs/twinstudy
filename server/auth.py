import secrets
import sqlite3
import time
from threading import Lock
from typing import Annotated

from fastapi import APIRouter, Depends, Header, HTTPException, Request
from pydantic import BaseModel, ConfigDict, Field, StringConstraints, model_validator

from . import db

router = APIRouter(prefix="/api/v1")
Conn = Annotated[sqlite3.Connection, Depends(db.connection)]
Name = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=24)]
Avatar = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=40)]


class Model(BaseModel):
    model_config = ConfigDict(allow_inf_nan=False, extra="forbid")


class Patch(Model):
    @model_validator(mode="after")
    def supplied_fields_must_have_values(self):
        if any(getattr(self, field) is None for field in self.model_fields_set):
            raise ValueError("修改的字段不能为空")
        return self


class Registration(Model):
    username: Annotated[str, StringConstraints(strip_whitespace=True, min_length=3, max_length=32)]
    password: str = Field(min_length=6)
    display_name: Name
    avatar_emoji: Avatar = "🌱"
    study_goal: str = ""


class Credentials(Model):
    username: str
    password: str


class ProfilePatch(Patch):
    display_name: Name | None = None
    avatar_emoji: Avatar | None = None
    study_goal: str | None = None
    daily_target_minutes: int | None = Field(default=None, ge=1, le=1440)


PROFILE_FIELDS = ("id", "username", "display_name", "avatar_emoji", "study_goal",
                  "daily_target_minutes", "couple_id", "starlight_points", "total_starlight_earned")


def profile(user):
    return {key: user[key] for key in PROFILE_FIELDS}


def bearer(authorization: Annotated[str | None, Header()] = None) -> str:
    scheme, _, token = (authorization or "").partition(" ")
    if scheme.lower() != "bearer" or not token.strip():
        raise HTTPException(401, "请先登录", headers={"WWW-Authenticate": "Bearer"})
    return token.strip()


Token = Annotated[str, Depends(bearer)]


def current_user(conn: Conn, token: Token):
    user = conn.execute(
        "SELECT u.* FROM users u JOIN tokens t ON t.user_id=u.id WHERE t.token_hash=?",
        (db.digest(token),),
    ).fetchone()
    if user is None:
        raise HTTPException(401, "登录凭证已失效", headers={"WWW-Authenticate": "Bearer"})
    return user


Me = Annotated[sqlite3.Row, Depends(current_user)]


def issue_token(conn, user):
    token = secrets.token_urlsafe(32)
    conn.execute("INSERT INTO tokens VALUES (?,?,?)", (db.digest(token), user["id"], db.now()))
    return {"token": token, "user": profile(user)}


def create_user(conn, data: Registration):
    uid = db.new_id()
    try:
        conn.execute(
            """INSERT INTO users (id,username,password_hash,display_name,avatar_emoji,study_goal,
               created_at) VALUES (?,?,?,?,?,?,?)""",
            (uid, data.username, db.password_hash(data.password), data.display_name,
             data.avatar_emoji, data.study_goal, db.now()),
        )
    except sqlite3.IntegrityError as exc:
        raise HTTPException(409, "用户名已被使用") from exc
    return conn.execute("SELECT * FROM users WHERE id=?", (uid,)).fetchone()


@router.post("/auth/register", status_code=201)
def register(data: Registration, conn: Conn):
    return issue_token(conn, create_user(conn, data))


class LoginLimiter:
    """Track at most ten attempts per client in a rolling minute."""

    def __init__(self):
        self.lock = Lock()
        self.events = {}
        self.next_cleanup = 0.0

    def check(self, key):
        with self.lock:
            now = time.monotonic()
            cutoff = now - 60
            if now >= self.next_cleanup:
                self.events = {k: v for k, v in self.events.items() if v[-1] > cutoff}
                self.next_cleanup = now + 60
            recent = [t for t in self.events.get(key, ()) if t > cutoff]
            if len(recent) >= 10:
                raise HTTPException(429, "登录尝试过于频繁，请稍后再试")
            self.events[key] = [*recent, now]


@router.post("/auth/login")
def login(data: Credentials, request: Request, conn: Conn):
    request.app.state.login_limiter.check(request.client.host if request.client else "local")
    user = conn.execute("SELECT * FROM users WHERE username=?", (data.username.strip(),)).fetchone()
    if user is None or not db.check_password(data.password, user["password_hash"]):
        raise HTTPException(401, "用户名或密码错误")
    return issue_token(conn, user)


@router.post("/auth/logout")
def logout(conn: Conn, me: Me, token: Token):
    conn.execute("DELETE FROM tokens WHERE token_hash=?", (db.digest(token),))
    return {"ok": True}


@router.patch("/me")
def update_me(data: ProfilePatch, conn: Conn, me: Me):
    changes = data.model_dump(exclude_unset=True)
    if changes:
        columns = ", ".join(f"{key}=?" for key in changes)
        conn.execute(f"UPDATE users SET {columns} WHERE id=?", (*changes.values(), me["id"]))
    user = conn.execute("SELECT * FROM users WHERE id=?", (me["id"],)).fetchone()
    return {"user": profile(user)}
