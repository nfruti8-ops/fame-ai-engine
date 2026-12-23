"""Cola persistente en PostgreSQL (FOR UPDATE SKIP LOCKED + arrendamiento)."""

import uuid
from datetime import datetime, timedelta
from typing import Any

from sqlalchemy import or_, select, text, update
from sqlalchemy.dialects.postgresql import insert
from sqlalchemy.ext.asyncio import AsyncSession

from fame import clock
from fame.config import get_settings
from fame.db.models import Job

TURN_KINDS = ("turn.read", "turn.generate")


async def enqueue(
    db: AsyncSession,
    kind: str,
    *,
    run_at: datetime,
    conversation_id: uuid.UUID | None = None,
    payload: dict[str, Any] | None = None,
    dedupe_key: str | None = None,
    priority: int = 5,
) -> uuid.UUID | None:
    """Devuelve None si ya existía un trabajo activo con la misma clave."""
    stmt = insert(Job).values(
        id=uuid.uuid4(),
        created_at=clock.now(),
        kind=kind,
        conversation_id=conversation_id,
        payload=payload or {},
        run_at=run_at,
        priority=priority,
        status="pending",
        attempts=0,
        dedupe_key=dedupe_key,
    )
    if dedupe_key:
        stmt = stmt.on_conflict_do_nothing(
            index_elements=["dedupe_key"],
            # Literal, no parámetros: con parámetros PostgreSQL no reconoce el índice parcial en planes genéricos.
            index_where=text("status in ('pending','running') and dedupe_key is not null"),
        )
    return await db.scalar(stmt.returning(Job.id))


async def cancel_turns(db: AsyncSession, conversation_id: uuid.UUID) -> None:
    await db.execute(
        update(Job)
        .where(Job.conversation_id == conversation_id, Job.kind.in_(TURN_KINDS), Job.status == "pending")
        .values(status="cancelled", finished_at=clock.now())
    )


async def claim(db: AsyncSession, limit: int, kinds: list[str] | None = None, *, oldest_first: bool = False) -> list[Job]:
    """Reclama trabajos vencidos, incluidos los de workers caídos (arrendamiento expirado)."""
    now = clock.real_now()
    q = (
        select(Job)
        .where(
            or_(
                (Job.status == "pending") & (Job.run_at <= clock.now()),
                (Job.status == "running") & (Job.lease_until < now),
            )
        )
        .order_by(*((Job.run_at,) if oldest_first else (Job.priority, Job.run_at)))
        .limit(limit)
        .with_for_update(skip_locked=True)
    )
    if kinds:
        q = q.where(Job.kind.in_(kinds))
    jobs = list(await db.scalars(q))
    for j in jobs:
        j.status = "running"
        j.attempts += 1
        j.lease_until = now + timedelta(seconds=get_settings().job_lease_s)
    return jobs


async def renew(db: AsyncSession, ids: list[uuid.UUID]) -> None:
    until = clock.real_now() + timedelta(seconds=get_settings().job_lease_s)
    await db.execute(update(Job).where(Job.id.in_(ids), Job.status == "running").values(lease_until=until))


async def finish(db: AsyncSession, job_id: uuid.UUID, status: str = "done", error: str | None = None) -> None:
    await db.execute(
        update(Job)
        .where(Job.id == job_id, Job.status == "running")
        .values(status=status, last_error=error, finished_at=clock.now(), lease_until=None)
    )


async def retry_later(db: AsyncSession, job: Job, error: str) -> bool:
    """Reintento con espera exponencial. False si se agotaron los intentos."""
    if job.attempts >= get_settings().job_max_attempts:
        await finish(db, job.id, "failed", error[:300])
        return False
    delay = min(60, 2**job.attempts)
    await db.execute(
        update(Job)
        .where(Job.id == job.id, Job.status == "running")
        .values(status="pending", run_at=clock.now() + timedelta(seconds=delay), last_error=error[:300], lease_until=None)
    )
    return True
