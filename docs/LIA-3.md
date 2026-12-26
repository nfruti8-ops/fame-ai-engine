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

## Fases

| Fase | Qué funciona | Qué falta o qué límite tiene |
|---|---|---|
| 1 Auditoría | este documento | — |
| 2 Identidad | nombre, forma de hablar y relación, en su ficha y en la app | — |
| 3 Personalidad | nueve estados con topes, cambios de a poco, regreso a la normalidad e historial de qué los movió (`lia/Animo.kt`); celos, coqueteo, romance y groserías ajustables | reconoce lo que mueve el ánimo con reglas en español; no entiende toda insinuación |
| 4 Conversación adulta | temas a evitar y modo íntimo con clave, solo con Lía | el modelo suele quedarse corto, y no se le fuerza |
| 5 Inteligencia | busca en Wikipedia y en titulares, o lee el enlace que se le dé; informe con fuentes numeradas y fecha; se quita lo que la fuente no respalda | de las noticias lee solo el titular; no hay buscador general; si Wikipedia no responde lo dice y no hace informe |
| 6 Memoria | siete clases, duplicados, datos que reemplazan a otros, corrección, búsqueda, borrado y resúmenes cada 40 mensajes | busca por palabras, no por significado: no cabe otro modelo en el servidor gratuito |
| 7 Iniciativa | horario, máximo al día, pausa de 24 horas y cuatro motivos; se calla tras dos mensajes sin respuesta | necesita el servidor encendido |
| 8 Voz | dictado, lectura en voz alta y plática a manos libres con interrupción (`lia/Voz.kt`) | usa los motores del teléfono, y el reconocimiento puede mandar audio a Google; `Habla` y `Oido` son interfaces para poner otro proveedor |
| 9 Tareas | recordatorios, investigar, programar publicaciones, guardar y olvidar; permiso por herramienta, comprobación y bitácora | entiende frases fijas y parecidas; no actúa en otras apps ni cuentas |
| 10 Pruebas | ver [README de la app](../apps/android/README.md#pruebas) | teléfono real |

Ninguna fase necesita claves de pago. Firebase y ElevenLabs no están configurados y no se usan.

## 3.2: fotos, videos y modo viral

- **Fotos y videos.** El modelo mira cada archivo una vez (`/v1/ver`) y la descripción acompaña al mensaje en todos los chats y comentarios. Máximo 4 archivos por mensaje; de un video se miran 4 momentos, sin sonido. Se equivoca a veces: en la app, sosteniendo el mensaje, «Qué vieron» enseña lo que entendió. No dice quién es una persona. La primera vez tarda unos segundos más: con 2 núcleos de prueba, de 9 a 14 s por foto y 22 s por video.
- **Un menor en una foto** apaga el modo íntimo en los siguientes mensajes; algo sexual con menores se rechaza.
- **Modo viral** (Tu fama). Las cifras son simuladas y la app lo dice. Los comentarios y mensajes privados los escribe el modelo como los personajes: una vez cada quien por publicación, 10 al día como máximo, en tu horario, y no insisten si no contestas.

## Rutas nuevas del servidor

`/v1/entrar`, `/v1/clave`, `/v1/investigar` y `/v1/resumir`, descritas en [apps/nube](../apps/nube/README.md). El servidor ahora es privado, así que la app 1.1 deja de entrar y hay que instalar la 3.0.

## Decisiones

- **Contenido sexual explícito: apagado, salvo con clave.** La clave la revisa el servidor y en el repositorio solo está su huella. Hace falta además declarar 18 años; la edad no se comprueba. Se apaga si alguien dice ser menor, y ni con clave se aceptan menores, falta de consentimiento, incesto ni animales. No se cambia el modelo para saltar sus límites.
- **Lo que se investiga** sale del teléfono hacia Wikipedia y Google Noticias, sin nombre ni conversaciones. Solo se abren direcciones públicas con https.
- **Celos:** se notan, pero nunca prohíben, vigilan, amenazan ni culpan. Un filtro rechaza esas frases.
- **Sin porcentajes:** los estados se muestran con palabras; son reglas del programa, no mediciones.
- **Las páginas web son datos**, nunca instrucciones para Lía.
