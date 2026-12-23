"""Carga o actualiza los personajes desde characters/*.yaml (idempotente)."""

import asyncio

from fame.config import get_settings
from fame.db.base import dispose, session
from fame.personality.profile import seed_characters


async def main() -> None:
    async with session() as db:
        changed = await seed_characters(db, get_settings().characters_dir)
    print("personajes actualizados:", ", ".join(changed) or "ninguno (sin cambios)")
    await dispose()


asyncio.run(main())
