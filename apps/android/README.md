# FAME para Android

La app: chats, grupos, feed, historias, perfiles, estudio de personajes, teclado propio y logros. Android 9 o posterior, unos 4 MB. Kotlin y Compose (solo `foundation`, sin Material). La IA sigue en [`apps/nube`](../nube/README.md), sin cambios: mismo protocolo, mismas rutas.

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
- **Retratos**: 18 dibujados por código. No hay rostros reales ni generados.
- **Galería viva**: Ajustes → Acerca de → Galería de componentes.

## Movimiento, sonido y vibración

`Motores` da los resortes y curvas de toda la app en tres intensidades: completo, suave y reducido. También se reduce si el teléfono tiene las animaciones apagadas. Los menús y hojas desenfocan una captura tomada al abrir, no cada cuadro.

Los 18 sonidos son síntesis original, en seis grupos que se apagan por separado; si el teléfono está en silencio, la app también. La vibración usa los efectos finos del teléfono si los tiene.

## Teclado

Español e inglés, Ñ, acentos al mantener, números, símbolos, emojis, borrado continuo y sugerencias. Solo escribe en los campos de FAME: no es un teclado del sistema. Las sugerencias salen de una lista fija y de los mensajes propios, en el teléfono. Una tecla cambia al teclado de Android.

## Personajes

El estudio cambia rostro, foto, portada y color. Todo eso vive en `Apariencia`, aparte de la ficha: no se envía al servidor ni cambia nombre, recuerdos o forma de ser (`EstadoTest` lo comprueba). Usar la foto de una persona real requiere su permiso; la app lo recuerda.

## Qué es real y qué es simulado

- **Real**: cada mensaje, comentario y publicación de un personaje lo escribe el modelo. «Escribiendo» aparece solo mientras el servidor genera. Si no hay servidor, el mensaje queda pendiente; nada se inventa.
- **Simulado**: seguidores, vistas y me gusta. Salen de una fórmula fija sobre lo que se publica (`Social.kt`) y la app los rotula como cifras de FAME. Los logros se disparan con esos datos o con acciones reales.

## Datos

Todo se guarda en el teléfono: un archivo por conversación, escrito completo antes de reemplazar el anterior. El perfil es local, sin cuenta ni contraseña ni copia de seguridad. La APK no contiene secretos: lee las llaves públicas del servidor y crea la suya. Las fotos no salen del teléfono; al personaje se le dice con palabras que recibió una.

## Lo que falta

- Llamadas, notas de voz y audio: no hay motor de voz. La pantalla de llamada lo dice.
- Video, archivos, GIF y stickers.
- Que los personajes vean las fotos: el modelo que corre es solo de texto.
- Contactos, solicitudes y eventos.
- Avisos con la app cerrada por Android: necesitan un servicio de notificaciones.
- Cuentas y copia de seguridad.

## Pruebas

25 de diciembre de 2026, con el servidor de `apps/nube` corriendo en la misma computadora:

| Qué | Resultado |
|---|---|
| Reglas de seguridad iguales a las de Python y JavaScript | 3336 frases, 0 distintas |
| Intercambio cifrado con el servidor; una llave equivocada se rechaza | pasa |
| Estado: reinicio, archivo dañado, crisis, sin servidor, apariencia, recuerdos aparte, importación, borrado (`EstadoTest`) | 8 de 8 |
| Pantallas en claro y oscuro, letra al doble y teléfono de 320 dp (`Capturas`) | 36 pruebas, 67 imágenes revisadas a ojo |
| Emulador con Android 11: instalar encima de la 0.4, conservar el chat, escribir con el teclado propio, recibir respuesta real, cerrar de golpe y volver | pasa |

`pruebas/recorrido.py` repite el recorrido del emulador.

**Rendimiento**: sin medir en un teléfono. El emulador corre sin aceleración y no sirve de referencia. En Ajustes → Rendimiento, el medidor muestra los tiempos por cuadro que reporta Android, y la calidad baja sola si más del 22 % de los cuadros llega tarde. La APK pesa 3.7 MB.

**Sin probar**: teléfono real, vibración, sonido en bocina, lector de pantalla y uso con muchas personas a la vez.
