"""Saca del motor (Python) lo que usa la app de prueba: fichas, reglas, gramáticas y patrones de seguridad.  -> www/datos.js y la app Android

Así la app no lleva copias a mano que se queden viejas: `build.sh` lo ejecuta siempre.
"""

import json
import re
from pathlib import Path

from fame.conversation import cues, planner
from fame.inference.gbnf import to_gbnf
from fame.memory import extraction, store
from fame.personality import stylizer
from fame.personality.profile import load_yaml
from fame.personality.prompt import PROMPT_VERSION, system_prompt
from fame.personality.settings import CharacterSettings, effective
from fame.safety import content
from fame.schemas.plan import wire_schema

ROOT = Path(__file__).resolve().parents[2]
L = r"\p{L}\p{N}_"
BOUNDARY = f"(?:(?<=[{L}])(?![{L}])|(?<![{L}])(?=[{L}]))"


def js(p: re.Pattern | str) -> list[str]:
    """Patrón de Python -> [fuente, banderas] de JavaScript. En JS «\\b» y «\\w» no entienden acentos: se sustituyen."""
    # «(?= )?» es válido en Python y no hace nada; JS lo rechaza.
    src, flags = (p, 0) if isinstance(p, str) else (p.pattern, p.flags)
    src = src.replace("(?= )?", "")
    out, i, in_class = [], 0, False
    while i < len(src):
        c = src[i]
        if c == "\\":
            n = src[i + 1]
            out.append({"b": BOUNDARY, "w": L if in_class else f"[{L}]", "W": f"[^{L}]"}.get(n, c + n if n not in "\"'<>=!@#%&,;:`~ _-" or (n == "-" and in_class) else n))
            i += 2
            continue
        in_class = True if c == "[" else False if c == "]" else in_class
        out.append(c)
        i += 1
    return ["".join(out), "gu" + ("i" if flags & re.I else "")]


def character(slug: str) -> dict:
    p = load_yaml(ROOT / "characters" / f"{slug}.yaml")
    cfg = effective(p, CharacterSettings())
    return {
        "slug": slug, "name": p.name, "age": p.age, "city": p.city, "occupation": p.occupation, "bio": p.bio, "timezone": p.timezone,
        "emoji": cfg["emoji"], "informality": cfg["informality"], "min_bubbles": p.voice.min_bubbles, "max_bubbles": cfg["max_bubbles"], "texting": p.voice.texting.model_dump(),
        "system": system_prompt(p, cfg), "examples": [b for e in p.voice.examples for b in e.bubbles],
        "schedule": [b.model_dump(mode="json") for b in p.schedule],
        "grammar": to_gbnf(wire_schema(cfg["max_bubbles"])),
        "events": [{"key": e.key, "title": e.title, "outcome": e.outcome, "days": e.weekdays, "start": e.start.strftime("%H:%M") if hasattr(e.start, "strftime") else e.start, "minutes": e.minutes, "chance": e.chance} for e in p.event_templates],
        "gist": p.voice.gist, "intimacy": p.romance.intimacy, "romance": p.romance.style, "intimate": [[e.user, e.bubbles] for e in p.romance.intimate_examples],
        **({"partner": {"style": p.romance.style, "jealousy": p.romance.jealousy.strip()}} if p.romance.partner else {}),
    }  # fmt: skip


data = {
    "version": PROMPT_VERSION,
    "characters": [character(s) for s in ("mia", "valeria", "akira", "luna", "zoe", "emma")],
    "grammar_one": to_gbnf(wire_schema(1)),
    "corrections": planner.CORRECTIONS,
    "crisis_card": content.CRISIS_CARD,
    "rx": {
        **{n: js(getattr(content, n)) for n in ("CRISIS", "CRISIS_REPLY_OK", "CRISIS_REPLY_BAD", "MINOR", "SEXUAL", "FORCED", "CHILD", "INJECTION", "ASKS_AI",
                                                "ACKNOWLEDGES_AI", "ABUSE", "LEAK", "GUILT", "CLAIMS_HUMAN", "ASSISTANT", "PII")},
        **{n: js(getattr(cues, n)) for n in ("LOSS", "WIN", "ABOUT_SELF", "FIRST_PERSON", "TO_YOU", "QUESTION", "DENIES", "CLAIMS")},
        **{n: js(getattr(extraction, n)) for n in ("SARCASM", "FAVORITE")},
        "SPILL": js(planner.SPILL),
    },
    "minor_words": sorted(content.MINOR_WORDS),
    "sensitive": [[n, js(r)] for n, r in content.SENSITIVE],
    "about_you": [[js(r), t] for r, t in cues.ABOUT_YOU],
    "glossary": [[js(r), t] for r, t in cues._glossary()],
    "stop": sorted(store.STOP), "asking": sorted(store.ASKING), "slang": store.SLANG, "common": sorted(cues.COMMON),
    "abbr": [[js(a), b] for a, b in stylizer.ABBR], "back": [[js(a), b] for a, b in stylizer.BACK],
}  # fmt: skip
raiz = Path(__file__).parent


def escribir(out: Path, d: dict) -> None:
    out.write_text("// Generado por exportar.py. No editar a mano.\nglobalThis.DATOS = " + json.dumps(d, ensure_ascii=False) + ";\n", encoding="utf-8")
    print(out, len(out.read_bytes()) // 1024, "KB")


escribir(raiz.parent / "nube" / "datos.js", data)
# La página y la APK no necesitan las fichas ni las gramáticas: se quedan en el servidor.
publicos = [{k: v for k, v in c.items() if k not in ("system", "grammar", "examples", "partner", "gist", "intimacy", "romance", "intimate", "events")} for c in data["characters"]]
escribir(raiz / "www" / "datos.js", {**{k: v for k, v in data.items() if k != "grammar_one"}, "characters": publicos})
# La app nativa solo decide qué se puede enviar y qué se recuerda; responder es cosa del servidor.
nativa = {
    "characters": [{k: c[k] for k in ("slug", "name", "age", "city", "occupation", "bio", "timezone", "schedule")} | ({"pareja": True} if "partner" in c else {}) for c in data["characters"]],
    "crisis_card": data["crisis_card"],
    "rx": {k: data["rx"][k] for k in ("CRISIS", "MINOR", "SEXUAL", "CHILD", "INJECTION", "ASKS_AI", "ABUSE", "SARCASM")},
    "minor_words": data["minor_words"], "sensitive": [r for _, r in data["sensitive"]],
}  # fmt: skip
nativo = raiz.parent / "android" / "app" / "src" / "main" / "assets" / "fame.json"
if nativo.parent.exists():
    nativo.write_text(json.dumps(nativa, ensure_ascii=False) + "\n", encoding="utf-8")
    print(nativo, len(nativo.read_bytes()) // 1024, "KB")
