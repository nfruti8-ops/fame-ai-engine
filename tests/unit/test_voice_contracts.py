"""Los contratos de voz son ejecutables: una transcripción entra por el mismo núcleo y la misma memoria."""

import uuid
from datetime import UTC, datetime

import pytest
from pydantic import ValidationError

from fame.conversation.orchestrator import orchestrator
from fame.personality.profile import character_uuid
from fame.voice_contracts import (
    AudioTranscriptInput,
    CharacterVoiceProfile,
    ConversationOutput,
    ConversationSession,
    LiveSessionContext,
    OutputSegment,
    TurnManager,
    VoiceResponseRequest,
)

T = datetime(2026, 1, 1, tzinfo=UTC)


def _audio(cid, uid, final=True, text="mañana te cuento lo que pasó"):
    return AudioTranscriptInput(conversation_id=cid, user_id=uid, segment_id=uuid.uuid4().hex, transcript=text, is_final=final, confidence=0.9, started_at=T, ended_at=T)


def test_partials_never_become_turns():
    with pytest.raises(ValueError):
        _audio(uuid.uuid4(), uuid.uuid4(), final=False).to_conversation_input()


def test_contracts_are_strict_and_serializable():
    out = ConversationOutput(conversation_id=uuid.uuid4(), generation_id=uuid.uuid4(), turn_version=1, segments=[OutputSegment(message_id=uuid.uuid4(), text="hola", style="casual", position=0)])
    req = VoiceResponseRequest(output=out, voice=CharacterVoiceProfile(character_id=character_uuid("mia"), voice_id="mia-1"), mood="happy")
    assert VoiceResponseRequest.model_validate_json(req.model_dump_json()) == req
    s = ConversationSession(session_id=uuid.uuid4(), conversation_id=out.conversation_id, user_id=uuid.uuid4(), character_id=character_uuid("mia"), modality="call", started_at=T)
    assert LiveSessionContext(session=s, turn_version=1, phase="TYPING", relationship_stage="strangers", mood="calm").allow_barge_in
    with pytest.raises(ValidationError):
        CharacterVoiceProfile(character_id=uuid.uuid4(), voice_id="x", speaking_rate=9)
    with pytest.raises(ValidationError):
        ConversationSession(**s.model_dump(), memoria_aparte=True)


async def test_text_then_call_share_one_conversation(make_client, worker, llm):
    manager: TurnManager = orchestrator
    c = await make_client()
    cid = await c.chat()
    await c.talk(cid, "mañana te cuento lo que pasó")
    v = await manager.submit(_audio(uuid.UUID(cid), uuid.UUID(c.user_id), text="ya te marqué, te cuento").to_conversation_input())
    assert await manager.is_current(uuid.UUID(cid), v)
    await c.wait_reply(cid, 2)
    ms = await c.messages(cid)
    assert [m["modality"] for m in ms if m["role"] == "user"] == ["text", "call"]
    assert any("mañana te cuento" in m["content"] for m in llm.prompts[-1])
    await manager.interrupt(uuid.UUID(cid), "barge-in")
    assert not await manager.is_current(uuid.UUID(cid), v)
