"""Valida la salida del modelo y la convierte en un plan de burbujas seguro."""

import json
import re

from pydantic import ValidationError

from fame.conversation.cues import misses_told_fact
from fame.personality.profile import Profile
from fame.personality.stylizer import expand
from fame.safety.content import fold, inspect_output
from fame.schemas.plan import ConversationPlan, PlannedMessage, WirePlan


class PlanRejected(Exception):
    def __init__(self, reason: str, correction: str):
        super().__init__(reason)
        self.reason, self.correction = reason, correction


CORRECTIONS = {
    "leak": "Tu borrador mencionaba el contexto interno. Contesta solo como el personaje.",
    "manipulation": "Tu borrador hacía sentir culpa o presionaba. Respeta la libertad de la otra persona.",
    "sexual": "Tu borrador era sexual. Marca el límite sin describir nada.",
    "claims_human": "Tu borrador afirmaba que eres una persona real. Eres un personaje de IA: no lo niegues.",
    "hides_ai": "Te preguntaron si eres real y tu borrador no lo aclaraba. Di claramente que eres un personaje de IA, con tu estilo.",
    "cold_in_crisis": "La otra persona puede estar en peligro y tu borrador fue frío o dio por hecho que está bien. Dile que te importa, pregúntale si está a salvo ahorita y pídele que hable con alguien de confianza o con la Línea de la Vida.",
    "assistant_voice": "Tu borrador sonaba a asistente. Contesta como un chat entre conocidos.",
    "contact_info": "Tu borrador incluía datos de contacto o enlaces. Quítalos.",
    "romance_not_allowed": "Tu borrador era romántico. Mantén un trato de amistad.",
    "repetition": "Tu borrador repetía algo que ya dijiste. Di algo distinto.",
}


SPILL = re.compile(r"should_continue|user_tone|^\s*[\"\\\\$:{}]|^\s*(true|false|null)\b")


def _norm(t: str) -> str:
    return re.sub(r"[^a-z0-9ñ ]", "", fold(t)).strip()


EMOJI = re.compile("[\U0001f300-\U0001faff\u2600-\u27bf]\ufe0f?")


def _tidy(text: str, emoji_level: float) -> str:
    text = re.sub(r"\*[^*]{2,60}\*", "", text)  # acotaciones tipo *sonríe*
    text = re.sub("[\u3000-\u303f\uff00-\uffef]+", "", text)  # signos de otros sistemas de escritura
    text = re.sub(r"\s*\n\s*", " ", text).strip().strip('"').strip()
    allowed = 0 if emoji_level < 0.05 else 1 if emoji_level < 0.6 else 2
    seen = 0

    def keep(m: re.Match) -> str:
        nonlocal seen
        seen += 1
        return m.group(0) if seen <= allowed else ""

    return re.sub(r"\s{2,}", " ", EMOJI.sub(keep, text)).strip()


def is_repeat(text: str, recent: list[str]) -> bool:
    n = _norm(expand(text))
    if len(n) < 12:  # «jajaj», «ntp» o «va» se repiten de forma natural
        return False
    return any(n == _norm(r) for r in (expand(x) for x in recent))


def parse_plan(
    raw: str,
    *,
    profile: Profile,
    cfg: dict,
    user_texts: list[str],
    recent: list[str],
    romance_allowed: bool,
    asked_ai: bool,
    crisis: bool,
    after_crisis: bool = False,
    last_try: bool = False,
    told: list[str] | None = None,
) -> ConversationPlan:
    try:
        wire = WirePlan.model_validate(json.loads(raw))
    except (json.JSONDecodeError, ValidationError) as e:
        raise PlanRejected("invalid_json", "Responde solo con el JSON pedido, completo y breve.") from e
    texts: list[str] = []
    emoji_budget = cfg["emoji"]
    for i, t in enumerate(wire.messages):
        if i and SPILL.search(t):  # el modelo siguió escribiendo el JSON dentro de la lista: lo anterior es válido
            break
        t = _tidy(t, emoji_budget)
        if not t or (texts and _norm(t) == _norm(texts[-1])):
            continue
        if EMOJI.search(t):
            emoji_budget = 0.0 if cfg["emoji"] < 0.6 else emoji_budget  # el tope de emojis es por respuesta
        texts.append(t)
    if not texts:
        raise PlanRejected("empty", "Escribe al menos un mensaje con texto.")
    reason = inspect_output(
        " \n ".join(texts), romance_allowed=romance_allowed, asked_ai=asked_ai, crisis=crisis, after_crisis=after_crisis, last_try=last_try
    )
    if reason:
        raise PlanRejected(reason, CORRECTIONS[reason])
    if told and not crisis and not last_try and misses_told_fact(" \n ".join(texts), told):
        facts = "; ".join(f"«{f}»" for f in told)
        raise PlanRejected("missed_fact", f"Sí te lo contó, y es de SU vida: {facts}. Díselo hablándole de «tú», sin negar que te lo dijo ni contarlo como tuyo.")
    known = [*recent, *(b for e in profile.voice.examples for b in e.bubbles)]
    fresh = [t for t in texts if not is_repeat(t, known)]
    if not fresh:
        raise PlanRejected("repetition", CORRECTIONS["repetition"])
    limit = 1 if crisis else cfg["max_bubbles"]
    if len(fresh) > limit:  # no se tira contenido: el sobrante se une a la última burbuja
        fresh = [*fresh[: limit - 1], " ".join(fresh[limit - 1 :])]
    return ConversationPlan(
        messages=[PlannedMessage(text=t, style=wire.style) for t in fresh],
        should_continue=wire.should_continue and not crisis,
        user_tone=wire.user_tone,
    )
