from concurrent.futures import ThreadPoolExecutor
from datetime import datetime
from itertools import count
from threading import Barrier
from zoneinfo import ZoneInfo

import pytest
from fastapi.testclient import TestClient

from server import db
from server.app import create_app


class Clock:
    def __init__(self):
        self.value = datetime(2026, 12, 4, 12, tzinfo=ZoneInfo("Asia/Shanghai")).timestamp()

    def advance(self, seconds):
        self.value += seconds

    @property
    def day(self):
        return db.local_date(self.value).isoformat()


@pytest.fixture
def clock(monkeypatch):
    clock = Clock()
    monkeypatch.setattr(db, "now", lambda: clock.value)
    return clock


@pytest.fixture
def client(tmp_path, monkeypatch, clock):
    monkeypatch.setenv("TWINSTUDY_DB", str(tmp_path / "study.db"))
    monkeypatch.setenv("TWINSTUDY_TZ", "Asia/Shanghai")
    # Each app owns its limiter; a fresh app resets the rolling login window.
    with TestClient(create_app()) as client:
        yield client


@pytest.fixture
def api(client):
    def request(method, path, actor=None, body=None, status=200, **kwargs):
        headers = {"Authorization": f"Bearer {actor['token']}"} if actor else {}
        headers.update(kwargs.pop("headers", {}))
        if body is not None:
            kwargs["json"] = body
        response = client.request(method, "/api/v1" + path, headers=headers, **kwargs)
        assert response.status_code == status, (method, path, response.text)
        data = response.json()
        if status >= 400:
            assert set(data) == {"detail"} and isinstance(data["detail"], str)
            assert any("\u4e00" <= char <= "\u9fff" for char in data["detail"])
        return data
    return request


@pytest.fixture
def register(api):
    numbers = count(1)

    def create(username=None):
        name = username or f"student{next(numbers)}"
        return api("POST", "/auth/register", body={
            "username": name, "password": "study123", "display_name": name}, status=201)
    return create


@pytest.fixture
def login(api):
    def authenticate(username, password="study123", status=200):
        return api("POST", "/auth/login", body={"username": username, "password": password}, status=status)
    return authenticate


@pytest.fixture
def pair(api, register):
    def bind(first=None, second=None):
        first, second = first or register(), second or register()
        code = api("POST", "/couple/invite", first)["code"]
        api("POST", "/couple/bind", second, {"code": f" {code.lower()} "})
        return first, second
    return bind


@pytest.fixture
def plan(api, clock):
    def create(actor, scope="personal", status=201, **updates):
        data = {"title": "复习", "category": "数学", "scope": scope, "due_date": clock.day, **updates}
        result = api("POST", "/plans", actor, data, status=status)
        return result.get("task", result)
    return create


@pytest.fixture
def start(api):
    def create(actor, mode="free", minutes=0, status=201, **updates):
        data = {"subject": "线性代数", "mode": mode, "planned_minutes": minutes, **updates}
        result = api("POST", "/focus/start", actor, data, status=status)
        return result.get("session", result)
    return create


@pytest.fixture
def race():
    def simultaneous(*calls):
        barrier = Barrier(len(calls))

        def run(call):
            barrier.wait(timeout=10)
            return call()

        with ThreadPoolExecutor(max_workers=len(calls)) as pool:
            return list(pool.map(run, calls))
    return simultaneous
