"""Vida virtual: calendario simulado, híbrido (rutina + eventos persistidos) y bajo demanda.

- La rutina semanal vive en `character_schedules`.
- Los acontecimientos se deciden con un RNG sembrado por (personaje|pareja, fecha, evento): reproducibles.
- No hay bucle de simulación: al consultar se rellena el hueco desde la última actualización.
"""

import hashlib
import random
import uuid
from dataclasses import dataclass, field
from datetime import UTC, date, datetime, time, timedelta
from zoneinfo import ZoneInfo

from sqlalchemy import select
from sqlalchemy.dialects.postgresql import insert
from sqlalchemy.ext.asyncio import AsyncSession

from fame.db.models import Character, CharacterSchedule, CharacterWorldEvent, SimulationEvent
from fame.personality.profile import EventTemplate, Profile, _minutes, load_profile

HORIZON_DAYS = 7
BACKFILL_DAYS = 14
WEEKDAYS = ["lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo"]


@dataclass
class LifeState:
    local_time: datetime
    activity: str
    kind: str
    availability: str
    until: datetime
    next_available_at: datetime
    today: list[CharacterWorldEvent] = field(default_factory=list)
    recent: list[CharacterWorldEvent] = field(default_factory=list)
    upcoming: list[CharacterWorldEvent] = field(default_factory=list)


def _rng(*parts: object) -> random.Random:
    return random.Random(int.from_bytes(hashlib.sha256("|".join(map(str, parts)).encode()).digest()[:8]))


def local_dt(d: date, minutes: int, tz: ZoneInfo) -> datetime:
    return datetime.combine(d, time(0), tz) + timedelta(minutes=minutes)


def expand_schedule(blocks: list[CharacterSchedule], around: datetime, days: int = 2):
    """Convierte la rutina en intervalos concretos UTC alrededor de una fecha local."""
    out = []
    tz = around.tzinfo
    for off in range(-1, days + 1):
        d = around.date() + timedelta(days=off)
        for b in blocks:
            if d.weekday() not in b.weekdays:
                continue
            end = b.end_min if b.end_min > b.start_min else b.end_min + 1440
            out.append((local_dt(d, b.start_min, tz), local_dt(d, end, tz), b))
    return sorted(out, key=lambda x: x[0])


def plan_day(profile: Profile, d: date, partners: dict[str, Profile]) -> list[dict]:
    """Decide qué ocurre en una fecha local. Determinista: misma entrada, mismo resultado."""
    planned: list[dict] = []
    for t in profile.event_templates:
        tpl: EventTemplate = t
        owner = profile
        if t.with_:  # evento compartido: decide siempre el mismo dueño para que ambos coincidan
            first = min(profile.slug, t.with_)
            if first != profile.slug:
                owner = partners.get(first, profile)
                tpl = next((x for x in owner.event_templates if x.key == t.key), t)
            seed = ("shared", *sorted((profile.slug, t.with_)), d, t.key)
        else:
            seed = (profile.slug, d, t.key)
        if d.weekday() not in tpl.weekdays or _rng(*seed).random() >= tpl.chance:
            continue
        start = local_dt(d, _minutes(tpl.start), ZoneInfo(owner.timezone)).astimezone(UTC)
        planned.append(
            {
                "event_key": t.key,
                "local_date": d,
                "starts_at": start,
                "ends_at": start + timedelta(minutes=tpl.minutes),
                "title": t.title,
                "outcome": t.outcome,
                "kind": t.kind,
                "availability": t.availability,
                "with_character": t.with_,
                "shared": bool(t.with_),
            }
        )
    # Sin solapamientos: un personaje no puede estar en dos lugares. Los compartidos tienen prioridad.
    planned.sort(key=lambda e: (not e["shared"], e["starts_at"]))
    accepted: list[dict] = []
    for e in planned:
        if all(e["ends_at"] <= a["starts_at"] or e["starts_at"] >= a["ends_at"] for a in accepted):
            accepted.append(e)
    return sorted(accepted, key=lambda e: e["starts_at"])


async def ensure_world(db: AsyncSession, character: Character, now: datetime) -> None:
    """Rellena eventos desde la última simulación hasta el horizonte y avanza sus estados."""
    if character.last_simulated_at and now - character.last_simulated_at < timedelta(minutes=1):
        return
    tz = ZoneInfo(character.timezone)
    today = now.astimezone(tz).date()
    last = character.last_simulated_at
    start = today - timedelta(days=2)
    if last:
        start = max(last.astimezone(tz).date(), today - timedelta(days=BACKFILL_DAYS))
    profile = await load_profile(db, character.id)
    partners: dict[str, Profile] = {}
    for t in profile.event_templates:
        if t.with_ and t.with_ not in partners:
            other = await db.scalar(select(Character).where(Character.slug == t.with_))
            if other:
                partners[t.with_] = await load_profile(db, other.id)
    d = start
    while d <= today + timedelta(days=HORIZON_DAYS):
        for e in plan_day(profile, d, partners):
            row = {k: v for k, v in e.items() if k != "shared"}
            stmt = (
                insert(CharacterWorldEvent)
                .values(id=uuid.uuid4(), created_at=now, character_id=character.id, **row)
                .on_conflict_do_nothing(index_elements=["character_id", "local_date", "event_key"])
                .returning(CharacterWorldEvent.id)
            )
            new_id = await db.scalar(stmt)
            if new_id:
                db.add(
                    SimulationEvent(
                        character_id=character.id,
                        world_event_id=new_id,
                        kind="planned",
                        detail={"key": e["event_key"], "date": str(d)},
                    )
                )
        d += timedelta(days=1)
    await db.flush()
    pending = await db.scalars(
        select(CharacterWorldEvent).where(
            CharacterWorldEvent.character_id == character.id,
            CharacterWorldEvent.status.in_(["planned", "ongoing"]),
            CharacterWorldEvent.starts_at <= now,
        )
    )
    for ev in pending:
        new = "done" if ev.ends_at <= now else "ongoing"
        if new != ev.status:
            ev.status = new
            db.add(SimulationEvent(character_id=character.id, world_event_id=ev.id, kind=new, detail={"key": ev.event_key}))
    character.last_simulated_at = now


async def get_state(db: AsyncSession, character: Character, now: datetime) -> LifeState:
    if character.last_simulated_at is None or now - character.last_simulated_at >= timedelta(minutes=1):
        # Simula uno solo. NO KEY UPDATE convive con las claves foráneas de otras transacciones y SKIP LOCKED evita esperar:
        # con FOR UPDATE, dos primeros mensajes simultáneos al mismo personaje se interbloqueaban.
        first_time = character.last_simulated_at is None
        locked = await db.scalar(
            select(Character)
            .where(Character.id == character.id)
            .with_for_update(key_share=True, skip_locked=not first_time)
            .execution_options(populate_existing=True)
        )
        if locked is not None:
            await ensure_world(db, locked, now)
    tz = ZoneInfo(character.timezone)
    local = now.astimezone(tz)
    blocks = list(await db.scalars(select(CharacterSchedule).where(CharacterSchedule.character_id == character.id)))
    events = list(
        await db.scalars(
            select(CharacterWorldEvent)
            .where(
                CharacterWorldEvent.character_id == character.id,
                CharacterWorldEvent.starts_at >= now - timedelta(days=2),
                CharacterWorldEvent.starts_at <= now + timedelta(days=HORIZON_DAYS),
                CharacterWorldEvent.status != "cancelled",
            )
            .order_by(CharacterWorldEvent.starts_at)
        )
    )
    return resolve(blocks, events, local)


def resolve(blocks: list[CharacterSchedule], events: list[CharacterWorldEvent], local: datetime) -> LifeState:
    """Un único estado por instante: el evento extraordinario manda sobre la rutina."""
    intervals = expand_schedule(blocks, local)

    def at(moment: datetime):
        for e in events:
            if e.starts_at <= moment < e.ends_at:
                return e.title, e.kind, e.availability, e.ends_at
        for a, b, blk in intervals:
            if a <= moment < b:
                nxt = min([e.starts_at for e in events if moment < e.starts_at < b], default=b)
                return blk.activity, blk.kind, blk.availability, nxt
        starts = [a for a, _, _ in intervals if a > moment] + [e.starts_at for e in events if e.starts_at > moment]
        return "con un rato libre", "free", "available", min(starts, default=moment + timedelta(hours=6))

    activity, kind, avail, until = at(local)
    probe, probe_avail, probe_until = local, avail, until
    for _ in range(24):
        if probe_avail == "available":
            break
        probe = probe_until
        _, _, probe_avail, probe_until = at(probe)
    return LifeState(
        local_time=local,
        activity=activity,
        kind=kind,
        availability=avail,
        until=until.astimezone(local.tzinfo),
        next_available_at=probe.astimezone(local.tzinfo),
        today=[e for e in events if e.starts_at.astimezone(local.tzinfo).date() == local.date()],
        recent=[e for e in events if e.ends_at <= local],
        upcoming=[e for e in events if e.starts_at > local],
    )


def day_label(when: datetime, now_local: datetime) -> str:
    d = (when.astimezone(now_local.tzinfo).date() - now_local.date()).days
    known = {0: "hoy", 1: "mañana", -1: "ayer", 2: "pasado mañana", -2: "antier"}
    return known.get(d) or f"el {WEEKDAYS[when.astimezone(now_local.tzinfo).weekday()]}"


def spoken_time(t: datetime) -> str:
    """«4:15 de la tarde»: un modelo pequeño ignora «16:15» y dice «qué temprano»."""
    part = "madrugada" if t.hour < 6 else "mañana" if t.hour < 12 else "tarde" if t.hour < 19 else "noche"
    return f"{t.hour % 12 or 12}:{t:%M} de la {part}"


def describe(state: LifeState) -> str:
    """Hechos canónicos que el modelo puede mencionar."""
    n = state.local_time
    lines = [f"Para ti son las {spoken_time(n)} del {WEEKDAYS[n.weekday()]} {n.day}/{n.month}. Ahora mismo: {state.activity}."]
    past = [e for e in state.recent if e.shareable][-2:]
    if past:
        lines.append("Te pasó hace poco: " + "; ".join(f"{day_label(e.starts_at, n)}, {e.title} ({e.outcome})" for e in past) + ".")
    nxt = [e for e in state.upcoming if e.shareable][:2]
    if nxt:
        lines.append(
            "Tienes planeado: "
            + "; ".join(f"{day_label(e.starts_at, n)} a las {spoken_time(e.starts_at.astimezone(n.tzinfo))}, {e.title}" for e in nxt)
            + "."
        )
    return " ".join(lines)
