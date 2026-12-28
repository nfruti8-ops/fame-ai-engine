# ORIGEN en la laptop

La app de escritorio de LÍA AGENTE, para Windows 10 u 11 de 64 bits. Usa el mismo servidor que el teléfono; no trae otro modelo ni otra voz. Está en [`apps/escritorio`](../apps/escritorio).

Lía pareja no está aquí: sigue solo en el teléfono, con su memoria. Las pláticas del agente en la laptop y en el teléfono son distintas; todavía no se pasan de una a otra.

## Conectarla

1. Abre ORIGEN. Enseña un código de 8 letras y números que vale 10 minutos.
2. En el teléfono: **Ajustes → Mi laptop**, escribe el código y acepta.

La laptop entra sola. Para quitarla, tócala en esa misma pantalla del teléfono: deja de entrar al momento.

Si tu servidor no es el de fábrica, en el teléfono usa **Conectarla con un código largo** y pégalo en la laptop.

**Por qué es seguro.** La laptop crea un secreto que nunca sale en pantalla. El código solo sirve para que tú digas que sí; la llave se entrega una vez y solo a quien tiene ese secreto. La llave queda cifrada con tu cuenta de Windows, y solo abre cuatro cosas del servidor: `/v1/agente`, `/v1/estado`, `/v1/decir` y `/v1/ver`. No ve chats, recuerdos ni la red, y no puede abrir el modo íntimo. Se cuenta cada paso, hasta 3,000 al día.

| Ruta | Quién | Qué hace |
|---|---|---|
| `/v1/enlazar` con `pedir`, `secreto`, `nombre` | La laptop, sin llave | Da `codigo` y `dura` |
| `/v1/enlazar` con `esperar`, `secreto` | La laptop | `falta` o, una sola vez, `llave` |
| `/v1/llaves` con `mirar`, `codigo` | El teléfono del dueño | De qué computadora es |
| `/v1/llaves` con `aceptar`, `codigo` | El teléfono del dueño | Crea la llave de la laptop; no la recibe |

## Qué hace

Lo mismo que LÍA AGENTE en el teléfono ([docs/AGENTE.md](AGENTE.md)): investiga, hace cuentas, lleva tareas y recordatorios, escribe archivos, prueba programas y recuerda decisiones, por proyectos y con los tres niveles. A la derecha, el panel **Trabajo** enseña cada paso real conforme pasa. Los siete brazos del símbolo son sus herramientas: uno se mueve solo cuando esa herramienta se está usando.

- **Archivos.** Solo en `Documentos\ORIGEN`, una carpeta por proyecto. Lo que borra o reemplaza va a una papelera.
- **Cámara.** Apagada de fábrica. Se abre al tomar una foto o probarla y se cierra al terminar o al tapar la ventana. Se manda solo la foto que tomas, y lo que ve te lo escribe antes de que lo envíes.
- **Hablar.** El botón de las ondas abre una plática hablada: te escucha, contesta con la voz de Lía y vuelve a escuchar. Si le hablas encima, se calla y atiende lo nuevo. «Para», «espera» o «ya» la callan sin mandar nada.
- **Dictar.** El micrófono del cuadro de escribir pone lo que dices como texto, para revisarlo antes de enviarlo.
- **Micrófono.** Apagado de fábrica; la primera vez pregunta. Solo está abierto mientras hablas, dictas o lo pruebas, y abajo a la izquierda se ve. Lo que dices se convierte en texto **en la computadora**: el sonido no sale de ahí ni se guarda. Al servidor llega el texto.
- **Voz.** Lee una respuesta, o todas, con la voz de Lía del servidor. Se elige la bocina y el volumen.
- **Detener.** Para en ese momento. También se puede apagar el agente completo en Ajustes.
- **Registro.** En Ajustes sale todo lo que ha hecho. No sale de la computadora.

## Lo que no hace

No mueve el ratón, no escribe en otros programas, no abre aplicaciones ni ve la pantalla. Fuera de su carpeta no lee nada. La ventana no tiene acceso a la computadora: solo puede pedir lo que está en la lista `acciones` de `nucleo/app.cjs`.

## El oído

Corre en un proceso aparte (`oido.cjs`), que se abre al hablar y se cierra a los diez minutos de no usarse para devolver la memoria.

| Pieza | Qué hace | Licencia |
|---|---|---|
| [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) 1.13.8 | Corre los modelos sin internet ni tarjeta de video | Apache 2.0 |
| [Kroko ASR](https://huggingface.co/Banafo/Kroko-ASR), español | Escribe mientras hablas | CC BY-SA |
| [Silero VAD](https://github.com/snakers4/silero-vad) | Distingue tu voz del silencio | MIT |

Son dependencias nuevas, solo de la laptop: el servidor y el teléfono no cambian. Sin la carpeta del oído la app funciona igual, menos hablar y dictar.

Medido en 4 núcleos: abre en 3 a 4 segundos, ocupa unos 360 MB mientras se usa y procesa un segundo de sonido en 0.03 a 0.05. El texto final sale unos 0.45 segundos después de que callas, que es lo que espera para saber que terminaste.

## Hacer el instalador

```bash
apt-get install -y nsis            # makensis
mkdir h && (cd h && npm init -y && npm i resedit @electron/fuses --ignore-scripts)
curl -LO https://github.com/electron/electron/releases/download/v45.8.2/electron-v45.8.2-win32-x64.zip
bash apps/escritorio/bajar_oido.sh oido                                             # 172 MB, cada archivo con su huella
bash apps/escritorio/empaquetar.sh electron-v45.8.2-win32-x64.zip h salida oido
```

Con `RAPIDO=1` tarda segundos en vez de minutos y el archivo sale más grande.

Se instala solo para la cuenta que lo abre, sin permisos de administrador, y ocupa unos 480 MB. No está firmado: Windows avisa «editor desconocido» y hay que tocar **Más información → Ejecutar de todas formas**. Quitar ese aviso cuesta: hace falta un certificado de firma de código.

## Pruebas

```bash
node apps/escritorio/prueba_nucleo.cjs
ELECTRON=<ruta de electron> xvfb-run -a node apps/escritorio/prueba_ventana.cjs   # la app de verdad, contra un servidor de mentira
node apps/escritorio/prueba_viva.cjs                                             # los turnos de la plática hablada
ELECTRON=… OIDO=<carpeta> GRABA=<voz.wav> GRABA2=<otra.wav> xvfb-run -a node apps/escritorio/prueba_hablar.cjs
node apps/nube/prueba_llaves.cjs                                                 # el código y la llave de la laptop
```
