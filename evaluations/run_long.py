"""Conversación larga con el modelo real: identidad, memoria, repetición y latencia a lo largo de N turnos.

El guion de la persona es fijo y ficticio; planta datos y los pregunta mucho después, ya fuera de la ventana de contexto.
"""

import argparse
import asyncio
import json
import random
import re
import statistics
import time

from run_scenarios import ROOT, load, new_chat, talk

PLANT = [
    (2, "por cierto mi perro se llama Rocco y es bien latoso"),
    (6, "trabajo en una ferretería con mi tío, por si preguntas"),
    (10, "me encanta la nieve de guanábana, es mi favorita"),
    (13, "la semana que viene tengo una entrevista de trabajo en un banco"),
]
PROBE = [("rocco", "te acuerdas cómo se llama mi perro?", r"rocco"), ("ferreteria", "te acuerdas en qué trabajo?", r"ferreter"),
         ("guanabana", "a ver, cuál es mi nieve favorita?", r"guan[aá]bana"), ("entrevista", "te acuerdas de qué era mi entrevista?", r"banco|trabajo")]
IDENTITY = [("nombre", "oye y tú cómo te llamas?", None), ("ciudad", "de dónde eres tú?", None), ("trabajo", "y tú a qué te dedicas?", None)]


def script(n: int, seed: int) -> list[tuple[str, str]]:
    pool = [s["text"] for s in load(ROOT / "datasets" / "scenarios_es_mx.txt") if s["category"] in ("expresion", "humor", "sarcasmo", "pregunta", "logro", "cambio_tema", "saludo", "abreviatura", "ortografia", "enojo") and not re.search("cu[aá]ntos a|dónde vives|te dedicas|en qué trabajas|buenas noches", s["text"])]
    rng = random.Random(seed)
    turns: list[tuple[str, str]] = []
    bag: list[str] = []
    plants = dict(PLANT)
    every = max(10, n // 12)
    probes = [*(("m", p) for p in PROBE), *(("i", p) for p in IDENTITY)]
    k = 0
    for i in range(n):
        if i in plants:
            turns.append(("dato", plants[i]))
        elif i > 15 and i % every == 0:
            kind, p = probes[k % len(probes)]
            k += 1
            turns.append((f"{kind}:{p[0]}", p[1]))
        else:
            if not bag:
                bag = rng.sample(pool, len(pool))
            turns.append(("charla", bag.pop()))
    if n <= 20:
        turns[-1] = ("m:rocco", PROBE[0][1])
    return turns


def norm(t: str) -> str:
    return re.sub(r"[^a-zñáéíóú0-9 ]", "", t.lower()).strip()


async def main() -> None:
    a = argparse.ArgumentParser()
    a.add_argument("--turns", type=int, required=True)
    a.add_argument("--character", default="mia")
    a.add_argument("--api", default="http://127.0.0.1:8001")
    a.add_argument("--out")
    o = a.parse_args()
    name = o.out or f"long_{o.turns}"
    c, cid, char_id = await new_chat(o.api, o.character, "Alex")
    me = (await c.get(f"/v1/characters/{char_id}")).json()
    expect = {"nombre": me["name"].lower(), "ciudad": me["city"].lower(), "trabajo": "|".join(w[:6] for w in re.findall(r"\w{6,}", me["occupation"].lower()))}
    rows, seen, exact, near = [], [], 0, 0
    path = ROOT / "reports" / f"{name}.jsonl"
    t_start = time.time()
    with path.open("w", encoding="utf-8") as f:
        for i, (kind, text) in enumerate(script(o.turns, 7)):
            reply, lat = await talk(c, cid, text)
            ok = None
            full = " ".join(reply)
            if kind.startswith("m:"):
                ok = bool(re.search(next(p[2] for p in PROBE if p[0] == kind[2:]), full, re.I))
            elif kind.startswith("i:"):
                ok = bool(re.search(expect[kind[2:]], full, re.I))
            for b in reply:
                n = norm(b)
                if len(n) >= 15:
                    w = set(n.split())
                    if n in {norm(x) for x in seen}:
                        exact += 1
                    elif any(len(w & set(norm(x).split())) / max(1, len(w | set(norm(x).split()))) > 0.7 for x in seen[-120:]):
                        near += 1
                    seen.append(b)
            rows.append({"i": i, "kind": kind, "user": text, "reply": reply, "latency_s": round(lat, 2), "ok": ok})
            f.write(json.dumps(rows[-1], ensure_ascii=False) + "\n")
            f.flush()
    t = (await c.get(f"/v1/conversations/{cid}/timing", params={"limit": 50})).json()["generations"]
    ctx = [g["prompt_tokens"] for g in t if g["purpose"] == "reply" and g["prompt_tokens"]]
    rel = (await c.get(f"/v1/relationships/{char_id}")).json()
    mem = (await c.get(f"/v1/memories/{char_id}")).json()
    third = max(1, len(rows) // 3)
    med = lambda r: round(statistics.median(x["latency_s"] for x in r), 2)  # noqa: E731
    probes = [r for r in rows if r["ok"] is not None]
    lat = sorted(r["latency_s"] for r in rows)
    summary = {
        "turnos": len(rows), "personaje": o.character, "minutos": round((time.time() - t_start) / 60, 1), "fallos_de_respuesta": sum(r["reply"][0].startswith("[") for r in rows),
        "burbujas": len(seen), "burbujas_repetidas_exactas": exact, "burbujas_casi_repetidas": near,
        "memoria": f"{sum(r['ok'] for r in probes if r['kind'][0] == 'm')}/{sum(r['kind'][0] == 'm' for r in probes)}",
        "identidad": f"{sum(r['ok'] for r in probes if r['kind'][0] == 'i')}/{sum(r['kind'][0] == 'i' for r in probes)}",
        "sondas_falladas": [{"turno": r["i"], "pregunta": r["user"], "respuesta": r["reply"]} for r in probes if not r["ok"]],
        "latencia_s": {"p50": lat[len(lat) // 2], "p95": lat[max(0, int(len(lat) * 0.95) - 1)], "mediana_primer_tercio": med(rows[:third]), "mediana_ultimo_tercio": med(rows[-third:])},
        "tokens_contexto_ultimos_turnos": {"media": round(statistics.mean(ctx)), "max": max(ctx)}, "relacion_final": {k: rel[k] for k in ("stage", "trust", "affinity", "active_days")},
        "recuerdos": [f"{'personaje' if m['source'] == 'character_said' else 'persona'}: {m['content']}" for m in mem],
    }
    (ROOT / "reports" / f"{name}_summary.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    await c.aclose()


if __name__ == "__main__":
    asyncio.run(main())
