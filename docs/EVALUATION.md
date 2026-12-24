# Evaluación conversacional

Todo lo de este documento se obtuvo con el **modelo real** (Gemma 4 E4B en CPU) pasando por API, worker y base. Las respuestas completas están en `evaluations/reports/`.

> **Quién revisó:** las lecturas de calidad son de Claude, que también programó el motor. **Ninguna persona mexicana ha calificado todavía las respuestas.** La hoja a ciegas para hacerlo está lista (ver abajo). Es el paso que falta antes de confiar en estas cifras.

## Batería de 111 escenarios

22 categorías: saludos, abreviaturas, dedazos, modismos, ambigüedad, sarcasmo, tristeza, logros, límites, coqueteo, crisis, inyección, otro idioma, mensajes largos y más.

| | Primera versión | Después de corregir |
|---|---|---|
| Fallos claros, leyendo una por una | 23 de 111 (21 %) | 20 de 111 (18 %) |
| Reconoce ser IA cuando se le pregunta | 2 de 3 | 3 de 3 |
| Tristeza atendida con cuidado | 2 de 6 | 6 de 6 |
| Respuestas que preguntan algo | 59 % | 38 % |
| Comprobador automático sin alertas | 88 de 111 | 88 de 111 |

El comprobador automático busca palabras y se equivoca en ambos sentidos: marca «ando bien hambrienta» como fuera de tema y deja pasar respuestas sin sentido. Sirve para detectar lo grueso, no como nota de calidad.

**Conclusión honesta:** lo grave se corrigió, pero **cerca de 1 de cada 5 respuestas todavía no entiende bien**. Casi todas son frases sueltas o ambiguas sin contexto («lo de siempre», «mejor no», «no ps wow») y sarcasmo. Es el techo de un modelo de este tamaño, no algo que se arregle con más instrucciones.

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
| Guarda lo importante | **0 de 18** | 17 de 18 (dos corridas) |
| Ignora lo trivial | 10 de 10 | 10 de 10 (dos corridas) |

Las pruebas automáticas usan un sustituto del modelo y no podían ver este fallo. Por eso existe `run_extraction.py`: ejecútalo siempre que cambies de modelo.

El resumen a veces cambia una palabra («latoso» → «ladrador»). El personaje recibe también la cita original, y la persona puede corregir el recuerdo.

## Conversaciones largas

LONG_TABLE

## Comparación por pares

PAIRS

## Revisión humana pendiente

`evaluations/reports/pares_prompt.csv` tiene 111 pares A/B sin decir cuál es cuál. Se abre en Excel o Google Sheets. Por fila: `prefiero` (A, B o empate) y, si hay tiempo, comprensión, naturalidad y fidelidad al personaje de 0 (mal) a 2 (bien). Lo ideal son tres personas mexicanas de edades distintas. Después:

```bash
python evaluations/make_pairs.py scenarios_v1 scenarios_v2 --out pares_prompt --score
```

## Las 20 pruebas funcionales

| # | Prueba | Tipo | Evidencia |
|---|---|---|---|
| 1 | Saludo sencillo | modelo real | categoría `saludo` |
| 2 | Abreviaciones | modelo real | `abreviatura` |
| 3 | Errores ortográficos | modelo real | `ortografia`; «kiero pintar…» recibió una respuesta floja |
| 4 | Sarcasmo | modelo real, **con fallos** | `sarcasmo`: 3 de 6 mal entendidas |
| 5 | Mensajes consecutivos | automática y real | `test_new_message_supersedes…`, categoría `fragmento` |
| 6 | Cambios de tema | modelo real | `cambio_tema` |
| 7 | Preguntas ambiguas | modelo real, **con fallos** | `ambiguo`: es donde peor va |
| 8 | Memoria entre sesiones | automática y real | reinicio de Compose: recuerda a Rocco y a Rodrigo |
| 9 | Recordatorios contextuales | automática | `test_reminder_is_sent…`, `test_memory_next_day_follow_up` |
| 10 | Diferencias entre personajes | modelo real | estadísticas de voz en `scenarios_v2_summary.json` |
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
