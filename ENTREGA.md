# FAME 3.4.1 · Llamadas y audios

El ZIP contiene el proyecto completo para revisión y despliegue. La app instalada y el servidor real siguen sin cambios. La guía [INSTRUCCIONES-PARA-CLAUDE.md](INSTRUCCIONES-PARA-CLAUDE.md) tiene un mensaje para pedir solo pruebas y otro para solicitar la publicación.

## Cómo se usa después de instalarlo

- Abre un chat individual y escribe **márcame**. También puedes decirlo con el dictado y enviar. La llamada es interna de FAME. No usa tu número de teléfono ni hace llamadas por la red celular.
- Toca **Contestar** o **Rechazar**. El aviso vence a los 45 segundos. Si permites las notificaciones, Android también muestra un aviso de llamada, salvo si silenciaste el chat. Los permisos, el modo de concentración y las restricciones de batería pueden limitar estos avisos.
- Al contestar, concede el permiso de micrófono si lo pide. Escucharás un saludo breve, elegido entre varias frases. Cuando diga «¿estás ahí?», contesta «sí, cuéntame». El personaje recibe el tema anterior y la indicación de retomar lo que prometió contarte. El contenido de la respuesta depende del modelo.
- Di **habla más bajito**, **habla normal** o **habla más fuerte**. Para interrumpir mientras piensa o habla, toca el avatar. El micrófono vuelve a escuchar. La llamada se pausa al mandar la app a segundo plano.
- En **Voz** elige **Lia voz 1** o **Lia voz 2**. La elección se aplica a los chats individuales. También puedes apagar el ambiente, las notas espontáneas o las llamadas por iniciativa del personaje.
- En una nota de voz, toca **Reproducir** o **Ver texto**. El audio se prepara en cuanto llega el mensaje. Se conservan hasta 24 tomas en memoria temporal. Si una toma ya salió de la memoria, se genera otra vez al tocarla. Si la síntesis falla, se intenta leer el texto con la voz del teléfono.

## 3.8.2: el servidor es solo de Lía, y habla bien en las llamadas

Solo cambia el servidor. La app 3.8 sirve igual.

- **Solo Lía.** La red de 1,500 personajes queda apagada (`RED=0` en `compose.yaml`). No se borró nada: con `RED=1` vuelve como estaba.
- **Las llamadas las contesta el mismo modelo del chat.** El ligero hablaba peor y viene apagado. Ya no se baja.
- **Ya no pega palabras** («luegoVoymeaverla»). El formato de la llamada limitaba la primera oración a 9 palabras, y al llegar al tope el modelo ya no podía poner un espacio. Pasaba desde la 3.8 cuando contestaba el modelo grande. Tampoco repite la frase con la que empieza.
- **Empieza antes y con menos silencios.** Las oraciones largas se van diciendo por partes, donde se respira.
- **Su voz y el modelo ya no se estorban.** Los hilos del modelo se quedaban ocupando el procesador mientras se esperaban entre sí. Con `GOMP_SPINCOUNT=3000` ceden el paso.
- **Menos memoria.** Lo que el modelo lee de la plática se guarda a la mitad de tamaño (q8_0), 1 GB menos. Antes el contenedor vivía pegado a su tope de 14 GB y releía partes del modelo del disco.
- `/v1/estado` dice si la voz está lista (`voz`). El servidor la ensaya al encender.
- Volver atrás: servidor `54a927d` (3.8.1) o `fbf7000` (3.7).

Medido con 4 hilos de un Xeon, 16 GB, el disco limitado a 24 MB/s y la voz real:

| | 3.8.1 | 3.8.2 |
|---|---|---|
| El modelo, solo | 7.6 fichas por segundo | 8.5 |
| El modelo mientras ella habla | menos de 1.5 | 3.7 |
| En la llamada, empieza a oírse | 6.6 s en el turno que se midió, con palabras rotas | 5 a 6 s |
| Hueco más largo entre frases | 6.7 s | 1 a 2 s |

**Por qué un audio pudo salir con la voz del teléfono.** Si una sola frase no llega a tiempo (18 s), la app 3.8 lee el audio completo con la voz del teléfono. No se vio en el servidor de Oracle, así que es la explicación más probable, no una comprobada. En la prueba, 1 frase de 140 letras tarda unos 7 s.

## 3.8.1: el servidor dejaba de contestar

- **Qué pasó.** La 3.8 encendía en máquinas de 16 GB el modelo ligero de las llamadas junto al grande. El grande ya ocupa 13.5 GiB, así que no cabían los dos: el sistema soltaba partes del modelo y las volvía a leer del disco sin parar. En el servidor de Oracle ese disco lee a unos 24 MB por segundo, y ningún mensaje se contestaba. No se vio antes de publicar porque el disco de la máquina de prueba es mucho más rápido.
- **Arreglo, solo en el servidor.** El modelo ligero ya no se baja ni se enciende con menos de 22 GB de memoria. Con más, si la memoria se aprieta, se apaga solo y sigue el grande. La app 3.8 sirve igual.
- **Qué cambia.** En una máquina de 16 GB las llamadas las contesta el grande: vuelven a tardar 7 a 8 s en empezar y a tener pausas entre frases de hasta 5 s. El sonido continuo de la app, los audios largos y el modo complaciente se quedan.
- **Comprobado** con 16 GB y el disco limitado a 24 MB/s. Antes, un audio pedido por chat no llegó ni en 80 s y el procesador esperaba al disco el 97 % del tiempo. Ahora: 32 s para un audio de 121 palabras y 13 s para un mensaje. En máquinas de más de 16 GB no se ha probado.
- Volver atrás: servidor `fbf7000` (3.7).

## 3.8: llamadas de corrido, audios que sí son largos y modo complaciente

- **Llamadas de corrido.** Antes la llamada usaba el mismo formato del chat: varios mensajitos, cada uno con su propio sonido de fondo que empezaba y se cortaba. Ahora es una sola respuesta hablada, y en la app todo sale por una sola pista: las frases van pegadas y el fondo no se corta hasta colgar (`Corriente.kt`).
- **Un modelo ligero solo para llamadas** (Gemma 4 E2B, 3.3 GB, Apache 2.0). El grande escribe más lento de lo que ella habla en una máquina de 2 núcleos, y por eso quedaban huecos. El ligero contesta con una ficha corta. Es más rápido, pero entiende menos que el del chat. Pide 22 GB de memoria (ver 3.8.1) y 6 GB libres de disco; si no está, las llamadas siguen con el grande. Si el grande escribe más de 11 fichas por segundo, tampoco se usa.
- **Parar sigue siendo parar.** Una crisis, un alto o algo con menores lo contesta el grande, y esos turnos tardan más. En una plática íntima, antes de que ella conteste se pregunta aparte si la otra persona quiere seguir; ante la duda, no sigue. Con 109 formas de decir que no o de titubear no se le pasó ninguna, y con 43 de querer seguir frenó de más en 5 (`node evaluations/platica/quiere.cjs`). La lista es nuestra y algunas reglas se ajustaron con ella, así que puede haber frases que no estén. En lo íntimo empieza a oírse a los 5 a 7.5 s, y la primera vez a los 14 s.
- **Audios.** Los de dos segundos salían de la app anterior, que convertía en nota una frase suelta. Ya no hace notas tan cortas, y reconoce más formas de pedir un audio.
- **Complaciente** (Lía → Cómo te trata, apagado de fábrica). Hace lo que le pides sin poner peros. No cambia los límites de FAME: nada gráfico, nada con menores ni a la fuerza, y si pides parar, para. Lo que no puede hacer, como mandar fotos o ir en persona, lo dice.
- **Versiones a la vista.** «Acerca de» muestra la de la app y la del servidor.
- **Encendido más corto.** El servidor mide el modelo grande una sola vez y lo recuerda.
- Volver atrás: servidor `fbf7000`, app `3e5657c`.

Medido con 2 núcleos de un Xeon, la voz real y el historial de una plática de 72 mensajes. El tiempo cuenta desde que se manda lo que dijo la persona hasta que hay voz lista; no incluye el reconocimiento de voz del teléfono ni la red:

| | Antes (modelo grande) | Ahora |
|---|---|---|
| Empieza a oírse | 7.0 y 8.1 s | 2.6 a 3.5 s; 7.2 s cuando la primera oración salió larga |
| Hueco entre frases | 1.6 a 5.4 s | casi siempre ninguno; el mayor, 1.6 s |

Estos tiempos son con el modelo ligero encendido y un disco rápido; no valen para una máquina de 16 GB. No se ha medido en el servidor de Oracle ni en un teléfono.

## 3.7: llaves para otras apps

- **Generador de llaves.** En Ajustes, «Llaves para otras apps»: crear con nombre, permisos y límite al día, ver cuánto se usan y borrar. El código se muestra una sola vez.
- **Comandos.** Texto, razonar, pareja, resumir, traducir, corregir, clasificar, extraer datos, ideas, ver fotos y voz. Imagen y video quedan reservados: contestan que falta el motor.
- **Un solo archivo para conectarse** (`apps/nube/cliente/fame-api.cjs`), con un puente local que habla el formato de chat de OpenAI.
- **Privacidad.** Una llave no ve los chats, no abre el modo íntimo y no entra a ninguna otra ruta. Usa el mismo puerto y el mismo cifrado. El servidor guarda solo su huella.
- **El dueño va primero.** Si escribe o llama, la otra app suelta el modelo y se reintenta sola.
- Guía, límites y tiempos medidos: [`docs/LLAVES.md`](docs/LLAVES.md). Pruebas: `node apps/nube/prueba_llaves.cjs`.
- Volver atrás: servidor `c33a9d4`, app `4b2deab`. Al volver, las llaves dejan de funcionar; no se pierde nada más.

## 3.6: llamadas más rápidas, audios largos e iniciativa

- **Por qué tardaba.** Con una plática larga, la ventana de mensajes se recorría cada dos turnos y el contexto cambiaba de lugar en todos. El modelo tenía que leer casi todo otra vez antes de hablar. Con el modo íntimo activo, además, escribía sus apuntes privados completos.
- **El hilo de la llamada** (`platica.cjs`). Mientras dura la llamada, la plática empieza siempre en el mismo mensaje y el contexto se queda donde se puso la primera vez. En cada turno solo se lee lo nuevo. Vive en memoria, es de un solo teléfono y se borra a los diez minutos. Si se borra una nota a media llamada, deja de usarse.
- **Modo íntimo por teléfono.** Los apuntes completos se cambian por una sola pregunta, si quiere seguir o parar, y solo cuando la plática va por ahí. Un «ya no» se detiene antes de que suene algo y una duda se pregunta. En una crisis, ante una falta de respeto, si alguien dice ser menor o si hay que poner un alto se conservan todos los apuntes.
- **Empieza a pensar antes.** La app pide la respuesta en cuanto la persona se calla, sin esperar a que el teléfono confirme que terminó. Si siguió hablando, la descarta sin dejar rastro. Una hora para llamar, una tarea, el volumen o una emergencia nunca se adelantan.
- **Reacción.** Si la respuesta aún no está, dice un «a ver…» con su misma voz. Se quita en Voz, en «Reaccionar mientras piensa». No sale si lo que oyó duele o si se le pidió parar.
- **Tiempos reales.** En Voz aparece cuánto tardó en empezar a contestar la última vez. El registro del servidor guarda solo los tiempos.
- **Audios largos.** «Cuéntame algo por audio» o «mándame un audio de tu día» da una sola nota con una historia corrida de 5 a 7 oraciones, que se graba mientras se escribe. Los 30 más recientes se guardan en el teléfono.
- **Escribe por su cuenta.** Hasta 8 veces al día, a partir de una hora de silencio y dentro del horario elegido. Se agregaron dos motivos: lo que hará mañana y algo que le da curiosidad. Después de dos mensajes sin respuesta espera. A veces lo cuenta en un audio.
- **Frases cortas que se perdían.** «Qué padre», «qué onda», «cuéntame» y otras parecidas trababan el motor de voz: tardaba 4.5 s y no salía nada. Ahora salen en 0.5 a 1.6 s. Si una palabra corta sale mochada, se repite la toma. La voz y su sonido son los mismos.
- **Un alto claro siempre para.** «Para tantito» dependía de lo que entendiera el modelo, que a veces lo leía como «para algo» (entendió «seguir» en 7 de 23 intentos). Ahora esa y otras frases claras detienen lo íntimo sin preguntarle. «No pares» no se confunde. Una duda como «nunca he hecho esto» también se pregunta siempre.
- **Sin atorarse.** Si el modelo repite lo mismo o se habla a sí mismo entre paréntesis, se queda solo lo que iba antes.
- **Llama de la nada.** Hasta dos veces al día, de 10 de la mañana a 10 de la noche, con cuatro horas o más entre una y otra. Lo primero que dice es para qué llamó. Si no se contestan dos seguidas, deja de intentarlo. No llama con el chat silenciado, en pausa, a media plática ni cerca de una crisis.

La red de personajes de IA no frena las llamadas: usa otro espacio del modelo, se detiene al abrir un chat y espera dos minutos y medio después del último mensaje.

Medido en la máquina de prueba de 4 núcleos, con el modelo grande y la clave activa. No es el servidor real:

| | Antes (3.5) | Ahora (3.6) |
|---|---|---|
| Texto de la primera frase, con el modo íntimo activo | 9.1 s, con una plática de 6 mensajes | 1.3 a 1.8 s, con 120 mensajes |
| Primer audio listo | no se midió | 2.0 a 3.5 s |
| Lo mismo, si la plática va en plan íntimo | no se midió | 3.4 a 5.8 s |
| Letras que se releen al contestar, con 300 mensajes | 818 en promedio, hasta 1,971 | 126 en promedio, hasta 608 |
| Duración de un audio pedido | hasta 10 s | 40 a 54 s, y tarda de 1 a 2 minutos en llegar |

La primera respuesta de una llamada tarda más, porque el modelo tiene que leer la plática completa: de 13 a 15 s en las pruebas, hablando a los 4 s de llamar. Para acortarlo, el servidor lee al encender la ficha del último personaje (guarda solo quién es y si iba el modo íntimo) y la app pide leer la plática al abrir el chat. Los tiempos no cuentan la red móvil. Son de pocas repeticiones, y en un servidor de 2 núcleos serán más altos.

## Revisión y publicación como 3.5

El resto de este documento es la entrega original. Al integrarla se cambió esto:

- **Arranque.** `movil.sh` instala la voz solo, sin `FAME_VOZ=1`. Si no se puede descargar o construir, el chat enciende igual y la app usa la voz del teléfono. `FAME_VOZ=0` la apaga.
- **Aviso de llamada.** Con la app abierta es una pastilla arriba, con su foto y los botones, y suena el tono del teléfono. Fuera de la app es una notificación con el mismo diseño. Con el teléfono bloqueado llena la pantalla (`Timbre.kt`), y para contestar hay que desbloquear.
- **Pantalla de llamada.** Recuadro azul con las orillas difuminadas, su foto, el tiempo, lo que se va diciendo y tres botones: micrófono, colgar y escribir.
- **Nota de voz.** Play y pausa, ondas y duración sacadas del audio, 1×, 1.5× y 2×, foto con micrófono (verde sin oír, azul oída) y transcripción.
- **Llamada más rápida.** Por teléfono el personaje contesta sin escribir antes sus apuntes privados («lee», «quiere», «hago»). Se conservan con el modo íntimo, en una crisis, ante una falta de respeto y si alguien dice ser menor, porque de ahí sale si hay que parar. Además, el servidor lee la plática mientras suena el timbre, mientras se oye la respuesta y mientras la persona habla (`/v1/adelantar`), y el saludo queda hecho antes de contestar.
- **Interrupciones.** Al cortar una frase, el motor de voz la suelta de inmediato y la siguiente sale con la misma voz. Antes podía salir con la del teléfono.
- **Llamadas a una hora.** «Márcame a las 10:30 de la noche», «mañana a las 8», «el viernes en la noche» o «en 20 minutos», por chat o en la llamada. La hora se entiende en el teléfono y ahí se guarda (`citas`); el personaje la confirma. Suena con la app cerrada y después de reiniciar el teléfono. Si falta la hora, la pregunta. Se quita con «ya no me marques» o en Tareas, y «mejor márcame a las 11» la cambia. Si el personaje promete una hora («te marco a las 9»), la cumple, salvo que se apague «Que me llamen por iniciativa propia». Suena una vez; si el teléfono estuvo apagado más de 20 minutos, no marca a deshoras y deja un aviso en el chat. Usa el permiso de alarmas exactas de Android.
- **Abreviaturas.** «q», «vdd» o «tmb» se escriben así, pero se dicen completas.

Medido en una máquina de prueba de 4 núcleos con 16 GB, sin tarjeta gráfica, no en el servidor real:

| | |
|---|---|
| Memoria con el modelo grande y la voz a la vez | 11.6 GB y 0.6 GB; ninguno se quedó sin espacio |
| Desde el texto de lo que dijiste hasta tener el primer audio, modelo grande | antes 12.5 a 14 s; ahora 3.5 a 4.5 s, y 7.5 s en la primera respuesta |
| Lo mismo, modelo chico | 2 a 4 s |
| Interrumpir una frase larga y tener la siguiente | 1.1 s |
| Hacer la voz de una frase, con el modelo escribiendo | 0.8 a 3.1 s, para 1 a 2.7 s de audio |
| Contestar otra cosa después de colgar a media respuesta | igual de rápido que siempre |

Esos tiempos son de pocas repeticiones y no cuentan la red móvil ni lo que tarda el reconocimiento de voz del teléfono en notar que terminaste. Con el modelo grande puede haber pausas entre frases, porque escribe más lento de lo que se oye. En modo íntimo la llamada tarda más, porque ahí se conservan los apuntes.

## Qué cambió

**Android.** Se agregó un aviso dentro de la app, un canal de notificaciones, aceptación y rechazo con identificador de un solo uso, saludo, reproducción de PCM, control de volumen, pausa e interrupción. Las peticiones directas se reconocen en el teléfono. Las promesas inmediatas de llamar en una respuesta también pueden activar el aviso. Se mantienen los permisos y controles de seguridad. Las llamadas funcionan por turnos de escucha y respuesta.

**Memoria.** Cada chat individual conserva por separado hasta 300 intervenciones de llamada en el teléfono. Para continuar el tema se ordenan junto con hasta 100 mensajes recientes y se envían los recuerdos del personaje. El diálogo hablado no aparece en las burbujas, búsquedas ni notificaciones del chat. La petición escrita «márcame» sí se conserva. En Voz puedes borrar la memoria de llamadas por personaje. Se corrigió una carrera entre la escritura en segundo plano y el guardado inmediato al salir.

**Notas espontáneas.** Se aprovechan las respuestas del personaje y las iniciativas ya programadas por FAME. La selección usa frases narrativas, el contexto y una regla de frecuencia que evita notas repetidas muy seguidas. No se convierten conversaciones grupales ni crisis detectadas en notas. Las notas son mensajes del chat con texto consultable. Las llamadas tienen su propia memoria.

**Servidor.** Se agregó `/v1/decir` con el cifrado y el control de teléfono existentes. Cada frase de `/v1/charla` lleva la emoción disponible. El motor puede preparar la siguiente frase mientras suena la primera. Pocket TTS corre en un proceso aislado, sin puerto nuevo. El servidor solicita prioridad frente a la red de personajes y puede cancelar la generación de texto al desconectar. Se mantuvieron el identificador de la app, la configuración de firma y las reglas de edad, consentimiento, crisis y pausa.

**Voz.** La base sigue siendo `apps/voz/lia/voz.npz`, sin cambios. Su SHA-256 es `98a442d2baf4907eb8668da3f14e9e935517ddce2381831b183b6a99af7a06a1`. Las dos opciones son interpretaciones de la misma voz sintética con licencia. La primera es natural y la segunda más animada. No hay dos clones individuales en el paquete. El ZIP de entrada no contenía MP3 de referencia. Se conservaron los efectos originales de la interfaz en OGG.

**Sonido.** Ecualización suave, margen de pico, reducción de silencios prolongados y un fondo sintético opcional de calle o movimiento según el texto. El ambiente no procede del micrófono. El reconocedor de Android puede enviar audio a su proveedor, como indica el aviso de la app. FAME guarda texto de contexto en el dispositivo y no guarda las grabaciones del micrófono.

## Pruebas realizadas

- Las pruebas de conversación, privacidad y red de personajes de Node pasaron. Se verificaron emoción por mensaje, continuidad del tema, rechazo de otro teléfono, límites de texto y recepción de audio cifrado de ambos perfiles.
- Pasaron 228 pruebas de Python en `tests/unit`. Se repitieron en un directorio temporal con el espacio libre que exige la herramienta de importación.
- Se verificaron los siete archivos públicos de Pocket TTS por tamaño y SHA-256. Se sintetizaron frases reales en español en CPU. En seis mediciones, las tomas duraron entre 1,44 y 3 segundos y tardaron entre 1,73 y 5,40 segundos en generarse. Las seis tuvieron señal y margen de pico. Estas cifras no incluyen el modelo de conversación ni la red móvil.
- Se comprobó el intercambio cifrado desde el cliente Kotlin hasta el servidor Node con texto simulado y síntesis real. Llegaron dos frases en orden y con su emoción. Se validaron también el manifiesto XML, el archivo de Compose y la sintaxis del script de arranque.
- Se compilaron las fuentes Kotlin de Android con el compilador 2.2.21 y los complementos de Compose y serialización, usando identificadores temporales para los recursos y BuildConfig. JUnit informó 45 casos sin fallos. Cinco requerían servicios externos y se omitieron. En una prueba adicional con el cliente Kotlin, servidor de conversación simulado y reproductor de respaldo simulado, se verificaron el aviso interno de otro personaje, el saludo, el cambio de volumen y la separación de la memoria al volver a abrir los datos.

## Qué falta por probar

- Generar, firmar e instalar el APK con la firma habitual sobre una instalación existente. Verificar las pantallas, permisos, notificaciones con pantalla bloqueada, sonido del teléfono, reconocimiento, interrupción, Bluetooth y reanudación en un Android real.
- Construir y ejecutar las imágenes de Docker en ARM, medir la RAM y la latencia junto con el modelo real, probar las descargas desde el servidor de destino y ejecutar la prueba completa de API con ese modelo. No se usó la cuenta de producción.
- Evaluar a oído la naturalidad y las emociones en el teléfono. La muestra externa se generó con el motor local y se unió para comparar ambos registros. No es una grabación de una llamada en la app. Puede haber pausas o pronunciaciones imperfectas.

Los modelos grandes, las llaves, el APK y el MP3 de comparación no forman parte del ZIP. Las fuentes y huellas de los pesos de voz están en [modelos.json](apps/voz/lia/modelos.json).
