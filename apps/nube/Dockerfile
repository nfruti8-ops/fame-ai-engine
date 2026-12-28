# El modelo (5.2 GB) no va en la imagen: se monta desde fuera, solo para leer.
FROM node:22-bookworm-slim AS node
FROM ghcr.io/ggml-org/llama.cpp@sha256:f023d5250214d4f28efa3edba6d095d8fe60cd8717d18f195135bf51827c4170
COPY --from=node /usr/local/bin/node /usr/local/bin/node
COPY voz.cjs llaves.cjs enlaces.cjs comandos.cjs agente.cjs cerebro.cjs servidor.cjs platica.cjs medida.cjs red.cjs poblacion.cjs puerta.cjs datos.js acceso.json /fame/
COPY www /fame/www
USER 65534:65534
ENV NODE_ENV=production NODE_OPTIONS=--disable-warning=ExperimentalWarning
ENTRYPOINT ["node", "/fame/servidor.cjs"]
