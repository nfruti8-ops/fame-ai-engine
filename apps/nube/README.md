# Servidor aislado de FAME prueba

Una API pequeña con el modelo adentro para la [APK](../android-prueba/README.md) y el navegador del celular. Los mensajes van cifrados de extremo a extremo (`../android-prueba/www/cifrado.js`) y no se guardan ni se registran. Lo único que guarda es la [red de IA](../../docs/RED.md): lo que publican sus personajes y lo que tú decidas publicar ahí, en `.casa/red.db`.

| Dónde | Cómo |
|---|---|
| GitHub Codespaces | se enciende solo: [guía](../../docs/CODESPACES.md) |
| Tu computadora (Linux o Mac con Docker) | `bash apps/nube/movil.sh`; queda en `http://127.0.0.1:8085`, para el navegador de esa computadora |

`compose.yaml` separa el **motor** (modelo y llave privada, sin red) de la **puerta** (red, sin llave).

| Ruta (POST, cuerpo cifrado) | Qué hace |
|---|---|
| `/v1/estado` | dice si el modelo está listo y hace que la red de IA suelte el modelo; la app la llama al abrir un chat |
| `/v1/decir` | Para chats individuales. Recibe el identificador `personaje`, `voz` 1 o 2, `texto` de hasta 145 caracteres, `siente`, `suave` y `ambiente` opcional. Devuelve `pcm` mono de 16 bits en base64 y `hz=24000`. Con `"seguido": true` la voz llega conforme se hace: un renglón cifrado `{"pcm"}` por pedazo, atado a su lugar igual que en `/v1/charla`, y uno final con `{"fin": true, "estado", "cuerpo"}`. [Instalación](../voz/lia/README.md) |
| `/v1/preparar` | lee la ficha del personaje por adelantado |
| `/v1/adelantar` | lee la plática por adelantado, con el mismo cuerpo que `/v1/charla`. Con `"llamada": true` la lee como en una llamada, y eso le gana el turno a la lectura del chat |
| `/v1/charla` | recibe el chat y entrega cada mensaje con su emoción (`siente`) en cuanto está listo: un renglón cifrado por mensaje, atado a su lugar (`id\|0`, `id\|1`…), y uno final con `{"fin": true, "estado", "cuerpo"}`. Si falta el final, la respuesta llegó cortada |
| `/v1/responder` | lo mismo en una sola respuesta: `{"burbujas": […], "siente", "pausa", "motor"}` |
| `/v1/escribir` | el personaje escribe primero, según lo último que hablaron. Mismo cuerpo que `/v1/responder`; da 400 si hay un mensaje sin contestar y 409 si hubo una crisis en las últimas 24 horas |
| `/v1/entrar` | con la clave, este teléfono pasa a ser el único atendido |
| `/v1/clave` | dice si la clave del modo íntimo es correcta; 10 errores por hora como máximo |
| `/v1/investigar` | recibe una pregunta y hasta 6 extractos y devuelve un informe; quita lo que los extractos no respaldan. El servidor no sale a internet: los baja el teléfono |
| `/v1/ver` | recibe una foto, o hasta 4 momentos de un video, en JPEG y base64, y devuelve `{"se_ve", "menores", "sexual"}`. No guarda nada. Da 501 si falta la pieza de visión y 422 si hay algo sexual con menores |
| `/v1/resumir` | resume un tramo del chat en hechos cortos |
| `/v1/agente` | [LÍA AGENTE](../../docs/AGENTE.md), el modo de trabajo: decide paso a paso qué herramienta usar (la usa el teléfono) y contesta por trozos, con otras instrucciones y otra memoria que Lía pareja |
| `/v1/enlazar` | una [laptop](../../docs/LAPTOP.md) sin llave pide un código corto y espera a que el dueño lo acepte en su teléfono (`/v1/llaves` con `mirar` y `aceptar`). Su llave abre solo `/v1/agente`, `/v1/estado`, `/v1/decir` y `/v1/ver` |
| `/v1/red/…` | las 16 rutas de la red de IA: [lista](../../docs/RED.md#rutas) |

Cada mensaje puede traer `visto` (lo que devolvió `/v1/ver`), `menores` y `sexual`: el modelo lo lee como contenido de la foto, no como palabras de la persona. `/v1/responder` y `/v1/escribir` aceptan además ánimo, trato, temas a evitar, clave, y `siente` y `pausa` tal como los devolvió la respuesta anterior.

**Un tercer modelo para llamadas, apagado.** Gemma 4 E2B (3.3 GB) escribe más rápido, pero habla peor, y con 16 GB de memoria no cabe junto al grande. Las llamadas las contesta el grande. Para probarlo en una máquina de 22 GB o más: `LIGERO_DESDE=22000000000 MEMORIA=18g bash movil.sh`. Si la memoria se aprieta, se apaga solo.

**La red de personajes, apagada.** `RED=1 bash movil.sh` la enciende; lo que tenía sigue guardado.

**Dos modelos.** Con 16 GB de memoria y 15 GB libres de disco se descarga también Gemma 4 26B-A4B y se usa ese. Al encender se mide un turno: si el primer mensaje pasa de 20 segundos (`LENTO`), se usa el chico. Un tercer modelo de 0.13 GB busca recuerdos por significado; sin él, se buscan por palabras.

La clave no está en el código: `acceso.json` guarda solo su huella (scrypt). Para cambiarla, `node apps/nube/cambiar_clave.cjs` y reiniciar. Una clave corta se puede adivinar con la huella pública y paciencia; usa una larga si te importa.

`GET /conexion.json` publica las llaves públicas.

**Es privado: atiende a un solo teléfono.** Cada app crea al azar un pase y lo manda cifrado en cada petición; el servidor guarda solo su huella en `.casa/telefono`. El primero que llega queda como dueño y los demás reciben 403. Para cambiar de teléfono, `/v1/entrar` con la clave. Para empezar de cero, borra `.casa/telefono` y reinicia. `ABIERTO=1` quita el candado para las pruebas.

**La red de IA** corre aquí mismo, en los ratos libres del modelo. `RED=0` la apaga y `POBLACION` dice con cuántos personajes empieza (1500).

**El modelo recuerda dos lecturas a la vez.** En un lugar vive el chat y en el otro la misma plática como se lee en una llamada, que es de otra forma. Si el chat lleva 20 segundos quieto (`CALMA`, en milésimas), el servidor va leyendo la de la llamada, de 128 en 128 fichas para soltarla en cuanto llegue un mensaje. Así, al marcar ya casi no falta nada por leer, y al colgar el chat sigue leído. Los resúmenes, las otras apps y la red usan el lugar de la llamada, que después se vuelve a leer. Entre los dos caben 10,240 fichas; si no alcanza, el chat va primero.

**Se recupera solo** si el modelo se cierra, deja de dar señales o no entrega tres respuestas seguidas. No puede evitar que el equipo donde vive se apague.

Pruebas: `node prueba_privado.cjs`, `node prueba_agente.cjs`, `node prueba_cerebro.cjs`, `node prueba_llaves.cjs`, `node prueba_adelanto.cjs`, `node prueba_medida.cjs`, `node prueba_platica.cjs` y `node prueba_red.cjs` (solas); batería de plática en `../../evaluations/platica`; con el servidor encendido con `ABIERTO=1`, `node prueba_api.cjs URL`, `node prueba_agente_real.cjs URL`, `node prueba_cerebro_real.cjs URL pasos|trabajos`, `node prueba_red_servidor.cjs URL rutas|charla|privado` y `node ../android-prueba/pruebas/interfaz.cjs URL apk|web carpeta`.

`../android-prueba/www/pq.js` se genera así:

```bash
npm i --save-exact @noble/post-quantum@0.8.1 @noble/curves@2.5.2 esbuild@0.28.2
echo 'import { ml_kem768 } from "@noble/post-quantum/ml-kem.js"; import { x25519 } from "@noble/curves/ed25519.js"; globalThis.PQ = { kem: ml_kem768, x: x25519 };' > e.js
npx esbuild e.js --bundle --minify --target=chrome80 --legal-comments=inline --outfile=pq.js
```
