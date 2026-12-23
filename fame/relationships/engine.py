"""Relación usuario–personaje. El modelo nunca escribe estos valores: solo propone una etiqueta de tono
de un enum cerrado, y estas reglas deciden cuánto vale. Cada cambio queda en `relationship_events`.
"""

import re
from dataclasses import dataclass
from datetime import date

from fame.personality.profile import Profile

RULES_VERSION = "rel-1.1"
DIMS = ("trust", "affinity", "familiarity", "romance")
DAILY_CAP = {"trust": 0.045, "affinity": 0.06, "familiarity": 0.06, "romance": 0.05}

STAGES = [
    "strangers",
    "acquaintances",
    "early_friendship",
    "trusted",
    "close_friends",
    "romantic_interest",
    "romantic_relationship",
    "adult_intimacy",
]
STAGE_LABEL = {
    "strangers": "apenas se conocen: sé amable pero sin confianzas ni confidencias",
    "acquaintances": "conocidos que se caen bien: ligero, sin apodos cariñosos",
    "early_friendship": "amistad que empieza: ya hay bromas propias",
    "trusted": "amigos de confianza: puedes contar cosas personales",
    "close_friends": "amistad cercana: mucha confianza y complicidad",
    "romantic_interest": "hay interés romántico mutuo, todavía sin nombre",
    "romantic_relationship": "son pareja dentro de la ficción: cariño y complicidad cotidiana",
    "adult_intimacy": "pareja con mucha intimidad emocional: ternura y cercanía, nunca descripciones sexuales explícitas",
}

TONE_DELTA: dict[str, dict[str, float]] = {
    "neutral": {"familiarity": 0.003},
    "friendly": {"trust": 0.004, "affinity": 0.006, "familiarity": 0.004},
    "playful": {"trust": 0.003, "affinity": 0.008, "familiarity": 0.004},
    "affectionate": {"trust": 0.004, "affinity": 0.008, "familiarity": 0.004},
    "sad": {"trust": 0.008, "familiarity": 0.005},
    "anxious": {"trust": 0.007, "familiarity": 0.005},
    "angry": {"familiarity": 0.003},
    "sarcastic": {"affinity": 0.002, "familiarity": 0.003},
    "hostile": {"trust": -0.05, "affinity": -0.06},
}

# (confianza, afinidad, familiaridad, días activos, recuerdos compartidos)
FRIEND_GATES = [
    ("close_friends", 0.60, 0.60, 0.50, 14, 6),
    ("trusted", 0.38, 0.35, 0.30, 7, 3),
    ("early_friendship", 0.16, 0.18, 0.12, 3, 1),
    ("acquaintances", 0.03, 0.04, 0.02, 1, 0),
]

PROPOSAL = re.compile(
    r"\b(quieres? (ser|andar)|(seamos|somos) novi|se(r|as) mi novi|and(amos|emos)\b.*\b(juntos|novios)|sal(gamos|ir) como (pareja|novios)|se mi novi)",
    re.I,
)
FLIRT = re.compile(
    r"\b(me gustas|me encantas|te quiero|te amo|(est[aá]s|eres) (muy |bien |s[uú]per )?(hermos|guap|bonit|precios)|me traes loc|un beso|besit)", re.I
)
BREAKUP = re.compile(r"\b(terminamos|ya no quiero (ser|andar)|hay que terminar|prefiero (que seamos|ser) amig)", re.I)


@dataclass
class Rel:
    trust: float = 0.0
    affinity: float = 0.0
    familiarity: float = 0.0
    romance: float = 0.0
    romance_status: str = "none"
    stage: str = "strangers"
    active_days: int = 0
    last_active_date: date | None = None


@dataclass
class Change:
    kind: str
    deltas: dict[str, float]
    reason: str


@dataclass
class RomancePolicy:
    """Permisos calculados por el servidor; el cliente no puede influir en `eligible`."""

    eligible: bool  # adulto verificado, sin señal de minoría de edad
    opted_in: bool
    adult_mode: bool = False

    @property
    def allowed(self) -> bool:
        return self.eligible and self.opted_in


def detect_signal(text: str) -> str:
    if BREAKUP.search(text):
        return "breakup"
    if PROPOSAL.search(text):
        return "proposal"
    if FLIRT.search(text):
        return "flirt"
    return "none"


def _apply(rel: Rel, deltas: dict[str, float], today_totals: dict[str, float]) -> dict[str, float]:
    applied = {}
    for dim, d in deltas.items():
        cur = getattr(rel, dim)
        if d > 0:
            d *= 1 - 0.6 * cur  # rendimientos decrecientes
            d = min(d, max(0.0, DAILY_CAP[dim] - today_totals.get(dim, 0.0)))
        new = min(1.0, max(0.0, cur + d))
        real = round(new - cur, 5)
        if real:
            setattr(rel, dim, round(cur + real, 5))
            applied[dim] = real
            if real > 0:
                today_totals[dim] = today_totals.get(dim, 0.0) + real
    return applied


def compute_stage(rel: Rel, shared_memories: int, policy: RomancePolicy) -> str:
    base = "strangers"
    for name, t, a, f, days, mems in FRIEND_GATES:
        if rel.trust >= t and rel.affinity >= a and rel.familiarity >= f and rel.active_days >= days and shared_memories >= mems:
            base = name
            break
    if not policy.allowed:  # sin elegibilidad no existe etapa romántica, aunque haya historial
        return base
    if rel.romance_status == "partners":
        if policy.adult_mode and rel.trust >= 0.7 and rel.active_days >= 21:
            return "adult_intimacy"
        return "romantic_relationship"
    if rel.romance_status == "interest":
        return "romantic_interest"
    return base


def decide_romance(rel: Rel, signal: str, profile: Profile, policy: RomancePolicy, mood: str) -> tuple[str | None, str | None]:
    """Devuelve (nuevo romance_status | None, instrucción para el personaje | None).

    El personaje puede decir que no. Tener puntos no equivale a consentimiento.
    """
    if signal == "none":
        return None, None
    if signal == "breakup":
        if rel.romance_status in ("partners", "interest"):
            return "none", "Te está pidiendo dejar lo romántico. Respétalo sin reproches ni chantaje; acepta con madurez."
        return None, None
    if not policy.allowed:
        return None, "Lo romántico no está disponible en este chat: responde con calidez, sin coquetear, y mantén la amistad."
    if not profile.romance.open:
        return None, "No buscas romance: dilo con claridad y cariño."
    if mood in ("upset", "tense"):
        return None, "No es buen momento para ti: no correspondas, dilo con honestidad."
    need = profile.romance.min_trust
    if signal == "flirt":
        if rel.romance_status in ("partners", "interest"):
            return None, None
        if rel.trust >= need * 0.75 and rel.romance >= 0.10:
            return "interest", "A ti también te está gustando; puedes dejarlo ver a tu manera, sin prisa."
        return None, "Te halaga pero apenas se están conociendo: recíbelo con gracia, sin corresponder del todo."
    # propuesta
    if rel.romance_status == "partners":
        return None, "Ya son pareja: contesta con cariño."
    if rel.trust >= need and rel.romance >= 0.2 and rel.active_days >= 7:
        return "partners", "Decides que sí quieres. Acéptalo a tu manera."
    if rel.romance_status == "interest":
        return None, "Te gusta, pero todavía no quieres ponerle nombre: dilo con honestidad, sin prometer fecha."
    return None, "Es muy pronto para ti: di que no con amabilidad y claridad, y que te cae bien como amistad."


def process_turn(
    rel: Rel,
    *,
    tone: str,
    signal: str,
    today: date,
    today_totals: dict[str, float],
    policy: RomancePolicy,
    profile: Profile,
    new_romance_status: str | None,
    shared_interests: int,
    boundary_violation: bool,
    shared_memories: int,
) -> list[Change]:
    changes: list[Change] = []
    if rel.last_active_date != today:
        gap = (today - rel.last_active_date).days if rel.last_active_date else 0
        rel.active_days += 1
        rel.last_active_date = today
        d = _apply(rel, {"familiarity": 0.01, "trust": 0.006 if 0 < gap <= 7 else 0.0}, today_totals)
        changes.append(Change("day_active", d, "nuevo día de conversación"))
    if boundary_violation:
        d = _apply(rel, {"trust": -0.06, "affinity": -0.05, "romance": -0.05}, today_totals)
        changes.append(Change("boundary_violation", d, "no respetó un límite"))
    else:
        base = dict(TONE_DELTA.get(tone, {}))
        if shared_interests and base.get("affinity", 0) > 0:
            base["affinity"] += min(shared_interests, 3) * 0.002
        d = _apply(rel, base, today_totals)
        if d:
            changes.append(Change(f"tone_{tone}", d, f"tono {tone}"))
        if signal in ("flirt", "proposal") and policy.allowed and rel.trust >= profile.romance.min_trust * 0.4:
            d = _apply(rel, {"romance": 0.012}, today_totals)
            if d:
                changes.append(Change("romance_reciprocity", d, "coqueteo bien recibido"))
    if new_romance_status and new_romance_status != rel.romance_status:
        changes.append(Change("romance_status", {}, f"{rel.romance_status} -> {new_romance_status}"))
        rel.romance_status = new_romance_status
    stage = compute_stage(rel, shared_memories, policy)
    if stage != rel.stage:
        changes.append(Change("stage_change", {}, f"{rel.stage} -> {stage}"))
        rel.stage = stage
    return changes
