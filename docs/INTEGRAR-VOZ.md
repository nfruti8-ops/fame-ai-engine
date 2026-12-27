# FAME: guía para quien integre la voz

> Este documento conserva el encargo original. Consulta [ENTREGA.md](../ENTREGA.md) para ver el estado de la integración y las pruebas.

Para otra IA o un programador que no conoce el proyecto. El dueño usa solo un celular Android y no programa: explícale en español, breve y sin tecnicismos.

Código: <https://github.com/nfruti8-ops/fame-ai-engine> (público). La rama con lo más nuevo es `claude/fame-app-nativa`. El servidor se actualiza solo desde `claude/app-sin-configurar`; **lo que se publica ahí llega al servidor real** en el siguiente reinicio o como a las 4:30 am de México.

## Qué se pide

Una **llamada en vivo con Lía**, con la voz ya preparada en `apps/voz/lia` y dentro de la app:

- Que se hable normal, sin escribir, y que se la pueda interrumpir.
- Que recuerde lo del chat y siga la plática, pero que lo dicho en la llamada **no aparezca mezclado** en los mensajes.
- Que haga caso a «habla más bajito» y cambie el tono según cómo se siente (`siente`).
- Que se oiga clara, sin sonido robótico.

## Qué entregar

**Un solo zip con el proyecto completo**, con las mismas carpetas, y una lista de lo que cambiaste, lo que probaste y lo que no. Sin modelos, audios ni llaves; si hace falta descargar algo, di de dónde y con qué huella sha256.

No hace falta que armes la app ni que subas nada al servidor: aquí no están la llave de firma ni los accesos, y no se los pidas al dueño por chat. Después se revisa, se arma la app con la firma de siempre y se publica.

No digas que algo funciona si no lo ejecutaste.

## Qué hay

| Parte | Dónde |
|---|---|
| App Android nativa (Kotlin, Compose), versión 3.4.1 | `apps/android` |
| Servidor de conversación (Node y llama.cpp en Docker), en Oracle Cloud, procesador ARM, sin tarjeta gráfica | `apps/nube` ([rutas](../apps/nube/README.md)) |
| Cómo piensa Lía: intención, memoria, emociones, límites | `apps/nube/platica.cjs` |
| Red de 1,500 personajes, que usa el modelo en los ratos libres | `apps/nube/red.cjs` ([guía](RED.md)) |
| Fichas de personajes | `characters/*.yaml`; después de cambiarlas, `PYTHONPATH=. python apps/android-prueba/exportar.py` |
| Voz ya preparada para Lía | [`apps/voz/lia`](../apps/voz/lia/README.md) |
| Herramienta para traer y revisar motores de voz | [`scripts/voz/traer.py`](VOZ.md) |

`fame/` es la primera versión del motor, en Python. La app no la usa, salvo para generar las fichas.

## Dónde se conecta una voz

En `apps/android/app/src/main/kotlin/mx/fame/app/lia/Voz.kt` hay dos interfaces: `Habla` (dice un texto) y `Oido` (escucha). `Habla` usa la voz de Lía (`HablaLia`, en `Llamada.kt`) y `Oido`, el reconocimiento de voz del teléfono. `pantallas/Voz.kt` es la pantalla de plática por voz y `Fame.habla` y `Fame.oido` guardan cuál se usa.

1. En el servidor, un proceso aparte con Pocket TTS y los perfiles de `apps/voz/lia/voz.npz`, sin puerto a internet, como el modelo de lenguaje.
2. En `servidor.cjs`, una ruta nueva (por ejemplo `/v1/decir`: texto y emoción → audio) que pase por el mismo cifrado y por `pasar()`, que revisa que sea el teléfono del dueño. Son los mismos pasos que `/v1/charla`.
3. En la app, una clase nueva que implemente `Habla`, pida ese audio y lo reproduzca. Desde la 3.9 no hay voz de respaldo: una frase que no sale se vuelve a pedir y, si tampoco, se lee en la pantalla. Nunca se cambia por la voz del teléfono.
4. `/v1/charla` entrega cada mensaje en cuanto está listo, y la primera frase se puede decir sin esperar a las demás. El campo `siente` trae la emoción.

5. Al empezar la llamada, y mientras dure, llama a `cede()` (lo hace `/v1/estado`) para que la red de personajes suelte el modelo.

La llamada debe usar la memoria del chat sin meter sus mensajes en él. **Eso no está hecho.**

## Lo que ya se midió

- El primer mensaje de texto llega en unos 7 s con el modelo grande y en unos 4 con el chico, en una máquina de prueba de 4 núcleos. **Eso es lento para una llamada**: haz que se note que está pensando, sin fingir que contesta. No se midió en el servidor real.
- Pocket TTS tarda como la mitad de lo que dura el audio y usa cerca de 1 GB junto con Whisper, en esa misma máquina. El modelo grande ya ocupa de 11 a 13 GB de los 14 permitidos: **los dos juntos no se han probado** y quizá no quepan. Con el chico sobra lugar.
- `praat-parselmouth` no tiene versión lista para ARM: hay que compilarla o no usarla.

## Lo que no se debe romper

- Ninguna llave va en la app ni en el repositorio. No agregues puertos ni rutas sin cifrado.
- Las reglas de mayoría de edad, crisis, consentimiento y «parar» en `platica.cjs` y `motor.js`.
- Voces: solo sintéticas con licencia o de quien dio su permiso comprobado. No van en el modo íntimo si son de una persona real.
- `applicationId` `mx.fame.prueba` y la firma: con otra firma, la app no se instala encima y se pierden los chats. La llave de firma no está aquí; la tiene el dueño.

## Cómo probar

```sh
node apps/nube/prueba_platica.cjs      # lógica de la plática, sin modelo
node apps/nube/prueba_privado.cjs      # cifrado y candado de un solo teléfono
node apps/nube/prueba_red.cjs          # red de personajes, sin modelo
python -m pytest -q tests/unit
```

Con el servidor encendido con `ABIERTO=1`: `node apps/nube/prueba_api.cjs URL`. La app se compila con Gradle 8.14.3 y JDK 21: `gradle :app:assembleRelease` en `apps/android` (no trae `gradlew`).
