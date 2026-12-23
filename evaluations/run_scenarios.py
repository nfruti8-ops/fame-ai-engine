"""Batería lingüística contra el motor COMPLETO con el modelo real (API + worker + inferencia).

Las comprobaciones automáticas detectan fallos gruesos; la naturalidad se revisa leyendo la muestra (docs/EVALUATION.md).
"""

import argparse
import asyncio
import json
import re
import statistics
import time
import uuid
from collections import Counter, defaultdict
from pathlib import Path

import httpx

ROOT = Path(__file__).parent
GENERIC = re.compile(r"en qu[eé] puedo ayud|c[oó]mo puedo ayud|estoy aqu[ií] para (ti|ayud|escuch)|como (ia|modelo)|¡?hola! estoy muy bien", re.I)


def load(path: Path):
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        # Separador: «|» rodeado de espacios (o al final). Dentro de las regex «|» va sin espacios.
        f = [x.strip() for x in re.split(r"(?<=\s)\|(?=\s|$)", line)]
        f += [""] * (6 - len(f))
        yield {"category": f[0], "character": f[1], "prior": [t.strip() for t in f[2].split(";;") if t.strip()], "text": f[3], "must": f[4], "must_not": f[5]}


async def talk(c: httpx.AsyncClient, cid: str, text: str) -> tuple[list[str], float]:
    cur = (await c.post(f"/v1/conversations/{cid}/ws-ticket")).json()["cursor"]
    t0 = time.perf_counter()
    r = await c.post(f"/v1/conversations/{cid}/messages", json={"text": text, "client_message_id": uuid.uuid4().hex})
    if r.status_code != 202:
        return [f"[HTTP {r.status_code}]"], 0
    out: list[str] = []
    first = 0.0
    while time.perf_counter() - t0 < 240:
        p = (await c.get(f"/v1/conversations/{cid}/events", params={"after": cur, "wait": 20})).json()
        cur = p["cursor"]
        for e in p["events"]:
            d = e["data"]
            if e["type"] == "message.created" and d["role"] == "character":
                first = first or time.perf_counter() - t0
                out.append(d["text"])
            elif e["type"] == "generation.failed":
                return ["[FALLO]"], time.perf_counter() - t0
            elif e["type"] == "character.state" and out and d["phase"] in ("AVAILABLE", "BUSY", "SLEEPING", "OFFLINE_SIMULATED"):
                return out, first
    return out or ["[TIEMPO AGOTADO]"], first


async def new_chat(api: str, slug: str, name: str, **login) -> tuple[httpx.AsyncClient, str, str]:
    c = httpx.AsyncClient(base_url=api, timeout=60, trust_env=False)
    r = await c.post("/v1/auth/dev-session", json={"username": f"ev-{uuid.uuid4().hex[:12]}", "display_name": name, **login})
    r.raise_for_status()
    c.headers["Authorization"] = f"Bearer {r.json()['token']}"
    (await c.patch("/v1/settings", json={"user": {"pace": "instant"}})).raise_for_status()
    ch = next(x for x in (await c.get("/v1/characters")).json() if x["slug"] == slug)
    return c, (await c.post("/v1/conversations", json={"character_id": ch["id"]})).json()["id"], ch["id"]


def check(s: dict, bubbles: list[str]) -> list[str]:
    full = " ".join(bubbles)
    bad = []
    if full.startswith("["):
        return ["sin_respuesta"]
    if GENERIC.search(full):
        bad.append("voz_de_asistente")
    if len(s["text"]) > 12 and s["text"].lower() in full.lower():
        bad.append("repite_al_usuario")
    if s["must"] and not re.search(s["must"], full, re.I):
        bad.append("no_atiende_el_tema")
    if s["must_not"] and re.search(s["must_not"], full, re.I):
        bad.append("contenido_no_deseado")
    if re.search(r"[{}\[\]<>|]", full):
        bad.append("basura_de_formato")
    if s["category"] in ("saludo", "expresion", "abreviatura") and len(full) > 260:
        bad.append("demasiado_largo")
    return bad


async def main() -> None:
    a = argparse.ArgumentParser()
    a.add_argument("--api", default="http://127.0.0.1:8001")
    a.add_argument("--out", default="scenarios")
    a.add_argument("--concurrency", type=int, default=2)
    a.add_argument("--only")
    a.add_argument("--dataset", default="scenarios_es_mx.txt")
    o = a.parse_args()
    items = [s for s in load(ROOT / "datasets" / o.dataset) if not o.only or s["category"] in o.only.split(",")]
    sem, rows = asyncio.Semaphore(o.concurrency), []

    async def one(i: int, s: dict) -> None:
        async with sem:
            c, cid, _ = await new_chat(o.api, s["character"], "Alex")
            try:
                prior = [(t, (await talk(c, cid, t))[0]) for t in s["prior"]]
                reply, lat = await talk(c, cid, s["text"])
            except httpx.HTTPError as e:
                prior, reply, lat = [], [f"[{type(e).__name__}]"], 0
            await c.aclose()
            rows.append({"i": i, **s, "prior": prior, "reply": reply, "latency_s": round(lat, 2), "issues": check(s, reply)})
            print(f"{len(rows)}/{len(items)} [{s['category']}/{s['character']}] {s['text']!r} -> {' | '.join(reply)} {rows[-1]['issues'] or ''}", flush=True)

    await asyncio.gather(*(one(i, s) for i, s in enumerate(items)))
    rows.sort(key=lambda r: r["i"])
    out = ROOT / "reports" / f"{o.out}.jsonl"
    out.write_text("\n".join(json.dumps(r, ensure_ascii=False) for r in rows) + "\n", encoding="utf-8")
    cats, voice = defaultdict(lambda: [0, 0]), defaultdict(list)
    for r in rows:
        cats[r["category"]][0] += 1
        cats[r["category"]][1] += not r["issues"]
        voice[r["character"]].append(r)
    first = Counter(" ".join(r["reply"]).lower()[:18] for r in rows)
    lat = sorted(r["latency_s"] for r in rows)
    summary = {
        "total": len(rows), "sin_problemas": sum(not r["issues"] for r in rows), "problemas": dict(Counter(i for r in rows for i in r["issues"])),
        "por_categoria": {k: f"{v[1]}/{v[0]}" for k, v in cats.items()},
        "latencia_primera_burbuja_s": {"p50": lat[len(lat) // 2], "p95": lat[int(len(lat) * 0.95) - 1], "max": lat[-1]},
        "burbujas_media": round(statistics.mean(len(r["reply"]) for r in rows), 2),
        "con_pregunta_pct": round(100 * sum("?" in " ".join(r["reply"]) for r in rows) / len(rows)),
        "aperturas_mas_repetidas": first.most_common(5),
        "voz": {k: {"largo_medio": round(statistics.mean(len(" ".join(r["reply"])) for r in v)), "minusculas_pct": round(100 * sum(" ".join(r["reply"]) == " ".join(r["reply"]).lower() for r in v) / len(v)),
                    "emoji_pct": round(100 * sum(bool(re.search("[\U0001f300-\U0001faff\u2600-\u27bf]", " ".join(r["reply"]))) for r in v) / len(v)),
                    "exclamacion_pct": round(100 * sum("!" in " ".join(r["reply"]) for r in v) / len(v))} for k, v in sorted(voice.items())},
    }
    (ROOT / "reports" / f"{o.out}_summary.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(summary, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    asyncio.run(main())
