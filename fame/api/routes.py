import asyncio
import re
import uuid
from datetime import timedelta
from typing import Annotated
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

from fastapi import APIRouter, Depends, HTTPException, Query, Response, WebSocket, WebSocketDisconnect
from pydantic import ValidationError
from sqlalchemy import delete, func, literal_column, select, text
from sqlalchemy.dialects.postgresql import insert

from fame import clock
from fame.api.deps import DB, Me, auth_rate, dev_only, limit
from fame.config import get_settings
from fame.conversation import context as ctx_mod
from fame.conversation import events
from fame.conversation.orchestrator import (
    CharacterBlocked,
    NotFound,
    PolicyBlocked,
    TooManyPending,
    orchestrator,
    owned_conversation,
)
from fame.db.base import session
from fame.db.models import (
    AuditEvent,
    AuthSession,
    Character,
    CharacterConfiguration,
    CharacterEmotionalState,
    CharacterPersonality,
    CharacterSchedule,
    Conversation,
    GenerationMetric,
    Job,
    Memory,
    MemoryRevision,
    Message,
    MessageDeliveryJob,
    ModelVersion,
    PendingInitiative,
    RelationshipEvent,
    RelationshipState,
    SimulationEvent,
    User,
    UserPreference,
)
from fame.emotions import engine as emo
from fame.inference.factory import get_provider
from fame.life import engine as life
from fame.memory import store
from fame.personality.profile import Profile, load_profile
from fame.personality.settings import (
    CharacterSettings,
    UserSettings,
    character_settings,
    effective,
    user_settings,
)
from fame.safety import auth
from fame.safety.content import sensitive_kind
from fame.schemas import api as sch
from fame.timing.engine import idle_phase
from fame.voice_contracts import ConversationInput

router = APIRouter(prefix="/v1")
CURSOR = r"^\d{1,16}-\d{1,8}$"


# ------------------------------------------------------------------ sesión


def _tz(name: str) -> str:
    try:
        ZoneInfo(name)
    except (ZoneInfoNotFoundError, ValueError):
        raise HTTPException(422, "Zona horaria desconocida") from None
    return name


@router.post("/auth/dev-session", response_model=sch.SessionOut, tags=["auth"], dependencies=[Depends(dev_only), Depends(auth_rate)])
async def dev_session(body: sch.DevSessionIn, db: DB):
    """Solo desarrollo: responde 404 en producción."""
    ext = f"dev:{body.username.lower()}"
    await db.execute(
        insert(User)
        .values(
            id=uuid.uuid4(),
            created_at=clock.now(),
            external_id=ext,
            display_name=body.display_name or body.username,
            timezone=_tz(body.timezone),
            age_status=body.age_status,
            minor_signal=False,
            disabled=False,
        )
        .on_conflict_do_update(index_elements=["external_id"], set_={"age_status": body.age_status, "timezone": body.timezone})
    )
    user = await db.scalar(select(User).where(User.external_id == ext).execution_options(populate_existing=True))
    token, s = await auth.issue(db, user, "dev")
    return sch.SessionOut(token=token, expires_at=s.expires_at, user_id=user.id)


@router.post("/auth/exchange", response_model=sch.SessionOut, tags=["auth"], dependencies=[Depends(auth_rate)])
async def exchange(body: sch.ExchangeIn, db: DB):
    """Producción: el backend de identidad de FAME firma una aserción breve; aquí se canjea por una sesión."""
    try:
        c = await auth.verify_assertion(body.assertion)
    except auth.AuthError:
        raise HTTPException(401, "Aserción inválida") from None
    age = c.get("age_status") if c.get("age_status") in ("minor", "adult_verified") else "unknown"
    ext = f"fame:{c['sub']}"[:200]
    name = str(c.get("name") or "")[:60]
    zone = _tz(str(c.get("zoneinfo") or "America/Mexico_City"))
    await db.execute(
        insert(User)
        .values(
            id=uuid.uuid4(),
            created_at=clock.now(),
            external_id=ext,
            display_name=name,
            timezone=zone,
            age_status=age,
            minor_signal=False,
            disabled=False,
        )
        .on_conflict_do_update(index_elements=["external_id"], set_={"age_status": age, "timezone": zone, "display_name": name})
    )
    user = await db.scalar(select(User).where(User.external_id == ext).execution_options(populate_existing=True))
    if user.disabled:
        raise HTTPException(403, "Cuenta deshabilitada")
    token, s = await auth.issue(db, user, "exchange")
    db.add(AuditEvent(user_id=user.id, action="auth.exchange"))
    return sch.SessionOut(token=token, expires_at=s.expires_at, user_id=user.id)


@router.delete("/auth/session", status_code=204, tags=["auth"])
async def logout(me: Me, db: DB):
    s = await db.get(AuthSession, me.session_id)
    if s:
        s.revoked_at = clock.real_now()


# ------------------------------------------------------------------ personajes


def _public(c: Character, p: Profile) -> dict:
    return {
        "id": c.id,
        "slug": c.slug,
        "name": c.name,
        "age": c.age,
        "city": p.city,
        "occupation": p.occupation,
        "bio": p.bio,
        "interests": p.interests,
    }


async def _character(db, character_id: uuid.UUID) -> Character:
    c = await db.get(Character, character_id)
    if c is None or not c.active:
        raise HTTPException(404, "No encontrado")
    return c


@router.get("/characters", response_model=list[sch.CharacterOut], tags=["personajes"])
async def characters(me: Me, db: DB):
    rows = await db.execute(
        select(Character, CharacterPersonality.profile)
        .join(CharacterPersonality, (CharacterPersonality.character_id == Character.id) & CharacterPersonality.is_current)
        .where(Character.active)
        .order_by(Character.name)
    )
    return [_public(c, Profile.model_validate(p)) for c, p in rows.all()]


@router.get("/characters/{character_id}", response_model=sch.CharacterDetail, tags=["personajes"])
async def character_detail(character_id: uuid.UUID, me: Me, db: DB):
    c = await _character(db, character_id)
    row = await db.scalar(select(CharacterPersonality).where(CharacterPersonality.character_id == c.id, CharacterPersonality.is_current))
    p = Profile.model_validate(row.profile)
    st = await life.get_state(db, c, clock.now())
    return {
        **_public(c, p),
        "likes": p.likes,
        "dislikes": p.dislikes,
        "traits": p.traits.model_dump(),
        "personality_version": row.version,
        "timezone": c.timezone,
        "presence": {"phase": idle_phase(st.availability), "activity": st.activity, "local_time": st.local_time.isoformat(), "fictional": True},
    }


@router.get("/characters/{character_id}/life", tags=["personajes"])
async def character_life(character_id: uuid.UUID, me: Me, db: DB):
    """Rutina, estado actual y acontecimientos ficticios."""
    c = await _character(db, character_id)
    st = await life.get_state(db, c, clock.now())
    blocks = await db.scalars(select(CharacterSchedule).where(CharacterSchedule.character_id == c.id).order_by(CharacterSchedule.start_min))
    log = await db.scalars(select(SimulationEvent).where(SimulationEvent.character_id == c.id).order_by(SimulationEvent.created_at.desc()).limit(25))
    ev = [
        sch.WorldEventOut(
            local_date=e.local_date,
            starts_at=e.starts_at,
            ends_at=e.ends_at,
            title=e.title,
            outcome=e.outcome if e.status == "done" else None,
            status=e.status,
            kind=e.kind,
            with_character=e.with_character,
        )
        for e in {x.id: x for x in [*st.recent, *st.today, *st.upcoming]}.values()
    ]
    return {
        "now": clock.now(),
        "local_time": st.local_time.isoformat(),
        "timezone": c.timezone,
        "activity": st.activity,
        "kind": st.kind,
        "availability": st.availability,
        "until": st.until,
        "next_available_at": st.next_available_at,
        "events": sorted(ev, key=lambda e: e.starts_at),
        "schedule": [
            {
                "weekdays": b.weekdays,
                "start_min": b.start_min,
                "end_min": b.end_min,
                "activity": b.activity,
                "kind": b.kind,
                "availability": b.availability,
            }
            for b in blocks
        ],
        "simulation_log": [{"at": x.created_at, "kind": x.kind, "detail": x.detail} for x in log],
    }


# ------------------------------------------------------------------ conversaciones


async def _owned(db, me, cid: uuid.UUID, lock: bool = False) -> Conversation:
    try:
        return await owned_conversation(db, me.user_id, cid, lock=lock)
    except NotFound:
        raise HTTPException(404, "No encontrado") from None


@router.post("/conversations", response_model=sch.ConversationOut, tags=["conversaciones"])
async def create_conversation(body: sch.ConversationIn, me: Me, db: DB):
    """Idempotente: hay una conversación por persona y personaje."""
    c = await _character(db, body.character_id)
    n = await db.scalar(select(func.count()).select_from(Conversation).where(Conversation.user_id == me.user_id))
    if n >= get_settings().max_conversations_per_user:
        raise HTTPException(409, "Límite de conversaciones alcanzado")
    now = clock.now()
    await db.execute(
        insert(Conversation)
        .values(id=uuid.uuid4(), created_at=now, updated_at=now, user_id=me.user_id, character_id=c.id)
        .on_conflict_do_nothing(index_elements=["user_id", "character_id"])
    )
    await ctx_mod.ensure_pair_state(db, me.user_id, c.id, await load_profile(db, c.id))
    return await db.scalar(select(Conversation).where(Conversation.user_id == me.user_id, Conversation.character_id == c.id))


@router.get("/conversations", response_model=list[sch.ConversationOut], tags=["conversaciones"])
async def list_conversations(
    me: Me, db: DB, limit_: Annotated[int, Query(alias="limit", ge=1, le=50)] = 20, offset: Annotated[int, Query(ge=0, le=1000)] = 0
):
    return list(
        await db.scalars(
            select(Conversation).where(Conversation.user_id == me.user_id).order_by(Conversation.updated_at.desc()).limit(limit_).offset(offset)
        )
    )


@router.delete("/conversations/{conversation_id}", status_code=204, tags=["conversaciones"])
async def delete_conversation(
    conversation_id: uuid.UUID, me: Me, db: DB, forget: Annotated[bool, Query(description="Borrar también recuerdos, relación y ánimo")] = False
):
    conv = await _owned(db, me, conversation_id, lock=True)
    if forget:
        for t in (Memory, RelationshipState, CharacterEmotionalState):
            await db.execute(delete(t).where(t.user_id == me.user_id, t.character_id == conv.character_id))
    await db.delete(conv)
    db.add(AuditEvent(user_id=me.user_id, action="conversation.delete", resource=str(conversation_id), detail={"forget": forget}))
    await db.flush()
    await events.drop(conversation_id)


@router.get("/conversations/{conversation_id}/messages", response_model=sch.MessagePage, tags=["conversaciones"])
async def messages(
    conversation_id: uuid.UUID,
    me: Me,
    db: DB,
    before: Annotated[int | None, Query(ge=1)] = None,
    after: Annotated[int | None, Query(ge=0)] = None,
    limit_: Annotated[int, Query(alias="limit", ge=1, le=100)] = 50,
):
    conv = await _owned(db, me, conversation_id)
    q = select(Message).where(Message.conversation_id == conv.id, Message.seq.is_not(None))
    if after is not None:
        rows = list(await db.scalars(q.where(Message.seq > after).order_by(Message.seq).limit(limit_)))
        nxt = None
    else:
        if before is not None:
            q = q.where(Message.seq < before)
        rows = list(await db.scalars(q.order_by(Message.seq.desc()).limit(limit_)))[::-1]
        nxt = rows[0].seq if len(rows) == limit_ and rows[0].seq > 1 else None
    return {"items": [sch.MessageOut.model_validate(m, from_attributes=True) for m in rows], "next_before": nxt}


@router.post("/conversations/{conversation_id}/messages", response_model=sch.SendOut, status_code=202, tags=["conversaciones"])
async def send_message(conversation_id: uuid.UUID, body: sch.MessageIn, me: Me, response: Response):
    s = get_settings()
    if len(body.text) > s.max_message_chars:
        raise HTTPException(413, f"El mensaje supera {s.max_message_chars} caracteres")
    await limit("msg", str(me.user_id), s.rate_messages_per_min)
    try:
        r = await orchestrator.submit_message(
            ConversationInput(conversation_id=conversation_id, user_id=me.user_id, client_message_id=body.client_message_id, text=body.text)
        )
    except NotFound:
        raise HTTPException(404, "No encontrado") from None
    except PolicyBlocked as e:
        raise HTTPException(422, {"code": "policy_blocked", "reason": e.reason, "message": "Este contenido no está permitido."}) from None
    except TooManyPending:
        raise HTTPException(429, "Espera a que el personaje lea tus mensajes", headers={"Retry-After": "5"}) from None
    except CharacterBlocked:
        raise HTTPException(409, "Tienes bloqueado a este personaje") from None
    if r.duplicate:
        response.status_code = 200
    return {
        "message": sch.MessageOut.model_validate(r.message, from_attributes=True),
        "duplicate": r.duplicate,
        "interrupted": r.interrupted,
        "notices": r.notices,
    }


@router.post("/conversations/{conversation_id}/retry", status_code=202, tags=["conversaciones"])
async def retry(conversation_id: uuid.UUID, me: Me):
    """Reintenta el último turno si la generación falló."""
    await limit("msg", str(me.user_id), get_settings().rate_messages_per_min)
    try:
        ok = await orchestrator.retry_turn(me.user_id, conversation_id)
    except NotFound:
        raise HTTPException(404, "No encontrado") from None
    if not ok:
        raise HTTPException(409, "No hay un mensaje pendiente de respuesta")
    return {"status": "queued"}


@router.get("/conversations/{conversation_id}/events", response_model=sch.EventPage, tags=["tiempo real"])
async def get_events(
    conversation_id: uuid.UUID, me: Me, after: Annotated[str, Query(pattern=CURSOR)] = "0-0", wait: Annotated[int, Query(ge=0, le=25)] = 0
):
    """Sondeo (largo si `wait`>0) con cursor. Alternativa al WebSocket."""
    async with session() as db:
        await _owned(db, me, conversation_id)
    evs = await events.read(conversation_id, after, block_ms=wait * 1000 if wait else None)
    return {"events": evs, "cursor": evs[-1]["id"] if evs else after}


@router.post("/conversations/{conversation_id}/ws-ticket", tags=["tiempo real"])
async def ws_ticket(conversation_id: uuid.UUID, me: Me, db: DB):
    """Ticket de un uso para abrir `WS /v1/ws?ticket=…&after=…`."""
    await _owned(db, me, conversation_id)
    return {
        "ticket": await auth.create_ws_ticket(me.user_id, conversation_id),
        "expires_in": get_settings().ws_ticket_ttl_s,
        "cursor": await events.last_id(conversation_id),
    }


@router.websocket("/ws")
async def ws(sock: WebSocket, ticket: str = "", after: str = "0-0"):

    try:
        user_id, conv_id = await auth.redeem_ws_ticket(ticket)
        if not re.match(CURSOR, after):
            raise auth.AuthError
        async with session() as db:
            await owned_conversation(db, user_id, conv_id)
    except (auth.AuthError, NotFound):
        await sock.close(4401)
        return
    await sock.accept()

    async def pump() -> None:
        cursor, idle = after, 0
        while True:
            batch = await events.read(conv_id, cursor, block_ms=5000)
            for e in batch:
                cursor = e["id"]
                await sock.send_json(e)
            idle = 0 if batch else idle + 1
            if idle and idle % 4 == 0:
                await sock.send_json({"type": "ping"})
                # Si la sesión se revocó o la conversación se borró, se corta el canal.
                async with session() as db:
                    alive = await db.scalar(
                        select(AuthSession.id)
                        .join(Conversation, Conversation.user_id == AuthSession.user_id)
                        .where(
                            Conversation.id == conv_id,
                            AuthSession.user_id == user_id,
                            AuthSession.revoked_at.is_(None),
                            AuthSession.expires_at > clock.real_now(),
                        )
                        .limit(1)
                    )
                if alive is None:
                    await sock.close(4401)
                    return

    async def drain() -> None:
        while True:  # el canal es de solo lectura; los mensajes se envían por HTTP con idempotencia
            await sock.receive_text()

    tasks = [asyncio.create_task(pump()), asyncio.create_task(drain())]
    try:
        done, _ = await asyncio.wait(tasks, return_when=asyncio.FIRST_COMPLETED)
        for t in done:
            t.result()
    except (WebSocketDisconnect, RuntimeError):
        pass
    finally:
        for t in tasks:
            t.cancel()
        await asyncio.gather(*tasks, return_exceptions=True)


@router.get("/conversations/{conversation_id}/timing", tags=["inspección"])
async def timing_info(conversation_id: uuid.UUID, me: Me, db: DB, limit_: Annotated[int, Query(alias="limit", ge=1, le=50)] = 15):
    """Latencia real de inferencia frente a tiempos simulados, por generación."""
    conv = await _owned(db, me, conversation_id)
    gens = list(
        await db.scalars(
            select(GenerationMetric).where(GenerationMetric.conversation_id == conv.id).order_by(GenerationMetric.created_at.desc()).limit(limit_)
        )
    )
    dj = await db.execute(
        select(MessageDeliveryJob, Message.text, Message.sent_at)
        .join(Message, Message.id == MessageDeliveryJob.message_id)
        .where(MessageDeliveryJob.generation_id.in_([g.id for g in gens]))
        .order_by(MessageDeliveryJob.position)
    )
    by: dict[uuid.UUID, list] = {}
    for j, t, sent in dj.all():
        by.setdefault(j.generation_id, []).append(
            {
                "text": t,
                "status": j.status,
                "cancel_reason": j.cancel_reason,
                "typing_at": j.typing_at,
                "deliver_at": j.deliver_at,
                "sent_at": sent,
                "typing_s": j.timing.get("typing_s"),
                "gap_s": j.timing.get("gap_s"),
            }
        )
    return {
        "phase": conv.phase,
        "turn_version": conv.turn_version,
        "generations": [
            {
                "id": g.id,
                "at": g.created_at,
                "purpose": g.purpose,
                "status": g.status,
                "ttft_ms": g.ttft_ms,
                "inference_ms": g.total_ms,
                "queue_ms": g.queue_ms,
                "memory_ms": g.memory_ms,
                "prompt_tokens": g.prompt_tokens,
                "cached_tokens": g.cached_tokens,
                "completion_tokens": g.completion_tokens,
                "tokens_per_s": g.tokens_per_s,
                "attempts": g.attempts,
                "detail": g.detail,
                "bubbles": by.get(g.id, []),
            }
            for g in gens
        ],
    }


# ------------------------------------------------------------------ relación y memoria


@router.get("/relationships/{character_id}", response_model=sch.RelationshipOut, tags=["relación"])
async def relationship(character_id: uuid.UUID, me: Me, db: DB):
    """Solo lectura: no existe ningún endpoint para modificar estos valores."""
    c = await _character(db, character_id)
    p = await load_profile(db, c.id)
    await ctx_mod.ensure_pair_state(db, me.user_id, c.id, p)
    r = await db.scalar(select(RelationshipState).where(RelationshipState.user_id == me.user_id, RelationshipState.character_id == c.id))
    e = await db.scalar(
        select(CharacterEmotionalState).where(CharacterEmotionalState.user_id == me.user_id, CharacterEmotionalState.character_id == c.id)
    )
    now_e = emo.drift(ctx_mod.emotion_from_row(e), p.baseline, e.updated_at, clock.now())
    ev = await db.scalars(
        select(RelationshipEvent).where(RelationshipEvent.relationship_id == r.id).order_by(RelationshipEvent.created_at.desc()).limit(40)
    )
    user = await db.get(User, me.user_id)
    return {
        "character_id": c.id,
        "stage": r.stage,
        "trust": r.trust,
        "affinity": r.affinity,
        "familiarity": r.familiarity,
        "romance": r.romance,
        "romance_status": r.romance_status,
        "active_days": r.active_days,
        "romance_available": ctx_mod.romance_policy(user, await user_settings(db, user.id)).allowed,
        "mood": {"mood": now_e.mood, **{f: getattr(now_e, f) for f in emo.FIELDS}, "simulated": True},
        "events": [{"at": x.created_at, "kind": x.kind, "deltas": x.deltas, "reason": x.reason, "rules_version": x.rules_version} for x in ev],
    }


@router.get("/memories/{character_id}", response_model=list[sch.MemoryOut], tags=["memoria"])
async def memories(
    character_id: uuid.UUID, me: Me, db: DB, limit_: Annotated[int, Query(alias="limit", ge=1, le=100)] = 50, offset: Annotated[int, Query(ge=0)] = 0
):
    rows = list(
        await db.scalars(
            select(Memory)
            .where(Memory.user_id == me.user_id, Memory.character_id == character_id)
            .order_by(Memory.updated_at.desc())
            .limit(limit_)
            .offset(offset)
        )
    )
    revs: dict[uuid.UUID, list] = {}
    for r in await db.scalars(select(MemoryRevision).where(MemoryRevision.memory_id.in_([m.id for m in rows])).order_by(MemoryRevision.created_at)):
        revs.setdefault(r.memory_id, []).append(
            {"at": r.created_at, "action": r.action, "actor": r.actor, "previous": r.previous, "current": r.current}
        )
    return [{**{f: getattr(m, f) for f in sch.MemoryOut.model_fields if f != "revisions"}, "revisions": revs.get(m.id, [])} for m in rows]


@router.patch("/memories/{memory_id}", response_model=sch.MemoryOut, tags=["memoria"])
async def correct_memory(memory_id: uuid.UUID, body: sch.MemoryPatch, me: Me, db: DB):
    if sensitive_kind(body.content) in ("credential", "card", "national_id", "intimate"):
        raise HTTPException(422, "Ese tipo de dato no se guarda")
    m = await store.correct(db, me.user_id, memory_id, body.content)
    if m is None:
        raise HTTPException(404, "No encontrado")
    return {f: getattr(m, f) for f in sch.MemoryOut.model_fields if f != "revisions"}


@router.delete("/memories/{memory_id}", status_code=204, tags=["memoria"])
async def delete_memory(memory_id: uuid.UUID, me: Me, db: DB):
    if not await store.delete(db, me.user_id, memory_id):
        raise HTTPException(404, "No encontrado")
    db.add(AuditEvent(user_id=me.user_id, action="memory.delete", resource=str(memory_id)))


# ------------------------------------------------------------------ configuración


async def _settings_view(db, me, character_id: uuid.UUID | None) -> dict:
    u = await user_settings(db, me.user_id)
    out = {"user": u.model_dump(), "character": None, "effective": None}
    if character_id:
        c = await _character(db, character_id)
        cs = await character_settings(db, me.user_id, c.id)
        out |= {"character": cs.model_dump(), "effective": effective(await load_profile(db, c.id), cs)}
    out["eligibility"] = {
        "age_status": me.age_status,
        "romance_requires": "adult_verified",
        "adult_intimacy_enabled": get_settings().adult_intimacy_enabled,
    }
    return out


@router.get("/settings", tags=["configuración"])
async def get_user_settings(me: Me, db: DB, character_id: uuid.UUID | None = None):
    return await _settings_view(db, me, character_id)


@router.patch("/settings", tags=["configuración"])
async def patch_settings(body: dict, me: Me, db: DB, character_id: uuid.UUID | None = None):
    """Cuerpo: {"user": {...}, "character": {...}} con los campos a cambiar. Los desconocidos se rechazan."""
    if not body or set(body) - {"user", "character"} or not all(isinstance(v, dict) for v in body.values()):
        raise HTTPException(422, "Solo se admiten las claves «user» y «character»")
    now = clock.now()
    try:
        if "user" in body:
            row = await db.get(UserPreference, me.user_id, with_for_update=True)
            merged = UserSettings.model_validate({**(row.data if row else {}), **body["user"]})
            if (merged.romance_opt_in or merged.adult_mode_opt_in) and me.age_status != "adult_verified":
                raise HTTPException(403, "Requiere verificación de mayoría de edad")
            if merged.adult_mode_opt_in and not get_settings().adult_intimacy_enabled:
                raise HTTPException(403, "Función no habilitada en este servidor")
            data = merged.model_dump(exclude_defaults=True)
            data["initiative_enabled"] = merged.initiative_enabled
            await db.execute(
                insert(UserPreference)
                .values(user_id=me.user_id, data=data, updated_at=now)
                .on_conflict_do_update(index_elements=["user_id"], set_={"data": data, "updated_at": now})
            )
            if not merged.initiative_enabled:  # retirar el permiso cancela lo ya programado
                await db.execute(
                    text(
                        "update pending_initiatives set status='cancelled', status_reason='permiso retirado' where user_id=:u and status in ('pending','queued') and source <> 'reminder'"
                    ),
                    {"u": me.user_id},
                )
            db.add(AuditEvent(user_id=me.user_id, action="settings.user", detail={"fields": sorted(body["user"])}))
        if "character" in body:
            if character_id is None:
                raise HTTPException(422, "Falta character_id")
            c = await _character(db, character_id)
            cur = await character_settings(db, me.user_id, c.id)
            data = CharacterSettings.model_validate({**cur.model_dump(), **body["character"]}).model_dump(exclude_defaults=True)
            await db.execute(
                insert(CharacterConfiguration)
                .values(id=uuid.uuid4(), created_at=now, updated_at=now, user_id=me.user_id, character_id=c.id, data=data)
                .on_conflict_do_update(index_elements=["user_id", "character_id"], set_={"data": data, "updated_at": now})
            )
            if data.get("blocked"):
                await db.execute(
                    text(
                        "update pending_initiatives set status='cancelled', status_reason='personaje bloqueado' where user_id=:u and character_id=:c and status in ('pending','queued')"
                    ),
                    {"u": me.user_id, "c": c.id},
                )
            db.add(AuditEvent(user_id=me.user_id, action="settings.character", resource=str(c.id), detail={"fields": sorted(body["character"])}))
    except ValidationError as e:
        raise HTTPException(422, [{"field": ".".join(map(str, x["loc"])), "error": x["msg"]} for x in e.errors()]) from None
    return await _settings_view(db, me, character_id)


@router.get("/initiatives", tags=["iniciativa"])
async def initiatives(me: Me, db: DB):
    rows = await db.scalars(
        select(PendingInitiative).where(PendingInitiative.user_id == me.user_id).order_by(PendingInitiative.created_at.desc()).limit(50)
    )
    return [
        {
            "id": i.id,
            "character_id": i.character_id,
            "source": i.source,
            "brief": i.brief,
            "due_at": i.due_at,
            "status": i.status,
            "reason": i.status_reason,
            "sent_at": i.sent_at,
        }
        for i in rows
    ]


@router.delete("/initiatives/{initiative_id}", status_code=204, tags=["iniciativa"])
async def cancel_initiative(initiative_id: uuid.UUID, me: Me, db: DB):
    i = await db.scalar(
        select(PendingInitiative).where(PendingInitiative.id == initiative_id, PendingInitiative.user_id == me.user_id).with_for_update()
    )
    if i is None:
        raise HTTPException(404, "No encontrado")
    if i.status in ("pending", "queued"):
        i.status, i.status_reason = "cancelled", "cancelada por la persona"


@router.delete("/me", status_code=204, tags=["privacidad"])
async def delete_me(me: Me, db: DB):
    """Borra a la persona y todos sus datos."""
    ids = list(await db.scalars(select(Conversation.id).where(Conversation.user_id == me.user_id)))
    await db.execute(delete(User).where(User.id == me.user_id))
    db.add(AuditEvent(action="user.delete"))
    for i in ids:
        await events.drop(i)


# ------------------------------------------------------------------ diagnóstico


@router.get("/diagnostics", tags=["inspección"], dependencies=[Depends(dev_only)])
async def diagnostics(me: Me, db: DB):
    """Agregados del motor, sin contenido de conversaciones. Solo en desarrollo."""
    since = clock.now() - timedelta(hours=24)
    pct = lambda col: func.percentile_cont(literal_column("array[0.5, 0.95, 0.99]")).within_group(col)  # noqa: E731
    out = {}
    for purpose, n, total, ttft, tps, ctx, cached, mem in await db.execute(
        select(
            GenerationMetric.purpose,
            func.count(),
            pct(GenerationMetric.total_ms),
            pct(GenerationMetric.ttft_ms),
            func.avg(GenerationMetric.tokens_per_s),
            func.avg(GenerationMetric.prompt_tokens),
            func.avg(GenerationMetric.cached_tokens),
            pct(GenerationMetric.memory_ms),
        )
        .where(GenerationMetric.created_at > since, GenerationMetric.status == "ok")
        .group_by(GenerationMetric.purpose)
    ):
        out[purpose] = {
            "count": n,
            "inference_ms": total,
            "ttft_ms": ttft,
            "tokens_per_s": tps,
            "prompt_tokens_avg": ctx,
            "cached_tokens_avg": cached,
            "memory_ms": mem,
        }
    status = {
        k: v
        for k, v in (
            await db.execute(
                select(GenerationMetric.status, func.count()).where(GenerationMetric.created_at > since).group_by(GenerationMetric.status)
            )
        ).all()
    }
    jobs_ = [
        {"kind": k, "status": s, "count": n}
        for k, s, n in (await db.execute(select(Job.kind, Job.status, func.count()).group_by(Job.kind, Job.status).order_by(Job.kind))).all()
    ]
    errs = [
        {"kind": k, "error": e, "at": a}
        for k, e, a in (
            await db.execute(
                select(Job.kind, Job.last_error, Job.finished_at).where(Job.last_error.is_not(None)).order_by(Job.created_at.desc()).limit(10)
            )
        ).all()
    ]
    models = [
        {"model": m.model, "revision": m.revision, "prompt": m.prompt_version, "rules": m.rules_version, "since": m.created_at}
        for m in await db.scalars(select(ModelVersion).order_by(ModelVersion.created_at.desc()))
    ]
    return {
        "window_hours": 24,
        "generations": out,
        "status": status,
        "jobs": jobs_,
        "recent_errors": errs,
        "models": models,
        "services": await service_status(db),
        "active_conversations": await db.scalar(select(func.count()).select_from(Conversation).where(Conversation.updated_at > since)),
        "clock_offset_s": clock.offset_seconds(),
    }


async def service_status(db) -> dict:
    out: dict = {}
    try:
        await db.execute(text("select 1"))
        out["postgres"] = {"ok": True}
    except Exception as e:  # noqa: BLE001
        out["postgres"] = {"ok": False, "error": type(e).__name__}
    try:
        await events.redis().ping()
        hb = await events.redis().get("fame:worker:heartbeat")
        out["redis"], out["worker"] = {"ok": True}, {"ok": hb is not None, "last_seen": hb}
    except Exception as e:  # noqa: BLE001
        out["redis"], out["worker"] = {"ok": False, "error": type(e).__name__}, {"ok": False}
    try:
        out["model"] = await get_provider().health()
    except Exception as e:  # noqa: BLE001
        out["model"] = {"ok": False, "error": type(e).__name__}
    return out


@router.post("/dev/clock", tags=["desarrollo"], dependencies=[Depends(dev_only)])
async def advance_clock(body: sch.ClockIn, me: Me):
    """Adelanta el reloj narrativo (afecta a TODO el entorno de desarrollo). No existe en producción."""
    total = await clock.advance(events.redis(), body.hours * 3600)
    return {"now": clock.now(), "offset_hours": round(total / 3600, 2)}


@router.get("/dev/clock", tags=["desarrollo"], dependencies=[Depends(dev_only)])
async def get_clock(me: Me):
    return {"now": clock.now(), "offset_hours": round(clock.offset_seconds() / 3600, 2)}
