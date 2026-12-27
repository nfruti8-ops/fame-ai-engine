# LÍA AGENTE

Lía tiene dos modos y siempre está activo uno solo. Se cambian con el selector del inicio o en Ajustes → Modo. Cambiar no borra nada de ninguno.

| | LÍA PAREJA | LÍA AGENTE |
|---|---|---|
| Para qué | La de siempre: chat, audios, llamadas, publicaciones | Trabajar: pensar, explicar, planear, escribir, calcular, traducir y programar |
| Instrucciones | `platica.cjs` y su ficha, sin cambios | `apps/nube/agente.cjs` |
| Dónde se guarda | `chats/mia.json` | Carpeta `agente/` del teléfono |
| Escribe o llama sola | Sí, según tus ajustes | No |

Con LÍA AGENTE activo, Lía pareja no escribe, no llama ni publica por su cuenta. Los recordatorios y las llamadas que tú pediste a una hora sí llegan. Si contestas esa llamada, vuelves a LÍA PAREJA.

## Lo que comparten

Nada, si no lo pasas tú. En **Lo que sabe de tu trabajo** puedes traer un recuerdo de LÍA PAREJA o pasarle uno, de uno en uno.

## Cómo contesta

`POST /v1/agente`, cifrado y con el pase del dueño, como las demás rutas:

| Campo | Qué es |
|---|---|
| `mensajes` | `[{"role": "user"\|"assistant", "text"}]`, hasta 400 de 6,000 letras |
| `saber` | Hasta 60 datos de su trabajo, de 300 letras |
| `como` | Cómo quiere que trabaje, hasta 1,000 letras |
| `nombre`, `zona` | Cómo se llama y su zona horaria, para saber qué día es |
| `leer` | Solo lee la plática por adelantado; no contesta |

Llega un renglón cifrado por trozo, `{"trozo"}`, y al final `{"fin": true, "estado", "cuerpo": {"texto"}}`. Si a la mitad Lía pareja tiene algo que contestar, ella va primero: llega `{"otra": true}` y la respuesta empieza de nuevo. Si la persona parece estar en peligro, `cuerpo` trae `"aviso": "crisis"` y la app enseña las líneas de ayuda.

El servidor no guarda nada de esto.

## Medido

Quince peticiones de trabajo con el modelo real, en 4 hilos de un Xeon, una vez cada una (`prueba_agente_real.cjs`):

| | Bien | Empieza a contestar | Termina |
|---|---|---|---|
| Modelo grande (26B-A4B) | 15 de 15 | 1.1 a 2.4 s | 3 a 22 s; un texto de 270 palabras, 48 s |
| Modelo chico (E4B) | 15 de 15 | 0.5 a 1.2 s | 1 a 14 s; un texto de 200 palabras, 20 s |

Recién encendido el servidor, la primera respuesta espera a que lea la ficha de Lía pareja: 36 s con el grande y 14 con el chico.
