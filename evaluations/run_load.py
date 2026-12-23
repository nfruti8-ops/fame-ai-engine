"""Carga por niveles contra API + worker reales. Con --engine-only indica que detrás hay un sustituto, no el modelo.

Mide lo que siente la persona (POST aceptado, primera burbuja) y el uso de CPU/RAM de la máquina durante cada nivel.
"""

import argparse
import asyncio
import json
import time
import uuid

import httpx
from run_scenarios import ROOT, new_chat

SAY = ["holaa qué haces?", "ayer fui al cine con mi hermana", "estuvo buena la peli la neta", "y tú qué cuentas?", "ando cansado del trabajo", "qué me recomiendas cenar?", "jajaja sale"]


def pct(xs: list[float], p: float) -> float | None:
    xs = sorted(xs)
    return round(xs[min(len(xs) - 1, int(len(xs) * p))], 3) if xs else None


def cpu() -> tuple[int, int]:
    v = [int(x) for x in open("/proc/stat").readline().split()[1:9]]
    return sum(v), v[3] + v[4]


def ram_mb() -> int:
    m = {k: int(v.split()[0]) for k, v in (line.split(":") for line in open("/proc/meminfo"))}
    return (m["MemTotal"] - m["MemAvailable"]) // 1024


async def user(api: str, slug: str, stop: float, rows: list, k: int) -> None:
    c, cid, _ = await new_chat(api, slug, "Alex")
    try:
        cur = (await c.post(f"/v1/conversations/{cid}/ws-ticket")).json()["cursor"]
        i = 0
        while time.perf_counter() < stop:
            t0 = time.perf_counter()
            row = {"ok": False}
            try:
                r = await c.post(f"/v1/conversations/{cid}/messages", json={"text": f"{SAY[(i + k) % len(SAY)]}", "client_message_id": uuid.uuid4().hex})
                row["post_s"] = time.perf_counter() - t0
                done = r.status_code != 202
                row["error"] = f"http {r.status_code}" if done else None
                if r.status_code in (401, 422):
                    raise SystemExit(f"petición mal formada, medición inválida: {r.text[:200]}")
                while not done and time.perf_counter() - t0 < 120:
                    p = (await c.get(f"/v1/conversations/{cid}/events", params={"after": cur, "wait": 20})).json()
                    cur = p["cursor"]
                    for e in p["events"]:
                        if e["type"] == "message.created" and e["data"]["role"] == "character":
                            row.setdefault("first_s", time.perf_counter() - t0)
                            row["bubbles"] = row.get("bubbles", 0) + 1
                        elif e["type"] == "generation.failed":
                            row["error"], done = "generation.failed", True
                        elif e["type"] == "character.state" and "first_s" in row and e["data"]["phase"] in ("AVAILABLE", "BUSY", "SLEEPING", "OFFLINE_SIMULATED"):
                            row["ok"] = done = True
                if not done:
                    row["error"] = "timeout"
            except (httpx.HTTPError, json.JSONDecodeError) as e:
                row["error"] = type(e).__name__
            row["end"] = time.perf_counter()
            rows.append(row)
            i += 1
    finally:
        await c.aclose()


async def level(api: str, n: int, seconds: int) -> dict:
    rows: list[dict] = []
    c0, r0, t0 = cpu(), ram_mb(), time.perf_counter()
    peak = r0

    async def watch():
        nonlocal peak
        while True:
            peak = max(peak, ram_mb())
            await asyncio.sleep(1)

    w = asyncio.create_task(watch())
    slugs = ["mia", "valeria", "akira", "luna", "zoe", "emma"]
    await asyncio.gather(*(user(api, slugs[k % 6], t0 + seconds, rows, k) for k in range(n)))
    w.cancel()
    dt, c1 = time.perf_counter() - t0, cpu()
    ok = [r for r in rows if r["ok"]]
    first, post = [r["first_s"] for r in ok], [r["post_s"] for r in rows if "post_s" in r]
    return {
        "conversaciones_simultaneas": n, "duracion_s": round(dt, 1), "turnos": len(rows), "errores": len(rows) - len(ok), "tasa_error_pct": round(100 * (len(rows) - len(ok)) / max(1, len(rows)), 2),
        "tipos_error": sorted({r["error"] for r in rows if r.get("error")}),
        "turnos_por_s": round(len(ok) / dt, 3), "burbujas_por_s": round(sum(r.get("bubbles", 0) for r in ok) / dt, 3),
        "primera_burbuja_s": {"p50": pct(first, 0.5), "p95": pct(first, 0.95), "p99": pct(first, 0.99)}, "post_aceptado_s": {"p50": pct(post, 0.5), "p95": pct(post, 0.95), "p99": pct(post, 0.99)},
        "cpu_maquina_pct": round(100 * (1 - (c1[1] - c0[1]) / max(1, c1[0] - c0[0]))), "ram_usada_pico_mb": peak,
    }


async def main() -> None:
    a = argparse.ArgumentParser()
    a.add_argument("--api", default="http://127.0.0.1:8001")
    a.add_argument("--levels", default="1,2,4")
    a.add_argument("--seconds", type=int, default=60)
    a.add_argument("--out", required=True)
    a.add_argument("--engine-only", action="store_true")
    o = a.parse_args()
    out = {"tipo": "SOLO MOTOR: inferencia sustituida, no mide la IA" if o.engine_only else "modelo real", "niveles": []}
    for n in map(int, o.levels.split(",")):
        out["niveles"].append(await level(o.api, n, o.seconds))
        print(json.dumps(out["niveles"][-1], ensure_ascii=False), flush=True)
        (ROOT / "reports" / f"{o.out}.json").write_text(json.dumps(out, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    asyncio.run(main())
