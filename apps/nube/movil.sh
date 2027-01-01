#!/usr/bin/env bash
# Enciende el servidor aislado y le avisa a la app dónde está. En GitHub Codespaces se ejecuta solo; también sirve en Linux o Mac con Docker.
# Se puede repetir: no borra nada. Para cambiar la llave privada: apps/nube/movil.sh llave-nueva
set -euo pipefail
cd "$(dirname "$0")"
if [ -n "${CODESPACE_NAME:-}" ] && [ -z "${AL_DIA:-}" ]; then git pull -q --ff-only 2>/dev/null || true; AL_DIA=1 exec bash movil.sh "$@"; fi
for _ in $(seq 20); do docker info >/dev/null 2>&1 && break; sleep 2; done
docker info >/dev/null 2>&1 || { echo "Docker no está encendido. Espera un momento y ejecuta:  bash apps/nube/movil.sh"; exit 1; }
export LLAVE="$PWD/.llave" CASA="$PWD/.casa" MODELOS HILOS UID_ GID_
mkdir -p -m 700 "$CASA"  # aquí queda la huella del teléfono dueño
MODELOS=$(realpath -m "${MODELS_DIR:-../../models}"); HILOS=${HILOS:-$(getconf _NPROCESSORS_ONLN)}; UID_=$(id -u) GID_=$(id -g)
[ "${1:-}" = llave-nueva ] && rm -f "$LLAVE"
[ -s "$LLAVE" ] || (umask 077; head -c 96 /dev/urandom | base64 | tr -d '\n' > "$LLAVE")
echo "1/4  Modelos (hasta 21 GB la primera vez)"; COMPLETO=1 ../../scripts/download_model.sh "$MODELOS"
echo "2/4  Servidor aislado"; mkdir -p www; cp ../android-prueba/www/* www/
# La voz de las llamadas (173 MB la primera vez) va aparte: si no se puede instalar, el chat enciende igual, sin audios ni llamadas (las apps de antes de la 3.9 usan la voz del teléfono). FAME_VOZ=0 la apaga.
# Si no se puede armar de nuevo (sin internet, o un sitio que ya no existe), se queda con la que ya estaba armada.
voz() { python3 ../voz/lia/modelos.py "$MODELOS/voz" && { docker compose --profile voz up -d --build --quiet-pull --force-recreate voz || docker compose --profile voz up -d --no-build --force-recreate voz; }; }
if [ "${FAME_VOZ:-1}" = 1 ]; then voz 2>&1 | tail -3 || echo "La voz no se pudo encender; el chat sigue."
else docker compose --profile voz rm -sf voz >/dev/null 2>&1 || true; fi
docker compose up -d --build --quiet-pull --force-recreate 2>&1 | tail -3 || { echo "No se pudo armar de nuevo; se enciende con lo que ya estaba armado."; docker compose up -d --no-build --force-recreate 2>&1 | tail -3; }
echo "3/4  Encendiendo el modelo…"
local=http://127.0.0.1:8085
# El modelo grande tarda varios minutos en salir del disco y se mide antes de atender.
for i in $(seq 600); do docker compose logs motor 2>/dev/null | grep -q "modelo listo" && break; [ "$i" = 600 ] && { docker compose logs --tail 20; exit 1; }; sleep 2; done
[ -n "${CODESPACE_NAME:-}" ] || { echo; echo "LISTO en esta computadora: $local"; exit 0; }

echo "4/4  Conectando la app…"
url="https://$CODESPACE_NAME-8085.${GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN:-app.github.dev}"
publica=$(curl -fs --noproxy '*' "$local/conexion.json")
# GitHub deja el puerto en privado cada vez que enciende. Se abre y se comprueba desde fuera, sin sesión.
abierto=no
for _ in 1 2 3 4 5 6 7 8; do
  gh codespace ports visibility 8085:public -c "$CODESPACE_NAME" >/dev/null 2>&1 || true
  sleep 3; [ "$(curl -s -m 10 "$url/conexion.json")" = "$publica" ] && { abierto=si; break; }
done
# La app lee este archivo de la rama «conexion». Solo lleva la dirección y las llaves PÚBLICAS.
json="{\"v\":2,\"url\":\"$url\",${publica#*,}"
git fetch -q origin conexion 2>/dev/null || true
actual=$(git show FETCH_HEAD:conexion.json 2>/dev/null || true)
if [[ "$actual" == *'"url":"http://'* ]]; then echo "La app ya usa tu servidor siempre encendido. Este no hace falta: puedes detenerlo."; exit 0; fi
if [ "$actual" != "$json" ]; then
  arbol=$(printf '100644 blob %s\tconexion.json\n' "$(printf '%s\n' "$json" | git hash-object -w --stdin)" | git mktree)
  c=$(git -c user.name="FAME servidor" -c user.email="servidor@fame.invalid" commit-tree "$arbol" -m "Dirección actual del servidor de prueba")
  git push -q --force origin "$c:refs/heads/conexion" || { echo "GitHub no permitió publicar la dirección. Mándale a Claude una captura de esta pantalla."; exit 1; }
fi
echo
if [ "$abierto" = si ]; then echo "LISTO. La app ya se conecta sola. También se puede usar en el navegador:  $url"
else
  echo "FALTA UN PASO para que la app pueda entrar: abre la pestaña PORTS (Puertos), clic derecho en 8085 → Port Visibility → Public."
fi
# GitHub apaga el equipo si la terminal no muestra actividad: aquí sale una línea por mensaje, sin su contenido.
# Si GitHub vuelve a cerrar el puerto mientras se usa, se abre otra vez.
if [ "$abierto" = si ]; then (while sleep 120; do [ "$(curl -s -m 15 "$url/conexion.json")" = "$publica" ] || gh codespace ports visibility 8085:public -c "$CODESPACE_NAME" >/dev/null 2>&1 || true; done) & trap 'kill $! 2>/dev/null' EXIT; fi
echo; echo "Actividad (deja esta ventana abierta mientras se use la app):"; docker compose logs -f --since 1s --no-log-prefix motor
