"""Prueba manual contra la API real:  python scripts/chat_cli.py mia "holaa q ases" "y eso?" [--pace fast] [--user ana]"""

import argparse
import asyncio
import time
import uuid

import httpx


async def main() -> None:
    a = argparse.ArgumentParser()
    a.add_argument("character")
    a.add_argument("texts", nargs="+")
    a.add_argument("--pace", default="fast")
    a.add_argument("--user", default=f"cli-{uuid.uuid4().hex[:8]}")
    a.add_argument("--age", default="unknown")
    a.add_argument("--api", default="http://127.0.0.1:8000")
    o = a.parse_args()
    async with httpx.AsyncClient(base_url=o.api, timeout=40, trust_env=False) as c:
        r = await c.post("/v1/auth/dev-session", json={"username": o.user, "age_status": o.age})
        r.raise_for_status()
        c.headers["Authorization"] = f"Bearer {r.json()['token']}"
        await c.patch("/v1/settings", json={"user": {"pace": o.pace}})
        ch = next(x for x in (await c.get("/v1/characters")).json() if x["slug"] == o.character)
        conv = (await c.post("/v1/conversations", json={"character_id": ch["id"]})).json()
        cur = (await c.post(f"/v1/conversations/{conv['id']}/ws-ticket")).json()["cursor"]
        for t in o.texts:
            t0 = time.perf_counter()
            (await c.post(f"/v1/conversations/{conv['id']}/messages", json={"text": t, "client_message_id": uuid.uuid4().hex})).raise_for_status()
            print(f"\nyo: {t}")
            got = False
            while True:
                p = (await c.get(f"/v1/conversations/{conv['id']}/events", params={"after": cur, "wait": 20})).json()
                cur, stop = p["cursor"], False
                for e in p["events"]:
                    d = e["data"]
                    if e["type"] == "message.created" and d["role"] == "character":
                        got = True
                        print(f"   {ch['name']}: {d['text']}   ({time.perf_counter() - t0:.1f}s)")
                    elif e["type"] == "generation.failed":
                        print("   [falló la generación]")
                        stop = True
                    elif e["type"] == "character.state" and got and d["phase"] in ("AVAILABLE", "BUSY", "SLEEPING", "OFFLINE_SIMULATED"):
                        stop = True
                if stop or time.perf_counter() - t0 > 120:
                    break


asyncio.run(main())
