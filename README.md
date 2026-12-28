# FAME AI ENGINE

Motor conversacional autohospedado para personajes virtuales de ficción. Usa inferencia real con un modelo abierto en tu propio servidor: no hay APIs comerciales ni respuestas predefinidas.

Incluye seis personajes adultos y originales (Lía, Valeria, Akira, Luna, Zoe y Emma), cada uno con su voz, su rutina, su memoria de ti y su relación contigo. La app y el servidor que se entregan están puestos solo para Lía; los demás están apagados, no borrados.

## Empezar

Necesitas Docker Desktop (o Docker Engine), 16 GB de RAM y unos 10 GB libres. Un solo comando crea la contraseña, descarga el modelo (6.2 GB, solo la primera vez), arranca todo y abre el Test Studio:

```bash
scripts/start.sh                                                    # Mac y Linux
powershell -ExecutionPolicy Bypass -File scripts\start.ps1          # Windows (escrito, sin probar en un Windows real)
```

¿Sin computadora potente, o quieres usarlo desde el celular? [Enciende tu servidor gratis en GitHub Codespaces](docs/CODESPACES.md).

¿Quieres usar la IA desde otra app tuya? [Crea una llave](docs/LLAVES.md).

La app está en [`apps/android`](apps/android/README.md) y habla con [un servidor aislado](apps/nube/README.md) que usa las mismas fichas y reglas. Antes hubo una [APK sencilla](apps/android-prueba/README.md).

O paso a paso:

```bash
cp .env.example .env            # cambia POSTGRES_PASSWORD
scripts/download_model.sh       # 6.2 GB, con verificación SHA-256
docker compose up -d --build
```

Abre <http://localhost:8000/studio/> para chatear e inspeccionar memoria, relación, vida, tiempos y ajustes. La API está en `/docs`.

```bash
docker compose down             # detener (conserva los datos)
scripts/test.sh                 # pruebas automáticas (ver docs/DEPLOYMENT.md)
```

## Documentación

| Documento | Contenido |
|---|---|
| [Arquitectura](docs/ARCHITECTURE.md) | Flujo de un turno, módulos y decisiones |
| [LÍA 3.0](docs/LIA-3.md) | Auditoría y plan por fases |
| [ORIGEN en la laptop](docs/LAPTOP.md) | La app de escritorio de LÍA AGENTE: cómo se conecta, qué puede hacer y cómo se hace el instalador |
| [LÍA AGENTE](docs/AGENTE.md) | El modo de trabajo: qué hace, qué comparte y cómo se prueba |
| [Respaldo](docs/RESPALDO.md) | Guardar todo e instalarlo en otro servidor |
| [Modelos](docs/MODELS.md) | Selección, comparación medida y hardware |
| [Evaluación](docs/EVALUATION.md) | Calidad conversacional con el modelo real |
| [Rendimiento](docs/PERFORMANCE.md) | Mediciones y límites |
| [Seguridad](docs/SECURITY.md) | Controles, pruebas y riesgos pendientes |
| [Despliegue](docs/DEPLOYMENT.md) | Instalar, operar, copiar, escalar |
| [OpenAPI](docs/openapi.json) | Contrato de la API |
| [Licencias](LICENSES.md) | Componentes de terceros |

## Crear o cambiar un personaje

Copia un archivo de `characters/`, edítalo y ejecuta `python scripts/seed.py`. El esquema se valida al cargar: una edad menor de 18 o un horario imposible se rechazan.

## Fuera de esta fase

Audio y llamadas (solo hay interfaces en `fame/voice_contracts`), feed, monetización y la app Android.
