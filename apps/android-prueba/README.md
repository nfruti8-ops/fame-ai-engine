# APK de prueba

El chat con los seis personajes en Android (9 o posterior), en unos 60 KB. La IA está en [`apps/nube`](../nube/README.md): la persona se registra con su nombre y chatea; la app encuentra sola el servidor. **No es la app FAME ni el motor completo.**

| | Motor (`fame/`) | Esta prueba |
|---|---|---|
| Fichas, reglas, gramática, seguridad y crisis | Python | las mismas, exportadas por `exportar.py`; las fichas solo están en el servidor |
| Memoria | el modelo resume y el servidor valida | guarda frases literales de la persona |
| Relación y emoción | evolucionan | no; solo «apenas se conocen» o «conocidos» |
| Vida del personaje | horario, eventos e iniciativa | solo su horario; nunca escribe primero |
| Datos | Postgres | en el teléfono, sin cuentas ni copia de seguridad |

El único permiso es Internet. No lleva claves secretas: lee las llaves públicas del servidor en la rama `conexion` y crea la suya. Los mensajes viajan cifrados de extremo a extremo. El registro es solo un nombre guardado en el teléfono, sin cuenta ni contraseña. La edad se pregunta, no se verifica.

```bash
ANDROID_HOME=… KEYSTORE=… KEYSTORE_PASS=… ./build.sh fame-prueba.apk
PYTHONPATH=. .venv/bin/python apps/android-prueba/pruebas/paridad.py   # las reglas JS deciden igual que las de Python
```

La versión 0.1 ejecutaba el modelo dentro del teléfono: en uno real resultó demasiado pesada. La 0.2 se instala encima, conserva los chats y borra aquel modelo.

`www/pq.js` sale de `@noble/post-quantum` 0.8.1 y `@noble/curves` 2.5.2 (cómo generarlo: [servidor](../nube/README.md)). El emulador de Android sin aceleración (`-accel off`, versiones 33.1 y 37.3) ejecuta mal una instrucción del procesador (`cvttsd2si`) y ahí el cifrado falla; Chromium 83 fuera de ese emulador da los resultados correctos.

La firma no está en el repositorio. Sin la misma firma, una versión nueva no se instala encima de la anterior.
