# Respaldo: instalar FAME en otro servidor

Todo FAME cabe en una carpeta, `FAME-respaldo`:

| Qué | Para qué |
|---|---|
| `instalar.sh` | Instala y enciende todo con un renglón |
| `proyecto.bundle` | El código completo, con todas sus versiones: app, servidor, voz y pruebas |
| `modelos/` | La voz de Lía y el buscador de recuerdos. El modelo grande (11.7 GB) y el chico (6.1 GB) también van aquí si se guarda la copia completa |
| `imagenes/` | Los programas ya armados para procesadores Intel o AMD, por si un día dejan de existir los sitios de donde se arman |
| `FAME-….apk` | La app |

Si un modelo no está en la carpeta, el instalador lo baja de Hugging Face o, si ahí ya no está, de ModelScope. Los dos tienen el mismo archivo y se comprueba su huella SHA-256: si no es idéntico, no se usa.

## Instalarlo

En un equipo con **Ubuntu Server 24.04** (también sirve Debian):

| | Modelo grande, el de hoy | Modelo chico |
|---|---|---|
| Memoria | 16 GB | 8 GB |
| Disco libre | 26 GB | 13 GB |
| Procesador | 4 núcleos o más, Intel, AMD o ARM | igual |

1. Copia la carpeta al equipo y entra en ella.
2. `sudo bash instalar.sh`
3. Al terminar da un código. En la app: **Ajustes → Servidor → Cambiar de servidor**, y pégalo. El primer teléfono que entra queda como dueño.

Se enciende solo si el equipo se reinicia y se actualiza desde GitHub de madrugada; sin GitHub sigue con la versión guardada. Para ver el código otra vez: `sudo bash instalar.sh codigo`.

**En una nube** (cualquiera): crea la máquina con Ubuntu 24.04 y abre el puerto TCP 8085 en su red. **En tu casa** funciona dentro de tu Wi-Fi; para usarlo fuera hay que abrir el puerto 8085 en el módem o poner un túnel.

## Guardar la copia completa

En una computadora con Linux o Mac y un disco con 21 GB libres, en exFAT o NTFS (FAT32 no acepta archivos tan grandes):

```bash
bash instalar.sh guardar /media/disco
```

Baja lo que falte, lo revisa y deja la carpeta lista para instalar sin depender de esos sitios. Si se corta, el mismo renglón sigue donde iba.

## Lo que no va en la carpeta

- **Tus chats, recuerdos y fotos.** Viven en tu teléfono.
- **La firma de la app.** Va en su propio archivo privado: sin ella no se puede actualizar la app sin desinstalarla.
- **La llave privada del servidor.** Cada servidor nuevo crea la suya; por eso hay que darle a la app el código nuevo.
