"""Configuración (futura FAME PRO). Valores con límites; nada aquí puede desactivar seguridad ni consentimiento."""

import uuid
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field, field_validator
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from fame.config import get_settings
from fame.db.models import CharacterConfiguration, UserPreference
from fame.personality.profile import Profile

U = Field(default=None, ge=0, le=1)


class Model(BaseModel):
    model_config = ConfigDict(extra="forbid")


class QuietHours(Model):
    start: str = Field(default="22:30", pattern=r"^([01]\d|2[0-3]):[0-5]\d$")
    end: str = Field(default="08:30", pattern=r"^([01]\d|2[0-3]):[0-5]\d$")


class UserSettings(Model):
    """Preferencias globales de la persona."""

    pace: Literal["instant", "fast", "normal", "realistic"] | None = None
    read_speed: float = Field(1.0, ge=0.25, le=4)
    typing_speed: float = Field(1.0, ge=0.25, le=4)
    initiative_enabled: bool = False  # consentimiento explícito: apagado por defecto
    initiative_paused: bool = False
    initiative_max_per_day: int = Field(2, ge=0, le=6)
    quiet_hours: QuietHours = QuietHours()
    memory_enabled: bool = True
    memory_store_sensitive: bool = False
    romance_opt_in: bool = False
    adult_mode_opt_in: bool = False


class CharacterSettings(Model):
    """Ajustes por personaje. None = usar el valor propio del personaje."""

    emoji: float | None = U
    informality: float | None = U
    humor: float | None = U
    length: Literal["short", "medium", "long"] | None = None
    max_bubbles: int | None = Field(None, ge=1, le=4)
    initiative: float | None = U
    extra_interests: list[str] = Field(default=[], max_length=6)
    narrative_note: str = Field("", max_length=280)
    blocked: bool = False
    voice_id: str | None = Field(None, max_length=60, pattern=r"^[\w-]+$")  # reservado para voz futura

    @field_validator("extra_interests")
    @classmethod
    def _interests(cls, v: list[str]) -> list[str]:
        out = [x.strip() for x in v if x.strip()]
        if any(len(x) > 40 for x in out):
            raise ValueError("cada interés admite 40 caracteres")
        return out


async def user_settings(db: AsyncSession, user_id: uuid.UUID) -> UserSettings:
    row = await db.get(UserPreference, user_id)
    s = UserSettings.model_validate(row.data if row else {})
    if s.pace is None:
        s.pace = get_settings().default_pace
    return s


async def character_settings(db: AsyncSession, user_id: uuid.UUID, character_id: uuid.UUID) -> CharacterSettings:
    row = await db.scalar(
        select(CharacterConfiguration).where(CharacterConfiguration.user_id == user_id, CharacterConfiguration.character_id == character_id)
    )
    return CharacterSettings.model_validate(row.data if row else {})


def effective(profile: Profile, c: CharacterSettings) -> dict:
    v = profile.voice

    def pick(override, own):
        return own if override is None else override

    return {
        "emoji": pick(c.emoji, v.emoji),
        "informality": pick(c.informality, v.informality),
        "humor": pick(c.humor, 0.35 + 0.4 * profile.traits.extroversion),
        "length": pick(c.length, v.length),
        "max_bubbles": pick(c.max_bubbles, v.max_bubbles),
        "initiative": pick(c.initiative, profile.traits.initiative),
        "extra_interests": c.extra_interests,
        "narrative_note": c.narrative_note,
    }
