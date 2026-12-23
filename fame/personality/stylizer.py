"""Ortografía de chat por personaje.

Un modelo pequeño pierde coherencia cuando debe abreviar y pensar a la vez. Por eso el modelo escribe palabras
completas y aquí se aplican, de forma determinista y sembrada, minúsculas, abreviaturas y puntuación relajada.
`expand` es la operación inversa: el historial que ve el modelo vuelve a tener palabras completas.
"""

import random
import re

from pydantic import BaseModel, ConfigDict, Field

ABBR = [
    (r"\bpor favor\b", "xfa"),
    (r"\btambién\b", "tmb"),
    (r"\bno te preocupes\b", "ntp"),
    (r"\bpor qué\b", "x q"),
    (r"\bporque\b", "pq"),
    (r"\bqué\b", "q"),
    (r"\bque\b", "q"),
    (r"\bpues\b", "ps"),
    (r"\bverdad\b", "vdd"),
]
BACK = [
    (r"\bxfa\b", "por favor"),
    (r"\btmb\b", "también"),
    (r"\bntp\b", "no te preocupes"),
    (r"\bx q\b", "por qué"),
    (r"\bpq\b", "porque"),
    (r"\bq\b", "que"),
    (r"\bps\b", "pues"),
    (r"\bvdd\b", "verdad"),
]


class Texting(BaseModel):
    model_config = ConfigDict(extra="forbid")
    lowercase: bool = False
    drop_opening: bool = False  # quita ¿ y ¡
    drop_final_period: bool = False
    abbreviate: float = Field(0.0, ge=0, le=1)
    elongate: float = Field(0.0, ge=0, le=1)


def _elongate(text: str, rng: random.Random) -> str:
    m = list(re.finditer(r"\b(no|ay|sí|si|hola|oye|wow|ya|tú|aw)\b", text, re.I))
    if not m:
        return text
    x = m[0]
    return text[: x.end()] + x.group(0)[-1] * rng.randint(1, 3) + text[x.end() :]


def stylize(text: str, t: Texting, informality: float, rng: random.Random, serious: bool) -> str:
    """`serious`: en temas delicados no se alarga ni se abrevia de más."""
    if t.lowercase and informality >= 0.4:
        words = text.split(" ")
        # Se respeta el énfasis en MAYÚSCULAS deliberado (palabras de 3+ letras).
        text = " ".join(w if len(w) > 2 and w.isupper() else w.lower() for w in words)
    if t.drop_opening:
        text = text.replace("¿", "").replace("¡", "")
    if t.drop_final_period and not text.endswith(".."):
        text = re.sub(r"\.$", "", text)
    p = t.abbreviate * min(1.0, informality * 1.2) * (0.4 if serious else 1.0)
    if p > 0:
        for pattern, short in ABBR:
            text = re.sub(pattern, lambda m, s=short: s if rng.random() < p else m.group(0), text)
    if t.elongate and not serious and rng.random() < t.elongate:
        text = _elongate(text, rng)
    return text.strip()


def expand(text: str) -> str:
    for pattern, full in BACK:
        text = re.sub(pattern, full, text)
    return text
