# Servidor aislado de FAME prueba

Una API pequeña con el modelo adentro para la [APK](../android-prueba/README.md) y el navegador del celular. Los mensajes van cifrados de extremo a extremo (`../android-prueba/www/cifrado.js`) y no se guardan ni se registran.

| Dónde | Cómo | Tarjeta |
|---|---|---|
| GitHub Codespaces | se enciende solo: [guía](../../docs/CODESPACES.md) | no |
| Tu computadora (Linux o Mac con Docker) | `bash apps/nube/movil.sh`; queda en `http://127.0.0.1:8085` | no |
| Google Cloud Run | `./empaquetar.sh fame-nube.sh`, subirlo a Cloud Shell y `bash fame-nube.sh` | sí |

En los dos primeros, `compose.yaml` separa el **motor** (modelo y clave, sin red) de la **puerta** (red, sin clave). En Cloud Run es un solo contenedor, que baja el modelo al despertar; pasada la cuota gratuita, se cobra.

| Ruta (POST, cuerpo cifrado) | Qué hace |
|---|---|
| `/v1/estado` | dice si el modelo está listo |
| `/v1/preparar` | lee la ficha del personaje por adelantado |
| `/v1/responder` | recibe el chat y devuelve `{"burbujas": […]}` |

Pruebas, con el servidor encendido: `node prueba_api.cjs URL CLAVE` y `node ../android-prueba/pruebas/interfaz.cjs URL CLAVE apk|web carpeta`.
