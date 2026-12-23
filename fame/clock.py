"""Reloj del motor.

Todo el sistema pregunta la hora aquí. En desarrollo se puede ADELANTAR el reloj narrativo (para probar
"al día siguiente…"); en producción el desplazamiento se ignora. Nunca retrocede, de modo que el orden
temporal de los registros se conserva.
"""

from datetime import UTC, datetime, timedelta

_offset = timedelta(0)
OFFSET_KEY = "fame:clock_offset_s"


def real_now() -> datetime:
    return datetime.now(UTC)


def now() -> datetime:
    return datetime.now(UTC) + _offset


def set_offset(seconds: float) -> None:
    global _offset
    _offset = timedelta(seconds=max(0.0, seconds))


def offset_seconds() -> float:
    return _offset.total_seconds()


async def refresh(redis, enabled: bool) -> None:
    if not enabled:
        set_offset(0)
        return
    raw = await redis.get(OFFSET_KEY)
    set_offset(float(raw) if raw else 0.0)


async def advance(redis, seconds: float) -> float:
    if seconds < 0:
        raise ValueError("el reloj solo puede avanzar")
    total = float(await redis.incrbyfloat(OFFSET_KEY, seconds))
    set_offset(total)
    return total
