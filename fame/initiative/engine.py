"""Iniciativa: mensajes espontáneos con motivo, permiso y freno. Nunca insiste a quien no contesta."""

import logging
import uuid
from datetime import datetime, time, timedelta
from zoneinfo import ZoneInfo

from sqlalchemy import func, select, update
from sqlalchemy.dialects.postgresql import insert
from sqlalchemy.ext.asyncio import AsyncSession

from fame import clock
from fame.conversation import jobs
from fame.db.base import session
from fame.db.models import (
    Character,
    CharacterWorldEvent,
    Conversation,
    Job,
    MessageDeliveryJob,
    PendingInitiative,
    RelationshipState,
    User,
    UserPreference,
)
from fame.life import engine as life
from fame.personality.profile import load_profile
from fame.personality.settings import UserSettings, character_settings, effective, user_settings

log = logging.getLogger("fame.initiative")
MAX_UNANSWERED = 1
MIN_GAP = timedelta(hours=3)


def in_quiet_hours(local: datetime, start: str, end: str) -> bool:
    a, b, t = time.fromisoformat(start), time.fromisoformat(end), local.time()
    return (a <= t < b) if a <= b else (t >= a or t < b)


def decide(
    *,
    source: str,
    prefs: UserSettings,
    blocked: bool,
    local: datetime,
    sent_today: int,
    unanswered: int,
    availability: str,
    stage: str,
    last_activity: datetime | None,
    now: datetime,
) -> tuple[str, str]:
    """('send'|'wait'|'skip', motivo). Un recordatorio pedido por la persona ES su consentimiento para esa hora."""
    if blocked:
        return "skip", "personaje bloqueado"
    if source == "reminder":
        return "send", "recordatorio solicitado"
    if not prefs.initiative_enabled:
        return "skip", "sin consentimiento"
    if prefs.initiative_paused:
        return "wait", "en pausa"
    if stage == "strangers" and source != "memory":
        return "skip", "aún son desconocidos"
    if unanswered >= MAX_UNANSWERED:
        return "skip", "el último mensaje espontáneo sigue sin respuesta"
    if sent_today >= prefs.initiative_max_per_day:
        return "skip", "límite diario"
    if in_quiet_hours(local, prefs.quiet_hours.start, prefs.quiet_hours.end):
        return "wait", "horario silencioso"
    if availability != "available":
        return "wait", "el personaje no está disponible"
    if last_activity and now - last_activity < MIN_GAP and source != "memory":
        return "wait", "acaban de hablar"
    if last_activity and now - last_activity < timedelta(minutes=30):
        return "wait", "acaban de hablar"
    return "send", "ok"


async def _add(db: AsyncSession, conv: Conversation, **kw) -> None:
    await db.execute(
        insert(PendingInitiative)
        .values(
            id=uuid.uuid4(),
            created_at=clock.now(),
            user_id=conv.user_id,
            character_id=conv.character_id,
            conversation_id=conv.id,
            status="pending",
            **kw,
        )
        .on_conflict_do_nothing(index_elements=["conversation_id", "dedupe_key"])
    )


async def plan() -> None:
    """Propone iniciativas a partir de hechos simulados y de pausas naturales. Idempotente por `dedupe_key`."""
    now = clock.now()
    async with session() as db:
        rows = await db.execute(
            select(Conversation, Character)
            .join(Character, Character.id == Conversation.character_id)
            .join(UserPreference, UserPreference.user_id == Conversation.user_id)
            .where(
                UserPreference.data["initiative_enabled"].as_boolean().is_(True),
                Conversation.unanswered_initiatives < MAX_UNANSWERED,
                Conversation.last_user_message_at > now - timedelta(days=30),
            )
            .limit(500)
        )
        for conv, character in rows.all():
            profile = await load_profile(db, character.id)
            cfg = effective(profile, await character_settings(db, conv.user_id, character.id))
            await life.get_state(db, character, now)
            events = await db.scalars(
                select(CharacterWorldEvent).where(
                    CharacterWorldEvent.character_id == character.id,
                    CharacterWorldEvent.status == "done",
                    CharacterWorldEvent.shareable,
                    CharacterWorldEvent.ends_at > now - timedelta(hours=3),
                )
            )
            for ev in events:
                if life._rng(conv.id, ev.id).random() < cfg["initiative"]:
                    await _add(
                        db,
                        conv,
                        source="life_event",
                        dedupe_key=f"life:{ev.id}",
                        priority=5,
                        due_at=now,
                        expires_at=now + timedelta(hours=8),
                        world_event_id=ev.id,
                        brief=f"Te acaba de pasar esto y tienes ganas de contárselo: {ev.title} ({ev.outcome}). Cuéntalo a tu manera, en corto.",
                    )
            idle = now - max(filter(None, [conv.last_user_message_at, conv.last_character_message_at]))
            if timedelta(hours=40) < idle < timedelta(days=6) and life._rng(conv.id, now.date()).random() < cfg["initiative"] * 0.6:
                await _add(
                    db,
                    conv,
                    source="resume",
                    dedupe_key=f"resume:{conv.last_user_message_at:%Y%m%d%H%M}",
                    priority=8,
                    due_at=now,
                    expires_at=now + timedelta(hours=20),
                    brief="Hace días que no platican. Mándale algo ligero relacionado con lo que han hablado o con tu día. Sin reclamar la ausencia.",
                )


async def dispatch() -> int:
    now = clock.now()
    queued = 0
    async with session() as db:
        await db.execute(
            update(PendingInitiative)
            .where(PendingInitiative.status == "pending", PendingInitiative.expires_at < now)
            .values(status="expired", status_reason="caducó")
        )
        due = list(
            await db.scalars(
                select(PendingInitiative.id)
                .where(PendingInitiative.status == "pending", PendingInitiative.due_at <= now)
                .order_by(PendingInitiative.priority, PendingInitiative.due_at)
                .limit(100)
            )
        )
    for pid in due:
        async with session() as db:
            conv_id = await db.scalar(select(PendingInitiative.conversation_id).where(PendingInitiative.id == pid))
            conv = await db.get(Conversation, conv_id, with_for_update=True) if conv_id else None
            item = await db.get(PendingInitiative, pid, with_for_update=True)
            if conv is None or item is None or item.status != "pending":
                continue
            busy = await db.scalar(
                select(func.count())
                .select_from(Job)
                .where(Job.conversation_id == conv.id, Job.kind.in_(jobs.TURN_KINDS), Job.status.in_(["pending", "running"]))
            ) or await db.scalar(
                select(func.count())
                .select_from(MessageDeliveryJob)
                .where(MessageDeliveryJob.conversation_id == conv.id, MessageDeliveryJob.status.in_(["pending", "typing"]))
            )
            if busy:
                continue
            user = await db.get(User, conv.user_id)
            character = await db.get(Character, conv.character_id)
            assert user and character
            prefs = await user_settings(db, user.id)
            local = now.astimezone(ZoneInfo(user.timezone))
            midnight = local.replace(hour=0, minute=0, second=0, microsecond=0)
            sent_today = (
                await db.scalar(
                    select(func.count())
                    .select_from(PendingInitiative)
                    .where(
                        PendingInitiative.user_id == user.id,
                        PendingInitiative.source != "reminder",
                        PendingInitiative.status.in_(["sent", "queued"]),
                        func.coalesce(PendingInitiative.sent_at, now) >= midnight,
                    )
                )
                or 0
            )
            state = await life.get_state(db, character, now)
            stage = (
                await db.scalar(
                    select(RelationshipState.stage).where(RelationshipState.user_id == user.id, RelationshipState.character_id == character.id)
                )
                or "strangers"
            )
            last = max(filter(None, [conv.last_user_message_at, conv.last_character_message_at]), default=None)
            action, reason = decide(
                source=item.source,
                prefs=prefs,
                blocked=(await character_settings(db, user.id, character.id)).blocked,
                local=local,
                sent_today=sent_today,
                unanswered=conv.unanswered_initiatives,
                availability=state.availability,
                stage=stage,
                last_activity=last,
                now=now,
            )
            item.status_reason = reason
            if action == "skip":
                item.status = "skipped"
            elif action == "send":
                item.status = "queued"
                await jobs.enqueue(
                    db,
                    "turn.generate",
                    conversation_id=conv.id,
                    run_at=now,
                    priority=4,
                    payload={
                        "version": conv.turn_version,
                        "trigger": "initiative",
                        "initiative_id": str(item.id),
                        "note": f"Tú inicias la conversación, nadie te ha escrito ahora. {item.brief} Una o dos burbujas cortas.",
                    },
                    dedupe_key=f"initiative:{item.id}",
                )
                queued += 1
    return queued
