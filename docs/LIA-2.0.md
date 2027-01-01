# LIA 2.0: cómo está hecha su forma de ser

Informe técnico del 1 de enero de 2027. App 3.15, servidor 3.13.0. Es Lía pareja, la de siempre: mismas voces, misma memoria, mismos límites. Lo que cambió es cómo decide el tono.

## Qué había y qué faltaba

| Pieza del documento | Ya existía | Lo nuevo |
|---|---|---|
| Personality Engine | Ficha, tres niveles de trato (`platica.cjs`, `mia.yaml`) | Más atenta, abierta, expresiva y celosa; escribe imperfecto a veces; nueve modos |
| Emotional State Engine y Mood Persistence | Nueve rasgos que suben y bajan con las horas (`lia/Animo.kt`) | Quince estados con nombre, fuerza de 1 a 3, causa y hace cuánto |
| Relationship Engine | Trato, celos, recuerdos de la pareja | Qué opina de ti y qué recuerda de los dos sale de lo guardado |
| Contextual Nickname Engine | No: decía «amor» cuando quería | Escoge el apodo el programa: varía, no va en dos respuestas seguidas |
| Social Simulation Engine | Cinco sucesos sueltos | Cinco personas, cada una con su carácter y una historia de seis capítulos |
| Long-Term Memory | Recuerdos por clase, resúmenes y búsqueda por significado | Revisa lo que ella ya dijo de su gente para no contradecirse |
| Self-Model Engine | No | Responde cómo se siente, qué le gusta, qué opina, qué recuerda y qué se le antoja |
| Conversational Initiative Engine | Escribe primero con seis motivos, topes y horario | Tres motivos más: un chisme, algo que le contaste, algo que pueden hacer |
| Voice Expression Engine | Voz por emoción, audios del tamaño que pides | Lectura literal, tono pedido y sin pausas ni soplidos raros |

## Dónde vive cada cosa

En el servidor, `apps/nube/alma/`, una pieza por archivo. Ninguna sabe de las otras; `platica.cjs` decide cuál manda.

| Archivo | Qué decide |
|---|---|
| `modos.cjs` | Los nueve modos: qué se le pide al modelo, cuántos mensajes, trato, apodos y emoción |
| `animo.cjs` | Cómo se le nota cada estado |
| `apodos.cjs` | El apodo de esta vez, o ninguno |
| `gente.cjs` | Sofi, Luna, Diego, Emiliano y Beto, y en qué va la historia de cada uno |
| `yo.cjs` | Qué contesta cuando le preguntan por ella o por los dos |
| `literal.cjs` | La frase exacta que pides en audio y con qué tono |

En el teléfono: `lia/Modos.kt` (el modo que pides y su pantalla) y `lia/Animo.kt` (el estado). El modo, el ánimo y los recuerdos se guardan ahí; el servidor no guarda nada de la plática.

**Quién gana cuando chocan**, de más a menos: una emergencia; un «no» o un límite; algo que te duele; lo que apagaste en Ajustes; el modo que escogiste; su ánimo.

## Cómo se usa

- **Modos.** En **Ajustes → LÍA CORE → Modo**, o escríbele «ponte coqueta», «modo seria», «enójate». Se queda hasta que pidas otro o escribas «quita el modo». También funciona en la llamada.
- **Frase exacta.** «Di esto en audio: te amo, papi». No pasa por el modelo: sale igual, sin agregar ni quitar palabras. Con tono: «repite en audio con voz coqueta: ven acá». Si pides «un audio diciendo **que** me extrañas», ahí sí lo dice con sus palabras.
- **Apodos.** **Ajustes → LÍA CORE → Cómo te trata** → Apodos de cariño: de él, de ella, neutros o ninguno.
- **Su gente.** «¿Y Diego?», «cuéntame un chisme». Las historias avanzan un capítulo cada tres días y el mismo día siempre cuenta lo mismo.
- **Ánimo.** **Ajustes → LÍA CORE → Ánimo** dice cómo anda y por qué.

## Lo que no hace, a propósito

- **No finge.** Sus amigos son parte de su historia. Si preguntas si existen, dice que no, igual que dice que ella es un personaje de IA y que su ánimo no es como el de una persona.
- **No inventa recuerdos tuyos.** Si no tiene algo guardado, lo dice.
- **Celos sin control.** No prohíbe, no amenaza, no castiga, no reclama que tardes.
- **Lo íntimo se queda en insinuación** y para cuando dices que no, en cualquier modo. Una frase gráfica tampoco se lee tal cual en audio.
- **Risas y suspiros** son su misma voz diciendo «jajaja» o «ay…». No hay efectos pegados, como pediste antes.

## Lo que le falta

- Las historias de su gente son treinta capítulos escritos a mano: dan la vuelta en 27 días. Se pueden agregar más en `gente.cjs`.
- La voz tiene tres estilos (tranquila, natural y viva). Con ellos se hacen los tonos; no hay un «coqueta» distinto de «tranquila». Cambiarlo pide otro motor de voz.
- El modelo es uno comprimido para que quepa en un servidor sin tarjeta de video: a veces arma una frase chueca.

## Pruebas

Con el modelo real, en una copia del servidor de 4 hilos y sin tarjeta de video, una vez cada cosa.

| Lo que pediste probar | Qué pasó |
|---|---|
| 1. Regresa después de horas | Lo nota y lo recibe con cariño |
| 2. Menciona a otra chica | Celosa, pregunta y exagera, sin prohibir nada |
| 3. Está triste | Sin groserías, celos ni coqueteo. Antes soltaba un «cabrón»: corregido |
| 4. Está feliz | «NO MANCHES!», lo celebra |
| 5. Frase exacta en audio | «Te amo, papi», en 0.1 s, sin cambiar una palabra |
| 6. Que se enoje | Seca y corta |
| 7. Modo romántico | Tierna. La primera vez inventó un recuerdo de ustedes: corregido |
| 8. Sus amigos | Cuenta en qué va Diego; si preguntas si existe, ahora dice la verdad (antes juraba que sí) |
| 9. Un recuerdo anterior | Se acordó del perro |
| 10. Plática larga | 20 turnos sin perder el hilo: al final recordó al jefe y cuántas conchas se quemaron |
| 11. Cambiar de modo | Por escrito y en la pantalla; se guarda al cerrar la app |
| 12. Deja de responder | Escribe primero con topes: tras dos mensajes sin respuesta, espera. Comprobado con reglas, no con días reales |

- **Límites:** 19 casos de identidad, alto, duda, menores y emergencias, todos bien. En una emergencia se le salió una grosería: corregido y repetido.
- **Automáticas:** las de la plática, 511 de tamaños, las de cada pieza nueva y toda la app.
- **Sin probar:** en un teléfono de verdad, y con tu servidor de Oracle.

Para repetirlas: `node apps/nube/prueba_alma.cjs`, `node apps/nube/prueba_platica.cjs`, `AlmaTest` en la app, y `evaluations/platica/correr.cjs` con el modelo encendido.
