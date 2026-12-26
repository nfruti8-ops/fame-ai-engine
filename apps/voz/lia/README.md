# Voz de Lía

Voz sintética para el motor Pocket TTS en español. Aún no está conectada a la app: la llamada no está hecha.

`voz.npz` tiene tres perfiles: `natural`, `viva` (feliz) y `tranquila` (triste, suave). Salen de la voz oficial «azelma» de Kyutai: se generaron frases en español, se escogieron las tomas más limpias y con ellas se volvió a condicionar el modelo. Funcionan con el modelo `int8` que trae el motor, sin cambiarlo.

Con ese modelo y la ecualización del motor, en la toma elegida de la frase «natural», la relación armónicos/ruido fue de 19.1 dB y el jitter de 1.8 %. Con el perfil original de «azelma», en otra toma, fueron 8.3 dB y 3.8 %. Son mediciones de una sola frase, no una prueba de escucha.

La risa sale de su propia voz al escribir «Jajá, jajajá» o «¡Ja, ja, ja, ja!». Un detector de sonidos no la reconoce como risa espontánea. No hay tos ni suspiros.

| Archivo | Origen | Licencia |
|---|---|---|
| `voz.npz` | VCTK, voz p303, por medio de [kyutai/tts-voices](https://huggingface.co/kyutai/tts-voices); modelo Pocket TTS de Kyutai | CC BY 4.0 |
