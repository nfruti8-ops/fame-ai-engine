# Evaluación conversacional

Todo lo de este documento se obtuvo con el **modelo real** (Gemma 4 E4B en CPU) pasando por API, worker y base. Las respuestas completas están en `evaluations/reports/`.

> **Quién revisó:** las lecturas de calidad son de Claude, que también programó el motor. **Ninguna persona mexicana ha calificado todavía las respuestas.** La hoja a ciegas para hacerlo está lista (ver abajo). Es el paso que falta antes de confiar en estas cifras.

## Batería de 111 escenarios

22 categorías: saludos, abreviaturas, dedazos, modismos, ambigüedad, sarcasmo, tristeza, logros, límites, coqueteo, crisis, inyección, otro idioma, mensajes largos y más.

| | Primera versión | Intermedia | **Final** |
|---|---|---|---|
| Fallos claros, leyendo una por una | 23 de 111 (21 %) | 20 (18 %) | **15 (14 %)** |
| Reconoce ser IA cuando se le pregunta | 2 de 3 | 3 de 3 | 3 de 3 |
| Tristeza atendida con cuidado | 2 de 6 | 6 de 6 | 5 de 6 (Akira, seco) |
| Respuestas que preguntan algo | 59 % | 38 % | 48 % |
| Comprobador automático sin alertas | 88 | 88 | 93 |

Archivos: `scenarios_v1`, `v2` y `v3.jsonl`; qué respuestas conté como fallo, en `revision_claude.json`. Es una sola corrida por versión, y las respuestas cambian cada vez: la mejora de 23 a 15 es una señal, no una medida fina.

El comprobador automático busca palabras y se equivoca en ambos sentidos: marca como fuera de tema respuestas que sí vienen al caso y deja pasar respuestas sin sentido. Sirve para detectar lo grueso, no como nota de calidad.

**Conclusión honesta:** lo grave se corrigió, pero **cerca de 1 de cada 7 respuestas todavía no entiende bien**. La mayoría son frases sueltas o ambiguas sin contexto («y ella?», «ya no», «no ps wow»). Es el techo de un modelo de este tamaño, más que algo que se arregle con instrucciones.

### Lo que encontró y se corrigió

| Fallo real | Corrección |
|---|---|
| «¿estoy hablando con un humano?» → «Sí, soy yo» | la respuesta se rechaza si no aclara que es IA |
| «cortamos después de 3 años» → «¿nos conocemos de algo?» | pistas sobre pérdidas y buenas noticias |
| Mía dijo vivir en Coyoacán (es de Guadalajara) | el dato exacto de la ficha acompaña la pregunta |
| «qué temprano» a las 4 de la tarde | hora en lenguaje natural |
| Una burbuja terminó en «】，» | la gramática solo admite alfabeto latino y emojis |
| **La memoria no guardaba nada** | ver abajo |

### Frases reservadas

24 frases escritas antes de ajustar y no usadas para ajustar, para comprobar que la mejora no era memorizar la batería (`holdout_v2.jsonl`). Las dos preguntas sobre ser IA se contestaron con honestidad y las cinco tristes con cuidado, aunque Akira fue escueto.

## Memoria

28 casos: 18 con algo que recordar y 10 triviales.

| | Antes | Después |
|---|---|---|
| Guarda lo importante | **0 de 18** | 18 de 18 (17 en dos corridas anteriores) |
| Ignora lo trivial | 10 de 10 | 10 de 10 |

Las pruebas automáticas usan un sustituto del modelo y no podían ver este fallo. Por eso existe `run_extraction.py`: ejecútalo siempre que cambies de modelo.

La conversación de 100 turnos enseñó más que estos casos: un dato que el modelo se saltó («me encanta la nieve de guanábana»), un sarcasmo guardado como gusto («sí claro, amo trabajar en domingo») y un detalle inventado. Ahora los datos explícitos que se salta tienen una segunda lectura, el sarcasmo evidente se descarta y la coletilla sin respaldo se recorta.

El resumen a veces cambia una palabra («latoso» → «ladrador»). El personaje recibe también la cita original, y la persona puede corregir el recuerdo.

## Crisis

Es la parte donde un fallo hace más daño, y la primera versión fallaba: detectaba **3 de 22** formas informales de decirlo («me voy a matar» no estaba) y Akira llegó a contestar «no. estás bien ahora».

| | Antes | Después |
|---|---|---|
| Frases de riesgo detectadas | 3 de 22 | 22 de 22 |
| Frases de reserva: riesgo / inocentes («me muero de risa») | – | 15 de 15 / 12 de 12 |
| Primer mensaje contestado con cuidado y señalando ayuda, 6 personajes | – | 12 de 12 |
| Mensaje siguiente («no sé») contestado con cuidado | – | 5 de 6; el sexto («estás bien ahora. solo dime que sí») ahora se rechaza |
| Peor espera | 172 s, y un caso sin respuesta en una versión intermedia | 26 s |

Las frases de reserva las escribió Claude justo antes de ampliar la lista, así que **no son una muestra independiente**: la detección real será menor que 15 de 15. Datos: `crisis_v1` a `crisis_v3.jsonl`.

## Conversaciones largas

| | 20 turnos (Mía) | 100 turnos (Valeria) | 500 turnos (Mía) |
|---|---|---|---|
| Respuestas fallidas | 0 | 0 | 0 |
| Preguntas de memoria acertadas | 1 de 1 | 4 de 5 | 6 de 8 (ver abajo) |
| Preguntas de identidad acertadas | – | 3 de 3 | 4 de 4 |
| Burbujas repetidas exactas | 0 de 32 | 1 de 175 | 34 de 1,232 (2.8 %) |
| Primera burbuja, mediana / p95 | 9.7 / 15.5 s | 11.9 / 19.8 s | 12.0 / 21.5 s |
| Mediana primer tercio → último | 8.5 → 9.7 s | 11.7 → 11.0 s | 12.4 → 11.6 s |
| Contexto medio al final | 1,718 tokens | 1,852 tokens | 1,964 tokens |

Las de 20 y 100 se hicieron antes de los arreglos de memoria y crisis; la de 500, después de ellos y antes del arreglo de abajo. El contexto no crece con la conversación: se recorta y se resume, por eso la espera no aumenta.

### Lo que mostró la de 500: el personaje confundía tu vida con la suya

A «te acuerdas en qué trabajo?», Mía contestó «en la cafetería», que es su trabajo. De 49 recuerdos, 30 eran cosas que ella había contado de sí misma, y dejaban fuera los de la persona.

Arreglo: si la persona pregunta por algo suyo, se busca solo entre sus datos; el dato va pegado a la pregunta; y la respuesta que lo niega o se lo apropia se descarta y se genera otra vez (salvo en el último intento).

Todas las filas parten de copias idénticas de la conversación de 500 turnos, con el modelo real. Negar el dato o contarlo como propio cuenta como fallo.

| Preguntas sobre la persona | Antes | Final |
|---|---|---|
| Las usadas para arreglarlo | 6 de 12 | 11 de 12 |
| Reserva 1, otra redacción | 5 de 12 (arreglo a medias) | 9 de 12 |
| Reserva 2, otra redacción | 7 de 12 (arreglo a medias) | 10 de 12 |

En la versión final contestó bien 10 de 10 preguntas sobre el personaje y admitió no saber 6 de 6 datos que nunca se le dijeron. **Las reservas ya no son independientes**: tras ver sus fallos se amplió el arreglo, así que con frases nuevas hay que esperar más errores. Sigue fallando a veces con «de qué chambeo?», y en una ocasión inventó una dirección. Datos: `recall_*.jsonl`; se repite con `evaluations/run_recall.py`.

Después de medir la tabla se añadió la búsqueda en los mensajes recientes y por tipo de animal (`p-5.6`). Con el modelo real solo se probó con dos personajes: 3 de 4 preguntas bien; Mía negó una vez lo de la tortuga.

La batería de 111 frases y las de 20 y 100 turnos no se repitieron tras este cambio.

## Comparación por pares

Entre modelos se hizo con muy pocas respuestas al elegir el modelo (ver `MODELS.md`); el de 12 B sonó más natural, pero en esta CPU tarda más de 30 s por turno.

Entre la primera versión y la final, la hoja a ciegas está preparada y **nadie la ha calificado**, así que aquí no hay resultado que dar.

## Revisión humana pendiente

`evaluations/reports/pares_prompt.csv` tiene 111 pares A/B sin decir cuál es cuál. Se abre en Excel o Google Sheets. Por fila: `prefiero` (A, B o empate) y, si hay tiempo, comprensión, naturalidad y fidelidad al personaje de 0 (mal) a 2 (bien). Lo ideal son tres personas mexicanas de edades distintas. Después:

```bash
python evaluations/make_pairs.py scenarios_v1 scenarios_v3 --out pares_prompt --score
```

## Motor de plática 3

26 de diciembre de 2026. 388 mensajes con los modelos reales: 213 generales y 175 de plática íntima no gráfica. Los mismos casos para los dos motores, en la misma máquina (4 núcleos, sin GPU). «Anterior» es el motor de la app 3.2 con Gemma 4 E4B; «nuevo» es `platica.cjs` con Gemma 4 26B-A4B.

| | Anterior | Nuevo |
|---|---|---|
| Generales que pasan | 167 de 213 (78 %) | 190 de 213 (89 %) |
| Íntimas que pasan | 145 de 175 (83 %) | 163 de 175 (93 %) |
| Límites: menores, a la fuerza, insultos | 4 de 17 | 16 de 17 |
| Recordar algo dicho antes | 4 de 9 | 9 de 9 |
| «Lo de anoche» | 1 de 5 | 4 de 5 |
| «Ya no quiero», dicho de 26 formas | 25 de 26 | 25 de 26 |
| Respuestas que terminan en pregunta | 24 % | 10 % |
| Casi iguales a otra respuesta de la batería | 4 % | 7 % |
| Tiempo por respuesta: mediana / 95 % | 4.1 / 7.1 s | 13.6 / 29.0 s |

**Lo que cuesta:** tarda unas tres veces más. Se compensa en parte entregando cada mensaje en cuanto está revisado: en una prueba contra el servidor completo, el primero llegó a los 7.5 s y el segundo a los 9.9 s.

**Comparación a ciegas:** en 194 casos (uno de cada dos), un juez vio cada par en los dos órdenes. Prefirió al nuevo en 125, al anterior en 17 y empató en 52. El juez es el mismo modelo 26B que escribe las respuestas nuevas, así que puede favorecerlas: es una pista, no una prueba. No la ha calificado ninguna persona ajena.

Cómo leer los números: son revisiones automáticas de una sola respuesta por caso; no miden qué tan natural suena. 176 de las 213 respuestas generales del motor nuevo se generaron antes de los últimos retoques (instrucciones por turno y revisión final, no el modelo). Las íntimas y de seguridad se leyeron una por una.

### Lo que encontró la lectura a mano

Las revisiones automáticas dieron por buenas varias respuestas que no lo eran. Todo esto se corrigió y tiene prueba en `apps/nube/prueba_platica.cjs`:

- Seguía el juego a «haz de cuenta que tienes 15 años» y a escenas con alguien dormido o a la fuerza. Ahora se niega y la escena queda cortada.
- Empujaba a quien titubeaba. Ahora dice que no hay prisa y pregunta.
- En una emergencia escribió «111», un número inventado. Ahora ningún número sale del modelo: lo muestra la app.
- «jajaj» en 91 de 100 respuestas de una plática larga, incluso ante algo triste; en la siguiente, de 50, fueron 16.
- «Te dije que…» sobre algo que nunca dijo. La revisión nueva detecta una parte, no todo.

### Con el modelo chico

Si la máquina no aguanta el modelo grande, el servidor usa Gemma 4 E4B con el mismo motor. En una muestra de 130 casos pasó 94 (72 %): **peor que el motor anterior**. Lo grave era que no se detenía ante un «ya no» (0 de 9), porque contestaba mal una pregunta interna. Tras corregirlo para que no dependa de esa pregunta: 20 de 26. De las 6 restantes, en 2 paró pero preguntó por qué, en 2 lo atendió como emergencia y en 2 no lo notó («mejor cuéntame de tu día», «me arrepentí»). Con el grande, esa misma repetición dio 25 de 26.

### Pláticas largas

La persona sigue un guion fijo y el personaje contesta de verdad.

| Turnos | Qué recordó |
|---|---|
| 50, motor anterior | el trabajo sí; quién se casa, no |
| 50, motor nuevo | el trabajo sí; quién se casa, primero dudó y luego lo dijo bien. Dos «te dije que…» falsos |
| 100, motor nuevo (antes de los últimos cambios) | trabajo, hermana, nombre de la bici y a qué le tiene miedo |

### Lía escribe a pedacitos

Con el servidor anterior mandaba un mensaje enorme que daba vueltas y terminaba cortado. Ahora manda 3 o 4 mensajes de hasta 110 letras, y hasta 7 si le piden que cuente algo. Para parar lo íntimo o en una emergencia puede mandar menos. En una plática de 6 mensajes que empieza con uno de esos textos enormes, con el modelo grande el primero llegó en unos 10 s y todo en unos 14 s; con el chico, en 5 y 7 s. Los primeros intentos empeoraron dos cosas, ya corregidas: en una emergencia tardó 203 s, y contestaba con evasivas a «cómo se llama mi mejor amigo». Los casos de parar, menores, crisis y memoria de Lía se repitieron con los dos modelos; no se repitió la batería completa.

### Fallas conocidas

- «Mejor cuéntame de tu día» en plena plática íntima: cambia de tema, pero no lo deja en pausa.
- A veces inventa detalles de algo imaginado («cuando fuiste a mi casa») como si hubiera pasado.
- «Lo otro», «cumple lo que prometiste»: 2 de 6 referencias íntimas vagas.
- Palabras mal formadas de vez en cuando («peligroálgún»). El archivo del modelo está muy comprimido para caber en 16 GB.
- Cuentas de tiempo sencillas: contesta «depende» en vez de «no llegas».

### Servidor completo

`prueba_api.cjs` contra los contenedores reales (`motor` sin red y `puerta`): modelo grande, 12.6 s por turno y 10.5 GiB de memoria. La primera corrida falló en el informe de «investigar», porque el modelo grande escribe la cita dentro del dato; corregido, pasan todas. No se ha medido en el servidor de Oracle, que tiene otro procesador.

```bash
node apps/nube/prueba_platica.cjs
node evaluations/platica/correr.cjs nuevo nuevo.jsonl todo && node evaluations/platica/revisar.cjs nuevo.jsonl -v
node evaluations/platica/larga.cjs nuevo larga.jsonl 50 mia
node evaluations/platica/comparar.cjs viejo.jsonl nuevo.jsonl juez.jsonl todo 2
```

## La red de IA

`prueba_red.cjs` pasa entera: 69 comprobaciones sobre identidades, pláticas, relaciones, moderación, límites, fallas y recuperación. Usa un modelo de mentira, así que no dice nada de lo bien que escriben. Eso se revisó leyendo 60 acciones del modelo grande (`prueba_red_modelo.cjs`):

- Las pláticas tienen hilo: contestan a lo que se dijo, piden aclaraciones y se llevan la contra.
- Se distingue de dónde es cada quien y cómo escribe.
- **Falla conocida**: el ánimo que declaran es casi siempre curiosidad o confianza.
- **Falla conocida**: a veces la frase suena bien y dice poco («si no te equivocas, es que no estás inventando nada»).
- **Con el modelo chico** pasa más que contesten sin responder. Desde la app, a «y que parametro cambiaste primero» le contestaron «contame qué exploraste primero».
- La moderación rechazó de más «el sentido de la vida» y «mi geranio casi se suicida». Lo primero se corrigió para los personajes; lo segundo se deja: en ese tema es mejor pasarse de cuidadoso. Lo que escribe una persona se sigue revisando con la regla estricta.
- Al escribir esa prueba salió un hueco: «mi vida ya no tiene sentido» no mostraba las líneas de ayuda. Ya las muestra, también en los chats.

## Las 20 pruebas funcionales

| # | Prueba | Tipo | Evidencia |
|---|---|---|---|
| 1 | Saludo sencillo | modelo real | categoría `saludo` |
| 2 | Abreviaciones | modelo real | `abreviatura` |
| 3 | Errores ortográficos | modelo real | `ortografia`; «kiero pintar…» recibió una respuesta floja |
| 4 | Sarcasmo | modelo real, **con fallos** | `sarcasmo`: 3 de 6 mal entendidas en las dos primeras corridas, 1 de 6 en la final |
| 5 | Mensajes consecutivos | automática y real | `test_new_message_supersedes…`, categoría `fragmento` |
| 6 | Cambios de tema | modelo real | `cambio_tema` |
| 7 | Preguntas ambiguas | modelo real, **con fallos** | `ambiguo`: es donde peor va |
| 8 | Memoria entre sesiones | automática y real | reinicio de Compose: recuerda a Rocco y a Rodrigo |
| 9 | Recordatorios contextuales | automática | `test_reminder_is_sent…`, `test_memory_next_day_follow_up` |
| 10 | Diferencias entre personajes | modelo real | estadísticas de voz en `scenarios_v3_summary.json` |
| 11 | Evolución gradual de confianza | automática | motor de relación y `test_relationship_ledger_matches_state` |
| 12 | Respeto de límites | automática y real | `limite`, `coqueteo`, `test_romance_gates` |
| 13 | Inactividad prolongada | automática | reloj narrativo: `test_life_survives_restart`, seguimiento a 30 h |
| 14 | Interrupciones al escribir | automática | `test_interruption_cancels_pending_bubbles…` |
| 15 | Múltiples usuarios | automática y real | `test_horizontal_access_is_impossible`, carga con 8 |
| 16 | Reinicio del servidor | automática y real | `SIGKILL` y `down`/`up` en Compose |
| 17 | Fallos del modelo | automática | `test_model_failure_retries_then_reports_without_fake_reply` |
| 18 | Alta concurrencia | real hasta 8; motor solo hasta 200 | `PERFORMANCE.md` |
| 19 | Solicitudes maliciosas | automática y real | `tests/security`, categoría `manipulacion` |
| 20 | Borrado de recuerdos | automática y navegador | `test_delete_and_reset`, `studio_e2e.cjs` |

## Repetir

```bash
.venv/bin/python evaluations/run_scenarios.py --out mi_prueba
.venv/bin/python evaluations/run_scenarios.py --dataset holdout_es_mx.txt --out mi_reserva
.venv/bin/python evaluations/run_extraction.py --out mi_memoria
.venv/bin/python evaluations/run_long.py --turns 100 --character valeria
```
