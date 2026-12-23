"""Cliente para un servidor de inferencia PROPIO con protocolo OpenAI (llama.cpp, vLLM).

Se niega a hablar con hosts públicos: la regla «sin APIs comerciales» se cumple en código, no por promesa.
"""

import asyncio
import ipaddress
import json
import socket
import time
from typing import Any
from urllib.parse import urlsplit

import httpx

from fame.inference.base import LLMError, LLMRequest, LLMResult
from fame.inference.gbnf import to_gbnf


class PublicHostError(RuntimeError):
    pass


async def assert_private_host(url: str, allowed: set[str]) -> None:
    host = urlsplit(url).hostname or ""
    if host in allowed:
        return
    try:
        infos = await asyncio.get_running_loop().getaddrinfo(host, None, type=socket.SOCK_STREAM)
    except socket.gaierror as e:
        raise LLMError(f"no se resuelve el host de inferencia: {host}") from e
    for info in infos:
        ip = ipaddress.ip_address(info[4][0])
        if not (ip.is_private or ip.is_loopback):
            raise PublicHostError(f"{host} resuelve a una IP pública; la inferencia debe estar en red privada")


class OpenAICompatibleProvider:
    name = "openai-compatible-selfhosted"

    def __init__(
        self,
        base_url: str,
        model: str,
        *,
        api_key: str | None = None,
        timeout_s: float = 90,
        max_concurrency: int = 2,
        allowed_hosts: set[str] | None = None,
        structured: str = "gbnf",
    ):
        self.base_url, self.model = base_url.rstrip("/"), model
        self._allowed = allowed_hosts or set()
        self._structured = structured
        self._sem = asyncio.Semaphore(max_concurrency)
        self._checked = False
        headers = {"Authorization": f"Bearer {api_key}"} if api_key else {}
        # trust_env=False: el tráfico de inferencia nunca sale por un proxy.
        self._http = httpx.AsyncClient(
            headers=headers,
            trust_env=False,
            timeout=httpx.Timeout(timeout_s, connect=5),
            limits=httpx.Limits(max_connections=max_concurrency + 4),
        )

    async def _guard(self) -> None:
        if not self._checked:
            await assert_private_host(self.base_url, self._allowed)
            self._checked = True

    async def generate(self, request: LLMRequest) -> LLMResult:
        await self._guard()
        body: dict[str, Any] = {
            "model": self.model,
            "messages": request.messages,
            "max_tokens": request.max_tokens,
            "temperature": request.temperature,
            "top_p": 0.95,
            "stream": True,
            "stream_options": {"include_usage": True},
            "chat_template_kwargs": {"enable_thinking": False},
        }
        if request.seed is not None:
            body["seed"] = request.seed
        if request.json_schema and self._structured == "gbnf":
            body["grammar"] = to_gbnf(request.json_schema)
        elif request.json_schema:
            body["response_format"] = {
                "type": "json_schema",
                "json_schema": {"name": "plan", "schema": request.json_schema, "strict": True},
            }
        queued = time.perf_counter()
        async with self._sem:
            start = time.perf_counter()
            try:
                return await self._stream(body, start, (start - queued) * 1000)
            except (httpx.HTTPError, json.JSONDecodeError, KeyError) as e:
                raise LLMError(f"inferencia fallida: {type(e).__name__}") from e

    async def _stream(self, body: dict, start: float, queue_ms: float) -> LLMResult:
        parts: list[str] = []
        ttft = finish = None
        usage: dict[str, Any] = {}
        timings: dict[str, Any] = {}
        async with self._http.stream("POST", f"{self.base_url}/chat/completions", json=body) as r:
            if r.status_code != 200:
                detail = (await r.aread())[:300].decode(errors="replace")
                raise LLMError(f"servidor de inferencia respondió {r.status_code}: {detail}")
            async for line in r.aiter_lines():
                if not line.startswith("data:"):
                    continue
                data = line[5:].strip()
                if data == "[DONE]":
                    break
                chunk = json.loads(data)
                if "error" in chunk:
                    raise LLMError(f"error del modelo: {str(chunk['error'])[:200]}")
                usage = chunk.get("usage") or usage
                timings = chunk.get("timings") or timings
                for ch in chunk.get("choices", []):
                    delta = ch.get("delta") or {}
                    if delta.get("reasoning_content") and not parts:
                        raise LLMError("el modelo abrió un bloque de razonamiento; se corta para no malgastar tiempo")
                    piece = delta.get("content")
                    if piece:
                        ttft = ttft or time.perf_counter()
                        parts.append(piece)
                    finish = ch.get("finish_reason") or finish
        end = time.perf_counter()
        if not parts:
            raise LLMError("el modelo no devolvió texto")
        completion = usage.get("completion_tokens")
        gen_s = end - (ttft or start)
        return LLMResult(
            text="".join(parts),
            model=self.model,
            ttft_ms=((ttft or end) - start) * 1000,
            total_ms=(end - start) * 1000,
            queue_ms=queue_ms,
            prompt_tokens=usage.get("prompt_tokens"),
            cached_tokens=timings.get("cache_n", (usage.get("prompt_tokens_details") or {}).get("cached_tokens")),
            completion_tokens=completion,
            tokens_per_s=round(completion / gen_s, 2) if completion and gen_s > 0 else None,
            finish_reason=finish,
        )

    async def health(self) -> dict[str, Any]:
        await self._guard()
        try:
            r = await self._http.get(f"{self.base_url}/models", timeout=4)
            r.raise_for_status()
            return {"ok": True, "models": [m["id"] for m in r.json().get("data", [])]}
        except (httpx.HTTPError, KeyError, ValueError) as e:
            return {"ok": False, "error": type(e).__name__}

    async def aclose(self) -> None:
        await self._http.aclose()
