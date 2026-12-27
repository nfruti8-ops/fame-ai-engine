# Motores de voz

Para conectar una voz a la app: [guía](INTEGRAR-VOZ.md).

La llamada de Lía usa Pocket TTS en español. La instalación y las huellas están en [`apps/voz/lia`](../apps/voz/lia/README.md). La herramienta `scripts/voz/traer.py` los trae desde un enlace y los describe antes de decidir.

```sh
python3 -I scripts/voz/traer.py bajar  ENLACE nombre [--sha256 HEX]
python3 -I scripts/voz/traer.py copiar nombre
python3 -I scripts/voz/traer.py ver    nombre
```

| Paso | Qué hace |
|---|---|
| bajar | Google Drive, Dropbox, Hugging Face o enlace directo `https`. Si se corta, continúa. Calcula el sha256 y lo compara con el que des o el que publique el sitio; lee completo el zip o tar. El original queda de solo lectura |
| copiar | comprueba que el original no cambió y trabaja sobre una copia. Rechaza comprimidos que escriben fuera de su carpeta o que ocupan demasiado |
| ver | formatos, tensores, arquitectura de los programas, dependencias, configuración y licencia. No ejecuta nada: de los `.pt` solo lee qué llamarían al cargarse |

Los archivos van en `~/voces`, fuera del repositorio, que es público. Los enlaces tampoco se guardan aquí.

Probado con un modelo de 60 MB de Hugging Face (huella igual a la publicada) y uno de 499 MB de Google Drive, también cortando la descarga en 128 MB y continuándola. Dropbox solo tiene prueba de conversión del enlace. No se ha probado con archivos de 1.3 GB.

## Antes de integrar un motor

1. Funciona solo: genera audio en español en un procesador ARM, sin tarjeta gráfica.
2. Se mide cuánto tarda en sonar la primera palabra y cuánta memoria usa junto al modelo de lenguaje.
3. Su licencia lo permite.
4. Si imita la voz de una persona real, hay autorización grabada de esa persona.
