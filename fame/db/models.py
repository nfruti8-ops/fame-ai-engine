"""Esquema relacional. Todas las marcas de tiempo son UTC (timestamptz)."""

import uuid
from datetime import date, datetime
from typing import Any

from sqlalchemy import (
    Boolean,
    CheckConstraint,
    Computed,
    Date,
    DateTime,
    Float,
    ForeignKey,
    Index,
    Integer,
    String,
    Text,
    UniqueConstraint,
    text,
)
from sqlalchemy.dialects.postgresql import JSONB, TSVECTOR, UUID
from sqlalchemy.orm import DeclarativeBase, Mapped, mapped_column

from fame import clock


def _uuid() -> uuid.UUID:
    return uuid.uuid4()


class Base(DeclarativeBase):
    type_annotation_map = {
        datetime: DateTime(timezone=True),
        dict[str, Any]: JSONB,
        list[Any]: JSONB,
        uuid.UUID: UUID(as_uuid=True),
        str: Text,
        date: Date,
        float: Float,
    }


class PK:
    id: Mapped[uuid.UUID] = mapped_column(primary_key=True, default=_uuid)
    created_at: Mapped[datetime] = mapped_column(default=clock.now)


def fk(target: str, nullable: bool = False, index: bool = False, ondelete: str = "CASCADE"):
    return mapped_column(ForeignKey(target, ondelete=ondelete), nullable=nullable, index=index)


# ---------------------------------------------------------------- usuarios


class User(PK, Base):
    __tablename__ = "users"
    external_id: Mapped[str] = mapped_column(String(200), unique=True)
    display_name: Mapped[str] = mapped_column(String(60))
    timezone: Mapped[str] = mapped_column(String(64), default="America/Mexico_City")
    # Solo el servidor (identidad FAME verificada) puede escribir este campo.
    age_status: Mapped[str] = mapped_column(String(20), default="unknown")
    minor_signal: Mapped[bool] = mapped_column(Boolean, default=False)
    disabled: Mapped[bool] = mapped_column(Boolean, default=False)
    __table_args__ = (CheckConstraint("age_status in ('unknown','minor','adult_verified')", name="ck_users_age_status"),)


class AuthSession(PK, Base):
    __tablename__ = "auth_sessions"
    user_id: Mapped[uuid.UUID] = fk("users.id", index=True)
    token_hash: Mapped[str] = mapped_column(String(64), unique=True)
    kind: Mapped[str] = mapped_column(String(20))
    expires_at: Mapped[datetime]
    revoked_at: Mapped[datetime | None]


class UserPreference(Base):
    __tablename__ = "user_preferences"
    user_id: Mapped[uuid.UUID] = mapped_column(ForeignKey("users.id", ondelete="CASCADE"), primary_key=True)
    data: Mapped[dict[str, Any]] = mapped_column(default=dict)
    updated_at: Mapped[datetime] = mapped_column(default=clock.now, onupdate=clock.now)


# ---------------------------------------------------------------- personajes


class Character(PK, Base):
    __tablename__ = "characters"
    slug: Mapped[str] = mapped_column(String(40), unique=True)
    name: Mapped[str] = mapped_column(String(60))
    age: Mapped[int] = mapped_column(Integer)
    timezone: Mapped[str] = mapped_column(String(64))
    active: Mapped[bool] = mapped_column(Boolean, default=True)
    last_simulated_at: Mapped[datetime | None]
    __table_args__ = (CheckConstraint("age >= 18", name="ck_characters_adult"),)


class CharacterPersonality(PK, Base):
    """Identidad versionada: cada cambio del YAML crea una versión nueva, nunca reescribe la anterior."""

    __tablename__ = "character_personalities"
    character_id: Mapped[uuid.UUID] = fk("characters.id")
    version: Mapped[int] = mapped_column(Integer)
    content_hash: Mapped[str] = mapped_column(String(64))
    is_current: Mapped[bool] = mapped_column(Boolean, default=True)
    profile: Mapped[dict[str, Any]]
    __table_args__ = (
        UniqueConstraint("character_id", "version"),
        Index("uq_personality_current", "character_id", unique=True, postgresql_where=text("is_current")),
    )


class CharacterSchedule(PK, Base):
    __tablename__ = "character_schedules"
    character_id: Mapped[uuid.UUID] = fk("characters.id", index=True)
    weekdays: Mapped[list[Any]]  # 0=lunes … 6=domingo (día en que EMPIEZA el bloque)
    start_min: Mapped[int] = mapped_column(Integer)
    end_min: Mapped[int] = mapped_column(Integer)  # si es <= start cruza medianoche
    activity: Mapped[str]
    kind: Mapped[str] = mapped_column(String(20))
    availability: Mapped[str] = mapped_column(String(20))
    __table_args__ = (
        CheckConstraint("start_min between 0 and 1439 and end_min between 0 and 1440", name="ck_schedule_min"),
        CheckConstraint("availability in ('available','busy','sleeping','offline')", name="ck_schedule_avail"),
    )


class CharacterWorldEvent(PK, Base):
    """Vida canónica del personaje: lo que NO está aquí no ocurrió."""

    __tablename__ = "character_world_events"
    character_id: Mapped[uuid.UUID] = fk("characters.id")
    event_key: Mapped[str] = mapped_column(String(80))
    local_date: Mapped[date]
    starts_at: Mapped[datetime]
    ends_at: Mapped[datetime]
    title: Mapped[str]
    outcome: Mapped[str]
    kind: Mapped[str] = mapped_column(String(20))
    availability: Mapped[str] = mapped_column(String(20), default="busy")
    status: Mapped[str] = mapped_column(String(20), default="planned")
    shareable: Mapped[bool] = mapped_column(Boolean, default=True)
    with_character: Mapped[str | None] = mapped_column(String(40))
    __table_args__ = (
        UniqueConstraint("character_id", "local_date", "event_key"),
        Index("ix_world_events_time", "character_id", "starts_at"),
        CheckConstraint("ends_at > starts_at", name="ck_world_event_range"),
        CheckConstraint("status in ('planned','ongoing','done','cancelled')", name="ck_world_event_status"),
    )


class SimulationEvent(PK, Base):
    """Bitácora de lo que hizo el simulador (generación y transiciones)."""

    __tablename__ = "simulation_events"
    character_id: Mapped[uuid.UUID] = fk("characters.id", index=True)
    world_event_id: Mapped[uuid.UUID | None] = fk("character_world_events.id", nullable=True)
    kind: Mapped[str] = mapped_column(String(40))
    detail: Mapped[dict[str, Any]] = mapped_column(default=dict)


# ---------------------------------------------------------------- conversaciones


class Conversation(PK, Base):
    __tablename__ = "conversations"
    user_id: Mapped[uuid.UUID] = fk("users.id")
    character_id: Mapped[uuid.UUID] = fk("characters.id")
    phase: Mapped[str] = mapped_column(String(24), default="AVAILABLE")
    turn_version: Mapped[int] = mapped_column(Integer, default=0)
    last_seq: Mapped[int] = mapped_column(Integer, default=0)
    history_floor_seq: Mapped[int] = mapped_column(Integer, default=0)
    memory_cursor_seq: Mapped[int] = mapped_column(Integer, default=0)
    updated_at: Mapped[datetime] = mapped_column(default=clock.now)
    last_user_message_at: Mapped[datetime | None]
    last_character_message_at: Mapped[datetime | None]
    unanswered_initiatives: Mapped[int] = mapped_column(Integer, default=0)
    __table_args__ = (UniqueConstraint("user_id", "character_id"),)


class Message(PK, Base):
    __tablename__ = "messages"
    conversation_id: Mapped[uuid.UUID] = fk("conversations.id")
    seq: Mapped[int | None] = mapped_column(Integer)  # se asigna al enviarse: el orden es el visible
    role: Mapped[str] = mapped_column(String(12))
    text: Mapped[str]
    style: Mapped[str | None] = mapped_column(String(24))
    status: Mapped[str] = mapped_column(String(12))
    modality: Mapped[str] = mapped_column(String(12), default="text")
    client_message_id: Mapped[str | None] = mapped_column(String(80))
    generation_id: Mapped[uuid.UUID | None] = fk("generation_metrics.id", nullable=True, ondelete="SET NULL")
    trigger: Mapped[str] = mapped_column(String(20), default="reply")
    sent_at: Mapped[datetime | None]
    read_at: Mapped[datetime | None]
    __table_args__ = (
        UniqueConstraint("conversation_id", "seq"),
        UniqueConstraint("conversation_id", "client_message_id"),
        CheckConstraint("role in ('user','character')", name="ck_messages_role"),
        CheckConstraint("status in ('received','read','scheduled','typing','sent','cancelled')", name="ck_messages_status"),
        CheckConstraint("(status in ('received','read','sent')) = (seq is not null)", name="ck_messages_seq"),
    )


class MessageDeliveryJob(PK, Base):
    __tablename__ = "message_delivery_jobs"
    message_id: Mapped[uuid.UUID] = mapped_column(ForeignKey("messages.id", ondelete="CASCADE"), unique=True)
    conversation_id: Mapped[uuid.UUID] = fk("conversations.id", index=True)
    generation_id: Mapped[uuid.UUID]
    turn_version: Mapped[int] = mapped_column(Integer)
    position: Mapped[int] = mapped_column(Integer)
    typing_at: Mapped[datetime]
    deliver_at: Mapped[datetime]
    status: Mapped[str] = mapped_column(String(12), default="pending")
    cancel_reason: Mapped[str | None] = mapped_column(String(40))
    timing: Mapped[dict[str, Any]] = mapped_column(default=dict)
    __table_args__ = (
        UniqueConstraint("generation_id", "position"),
        Index("ix_delivery_due", "typing_at", postgresql_where=text("status in ('pending','typing')")),
    )


class Job(PK, Base):
    """Cola persistente genérica (lectura, generación, memoria, resumen, iniciativa, purga)."""

    __tablename__ = "jobs"
    kind: Mapped[str] = mapped_column(String(30))
    conversation_id: Mapped[uuid.UUID | None] = fk("conversations.id", nullable=True, index=True)
    payload: Mapped[dict[str, Any]] = mapped_column(default=dict)
    run_at: Mapped[datetime]
    priority: Mapped[int] = mapped_column(Integer, default=5)
    status: Mapped[str] = mapped_column(String(12), default="pending")
    attempts: Mapped[int] = mapped_column(Integer, default=0)
    lease_until: Mapped[datetime | None]
    dedupe_key: Mapped[str | None] = mapped_column(String(160))
    last_error: Mapped[str | None]
    finished_at: Mapped[datetime | None]
    __table_args__ = (
        Index("ix_jobs_due", "priority", "run_at", postgresql_where=text("status = 'pending'")),
        Index(
            "uq_jobs_dedupe",
            "dedupe_key",
            unique=True,
            postgresql_where=text("status in ('pending','running') and dedupe_key is not null"),
        ),
    )


class ConversationSummary(PK, Base):
    __tablename__ = "conversation_summaries"
    conversation_id: Mapped[uuid.UUID] = fk("conversations.id")
    from_seq: Mapped[int] = mapped_column(Integer)
    to_seq: Mapped[int] = mapped_column(Integer)
    summary: Mapped[str]
    __table_args__ = (UniqueConstraint("conversation_id", "to_seq"),)


# ---------------------------------------------------------------- memoria


class Memory(PK, Base):
    __tablename__ = "memories"
    user_id: Mapped[uuid.UUID] = fk("users.id")
    character_id: Mapped[uuid.UUID] = fk("characters.id")
    type: Mapped[str] = mapped_column(String(16))
    key: Mapped[str | None] = mapped_column(String(40))
    content: Mapped[str]
    evidence: Mapped[str]
    certainty: Mapped[str] = mapped_column(String(12))
    source: Mapped[str] = mapped_column(String(20))
    source_message_id: Mapped[uuid.UUID | None] = fk("messages.id", nullable=True, ondelete="SET NULL")
    importance: Mapped[float] = mapped_column(Float, default=0.5)
    event_at: Mapped[datetime | None]
    resolved: Mapped[bool] = mapped_column(Boolean, default=False)
    updated_at: Mapped[datetime] = mapped_column(default=clock.now)
    last_used_at: Mapped[datetime | None]
    search: Mapped[Any] = mapped_column(TSVECTOR, Computed("to_tsvector('spanish'::regconfig, fame_unaccent(content))", persisted=True))
    __table_args__ = (
        CheckConstraint("type in ('episodic','semantic','narrative')", name="ck_memories_type"),
        CheckConstraint("certainty in ('confirmed','inferred')", name="ck_memories_certainty"),
        Index("ix_memories_owner", "user_id", "character_id", "updated_at"),
        Index("ix_memories_search", "search", postgresql_using="gin"),
        Index(
            "uq_memories_semantic_key",
            "user_id",
            "character_id",
            "key",
            unique=True,
            postgresql_where=text("type = 'semantic' and key is not null"),
        ),
    )


class MemoryRevision(PK, Base):
    __tablename__ = "memory_revisions"
    memory_id: Mapped[uuid.UUID] = fk("memories.id", index=True)
    action: Mapped[str] = mapped_column(String(16))
    actor: Mapped[str] = mapped_column(String(16))
    previous: Mapped[dict[str, Any] | None] = mapped_column(JSONB)
    current: Mapped[dict[str, Any]]


# ---------------------------------------------------------------- relación y emoción


class RelationshipState(PK, Base):
    __tablename__ = "relationship_states"
    user_id: Mapped[uuid.UUID] = fk("users.id")
    character_id: Mapped[uuid.UUID] = fk("characters.id")
    trust: Mapped[float] = mapped_column(Float, default=0.0)
    affinity: Mapped[float] = mapped_column(Float, default=0.0)
    familiarity: Mapped[float] = mapped_column(Float, default=0.0)
    romance: Mapped[float] = mapped_column(Float, default=0.0)
    romance_status: Mapped[str] = mapped_column(String(16), default="none")
    stage: Mapped[str] = mapped_column(String(24), default="strangers")
    active_days: Mapped[int] = mapped_column(Integer, default=0)
    last_active_date: Mapped[date | None]
    updated_at: Mapped[datetime] = mapped_column(default=clock.now, onupdate=clock.now)
    __table_args__ = (
        UniqueConstraint("user_id", "character_id"),
        CheckConstraint(
            "trust between 0 and 1 and affinity between 0 and 1 and familiarity between 0 and 1 and romance between 0 and 1",
            name="ck_relationship_range",
        ),
        CheckConstraint("romance_status in ('none','interest','partners','declined')", name="ck_relationship_romance"),
    )


class RelationshipEvent(PK, Base):
    """Libro contable de la relación: sumar los deltas reproduce el estado."""

    __tablename__ = "relationship_events"
    relationship_id: Mapped[uuid.UUID] = fk("relationship_states.id")
    kind: Mapped[str] = mapped_column(String(40))
    deltas: Mapped[dict[str, Any]]
    reason: Mapped[str]
    rules_version: Mapped[str] = mapped_column(String(20))
    local_date: Mapped[date]
    source_message_id: Mapped[uuid.UUID | None] = fk("messages.id", nullable=True, ondelete="SET NULL")
    __table_args__ = (Index("ix_relationship_events_rel", "relationship_id", "created_at"),)


class CharacterEmotionalState(PK, Base):
    __tablename__ = "character_emotional_states"
    user_id: Mapped[uuid.UUID] = fk("users.id")
    character_id: Mapped[uuid.UUID] = fk("characters.id")
    mood: Mapped[str] = mapped_column(String(20), default="calm")
    valence: Mapped[float] = mapped_column(Float, default=0.6)
    energy: Mapped[float] = mapped_column(Float, default=0.6)
    curiosity: Mapped[float] = mapped_column(Float, default=0.6)
    social_interest: Mapped[float] = mapped_column(Float, default=0.6)
    stress: Mapped[float] = mapped_column(Float, default=0.15)
    updated_at: Mapped[datetime] = mapped_column(default=clock.now)
    __table_args__ = (UniqueConstraint("user_id", "character_id"),)


# ---------------------------------------------------------------- configuración e iniciativa


class CharacterConfiguration(PK, Base):
    __tablename__ = "character_configurations"
    user_id: Mapped[uuid.UUID] = fk("users.id")
    character_id: Mapped[uuid.UUID] = fk("characters.id")
    data: Mapped[dict[str, Any]] = mapped_column(default=dict)
    updated_at: Mapped[datetime] = mapped_column(default=clock.now, onupdate=clock.now)
    __table_args__ = (UniqueConstraint("user_id", "character_id"),)


class PendingInitiative(PK, Base):
    __tablename__ = "pending_initiatives"
    user_id: Mapped[uuid.UUID] = fk("users.id")
    character_id: Mapped[uuid.UUID] = fk("characters.id")
    conversation_id: Mapped[uuid.UUID] = fk("conversations.id")
    source: Mapped[str] = mapped_column(String(24))
    dedupe_key: Mapped[str] = mapped_column(String(160))
    priority: Mapped[int] = mapped_column(Integer, default=5)
    due_at: Mapped[datetime]
    expires_at: Mapped[datetime]
    brief: Mapped[str]
    memory_id: Mapped[uuid.UUID | None] = fk("memories.id", nullable=True)
    world_event_id: Mapped[uuid.UUID | None] = fk("character_world_events.id", nullable=True)
    status: Mapped[str] = mapped_column(String(12), default="pending")
    status_reason: Mapped[str | None] = mapped_column(String(60))
    sent_at: Mapped[datetime | None]
    __table_args__ = (
        UniqueConstraint("conversation_id", "dedupe_key"),
        Index("ix_initiatives_due", "due_at", postgresql_where=text("status = 'pending'")),
    )


# ---------------------------------------------------------------- operación


class AuditEvent(PK, Base):
    """Sin contenido de conversaciones: solo quién hizo qué y sobre qué recurso."""

    __tablename__ = "audit_events"
    user_id: Mapped[uuid.UUID | None] = fk("users.id", nullable=True, index=True, ondelete="SET NULL")
    action: Mapped[str] = mapped_column(String(60))
    resource: Mapped[str | None] = mapped_column(String(120))
    detail: Mapped[dict[str, Any]] = mapped_column(default=dict)


class ModelVersion(PK, Base):
    __tablename__ = "model_versions"
    model: Mapped[str] = mapped_column(String(120))
    revision: Mapped[str] = mapped_column(String(80))
    prompt_version: Mapped[str] = mapped_column(String(20))
    rules_version: Mapped[str] = mapped_column(String(20))
    __table_args__ = (UniqueConstraint("model", "revision", "prompt_version", "rules_version"),)


class GenerationMetric(PK, Base):
    __tablename__ = "generation_metrics"
    conversation_id: Mapped[uuid.UUID | None] = fk("conversations.id", nullable=True, index=True)
    model_version_id: Mapped[uuid.UUID | None] = fk("model_versions.id", nullable=True, ondelete="SET NULL")
    purpose: Mapped[str] = mapped_column(String(20))
    status: Mapped[str] = mapped_column(String(20))
    turn_version: Mapped[int | None] = mapped_column(Integer)
    ttft_ms: Mapped[float | None]
    total_ms: Mapped[float | None]
    queue_ms: Mapped[float | None]
    memory_ms: Mapped[float | None]
    prompt_tokens: Mapped[int | None] = mapped_column(Integer)
    cached_tokens: Mapped[int | None] = mapped_column(Integer)
    completion_tokens: Mapped[int | None] = mapped_column(Integer)
    tokens_per_s: Mapped[float | None]
    attempts: Mapped[int] = mapped_column(Integer, default=1)
    detail: Mapped[dict[str, Any]] = mapped_column(default=dict)
    __table_args__ = (Index("ix_generation_metrics_created", "created_at"),)
