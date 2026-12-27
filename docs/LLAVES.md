# Llaves para usar la IA desde otra app

En la app: **Ajustes → Llaves para otras apps → Crear una llave**. Eliges un nombre, qué puede hacer y un límite al día. Te da un **código de conexión** que empieza con `fame1_`. Se muestra una sola vez.

El código es una contraseña. Va en una variable de entorno del servidor de la otra app. Nunca en una página web, en una app de teléfono ni en un repositorio: ahí cualquiera lo puede leer. Si se filtra, borra la llave en la app y deja de servir al momento.

## Conectar

Todo está en un solo archivo, [`fame-api.cjs`](../apps/nube/cliente/fame-api.cjs), que funciona con Node 20 o más reciente sin instalar nada.

```js
const { Fame, aWav } = require("./fame-api.cjs");
const ia = new Fame(process.env.FAME_CODIGO);

const r = await ia.texto("Escribe un aviso: mañana no abrimos", { instrucciones: "Sé breve y amable" });
console.log(r.texto);
```

Desde la terminal: `FAME_CODIGO=fame1_… node fame-api.cjs texto "hola"`.

**¿La app está en otro lenguaje?** `FAME_CODIGO=fame1_… node fame-api.cjs puente` abre `http://127.0.0.1:8787/v1` en ese mismo equipo. Habla el formato de chat de OpenAI (`/v1/chat/completions`, sin `stream`) y el modelo se llama `texto`, `razonar` o `pareja`. Los demás comandos van en `POST /v1/comando/<nombre>` con el cuerpo de la tabla.

## Comandos

| Comando | Qué hace | Se manda | Regresa |
|---|---|---|---|
| `texto` | Contesta, escribe o explica | `pregunta`, y si quieres `instrucciones` y `mensajes` (`role`, `text`) | `texto` |
| `razonar` | Piensa por pasos: cuentas, decisiones | `pregunta` | `pasos`, `respuesta` |
| `pareja` | Platica con un personaje | `mensajes` (`role`: `user` o `character`), `personaje`, `nombre`, `recuerdos` | `burbujas`, `siente` |
| `resumir` | Resume | `texto`, `forma`: `corto`, `medio` o `puntos` | `resumen` o `puntos` |
| `traducir` | Traduce | `texto`, `idioma` | `texto` |
| `corregir` | Ortografía y acentos | `texto` | `texto` |
| `clasificar` | Elige una de tus opciones | `texto`, `opciones` (2 a 20) | `opcion` |
| `extraer` | Saca datos de un texto | `texto`, `campos` (1 a 12) | `datos`; `null` si el texto no lo dice |
| `ideas` | Lista de ideas | `tema`, `cuantas` (2 a 10) | `ideas` |
| `ver` | Describe una foto | `imagen` (JPEG en base64, hasta 300 KB) | `descripcion` |
| `voz` | Dice una frase con la voz de Lía | `texto` (hasta 145 letras), `siente` | `pcm`, `hz` |
| `imagen`, `video` | Reservados | | Error 501 hasta que haya un motor instalado |
| `comandos` | Qué puede hacer tu llave | | la lista, con ejemplos |

Personajes: `mia` (Lía), `valeria`, `akira`, `luna`, `zoe` y `emma`. En `pareja` la otra app guarda la plática y la manda cada vez: el servidor no la guarda.

La voz usa un perfil con licencia CC BY 4.0. Si publicas audios, da el crédito que pide [su licencia](../apps/voz/lia/README.md).

## Qué no puede hacer una llave

- Ver los chats, recuerdos o fotos del dueño. Viven en su teléfono y no pasan por aquí.
- Abrir el modo íntimo ni pedir contenido sexual, aunque mande la clave. La otra app puede no saber la edad de quien la usa.
- Crear o ver otras llaves, entrar a la red de IA o cambiar de dueño.

La app que la use debe decir que contesta una inteligencia artificial. Si una respuesta trae `aviso: "crisis"`, muestra una línea de ayuda.

## Límites y errores

Una petición a la vez y 15 por minuto por llave, más el límite diario. **El dueño siempre va primero**: si escribe o llama, la otra app suelta el modelo y se reintenta sola; si no se libera en 100 segundos, regresa 503.

| Código | Qué pasó |
|---|---|
| 400, 413 | Falta algo, está mal o es muy largo |
| 401 | La llave no existe o se borró |
| 403 | La llave no tiene permiso para eso |
| 422 | Contenido no permitido |
| 429 | Vas muy rápido o llegaste al límite del día |
| 495 | El servidor no es el del código. No se mandó nada |
| 501 | Ese motor no está instalado |
| 503 | La IA está ocupada o encendiendo. Reintenta en un minuto |

## Cómo está protegido

Entra por el mismo puerto y con el mismo cifrado que la app (ML-KEM-768 con X25519 y AES-256-GCM), así que la llave nunca viaja a la vista. El código trae la huella de las llaves públicas del servidor: si alguien se pone en medio, el cliente se detiene antes de mandar nada. El servidor guarda solo la huella SHA-256 de cada llave, sus permisos y cuántas veces se usó. El registro anota el comando y cuánto tardó, no quién fue ni qué pidió.

Si el servidor cambia de llaves públicas o de dirección, los códigos anteriores dejan de servir: hay que crear otros.

## Cuánto tarda

Medido de una a tres veces por comando, con el modelo grande, en la máquina de prueba de 4 núcleos y sin nadie platicando. No es el servidor real: con 2 núcleos tardará más.

| Comando | Segundos |
|---|---|
| `clasificar` | 1.3 |
| `traducir`, `corregir` | 3 a 4 |
| `ideas`, `extraer` | 5 a 6 |
| `texto` | 8 a 19 |
| `resumir` | 12 a 14 |
| `ver` | 15 |
| `razonar` | 24 a 32 |
| `pareja` | 45 si tiene que leer la ficha del personaje |
| `voz` | 0.9, por una frase de 1.3 segundos |

El modelo se puede equivocar, también en las cuentas. Revisa lo importante.
