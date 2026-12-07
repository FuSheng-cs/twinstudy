from contextlib import asynccontextmanager

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from starlette.datastructures import MutableHeaders
from starlette.exceptions import HTTPException
from starlette.responses import JSONResponse

from . import auth, config, couple, db, focus, nudges, plans


class JSON(JSONResponse):
    media_type = "application/json; charset=utf-8"


class RequestLimits:
    limit = 1_000_000

    def __init__(self, app):
        self.app = app

    async def __call__(self, scope, receive, send):
        if scope["type"] != "http":
            return await self.app(scope, receive, send)

        async def send_headers(message):
            if message["type"] == "http.response.start":
                headers = MutableHeaders(scope=message)
                headers["X-Content-Type-Options"] = "nosniff"
                if scope["path"].startswith("/api/"):
                    headers["Cache-Control"] = "no-store"
                if headers.get("content-type") == "application/json":
                    headers["Content-Type"] = JSON.media_type
            await send(message)

        async def too_large():
            await JSON({"detail": "请求体超过大小限制"}, 413)(scope, receive, send_headers)

        length = dict(scope["headers"]).get(b"content-length")
        if length is not None:
            # Compare decimal digits without converting an unbounded header to int.
            if not length.isdigit():
                return await JSON({"detail": "请求长度无效"}, 400)(scope, receive, send_headers)
            digits = length.lstrip(b"0")
            maximum = str(self.limit).encode("ascii")
            if (len(digits), digits) > (len(maximum), maximum):
                return await too_large()
        body = bytearray()
        while True:
            message = await receive()
            if message["type"] == "http.disconnect":
                return
            chunk = message.get("body", b"")
            if len(body) + len(chunk) > self.limit:
                return await too_large()
            body.extend(chunk)
            if not message.get("more_body", False):
                break

        delivered = False

        async def replay():
            nonlocal delivered
            if delivered:
                return await receive()
            delivered = True
            return {"type": "http.request", "body": bytes(body), "more_body": False}

        await self.app(scope, replay, send_headers)


@asynccontextmanager
async def lifespan(app):
    db.initialize()
    yield


def create_app():
    app = FastAPI(title="同桌 Deskmate", version=config.VERSION, lifespan=lifespan,
                  default_response_class=JSON, docs_url=None, redoc_url=None, openapi_url=None)
    app.state.login_limiter = auth.LoginLimiter()
    app.add_middleware(RequestLimits)

    @app.exception_handler(RequestValidationError)
    async def invalid(request: Request, exc: RequestValidationError):
        error = exc.errors()[0]
        field = ".".join(str(item) for item in error["loc"][1:])
        return JSON({"detail": f"字段 {field} 的值无效" if field else "请求数据格式无效"}, 422)

    @app.exception_handler(HTTPException)
    async def http_error(request: Request, exc: HTTPException):
        fallback = {400: "请求格式无效", 404: "接口不存在", 405: "请求方法不支持"}
        detail = exc.detail if isinstance(exc.detail, str) and not exc.detail.isascii() else (
            fallback.get(exc.status_code, "请求失败"))
        return JSON({"detail": detail}, exc.status_code, headers=exc.headers)

    @app.get("/healthz")
    def health(conn: auth.Conn):
        conn.execute("SELECT id FROM users LIMIT 1").fetchone()
        return {"ok": True, "service": "twinstudy", "version": config.VERSION, "db_ok": True}

    for router in (auth.router, couple.router, plans.router, focus.router, nudges.router):
        app.include_router(router)
    return app


app = create_app()
