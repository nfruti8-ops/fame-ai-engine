#!/usr/bin/env bash
# Enciende el servidor aislado para el celular. En GitHub Codespaces se ejecuta solo; también sirve en cualquier Linux o Mac con Docker.
# Se puede repetir: no borra nada. Para cambiar la clave: apps/nube/movil.sh clave-nueva
set -euo pipefail
cd "$(dirname "$0")"
docker info >/dev/null 2>&1 || { echo "Docker no está encendido. Espera un momento y ejecuta:  bash apps/nube/movil.sh"; exit 1; }
export CLAVE="$PWD/.clave" MODELOS HILOS UID_ GID_
MODELOS=$(realpath -m "${MODELS_DIR:-../../models}"); HILOS=${HILOS:-$(getconf _NPROCESSORS_ONLN)}
[ "${1:-}" = clave-nueva ] && rm -f "$CLAVE"
[ -s "$CLAVE" ] || (umask 077; head -c 32 /dev/urandom | base64 | tr '+/' '-_' | tr -d '=\n' > "$CLAVE")
UID_=$(id -u) GID_=$(id -g)
echo "1/3  Modelo (5.2 GB la primera vez)"; ../../scripts/download_model.sh "$MODELOS"
echo "2/3  Servidor aislado"; mkdir -p www; cp ../android-prueba/www/* www/
docker compose up -d --build --quiet-pull --force-recreate 2>&1 | tail -3
echo "3/3  Encendiendo el modelo…"
local=http://127.0.0.1:8085
for i in $(seq 90); do docker compose logs motor 2>/dev/null | grep -q "modelo listo" && break; [ "$i" = 90 ] && { docker compose logs --tail 20; exit 1; }; sleep 2; done
url=$local
if [ -n "${CODESPACE_NAME:-}" ]; then
  url="https://$CODESPACE_NAME-8085.${GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN:-app.github.dev}"
  # GitHub deja el puerto en privado cada vez que enciende. Se abre y se comprueba desde fuera: sin la clave debe contestar «codigo».
  open=no
  for _ in 1 2 3 4 5 6; do
    gh codespace ports visibility 8085:public -c "$CODESPACE_NAME" >/dev/null 2>&1 || true
    sleep 3; curl -s -m 10 -X POST -H 'Content-Type: text/plain' -d x "$url/v1/estado" | grep -q '"codigo"' && { open=si; break; }
  done
fi
echo; echo "LISTO. Copia esta línea completa y pégala en la app. No la publiques: lleva la clave."; echo; echo "$url/#$(cat "$CLAVE")"; echo
if [ "${open:-si}" = no ]; then
  echo "FALTA UN PASO: el puerto sigue privado y la app no podrá entrar. Abre la pestaña PORTS (Puertos), mantén presionado 8085 y elige"
  echo "Port Visibility → Public. Mientras tanto, esa línea sí funciona en el navegador donde tengas abierta tu cuenta de GitHub."; echo
fi
[ -n "${CODESPACE_NAME:-}" ] || exit 0
# GitHub apaga el equipo si la terminal no muestra actividad: aquí sale una línea por mensaje, sin su contenido.
echo "Actividad (deja esta ventana abierta mientras chateas):"; exec docker compose logs -f --since 1s --no-log-prefix motor
