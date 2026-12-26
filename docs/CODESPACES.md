# Tu servidor gratis en GitHub Codespaces

Un Codespace es un equipo en la nube de tu cuenta de GitHub. No pide tarjeta: al agotar la cuota mensual se bloquea, no cobra (120 horas-núcleo: unas 60 horas con el equipo básico de 2 núcleos). Es para probar, no para abrir FAME al público.

## Encenderlo (solo quien administra; quien usa la app no ve nada de esto)

1. En el repositorio: **Code → Codespaces → Create codespace on main**. Basta el equipo básico (2 núcleos, 8 GB); limitado a eso, el servidor contestó en 5 a 19 segundos en nuestras pruebas. Con 4 núcleos es más rápido.
2. Espera: la primera vez descarga 6.3 GB y arranca solo; con 16 GB de memoria y disco libre baja además el modelo grande (10.6 GB).
3. Al decir **LISTO**, la [app](../apps/android-prueba/README.md) ya se conecta sola. Un cambio de dirección puede tardar unos 5 minutos en verse.

**No puede estar encendido siempre.** GitHub lo apaga tras un rato sin actividad (30 minutos; se puede subir a 4 horas en [tus ajustes](https://github.com/settings/codespaces)) y, pase lo que pase, a las 12 horas ([documentación](https://docs.github.com/en/enterprise-cloud@latest/codespaces/setting-your-user-preferences/setting-your-timeout-period-for-github-codespaces)). Al apagarse, la app dice que los personajes están descansando. Para volver, ábrelo en <https://github.com/codespaces>. Deja esa pestaña abierta mientras se use y apágalo al terminar (**⋯ → Stop codespace**).

Si avisa que falta un paso: pestaña **PORTS → 8085 → Port Visibility → Public**.

## Cómo se conecta la app

Al encender, el servidor guarda `conexion.json` en la rama `conexion`: su dirección y sus llaves **públicas**. La app lo lee al abrir un chat. No contiene secretos, pero sí es visible para todos: la dirección no basta para usarlo, porque el servidor solo atiende al primer teléfono que se conectó ([detalles](../apps/nube/README.md)). Las páginas y las llaves públicas sí las ve cualquiera.

## Aislamiento y cifrado

```
teléfono ══ ML-KEM-768 + X25519 → AES-256-GCM ══> GitHub ══> puerta (con red, sin llave) ══> motor (modelo y llave, SIN red)
```

- El contenedor del modelo no tiene red, no puede escribir en disco, no tiene permisos del sistema y no recibe conexiones directas.
- Cada vez que se conecta, la app crea una clave nueva. ML-KEM-768 es el estándar poscuántico FIPS 203; junto con X25519, habría que romper los dos. No es una «red cuántica» ni una garantía absoluta, y nadie externo ha auditado esta implementación.
- La llave privada se crea dentro del Codespace (`apps/nube/.llave`) y no sale de ahí. Para cambiarla: `bash apps/nube/movil.sh llave-nueva`.
- Límites: el equipo es de GitHub, que técnicamente podría ver su memoria; quien pueda escribir en el repositorio puede desviar la app a otro servidor; en el navegador, la página también llega a través de GitHub; y quien robe la llave privada podría leer lo que hubiera grabado antes.

## Test Studio

El motor completo con su panel usa otra configuración: **Code → Codespaces → ⋯ → New with options → FAME: Test Studio**. Su dirección es privada, de tu cuenta de GitHub. No cambies el puerto 8000 a público: el panel no pide contraseña.
