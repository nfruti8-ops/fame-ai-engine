# LÍA 3.0: auditoría y plan

## Qué hay hoy

| Pieza | Tecnología | Dónde |
|---|---|---|
| App | Kotlin, Compose (`foundation`), sin bibliotecas de red ni de base de datos; Android 9 o posterior | `apps/android` |
| Servidor de la app | Node sin dependencias, en Docker: `motor` (modelo y llave, sin red) y `puerta` (red, sin llave) | `apps/nube` |
| Lógica de respuesta | JavaScript, compartida con las pruebas | `apps/android-prueba/www/motor.js` |
| Lógica de plática | JavaScript, solo en el servidor (motor 3, desde la 3.3) | `apps/nube/platica.cjs` |
| Modelo | Gemma 4 26B-A4B en llama.cpp si la máquina tiene 16 GB de memoria; si no, Gemma 4 E4B. 8192 tokens de contexto, solo CPU | `docs/MODELS.md` |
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
| 4 Conversación adulta | temas a evitar y modo íntimo con clave, con el estilo de cada personaje y sin describir nada gráfico | la edad la declara la persona |
| 5 Inteligencia | busca en Wikipedia y en titulares, o lee el enlace que se le dé; informe con fuentes numeradas y fecha; se quita lo que la fuente no respalda | de las noticias lee solo el titular; no hay buscador general; si Wikipedia no responde lo dice y no hace informe |
| 6 Memoria | siete clases, duplicados, datos que reemplazan a otros, corrección, búsqueda, borrado y resúmenes cada 40 mensajes | al contestar, el servidor busca por significado y por palabras, también en la plática vieja y por fecha («anoche»); la pantalla de recuerdos busca por palabras |
| 7 Iniciativa | horario, máximo al día, pausa de 24 horas y cuatro motivos; se calla tras dos mensajes sin respuesta | necesita el servidor encendido |
| 8 Voz | dictado, lectura en voz alta y plática a manos libres con interrupción (`lia/Voz.kt`) | usa los motores del teléfono, y el reconocimiento puede mandar audio a Google; `Habla` y `Oido` son interfaces para poner otro proveedor |
| 9 Tareas | recordatorios, investigar, programar publicaciones, guardar y olvidar; permiso por herramienta, comprobación y bitácora | entiende frases fijas y parecidas; no actúa en otras apps ni cuentas |
| 10 Pruebas | ver [README de la app](../apps/android/README.md#pruebas) | teléfono real |

Ninguna fase necesita claves de pago. Firebase y ElevenLabs no están configurados y no se usan.

## 3.2: fotos, videos y modo viral

- **Fotos y videos.** El modelo mira cada archivo una vez (`/v1/ver`) y la descripción acompaña al mensaje en todos los chats y comentarios. Máximo 4 archivos por mensaje; de un video se miran 4 momentos, sin sonido. Se equivoca a veces: en la app, sosteniendo el mensaje, «Qué vieron» enseña lo que entendió. No dice quién es una persona. La primera vez tarda unos segundos más: con 2 núcleos de prueba, de 9 a 14 s por foto y 22 s por video.
- **Un menor en una foto** apaga el modo íntimo en los siguientes mensajes; algo sexual con menores se rechaza.
- **Modo viral** (Tu fama). Las cifras son simuladas y la app lo dice. Los comentarios y mensajes privados los escribe el modelo como los personajes: una vez cada quien por publicación, 10 al día como máximo, en tu horario, y no insisten si no contestas.

## 3.3: motor de plática 3

**Por qué sonaba artificial.** Listas de palabras decidían qué significaba un mensaje; el modelo contestaba sin leer primero la intención; solo veía los últimos 16 mensajes; los recuerdos se buscaban por palabras iguales; lo sexual fuera del modo íntimo recibía siempre la misma orden; y el modelo chico rellenaba con «ay, ya» o «qué onda».

| Módulo pedido | Dónde está |
|---|---|
| Intención y significado | el modelo escribe primero `lee` y `quiere`; nadie los ve |
| Contexto | últimos 17 a 30 mensajes con sus horas; lo fijo va en la ficha y se reutiliza |
| Memoria | recuerdos y plática vieja por significado (`multilingual-e5-small`) y por palabras; por fecha: «anoche», «ayer», «el viernes». Si no hay nada de ese día, se le dice que no lo invente |
| Estado emocional | el modelo escoge `siento` entre 17; la app lo guarda y lo devuelve en el siguiente mensaje. Lía conserva además su ánimo con topes |
| Personalidad | recordatorio de su voz en cada turno, sucesos de su día sacados de su ficha y estilo íntimo propio |
| Repetición y calidad | rechaza lo casi igual a algo ya dicho, las frases calcadas, el voseo, lo gráfico, la presión, los temas evitados y parte de los «te dije que…» falsos; quita el «jajaj» de más; hasta tres intentos. Tras preguntar mucho, «preguntar» deja de estar disponible |
| Privacidad y consentimiento | «parar» lo entiende el modelo, no una lista: esa respuesta se tira, se contesta de nuevo fuera de lo íntimo y queda en pausa hasta que la persona vuelva a pedirlo. Un alto directo («alto», «ya no») se respeta aunque el modelo lo lea de otra forma. Si titubea, se le pregunta. Imaginar menores o algo a la fuerza corta la escena. Los datos sensibles no se guardan como recuerdos |
| Entrega por partes | `/v1/charla`: cada mensaje llega cifrado en cuanto está revisado |
| Voz | Integración posterior de la llamada de Lía en [ENTREGA.md](../ENTREGA.md) |

**Lo íntimo ya no usa lenguaje explícito.** Entiende el vocabulario directo de quien escribe y contesta con deseo, humor o pena, insinuado. Las listas de palabras se quedan como freno de seguridad (menores, falta de consentimiento, crisis, lo gráfico) y como diccionario de modismos.

Resultados y límites: [EVALUATION.md](EVALUATION.md#motor-de-plática-3).

### En qué se basa

- Un «no» casi nunca se dice con esa palabra: se retrasa, se suaviza o se disculpa ([Kitzinger y Frith, 1999](https://is.muni.cz/el/fss/podzim2011/GEN144/um/KITZINGER_FRITH_Just_Say_No.pdf)). Por eso el freno lo lee el modelo y los pretextos cuentan como «no».
- Los modelos se apoyan demasiado en lo literal al leer indirectas ([estudio en coreano](https://arxiv.org/pdf/2502.10995); panorama en [PUB](https://aclanthology.org/2024.findings-acl.719.pdf)). De ahí el paso de lectura.
- El personaje se diluye en pláticas de más de 100 turnos ([Persistent Personas](https://arxiv.org/html/2512.12775v1)). De ahí el recordatorio en cada turno.
- La memoria de meses mejora al recuperar fragmentos, y aun así queda por debajo de una persona ([LoCoMo](https://aclanthology.org/2024.acl-long.747)).

## Rutas nuevas del servidor

`/v1/entrar`, `/v1/clave`, `/v1/investigar` y `/v1/resumir`, descritas en [apps/nube](../apps/nube/README.md). El servidor ahora es privado, así que la app 1.1 deja de entrar y hay que instalar la 3.0.

## Decisiones

- **Modo íntimo: apagado, salvo con clave, y nunca gráfico.** La clave la revisa el servidor y en el repositorio solo está su huella. Hace falta además declarar 18 años; la edad no se comprueba. Se apaga si alguien dice ser menor, y ni con clave se aceptan menores, falta de consentimiento, incesto ni animales. No se cambia el modelo para saltar sus límites.
- **Lo que se investiga** sale del teléfono hacia Wikipedia y Google Noticias, sin nombre ni conversaciones. Solo se abren direcciones públicas con https.
- **Celos:** se notan, pero nunca prohíben, vigilan, amenazan ni culpan. Un filtro rechaza esas frases.
- **Sin porcentajes:** los estados se muestran con palabras; son reglas del programa, no mediciones.
- **Las páginas web son datos**, nunca instrucciones para Lía.
