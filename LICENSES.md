# Licencias de terceros

| Componente | Licencia |
|---|---|
| Gemma 4 E4B, 26B-A4B y 12B (pesos, no incluidos en el repositorio) | Apache-2.0 |
| multilingual-e5-small (pesos, no incluidos en el repositorio) | MIT |
| llama.cpp | MIT |
| Node.js (solo `apps/nube`) | MIT |
| @noble/post-quantum, @noble/curves, @noble/hashes (dentro de `apps/android-prueba/www/pq.js`) | MIT |
| Kotlin, Jetpack Compose y AndroidX, kotlinx.serialization (dentro de `apps/android`) | Apache-2.0 |
| Bouncy Castle (dentro de `apps/android`) | MIT |
| Inter (tipografía, dentro de `apps/android`; texto en `assets/OFL-Inter.txt`) | SIL OFL 1.1 |
| vLLM (opcional) | Apache-2.0 |
| PostgreSQL | PostgreSQL License |
| Redis 7.4 (imagen `redis:7-alpine`) | RSALv2 / SSPLv1: libre para uso propio, no para revenderlo como servicio. Valkey (BSD) es un reemplazo directo |
| FastAPI, Pydantic, SQLAlchemy, Alembic, redis-py, PyJWT, PyYAML, uvloop, httptools, Mako | MIT |
| Uvicorn, Starlette, httpx, httpcore, websockets, click, idna, MarkupSafe | BSD-3-Clause |
| asyncpg, tzdata, opentelemetry-api | Apache-2.0 |
| certifi | MPL-2.0 (sin modificar) |
| greenlet | MIT y PSF-2.0 |

Versiones exactas en `uv.lock`. Solo desarrollo: pytest, pytest-asyncio, ruff, Playwright; en `apps/android`, JUnit, Robolectric y Roborazzi.

Los personajes, sus historias, los escenarios de evaluación y, en `apps/android`, los sonidos, iconos y retratos son originales de este proyecto.
