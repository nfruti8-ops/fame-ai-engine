"""Persistencia, corrección, borrado y recuperación de recuerdos. Siempre filtrado por usuario Y personaje."""

import re
import uuid
from dataclasses import dataclass
from datetime import datetime, timedelta
from typing import Any
from zoneinfo import ZoneInfo

from sqlalchemy import false, func, or_, select, update
from sqlalchemy.ext.asyncio import AsyncSession

from fame import clock
from fame.db.models import Memory, MemoryRevision, PendingInitiative
from fame.life.engine import day_label
from fame.safety.content import fold

STOP = set(
    "de la que el en y a los del se las por un para con no una su al lo como mas pero sus le ya o este si porque esta "
    "entre cuando muy sin sobre me hasta hay donde quien desde todo nos durante ni contra ese eso mi yo tu te q pq x tmb "
    "ps pues jaja jajaja jajaj holaa hola oye bien estoy eres soy tengo fue era ser hacer haces algo nada asi hoy".split()
)

MAX_CHARACTER_SAID = 2


def _snapshot(m: Memory) -> dict[str, Any]:
    return {
        "content": m.content,
        "type": m.type,
        "certainty": m.certainty,
        "event_at": m.event_at.isoformat() if m.event_at else None,
    }


async def revise(db: AsyncSession, m: Memory, action: str, actor: str, previous: dict | None) -> None:
    await db.flush()
    db.add(MemoryRevision(memory_id=m.id, action=action, actor=actor, previous=previous, current=_snapshot(m)))


async def upsert(
    db: AsyncSession,
    *,
    user_id: uuid.UUID,
    character_id: uuid.UUID,
    type: str,
    content: str,
    evidence: str,
    source: str,
    source_message_id: uuid.UUID | None,
    certainty: str,
    importance: float,
    key: str | None = None,
    event_at: datetime | None = None,
) -> tuple[Memory, str]:
    """created | updated | unchanged. Un dato semántico con la misma clave reemplaza al anterior y deja revisión."""
    owner = (Memory.user_id == user_id, Memory.character_id == character_id)
    existing = None
    if type == "semantic" and key:
        existing = await db.scalar(select(Memory).where(*owner, Memory.type == type, Memory.key == key))
    if existing is None:
        sim = func.similarity(func.fame_unaccent(func.lower(Memory.content)), fold(content))
        existing = await db.scalar(
            select(Memory).where(*owner, Memory.type == type, sim > 0.55, or_(Memory.key.is_(None), Memory.key == key)).order_by(sim.desc()).limit(1)
        )
        if existing and event_at and existing.event_at and abs(event_at - existing.event_at) > timedelta(days=2):
            existing = None  # mismo tipo de evento en otra fecha: es un acontecimiento distinto
    if existing:
        if fold(existing.content) == fold(content) and (event_at is None or event_at == existing.event_at):
            existing.updated_at = clock.now()
            return existing, "unchanged"
        prev = _snapshot(existing)
        existing.content, existing.evidence = content, evidence
        existing.certainty, existing.source_message_id = certainty, source_message_id
        existing.event_at = event_at or existing.event_at
        existing.importance = max(existing.importance, importance)
        existing.updated_at = clock.now()
        await revise(db, existing, "update", "engine", prev)
        return existing, "updated"
    m = Memory(
        user_id=user_id,
        character_id=character_id,
        type=type,
        key=key,
        content=content,
        evidence=evidence,
        certainty=certainty,
        source=source,
        source_message_id=source_message_id,
        importance=importance,
        event_at=event_at,
    )
    db.add(m)
    await revise(db, m, "create", "engine", None)
    return m, "created"


async def correct(db: AsyncSession, user_id: uuid.UUID, memory_id: uuid.UUID, content: str) -> Memory | None:
    m = await db.scalar(select(Memory).where(Memory.id == memory_id, Memory.user_id == user_id).with_for_update())
    if m is None:
        return None
    prev = _snapshot(m)
    m.content, m.certainty, m.source, m.updated_at = content, "confirmed", "user_correction", clock.now()
    await revise(db, m, "correct", "user", prev)
    return m


async def delete(db: AsyncSession, user_id: uuid.UUID, memory_id: uuid.UUID) -> bool:
    """Borrado real: arrastra revisiones e iniciativas derivadas (ON DELETE CASCADE)."""
    m = await db.scalar(select(Memory).where(Memory.id == memory_id, Memory.user_id == user_id))
    if m is None:
        return False
    await db.delete(m)
    return True


PETS = ["perro", "perra", "gato", "gata", "tortuga", "conejo", "hamster", "perico", "pajaro", "pez", "cuyo"]
SLANG = {"chamba": ["trabajo"], "chambeo": ["trabajo"], "jale": ["trabajo"], "mascota": PETS, "mascotas": PETS, "animal": PETS, "animales": PETS, "cumple": ["cumpleanos"], "helado": ["nieve"], "nieve": ["helado"]}


ASKED_KEY = [  # «en qué trabajo?» busca la ocupación antes que «una entrevista de trabajo»
    (re.compile(r"\b(que|q|donde|quien|cual|como) (trabajo|chambeo)\b|\bmi (trabajo|chamba|jale)\b"), "ocupacion"),
    (re.compile(r"\b(que|q) estudio\b|\bmi carrera\b"), "estudios"),
    (re.compile(r"\b(donde|en (que|q) ciudad) vivo\b|\bmi ciudad\b"), "ciudad"),
    (re.compile(r"\bcomo me llamo\b|\bmi nombre\b"), "nombre"),
    (re.compile(r"\bmi cumple\w*|\bcuando cumplo\b"), "cumpleanos"),
]
ASKING = {"acuerdas", "recuerdas", "sabes", "cual", "cuales", "llama", "llamo", "dije", "conte", "platique", "era", "mis"}


def query_terms(texts: list[str]) -> list[str]:
    words = re.findall(r"[a-zñ]{3,}", fold(" ".join(texts)))
    words = [x for w in words for x in (w, *SLANG.get(w, []))]
    return list(dict.fromkeys(w for w in words if w not in STOP))[:24]


def said_recently(question: list[str], earlier: list[str]) -> list[str]:
    """Lo que contó hace un momento y aún no se ha guardado como recuerdo: la extracción corre después de contestar."""
    terms = {t[:5] for t in query_terms(question) if t not in ASKING and len(t) > 3}
    hits = [m for m in earlier if "?" not in m and terms & {w[:5] for w in re.findall(r"[a-zñ]{4,}", fold(m))}]
    return [m[:120] for m in reversed(hits)][:2]


@dataclass
class Recalled:
    memory: Memory
    score: float
    follow_up: bool
    matched: bool = False  # coincide con las palabras de la pregunta, no es solo un dato importante


async def recall(
    db: AsyncSession, *, user_id: uuid.UUID, character_id: uuid.UUID, texts: list[str], now: datetime, top_k: int, own_only: bool = False
) -> list[Recalled]:
    """`own_only`: la persona pregunta por algo SUYO, así que lo que el personaje contó de sí mismo no compite."""
    owner = [Memory.user_id == user_id, Memory.character_id == character_id]
    if own_only:
        owner.append(Memory.source != "character_said")
    terms = [t for t in query_terms(texts) if not (own_only and t in ASKING)]
    key = next((k for p, k in ASKED_KEY if p.search(fold(" ".join(texts)))), None) if own_only else None
    rank = func.ts_rank(Memory.search, func.to_tsquery("spanish", " | ".join(terms))) if terms else None
    rows: dict[uuid.UUID, tuple[Memory, float]] = {}
    if rank is not None:
        for m, r in await db.execute(
            select(Memory, rank).where(*owner, Memory.search.op("@@")(func.to_tsquery("spanish", " | ".join(terms)))).order_by(rank.desc()).limit(20)
        ):
            rows[m.id] = (m, float(r))
    # Datos estables importantes y acontecimientos cercanos en el tiempo, aunque no coincidan en palabras.
    extra = await db.scalars(
        select(Memory)
        .where(
            *owner,
            or_(
                Memory.key == key if key else false(),
                (Memory.type == "semantic") & (Memory.importance >= (0.0 if own_only else 0.7)),
                Memory.event_at.between(now - timedelta(days=4), now + timedelta(days=4)),
            ),
        )
        .order_by(Memory.updated_at.desc())
        .limit(20)
    )
    for m in extra:
        rows.setdefault(m.id, (m, 0.0))
    best_rank = max((r for _, r in rows.values()), default=0.0) or 1.0
    out = []
    for m, r in rows.values():
        age_d = max(0.0, (now - m.updated_at).total_seconds() / 86400)
        follow = bool(m.event_at and not m.resolved and m.source != "character_said" and timedelta(hours=1) < now - m.event_at < timedelta(days=4))
        score = 0.55 * (r / best_rank) + 0.25 * m.importance + 0.20 * 0.5 ** (age_d / 30) + (0.6 if follow else 0)
        exact = key is not None and m.key == key
        out.append(Recalled(m, round(score + (1.0 if exact else 0), 4), follow, matched=r > 0 or exact))
    out.sort(key=lambda x: x.score, reverse=True)
    # En conversaciones largas el personaje habla mucho de sí mismo (30 de 49 recuerdos a los 500 turnos) y desplazaba los datos de la persona.
    said = [x for x in out if x.memory.source == "character_said"][MAX_CHARACTER_SAID:]
    return [x for x in out if x not in said][:top_k]


def render(r: Recalled, tz: ZoneInfo, now: datetime) -> str:
    m, local = r.memory, now.astimezone(tz)
    who = "Tú le contaste" if m.source == "character_said" else "La otra persona"
    when = f" [{'fue' if m.event_at < now else 'es'} {day_label(m.event_at, local)}]" if m.event_at else ""
    doubt = " (no lo confirmó: no lo des por hecho)" if m.certainty == "inferred" else ""
    # La cita evita que un resumen impreciso («latoso» → «ladrador») se convierta en un hecho.
    quote = f" (dijo: «{m.evidence[:90]}»)" if m.source == "user_said" and m.evidence else ""
    return f"{who}: {m.content}{when}{quote}{doubt}"


async def mark_followed_up(db: AsyncSession, ids: list[uuid.UUID]) -> None:
    if not ids:
        return
    await db.execute(update(Memory).where(Memory.id.in_(ids)).values(resolved=True))
    await db.execute(
        update(PendingInitiative)
        .where(PendingInitiative.memory_id.in_(ids), PendingInitiative.status == "pending", PendingInitiative.source == "memory")
        .values(status="cancelled", status_reason="ya se retomó en la conversación")
    )


async def mark_used(db: AsyncSession, ids: list[uuid.UUID], now: datetime) -> None:
    if ids:
        await db.execute(update(Memory).where(Memory.id.in_(ids)).values(last_used_at=now))
