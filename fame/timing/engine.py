"""Tiempos simulados. Funciones puras: aquí nunca se duerme ni se espera; solo se calculan instantes.

La latencia real de inferencia se ABONA a la simulada: si el modelo tardó más que la pausa planeada,
la primera burbuja sale de inmediato.
"""

import random
from dataclasses import dataclass
from datetime import datetime, timedelta

from fame.personality.profile import TimingProfile

# (factor, tope de espera antes de leer, tope por fase de escritura) en segundos
PACES = {
    "instant": (0.0, 0.0, 0.0),
    "fast": (0.25, 1.0, 1.5),
    "normal": (1.0, 45.0, 9.0),
    "realistic": (1.6, 8 * 3600.0, 20.0),
}
PHASES = ("OFFLINE_SIMULATED AVAILABLE BUSY MESSAGE_RECEIVED WAITING_TO_READ READING PREPARING_RESPONSE TYPING SENDING INTERRUPTED SLEEPING").split()


@dataclass(frozen=True)
class ReadPlan:
    wait_s: float
    reading_s: float
    reason: str


@dataclass(frozen=True)
class BubbleTiming:
    typing_at: datetime
    deliver_at: datetime
    typing_s: float
    gap_s: float


def idle_phase(availability: str) -> str:
    return {"available": "AVAILABLE", "busy": "BUSY", "sleeping": "SLEEPING", "offline": "OFFLINE_SIMULATED"}[availability]


def plan_read(
    *,
    text_len: int,
    profile: TimingProfile,
    availability: str,
    next_available_at: datetime,
    now: datetime,
    trust: float,
    in_conversation: bool,
    pace: str,
    read_speed: float,
    rng: random.Random,
) -> ReadPlan:
    factor, wait_cap, _ = PACES[pace]
    base = profile.base_delay_s * rng.uniform(0.6, 1.4) * (1.0 - 0.4 * trust)
    reason = "available"
    if in_conversation:  # ya están platicando: tiene el chat abierto
        base, reason = min(base, 1.5) * rng.uniform(0.5, 1.0), "in_conversation"
    elif availability == "busy":
        base, reason = base * 3 + rng.uniform(10, 40), "busy"
        if pace == "realistic":
            base = min((next_available_at - now).total_seconds(), rng.uniform(300, 2400))
    elif availability in ("sleeping", "offline"):
        reason = availability
        base = (next_available_at - now).total_seconds() if pace == "realistic" else base * 3 + rng.uniform(15, 40)
    wait = min(max(0.0, base * (factor if pace != "realistic" or reason in ("available", "in_conversation") else 1)), wait_cap)
    reading = min(0.4 + text_len / profile.reading_cps, 12.0) * factor / read_speed
    return ReadPlan(round(wait, 2), round(reading, 2), reason)


def plan_bubbles(
    *,
    texts: list[str],
    profile: TimingProfile,
    reading_done_at: datetime,
    now: datetime,
    energy: float,
    pace: str,
    typing_speed: float,
    rng: random.Random,
) -> list[BubbleTiming]:
    factor, _, typing_cap = PACES[pace]
    cps = profile.typing_cps * typing_speed * (0.8 + 0.4 * energy)
    out: list[BubbleTiming] = []
    cursor = reading_done_at + timedelta(seconds=rng.uniform(0.3, 1.2) * factor)
    for i, text in enumerate(texts):
        typing_s = min((0.5 + len(text) / cps) * rng.uniform(0.85, 1.2) * factor, typing_cap)
        gap = 0.0 if i == 0 else rng.uniform(0.35, 1.3) * factor
        typing_at = cursor + timedelta(seconds=gap)
        deliver = typing_at + timedelta(seconds=typing_s)
        if i == 0 and typing_at < now:
            # El tiempo ya gastado en inferencia cuenta como pensar/escribir.
            deliver = max(now, deliver)
            typing_at = min(now, deliver)
        out.append(BubbleTiming(typing_at, deliver, round(typing_s, 2), round(gap, 2)))
        cursor = deliver
    return out


def typing_progress(typing_at: datetime, deliver_at: datetime, now: datetime) -> float:
    total = (deliver_at - typing_at).total_seconds()
    return 1.0 if total <= 0 else min(1.0, max(0.0, (now - typing_at).total_seconds() / total))
