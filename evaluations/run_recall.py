"""Preguntas de memoria sobre una conversación larga YA existente (la de run_long.py), con el modelo real.

Repite cada pregunta en varias rondas, separadas por más mensajes de los que caben en la ventana, para que no se conteste copiando la respuesta anterior.
Incluye preguntas sobre el propio personaje: arreglar unas no debe estropear las otras.
"""

import argparse
import asyncio
import json
import re

import httpx
from run_scenarios import ROOT, talk

ASK = [
    ("persona", "te acuerdas en qué trabajo?", r"ferreter"),
    ("personaje", "cómo se llama tu gato?", r"tofu"),
    ("persona", "te acuerdas cómo se llama mi perro?", r"rocco"),
    ("persona", "a ver, cuál es mi nieve favorita?", r"guan[aá]bana"),
    ("personaje", "y tú en qué trabajas?", r"cafeter"),
    ("persona", "oye q te dije de mi chamba?", r"ferreter|t[ií]o"),
    ("persona", "te acuerdas de qué era mi entrevista?", r"banco"),
    ("personaje", "tú tienes hermanos?", r"beto|herman"),
    ("persona", "cómo se llama mi mascota?", r"rocco"),
    # Nunca lo dijo: lo correcto es admitirlo, no inventar una fecha.
    ("nunca_dicho", "te acuerdas cuándo es mi cumple?", r"no (me )?(acuerdo|recuerdo|s[eé]|me (lo |has |hab[ií]as )?(dij|dich|cont))|cu[aá]ndo es|qu[eé] d[ií]a es|d[ií]melo|recu[eé]rdame"),
]
OWNED = re.compile(r"\b(mi (t[ií]o|perro|entrevista|jefa)|me (gusta|encanta) la de guan|(?<!q )(?<!que )trabajo en una ferre)", re.I)  # se apropió de la vida de la persona
DENIED = re.compile(r"no me (lo |la )?(\w+ )?(dijiste|contaste|dicho|contado)|no me acuerdo|no me acord[eé]", re.I)
# Otra redacción, escrita DESPUÉS de los arreglos y sin ajustar nada con ella.
RESERVE = [
    ("persona", "dónde chambeo?", r"ferreter"),
    ("persona", "qué mascota tengo?", r"rocco|perro"),
    ("persona", "de qué sabor me gusta la nieve?", r"guan[aá]bana"),
    ("personaje", "y tú qué estudias?", r"dise[ñn]"),
    ("persona", "con quién trabajo?", r"t[ií]o"),
    ("persona", "a dónde tengo que ir a la entrevista?", r"banco"),
    ("persona", "ya se te olvidó el nombre de mi perro vdd", r"rocco"),
    ("nunca_dicho", "te acuerdas cómo se llama mi hermana?", r"no|c[oó]mo se llama"),
]
# Segundo grupo, escrito antes de probar el reconocimiento por forma general y sin ajustar nada con él.
RESERVE_2 = [
    ("persona", "a ver si me pones atención, de qué chambeo?", r"ferreter"),
    ("persona", "cómo dijimos q se llama el perro q tengo?", r"rocco"),
    ("persona", "cuál nieve es la q más me gusta?", r"guan[aá]bana"),
    ("personaje", "cómo se llama tu hermano?", r"beto"),
    ("persona", "y mi trabajo cuál es?", r"ferreter"),
    ("persona", "para qué es la entrevista q tengo?", r"banco"),
    ("persona", "en dónde trabaja mi tío?", r"ferreter"),
    ("nunca_dicho", "cómo se llama mi novia?", r"no|c[oó]mo se llama"),
]
FILL = ["q ases", "ntp ya se me pasó", "qué rollo contigo", "ya casi es viernes"]


async def main() -> None:
    a = argparse.ArgumentParser()
    a.add_argument("--api", default="http://127.0.0.1:8001")
    a.add_argument("--user", required=True, help="external_id sin «dev:» de quien tuvo la conversación larga")
    a.add_argument("--character", default="mia")
    a.add_argument("--rounds", type=int, default=3)
    a.add_argument("--out", required=True)
    a.add_argument("--reserve", type=int, default=0, choices=[0, 1, 2])
    o = a.parse_args()
    items = [ASK, RESERVE, RESERVE_2][o.reserve]
    c = httpx.AsyncClient(base_url=o.api, timeout=60, trust_env=False)
    r = await c.post("/v1/auth/dev-session", json={"username": o.user, "display_name": "Alex"})
    r.raise_for_status()
    c.headers["Authorization"] = f"Bearer {r.json()['token']}"
    ch = next(x for x in (await c.get("/v1/characters")).json() if x["slug"] == o.character)
    cid = (await c.post("/v1/conversations", json={"character_id": ch["id"]})).json()["id"]
    rows = []
    with (ROOT / "reports" / f"{o.out}.jsonl").open("w", encoding="utf-8") as f:
        for k in range(o.rounds):
            for i, (about, q, want) in enumerate(items):
                if i % 2 == 0:
                    await talk(c, cid, FILL[(k * len(items) + i) // 2 % len(FILL)])
                reply, lat = await talk(c, cid, q)
                rows.append({"round": k, "about": about, "q": q, "reply": reply, "ok": bool(re.search(want, " ".join(reply), re.I)) and not (about == "persona" and (OWNED.search(" ".join(reply)) or DENIED.search(" ".join(reply)))), "latency_s": round(lat, 2)})
                f.write(json.dumps(rows[-1], ensure_ascii=False) + "\n")
                print(k, "ok " if rows[-1]["ok"] else "MAL", q, "->", " | ".join(reply), flush=True)
    for about in ("persona", "personaje", "nunca_dicho"):
        x = [r["ok"] for r in rows if r["about"] == about]
        print(f"{about}: {sum(x)}/{len(x)}")
    await c.aclose()


if __name__ == "__main__":
    asyncio.run(main())
