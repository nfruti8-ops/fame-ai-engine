# Servidor aislado de FAME prueba

Una API pequeña con el modelo adentro para la [APK](../android-prueba/README.md) y el navegador del celular. Los mensajes van cifrados de extremo a extremo (`../android-prueba/www/cifrado.js`) y no se guardan ni se registran.

| Dónde | Cómo |
|---|---|
| GitHub Codespaces | se enciende solo: [guía](../../docs/CODESPACES.md) |
| Tu computadora (Linux o Mac con Docker) | `bash apps/nube/movil.sh`; queda en `http://127.0.0.1:8085`, para el navegador de esa computadora |

`compose.yaml` separa el **motor** (modelo y llave privada, sin red) de la **puerta** (red, sin llave).

| Ruta (POST, cuerpo cifrado) | Qué hace |
|---|---|
| `/v1/estado` | dice si el modelo está listo |
| `/v1/preparar` | lee la ficha del personaje por adelantado |
| `/v1/responder` | recibe el chat y devuelve `{"burbujas": […]}` |
| `/v1/escribir` | el personaje escribe primero, según lo último que hablaron. Mismo cuerpo que `/v1/responder`; da 400 si hay un mensaje sin contestar y 409 si hubo una crisis en las últimas 24 horas |

`GET /conexion.json` publica las llaves públicas. No hay cuentas: cualquiera que conozca la dirección puede usarlo, con un tope por conexión.

Pruebas, con el servidor encendido: `node prueba_api.cjs URL` y `node ../android-prueba/pruebas/interfaz.cjs URL apk|web carpeta`.

`../android-prueba/www/pq.js` se genera así:

```bash
npm i --save-exact @noble/post-quantum@0.8.1 @noble/curves@2.5.2 esbuild@0.28.2
echo 'import { ml_kem768 } from "@noble/post-quantum/ml-kem.js"; import { x25519 } from "@noble/curves/ed25519.js"; globalThis.PQ = { kem: ml_kem768, x: x25519 };' > e.js
npx esbuild e.js --bundle --minify --target=chrome80 --legal-comments=inline --outfile=pq.js
```
