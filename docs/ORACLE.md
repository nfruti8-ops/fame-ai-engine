# Tu servidor siempre encendido en Oracle Cloud

La parte gratuita de Oracle Cloud incluye una máquina Ampere A1 de [2 núcleos y 12 GB](https://docs.oracle.com/iaas/Content/FreeTier/resourceref.htm). **Sin probar todavía en una cuenta real.**

1. Crea la cuenta en <https://www.oracle.com/cloud/free/>. No pases a **Pay As You Go**: eso activa los cobros.
2. **Con botones, lo recomendado en un celular:** [crear el servidor](https://cloud.oracle.com/resourcemanager/stacks/create?zipUrl=https://github.com/nfruti8-ops/fame-ai-engine/archive/refs/heads/oracle.zip). Acepta las condiciones, **Next**, **Next**, deja marcado **Run apply** y **Create**. La dirección sale en **Outputs**; sigue en el paso 5. El paquete está en `apps/nube/oracle` y se publica en la rama `oracle`. Validado con el proveedor oficial 10.1.0 y un Oracle simulado, no en una cuenta real.

   **Si falla con «Out of host capacity»**, no hay máquinas gratuitas libres. Se puede repetir después (**Stack → Apply**) y, mientras, usar los créditos de prueba con [este otro paquete](https://cloud.oracle.com/resourcemanager/stacks/create?zipUrl=https://github.com/nfruti8-ops/fame-ai-engine/archive/refs/heads/oracle-prueba.zip) (`apps/nube/oracle-prueba`, rama `oracle-prueba`). Dura lo que la prueba, 30 días: después [Oracle retira lo que no es gratuito](https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier.htm).

   **Con un renglón:** abre [Cloud Shell](https://cloud.oracle.com/?cloudshell=true), que ya trae tu sesión, y pega un renglón. Crea la red, abre solo el puerto 8085 y crea la máquina, sin pasarse de lo gratuito. Al final da la dirección; sigue en el paso 5.

   ```bash
   bash <(curl -fsSL https://raw.githubusercontent.com/nfruti8-ops/fame-ai-engine/claude/app-sin-configurar/apps/nube/oracle_crear.sh)
   ```

   Probado con un Oracle simulado que revisa cada orden contra el CLI oficial 3.99.1, no en una cuenta real.

   **A mano: Compute → Instances → Create instance.** Imagen **Canonical Ubuntu 24.04**; forma **VM.Standard.A1.Flex** con **2 OCPU y 12 GB**; IP pública activada; disco de arranque de 50 GB.
3. En **Advanced options → Management → Cloud-init script**, pega:

   ```bash
   #!/bin/bash
   curl -fsSL https://raw.githubusercontent.com/nfruti8-ops/fame-ai-engine/claude/app-sin-configurar/apps/nube/oracle.sh | bash
   ```
4. En la red de la máquina (**Subnet → Security List → Add Ingress Rules**): origen `0.0.0.0/0`, protocolo TCP, puerto de destino `8085`.
5. A los 15 o 20 minutos, `http://LA-IP:8085/conexion.json` muestra las llaves públicas.
6. Quien administra el repositorio publica esa dirección en la rama `conexion`: `{"v":2,"url":"http://LA-IP:8085","kem":"…","x":"…"}`. Desde ahí la app (3.1 o posterior) la usa sola, y el Codespace deja de publicar la suya.

La conexión va por http, pero todo lo que se platica viaja cifrado de la app al servidor. Quien vigile la red ve la dirección y el tamaño de los mensajes, no su contenido.

La máquina gratuita de 12 GB usa el modelo chico; una de 16 GB usa el grande si manda el primer mensaje de prueba en menos de 20 segundos ([detalle](../apps/nube/README.md)).

Se enciende solo si la máquina se reinicia y busca versiones nuevas una vez al día. Límites: a veces no hay máquinas gratuitas disponibles, Oracle puede retirar las que casi no se usan y puede cambiar lo que regala.
