import uuid
from datetime import date, datetime
from typing import Any, Literal

from pydantic import BaseModel, ConfigDict, Field, field_validator


class In(BaseModel):
    model_config = ConfigDict(extra="forbid")


class DevSessionIn(In):
    username: str = Field(pattern=r"^[a-zA-Z0-9_.-]{3,40}$")
    display_name: str | None = Field(None, min_length=1, max_length=60)
    timezone: str = "America/Mexico_City"
    age_status: Literal["unknown", "minor", "adult_verified"] = "unknown"


class ExchangeIn(In):
    assertion: str = Field(max_length=4000)


class SessionOut(BaseModel):
    token: str
    token_type: str = "Bearer"
    expires_at: datetime
    user_id: uuid.UUID


class CharacterOut(BaseModel):
    id: uuid.UUID
    slug: str
    name: str
    age: int
    city: str
    occupation: str
    bio: str
    interests: list[str]
    is_ai: Literal[True] = True
    disclosure: str = "Personaje virtual de inteligencia artificial"


class CharacterDetail(CharacterOut):
    likes: list[str]
    dislikes: list[str]
    traits: dict[str, float]
    personality_version: int
    timezone: str
    presence: dict[str, Any]


class ConversationIn(In):
    character_id: uuid.UUID


class ConversationOut(BaseModel):
    id: uuid.UUID
    character_id: uuid.UUID
    phase: str
    created_at: datetime
    updated_at: datetime
    last_seq: int


class MessageIn(In):
    text: str = Field(min_length=1)
    client_message_id: str = Field(min_length=8, max_length=80, pattern=r"^[\w-]+$")

    @field_validator("text")
    @classmethod
    def _text(cls, v: str) -> str:
        v = v.replace("\x00", "").strip()
        if not v:
            raise ValueError("mensaje vacío")
        return v


class MessageOut(BaseModel):
    id: uuid.UUID
    seq: int | None
    role: str
    text: str
    status: str
    modality: str
    trigger: str
    sent_at: datetime | None
    client_message_id: str | None = None


class SendOut(BaseModel):
    message: MessageOut
    duplicate: bool
    interrupted: int
    notices: list[dict[str, Any]] = []


class MessagePage(BaseModel):
    items: list[MessageOut]
    next_before: int | None
    pending: list[dict[str, Any]] = []


class EventPage(BaseModel):
    events: list[dict[str, Any]]
    cursor: str


class RelationshipOut(BaseModel):
    character_id: uuid.UUID
    stage: str
    trust: float
    affinity: float
    familiarity: float
    romance: float
    romance_status: str
    active_days: int
    romance_available: bool
    mood: dict[str, Any]
    events: list[dict[str, Any]]


class MemoryOut(BaseModel):
    id: uuid.UUID
    type: str
    key: str | None
    content: str
    evidence: str
    certainty: str
    source: str
    importance: float
    event_at: datetime | None
    created_at: datetime
    updated_at: datetime
    revisions: list[dict[str, Any]] = []


class MemoryPatch(In):
    content: str = Field(min_length=3, max_length=200)


class ClockIn(In):
    hours: float = Field(gt=0, le=24 * 60)


class WorldEventOut(BaseModel):
    local_date: date
    starts_at: datetime
    ends_at: datetime
    title: str
    outcome: str | None
    status: str
    kind: str
    with_character: str | None
