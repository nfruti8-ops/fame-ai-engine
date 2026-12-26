# Rendimiento medido

Máquina: 4 núcleos Xeon virtuales (AMX, AVX-512), 15.7 GB de RAM, **sin GPU**. Modelo Gemma 4 E4B Q4_0 en llama.cpp con 2 ranuras. API, worker, base y modelo comparten esa máquina. 23 de diciembre de 2026.

## Con el modelo real

Cada conversación envía un mensaje, espera la respuesta completa y envía el siguiente, sin pausas simuladas.

| Conversaciones a la vez | Turnos medidos | Primera burbuja, mediana | Peor caso | Turnos por minuto | Errores |
|---|---|---|---|---|---|
| 1 | 8 | 9.8 s | 14.7 s | 6.0 | 0 |
| 2 | 10 | 21.1 s | 24.3 s | 6.8 | 0 |
| 4 | 10 | 27.5 s | 49.9 s | 6.4 | 0 |
| 8 | 18 | 44.6 s | 57.9 s | 9.4 | 0 |

Son pocos turnos por nivel: la mediana orienta, y un p95 o p99 con estas muestras no significaría nada, por eso se da el peor caso.

**Lectura:** la CPU está al 93–96 % desde la primera conversación. Este equipo sirve para desarrollar y probar con una o dos personas escribiendo a la vez. **No sirve para abrir la app al público**: hace falta GPU.

Por generación, en las 48 respuestas de esa prueba:

| Métrica | p50 | p95 |
|---|---|---|
| Primer token (TTFT) | 2.3 s | 12.8 s |
| Inferencia completa | 10.4 s | 22.9 s |
| Búsqueda en memoria | – | 7.4 ms |

Velocidad media 5.6 tokens/s por ranura con carga mixta (8–9 con una sola). Contexto medio 1,388 tokens, 1,046 de ellos en caché. 1.02 intentos por respuesta.

| Memoria RAM | |
|---|---|
| Modelo (con `--cache-ram 1024`) | 3.7–4.5 GiB |
| API / worker | 76 / 64 MiB |
| PostgreSQL / Redis | 31 / 4 MiB |

Sin limitar la caché, el proceso del modelo llegó a 9.9 GB.

## Servidor de la app con el motor de plática 3

La tabla de arriba es del motor completo con base de datos. El servidor de la app (`apps/nube`) atiende a un solo teléfono y de uno en uno. En la misma máquina, el 26 de diciembre de 2026:

| | Modelo chico, motor anterior | Modelo grande, motor nuevo |
|---|---|---|
| Un turno: mediana / 95 % | 4.1 / 7.1 s | 13.6 / 29.0 s |
| Primer mensaje en pantalla (1 prueba) | — | 7.5 s |
| Memoria del contenedor | — | 10.5 GiB de 14 |

Al encender, el servidor mide un turno; si el primer mensaje del grande pasa de 20 s, usa el chico. Detalles en [EVALUATION.md](EVALUATION.md#motor-de-plática-3).

## Objetivos

| Objetivo inicial | Resultado en esta CPU |
|---|---|
| Aceptar un mensaje en menos de 0.3 s (p95) | cumple hasta 10 conversaciones sin pausas; 0.8 s con 50 |
| Buscar recuerdos en menos de 50 ms (p95) | cumple: 7.4 ms |
| Errores por debajo del 1 % | cumple: 0 en ambas pruebas finales |
| Primera burbuja en menos de 8 s (mediana, 1 conversación) | **no cumple: 9.8 s** |
| Primera burbuja en menos de 8 s con 20 conversaciones | **no alcanzable sin GPU** |

VRAM: no aplica, no hay GPU.

## Solo el motor

Para saber si el motor aguantaría una GPU, se sustituyó la inferencia por un servidor que contesta a los 0.2 s. **No es IA y no dice nada de calidad ni de velocidad del modelo**: mide API, cola, base y entrega.

| Conversaciones a la vez | Turnos/s | Primera burbuja p50 | p95 | Aceptar mensaje p95 | Errores |
|---|---|---|---|---|---|
| 10 | 11.3 | 0.9 s | 1.1 s | 0.19 s | 0 de 286 |
| 50 | 16.1 | 2.4 s | 5.8 s | 0.84 s | 0 de 429 |
| 100 | 15.3 | 3.4 s | 18.2 s | 1.51 s | 0 de 421 |
| 200 | 14.5 | 7.5 s | 18.8 s | 3.84 s | 0 de 395 |

Con un proceso de API y un worker, el motor se estabiliza en unos 15 turnos por segundo; a partir de 50 conversaciones sin pausas crece la espera. Alguien que chatea de verdad escribe cada varios segundos, no de inmediato, así que admite más personas que esas cifras, pero **no se ha probado con miles**.

La primera pasada de esta prueba falló en un 4 % de los turnos y destapó dos defectos, ya corregidos y con prueba de regresión: un interbloqueo en la base y el límite de 100 conexiones a Redis.

## Recuperación

| Situación | Resultado |
|---|---|
| `SIGKILL` al worker a media respuesta | la respuesta llega a los 32 s, sin duplicados |
| `docker compose down` y `up` | mismos mensajes, sesión y recuerdos |
| Arranque completo con la imagen ya construida | listo en menos de un minuto |

## Costo

El modelo propio no cobra por mensaje: el costo es el servidor. En este equipo una conversación de 20 turnos ocupó 3.4 minutos de máquina completa, así que cuesta unos 0.057 × el precio por hora de tu servidor. Con GPU hay que medirlo de nuevo.

## Repetir

```bash
.venv/bin/python evaluations/run_load.py --levels 1,2,4,8 --seconds 70 --out load_real
python tests/load/stub_inference.py 8099 0.2   # y la API y el worker con FAME_LLM_BASE_URL=http://127.0.0.1:8099/v1
.venv/bin/python evaluations/run_load.py --engine-only --levels 10,50,100,200 --seconds 25 --out load_engine_only
```

Datos crudos en `evaluations/reports/load_*.json`.
