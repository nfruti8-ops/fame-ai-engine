# Selección del modelo

## Decisión

| Uso | Modelo | Licencia | Estado |
|---|---|---|---|
| **Principal (CPU)** | Gemma 4 E4B, cuantizado QAT Q4_0 (5.2 GB) | Apache 2.0 | integrado y probado de punta a punta |
| **Principal de la app (16 GB de RAM)** | Gemma 4 26B-A4B, cuantizado UD-Q2_K_XL (10.5 GB) | Apache 2.0 | en `apps/nube`; ver «Modelo grande» |
| **Llamadas de la app (opcional, apagado; pide 22 GB de RAM o más)** | Gemma 4 E2B, cuantizado QAT Q4_0 (3.3 GB) | Apache 2.0 | en `apps/nube`, junto al grande; solo habla por teléfono, ver `ENTREGA.md` 3.8 |
| **Buscador de recuerdos** | multilingual-e5-small, Q8 (0.13 GB) | MIT | en `apps/nube` |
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

## Modelo grande

Una mezcla de expertos usa solo unos 4 mil millones de sus 26 mil millones de parámetros en cada palabra, así que corre en CPU. En la misma máquina, con el motor de plática 3:

| Variante | Archivo | Escribe | Lee | Un turno |
|---|---|---|---|---|
| E4B Q4_0 (el chico) | 5.2 GB | 14 tokens/s | 170–180 | 5 a 8 s |
| 26B-A4B UD-IQ3_XXS | 11.4 GB | 5.3–5.9 | 47–62 | 16 a 20 s |
| **26B-A4B UD-Q2_K_XL** | 10.5 GB | 6.1–6.3 | 55–67 | 13 a 16 s |

La predicción de varias palabras (`draft-mtp`) no ayudó: acertó 4 de cada 10 y escribió a 4.4–5.3 tokens/s.

## Buscador de recuerdos

24 recuerdos y 24 preguntas dichas con otras palabras, entre 44 frases: ¿el recuerdo correcto queda entre los tres primeros?

| Modelo | Entre los 3 primeros | ms por frase | RAM |
|---|---|---|---|
| Solo palabras (motor anterior; llega al modelo) | 2 | — | — |
| bge-m3 (MIT) | 11 | 25 | 490 MB |
| granite-embedding-278m | 12 | 11 | 241 MB |
| **multilingual-e5-small** | 13 | 4 | 166 MB |
| embeddinggemma-300m | 14 | 11 | 406 MB |
| embeddinggemma-2 | 14 | 22 | 299 MB |
| Qwen3-Embedding-0.6B | 15 | 26 | 795 MB |

Se eligió el que casi empata y cuesta menos. Ninguno basta solo: se combina con palabras y se mandan 7 recuerdos, no 3.

## Hardware

Solo la primera fila está medida. Las demás son estimaciones por tamaño de pesos y contexto: valídalas antes de comprar.

| Nivel | Modelo | Requisito | Capacidad |
|---|---|---|---|
| Pequeño | E4B Q4 | 4 núcleos, 8 GB de RAM libres | 1–2 conversaciones generando a la vez (medido, ver `PERFORMANCE.md`) |
| Mediano | 12B | GPU de 16 GB en 4 bits, 32 GB sin cuantizar | por medir |
| Mediano en CPU | 26B-A4B (mezcla de expertos, unos 4B activos) | 16 GB de RAM en 2 bits; 32 GB en 4 bits | medido en 2 bits, ver «Modelo grande» |
| Grande | 31B | GPU de 24 GB en 4 bits, 80 GB sin cuantizar | por medir |

## Ajustes que cambiaron el resultado

- `--reasoning off` y gramática propia: sin ellos, cerca de la mitad de los turnos gastaba hasta 35 s en un bloque de razonamiento.
- `--swa-full`: permite reutilizar el prefijo. Unos 1,050 de 1,300 tokens del prompt salen de la caché.
- Temperatura 0.7 y `top_p` 0.95.

## Entrenamiento propio

No se entrenó nada: la especificación pide evitarlo si no hace falta. Cuando haya conversaciones reales con consentimiento, el paso natural es un ajuste fino (LoRA) sobre el 12B con respuestas corregidas por personas mexicanas. Antes de eso, un modelo mayor en GPU dará más mejora con menos trabajo.
