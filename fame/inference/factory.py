from fame.config import get_settings
from fame.inference.base import LLMProvider
from fame.inference.openai_compatible import OpenAICompatibleProvider

_provider: LLMProvider | None = None


def get_provider() -> LLMProvider:
    global _provider
    if _provider is None:
        s = get_settings()
        _provider = OpenAICompatibleProvider(
            s.llm_base_url,
            s.llm_model,
            api_key=s.llm_api_key.get_secret_value() if s.llm_api_key else None,
            timeout_s=s.llm_timeout_s,
            max_concurrency=s.llm_max_concurrency,
            structured=s.llm_structured,
            allowed_hosts={h.strip() for h in s.llm_allowed_hosts.split(",") if h.strip()},
        )
    return _provider


def set_provider(p: LLMProvider | None) -> None:
    """Punto de inyección para pruebas."""
    global _provider
    _provider = p
