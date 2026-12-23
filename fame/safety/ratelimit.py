import time

from fame.conversation.events import redis


async def hit(scope: str, ident: str, limit: int, window_s: int = 60) -> tuple[bool, int]:
    """Ventana fija en Redis. Devuelve (permitido, segundos para reintentar)."""
    now = int(time.time())
    key = f"fame:rl:{scope}:{ident}:{now // window_s}"
    async with redis().pipeline(transaction=True) as p:
        p.incr(key)
        p.expire(key, window_s + 1)
        n, _ = await p.execute()
    return n <= limit, window_s - now % window_s
