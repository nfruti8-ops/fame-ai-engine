"""Pistas deterministas sobre el mensaje entrante. No escriben respuestas: solo aclaran al modelo qué está leyendo."""

import re
from functools import lru_cache
from importlib.resources import files

import yaml

from fame.db.models import Memory
from fame.personality.profile import Profile
from fame.safety.content import fold

LOSS = re.compile(
    r"\b(se )?(murio|fallecio|fallecida?|muri[oe]ron)\b|\b(cortamos|terminamos|tronamos|me corto|me dejo mi)\b|\bdivorci\w+|"
    r"\b(me siento|me he sentido|ando|estoy) (\w+ ){0,2}(sol[oa]|mal|triste|vaci[oa]|deprimid[oa]|perdid[oa]|agotad[oa])\b|"
    r"\b(me corrieron|me despidieron|perdi (mi|el) (trabajo|chamba|empleo))\b|\bno (pase|aprobe|quede)\b|\breprobe\b|"
    r"\b(pus(o|ieron)) el cuerno\b|\bme (engan[oó]|enga[nñ]aron)\b|\bnadie me (entiende|quiere|habla|hace caso)\b|"
    r"\b(hospital|cirugia|cancer|quimio|accidente|diagnosticaron|operan|operar)\b|\bdejo de hablarme\b|\bno puedo dormir\b|"
    r"\bno he podido dormir\b|\b(lo|la|los|las) extrano\b|\b(estoy|ando) llorando\b|\bya no puedo mas\b|\bme dejaron plantad"
)
WIN = re.compile(
    r"\b(me aceptaron|gane|ganamos|aprobe|pase (el|la|mi|con)|me dieron (el|la) (ascenso|trabajo|chamba|beca|puesto)|me contrataron|"
    r"por fin (\w+ )?(pague|termine|aprobe|acabe|logre|pude)|(ya )?termine (la|mi) (carrera|tesis|primer\w* \w+)|me gradue|"
    r"subi \d+|me saque un (9|10)|no me mori|lo logre|quede en)\b"
)
ABOUT_YOU = [  # (pregunta sobre el personaje, dato de su ficha)
    (re.compile(r"\b(donde vives|de donde (eres|sos)|en (que|q) ciudad|por donde vives|donde andas viviendo)\b"), "vives en {city}; no menciones otra ciudad como tuya"),
    (re.compile(r"\b(cuantos anos tienes|(que|q) edad tienes|tu edad)\b"), "tienes {age} años"),
    (re.compile(r"\b(te dedicas|(en )?(que|q) (trabajas|estudias|chambeas)|tu (trabajo|chamba))\b"), "{occupation}"),
    (re.compile(r"\b(como te llamas|tu nombre|quien eres)\b"), "te llamas {name}"),
]
_MINE = r"(mi|mis|mio|mia)"
ABOUT_SELF = re.compile(
    rf"\b(cual|cuales|como|cuando|donde|quien|(de )?(que|q)) (es|son|era|eran|fue|se llama\w*) (\w+ )?{_MINE}\b|"
    rf"\b(te acuerdas|recuerdas|sabes|t acuerdas) .{{0,30}}\b({_MINE}|me (gusta|encanta|llamo)|trabajo|vivo|estudio|naci|cumplo|te (dije|conte))\b|"
    r"\b(que|q) te (dije|conte|platique)\b|\bte (dije|conte|platique) (de|que|q)\b.*\?|"
    r"\b(en (que|q)|donde) (trabajo|chambeo|vivo|estudio)\b(?! (estas|andas|tienes))|\b(que|q) estudio\b|\bcomo me llamo\b|\bcuando cumplo\b"
)
# Forma general: es una pregunta, habla en primera persona y no se dirige al personaje («tu», «tienes», «crees»…).
FIRST_PERSON = re.compile(rf"\b({_MINE}|me (gusta\w*|encanta\w*|fascina\w*|choca\w*|llamo)|tengo|trabajo|chambeo|vivo|estudio|naci|cumplo|soy)\b")
TO_YOU = re.compile(r"\b(tu|tus|tuy[oa]s?|tienes|crees|opinas|piensas|harias|recomiendas|te (gusta\w*|parece\w*|late)|vives|trabajas|estudias|ayudas?|hago|hacer)\b")
QUESTION = re.compile(r"\?|^(y |oye |a ver,? )*(cual|como|cuando|donde|a donde|quien|con quien|de que|que|q)\b|\bse te olvido\b|\bolvidaste\b")
EN = re.compile(r"\b(the|you|are|what|hey|hello|do|like|is|my|how|have|i'm|im|this|that|with|and|not|don't|it's)\b")
ES = re.compile(r"\b(que|de|la|el|no|y|en|me|mi|es|un|una|por|con|lo|te|se|ya|q)\b")


@lru_cache
def _glossary() -> list[tuple[re.Pattern[str], str]]:
    raw = files("fame.conversation").joinpath("glossary_es_mx.yaml").read_text(encoding="utf-8")
    return [(re.compile(p), meaning) for p, meaning in yaml.safe_load(raw)]


def self_facts(texts: list[str], profile: Profile) -> list[str]:
    """Si preguntan un dato de la ficha, se repite junto al mensaje: a un modelo pequeño se le olvida."""
    t = fold("\n".join(texts))
    facts = [f.format(city=profile.city, age=profile.age, occupation=profile.occupation, name=profile.name) for p, f in ABOUT_YOU if p.search(t)]
    return ["Te preguntan por ti. Dato exacto: " + "; ".join(facts) + "."] if facts else []


def asks_about_self(texts: list[str]) -> bool:
    """¿Pregunta por un dato SUYO? («te acuerdas en qué trabajo?»)"""
    return any(ABOUT_SELF.search(fold(t)) for t in texts)


def may_ask_about_self(texts: list[str]) -> bool:
    """Más amplio y menos seguro que `asks_about_self`: solo cuenta si además hay un dato guardado que coincide."""
    return any(QUESTION.search(t) and FIRST_PERSON.search(t) and not TO_YOU.search(t) for t in map(fold, texts))


def about_self_line(found: list[Memory]) -> str:
    """El dato va pegado a la pregunta: en la lista general, un modelo pequeño lo confunde con la vida del personaje."""
    if not found:
        return "Te pregunta por algo suyo. Si nada de lo que te ha contado lo responde, dile que no te acuerdas o que no te lo ha dicho; no lo inventes."
    said = "; ".join(f"«{fact_text(m)}»" for m in found)
    return f"Te pregunta por algo SUYO y sí te lo contó, con estas palabras: {said}. Contesta con ese dato exacto; es de su vida, no de la tuya."


def fact_text(m: Memory) -> str:
    return (m.content if m.source == "user_correction" else m.evidence)[:120]


DENIES = re.compile(r"\bno me (lo |la |los |las )?(\w+ )?(dijiste|contaste|dicho|contado)\b|\bno (me acuerdo|lo recuerdo|recuerdo)\b|\bno me acorde\b")


CLAIMS = re.compile(r"\b(me (gusta|encanta|fascina)|mi favorit[oa]|(yo )?(trabajo|chambeo) (en|con)|tengo)\b")
COMMON = {"trabajo", "tengo", "gusta", "encanta", "favorita", "favorito", "cierto", "llama", "semana", "viene", "preguntas"}


def misses_told_fact(reply: str, told: list[str]) -> bool:
    """El dato está guardado y el borrador lo niega («no me dijiste») o se lo apropia («con mi tío», «me encanta la de guanábana»)."""
    if not told:
        return False
    t, facts = fold(reply), fold(" ".join(told))
    if DENIES.search(t) or any(re.search(rf"\bmis? {w}\b", t) for w in re.findall(r"\bmis? (\w+)", facts)):
        return True
    own = {w for w in re.findall(r"[a-zñ]{5,}", facts)} - COMMON
    return any(CLAIMS.search(part) and own & set(re.findall(r"\w+", part)) for part in re.split(r"[\n.!?,]", t))


def hints(texts: list[str], *, crisis: bool = False) -> list[str]:
    t = fold("\n".join(texts))
    if not t.strip():
        return []
    out = [f"«{m.group(0).strip()}»: {meaning}" for p, meaning in _glossary() if (m := p.search(t))][:4]
    lines = ["Para entender su mensaje: " + "; ".join(out) + "."] if out else []
    if len(EN.findall(t)) >= 2 and len(EN.findall(t)) > len(ES.findall(t)):
        lines.append("Te escribió en inglés: contéstale en inglés, con tu misma forma de ser.")
    if crisis:
        return lines
    if LOSS.search(t):
        lines.append(
            "Te está contando algo que le duele. Empieza por eso: nombra lo que pasó y muestra que te importa, a tu manera. "
            "Sin bromas, sin hablar de ti y sin preguntar si se conocen."
        )
    elif WIN.search(t):
        lines.append("Te está dando una buena noticia: alégrate de eso en concreto antes de cualquier otra cosa.")
    return lines
