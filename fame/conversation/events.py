"""Eventos en tiempo real sobre Redis Streams: permiten reconectar y retomar desde el último ID.

Son una notificación, no la fuente de verdad: si Redis falla, el cliente recupera todo con GET /messages.
"""

import json
import logging
import uuid
from typing import Any

from redis.asyncio import Redis

from fame.config import get_settings

log = logging.getLogger("fame.events")
_redis: Redis | None = None
MAXLEN, TTL_S = 1000, 7 * 86400


def redis() -> Redis:
    global _redis
    if _redis is None:
        _redis = Redis.from_url(
            get_settings().redis_url, decode_responses=True, socket_timeout=35, socket_connect_timeout=3
        )  # socket_timeout > espera máxima del sondeo largo (25 s)
    return _redis


async def close() -> None:
    global _redis
    if _redis is not None:
        await _redis.aclose()
    _redis = None


def stream_key(conversation_id: uuid.UUID) -> str:
    return f"fame:conv:{conversation_id}:events"


async def publish(conversation_id: uuid.UUID, items: list[tuple[str, dict[str, Any]]]) -> None:
    """Llamar SIEMPRE después del commit."""
    if not items:
        return
    key = stream_key(conversation_id)
    try:
        async with redis().pipeline(transaction=False) as p:
            for kind, data in items:
                p.xadd(key, {"type": kind, "data": json.dumps(data, default=str, ensure_ascii=False)}, maxlen=MAXLEN)
            p.expire(key, TTL_S)
            await p.execute()
    except Exception as e:  # noqa: BLE001 — la entrega de eventos nunca tumba el flujo principal
        log.warning("evento no publicado: %s", type(e).__name__)


async def read(conversation_id: uuid.UUID, after: str, block_ms: int | None = None, count: int = 100):
    # `redis` usa un pool: cada lectura bloqueante ocupa una conexión solo mientras espera.
    res = await redis().xread({stream_key(conversation_id): after}, count=count, block=block_ms)
    if not res:
        return []
    return [{"id": i, "type": f["type"], "data": json.loads(f["data"])} for i, f in res[0][1]]


async def last_id(conversation_id: uuid.UUID) -> str:
    r = await redis().xrevrange(stream_key(conversation_id), count=1)
    return r[0][0] if r else "0-0"


async def drop(conversation_id: uuid.UUID) -> None:
    await redis().delete(stream_key(conversation_id))
