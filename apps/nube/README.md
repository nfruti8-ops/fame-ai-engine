# FAME prueba en la nube

Una API pequeña con el modelo adentro, para que la APK pese unos KB y el teléfono no haga el trabajo. Corre en **Google Cloud Run** (el plan gratuito de Firebase, Spark, no permite Cloud Run).

```
teléfono (APK o navegador) ──HTTPS + código──> servidor.cjs ──127.0.0.1──> llama-server + Gemma 4 E4B
```

- **Publicar:** `./empaquetar.sh fame-nube.sh`, subir ese archivo a [Google Cloud Shell](https://shell.cloud.google.com/?show=terminal) y ejecutar `bash fame-nube.sh`. Crea su propio proyecto y termina con una línea `https://…/#código` para pegar en la app o abrir en el navegador.
- **Se duerme** cuando nadie lo usa. Al despertar baja el modelo (5.2 GB, revisión fijada y SHA-256), así que no hay almacenamiento que pagar.
- **Costo:** 8 vCPU y 16 GB solo mientras atiende. La cuota gratuita mensual de Cloud Run (180,000 vCPU-s y 360,000 GiB-s) da unas 6 horas de uso activo. Fuera de la prueba gratuita de Google, lo que pase de ahí se cobra. Máximo una máquina.
- **Seguridad:** todas las rutas de chat exigen el código; el servidor solo conserva su SHA-256. El modelo no es accesible desde fuera, los mensajes no se guardan ni se registran y la cuenta de servicio no tiene permisos. Quien tenga el código puede usarlo todo: es para una prueba personal, no para publicar la app.

| Ruta (POST, `Authorization: Bearer código`) | Qué hace |
|---|---|
| `/v1/estado` | despierta al servidor y dice cómo va |
| `/v1/preparar` | lee la ficha del personaje por adelantado |
| `/v1/responder` | recibe el chat y devuelve `{"burbujas": […]}` |

Pruebas, con el servidor encendido: `node prueba_api.cjs URL CODIGO` y `node ../android-prueba/pruebas/interfaz.cjs URL CODIGO apk|web carpeta`.
