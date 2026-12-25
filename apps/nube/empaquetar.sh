#!/usr/bin/env bash
# Junta el servidor en un solo archivo que se sube a Google Cloud Shell. Uso: empaquetar.sh fame-nube.sh
set -euo pipefail
cd "$(dirname "$0")"; out=$(realpath -m "${1:?falta la salida}")
(cd ../.. && PYTHONPATH=. .venv/bin/python apps/android-prueba/exportar.py >/dev/null)
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
cp servidor.cjs puerta.cjs datos.js Dockerfile publicar.sh "$T"; cp -r ../android-prueba/www "$T/www"
{ printf '%s\n' '#!/usr/bin/env bash' '# FAME prueba: publica tu servidor. En Google Cloud Shell: bash fame-nube.sh' 'set -euo pipefail' 'D="$HOME/fame-nube"; mkdir -p "$D"' \
  'sed "1,/^__DATOS__$/d" "$0" | base64 -d | tar -xz -C "$D"' 'exec bash "$D/publicar.sh"' '__DATOS__'; tar -cz -C "$T" . | base64; } > "$out"
ls -lh "$out"
