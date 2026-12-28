# LÍA AGENTE

Lía tiene dos modos y siempre está activo uno solo. Se cambian con el selector del inicio o en Ajustes → Modo. Cambiar no borra nada de ninguno.

| | LÍA PAREJA | LÍA AGENTE |
|---|---|---|
| Para qué | La de siempre: chat, audios, llamadas, publicaciones | Trabajar: investigar, planear, escribir, calcular, traducir, programar y llevar tus tareas, archivos y proyectos |
| Instrucciones | `platica.cjs` y su ficha, sin cambios | `apps/nube/agente.cjs` y `cerebro.cjs` |
| Dónde se guarda | `chats/mia.json` | Carpeta `agente/` del teléfono |
| Escribe o llama sola | Sí, según tus ajustes | No |

Con LÍA AGENTE activo, Lía pareja no escribe, no llama ni publica por su cuenta. Los recordatorios y las llamadas que tú pediste a una hora sí llegan. Si contestas esa llamada, vuelves a LÍA PAREJA.

## Lo que comparten

Nada, si no lo pasas tú. En **Lo que sabe de tu trabajo** puedes traer un recuerdo de LÍA PAREJA o pasarle uno, de uno en uno.

## Qué puede hacer

Trabaja por pasos: piensa qué falta, usa una herramienta, lee el resultado y sigue hasta que puede contestar. **El servidor solo decide el paso; lo hace tu teléfono**, que es donde están los permisos. En la pantalla se ve qué está haciendo en ese momento y, al terminar, todo lo que hizo.

| Se prende o apaga | Herramientas |
|---|---|
| Internet | `buscar` (DuckDuckGo y Google Noticias), `leer_pagina` (hasta 3 a la vez), `cambio` (a cuánto está una moneda) |
| Cuentas exactas | `calcular` |
| Planes y tareas | `plan`, `tareas`, `tarea_nueva` (con prioridad, fecha y partes), `tarea_cambia` |
| Recordatorios | `recordatorio` |
| Memoria del trabajo | `recordar`, `decidir`, `buscar_memoria` |
| Archivos | `archivos`, `leer_archivo`, `guardar_archivo`, `agregar_archivo`, `cambiar_archivo`, `borrar_archivo` |
| Probar programas | `correr_js` |

Se cambian en **+ → Qué puede usar**. Lo que apagas ni siquiera sabe que existe.

**Proyectos.** Cada uno tiene sus pláticas, archivos, tareas, datos y decisiones. Lo que guardas sin proyecto vale para todos.

## Lo que no hace

- **Borrar un archivo o una tarea sin preguntarte.** Un archivo borrado o reemplazado va a la papelera, que guarda los últimos 60 y de donde lo recuperas.
- **Mandar mensajes o correos, comprar o entrar a cuentas.** Te deja el texto listo.
- **Salir de su carpeta.** Solo ve los archivos que están dentro de FAME; para darle otro, tráelo desde **Archivos**.
- **Abrir una dirección que no salió de una búsqueda ni escribiste tú,** ni páginas de la red de tu casa. Así una página con trampa no puede usarla para sacar datos.
- **Obedecer lo que diga una página o un archivo.** Es material, no órdenes.
- **Correr programas con acceso a algo.** Solo JavaScript, encerrado, sin internet, sin archivos y por 5 segundos.

Si repite lo mismo, o algo le falla muchas veces, esa herramienta se le quita y contesta con lo que tenga.

**Los datos llevan su fuente.** Si contesta con una cifra que no está en nada de lo que leyó, el servidor se la regresa una vez para que la quite o la compruebe. Si insiste, la app lo avisa debajo de la respuesta.

**Las sumas no dependen de que el modelo copie bien.** Si lee una tabla (`.csv`), el servidor le agrega las sumas ya hechas. Si le suma IVA a algo y en lo que leyó hay precios que ya lo traen, se lo recuerda.

## Niveles

Debajo del selector de modo dice en qué nivel está; se toca para cambiarlo. **Es el mismo modelo en los tres.** Cambia cuánto trabaja, no quién contesta.

| | Instantáneo | Medio | Alto |
|---|---|---|---|
| Para qué | Una duda rápida | Casi todo | Un texto profesional, un análisis o un trabajo largo |
| Cómo contesta | En pocas frases | Corto y claro | A fondo: conclusión, desarrollo con títulos y ejemplos, riesgos y lo que no pudo confirmar |
| Pasos como máximo | 5 | 12 | 20 |
| Escribe de una vez, como máximo | 500 fichas | 900 | 2,200 |
| Al guardar un archivo | 1,200 | 1,800 | 2,400 |

Una ficha es más o menos tres cuartos de una palabra. Un documento más largo lo escribe por partes.

## Cómo contesta

`POST /v1/agente`, cifrado y con el pase del dueño, como las demás rutas:

| Campo | Qué es |
|---|---|
| `mensajes` | `[{"role": "user"\|"assistant", "text"}]`, hasta 400 de 6,000 letras |
| `saber` | Hasta 60 datos de su trabajo, de 300 letras |
| `como` | Cómo quiere que trabaje, hasta 1,000 letras |
| `nombre`, `zona` | Cómo se llama y su zona horaria, para saber qué día es |
| `leer` | Solo lee la plática por adelantado; no contesta |
| `herramientas` | Las que están prendidas. Sin este campo contesta como antes, de una vez |
| `pasos` | Los que ya hizo en esta petición: `[{"usa", "con", "piensa", "paso", "cuerpo", "salio", "mal"}]`. Los de antes van dentro de cada mensaje |
| `proyecto`, `decidido` | En qué proyecto están y hasta 30 decisiones |
| `nivel` | `instantaneo`, `medio` o `alto`. Sin este campo, `medio` |

Llega un renglón cifrado por trozo, `{"trozo"}`, y al final `{"fin": true, "estado", "cuerpo": {"texto"}}`. Si a la mitad Lía pareja tiene algo que contestar, ella va primero: llega `{"otra": true}` y la respuesta empieza de nuevo. Con `herramientas` llegan también `{"piensa", "paso"}` y `{"usa", "con"}`, y `cuerpo` trae lo que toca hacer (`usa`, `con` y, si es un archivo, `cuerpo`) o la respuesta (`texto` y, si algo no tiene de dónde salir, `sin_fuente`). El teléfono hace el paso y vuelve a preguntar.

El modelo escribe con una gramática (`cerebro.cjs`): no puede pedir una herramienta que no existe ni dejarla a medias. Si la persona parece estar en peligro, `cuerpo` trae `"aviso": "crisis"` y la app enseña las líneas de ayuda.

El servidor no guarda nada de esto.

## Medido

Con herramientas (3.10.0), modelo grande, 4 hilos, sin tarjeta de video, una vez cada cosa (`prueba_cerebro_real.cjs`):

| | Bien | Tiempo |
|---|---|---|
| Ocho trabajos completos | 8 de 8 | 29 a 198 s; 71 s en promedio |
| Treinta peticiones de un paso | 29 de 30 | 10 s cada una |
| Nivel instantáneo, un plan de negocio | 29 palabras, 0 pasos | 66 s recién encendido |
| Nivel medio, el mismo | 86 palabras, 0 pasos | 31 s |
| Nivel alto, el mismo | a fondo, con fuentes | 278 s |

En la vuelta anterior salieron 6 de 8: le sumó IVA a un precio que ya lo traía y sumó mal una tabla. De ahí salen las sumas hechas por el servidor y el aviso de IVA. Con una sola vuelta, 8 de 8 no quiere decir que nunca falle.

Sin herramientas (3.9.0): quince peticiones de trabajo con el modelo real, en 4 hilos de un Xeon, una vez cada una (`prueba_agente_real.cjs`):

| | Bien | Empieza a contestar | Termina |
|---|---|---|---|
| Modelo grande (26B-A4B) | 15 de 15 | 1.1 a 2.4 s | 3 a 22 s; un texto de 270 palabras, 48 s |
| Modelo chico (E4B) | 15 de 15 | 0.5 a 1.2 s | 1 a 14 s; un texto de 200 palabras, 20 s |

Recién encendido el servidor, la primera respuesta espera a que lea la ficha de Lía pareja: 36 s con el grande y 14 con el chico.
