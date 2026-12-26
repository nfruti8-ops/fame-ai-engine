"""Identidad persistente del personaje: esquema validado y carga versionada desde YAML."""

import hashlib
import json
import uuid
from pathlib import Path
from typing import Any, Literal
from zoneinfo import ZoneInfo

import yaml
from pydantic import BaseModel, ConfigDict, Field, field_validator
from sqlalchemy import delete, select, update
from sqlalchemy.ext.asyncio import AsyncSession

from fame.db.models import Character, CharacterPersonality, CharacterSchedule
from fame.personality.stylizer import Texting

Unit = Field(ge=0, le=1)
NAMESPACE = uuid.UUID("6f2b7c1e-50f1-4d0c-9d54-fa3e00000004")


class Strict(BaseModel):
    model_config = ConfigDict(extra="forbid")


class Traits(Strict):
    shyness: float = Unit
    extroversion: float = Unit
    patience: float = Unit
    curiosity: float = Unit
    initiative: float = Unit


class Example(Strict):
    user: str
    bubbles: list[str] = Field(min_length=1, max_length=7)


class Romance(Strict):
    open: bool
    min_trust: float = Field(ge=0.3, le=1)
    style: str
    # Solo los usa el servidor de prueba (apps/nube): ya son pareja desde el principio. El motor completo sigue pidiendo edad verificada y confianza.
    partner: bool = False
    jealousy: str = ""
    # Cómo es en lo íntimo, siempre sin describir nada gráfico. Solo se usa con personas adultas que lo activaron.
    intimacy: str = ""
    intimate_examples: list[Example] = []  # muestras de tono, insinuadas; solo viajan al modelo con el modo activo


class Voice(Strict):
    # Una línea que se le recuerda al modelo en cada turno: en pláticas largas la personalidad se va borrando.
    gist: str = ""
    summary: str
    emoji: float = Unit
    length: Literal["short", "medium", "long"]
    informality: float = Unit
    min_bubbles: int = Field(1, ge=1, le=4)  # quien escribe a pedacitos manda varios mensajes cortos, nunca uno largo
    max_bubbles: int = Field(ge=1, le=7)
    texting: Texting = Texting()
    favorite_emojis: list[str] = []
    avoid: list[str] = []
    examples: list[Example] = Field(min_length=3)


class TimingProfile(Strict):
    typing_cps: float = Field(gt=1, le=40)
    reading_cps: float = Field(gt=5, le=200)
    base_delay_s: float = Field(ge=0, le=300)


class Baseline(Strict):
    valence: float = Unit
    energy: float = Unit
    curiosity: float = Unit
    social_interest: float = Unit
    stress: float = Unit


class FictionalRelation(Strict):
    name: str
    kind: str
    slug: str | None = None


def _minutes(v: str) -> int:
    h, m = v.split(":")
    return int(h) * 60 + int(m)


class ScheduleBlock(Strict):
    days: list[int]
    start: str
    end: str
    activity: str
    kind: str
    availability: Literal["available", "busy", "sleeping", "offline"]

    @field_validator("days")
    @classmethod
    def _days(cls, v: list[int]) -> list[int]:
        if not v or any(d not in range(7) for d in v):
            raise ValueError("días fuera de 0..6")
        return v


class EventTemplate(Strict):
    key: str
    title: str
    outcome: str
    weekdays: list[int]
    start: str
    minutes: int = Field(gt=0, le=600)
    chance: float = Unit
    kind: str
    availability: Literal["available", "busy", "offline"] = "busy"
    with_: str | None = Field(default=None, alias="with")
    model_config = ConfigDict(extra="forbid", populate_by_name=True)


class Profile(Strict):
    slug: str = Field(pattern=r"^[a-z][a-z0-9_-]{1,39}$")
    name: str
    age: int = Field(ge=18, le=99)
    gender: str
    timezone: str
    city: str
    occupation: str
    bio: str
    history: str
    interests: list[str]
    likes: list[str]
    dislikes: list[str]
    traits: Traits
    humor: str
    boundaries: list[str]
    romance: Romance
    voice: Voice
    timing: TimingProfile
    baseline: Baseline
    relationships: list[FictionalRelation]
    schedule: list[ScheduleBlock]
    event_templates: list[EventTemplate]

    @field_validator("timezone")
    @classmethod
    def _tz(cls, v: str) -> str:
        ZoneInfo(v)
        return v

    def dump(self) -> dict[str, Any]:
        return self.model_dump(mode="json", by_alias=True)


def character_uuid(slug: str) -> uuid.UUID:
    """ID estable entre instalaciones: la app Android puede referirse a él sin consultarlo."""
    return uuid.uuid5(NAMESPACE, slug)


def load_yaml(path: Path) -> Profile:
    return Profile.model_validate(yaml.safe_load(path.read_text(encoding="utf-8")))


async def seed_characters(db: AsyncSession, directory: Path) -> list[str]:
    """Idempotente. Si el YAML cambió, publica una versión nueva de la personalidad."""
    changed = []
    for path in sorted(directory.glob("*.yaml")):  # noqa: ASYNC240 — solo al arrancar
        p = load_yaml(path)
        cid = character_uuid(p.slug)
        dump = p.dump()
        digest = hashlib.sha256(json.dumps(dump, sort_keys=True, ensure_ascii=False).encode()).hexdigest()
        char = await db.get(Character, cid)
        if char is None:
            char = Character(id=cid, slug=p.slug, name=p.name, age=p.age, timezone=p.timezone)
            db.add(char)
            await db.flush()
        current = await db.scalar(select(CharacterPersonality).where(CharacterPersonality.character_id == cid, CharacterPersonality.is_current))
        if current and current.content_hash == digest:
            continue
        char.name, char.age, char.timezone = p.name, p.age, p.timezone
        await db.execute(update(CharacterPersonality).where(CharacterPersonality.character_id == cid).values(is_current=False))
        db.add(
            CharacterPersonality(
                character_id=cid,
                version=(current.version + 1) if current else 1,
                content_hash=digest,
                profile=dump,
            )
        )
        await db.execute(delete(CharacterSchedule).where(CharacterSchedule.character_id == cid))
        for b in p.schedule:
            db.add(
                CharacterSchedule(
                    character_id=cid,
                    weekdays=b.days,
                    start_min=_minutes(b.start),
                    end_min=_minutes(b.end),
                    activity=b.activity,
                    kind=b.kind,
                    availability=b.availability,
                )
            )
        changed.append(p.slug)
    return changed


async def load_profile(db: AsyncSession, character_id: uuid.UUID) -> Profile:
    row = await db.scalar(select(CharacterPersonality).where(CharacterPersonality.character_id == character_id, CharacterPersonality.is_current))
    if row is None:
        raise LookupError(f"personaje sin personalidad: {character_id}")
    return Profile.model_validate(row.profile)
