"""Comprueba el WebSocket contra un servidor en marcha: orden de eventos, reanudación, ticket de un solo uso y rechazo sin ticket."""

import asyncio
import json
import sys
import uuid

import httpx
import websockets


async def main(api: str) -> None:
    ws = api.replace("http", "ws", 1)
    async with httpx.AsyncClient(base_url=api, trust_env=False, timeout=30) as c:
        r = await c.post("/v1/auth/dev-session", json={"username": f"ws-{uuid.uuid4().hex[:10]}", "display_name": "Alex"})
        c.headers["Authorization"] = f"Bearer {r.json()['token']}"
        await c.patch("/v1/settings", json={"user": {"pace": "instant"}})
        ch = (await c.get("/v1/characters")).json()[0]
        cid = (await c.post("/v1/conversations", json={"character_id": ch["id"]})).json()["id"]
        t = (await c.post(f"/v1/conversations/{cid}/ws-ticket")).json()
        url = f"{ws}/v1/ws?ticket={t['ticket']}&after={t['cursor']}"
        seen = []
        async with websockets.connect(url, proxy=None) as s:
            await c.post(f"/v1/conversations/{cid}/messages", json={"text": "holaa", "client_message_id": uuid.uuid4().hex})
            while True:
                e = json.loads(await asyncio.wait_for(s.recv(), 120))
                seen.append(e)
                print("  ", e["type"], e.get("data", {}).get("phase") or e.get("data", {}).get("text", ""))
                if e["type"] == "message.created" and e["data"]["role"] == "character":
                    break
        for name, u in (("ticket reutilizado", url), ("sin ticket", f"{ws}/v1/ws")):
            try:
                async with websockets.connect(u, proxy=None) as s:
                    await s.recv()
                raise SystemExit(f"FALLO: {name} aceptado")
            except (websockets.exceptions.InvalidStatus, websockets.exceptions.ConnectionClosed) as e:
                print(f"OK {name}: rechazado ({type(e).__name__})")
        t2 = (await c.post(f"/v1/conversations/{cid}/ws-ticket")).json()
        async with websockets.connect(f"{ws}/v1/ws?ticket={t2['ticket']}&after={seen[2]['id']}", proxy=None) as s:
            again = [json.loads(await asyncio.wait_for(s.recv(), 10))["id"] for _ in seen[3:]]
        assert again == [e["id"] for e in seen[3:]], "la reanudación perdió o desordenó eventos"
        print(f"OK reanudación desde un cursor: {len(again)} eventos, mismos IDs y orden")


asyncio.run(main(sys.argv[1] if len(sys.argv) > 1 else "http://127.0.0.1:8000"))
