"""Entorno de pruebas: Postgres y Redis REALES; el modelo se sustituye por un guion determinista.

El sustituto existe solo aquí, en tests/. Las pruebas con el modelo real están en evaluations/ y scripts/.
"""

import asyncio
import json
import os
import uuid

os.environ.update(
    FAME_ENV="test",
    FAME_DATABASE_URL=os.environ.get("FAME_TEST_DATABASE_URL", "postgresql+asyncpg://fame:fame_dev_only@127.0.0.1:5432/fame_test"),
    FAME_REDIS_URL=os.environ.get("FAME_TEST_REDIS_URL", "redis://127.0.0.1:6379/1"),
    FAME_DEFAULT_PACE="instant",
    FAME_EXCHANGE_SECRET="secreto-de-prueba-con-mas-de-32-caracteres",
    FAME_RATE_MESSAGES_PER_MIN="1000", FAME_RATE_REQUESTS_PER_MIN="100000", FAME_RATE_AUTH_PER_MIN="100000",
    FAME_WORKER_POLL_MS="15",
)

import httpx
import pytest
from sqlalchemy import text

from fame import clock
from fame.api.app import app
from fame.config import get_settings
from fame.conversation import events
from fame.db.base import dispose, session
from fame.inference.base import LLMError, LLMResult
from fame.inference.factory import set_provider
from fame.personality.profile import character_uuid, seed_characters
from fame.worker import Worker


class ScriptedLLM:
    """Responde según lo que reciba. Guarda los prompts para poder inspeccionarlos."""

    name = "scripted-test-double"

    def __init__(self):
        self.reset()

    def reset(self):
        self.prompts, self.plans, self.memories = [], [], []
        self.delay, self.fail_next, self.active, self.max_active, self.cancelled = 0.0, 0, 0, 0, 0
        self.default_tone, self.counter = "friendly", 0

    async def generate(self, r):
        self.active += 1
        self.max_active = max(self.max_active, self.active)
        try:
            kind = "memory" if '"memories"' in r.messages[0]["content"] else "summary" if "Resume esta" in r.messages[0]["content"] else "chat"
            if kind == "chat":
                self.prompts.append(r.messages)
                await asyncio.sleep(self.delay)
                if self.fail_next:
                    self.fail_next -= 1
                    raise LLMError("fallo inducido")
            self.counter += 1
            out = {"memory": lambda: json.dumps({"memories": self.memories}), "summary": lambda: "Platicaron de su día.", "chat": self._chat}[kind]()
        except asyncio.CancelledError:
            self.cancelled += 1
            raise
        finally:
            self.active -= 1
        return LLMResult(text=out, model="scripted", ttft_ms=1, total_ms=2, queue_ms=0, prompt_tokens=10, completion_tokens=5)

    def _chat(self):
        p = self.plans.pop(0) if self.plans else [f"respuesta distinta {self.counter}"]
        if isinstance(p, str):
            return p
        if isinstance(p, list):
            p = {"messages": p}
        return json.dumps({"user_tone": self.default_tone, "style": "casual", "should_continue": False, **p})

    async def health(self):
        return {"ok": True, "models": ["scripted"]}

    async def aclose(self): ...


@pytest.fixture(scope="session")
async def _db():
    get_settings.cache_clear()
    from alembic import command
    from alembic.config import Config

    await asyncio.to_thread(command.upgrade, Config("alembic.ini"), "head")
    async with session() as db:
        await db.execute(text("truncate users, characters, jobs, model_versions, audit_events cascade"))
        await seed_characters(db, get_settings().characters_dir)
    await events.redis().flushdb()
    yield
    await events.close()
    await dispose()


@pytest.fixture
async def llm(_db):
    m = ScriptedLLM()
    set_provider(m)
    yield m
    set_provider(None)


@pytest.fixture
async def clean_jobs(llm):
    """Sin trabajos sobrantes de otras pruebas ni reloj adelantado."""
    clock.set_offset(0)
    await events.redis().delete(clock.OFFSET_KEY)
    async with session() as db:
        await db.execute(text("delete from jobs"))
        await db.execute(text("update character_world_events set status='planned'"))
        await db.execute(text("update characters set last_simulated_at=null"))


@pytest.fixture
async def worker(clean_jobs):
    w = Worker()
    t = asyncio.create_task(w.run())
    yield w
    w.stopping.set()
    await asyncio.wait_for(t, 20)
    clock.set_offset(0)
    await events.redis().delete(clock.OFFSET_KEY)


class Client:
    def __init__(self, http, user_id):
        self.http, self.user_id = http, user_id

    async def chat(self, slug="mia") -> str:
        r = await self.http.post("/v1/conversations", json={"character_id": str(character_uuid(slug))})
        assert r.status_code == 200, r.text
        return r.json()["id"]

    async def say(self, cid, text, cmid=None):
        return await self.http.post(f"/v1/conversations/{cid}/messages", json={"text": text, "client_message_id": cmid or uuid.uuid4().hex})

    async def messages(self, cid):
        return (await self.http.get(f"/v1/conversations/{cid}/messages", params={"limit": 100})).json()["items"]

    async def wait_reply(self, cid, n=1, timeout=8.0):
        """Espera a que haya n burbujas del personaje y la conversación quede en reposo."""
        end = asyncio.get_running_loop().time() + timeout
        while True:
            got = [m for m in await self.messages(cid) if m["role"] == "character"]
            if len(got) >= n:
                return got
            assert asyncio.get_running_loop().time() < end, f"sin respuesta: {got}"
            await asyncio.sleep(0.03)

    async def talk(self, cid, text):
        before = len([m for m in await self.messages(cid) if m["role"] == "character"])
        assert (await self.say(cid, text)).status_code == 202
        return (await self.wait_reply(cid, before + 1))[before:]


@pytest.fixture
async def make_client(llm):
    opened = []

    async def make(age="unknown", name=None, **settings):
        h = httpx.AsyncClient(transport=httpx.ASGITransport(app=app), base_url="http://t")
        opened.append(h)
        r = await h.post("/v1/auth/dev-session", json={"username": name or f"u{uuid.uuid4().hex[:12]}", "age_status": age})
        assert r.status_code == 200, r.text
        h.headers["Authorization"] = f"Bearer {r.json()['token']}"
        if settings:
            assert (await h.patch("/v1/settings", json={"user": settings})).status_code == 200
        return Client(h, r.json()["user_id"])

    yield make
    for h in opened:
        await h.aclose()


async def eventually(check, timeout=6.0):
    end = asyncio.get_running_loop().time() + timeout
    while True:
        v = await check()
        if v:
            return v
        assert asyncio.get_running_loop().time() < end, "la condición no se cumplió a tiempo"
        await asyncio.sleep(0.05)
