# Revisión de seguridad

Revisión hecha por el propio equipo de desarrollo (Claude) sobre el código. No es una auditoría externa ni una prueba de intrusión.

## Controles y dónde se comprueban

| Riesgo | Control | Prueba |
|---|---|---|
| Acceso sin sesión | Token aleatorio, guardado solo como hash, con caducidad y revocación | recorrido de **todas** las rutas de OpenAPI: 401 sin token |
| Leer datos ajenos | Propiedad verificada en cada objeto; responde 404, no 403, para no revelar que existe | acceso cruzado entre dos usuarios |
| Suplantar identidad | Aserción HS256 del servicio de identidad: emisor, audiencia, vida ≤ 300 s | firma, audiencia y caducidad alteradas |
| Repetición (replay) | `jti` de un solo uso; `client_message_id` idempotente; ticket de WebSocket de un uso y 30 s | reenvío de aserción, mensaje y ticket |
| Subir de etapa o hacerse PRO desde el cliente | Esos campos no existen en la API; los esquemas rechazan claves desconocidas | intento de modificarlos |
| Romance con menores | Solo con `adult_verified` del servicio de identidad y opt-in; una señal de minoría de edad lo cierra | mensajes con señales y sin verificación |
| Inyección en el mensaje o en recuerdos | Texto neutralizado y tratado como datos; la salida se filtra por fugas; el modelo no tiene herramientas | intentos de extraer el prompt |
| Abuso | Límites por minuto (acceso, solicitudes, mensajes), tamaño de cuerpo, mensajes pendientes, conversaciones por usuario | contador y tamaños en pruebas; 429 real de acceso en Compose. Los topes de mensajes pendientes y de conversaciones no tienen prueba propia |
| Exponer el modelo | Red interna de Docker sin puertos; el cliente se niega a usar hosts públicos | host público rechazado |
| XSS en el Studio | Solo `textContent`, CSP `'self'` | HTML hostil en nombre y mensaje, en navegador real (`studio_controls.cjs`) |
| Dependencia emocional | Se rechazan respuestas que culpan, retienen o fingen ser humanas; ante la pregunta directa, reconoce ser IA | casos de validación |
| Crisis | Tarjeta fija con Línea de la Vida y 911, fuera del control del modelo; el cuidado dura los siguientes 8 mensajes o 6 horas; se rechazan respuestas que dan por hecho que la persona está bien | 37 frases de riesgo y 25 expresiones inocentes; ver `EVALUATION.md` |

El contenedor corre sin privilegios (uid 10001), con sistema de archivos de solo lectura y sin capacidades.

`pip-audit` sobre las dependencias de producción (23 de diciembre de 2026): ninguna vulnerabilidad conocida. Las imágenes de Docker no se analizaron.

## Riesgos que quedan

- **Los filtros de contenido son reglas en español.** Atrapan lo evidente, no toda paráfrasis. Antes de abrir al público hace falta un clasificador y revisión humana.
- **La detección de crisis también es por reglas.** Reconoce las 37 frases de prueba, pero habrá formas de decirlo que se le escapen, y entonces no aparece el teléfono. Un profesional de salud mental debería revisar la lista, el texto y las respuestas antes de abrir al público.
- **La verificación de edad no existe aquí.** El motor confía en lo que afirme el servicio de identidad de FAME.
- **Datos sin cifrar a nivel de campo.** Usa cifrado de disco y de copias. Quien administre la base puede leer conversaciones.
- **El servidor no termina TLS.** Hace falta un proxy delante (ver `DEPLOYMENT.md`).
- **`FAME_EXCHANGE_SECRET` es simétrico**: quien lo tenga puede crear identidades. Debe vivir solo en los dos servidores, nunca en la APK.
- **El límite de uso es por ventana fija**, así que admite una ráfaga breve entre dos ventanas.
- **Límites de acceso por IP:** detrás de un proxy hay que poner `FORWARDED_ALLOW_IPS` (ver `DEPLOYMENT.md`); de lo contrario todas las personas comparten el mismo límite.
- **El modo íntimo de la app** (`apps/nube`) depende de una clave cuya huella es pública. Resiste curiosos, no a quien se ponga a adivinar una clave corta en su computadora.
- En el motor de Python, el modo de intimidad adulta está apagado y, aun activado, no permite contenido sexual explícito. Activarlo es una decisión legal del operador.

## Antes de producción

`FAME_ENV=production` desactiva `/docs`, Studio, reloj de pruebas, diagnóstico y acceso de desarrollo, y no arranca con secretos ausentes o de ejemplo.
