# LÍA 3.0: auditoría y plan

## Qué hay hoy

| Pieza | Tecnología | Dónde |
|---|---|---|
| App | Kotlin, Compose (`foundation`), sin bibliotecas de red ni de base de datos; Android 9 o posterior | `apps/android` |
| Servidor de la app | Node sin dependencias, en Docker: `motor` (modelo y llave, sin red) y `puerta` (red, sin llave) | `apps/nube` |
| Lógica de respuesta | JavaScript, compartida con las pruebas | `apps/android-prueba/www/motor.js` |
| Modelo | Gemma 4 E4B en llama.cpp, 4096 tokens de contexto, solo CPU | `docs/MODELS.md` |
| Motor completo (servidor propio, con cuentas) | Python, FastAPI, PostgreSQL | `fame/` |
| Personajes | YAML, una sola fuente para los dos motores | `characters/` |

La app **no** usa el motor de Python: el servidor gratuito no alcanza para él. Las conversaciones, recuerdos y ajustes viven en archivos JSON del teléfono; el servidor no guarda nada. LÍA 3.0 se construye sobre la app y `apps/nube`, y conserva esa separación.

## Qué se conserva

Conversación con modelo propio, cifrado de extremo a extremo, detección de crisis y de menores, recuerdos por personaje, los otros cinco personajes, grupos, feed, historias, estudio, teclado, publicaciones programadas, notificaciones y las pruebas de todo ello. Lo de MÍA pasa a LÍA con el mismo identificador interno (`mia`), para no perder chats.

## Problemas encontrados

| Problema | Consecuencia | Fase |
|---|---|---|
| Sin estado emocional guardado: los celos dependen solo de los últimos mensajes | no hay continuidad de ánimo | 3 |
| La relación no evoluciona ni se puede ajustar | misma intensidad siempre | 3 y 4 |
| Los recuerdos son frases literales buscadas por palabras; no se corrigen ni se separan por tipo | olvida o repite | 6 |
| El motor no tiene internet, por diseño | no puede investigar | 5 |
| Límites de horario y frecuencia fijos en el código | la persona no los controla | 7 |
| Sin voz | la pantalla de llamada lo dice | 8 |
| Codespaces se apaga solo y cambia de estado | sin servidor no hay mensajes nuevos | sin solución gratuita |
| La edad es la que declara la persona | ver fase 4 | 4 |

## Plan

| Fase | Qué se hace | Con qué | Estado |
|---|---|---|---|
| 1 Auditoría | este documento | — | hecha |
| 2 Identidad | nombre, voz, pareja, en ficha y app | YAML | hecha |
| 3 Personalidad | nueve estados con límites, cambio gradual, historial y ajustes | en el teléfono; el servidor recibe solo una descripción | pendiente |
| 4 Conversación adulta | niveles de coqueteo, romance y sensualidad, temas a evitar | motor actual | pendiente |
| 5 Inteligencia | buscar y leer páginas públicas, citar la dirección real | el teléfono descarga; el modelo resume | pendiente |
| 6 Memoria | tipos, resúmenes, corrección, duplicados, borrado | archivos actuales | pendiente |
| 7 Proactividad | horas de silencio, frecuencia, pausa y categorías | `JobScheduler`; la base ya funciona | parcial |
| 8 Voz | dictado, lectura en voz alta y manos libres | motores de voz de Android | pendiente |
| 9 Automatización | registro de herramientas, permisos y bitácora; recordatorios y publicaciones | en el teléfono | pendiente |
| 10 Pruebas | batería completa y emulador | Robolectric | en cada fase |

Ninguna fase necesita claves de pago. Firebase y ElevenLabs no están configurados y no se usan.

## Decisiones

- **Contenido sexual explícito: apagado.** La edad es declarada, no comprobada, y el servidor lo puede usar cualquiera que conozca la dirección. Sí hay coqueteo y romance adultos, con corte de escena.
- **Celos:** se notan, pero nunca prohíben, vigilan, amenazan ni culpan. Un filtro rechaza esas frases.
- **Sin porcentajes:** los estados se muestran con palabras; son reglas del programa, no mediciones.
- **Las páginas web son datos**, nunca instrucciones para Lía.
