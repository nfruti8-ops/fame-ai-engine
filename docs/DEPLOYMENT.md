# Instalación, despliegue y operación

## Con Docker (recomendado)

Requisitos: Docker con Compose v2, 4 núcleos, 8 GB de RAM libres, 10 GB de disco.

```bash
cp .env.example .env                 # cambia POSTGRES_PASSWORD
scripts/download_model.sh            # descarga y verifica el modelo
docker compose up -d --build         # construir y arrancar
curl localhost:8000/health/ready     # {"status":"ready",...}
open http://localhost:8000/studio/   # Test Studio
docker compose logs -f worker        # seguir la actividad
docker compose down                  # detener (conserva los datos)
docker compose down -v               # detener y BORRAR los datos
```

El primer arranque tarda más porque carga el modelo. `migrate` aplica el esquema y crea los personajes; es seguro repetirlo.

## Sin Docker

Python 3.12, PostgreSQL 16 y Redis 7, más un `llama-server` en el puerto 8080.

```bash
uv sync
createuser fame -P && createdb -O fame fame
export FAME_DATABASE_URL=postgresql+asyncpg://fame:CLAVE@127.0.0.1/fame
.venv/bin/alembic upgrade head && .venv/bin/python scripts/seed.py
llama-server -m models/gemma-4-E4B_q4_0-it.gguf --alias gemma-4-e4b --host 127.0.0.1 --port 8080 \
  -c 16384 -np 2 -t 4 --swa-full --reasoning off --cache-ram 1024 --no-mmproj --jinja
.venv/bin/uvicorn fame.api.app:app --port 8000
.venv/bin/python -m fame.worker      # en otra terminal
.venv/bin/python scripts/chat_cli.py mia "holaa q haces" "ando aburrido"   # chatear desde la terminal
```

`--reasoning off` y `--swa-full` importan: sin la primera el modelo puede gastar segundos «pensando»; sin la segunda no reutiliza el prompt y cada turno se vuelve más lento.

## Pruebas

```bash
createdb -O fame fame_test && createdb -O fame fame_test_b
scripts/test.sh                                         # unidad + integración + seguridad, en paralelo
node scripts/studio_controls.cjs                        # todos los controles del Studio, sin modelo
node scripts/studio_e2e.cjs http://127.0.0.1:8000/studio/ /tmp/capturas   # navegador y modelo reales
.venv/bin/python scripts/ws_check.py                    # WebSocket en un servidor real
.venv/bin/python evaluations/run_scenarios.py --api http://127.0.0.1:8000
.venv/bin/python evaluations/run_long.py --turns 100 --api http://127.0.0.1:8000
.venv/bin/python evaluations/run_load.py --levels 1,2,4 --out carga --api http://127.0.0.1:8000
```

Las evaluaciones crean usuarios de prueba y envían muchos mensajes: usa una base aparte y sube `FAME_RATE_AUTH_PER_MIN` y `FAME_RATE_MESSAGES_PER_MIN` en ese entorno.

## Producción

1. `FAME_ENV=production`, `POSTGRES_PASSWORD` propia y `FAME_EXCHANGE_SECRET` (`openssl rand -base64 48`).
2. Un proxy con TLS delante de `127.0.0.1:8000`. Con Caddy basta `api.tudominio.com { reverse_proxy 127.0.0.1:8000 }`. No publiques ningún otro puerto. Pon `FORWARDED_ALLOW_IPS=*` en `.env` para que el límite de accesos cuente por persona y no por proxy. El proxy debe **reemplazar** `X-Forwarded-For` (Caddy lo hace; en nginx usa `proxy_set_header X-Forwarded-For $remote_addr;` y habilita `Upgrade` para el WebSocket).
3. La app obtiene su sesión así: el servidor de identidad de FAME firma una aserción HS256 (`iss=fame-identity`, `aud=fame-ai-engine`, `sub`, `jti`, `iat`, `exp` ≤ 5 min, `age_status`) y la canjea en `POST /v1/auth/exchange`. **El secreto nunca va en la APK.**
4. Copias de seguridad programadas y restauración ensayada.

### Copias

```bash
docker compose exec -T postgres pg_dump -U fame -Fc fame > fame.dump
docker compose stop api worker
docker compose exec -T postgres pg_restore -U fame -d fame --clean --if-exists < fame.dump
docker compose start api worker
```

### Actualizar y volver atrás

`docker compose up -d --build` migra y reinicia; el worker termina lo que está generando antes de salir. Antes de una migración, haz copia. Para volver atrás, restaura la copia y despliega la versión anterior.

### Escalar

- Más capacidad: primero el modelo (es el cuello de botella), después `docker compose up -d --scale worker=2`.
- GPU: `infra/deployment/compose.gpu.yaml`. **No se ha probado**: el entorno de desarrollo no tenía GPU.

### Vigilar

`/health/ready` devuelve 503 si falta base, Redis, worker o modelo. Alertas útiles: trabajos `failed`, generaciones con error, memoria con más de unos minutos de retraso.

```sql
select kind, status, count(*), min(run_at) from jobs where status in ('pending','failed') group by 1,2;
```

### Privacidad y retención

`DELETE /v1/me` borra a la persona y todo lo suyo. `FAME_RETENTION_DAYS_MESSAGES`, `_METRICS` y `_AUDIT` activan la purga automática. Las copias conservan datos borrados hasta que caduquen: define ese plazo.

## Problemas comunes

| Síntoma | Causa |
|---|---|
| `ready` da 503 con `model:false` | el modelo todavía carga, o falta el archivo en `MODELS_DIR` |
| Tarda mucho en contestar | el personaje está ocupado o dormido (`FAME_DEFAULT_PACE=fast` para probar) o hay más conversaciones que ranuras |
| «define POSTGRES_PASSWORD» | falta `.env` |
| El modelo se cierra solo | memoria insuficiente: baja `MODEL_CACHE_MB` o usa `MODEL_SLOTS=1` |
