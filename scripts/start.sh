#!/usr/bin/env bash
# Arranca todo y abre el Test Studio. Se puede ejecutar las veces que haga falta: no borra nada.
set -euo pipefail
cd "$(dirname "$0")/.."
command -v docker >/dev/null || { echo "Falta Docker: instala Docker Desktop y vuelve a ejecutar esto."; exit 1; }
docker info >/dev/null 2>&1 || { echo "Docker está instalado pero no está abierto. Ábrelo y repite."; exit 1; }
if [ ! -f .env ]; then
  pass=$(LC_ALL=C tr -dc 'a-zA-Z0-9' < /dev/urandom 2>/dev/null | head -c 32 || true)
  sed "s/^POSTGRES_PASSWORD=.*/POSTGRES_PASSWORD=$pass/" .env.example > .env
  chmod 600 .env
  echo "Creado .env con una contraseña al azar."
fi
dir=$(sed -n 's/^MODELS_DIR=\([^ #]*\).*/\1/p' .env); scripts/download_model.sh "${dir:-models}"
docker compose up -d --build
port=$(sed -n 's/^API_PORT=\([0-9]*\).*/\1/p' .env); url="http://localhost:${port:-8000}"
echo "Esperando a que el modelo esté listo (la primera vez puede tardar unos minutos)…"
for _ in $(seq 1 180); do
  if curl -fs --noproxy '*' "$url/health/ready" >/dev/null 2>&1; then
    if [ -n "${CODESPACE_NAME:-}" ]; then
      echo; echo "LISTO. Abre esta dirección (también en tu celular, con tu cuenta de GitHub):"
      echo "https://${CODESPACE_NAME}-${port:-8000}.${GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN:-app.github.dev}/studio/"
      # GitHub apaga el equipo tras 30 min sin actividad en la terminal: aquí se ve la de los chats. Las comprobaciones
      # internas se ocultan para que, si nadie lo usa, sí se apague y no gaste horas.
      echo; echo "Actividad de los chats (deja esta ventana abierta):"
      docker compose logs -f --since 1s --no-log-prefix api | grep --line-buffered -v "/health" || true
      exit 0
    fi
    echo "Listo: $url/studio/"
    (command -v open >/dev/null && open "$url/studio/") || (command -v xdg-open >/dev/null && xdg-open "$url/studio/" >/dev/null 2>&1) || true
    exit 0
  fi
  sleep 5
done
echo "No quedó listo en 15 minutos. Mira qué pasa con: docker compose logs --tail 50"; exit 1
