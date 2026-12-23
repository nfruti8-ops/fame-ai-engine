"""Configuración central. Todo se lee de variables de entorno con prefijo FAME_."""

from functools import lru_cache
from pathlib import Path
from typing import Literal

from pydantic import Field, SecretStr, model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict

ROOT = Path(__file__).resolve().parent.parent


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_prefix="FAME_", env_file=".env", extra="ignore")

    env: Literal["development", "test", "production"] = "development"
    database_url: str = "postgresql+asyncpg://fame:fame_dev_only@127.0.0.1:5432/fame"
    redis_url: str = "redis://127.0.0.1:6379/0"
    characters_dir: Path = ROOT / "characters"
    studio_dir: Path = ROOT / "apps" / "test-studio"
    studio_enabled: bool = True

    # Inferencia autohospedada
    llm_base_url: str = "http://127.0.0.1:8080/v1"
    llm_model: str = "gemma-4-e4b"
    llm_revision: str = "4b4a2c1d584be7264f87aac328a1bc739ce81b6c"
    llm_structured: Literal["gbnf", "json_schema"] = "gbnf"  # gbnf: llama.cpp · json_schema: vLLM
    llm_api_key: SecretStr | None = None
    llm_timeout_s: float = 90.0
    llm_max_concurrency: int = Field(2, ge=1, le=256)
    llm_temperature: float = Field(0.7, ge=0, le=2)
    llm_max_tokens: int = Field(320, ge=32, le=2048)
    llm_allowed_hosts: str = ""  # nombres internos extra permitidos, separados por coma

    # Contexto
    history_max_messages: int = 24
    history_step: int = 8
    summary_every_messages: int = 24
    memory_top_k: int = 6

    # Sesiones y autenticación
    session_ttl_hours: int = 24 * 7
    ws_ticket_ttl_s: int = 30
    exchange_secret: SecretStr | None = None
    exchange_issuer: str = "fame-identity"
    exchange_audience: str = "fame-ai-engine"

    # Límites
    max_message_chars: int = 2000
    max_body_bytes: int = 32_768
    rate_messages_per_min: int = 30
    rate_requests_per_min: int = 300
    rate_auth_per_min: int = 20
    max_pending_user_messages: int = 12
    max_conversations_per_user: int = 50
    max_live_chats: int = 2000  # chats abiertos a la vez por proceso de API (una conexión de Redis cada uno)

    # Conversación
    default_pace: Literal["instant", "fast", "normal", "realistic"] = "normal"
    turn_debounce_ms: int = 900
    worker_poll_ms: int = 150
    job_lease_s: int = 30  # el worker lo renueva mientras vive; si muere, otro retoma el trabajo pasado este tiempo
    job_max_attempts: int = 4
    background_max_wait_s: int = 45  # la memoria cede ante el chat, pero no más de esto

    # Funciones adultas: desactivadas salvo decisión explícita del operador
    adult_intimacy_enabled: bool = False

    # Retención (0 = sin purga automática)
    retention_days_messages: int = 0
    retention_days_metrics: int = 90
    retention_days_audit: int = 365

    @property
    def is_production(self) -> bool:
        return self.env == "production"

    @property
    def dev_tools(self) -> bool:
        return self.env in ("development", "test")

    @model_validator(mode="after")
    def _production_guards(self):
        if self.is_production:
            if not self.exchange_secret or len(self.exchange_secret.get_secret_value()) < 32:
                raise ValueError("FAME_EXCHANGE_SECRET (>=32 caracteres) es obligatorio en producción")
            if "fame_dev_only" in self.database_url:
                raise ValueError("No uses la contraseña de desarrollo de la base de datos en producción")
        return self


@lru_cache
def get_settings() -> Settings:
    return Settings()
