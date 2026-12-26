# FAME: guía para quien integre la voz

Para otra IA o un programador que no conoce el proyecto. El dueño usa solo un celular Android y no programa: explícale en español, breve y sin tecnicismos.

Código: <https://github.com/nfruti8-ops/fame-ai-engine> (público). La rama con lo más nuevo es `claude/fame-app-nativa`. El servidor se actualiza solo desde `claude/app-sin-configurar`; **lo que se publica ahí llega al servidor real** en el siguiente reinicio o como a las 4:30 am de México.

## Qué hay

| Parte | Dónde |
|---|---|
| App Android nativa (Kotlin, Compose), versión 3.3 | `apps/android` |
| Servidor de conversación (Node y llama.cpp en Docker), en Oracle Cloud, procesador ARM, sin tarjeta gráfica | `apps/nube` ([rutas](../apps/nube/README.md)) |
| Cómo piensa Lía: intención, memoria, emociones, límites | `apps/nube/platica.cjs` |
| Fichas de personajes | `characters/*.yaml`; después de cambiarlas, `PYTHONPATH=. python apps/android-prueba/exportar.py` |
| Voz ya preparada para Lía | [`apps/voz/lia`](../apps/voz/lia/README.md) |
| Herramienta para traer y revisar motores de voz | [`scripts/voz/traer.py`](VOZ.md) |

`fame/` es la primera versión del motor, en Python. La app no la usa, salvo para generar las fichas.

## Dónde se conecta una voz

En `apps/android/app/src/main/kotlin/mx/fame/app/lia/Voz.kt` hay dos interfaces: `Habla` (dice un texto) y `Oido` (escucha). Hoy usan los motores del teléfono. `pantallas/Voz.kt` es la pantalla de plática por voz y `Fame.habla` y `Fame.oido` guardan cuál se usa.

1. En el servidor, un proceso aparte con Pocket TTS y los perfiles de `apps/voz/lia/voz.npz`, sin puerto a internet, como el modelo de lenguaje.
2. En `servidor.cjs`, una ruta nueva (por ejemplo `/v1/decir`: texto y emoción → audio) que pase por el mismo cifrado y por `pasar()`, que revisa que sea el teléfono del dueño. Son los mismos pasos que `/v1/charla`.
3. En la app, una clase nueva que implemente `Habla`, pida ese audio y lo reproduzca. Deja la voz del teléfono de respaldo.
4. `/v1/charla` entrega cada mensaje en cuanto está listo, y la primera frase se puede decir sin esperar a las demás. El campo `siente` trae la emoción.

La llamada debe usar la memoria del chat sin meter sus mensajes en él. **Eso no está hecho.**

## Lo que ya se midió

- El primer mensaje de texto llega en 8 a 13 s con el modelo grande y en unos 5 s con el chico, en una máquina de prueba de 4 núcleos. No se midió en el servidor real.
- Pocket TTS tarda como la mitad de lo que dura el audio y usa cerca de 1 GB junto con Whisper, en esa misma máquina. Cabe justo al lado del modelo grande (10.5 GB, límite de 14).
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
python -m pytest -q tests/unit
```

Con el servidor encendido con `ABIERTO=1`: `node apps/nube/prueba_api.cjs URL`. La app se compila con Gradle  y JDK 17 o más nuevo: `gradle :app:assembleRelease` en `apps/android` (no trae `gradlew`).
