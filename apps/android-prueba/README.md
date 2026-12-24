# APK de prueba

Los seis personajes en un teléfono Android, sin servidor: el modelo corre dentro del celular con llama.cpp. **No es la app FAME ni el motor completo.** Sirve para probar cómo hablan.

| | Motor (servidor) | Esta APK |
|---|---|---|
| Modelo | Gemma 4 E4B | el mismo, o E2B en teléfonos con menos memoria |
| Fichas, reglas, gramática, seguridad y crisis | Python | las mismas, exportadas por `exportar.py` |
| Memoria | el modelo resume y el servidor valida | guarda frases literales de la persona |
| Relación y emoción | evolucionan | no; solo «apenas se conocen» o «conocidos» |
| Vida del personaje | horario, eventos e iniciativa | solo su horario; nunca escribe primero y siempre contesta |
| Datos | Postgres | solo en el teléfono, sin cuentas ni copia de seguridad |

Requisitos: Android 9 o posterior, 64 bits, 8 GB de RAM para el modelo ligero (3.3 GB) y 12 GB para el mejor (5.2 GB).

Seguridad: el modelo escucha solo en `127.0.0.1` con una clave que cambia en cada arranque. El único permiso es Internet, para descargar el modelo con revisión fijada y SHA-256. La edad se pregunta, no se verifica: no es una app para publicar.

```bash
ANDROID_HOME=… LLAMA_DIR=… KEYSTORE=… KEYSTORE_PASS=… ./build.sh fame-prueba.apk
PYTHONPATH=. .venv/bin/python apps/android-prueba/pruebas/paridad.py          # las reglas JS deciden igual que las de Python
node apps/android-prueba/pruebas/interfaz.cjs http://127.0.0.1:8092 carpeta   # interfaz con un llama-server real
node apps/android-prueba/pruebas/contexto.cjs http://127.0.0.1:8092           # el chat más largo cabe en el contexto
```

La firma no está en el repositorio. Sin la misma firma, una versión nueva no se instala encima de la anterior.

## Qué se probó

- Interfaz completa con Gemma 4 E4B real en un navegador con tamaño de celular; el puente de Android era un sustituto.
- El `llama-server` de la APK, en arm64 emulado con las bibliotecas de Android 9: arranca y contesta con Gemma 4 E2B.
- En Android 11 emulado (x86_64, mismo Java y misma interfaz): instalar, descargar con pausa y reanudación, SHA-256 del E2B completo, encender, pedir y recibir texto, caída del modelo y botón atrás. El chat ahí usó un modelo diminuto: el emulador tiene 3 GB de RAM y el E2B no llegó a encender.

**No se probó en un teléfono real**: ni la velocidad, ni el calor, ni la batería.
