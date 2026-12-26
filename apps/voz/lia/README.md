# Voz de Lía

Voz sintética para el motor Pocket TTS en español. Aún no está conectada a la app: la llamada no está hecha.

`voz.npz` tiene tres perfiles: `natural`, `viva` (feliz) y `tranquila` (triste, suave). Salen de la voz oficial «azelma» de Kyutai: se generaron frases en español, se escogieron las tomas más limpias y con ellas se volvió a condicionar el modelo. Hay que usar el modelo completo (`flow_lm_main.onnx`); la versión `int8` suena más áspera.

En una frase, medida con Praat después de la ecualización: relación armónicos/ruido 8.3 → 18.7 dB y jitter 3.8 → 1.8 %. Son mediciones de una sola frase, no una prueba de escucha.

El motor no sabe reír, toser ni suspirar: en 224 intentos el detector no reconoció ninguno. Esos sonidos son grabaciones de una persona voluntaria adulta.

| Archivo | Origen | Licencia |
|---|---|---|
| `voz.npz` | VCTK, voz p303, por medio de [kyutai/tts-voices](https://huggingface.co/kyutai/tts-voices); modelo Pocket TTS de Kyutai | CC BY 4.0 |
| `risa.flac`, `tos.flac`, `suspiro.flac` | [VocalSound](https://github.com/YuanGongND/vocalsound), Gong, Yu y Glass 2022; recortados y ecualizados | CC BY-SA 4.0 |
