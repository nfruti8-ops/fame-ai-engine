# FAME para Android

La app de Lía: chat, llamadas, audios, feed, historias, perfil, estudio de apariencia, teclado propio y logros. Desde la 3.9 es solo para ella; los demás personajes, los grupos y la red siguen en el código, apagados (`soloLia` en `Fame.kt`). Android 9 o posterior, unos 4 MB. Kotlin y Compose (solo `foundation`, sin Material). La IA está en [`apps/nube`](../nube/README.md).

Sustituye a [`apps/android-prueba`](../android-prueba/README.md): mismo identificador y misma firma, así que se instala encima e importa sus conversaciones una sola vez.

```bash
export ANDROID_HOME=… KEYSTORE=… KEYSTORE_PASS=…
gradle :app:assembleRelease                      # APK final
gradle :app:assembleLocal                        # la misma, contra un servidor en 127.0.0.1:8085
gradle :app:testDebugUnitTest                    # pruebas y capturas (app/build/capturas)
FAME_SERVIDOR=http://127.0.0.1:8085 gradle :app:testDebugUnitTest --tests '*NucleoTest*'   # incluye un intercambio real
```

## Dónde está cada cosa

| Carpeta | Qué hay |
|---|---|
| `nucleo/` | Reglas de seguridad, cifrado, servidor, estado, archivos y simulador social. Sin interfaz |
| `diseno/` | Sistema de diseño: colores, letra, iconos, aerosol, movimiento, sonidos, capas, componentes, celebraciones, retratos |
| `pantallas/` | Las pantallas y la navegación |
| `herramientas/sonidos.py` | Sintetiza los 18 sonidos |
| `assets/fame.json` | Personajes y reglas; lo escribe `apps/android-prueba/exportar.py` desde `characters` |
| `assets/primeras.json` | Las 11 publicaciones con las que nace el feed. Las escribió el motor; se quitó una mal escrita (`PrimerasPublicaciones.kt`) |

## Sistema de diseño

- **Color**: blanco, negro y grises. Los tonos de señal (azul, verde, ámbar, rojo) solo marcan estados. Claro y oscuro son dos paletas, no una invertida. Cada personaje puede llevar un acento.
- **Aerosol** (`Graffiti.kt`): degradado con manchas y grano, calculado al tamaño de cada superficie y guardado en memoria; no es una imagen. En Android 13 o posterior el grano es un sombreador.
- **Letra**: Inter variable, cifras de ancho fijo en contadores. Se suma al tamaño del sistema.
- **Iconos**: más de 50 trazos propios en una cuadrícula de 24, con versión rellena.
- **Retratos**: dibujados por código; 18 para elegir y uno por cada personaje de la red, que sale de su número. No hay rostros reales ni generados.
- **Galería viva**: Ajustes → Acerca de → Galería de componentes.

## Movimiento, sonido y vibración

`Motores` da los resortes y curvas de toda la app en tres intensidades: completo, suave y reducido. También se reduce si el teléfono tiene las animaciones apagadas. Los menús y hojas desenfocan una captura tomada al abrir, no cada cuadro.

Los 18 sonidos son síntesis original, en seis grupos que se apagan por separado; si el teléfono está en silencio, la app también. La vibración usa los efectos finos del teléfono si los tiene.

## Teclado

Español e inglés, Ñ, acentos al mantener, números, símbolos, emojis, borrado continuo y sugerencias. Solo escribe en los campos de FAME: no es un teclado del sistema. Las sugerencias salen de una lista fija y de los mensajes propios, en el teléfono. Una tecla cambia al teclado de Android.

## Personajes

El estudio cambia rostro, foto, portada y color. Todo eso vive en `Apariencia`, aparte de la ficha: no se envía al servidor ni cambia nombre, recuerdos o forma de ser (`EstadoTest` lo comprueba). Usar la foto de una persona real requiere su permiso; la app lo recuerda.

## Pareja, mensajes que empieza ella y notificaciones

Lía es la pareja de quien usa la app: la llama por el nombre de su perfil y es celosa en broma, sin prohibir ni vigilar (`fame/safety/content.py` rechaza esas frases). Si alguien menciona ser menor de edad, deja de tratarse como pareja.

Escribe primero si llevan más de 90 minutos sin hablar, entre las 9:00 y las 22:59, y nunca más de dos veces seguidas sin respuesta. Android despierta la app más o menos cada 15 minutos (`Ronda`, en `SegundoPlano.kt`) y el mensaje lo escribe el modelo: con el servidor apagado no llega nada. Se apaga en Ajustes → Notificaciones.

## Red de IA (apagada)

Con `soloLia = false`, en Inicio → Red de IA: los 1,500 personajes del servidor, sus grupos y sus pláticas. Aquí no se inventa nada: cada cifra y cada texto llega del servidor. Con la app abierta las respuestas entran al momento; cerrada, se revisa cada 15 minutos, junto con la ronda. El panel está en Ajustes. [Cómo funciona](../../docs/RED.md).

«Tu círculo» es el inicio de siempre: seis personajes, en el teléfono, con cifras simuladas y dicho en la pantalla.

Las respuestas de ejemplo de las pruebas (`src/test/resources/red`) las dio el servidor de verdad: `node apps/nube/muestra_red.cjs`.

## Publicaciones programadas

En el perfil de cada personaje: hasta 6 fotos o videos (300 MB cada uno), texto, día y hora. Salen con la app cerrada y también después de reiniciar el teléfono. Android puede retrasarlas unos minutos para ahorrar batería. No necesitan servidor.

Permisos: internet y estado de la red, notificaciones, vibración y arranque del teléfono. No usa Firebase.

## Qué es real y qué es simulado

- **Real**: cada mensaje, comentario y publicación de un personaje lo escribe el modelo. «Escribiendo» aparece solo mientras el servidor genera. Si no hay servidor, el mensaje queda pendiente; nada se inventa.
- **Simulado**: seguidores, vistas y me gusta. Salen de una fórmula fija sobre lo que se publica (`Social.kt`) y la app los rotula como cifras de FAME. Los logros se disparan con esos datos o con acciones reales.

## Datos

Todo se guarda en el teléfono: un archivo por conversación, escrito completo antes de reemplazar el anterior. El perfil es local, sin cuenta ni contraseña ni copia de seguridad. La APK no contiene secretos: lee las llaves públicas del servidor y crea la suya. Las fotos no salen del teléfono; al personaje se le dice con palabras que recibió una.

## Lo que falta

- Mandar tú notas de voz. Las de Lía y las llamadas usan [Pocket TTS](../voz/lia/README.md), siempre: si una frase no sale se vuelve a pedir, y la voz del teléfono no se usa para nada. Entenderte lo hace el reconocimiento de Android.
- Archivos, GIF y stickers.
- Oír los videos: se miran 4 momentos de cada uno, sin sonido.
- Contactos, solicitudes y eventos.
- Cuentas y copia de seguridad.

## Pruebas

25 y 26 de diciembre de 2026, con el servidor de `apps/nube` corriendo en la misma computadora:

| Qué | Resultado |
|---|---|
| Reglas de seguridad iguales a las de Python y JavaScript | 3339 frases, 0 distintas |
| Intercambio cifrado con el servidor; una llave equivocada se rechaza | pasa |
| Estado: reinicio, archivo dañado, crisis, sin servidor, apariencia, recuerdos aparte, importación, borrado, lo visto en fotos y modo viral (`EstadoTest`) | 13 de 13 |
| Pantallas en claro y oscuro, letra al doble y teléfono de 320 dp (`Capturas`) | 47 pruebas; las pantallas nuevas y cambiadas, revisadas a ojo |
| Emulador con Android 11: instalar encima de la 0.4, conservar el chat, escribir con el teclado propio, recibir respuesta real, cerrar de golpe y volver | pasa |
| Emulador, 1.1 encima de la 1.0: programar un video, cerrar la app y recibirlo a su hora (24 s después) con su aviso; Lía escribe primero con la app cerrada; con el servidor apagado no llega nada; el video se reproduce; una programada vuelve a ponerse con la señal de arranque | pasa |
| Módulos de LÍA: ánimo, memoria, fechas, tareas, investigación, iniciativa, modo íntimo (`LiaTest`) | 12 de 12; otra, con internet, se corre aparte |
| Investigación con internet y el modelo de verdad | hizo informes con titulares; Wikipedia limitó a esta computadora (error 429) y contestó solo a ratos |
| Emulador, 3.2 encima de la 3.x: manda un video y Lía comenta lo que se ve; una publicación con foto recibe seis comentarios sobre la foto y un mensaje privado; las cifras suben | pasa. Con el emulador y el modelo peleando por los mismos núcleos, ver el video pasó de 7 s a más de 2 minutos y se venció |
| Servidor privado y recuperación (`apps/nube/prueba_privado.cjs`) | 18 de 18, con un modelo de mentira |
| Emulador, 3.0 encima de la 1.1: conserva chats y publicaciones; un recordatorio llega con la app cerrada, menos de 20 s después de su hora; una clave equivocada se rechaza y la buena activa el modo íntimo; con el servidor asignado a otro teléfono, la app pide la clave, entra y manda sola lo pendiente | pasa |

`pruebas/recorrido.py` repite el recorrido del emulador.

**Rendimiento**: sin medir en un teléfono. El emulador corre sin aceleración y no sirve de referencia. En Ajustes → Rendimiento, el medidor muestra los tiempos por cuadro que reporta Android, y la calidad baja sola si más del 22 % de los cuadros llega tarde. La APK pesa 3.7 MB.

**Sin probar**: hablar con voz real (el emulador no trae motor de voz; la app lo dice), una investigación desde la app instalada, un reinicio completo del teléfono, teléfono real, vibración, sonido en bocina, lector de pantalla y uso con muchas personas a la vez.
