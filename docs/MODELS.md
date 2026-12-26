# Selección del modelo

## Decisión

| Uso | Modelo | Licencia | Estado |
|---|---|---|---|
| **Principal (CPU)** | Gemma 4 E4B, cuantizado QAT Q4_0 (5.2 GB) | Apache 2.0 | integrado y probado de punta a punta |
| **Visión** | la pieza oficial del mismo modelo, `gemma-4-E4B-it-mmproj.gguf` (1 GB) | Apache 2.0 | integrada en `apps/nube`; el Test Studio no la usa |
| **Alternativo (GPU)** | Gemma 4 12B | Apache 2.0 | probado solo en CPU y pocas veces; muy lento sin GPU |

El motor habla con cualquier servidor propio con protocolo OpenAI (llama.cpp, vLLM): cambiar de modelo es cambiar `FAME_LLM_BASE_URL` y `FAME_LLM_MODEL`.

## Comparación medida

Máquina: 4 núcleos Xeon con AMX/AVX-512, 15 GB de RAM, **sin GPU**. llama.cpp, una ranura, 10 turnos en español mexicano con dos personajes. Es una muestra pequeña: sirve para descartar, no para ordenar con precisión.

| Modelo | Seg. por turno | Tokens/s | RAM | Lo observado |
|---|---|---|---|---|
| **Gemma 4 E4B** | 7.3 | 8–12 | 4.1 GiB | coherente, buen registro; a veces no entiende modismos |
| Gemma 4 E2B | 4.4 | 14.5 | 4.8 GiB | rápido, pero usa modismos sin sentido |
| Qwen3.5 4B | 8.3 | 8.5 | 6.3 GiB | comprensión floja del español informal |
| Ministral 3 8B | 28–31 | 3.5 | 8.2 GiB | agrega acotaciones tipo *sonríe* (solo 3 turnos) |
| Gemma 4 12B | 32–37 | 3.8 | 10.9 GiB | **el más natural** (solo 2 turnos) |

**Por qué E4B:** es el único que en esta máquina responde en tiempos de chat y con español aceptable. **Lo que se sacrifica:** comprensión. Con GPU conviene el 12B o mayor.

## Hardware

Solo la primera fila está medida. Las demás son estimaciones por tamaño de pesos y contexto: valídalas antes de comprar.

| Nivel | Modelo | Requisito | Capacidad |
|---|---|---|---|
| Pequeño | E4B Q4 | 4 núcleos, 8 GB de RAM libres | 1–2 conversaciones generando a la vez (medido, ver `PERFORMANCE.md`) |
| Mediano | 12B | GPU de 16 GB en 4 bits, 32 GB sin cuantizar | por medir |
| Mediano en CPU | 26B-A4B (mezcla de expertos, unos 4B activos) | 32 GB de RAM; no cupo en esta máquina | por medir; candidato interesante |
| Grande | 31B | GPU de 24 GB en 4 bits, 80 GB sin cuantizar | por medir |

## Ajustes que cambiaron el resultado

- `--reasoning off` y gramática propia: sin ellos, cerca de la mitad de los turnos gastaba hasta 35 s en un bloque de razonamiento.
- `--swa-full`: permite reutilizar el prefijo. Unos 1,050 de 1,300 tokens del prompt salen de la caché.
- Temperatura 0.7 y `top_p` 0.95.

## Entrenamiento propio

No se entrenó nada: la especificación pide evitarlo si no hace falta. Cuando haya conversaciones reales con consentimiento, el paso natural es un ajuste fino (LoRA) sobre el 12B con respuestas corregidas por personas mexicanas. Antes de eso, un modelo mayor en GPU dará más mejora con menos trabajo.
