from contextlib import asynccontextmanager

from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse, RedirectResponse
from fastapi.staticfiles import StaticFiles
from starlette.types import ASGIApp, Message, Receive, Scope, Send

from fame import __version__, clock
from fame.api.routes import router, service_status
from fame.config import get_settings
from fame.conversation import events
from fame.db.base import dispose, session
from fame.inference.factory import get_provider

SECURITY_HEADERS = {
    "X-Content-Type-Options": "nosniff",
    "X-Frame-Options": "DENY",
    "Referrer-Policy": "no-referrer",
    "Content-Security-Policy": "default-src 'self'; img-src 'self' data:; connect-src 'self'; style-src 'self'; script-src 'self'; frame-ancestors 'none'; base-uri 'none'",
}


class BodyLimit:
    """Corta cuerpos grandes aunque mientan en Content-Length o usen chunked."""

    def __init__(self, app: ASGIApp, max_bytes: int):
        self.app, self.max = app, max_bytes

    async def __call__(self, scope: Scope, receive: Receive, send: Send) -> None:
        if scope["type"] != "http":
            return await self.app(scope, receive, send)
        declared = dict(scope["headers"]).get(b"content-length", b"0")
        if not declared.isdigit() or int(declared) > self.max:
            return await JSONResponse({"detail": "Cuerpo demasiado grande"}, 413)(scope, receive, send)
        seen, chunks, more = 0, [], True
        while more:
            m = await receive()
            if m["type"] != "http.request":
                return None
            seen += len(m.get("body", b""))
            if seen > self.max:
                return await JSONResponse({"detail": "Cuerpo demasiado grande"}, 413)(scope, receive, send)
            chunks.append(m.get("body", b""))
            more = m.get("more_body", False)
        sent = False

        async def replay() -> Message:
            nonlocal sent
            if not sent:
                sent = True
                return {"type": "http.request", "body": b"".join(chunks), "more_body": False}
            return await receive()

        await self.app(scope, replay, send)


@asynccontextmanager
async def lifespan(app: FastAPI):
    yield
    await get_provider().aclose()
    await events.close()
    await dispose()


def create_app() -> FastAPI:
    s = get_settings()
    app = FastAPI(
        title="FAME AI ENGINE",
        version=__version__,
        lifespan=lifespan,
        description="API privada del motor conversacional. Los personajes son inteligencia artificial.",
        docs_url="/docs" if s.dev_tools else None,
        redoc_url=None,
        openapi_url="/openapi.json" if s.dev_tools else None,
    )
    app.add_middleware(BodyLimit, max_bytes=s.max_body_bytes)

    @app.middleware("http")
    async def common(request: Request, call_next):
        if s.dev_tools and request.url.path.startswith("/v1"):
            try:
                await clock.refresh(events.redis(), True)
            except Exception:  # noqa: BLE001 — sin Redis se conserva el último desplazamiento conocido
                pass
        resp = await call_next(request)
        for k, v in SECURITY_HEADERS.items():
            if k == "Content-Security-Policy" and request.url.path == "/docs":
                continue
            resp.headers[k] = v
        if request.url.path.startswith("/v1"):
            resp.headers["Cache-Control"] = "no-store"
        return resp

    @app.get("/health/live", tags=["salud"])
    async def live():
        return {"status": "ok", "version": __version__}

    @app.get("/health/ready", tags=["salud"])
    async def ready():
        try:
            async with session() as db:
                st = await service_status(db)
        except Exception:  # noqa: BLE001
            st = {"postgres": {"ok": False}}
        ok = all(st.get(k, {}).get("ok") for k in ("postgres", "redis", "worker", "model"))
        return JSONResponse({"status": "ready" if ok else "degraded", "services": {k: bool(v.get("ok")) for k, v in st.items()}}, 200 if ok else 503)

    app.include_router(router)
    if s.studio_enabled and s.dev_tools and s.studio_dir.is_dir():
        app.mount("/studio", StaticFiles(directory=s.studio_dir, html=True), name="studio")

        @app.get("/", include_in_schema=False)
        async def root():
            return RedirectResponse("/studio/")

    return app


app = create_app()
