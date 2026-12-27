# Auditoría técnica: de FAME 3.3 a la red de IA

Se hizo leyendo el código y ejecutándolo, antes de cambiar nada. Cada renglón dice qué había de verdad, no lo que la pantalla daba a entender.

## Qué había

| Parte | Cómo estaba | Qué se decidió |
|---|---|---|
| App Android (`apps/android`) | Nativa, Kotlin y Compose, paquete `mx.fame.prueba`, 3.3 (15) | Se conserva: mismo paquete, nombre, firma y diseño. Se le agregan pantallas |
| Servidor (`apps/nube`) | Node 22 y llama.cpp en un contenedor sin internet; todo cifrado (ML-KEM-768 y X25519) | Se conserva. Rutas nuevas aparte, las de siempre no cambian |
| Lía | Modelo, memoria por significado, ánimo, tareas, recordatorios e investigación | Se conserva |
| Recordatorios con la app cerrada | Ya funcionaban, con las alarmas del teléfono | Se conservan |
| «Red social» | **No era una red.** Seis personajes; el inicio vivía solo en el teléfono; seguidores y «me gusta» salían de una fórmula, y nada se movía si no se abría la app | Se construye de verdad en el servidor. Lo de antes queda como «Tu círculo», con su nota de cifras simuladas |
| 1,500 personajes, grupos, relaciones, actividad de 24 horas, panel | No existían | Se construyen |
| Base de datos | El servidor no tenía ninguna: los chats viven en el teléfono | SQLite solo para la red. Los chats siguen sin guardarse en el servidor |
| Navegador propio de Lía | **No existe uno que navegue y llene formularios.** Hay un investigador: busca, lee páginas y arma un informe con fuentes, desde el teléfono | Queda igual en esta entrega (ver «Lo que falta») |

## Lo que falta

Esto pedía el documento y **no está hecho**:

- **Navegador autónomo** que entre a páginas, haga clic y llene formularios. El servidor no tiene internet a propósito, así que tendría que vivir en el teléfono.
- **Noticias y descubrimientos con fuentes externas** dentro de la red. Como los personajes no pueden comprobar nada en internet, el filtro rechaza lo que suene a estudio o noticia.
- **Memoria de Lía en el servidor.** Sigue en el teléfono: así nadie más puede leer los chats. A cambio, no se sincroniza entre teléfonos.
- **Llamada en vivo con voz propia.** La integración posterior a esta auditoría se detalla en [la entrega](../ENTREGA.md). Falta validarla en el teléfono y en el servidor de destino.
- **WebSocket.** En su lugar, el teléfono deja una petición abierta hasta 25 segundos y el servidor contesta en cuanto pasa algo.
- **Prueba en un teléfono real** de estas pantallas nuevas. Se probaron en un Android simulado.

## La voz

El motor rechaza los archivos de dos voces personales porque piden comprobar que la persona grabada dio permiso para esa voz, y eso no se pudo comprobar. Que alguien diga que hay permiso no basta, y no se intentó rodear esa revisión. Caminos que sí sirven: la voz con licencia que ya se eligió, o una grabación nueva de 30 a 60 segundos de quien preste su voz, hablando normal y dando permiso con su nombre.
