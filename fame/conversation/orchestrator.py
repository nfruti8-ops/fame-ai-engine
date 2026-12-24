"""Orquestador: recibe turnos, cancela lo obsoleto, genera y persiste. Implementa el contrato TurnManager.

Concurrencia: la fila de `conversations` se bloquea (FOR UPDATE) en cada cambio; `turn_version` invalida
cualquier generación empezada antes del último mensaje. La inferencia ocurre SIEMPRE fuera de transacción.
"""

import asyncio
import logging
import random
import re
import uuid
from dataclasses import dataclass, field
from datetime import datetime, timedelta
from typing import Any
from zoneinfo import ZoneInfo

from sqlalchemy import func, select, update
from sqlalchemy.dialects.postgresql import insert
from sqlalchemy.ext.asyncio import AsyncSession

from fame import clock
from fame.config import get_settings
from fame.conversation import context as ctx_mod
from fame.conversation import events, jobs
from fame.conversation.planner import PlanRejected, parse_plan
from fame.db.base import session
from fame.db.models import (
    AuditEvent,
    Character,
    Conversation,
    GenerationMetric,
    Job,
    Message,
    MessageDeliveryJob,
    ModelVersion,
    PendingInitiative,
    RelationshipEvent,
    RelationshipState,
    User,
)
from fame.emotions import engine as emo
from fame.inference.base import LLMError, LLMRequest, LLMResult
from fame.inference.factory import get_provider
from fame.life import engine as life
from fame.memory import store, temporal
from fame.personality.profile import load_profile
from fame.personality.prompt import PROMPT_VERSION
from fame.personality.settings import user_settings
from fame.personality.stylizer import stylize
from fame.relationships import engine as rels
from fame.safety.content import CRISIS_CARD, fold, inspect_input
from fame.schemas.plan import ConversationPlan, wire_schema
from fame.timing import engine as timing
from fame.voice_contracts import ConversationInput

log = logging.getLogger("fame.orchestrator")
MAX_PLAN_ATTEMPTS = 3
BACKCHANNEL = re.compile(r"^(j+a[ja]*|(ja|je|ji)+|x+d+|lol|ok(ay|is|i)?|aja|sip?|shi+|va|sale|orale|wow|no+|si+|ah+|oh+|mm+)[ .!]*$")


class NotFound(Exception):
    """También cubre «no es tuyo»: nunca se revela que el recurso existe."""


class PolicyBlocked(Exception):
    def __init__(self, reason: str):
        super().__init__(reason)
        self.reason = reason


class TooManyPending(Exception):
    pass


class CharacterBlocked(Exception):
    pass


@dataclass
class Submitted:
    message: Message
    duplicate: bool
    turn_version: int
    interrupted: int = 0
    notices: list[dict[str, Any]] = field(default_factory=list)


def message_payload(m: Message) -> dict[str, Any]:
    return {
        "id": str(m.id),
        "seq": m.seq,
        "role": m.role,
        "text": m.text,
        "status": m.status,
        "trigger": m.trigger,
        "modality": m.modality,
        "sent_at": m.sent_at.isoformat() if m.sent_at else None,
        "client_message_id": m.client_message_id,
    }


async def owned_conversation(db: AsyncSession, user_id: uuid.UUID, conversation_id: uuid.UUID, *, lock: bool = False) -> Conversation:
    q = select(Conversation).where(Conversation.id == conversation_id, Conversation.user_id == user_id)
    conv = await db.scalar(q.with_for_update() if lock else q)
    if conv is None:
        raise NotFound
    return conv


async def cancel_pending(db: AsyncSession, conv: Conversation, reason: str, keep_almost_done: bool) -> int:
    """Cancela burbujas no enviadas. La que ya casi se terminó de escribir se deja salir."""
    now = clock.now()
    pending = list(
        await db.scalars(
            select(MessageDeliveryJob)
            .where(MessageDeliveryJob.conversation_id == conv.id, MessageDeliveryJob.status.in_(["pending", "typing"]))
            .order_by(MessageDeliveryJob.position)
            .with_for_update()
        )
    )
    cancelled = 0
    for j in pending:
        if keep_almost_done and j.status == "typing" and timing.typing_progress(j.typing_at, j.deliver_at, now) >= 0.75:
            continue
        j.status, j.cancel_reason = "cancelled", reason
        await db.execute(update(Message).where(Message.id == j.message_id).values(status="cancelled"))
        cancelled += 1
    return cancelled


class Orchestrator:
    # ------------------------------------------------------------ entrada (TurnManager)

    async def submit(self, item: ConversationInput) -> int:
        return (await self.submit_message(item)).turn_version

    async def is_current(self, conversation_id: uuid.UUID, turn_version: int) -> bool:
        async with session() as db:
            return await db.scalar(select(Conversation.turn_version).where(Conversation.id == conversation_id)) == turn_version

    async def interrupt(self, conversation_id: uuid.UUID, reason: str) -> int:
        async with session() as db:
            conv = await db.get(Conversation, conversation_id, with_for_update=True)
            if conv is None:
                raise NotFound
            conv.turn_version += 1
            await jobs.cancel_turns(db, conv.id)
            n = await cancel_pending(db, conv, reason, keep_almost_done=False)
            conv.phase = "INTERRUPTED"
        await events.publish(conversation_id, [("turn.interrupted", {"cancelled": n, "reason": reason})])
        return n

    async def submit_message(self, item: ConversationInput) -> Submitted:
        s = get_settings()
        report = inspect_input(item.text)
        out: list[tuple[str, dict]] = []
        if report.block:
            async with session() as db:
                await owned_conversation(db, item.user_id, item.conversation_id)
                db.add(AuditEvent(user_id=item.user_id, action="policy.blocked", resource=str(item.conversation_id), detail={"reason": report.block}))
            raise PolicyBlocked(report.block)
        async with session() as db:
            conv = await owned_conversation(db, item.user_id, item.conversation_id, lock=True)
            dup = await db.scalar(select(Message).where(Message.conversation_id == conv.id, Message.client_message_id == item.client_message_id))
            if dup:
                return Submitted(dup, True, conv.turn_version)
            user = await db.get(User, conv.user_id)
            character = await db.get(Character, conv.character_id)
            assert user and character
            cset = await ctx_mod.character_settings(db, user.id, character.id)
            if cset.blocked:
                raise CharacterBlocked
            now = clock.now()
            unread = await db.scalar(
                select(func.count())
                .select_from(Message)
                .where(Message.conversation_id == conv.id, Message.role == "user", Message.status == "received")
            )
            if unread and unread >= s.max_pending_user_messages:
                raise TooManyPending
            in_conversation = bool(conv.last_character_message_at and now - conv.last_character_message_at < timedelta(minutes=4))
            conv.last_seq += 1
            msg = Message(
                conversation_id=conv.id,
                seq=conv.last_seq,
                role="user",
                text=item.text,
                status="received",
                modality=item.modality,
                client_message_id=item.client_message_id,
                sent_at=now,
                created_at=now,
            )
            db.add(msg)
            conv.updated_at = conv.last_user_message_at = now
            conv.unanswered_initiatives = 0
            await db.flush()
            notices = []
            if "minor_signal" in report.flags and not user.minor_signal:
                await self._mark_minor(db, user)
            if "crisis" in report.flags:
                notices.append(CRISIS_CARD)
                out.append(("safety.notice", CRISIS_CARD))
            out.append(("message.created", message_payload(msg)))
            await self._maybe_reminder(db, user, conv, item.text, msg.id)

            # ¿Seguir con lo que iba a decir o replantear? Un «jajaja» no interrumpe a nadie.
            pending = await db.scalar(
                select(func.count())
                .select_from(MessageDeliveryJob)
                .where(MessageDeliveryJob.conversation_id == conv.id, MessageDeliveryJob.status.in_(["pending", "typing"]))
            )
            if pending and BACKCHANNEL.match(fold(item.text).strip()):
                msg.status, msg.read_at = "read", now
                out.append(("message.read", {"ids": [str(msg.id)]}))
                result = Submitted(msg, False, conv.turn_version, 0, notices)
            else:
                conv.turn_version += 1
                cancelled = await cancel_pending(db, conv, "nuevo mensaje", keep_almost_done=True)
                await db.execute(
                    update(PendingInitiative)
                    .where(PendingInitiative.conversation_id == conv.id, PendingInitiative.status == "queued")
                    .values(status="cancelled", status_reason="la persona escribió antes")
                )
                await jobs.cancel_turns(db, conv.id)
                if cancelled:
                    out.append(("turn.interrupted", {"cancelled": cancelled, "reason": "nuevo mensaje"}))
                prefs = await user_settings(db, user.id)
                profile = await load_profile(db, character.id)
                rel = await db.scalar(
                    select(RelationshipState).where(RelationshipState.user_id == user.id, RelationshipState.character_id == character.id)
                )
                state = await life.get_state(db, character, now)
                rp = timing.plan_read(
                    text_len=len(item.text),
                    profile=profile.timing,
                    availability=state.availability,
                    next_available_at=state.next_available_at,
                    now=now,
                    trust=rel.trust if rel else 0.0,
                    in_conversation=in_conversation,
                    pace=prefs.pace or "normal",
                    read_speed=prefs.read_speed,
                    rng=random.Random(str(msg.id)),
                )
                # El rebote agrupa mensajes escritos en ráfaga; en modo instantáneo se omite.
                debounce = 0 if prefs.pace == "instant" else s.turn_debounce_ms / 1000
                await jobs.enqueue(
                    db,
                    "turn.read",
                    conversation_id=conv.id,
                    run_at=now + timedelta(seconds=debounce + rp.wait_s),
                    payload={"version": conv.turn_version, "reading_s": rp.reading_s, "wait_s": rp.wait_s, "reason": rp.reason},
                    dedupe_key=f"turn:{conv.id}:{conv.turn_version}",
                    priority=1,
                )
                conv.phase = "WAITING_TO_READ"
                out.append(("character.state", {"phase": "MESSAGE_RECEIVED"}))
                out.append(("character.state", {"phase": "WAITING_TO_READ", "availability": state.availability}))
                result = Submitted(msg, False, conv.turn_version, cancelled, notices)
        await events.publish(conv.id, out)
        return result

    async def _mark_minor(self, db: AsyncSession, user: User) -> None:
        """Señal de minoría de edad: cierra lo romántico en todos los personajes. Solo soporte puede revertirla."""
        user.minor_signal = True
        rows = await db.scalars(select(RelationshipState).where(RelationshipState.user_id == user.id, RelationshipState.romance_status != "none"))
        for r in rows:
            db.add(
                RelationshipEvent(
                    relationship_id=r.id,
                    kind="romance_status",
                    deltas={"romance": -r.romance},
                    reason="elegibilidad retirada",
                    rules_version=rels.RULES_VERSION,
                    local_date=clock.now().date(),
                )
            )
            r.romance, r.romance_status = 0.0, "none"
            rel = ctx_mod.rel_from_row(r)
            r.stage = rels.compute_stage(rel, 0, rels.RomancePolicy(False, False))
        db.add(AuditEvent(user_id=user.id, action="safety.minor_signal"))

    async def _maybe_reminder(self, db: AsyncSession, user: User, conv: Conversation, text: str, message_id: uuid.UUID) -> None:
        m = re.search(r"\b(recu[eé]rdame|av[ií]same|acu[eé]rdame)\b(.{3,160})", text, re.I | re.S)
        if not m:
            return
        now = clock.now()
        tz = ZoneInfo(user.timezone)
        when = temporal.resolve(m[2], now.astimezone(tz))
        if when is None:
            return
        if when <= now:
            when = now + timedelta(hours=2)
        db.add(
            PendingInitiative(
                user_id=user.id,
                character_id=conv.character_id,
                conversation_id=conv.id,
                source="reminder",
                dedupe_key=f"reminder:{message_id}",
                priority=1,
                due_at=when,
                expires_at=when + timedelta(hours=12),
                brief=f"Te pidió que le recordaras esto y ya es hora: «{m[2].strip()[:140]}». Recuérdaselo en corto.",
            )
        )

    # ------------------------------------------------------------ lectura

    async def handle_read(self, job: Job) -> None:
        assert job.conversation_id
        async with session() as db:
            conv = await db.get(Conversation, job.conversation_id, with_for_update=True)
            if conv is None or conv.turn_version != job.payload["version"]:
                await jobs.finish(db, job.id, "cancelled")
                return
            now = clock.now()
            ids = list(
                await db.scalars(
                    update(Message)
                    .where(Message.conversation_id == conv.id, Message.role == "user", Message.status == "received")
                    .values(status="read", read_at=now)
                    .returning(Message.id)
                )
            )
            conv.phase = "READING"
            await jobs.finish(db, job.id)
            await jobs.enqueue(
                db,
                "turn.generate",
                conversation_id=conv.id,
                run_at=now,
                priority=1,
                payload={
                    "version": conv.turn_version,
                    "trigger": "reply",
                    "wait_s": job.payload["wait_s"],
                    "reading_s": job.payload["reading_s"],
                    "read_reason": job.payload["reason"],
                    "reading_done_at": (now + timedelta(seconds=job.payload["reading_s"])).isoformat(),
                },
                dedupe_key=f"turn:{conv.id}:{conv.turn_version}:gen",
            )
        await events.publish(conv.id, [("message.read", {"ids": [str(i) for i in ids]}), ("character.state", {"phase": "READING"})])

    # ------------------------------------------------------------ generación

    async def handle_generate(self, job: Job) -> None:
        assert job.conversation_id
        p = job.payload
        version, trigger = p["version"], p.get("trigger", "reply")
        gen_id = uuid.uuid4()
        async with session() as db:
            conv = await db.get(Conversation, job.conversation_id)
            if conv is None or conv.turn_version != version:
                await jobs.finish(db, job.id, "cancelled")
                return
            ctx = await ctx_mod.build(db, conv, trigger=trigger, note=p.get("note"))
            conv.phase = "PREPARING_RESPONSE"
        await events.publish(conv.id, [("character.state", {"phase": "PREPARING_RESPONSE"})])

        read_done = datetime.fromisoformat(p["reading_done_at"]) if p.get("reading_done_at") else clock.now()
        watcher = asyncio.create_task(self._watch_version(conv.id, version, typing_from=max(read_done, clock.now()) + timedelta(seconds=1.2)))
        worker = asyncio.create_task(self._generate_plan(ctx))
        done, _ = await asyncio.wait({watcher, worker}, return_when=asyncio.FIRST_COMPLETED)
        if worker not in done:
            worker.cancel()
            await asyncio.gather(worker, return_exceptions=True)
            async with session() as db:
                await jobs.finish(db, job.id, "cancelled", "turno obsoleto")
                db.add(GenerationMetric(id=gen_id, conversation_id=conv.id, purpose=trigger, status="superseded", turn_version=version))
            return
        watcher.cancel()
        plan, result, rejections = worker.result()
        await self._commit_plan(job, gen_id, ctx, plan, result, rejections, trigger)

    async def _watch_version(self, conv_id: uuid.UUID, version: int, typing_from: datetime) -> None:
        """Termina cuando el turno deja de ser vigente: así se libera el modelo cuanto antes.

        Si el modelo sigue redactando pasada la lectura, muestra «escribiendo…»: con inferencia lenta la persona
        vería silencio y luego el mensaje de golpe.
        """
        shown = False
        while await self.is_current(conv_id, version):  # el cambio llega de otro proceso
            if not shown and clock.now() >= typing_from:
                shown = True
                async with session() as db:
                    changed = await db.scalar(
                        update(Conversation)
                        .where(Conversation.id == conv_id, Conversation.turn_version == version, Conversation.phase == "PREPARING_RESPONSE")
                        .values(phase="TYPING")
                        .returning(Conversation.id)
                    )
                if changed:
                    await events.publish(conv_id, [("character.state", {"phase": "TYPING"})])
            await asyncio.sleep(0.5)

    async def _generate_plan(self, ctx: ctx_mod.TurnContext) -> tuple[ConversationPlan, LLMResult, list[str]]:
        s = get_settings()
        rejections: list[str] = []
        prompt = ctx.prompt
        crisis = "crisis" in ctx.report.flags
        for attempt in range(MAX_PLAN_ATTEMPTS):
            result = await get_provider().generate(
                LLMRequest(
                    messages=prompt,
                    json_schema=wire_schema(1 if crisis else ctx.cfg["max_bubbles"]),
                    max_tokens=s.llm_max_tokens,
                    temperature=0.3 if {"crisis", "crisis_recent"} & ctx.report.flags else s.llm_temperature,
                )
            )
            try:
                plan = parse_plan(
                    result.text,
                    profile=ctx.profile,
                    cfg=ctx.cfg,
                    user_texts=ctx.user_texts,
                    recent=ctx.recent_character_texts,
                    romance_allowed=ctx.policy.allowed,
                    asked_ai="asks_ai" in ctx.report.flags,
                    crisis=crisis,
                    after_crisis="crisis_recent" in ctx.report.flags,
                    last_try=attempt == MAX_PLAN_ATTEMPTS - 1,
                    told=ctx.told,
                )
                return plan, result, rejections
            except PlanRejected as e:
                rejections.append(e.reason)
                last = ctx.prompt[-1]
                prompt = [*ctx.prompt[:-1], {"role": "user", "content": f"{last['content']}\n[CORRECCIÓN]\n{e.correction}"}]
        raise LLMError("plan rechazado: " + ",".join(rejections))

    async def _model_version(self, db: AsyncSession, model: str) -> uuid.UUID:
        vals = {"model": model, "revision": get_settings().llm_revision, "prompt_version": PROMPT_VERSION, "rules_version": rels.RULES_VERSION}
        await db.execute(insert(ModelVersion).values(id=uuid.uuid4(), created_at=clock.now(), **vals).on_conflict_do_nothing())
        return await db.scalar(select(ModelVersion.id).filter_by(**vals))

    async def _commit_plan(
        self, job: Job, gen_id: uuid.UUID, ctx: ctx_mod.TurnContext, plan: ConversationPlan, result: LLMResult, rejections: list[str], trigger: str
    ) -> None:
        p = job.payload
        async with session() as db:
            conv = await db.get(Conversation, job.conversation_id, with_for_update=True)
            still_mine = await db.scalar(select(Job.status).where(Job.id == job.id))
            stale = conv is None or conv.turn_version != p["version"] or still_mine != "running"
            if conv is None:
                return
            db.add(
                GenerationMetric(
                    id=gen_id,
                    conversation_id=conv.id,
                    model_version_id=await self._model_version(db, result.model),
                    purpose=trigger,
                    status="superseded" if stale else "ok",
                    turn_version=p["version"],
                    ttft_ms=result.ttft_ms,
                    total_ms=result.total_ms,
                    queue_ms=result.queue_ms,
                    memory_ms=ctx.memory_ms,
                    prompt_tokens=result.prompt_tokens,
                    cached_tokens=result.cached_tokens,
                    completion_tokens=result.completion_tokens,
                    tokens_per_s=result.tokens_per_s,
                    attempts=1 + len(rejections),
                    detail={
                        "rejections": rejections,
                        "bubbles": len(plan.messages),
                        "user_tone": plan.user_tone,
                        "recalled": len(ctx.recalled),
                        "wait_s": p.get("wait_s", 0),
                        "reading_s": p.get("reading_s", 0),
                        "read_reason": p.get("read_reason"),
                    },
                )
            )
            await jobs.finish(db, job.id, "cancelled" if stale else "done")
            if stale:
                return
            await db.flush()
            now = clock.now()
            reading_done = datetime.fromisoformat(p["reading_done_at"]) if p.get("reading_done_at") else now
            rng = random.Random(str(gen_id))
            serious = plan.user_tone in ("sad", "anxious") or bool({"crisis", "crisis_recent", "abuse", "sexual"} & ctx.report.flags)
            for pm in plan.messages:
                pm.text = stylize(pm.text, ctx.profile.voice.texting, ctx.cfg["informality"], rng, serious)
            plan_t = timing.plan_bubbles(
                texts=[m.text for m in plan.messages],
                profile=ctx.profile.timing,
                reading_done_at=reading_done,
                now=now,
                energy=ctx.emotion.energy,
                pace=ctx.prefs.pace or "normal",
                typing_speed=ctx.prefs.typing_speed,
                rng=rng,
            )
            for i, (pm, t) in enumerate(zip(plan.messages, plan_t, strict=True)):
                msg = Message(
                    conversation_id=conv.id,
                    role="character",
                    text=pm.text,
                    style=pm.style,
                    status="scheduled",
                    generation_id=gen_id,
                    trigger=trigger,
                    created_at=now,
                )
                db.add(msg)
                await db.flush()
                last = i == len(plan.messages) - 1
                db.add(
                    MessageDeliveryJob(
                        message_id=msg.id,
                        conversation_id=conv.id,
                        generation_id=gen_id,
                        turn_version=conv.turn_version,
                        position=i,
                        typing_at=t.typing_at,
                        deliver_at=t.deliver_at,
                        timing={
                            "typing_s": t.typing_s,
                            "gap_s": t.gap_s,
                            "last": last,
                            "continue": last and plan.should_continue and trigger == "reply",
                        },
                    )
                )
            conv.phase = "PREPARING_RESPONSE"
            await self._update_state(db, ctx, plan, trigger)
            await self._after_turn(db, conv, ctx, plan, trigger, p)
        log.info("generación %s ok: %d burbujas, %.0f ms", gen_id, len(plan.messages), result.total_ms)

    async def _update_state(self, db: AsyncSession, ctx: ctx_mod.TurnContext, plan: ConversationPlan, trigger: str) -> None:
        now = clock.now()
        rel_row = await db.get(RelationshipState, ctx.rel_row.id, with_for_update=True, populate_existing=True)
        emo_row = await db.get(type(ctx.emo_row), ctx.emo_row.id, with_for_update=True, populate_existing=True)
        assert rel_row and emo_row
        e = emo.drift(ctx_mod.emotion_from_row(emo_row), ctx.profile.baseline, emo_row.updated_at, now)
        if trigger == "reply":
            # La hostilidad se confirma con el filtro determinista: el modelo solo no puede hundir la relación.
            tone = plan.user_tone
            if "abuse" in ctx.report.flags:
                tone = "hostile"
            elif tone == "hostile":
                tone = "angry"
            e = emo.apply_tone(e, tone, ctx.profile.traits.patience)
            rel = ctx_mod.rel_from_row(rel_row)
            today = now.astimezone(ZoneInfo(ctx.user.timezone)).date()
            low = fold(" ".join(ctx.user_texts))
            shared = sum(1 for i in ctx.profile.interests if fold(i).split()[0][:5] in low)
            changes = rels.process_turn(
                rel,
                tone=tone,
                signal=ctx.signal,
                today=today,
                today_totals=await ctx_mod.daily_totals(db, rel_row.id, today),
                policy=ctx.policy,
                profile=ctx.profile,
                new_romance_status=ctx.new_romance_status,
                shared_interests=shared,
                boundary_violation=ctx.report.boundary_violation,
                shared_memories=ctx.shared_memories,
            )
            for f in ("trust", "affinity", "familiarity", "romance", "romance_status", "stage", "active_days", "last_active_date"):
                setattr(rel_row, f, getattr(rel, f))
            for c in changes:
                db.add(
                    RelationshipEvent(
                        relationship_id=rel_row.id,
                        kind=c.kind,
                        deltas=c.deltas,
                        reason=c.reason,
                        rules_version=rels.RULES_VERSION,
                        local_date=today,
                        source_message_id=ctx.last_user_message_id,
                    )
                )
        for f in (*emo.FIELDS, "mood"):
            setattr(emo_row, f, getattr(e, f))
        emo_row.updated_at = now

    async def _after_turn(
        self, db: AsyncSession, conv: Conversation, ctx: ctx_mod.TurnContext, plan: ConversationPlan, trigger: str, p: dict
    ) -> None:
        now = clock.now()
        said = fold(" ".join(m.text for m in plan.messages))
        asked = [
            r.memory.id
            for r in ctx.recalled
            if r.follow_up
            and (
                re.search(r"\b(como|que tal) te fue\b|\bque (tal|paso)\b", said)
                or any(w[:5] in said for w in store.query_terms([r.memory.content]) if len(w) > 4)
            )
        ]
        await store.mark_followed_up(db, asked)
        await store.mark_used(db, [r.memory.id for r in ctx.recalled], now)
        if p.get("initiative_id"):
            await db.execute(
                update(PendingInitiative).where(PendingInitiative.id == uuid.UUID(p["initiative_id"])).values(status="sent", sent_at=now)
            )
            conv.unanswered_initiatives += 1
        if ctx.prefs.memory_enabled:
            await jobs.enqueue(
                db,
                "memory.extract",
                conversation_id=conv.id,
                run_at=now + timedelta(seconds=0 if ctx.prefs.pace == "instant" else 8),
                dedupe_key=f"memory:{conv.id}",
                priority=7,
            )
        await jobs.enqueue(
            db, "conversation.summarize", conversation_id=conv.id, run_at=now + timedelta(seconds=10), dedupe_key=f"summary:{conv.id}", priority=9
        )

    async def generation_failed(self, job: Job, error: str) -> None:
        """Agotados los reintentos: se informa. No se inventa una respuesta."""
        async with session() as db:
            conv = await db.get(Conversation, job.conversation_id, with_for_update=True)
            if conv is None:
                return
            conv.phase = "AVAILABLE"
            db.add(
                GenerationMetric(
                    conversation_id=conv.id,
                    purpose=job.payload.get("trigger", "reply"),
                    status="failed",
                    turn_version=job.payload.get("version"),
                    detail={"error": error[:200]},
                )
            )
            if job.payload.get("initiative_id"):
                await db.execute(
                    update(PendingInitiative)
                    .where(PendingInitiative.id == uuid.UUID(job.payload["initiative_id"]))
                    .values(status="skipped", status_reason="fallo del modelo")
                )
        await events.publish(conv.id, [("generation.failed", {"retryable": True}), ("character.state", {"phase": "AVAILABLE"})])

    async def retry_turn(self, user_id: uuid.UUID, conversation_id: uuid.UUID) -> bool:
        async with session() as db:
            conv = await owned_conversation(db, user_id, conversation_id, lock=True)
            last = await db.scalar(select(Message).where(Message.conversation_id == conv.id, Message.seq == conv.last_seq))
            if last is None or last.role != "user":
                return False
            conv.turn_version += 1
            await jobs.cancel_turns(db, conv.id)
            await cancel_pending(db, conv, "reintento", keep_almost_done=False)
            await jobs.enqueue(
                db,
                "turn.generate",
                conversation_id=conv.id,
                run_at=clock.now(),
                priority=1,
                payload={"version": conv.turn_version, "trigger": "reply"},
                dedupe_key=f"turn:{conv.id}:{conv.turn_version}:gen",
            )
            return True


orchestrator = Orchestrator()
