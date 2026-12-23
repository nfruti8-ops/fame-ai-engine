"""Entrega de burbujas: cada una es un mensaje con ID, estado y hora propios. Sin sleeps: se avanza lo vencido."""

import uuid
from datetime import timedelta

from sqlalchemy import or_, select

from fame import clock
from fame.conversation import events, jobs
from fame.conversation.orchestrator import message_payload
from fame.db.base import session
from fame.db.models import Character, Conversation, Message, MessageDeliveryJob
from fame.life import engine as life
from fame.timing.engine import idle_phase

DUE = lambda now: or_(  # noqa: E731
    (MessageDeliveryJob.status == "pending") & (MessageDeliveryJob.typing_at <= now),
    (MessageDeliveryJob.status == "typing") & (MessageDeliveryJob.deliver_at <= now),
)


async def due_conversations(limit: int = 100) -> list[uuid.UUID]:
    async with session() as db:
        return list(await db.scalars(select(MessageDeliveryJob.conversation_id).where(DUE(clock.now())).distinct().limit(limit)))


async def advance(conversation_id: uuid.UUID) -> int:
    """Procesa las transiciones vencidas de UNA conversación, en orden y bajo su bloqueo."""
    out: list[tuple[str, dict]] = []
    sent = 0
    async with session() as db:
        conv = await db.scalar(select(Conversation).where(Conversation.id == conversation_id).with_for_update(skip_locked=True))
        if conv is None:
            return 0
        now = clock.now()
        pending = list(
            await db.scalars(
                select(MessageDeliveryJob)
                .where(MessageDeliveryJob.conversation_id == conv.id, MessageDeliveryJob.status.in_(["pending", "typing"]))
                .order_by(MessageDeliveryJob.typing_at, MessageDeliveryJob.position)
                .with_for_update()
            )
        )
        for i, j in enumerate(pending):
            msg = await db.get(Message, j.message_id)
            assert msg is not None
            if j.status == "pending" and j.typing_at <= now:
                j.status = msg.status = "typing"
                conv.phase = "TYPING"
                out.append(("character.state", {"phase": "TYPING"}))
            if j.status != "typing" or j.deliver_at > now:
                break  # nunca se adelanta una burbuja posterior
            conv.last_seq += 1
            msg.seq, msg.status, msg.sent_at = conv.last_seq, "sent", now
            j.status = "sent"
            conv.last_character_message_at = conv.updated_at = now
            sent += 1
            out += [("character.state", {"phase": "SENDING"}), ("message.created", message_payload(msg))]
            if i == len(pending) - 1:
                character = await db.get(Character, conv.character_id)
                assert character
                state = await life.get_state(db, character, now)
                conv.phase = idle_phase(state.availability)
                out.append(("character.state", {"phase": conv.phase}))
                if j.timing.get("continue") and j.turn_version == conv.turn_version:
                    await jobs.enqueue(
                        db,
                        "turn.generate",
                        conversation_id=conv.id,
                        run_at=now + timedelta(seconds=2),
                        priority=2,
                        payload={
                            "version": conv.turn_version,
                            "trigger": "continuation",
                            "note": "Dejaste algo a medias. Remátalo tú en un solo mensaje breve, sin esperar respuesta.",
                        },
                        dedupe_key=f"turn:{conv.id}:{conv.turn_version}:cont",
                    )
    await events.publish(conversation_id, out)
    return sent
