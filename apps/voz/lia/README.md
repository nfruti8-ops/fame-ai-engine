# Voz de Lía

Voz sintética para el motor Pocket TTS en español. Conectada a las llamadas y notas de voz de los chats individuales en Android. La activación del servicio en el servidor se explica abajo.

`voz.npz` tiene tres perfiles: `natural`, `viva` (feliz) y `tranquila` (triste, suave). Salen de la voz oficial «azelma» de Kyutai: se generaron frases en español, se escogieron las tomas más limpias y con ellas se volvió a condicionar el modelo. Funcionan con el modelo `int8` que trae el motor, sin cambiarlo.

Con ese modelo y la ecualización del motor, en la toma elegida de la frase «natural», la relación armónicos/ruido fue de 19.1 dB y el jitter de 1.8 %. Con el perfil original de «azelma», en otra toma, fueron 8.3 dB y 3.8 %. Son mediciones de una sola frase, no una prueba de escucha.

La risa sale de su propia voz al escribir «Jajá, jajajá» o «¡Ja, ja, ja, ja!». Un detector de sonidos no la reconoce como risa espontánea. No hay tos ni suspiros.

| Archivo | Origen | Licencia |
|---|---|---|
| `voz.npz` | VCTK, voz p303, por medio de [kyutai/tts-voices](https://huggingface.co/kyutai/tts-voices); modelo Pocket TTS de Kyutai | CC BY 4.0 |

## Cómo activarla

El paquete conserva el perfil original y su [licencia](CC-BY-4.0.txt). Las opciones **Lia voz 1** y **Lia voz 2** utilizan la misma voz base. La primera parte de `natural` y la segunda de `viva`. El motor usa `tranquila` para una petición de volumen bajo o un tono triste. Emplea `natural` para molestia y `viva` para alegría. El resultado es una aproximación con tres registros.

Se enciende sola con el servidor. Necesita Python 3.11 o posterior y Docker Compose v2, y conserva la carpeta de modelos, las llaves y los datos.

```sh
bash apps/nube/movil.sh              # con voz
FAME_VOZ=0 bash apps/nube/movil.sh   # sin voz
```

Si la voz no se puede descargar o construir, el chat enciende igual y la app usa la voz del teléfono. `movil.sh` lo vuelve a intentar en el siguiente arranque.

El proceso normal de FAME descarga los modelos de conversación si faltan. La opción de voz descarga siete archivos públicos adicionales de [Pocket TTS en español](https://huggingface.co/OpenVoiceOS-Model-Exports/pockettts-es-kyutai-unicode) en `models/voz/pocket/` o dentro de `$MODELS_DIR/voz/pocket/`. [modelos.json](modelos.json) contiene URL, tamaño y SHA-256 de cada uno. Para descargar solo estos archivos sin iniciar FAME se usa `python3 apps/voz/lia/modelos.py models/voz`. Las descargas se verifican antes de reemplazar archivos y el servicio verifica todos los pesos al arrancar.

El contenedor separado, del perfil de Compose `voz`, solo monta esos pesos en lectura y un directorio temporal para el socket compartido con el motor. Sin acceso a internet, sin puerto y sin la llave. Tiene un límite propio de 1200 MiB. Revisar la memoria total y la latencia junto con el modelo de conversación antes de publicar. Si falta el servicio, Android intenta usar su sintetizador local. El reconocimiento de voz depende del teléfono y puede usar servicios externos, como indica la app.

## Prueba aislada en Linux

Desde esta carpeta, con Python 3.12 y los pesos ya verificados. Los siguientes comandos usan dos terminales en el mismo entorno virtual. Elige un directorio privado para el socket.

```sh
python3 -m venv .venv
.venv/bin/pip install -r requirements.txt
MODELOS_VOZ="$PWD/../../../models/voz" VOZ_SOCKET="$PWD/lia.sock" .venv/bin/python motor.py
```

En la segunda terminal, desde esta misma carpeta, se comprueban la señal y las dos alternativas sin guardar archivos de audio. El segundo comando arranca temporalmente un servidor de prueba con un modelo de texto simulado. Ejecutarlo en una máquina de pruebas con los puertos 8099 y 18085 libres.

```sh
VOZ_SOCKET="$PWD/lia.sock" .venv/bin/python prueba.py
VOZ_SOCKET="$PWD/lia.sock" node ../../nube/prueba_privado.cjs
```
