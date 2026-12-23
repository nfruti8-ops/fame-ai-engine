import asyncio

from alembic import context
from sqlalchemy.ext.asyncio import create_async_engine

from fame.config import get_settings
from fame.db.models import Base


def _run(connection):
    context.configure(connection=connection, target_metadata=Base.metadata, compare_type=True)
    with context.begin_transaction():
        context.run_migrations()


async def _main():
    eng = create_async_engine(get_settings().database_url)
    async with eng.connect() as conn:
        await conn.run_sync(_run)
        await conn.commit()
    await eng.dispose()


asyncio.run(_main())
