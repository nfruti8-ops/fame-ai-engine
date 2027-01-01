#!/usr/bin/env bash
# Instala FAME completo en otro equipo, o junta en un disco una copia completa para el futuro.
#   sudo bash instalar.sh                    instala y enciende. Ubuntu o Debian: tu propio servidor o el de cualquier nube.
#   sudo bash instalar.sh codigo             vuelve a mostrar el código para conectar la app.
#   bash instalar.sh guardar /media/disco    baja todos los modelos, los revisa y deja ahí la carpeta completa (unos 19 GB).
# Se puede repetir: no borra nada. Usa los modelos que estén en la carpeta «modelos», junto a este archivo, y baja solo los que falten.
set -euo pipefail
aqui=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd) casa=/opt/fame rama=${RAMA:-claude/app-sin-configurar} sitio=https://github.com/nfruti8-ops/fame-ai-engine.git

# El proyecto sale del archivo de al lado. Si GitHub todavía lo tiene, se pone al día; si no, se queda la versión guardada.
traer() {
  if [ ! -d "$1/.git" ]; then
    if [ -s "${2:-}" ]; then git clone -q --branch "$rama" "$2" "$1"; git -C "$1" remote set-url origin "$sitio"; else git clone -q --branch "$rama" "$sitio" "$1"; fi
  fi
  timeout 120 git -C "$1" pull -q --ff-only 2>/dev/null || echo "     Sin GitHub: se usa la versión guardada."
  echo "     $(git -C "$1" log -1 --format='%s')"
}
# Las piezas del modelo y de la voz traen su huella: si una se dañó en el camino, se vuelve a bajar.
modelos() { COMPLETO=1 bash "$1/scripts/download_model.sh" "$2"; python3 "$1/apps/voz/lia/modelos.py" "$2/voz"; }

# El código lleva la dirección y la huella de las llaves públicas. La app comprueba con ella que habla con este servidor y no con otro.
codigo() {
  python3 - "$@" <<'P'
import base64, hashlib, json, sys, urllib.request
p = json.load(urllib.request.build_opener(urllib.request.ProxyHandler({})).open("http://127.0.0.1:8085/conexion.json", timeout=20))
h = hashlib.sha256(base64.b64decode(p["kem"]) + base64.b64decode(p["x"])).hexdigest()
vistas = set()
for que, ip in zip(("Por internet, con el puerto 8085 abierto", "Solo dentro de tu red"), sys.argv[1:]):
    if not ip or ip in vistas: continue
    vistas.add(ip); u = f"http://{ip}:8085"
    print(f"\n  {que}\n  Dirección: {ip}:8085   Huella: {h[:4]}-{h[4:8]}-{h[8:12]}\n  fames1_" + base64.urlsafe_b64encode(json.dumps({"u": u, "h": h}, separators=(",", ":")).encode()).decode().rstrip("="))
P
}
conectar() {
  echo; echo "LISTO. En la app: Ajustes → Servidor → Cambiar de servidor. Pega el código o escribe la dirección y compara la huella."
  codigo "$(curl -4 -fsS -m 10 https://api.ipify.org 2>/dev/null || true)" "$(hostname -I 2>/dev/null | awk '{print $1}')"
}

if [ "${1:-}" = guardar ]; then
  [ -d "${2:-}" ] || { echo "Dime en qué carpeta o disco. Ejemplo:  bash instalar.sh guardar /media/disco"; exit 1; }
  for q in git curl python3; do command -v $q >/dev/null || { echo "Falta $q. En Ubuntu:  sudo apt install $q"; exit 1; }; done
  d="$(cd "$2" && pwd)/FAME-respaldo"; mkdir -p "$d/modelos"
  case "$(stat -f -c %T "$d")" in msdos|vfat) echo "Ese disco está en FAT32, que no acepta archivos de más de 4 GB, y el modelo pesa 10.5. Usa uno en exFAT o NTFS."; exit 1;; esac
  hay=$(du -sk "$d" | awk '{print int($1/1000000)}') libre=$(df -Pk "$d" | awk 'NR==2 {print int($4/1000000)}')
  [ $((hay + libre)) -ge 21 ] || { echo "Hacen falta 21 GB en ese disco y solo hay $libre libres."; exit 1; }
  if [ "$aqui" != "$d" ]; then for f in "$aqui"/*; do [ "$f" = "$d" ] || cp -Rn "$f" "$d/" 2>/dev/null || true; done; fi
  echo "1/3  Proyecto"; t=$(mktemp -d); trap 'rm -rf "$t"' EXIT; traer "$t/p" "$aqui/proyecto.bundle"
  # Con todas sus ramas e historia: la app, el servidor y cómo se hicieron.
  if [ -s "$aqui/proyecto.bundle" ]; then git clone -q --mirror "$aqui/proyecto.bundle" "$t/m"; else git clone -q --mirror "$sitio" "$t/m"; fi
  git -C "$t/m" fetch -q "$sitio" '+refs/heads/*:refs/heads/*' 2>/dev/null || true; git -C "$t/m" bundle create -q "$d/proyecto.nuevo" --all; mv "$d/proyecto.nuevo" "$d/proyecto.bundle"; cp "$t/p/apps/nube/instalar.sh" "$d/instalar.sh"
  echo "2/3  Modelos y voz (unos 18 GB; si se corta, repite el mismo renglón y sigue donde iba)"; TODOS=1 modelos "$t/p" "$d/modelos"
  echo "3/3  Programas ya armados"; m=$(uname -m); if docker image inspect fame-prueba fame-voz >/dev/null 2>&1; then mkdir -p "$d/imagenes"; for i in fame-prueba fame-voz; do docker save "$i" | gzip > "$d/imagenes/nuevo"; mv "$d/imagenes/nuevo" "$d/imagenes/$i-$m.tar.gz"; done; else echo "     En este equipo no están; al instalar se arman solos con internet."; fi
  echo; echo "LISTO. Todo quedó en $d ($(du -sh "$d" | cut -f1)). Para instalarlo:  sudo bash instalar.sh"; exit 0
fi

[ "$(id -u)" = 0 ] || { echo "Ejecútalo así:  sudo bash instalar.sh"; exit 1; }
[ "${1:-}" = codigo ] && { conectar; exit 0; }
command -v apt-get >/dev/null && command -v systemctl >/dev/null || { echo "Este instalador es para Ubuntu o Debian. Lo más sencillo es Ubuntu Server 24.04."; exit 1; }
case "$(uname -m)" in x86_64|aarch64) ;; *) echo "Hace falta un procesador de 64 bits, Intel, AMD o ARM."; exit 1;; esac
ram=$(awk '/MemTotal/ {print int($2/1000000)}' /proc/meminfo) libre=$(df -Pk /opt | awk 'NR==2 {print int($4/1000000)}')
echo "Este equipo tiene $ram GB de memoria y $libre GB libres."
[ "$ram" -ge 7 ] || { echo "Hacen falta 8 GB de memoria para el modelo chico y 16 para el grande."; exit 1; }
[ "$ram" -ge 15 ] || echo "Con menos de 16 GB se usa el modelo chico: Lía contesta más rápido, pero con menos sentido."
# Los modelos que ya vienen en este mismo disco no ocupan otra vez.
pide=$((ram >= 15 ? 26 : 13)); if [ -d "$aqui/modelos" ] && [ "$(stat -c %d "$aqui/modelos")" = "$(stat -c %d /opt)" ]; then pide=$((pide - $(du -sk "$aqui/modelos" | awk '{print int($1/1000000)}'))); fi
[ -d "$casa/app/models" ] || [ "$libre" -ge "$pide" ] || [ -n "${SIN_REVISAR:-}" ] || { echo "No hay espacio: hacen falta $pide GB libres. Para intentarlo de todos modos:  sudo SIN_REVISAR=1 bash instalar.sh"; exit 1; }

echo "1/4  Programas"
export DEBIAN_FRONTEND=noninteractive
apt-get update -q >/dev/null; apt-get install -y -q git curl ca-certificates python3 >/dev/null
# Ubuntu trae Docker en sus paquetes; en Debian se usa el instalador oficial.
docker compose version >/dev/null 2>&1 || apt-get install -y -q docker.io docker-compose-v2 docker-buildx >/dev/null 2>&1 || curl -fsSL https://get.docker.com | sh >/dev/null
systemctl enable --now docker >/dev/null 2>&1; docker info >/dev/null
id fame >/dev/null 2>&1 || useradd --system --create-home --home-dir "$casa" --shell /usr/sbin/nologin --groups docker fame

echo "2/4  Proyecto y modelos guardados"
como() { runuser -u fame -- env HOME="$casa" "$@"; }
[ -s "$aqui/proyecto.bundle" ] && install -o fame -g fame -m 600 "$aqui/proyecto.bundle" "$casa/proyecto.bundle"
como bash -c "$(declare -f traer); rama='$rama' sitio='$sitio'; cd '$casa'; traer '$casa/app' '$casa/proyecto.bundle'"
if [ -d "$aqui/modelos" ]; then
  mkdir -p "$casa/app/models"; cp -Rln "$aqui/modelos/." "$casa/app/models/" 2>/dev/null || cp -Rn "$aqui/modelos/." "$casa/app/models/"; chown -R fame:fame "$casa/app/models"
fi
# Si algún día ya no existen los sitios de donde se arma, se usa lo que viene en la copia.
if ! docker image inspect fame-prueba >/dev/null 2>&1; then for f in "$aqui"/imagenes/fame-*"$(uname -m).tar.gz"; do [ -s "$f" ] || continue; echo "     Programas ya armados: $(basename "$f")"; gunzip -c "$f" | docker load -q >/dev/null || echo "     No se pudo usar; se arma de nuevo."; done; fi

echo "3/4  Servicio: se enciende solo y se actualiza de madrugada"
bash "$casa/app/apps/nube/oracle.sh" >/dev/null
echo "4/4  Encendiendo. Si faltan modelos, primero se bajan (hasta 18 GB)."
desde=$(date +%s) dicho=""
until (cd "$casa/app/apps/nube" && docker logs fame-prueba-motor-1 2>&1 | grep -q "modelo listo"); do
  [ "$(systemctl is-failed fame.service || true)" = failed ] && { echo "No encendió. Lo último que dijo:"; journalctl -u fame -n 15 --no-pager -o cat; exit 1; }
  [ $(($(date +%s) - desde)) -lt 10800 ] || { echo "Va muy lento; sigue trabajando solo. Avance:  journalctl -fu fame"; exit 1; }
  ahora=$(journalctl -u fame -n 1 --no-pager -o cat 2>/dev/null | tr '\r' '\n' | tail -1 | cut -c1-90 || true); [ "$ahora" = "$dicho" ] || { echo "     $ahora"; dicho=$ahora; }
  sleep 5
done
docker logs fame-prueba-motor-1 2>&1 | grep "modelo listo" | tail -1 | sed 's/^/     /'
conectar
