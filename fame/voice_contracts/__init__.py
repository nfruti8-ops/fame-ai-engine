"""Contratos internos para voz futura. NO hay audio en esta fase: solo tipos y el adaptador que demuestra
que una transcripción entra por el mismo orquestador (misma memoria, relación e identidad) que el texto.
"""

import uuid
from datetime import datetime
from typing import Literal, Protocol

from pydantic import BaseModel, ConfigDict, Field

Modality = Literal["text", "voice_note", "call"]


class Contract(BaseModel):
    model_config = ConfigDict(extra="forbid", frozen=True)


class ConversationInput(Contract):
    """Única puerta de entrada al núcleo, sea cual sea la modalidad."""

    conversation_id: uuid.UUID
    user_id: uuid.UUID
    client_message_id: str = Field(min_length=8, max_length=80)
    text: str = Field(min_length=1)
    modality: Modality = "text"
    language: str | None = None


class AudioTranscriptInput(Contract):
    """Salida de un STT futuro. `is_final=False` son parciales: sirven para turnos, nunca se persisten."""

    conversation_id: uuid.UUID
    user_id: uuid.UUID
    segment_id: str = Field(min_length=8, max_length=80)
    transcript: str
    is_final: bool
    confidence: float = Field(ge=0, le=1)
    started_at: datetime
    ended_at: datetime
    modality: Literal["voice_note", "call"] = "call"
    language: str | None = None

    def to_conversation_input(self) -> ConversationInput:
        if not self.is_final:
            raise ValueError("una transcripción parcial no puede convertirse en turno")
        return ConversationInput(
            conversation_id=self.conversation_id,
            user_id=self.user_id,
            client_message_id=self.segment_id,
            text=self.transcript,
            modality=self.modality,
            language=self.language,
        )


class OutputSegment(Contract):
    message_id: uuid.UUID
    text: str
    style: str
    position: int = Field(ge=0)


class ConversationOutput(Contract):
    conversation_id: uuid.UUID
    generation_id: uuid.UUID
    turn_version: int
    segments: list[OutputSegment] = Field(min_length=1)
    should_continue: bool = False


class CharacterVoiceProfile(Contract):
    character_id: uuid.UUID
    voice_id: str
    language: str = "es-MX"
    speaking_rate: float = Field(1.0, ge=0.5, le=2)
    pitch_semitones: float = Field(0.0, ge=-12, le=12)
    expressiveness: float = Field(0.5, ge=0, le=1)
    provider: str | None = None  # se decidirá al integrar TTS


class VoiceResponseRequest(Contract):
    output: ConversationOutput
    voice: CharacterVoiceProfile
    mood: str
    format: Literal["pcm16", "opus"] = "opus"
    sample_rate: Literal[16000, 24000, 48000] = 24000
    streaming: bool = True


class ConversationSession(Contract):
    session_id: uuid.UUID
    conversation_id: uuid.UUID  # el MISMO del chat: no existe memoria por modalidad
    user_id: uuid.UUID
    character_id: uuid.UUID
    modality: Modality
    started_at: datetime
    ended_at: datetime | None = None


class LiveSessionContext(Contract):
    session: ConversationSession
    turn_version: int
    phase: str
    recalled_memories: list[str] = []
    relationship_stage: str
    mood: str
    max_response_seconds: float = Field(12, gt=0, le=60)
    allow_barge_in: bool = True


class TurnManager(Protocol):
    """Control de turnos. En texto lo cumple el orquestador; en llamada lo hará un gestor con VAD."""

    async def submit(self, item: ConversationInput) -> int:
        """Registra un turno y devuelve su turn_version."""
        ...

    async def interrupt(self, conversation_id: uuid.UUID, reason: str) -> int:
        """Cancela lo pendiente (barge-in) y devuelve cuántos segmentos se cancelaron."""
        ...

    async def is_current(self, conversation_id: uuid.UUID, turn_version: int) -> bool: ...
