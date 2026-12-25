# APK de prueba

El chat con los seis personajes en Android (9 o posterior), en unos 40 KB. La IA está en [`apps/nube`](../nube/README.md): la app solo guarda los chats y se conecta con la línea `https://…/#clave` que da ese servidor. **No es la app FAME ni el motor completo.**

| | Motor (`fame/`) | Esta prueba |
|---|---|---|
| Fichas, reglas, gramática, seguridad y crisis | Python | las mismas, exportadas por `exportar.py`; las fichas solo están en el servidor |
| Memoria | el modelo resume y el servidor valida | guarda frases literales de la persona |
| Relación y emoción | evolucionan | no; solo «apenas se conocen» o «conocidos» |
| Vida del personaje | horario, eventos e iniciativa | solo su horario; nunca escribe primero |
| Datos | Postgres | en el teléfono, sin cuentas ni copia de seguridad |

El único permiso es Internet. No lleva claves: la pega la persona. Los mensajes viajan cifrados de extremo a extremo. La edad se pregunta, no se verifica.

```bash
ANDROID_HOME=… KEYSTORE=… KEYSTORE_PASS=… ./build.sh fame-prueba.apk
PYTHONPATH=. .venv/bin/python apps/android-prueba/pruebas/paridad.py   # las reglas JS deciden igual que las de Python
```

La versión 0.1 ejecutaba el modelo dentro del teléfono: en uno real resultó demasiado pesada. La 0.2 se instala encima, conserva los chats y borra aquel modelo.

La firma no está en el repositorio. Sin la misma firma, una versión nueva no se instala encima de la anterior.
