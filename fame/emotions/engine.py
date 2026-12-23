"""Estado emocional NARRATIVO. Son parámetros de actuación, no emociones reales.

Reglas: vuelve a la línea base con el tiempo, cada mensaje mueve poco (tope por turno) y el ánimo tiene
histéresis para no saltar de hostil a cariñoso por un solo mensaje amable.
"""

from dataclasses import dataclass, replace
from datetime import datetime

from fame.personality.profile import Baseline

HALF_LIFE_H = 8.0
MAX_STEP = 0.10
FIELDS = ("valence", "energy", "curiosity", "social_interest", "stress")

TONE_EFFECT: dict[str, dict[str, float]] = {
    "neutral": {},
    "friendly": {"valence": 0.03, "social_interest": 0.02},
    "playful": {"valence": 0.04, "energy": 0.03, "social_interest": 0.03},
    "affectionate": {"valence": 0.05, "social_interest": 0.03, "stress": -0.02},
    "sad": {"valence": -0.03, "energy": -0.03, "curiosity": 0.03},
    "anxious": {"stress": 0.03, "curiosity": 0.02},
    "angry": {"valence": -0.03, "stress": 0.04},
    "sarcastic": {"curiosity": 0.01},
    "hostile": {"valence": -0.10, "stress": 0.10, "social_interest": -0.08},
}
ACTIVITY_ENERGY = {"sleep": -0.35, "work": -0.08, "study": -0.08, "social": 0.08, "hobby": 0.05, "outing": 0.05}


@dataclass(frozen=True)
class Emotion:
    valence: float
    energy: float
    curiosity: float
    social_interest: float
    stress: float
    mood: str = "calm"


def _clamp(x: float) -> float:
    return round(min(1.0, max(0.0, x)), 4)


def baseline(b: Baseline) -> Emotion:
    e = Emotion(b.valence, b.energy, b.curiosity, b.social_interest, b.stress)
    return replace(e, mood=_label(e))


def drift(e: Emotion, b: Baseline, since: datetime, now: datetime) -> Emotion:
    hours = max(0.0, (now - since).total_seconds() / 3600)
    k = 0.5 ** (hours / HALF_LIFE_H)
    vals = {f: _clamp(getattr(b, f) + (getattr(e, f) - getattr(b, f)) * k) for f in FIELDS}
    out = Emotion(**vals, mood=e.mood)
    return replace(out, mood=next_mood(e.mood, out, steps=1 + int(hours // 2)))


def apply_tone(e: Emotion, tone: str, patience: float) -> Emotion:
    effect = TONE_EFFECT.get(tone, {})
    vals = {}
    for f in FIELDS:
        d = effect.get(f, 0.0)
        if tone in ("hostile", "angry"):
            d *= 1.3 - 0.6 * patience
        vals[f] = _clamp(getattr(e, f) + max(-MAX_STEP, min(MAX_STEP, d)))
    out = Emotion(**vals, mood=e.mood)
    return replace(out, mood=next_mood(e.mood, out))


def _label(e: Emotion) -> str:
    if e.valence < 0.3:
        return "upset"
    if e.valence < 0.45 or e.stress > 0.6:
        return "tense"
    if e.valence > 0.68:
        return "excited" if e.energy > 0.78 else "happy"
    return "calm"


_ORDER = ["upset", "tense", "calm", "happy", "excited"]


def next_mood(current: str, e: Emotion, steps: int = 1) -> str:
    """El ánimo avanza como mucho `steps` escalones hacia el que indican las variables."""
    target = _label(e)
    if current not in _ORDER:
        return target
    i, j = _ORDER.index(current), _ORDER.index(target)
    if j > i:  # para mejorar hace falta superar el umbral con margen, no rozarlo
        j = max(i, _ORDER.index(_label(replace(e, valence=max(0.0, e.valence - 0.07)))))
    return _ORDER[i + max(-steps, min(steps, j - i))]


def describe(e: Emotion, activity_kind: str) -> str:
    energy = _clamp(e.energy + ACTIVITY_ENERGY.get(activity_kind, 0.0))
    mood = {
        "upset": "con molestia y a la defensiva: contesta corto, sin cariño, y di qué te molestó si viene al caso",
        "tense": "con algo de tensión: menos bromas, respuestas más cortas",
        "calm": "en calma",
        "happy": "de buen humor",
        "excited": "con mucha energía y buen humor",
    }[e.mood]
    extra = []
    if energy < 0.3:
        extra.append("con sueño o cansancio")
    if e.curiosity > 0.75:
        extra.append("con curiosidad por lo que te cuenten")
    if e.social_interest < 0.35:
        extra.append("con pocas ganas de platicar largo")
    return "Ánimo: " + ", ".join([mood, *extra]) + "."
