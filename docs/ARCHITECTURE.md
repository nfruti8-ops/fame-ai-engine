# Arquitectura

> La app de Android no usa este motor, sino el de `apps/nube`: ver [LÍA 3.0](LIA-3.md#33-motor-de-plática-3).

```
App FAME (futura) / Test Studio
        │  HTTPS + WebSocket (solo lectura, ticket de un uso)
        ▼
   API FastAPI ──────► PostgreSQL  (conversaciones, memoria, relación, cola de trabajos)
        │                  ▲
        ▼                  │
      Redis  ◄───────── Worker ──────► Servidor de inferencia propio (llama.cpp / vLLM)
 (eventos, límites)                     red interna, sin puerto publicado
```

La API nunca genera texto: guarda el mensaje, encola la lectura y responde `202`. El worker lee, genera, valida, planifica y entrega.

## Flujo de un turno

1. La API autentica, limita, valida y guarda el mensaje (`client_message_id` lo hace idempotente).
2. Se analiza la entrada: crisis, señales de minoría de edad, inyección, hostilidad.
3. Se incrementa `turn_version`. Lo que se estuviera generando para la versión anterior queda obsoleto.
4. El motor de tiempos calcula cuándo «lee» el personaje, según su agenda, confianza y si ya estaban platicando.
5. Llegada esa hora, el worker marca leído y encola la generación.
6. Se arma el contexto: reglas, ficha, historial reciente, resumen, recuerdos pertinentes, emoción, relación, momento del día.
7. El modelo devuelve un plan compacto con gramática forzada: tono de la persona, estilo y de 1 a 4 burbujas.
8. Se valida: JSON, longitud, repetición, fugas, contacto, humanidad fingida, chantaje emocional, romance no permitido. Un reintento con corrección; si vuelve a fallar, el turno se marca fallido y la persona puede reintentar. **Nunca se inventa una respuesta enlatada.**
9. El estilizador aplica la ortografía de chat de cada personaje (determinista).
10. Se descarta si `turn_version` cambió. Si no, se guardan las burbujas con su hora de escritura y entrega, y se actualizan emoción y relación por reglas.
11. El carril de entrega envía cada burbuja a su hora, con su propio ID, estado y evento.
12. En segundo plano: extracción de memoria, resumen y posibles iniciativas.

Ningún worker duerme para simular una pausa: los tiempos son marcas en la base, y un carril avanza lo vencido. Por eso un reinicio no pierde nada.

## Quién decide qué

| Decide el modelo | Decide el backend |
|---|---|
| Texto de las burbujas | Horarios, estados, IDs, orden |
| Etiqueta de tono (lista cerrada) | Cuánto vale esa etiqueta en confianza y afinidad |
| Candidatos a recuerdo, con cita textual | Si la cita existe de verdad, si es sensible, si contradice otro recuerdo |
| — | Etapa de relación, romance, edad, consentimiento, límites |

## Módulos

| Ruta | Responsabilidad |
|---|---|
| `fame/api` | Endpoints, autenticación, cabeceras, WebSocket |
| `fame/conversation` | Orquestador, contexto, validación del plan, cola, eventos, entrega |
| `fame/personality`, `characters/` | Fichas en YAML, prompt, ajustes con límites, estilizador |
| `fame/life` | Agenda semanal, sueño, sucesos y energía de cada personaje |
| `fame/timing` | Cálculo puro de lectura, escritura y pausas |
| `fame/emotions`, `fame/relationships` | Estados deterministas y auditables |
| `fame/memory` | Extracción con evidencia, búsqueda, corrección, fechas relativas |
| `fame/initiative` | Mensajes espontáneos con motivo, consentimiento y freno |
| `fame/safety` | Reglas de contenido, sesiones, límites de uso |
| `fame/inference` | Interfaz `LLMProvider` y cliente para servidores propios |
| `fame/voice_contracts` | Interfaces de voz (sin implementación) |

## Base de datos

23 tablas; el esquema completo está en `fame/db/models.py` y la migración en `database/migrations/versions/`.

| Grupo | Tablas |
|---|---|
| Personas | `users`, `auth_sessions`, `user_preferences` |
| Personajes (compartido) | `characters`, `character_personalities`, `character_schedules`, `character_world_events`, `simulation_events` |
| Por persona y personaje | `relationship_states`, `relationship_events`, `character_emotional_states`, `character_configurations`, `memories`, `memory_revisions`, `pending_initiatives` |
| Conversación | `conversations`, `messages`, `message_delivery_jobs`, `conversation_summaries` |
| Operación | `jobs`, `model_versions`, `generation_metrics`, `audit_events` |

La agenda y los sucesos de un personaje son iguales para todo el mundo; lo que sabe o siente por ti, no: cada consulta filtra por persona y personaje.

## Decisiones que se apartan de la especificación

- **Un paquete `fame/` en lugar de `services/*` separados.** La especificación permite simplificar. Son módulos con fronteras claras, pero un solo despliegue: separarlos en procesos añadiría red y fallos parciales sin ganancia a esta escala. API, worker e inferencia sí son procesos independientes.
- **La cola vive en PostgreSQL, no en Redis.** El trabajo se encola en la misma transacción que guarda el mensaje, así que no puede quedar un mensaje sin respuesta por un fallo entre ambos. Redis lleva eventos y límites; perderlo no pierde conversaciones.
- **Memoria con búsqueda de texto (`pg_trgm`, `unaccent`), sin vectores.** Es lo que pide la especificación para empezar. `pgvector` encaja después en `memory/store.py`.
- **Gramática GBNF en vez de `response_format` con llama.cpp.** Con el esquema JSON del servidor, el modelo abría un bloque de razonamiento en alrededor de la mitad de los turnos y gastaba hasta 35 s. Con gramática propia no ocurrió en 16 de 16.
- **Ortografía de chat por código.** Al pedir al modelo pequeño que abreviara, perdía gramática. Ahora escribe español correcto y un paso determinista aplica «q», «tmb», minúsculas y alargamientos, según el personaje.
- **La memoria cede el modelo al chat, con tope** (`FAME_BACKGROUND_MAX_WAIT_S`, 45 s). Sin tope, una charla continua impedía guardar recuerdos; se detectó durante la evaluación.
