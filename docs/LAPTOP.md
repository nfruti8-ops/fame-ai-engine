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
- **Micrófono.** Apagado de fábrica. Se elige y se prueba. **Platicar por voz todavía no está.**
- **Voz.** Lee una respuesta, o todas, con la voz de Lía del servidor. Se elige la bocina y el volumen.
- **Detener.** Para en ese momento. También se puede apagar el agente completo en Ajustes.
- **Registro.** En Ajustes sale todo lo que ha hecho. No sale de la computadora.

## Lo que no hace

No mueve el ratón, no escribe en otros programas, no abre aplicaciones ni ve la pantalla. Fuera de su carpeta no lee nada. La ventana no tiene acceso a la computadora: solo puede pedir lo que está en la lista `acciones` de `nucleo/app.cjs`.

## Hacer el instalador

```bash
apt-get install -y nsis            # makensis
mkdir h && (cd h && npm init -y && npm i resedit @electron/fuses --ignore-scripts)
curl -LO https://github.com/electron/electron/releases/download/v45.8.2/electron-v45.8.2-win32-x64.zip
bash apps/escritorio/empaquetar.sh electron-v45.8.2-win32-x64.zip h salida
```

Con `RAPIDO=1` tarda segundos en vez de minutos y el archivo sale más grande.

Se instala solo para la cuenta que lo abre, sin permisos de administrador, y ocupa unos 310 MB. No está firmado: Windows avisa «editor desconocido» y hay que tocar **Más información → Ejecutar de todas formas**. Quitar ese aviso cuesta: hace falta un certificado de firma de código.

## Pruebas

```bash
node apps/escritorio/prueba_nucleo.cjs
ELECTRON=<ruta de electron> xvfb-run -a node apps/escritorio/prueba_ventana.cjs   # la app de verdad, contra un servidor de mentira
node apps/nube/prueba_llaves.cjs                                                 # el código y la llave de la laptop
```
