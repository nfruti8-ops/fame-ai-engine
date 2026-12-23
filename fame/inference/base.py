from dataclasses import dataclass, field
from typing import Any, Protocol


@dataclass
class LLMRequest:
    messages: list[dict[str, str]]
    json_schema: dict[str, Any] | None = None
    max_tokens: int = 320
    temperature: float = 0.8
    seed: int | None = None


@dataclass
class LLMResult:
    text: str
    model: str
    ttft_ms: float
    total_ms: float
    queue_ms: float
    prompt_tokens: int | None = None
    cached_tokens: int | None = None
    completion_tokens: int | None = None
    tokens_per_s: float | None = None
    finish_reason: str | None = None
    extra: dict[str, Any] = field(default_factory=dict)


class LLMError(RuntimeError):
    """Fallo del servidor de inferencia. Nunca se sustituye por una respuesta escrita a mano."""


class LLMProvider(Protocol):
    name: str

    async def generate(self, request: LLMRequest) -> LLMResult: ...

    async def health(self) -> dict[str, Any]: ...

    async def aclose(self) -> None: ...
