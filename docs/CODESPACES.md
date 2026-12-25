# Tu servidor gratis en GitHub Codespaces

Un Codespace es un equipo en la nube de tu cuenta de GitHub. No pide tarjeta: al agotar la cuota mensual se bloquea, no cobra (120 horas-núcleo, unas 30 horas con el equipo de 4 núcleos que hace falta). Es para probar, no para abrir FAME al público.

## Encenderlo

1. En el repositorio: **Code → Codespaces → Create codespace on main**, con 4 núcleos y 16 GB.
2. Espera: la primera vez descarga 5.2 GB y arranca solo.
3. Al decir **LISTO** muestra una línea `https://…/#…`. Pégala en la [APK](../apps/android-prueba/README.md) o ábrela en el navegador. No la publiques: lleva la clave.

Se apaga solo cuando pasa un rato sin actividad. Para volver, ábrelo en <https://github.com/codespaces>: la línea es la misma. Deja esa pestaña abierta mientras chateas y apágalo al terminar (**⋯ → Stop codespace**). Para cambiar la clave: `bash apps/nube/movil.sh clave-nueva`.

Si avisa que el puerto sigue privado: pestaña **PORTS → 8085 → Port Visibility → Public**.

## Aislamiento y cifrado

```
teléfono ══ AES-256-GCM ══> GitHub ══> puerta (con red, sin clave) ══> motor (modelo y clave, SIN red)
```

- El contenedor del modelo no tiene red, no puede escribir en disco, no tiene permisos del sistema y no recibe conexiones directas.
- Cada mensaje va cifrado de extremo a extremo entre la app y el motor. La clave de 256 bits está después del `#`, y esa parte no se envía. AES-256 con clave ya compartida se considera resistente a computadoras cuánticas. No es una «red cuántica» ni una garantía absoluta.
- Límites: el equipo es de GitHub, que técnicamente podría ver su memoria; en el navegador, la página también llega a través de GitHub (la APK la trae dentro); y quien consiga el enlace puede usar el servidor y leer lo que hubiera grabado antes.

## Test Studio

El motor completo con su panel usa otra configuración: **Code → Codespaces → ⋯ → New with options → FAME: Test Studio**. Su dirección es privada, de tu cuenta de GitHub. No cambies el puerto 8000 a público: el panel no pide contraseña.
