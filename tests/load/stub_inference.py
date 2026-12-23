"""SUSTITUTO de inferencia para medir SOLO la capacidad del motor (API, cola, base, entrega).

NO es una IA y no forma parte del producto: ningún resultado obtenido con él habla de calidad ni de velocidad del modelo.
Uso: python tests/load/stub_inference.py 8099 [segundos_por_respuesta]
"""

import asyncio
import itertools
import json
import sys

import uvicorn
from fastapi import FastAPI, Request
from fastapi.responses import StreamingResponse

app = FastAPI()
DELAY = float(sys.argv[2]) if len(sys.argv) > 2 else 0.2
n = itertools.count()
WORDS = "lluvia mercado bici ventana guitarra camión tarea montaña receta sombra puerto vecino cine libro nube".split()


@app.get("/v1/models")
async def models():
    return {"data": [{"id": "stub-sin-ia"}]}


@app.post("/v1/chat/completions")
async def chat(req: Request):
    body = await req.json()
    k = next(n)
    w = [WORDS[(k // 15**i) % 15] for i in range(3)]
    memory = '"memories"' in body["messages"][0]["content"]
    plan = {"memories": []} if memory else {"user_tone": "neutral", "style": "casual", "messages": [f"stub {k} {' '.join(w)}", f"segunda {w[1]} {k}"], "should_continue": False}

    async def out():
        await asyncio.sleep(DELAY)
        yield "data: " + json.dumps({"choices": [{"delta": {"content": json.dumps(plan)}, "finish_reason": "stop"}]}) + "\n\n"
        yield "data: " + json.dumps({"choices": [], "usage": {"prompt_tokens": 1, "completion_tokens": 1}}) + "\n\ndata: [DONE]\n\n"

    return StreamingResponse(out(), media_type="text/event-stream")


if __name__ == "__main__":
    uvicorn.run(app, host="127.0.0.1", port=int(sys.argv[1]), log_level="warning")
