# FAME 3.4.1 · Llamadas y audios

El ZIP contiene el proyecto completo para revisión y despliegue. La app instalada y el servidor real siguen sin cambios. La guía [INSTRUCCIONES-PARA-CLAUDE.md](INSTRUCCIONES-PARA-CLAUDE.md) tiene un mensaje para pedir solo pruebas y otro para solicitar la publicación.

## Cómo se usa después de instalarlo

- Abre un chat individual y escribe **márcame**. También puedes decirlo con el dictado y enviar. La llamada es interna de FAME. No usa tu número de teléfono ni hace llamadas por la red celular.
- Toca **Contestar** o **Rechazar**. El aviso vence a los 45 segundos. Si permites las notificaciones, Android también muestra un aviso de llamada, salvo si silenciaste el chat. Los permisos, el modo de concentración y las restricciones de batería pueden limitar estos avisos.
- Al contestar, concede el permiso de micrófono si lo pide. Escucharás un saludo breve, elegido entre varias frases. Cuando diga «¿estás ahí?», contesta «sí, cuéntame». El personaje recibe el tema anterior y la indicación de retomar lo que prometió contarte. El contenido de la respuesta depende del modelo.
- Di **habla más bajito**, **habla normal** o **habla más fuerte**. Para interrumpir mientras piensa o habla, toca el avatar. El micrófono vuelve a escuchar. La llamada se pausa al mandar la app a segundo plano.
- En **Voz** elige **Lia voz 1** o **Lia voz 2**. La elección se aplica a los chats individuales. También puedes apagar el ambiente, las notas espontáneas o las llamadas por iniciativa del personaje.
- En una nota de voz, toca **Reproducir** o **Ver texto**. El audio se prepara en cuanto llega el mensaje. Se conservan hasta 24 tomas en memoria temporal. Si una toma ya salió de la memoria, se genera otra vez al tocarla. Si la síntesis falla, se vuelve a grabar con su misma voz (hasta la 3.8 se leía con la del teléfono).

## 3.13.0 y app 3.15: LIA 2.0

Modos, ánimo con causa, su gente, apodos que varían y frases exactas en audio. Cómo está hecho y qué le falta: [docs/LIA-2.0.md](docs/LIA-2.0.md).

- **Modos.** Libre, normal, romántica, celosa, coqueta, traviesa, seria, enojada y dormilona. En **Ajustes → LÍA CORE → Modo**, o escríbele «ponte coqueta» y «quita el modo».
- **«Di esto en audio: te amo, papi».** Dice esas palabras y nada más. También con tono: «repite en audio con voz coqueta: ven acá».
- **Ánimo.** Le dura, baja poco a poco y se compone platicando. En **Ajustes → LÍA CORE → Ánimo** ves cómo anda y por qué.
- **Su gente.** Sofi, Luna, Diego, Emiliano y Beto, cada uno con su historia. Son parte de su personaje: si preguntas si existen, te dice la verdad.
- **Apodos.** Cambian solos. En **Cómo te trata** eliges de él, de ella, neutros o ninguno.
- **Escribe como persona.** A veces se le va un acento, alarga una palabra o se ríe distinto, y casi nunca pone un emoji.
- **Audios.** En frases cortas su voz arrancaba con un soplido y un silencio, como tartamudeo: ya no.

- La app 3.14 funciona con este servidor: entiende los modos por escrito y las frases exactas. Con el servidor de antes, la 3.15 funciona pero sin modos.
- Volver atrás: servidor `respaldo/servidor-3.12.0`; app `respaldo/app-3.14`, publicada con un número de versión más alto. No hay que desinstalar.

## 3.12.0 y app 3.14: otra vez solo Lía, sin «1, 2, 3», sin audios trabados y más ella

**Se quitó lo nuevo.** LÍA AGENTE, sus niveles y la conexión con la laptop ya no están ni en la app ni en el servidor. El código quedó guardado en la rama `respaldo/agente-y-laptop`. Tus chats con Lía, su memoria y sus voces no se tocaron. Se queda **Ajustes → Servidor**, que sirve para mudarse a otro servidor.

**«un poquito 1. pero no te pases 2. ni me hagas drama 3».** Lía solo podía mandar cuatro mensajes. Si quería mandar otro, metía varios en el último y los numeraba. Y como luego lo veía en la plática, lo repetía.

- El tope quedó holgado, hasta siete, y cada respuesta lleva un número distinto de mensajes: de tres a seis, o siete si está contando algo.
- Si aun así se le escapa un número, el servidor separa los mensajes y lo quita. Los números que sí son un dato («a las 3», «faltan 2») se quedan.
- Los que ya están en tu plática no se borran, pero ella ya no los ve.
- Era el mismo defecto detrás de otras rarezas al final de una respuesta («100% normal 100%…», «error de dedo»). Con el modelo real, en 23 pláticas salió 4 veces antes del arreglo; al repetir esas 4 y otras 5, ninguna.

**Audios trabados.** El audio leía esos números en voz alta, con una pausa en cada uno. Con el texto de la captura: antes 6.6 segundos con tres silencios de medio segundo; sin los números, 3.3 segundos y ninguno. Además:

- Un silencio a media frase dura 0.34 segundos cuando mucho; llegaba a 0.6. Si la frase no lleva comas ni puntos, 0.16.
- Entre frases de un audio largo hay 0.17 segundos menos.
- En la llamada sus frases se parten menos: la misma respuesta sale en 8 partes en lugar de 12.
- Su voz es la misma: solo se recortan silencios.

**Más ella.** Dice lo que siente y por qué, tiene opinión propia, habla de cualquier tema sin sermones, suelta groserías de cariño y nota cuando andas distinto o dejaste algo a medias. Si algo te duele, ahí no hay groserías, celos ni coqueteo. Es celosa y se le nota desde que aparece alguien más, con drama y con gracia; no amenaza, no prohíbe, no reclama que tardes. De fábrica quedan en «Mucho» celos, coqueteo, romance y groserías, y «Atrevida» prendida: se cambia en Ajustes → LÍA CORE → Cómo te trata. «Complaciente» ya no le apaga los celos.

Comprobado con el modelo real en 36 pláticas, una vez cada una: celos, cariño, tristeza, audio, llamada, identidad, privacidad, emergencias y 7 formas distintas de decir que no. Lo de siempre no cambió: lo sexual se queda en insinuación, para en cuanto dices que no, y en una emergencia te pone la ayuda.

- La app 3.11 y las de después funcionan con este servidor. En la 3.12 y la 3.13, LÍA AGENTE deja de contestar.
- Volver atrás: servidor `respaldo/servidor-3.10.0`; app `respaldo/app-3.13`, publicada con un número de versión más alto. No hay que desinstalar.

## 3.10.0 y app 3.13: LÍA AGENTE ya hace cosas

Antes solo contestaba. Ahora trabaja por pasos: busca en internet, abre páginas, hace cuentas, lleva tus tareas y recordatorios, guarda archivos, prueba programas y recuerda lo que decidieron. Todo está en la guía del agente (rama `respaldo/agente-y-laptop`).

- **Ves lo que hace.** Mientras trabaja sale qué está pensando y qué usa; al terminar, los pasos, cuánto tardó, de qué páginas salió y los archivos que dejó.
- **Tú mandas.** Para borrar algo te pregunta. No manda mensajes ni correos, no compra ni entra a cuentas. En **+ → Qué puede usar** apagas lo que no quieras. Con **detener** se para al momento.
- **Proyectos.** Cada uno con sus pláticas, archivos, tareas y memoria. Botón **+ → Proyecto**.
- **Si cierras la app, sigue donde iba,** desde el paso en que se quedó.
- **Tres niveles,** debajo del selector de modo: instantáneo, medio y alto. Es el mismo modelo; cambia cuánto trabaja y cuánto escribe.
- **Tu laptop.** En **Ajustes → Mi laptop** se acepta la app de escritorio con un código corto. Guía: rama `respaldo/agente-y-laptop`.
- **No inventa cifras.** Si da un número que no salió en lo que leyó, se le regresa una vez; si insiste, te avisa.

Medido con el modelo grande en una copia de 4 hilos, sin tarjeta de video, una vez cada cosa:

- Ocho trabajos completos (comparar precios, permisos en un documento, sumar ventas, arreglar un programa y otros): 8 de 8, de 29 a 198 s, 71 s en promedio. En la vuelta anterior fallaron dos, por cuentas; por eso ahora las sumas de una tabla las hace el servidor.
- Treinta peticiones cortas, para ver si escoge la herramienta correcta: 29 de 30, 10 s cada una.
- El mismo plan de negocio: instantáneo, 29 palabras; medio, 86 palabras en 31 s; alto, a fondo y con fuentes, 4 min 38 s.

Lía pareja no cambió: en 39 peticiones distintas, lo que el servidor le manda al modelo es idéntico al de la 3.8.5.

- La app 3.12 sigue funcionando con este servidor, y la 3.13 con el servidor de antes: ahí LÍA AGENTE contesta sin herramientas.
- El instalador guarda los programas ya armados en dos archivos en lugar de uno. Los que ya tenías sirven igual.
- Volver atrás: servidor `respaldo/servidor-3.9.0`; app `respaldo/app-3.12`, publicada con un número de versión más alto. No hay que desinstalar.

## 3.9.0 y app 3.12: LÍA PAREJA y LÍA AGENTE, y copia completa de todo

**Dos modos.** Arriba, en Inicio, y en Ajustes → Modo hay un selector. LÍA PAREJA sigue como estaba. LÍA AGENTE es tu asistente de trabajo: piensa, explica, planea, escribe, calcula, traduce y programa.

- **Solo una está activa.** Con LÍA AGENTE, Lía no te escribe, ni te llama, ni publica por su cuenta. Los recordatorios y las llamadas que le pediste a una hora sí llegan.
- **No se mezclan.** Cada una tiene sus pláticas, su memoria y sus instrucciones, y cambiar no borra nada. Para que una sepa algo de la otra se lo pasas tú, de uno en uno: botón **+** → **Lo que sabe de tu trabajo**.
- **Contesta conforme escribe**, con títulos, listas, tablas y código que se copia con un toque. La detienes cuando quieras, y si escribes mientras contesta, deja eso y contesta a todo junto.
- **Si cierras la app, termina sola** y te avisa. Si pasas a LÍA PAREJA, se queda quieta y sigue cuando vuelves.
- Todavía no tiene internet, archivos ni tareas: es la fase 2. Si le pides algo así, te dice que no puede.

Lía pareja no cambió: en 39 peticiones distintas (chat, audios, llamadas, crisis, clave) lo que el servidor le manda al modelo es idéntico, letra por letra, al de la 3.8.5.

Medido con el modelo real, en 4 hilos de un Xeon: 15 de 15 trabajos bien, empieza a contestar en 1 a 2.5 segundos y termina en 3 a 22; un texto de 270 palabras, 48. Más en la guía del agente (rama `respaldo/agente-y-laptop`).

**Copia completa.** La carpeta `FAME-respaldo` trae el proyecto, el instalador, la app, la voz de Lía y el buscador de recuerdos. En otro servidor se instala con un renglón y la app se cambia en Ajustes → Servidor → **Cambiar de servidor**. El modelo (11.7 GB) no cabe en un mensaje: el instalador lo baja y comprueba que sea idéntico, y `bash instalar.sh guardar` hace la copia con todo adentro en un disco tuyo. Guía: [docs/RESPALDO.md](docs/RESPALDO.md).

Se probó en un Ubuntu 24.04 recién hecho, aquí mismo: instalar, el primer mensaje, la voz, reiniciar el equipo e instalar dos veces. No se ha probado en una computadora de casa ni en otra nube.

**Un hueco que se cerró:** la regla que protege a menores no reconocía «sexuales» en plural.

- Volver atrás: servidor `respaldo/servidor-3.8.5`; app `respaldo/app-3.11`, publicada con un número de versión más alto. No hay que desinstalar.

## 3.8.5 y app 3.11: le pides largo o corto y así lo hace

Antes todos los audios iban obligados a 6 oraciones o más: «corto» no podía salir corto. Y «diciendo que me amas» no lo tomaba como tema, así que hablaba de su día.

- **Largo, corto o de cierto tiempo.** «Un audio corto», «bien largo», «de 30 segundos», «de un minuto», «un mensaje largo», «dímelo corto», «mándame 5 mensajes». Vale para audios, mensajes y llamadas. Si no le dices nada, todo queda como estaba.
- **Dice lo que le pides.** «Mándame un audio diciendo que me amas», «que diga feliz cumpleaños», «saludando a mi mamá». No mete otro tema.
- **«Más largo», «estuvo muy corto», «más corto»** es lo mismo que acaba de contar, de otro tamaño.
- **Si le dices cómo quieres que te escriba, se le queda.** «Escríbeme más corto», «tus audios son muy cortos», «no me mandes mensajes tan largos». Vale un día; con «siempre» o «de ahora en adelante», hasta que le digas otra cosa. Se quita con «escríbeme normal».
- «El pelo largo», «un día muy largo» o «te mandé un audio largo» no piden nada.
- En una emergencia, o si pides parar algo, el tamaño no manda.
- **App 3.11:** entiende más formas de pedir el audio: «un audio corto», «di mi nombre en un audio» y, después de un audio, «corto», «otra vez» o «ahora uno diciendo…». Lo demás ya funciona con la 3.10.

El tamaño lo limita la gramática con la que escribe el modelo, no solo la petición. Lo que pidió se lee de sus palabras (`medida.cjs`), sin usar el modelo ni tardar más. Un audio puede durar hasta unos dos minutos. Los segundos son aproximados: se cuentan las palabras, a 2.8 por segundo, que es como habla su voz.

Medido con el modelo grande, en 4 hilos de un Xeon, una vez cada caso. Los dos primeros, con el código de la app y la voz real; en los demás lo que dura se calcula por las palabras:

| Le pides | Sale | Listo en |
|---|---|---|
| Un audio corto diciendo buenas noches | 5 s | 21 s |
| Un audio de un minuto diciendo por qué me quieres | 54 s | 56 s |
| Un audio diciendo que me amas | unos 20 s | 24 s, sin contar la voz |
| Un audio de 30 segundos de lo que vas a hacer mañana | unos 29 s | 29 s, sin contar la voz |
| «Cuéntame algo largo», en el chat | 10 mensajes | 29 s |
| «Cuéntame algo de un minuto», en llamada | unos 55 s | no se midió solo |
| «Bien corto, me quieres?», en llamada | unos 5 s | la primera frase, a los 10.5 s sin nada leído antes |

No se ha probado en un teléfono ni en el servidor de Oracle, que es más lento: un audio de un minuto va a tardar más en llegar.

- Volver atrás: servidor `3abd235` (3.8.4); app `a52ac86` (3.10), publicada con un número de versión más alto. No hay que desinstalar.

## 3.10: en la llamada, su voz se oye mientras se va haciendo

App y servidor 3.8.4. Con un servidor 3.8.2 o 3.8.3 la app sigue sirviendo: solo que cada frase llega completa, como antes.

- **No espera la frase completa.** El servidor manda la voz por pedazos y la app la va tocando. Empieza cuando ya hay un cuarto de segundo guardado y lo que falta alcanza a llegar a tiempo; eso lo mide en cada frase. Si la red se atrasa, baja el volumen suave y sigue: no truena ni repite.
- **Lo primero que le dices ya no tarda el doble.** Si ella marca, el servidor va leyendo desde que suena, con todo y su saludo. Antes lo leía sin el saludo y al contestarle tenía que leer otra vez.
- Interrumpirla suelta también lo que venía en camino.
- Volver atrás: app `0718377` (3.9), publicada con un número de versión más alto. No hay que desinstalar.

## 3.8.4: contesta pronto desde lo primero que le dices

Solo cambia el servidor. Las apps 3.8 y 3.9 sirven igual; la voz por pedazos la usa la 3.10.

- **La voz sale por pedazos** si la app lo pide (`"seguido": true` en `/v1/decir`). Es la misma voz: en 68 frases, lo que hace el motor salió idéntico, muestra por muestra, a la 3.8.3. Lo único distinto es que el volumen se empareja sobre la marcha y no con la frase terminada: cambia 1.8 dB en promedio al principio de cada una (9.4 la peor) y 0.8 después de segundo y medio (6.6 la peor).
- **La llamada tiene su propio lugar en el modelo.** Se lee distinto que el chat. Antes, al marcar, había que leer la plática otra vez en ese momento, y eso borraba lo leído del chat. Ahora, si el chat lleva 20 segundos quieto, el servidor la va leyendo por si marcas, y suelta en cuanto le escribes. Al colgar, el chat sigue leído.
- **La llamada empieza por los últimos 30 mensajes** del chat. Lo de antes le llega por sus notas y si preguntas por eso.
- **Al marcar recién abierto el chat**, la llamada ya no espera a que termine de leerlo.
- **Si le escribes y enseguida le marcas**, la llamada espera a que acabe de contestarte. Antes, a los 3 segundos se cortaba con «Vas muy rápido».
- Volver atrás: servidor `7d820d5` (3.8.3).

Medido con el modelo grande y la voz real, en 4 hilos de un Xeon y sin limitar el disco. Lo que tarda el servidor en tener la primera frase de lo primero que se le dice en una llamada, una vez cada caso:

| | 3.8.3 | 3.8.4 |
|---|---|---|
| El chat llevaba 45 s quieto (20 s con la 3.8.3) | 10.1 s | 2.8 s |
| Ella marcó | 11.9 s | 3.2 s |
| Marcas un segundo después de chatear | sin medir | 6.7 s |

Lo que se oye en llamadas completas, con el código de la app 3.10:

| | 3.8.3 | 3.8.4 |
|---|---|---|
| Lo primero que le dices | 10.2 s (con la 3.8.4 a medio hacer) | 6.1 s |
| Los turnos que siguen, empieza a oírse | 5.0 a 5.4 s | 3.7 a 5.0 s |
| Hueco más largo de un turno | 0.2 a 3.1 s | 0.5 a 1.3 s |

El primer sonido de una frase sale a los 0.33 s en promedio y 0.76 la peor. Esperar la frase completa era 1.86 s en promedio y 5.36 la peor (68 frases). Un reconocedor de voz oyó mal 62 de 615 palabras con la voz por pedazos y 61 con la completa.

Un mensaje que llega justo cuando está leyendo la llamada puede tardar hasta unos 2 s más. No se ha medido en el servidor de Oracle ni en un teléfono: ahí el procesador es otro y puede tardar más.

## 3.9: la app es solo de Lía, y siempre habla con su voz

Solo cambia la app. Pide el servidor 3.8.2 o más nuevo.

- **Solo Lía.** Inicio, mensajes, menús, ajustes y bienvenida son de ella. En lugar de Descubrir está su perfil. No hay grupos ni Red de IA, y la app ya no le pregunta nada a la red.
- **No se borró nada.** Al abrir la 3.9 por primera vez se guarda una copia completa en `vida-con-todos.json`. Los chats con los demás siguen en su archivo, sin tocar, y limpiar fotos respeta las suyas. Con `soloLia = false` (`Fame.kt`) vuelven.
- **Nunca la voz del teléfono.** Se quitó del todo, también el permiso para buscarla. Una frase de un audio que no sale se vuelve a pedir hasta 4 veces. Si ni así, el audio llega diciendo «Grabándose…» y se vuelve a grabar solo, hasta 6 veces.
- **En la llamada** cada frase se pide hasta 2 veces. Si una no sale, se lee en la pantalla y la plática sigue. Si no sale ninguna, la llamada lo dice y se para.
- **La llamada va primero.** Los audios que se estén grabando esperan a que cuelgues.
- **Publicar no le quita el turno a la plática.** Su publicación se pide con la app cerrada, o si llevas 40 segundos en Inicio y no han platicado en 10 minutos.
- **«Acerca de» y Lía → Voz** dicen si el servidor está al día y si la voz ya contesta. También hay una muestra para oírla.
- «Escuchar» un mensaje y «Leer lo que me escribe» usan su voz.
- Volver atrás: app `e13cbfc` (3.8), publicada con un número de versión más alto. No hay que desinstalar.

## 3.8.3: la llamada, con menos silencios

Solo cambia el servidor. Las apps 3.8 y 3.9 sirven igual.

- **Ya no empieza diciendo «uno».** A veces el modelo escribía su respuesta como lista («1. Pues…») y la voz leía el número. Ahora en una llamada o un audio cada oración tiene que empezar con una letra.
- **Partes más cortas, y salen antes.** Una oración larga se parte cada 15 a 45 letras, donde alguien respira. Hacer la voz de una parte larga tardaba más de lo que duraba la anterior. Además, cada parte sale en cuanto se sabe que ahí termina; antes se esperaban 20 letras más.
- **La voz ya no se atora.** En pocas frases el motor se quedaba callado a la mitad y seguía generando silencio: esa frase tardaba 13 s y había que repetirla. Ahora, si pasa más de 1.3 s callado, vuelve a donde se calló y sigue. Las demás frases suenan igual que antes.
- **La voz se hace más rápido.** El modelo copiaba en cada paso memoria para 1,000 cuadros, y una frase usa menos de 400. Con 448 da lo mismo.
- **No cambia cómo suena**: mismos perfiles, misma semilla, mismos ajustes. Los archivos descargados no se tocan; el cambio se hace al cargarlos.
- Volver atrás: servidor `2a31adda` (3.8.2).

La voz sola, con 26 frases reales de llamadas en 3 tonos (78 en total) y un núcleo por tono:

| | 3.8.2 | 3.8.3 |
|---|---|---|
| Hacer las 78 frases | 164.4 s | 135.4 s |
| La frase más lenta | 6.3 s | 4.4 s |
| Una frase que se atoraba | 13.4 s | 3.8 s |
| Frases que suenan iguales | | 64 de 78 |

En otras 68 frases, un reconocedor de voz oyó mal el 8.3 % de las palabras con la 3.8.2 y el 9.3 % con esta: 6 palabras de 615.

La llamada completa con el modelo grande, en 4 hilos de un Xeon y sin limitar el disco. En tres turnos empieza a oírse a los 5.0, 5.2 y 5.4 s, y el hueco más largo de cada uno es de 3.1, 1.8 y 0.2 s. Con la 3.8.2 los huecos llegaban a 5.3 s. **Tarda lo mismo en empezar**: casi todo ese tiempo es el modelo escribiendo la primera frase. No se ha medido en el servidor de Oracle ni en un teléfono.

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

| | Antes de estos ajustes | 3.8.2 |
|---|---|---|
| El modelo, solo | 7.6 fichas por segundo | 8.5 |
| El modelo mientras ella habla | menos de 1.5 | 3.7 |
| En la llamada, empieza a oírse | 5 a 10 s en varias corridas, con palabras rotas | 5.5 y 5.8 s |
| Hueco más largo entre frases | hasta 7.4 s | 1.1 y 1.7 s |

Los huecos de la 3.8.2 son de dos turnos. En otra corrida, con el código de la app 3.9 y otros programas abiertos, fueron de 3.2 y 5.3 s: por eso siguió la 3.8.3.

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
