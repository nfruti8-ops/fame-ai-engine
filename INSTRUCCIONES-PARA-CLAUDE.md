# FAME · Integrar las llamadas de voz

## Elige el alcance

Si vas a pedir una revisión, envía el ZIP y este mensaje.

> Claude, abre la carpeta `fame/`. Revisa la integración de llamadas y notas de voz. Pruébala en un entorno aislado con ambas variantes y dime qué falta. Mantén producción sin cambios.

Cuando decidas conectarlo al servidor, envía el ZIP y este mensaje.

> Claude, integra esta versión en mi instalación de FAME. Lee primero `LEEME-PRIMERO.md`, `ENTREGA.md` y esta guía. Conserva mis chats, el identificador, la firma, las claves y los ajustes actuales. Prueba primero en un entorno aislado. Si las pruebas en Android y en el servidor pasan, publica el servidor y la actualización firmada de la app en los destinos que ya tienes autorizados. Comprueba la llamada real entre ambos y entrégame los resultados y cómo volver atrás. No publiques datos privados, modelos ni grabaciones de referencia.

## Guía técnica para quien hace la integración

1. Compara el ZIP con la versión instalada y combina las diferencias. La rama de Android indicada por el proyecto es `claude/fame-app-nativa`. La rama `claude/app-sin-configurar` activa una actualización automática en el servidor. Trabaja en una rama aislada hasta la publicación autorizada. Conserva los cambios más recientes que no estén en este ZIP.
2. Respalda la versión desplegada, las imágenes, `apps/nube/.casa`, `.llave`, los parámetros de conexión y el directorio de modelos. Conserva las rutas y los permisos actuales. No utilices `llave-nueva`, no copies secretos al proyecto y no solicites claves por chat. Mantén la voz provista con su atribución. No adjuntes grabaciones personales.
3. Usa Python 3.12, Docker Compose v2 y el usuario del servicio. Desde la raíz, descarga los siete archivos de Pocket TTS en el directorio que realmente utiliza la instalación. El descargador valida cada tamaño y SHA-256 de `apps/voz/lia/modelos.json`. En la instalación por defecto se ejecuta lo siguiente.

```sh
python3 apps/voz/lia/modelos.py "${MODELS_DIR:-models}/voz"
```

4. En la copia de pruebas, utiliza el arranque habitual de FAME. Si faltan los modelos de conversación, su descarga puede ser grande. El siguiente comando también sirve para instalar y verificar los pesos de voz en el primer arranque. En Oracle conserva el valor de `ABRIR` y la configuración de red del servicio ya instalado.

```sh
FAME_VOZ=1 bash apps/nube/movil.sh
```

5. Comprueba que están sanos `motor`, `puerta` y `voz`. El perfil de Compose `voz` se activa automáticamente al encontrar `voz/pocket/bundle.json` en el directorio de modelos. El motor y la síntesis se comunican por `/voz/lia.sock`. No abras nuevos puertos ni actives `ABIERTO=1` en producción. Mantén el pase del propietario y el cifrado. Mide memoria, demora del primer audio y pausas durante varias llamadas. Si el equipo se queda sin RAM, valida con el modelo de conversación pequeño antes de publicar.
6. En una máquina de pruebas separada, sigue `apps/voz/lia/README.md` y ejecuta las pruebas de `docs/INTEGRAR-VOZ.md`. La prueba privada levanta un modelo simulado y necesita libres 8099 y 18085. Para la API completa usa un servidor aislado con el modelo real. Verifica que un teléfono sin autorización no recibe audio y que se respeta cualquier petición de parar.
7. Compila con JDK 21, Gradle 8.14.3 y SDK 36. Mantén `mx.fame.prueba` y el certificado original. Incrementa la versión de publicación según la ya instalada. Con la firma disponible por el canal seguro habitual, ejecuta desde `apps/android`.

```sh
gradle :app:testDebugUnitTest :app:assembleRelease
```

8. Prueba la actualización sobre la app existente sin borrar datos. Verifica que `conexion.json` sea el de la instalación autorizada. En dos chats diferentes, escribe «márcame». Comprueba el aviso con la app visible y en segundo plano, el rechazo, el vencimiento tras 45 segundos y que un aviso vencido no pueda abrir el micrófono. Revisa el primer permiso de micrófono y el de notificaciones en Android 13 o posterior.
9. Al contestar, espera el saludo y di «sí, dime lo que me ibas a contar». Prueba «habla más bajito», «habla normal», interrupción tocando el avatar, pausa y colgar. Verifica que el chat original siga intacto, que el tema continúe al volver a escribir y que otro personaje no conozca esa conversación. Borra solo la memoria de llamadas de uno de ellos.
10. Comprueba una nota espontánea, el botón de reproducción y su transcripción. Prueba las dos variantes, el fondo apagado, un chat silenciado y una caída del servicio de voz. Repite con una llamada larga y confirma que no se guarda el micrófono. Revisa consumo de memoria con el modelo grande.
11. Una vez autorizada la publicación y superadas las pruebas, despliega primero el servidor compatible y después la app firmada. Si falla la síntesis, conserva la conversación y el respaldo de Android. Para revertir, restaura las imágenes y configuración anteriores del servidor y publica una corrección firmada con versión superior. No desinstales la app ni elimines sus datos.
