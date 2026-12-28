#!/usr/bin/env bash
# Hace el instalador de Windows.   bash apps/escritorio/empaquetar.sh <electron-vXX-win32-x64.zip> <carpeta con resedit y @electron/fuses> <carpeta de salida> <carpeta del oído, hecha con bajar_oido.sh>
# Pide: node, python3 con Pillow, unzip y makensis (paquete nsis). No baja nada: el zip de Electron es el oficial y aquí se compara con su huella.
set -euo pipefail
AQUI="$(cd "$(dirname "$0")" && pwd)"; ZIP="$(realpath "$1")"; HERR="$(realpath "$2")"; mkdir -p "$3"; SALE="$(realpath "$3")"; OIDO="$(realpath "$4")"
for f in modelos/{encoder,decoder,joiner,silero_vad}.onnx modelos/tokens.txt node_modules/sherpa-onnx-win-x64/sherpa-onnx.node LICENCIAS.txt; do [ -f "$OIDO/$f" ] || { echo "Al oído le falta $f."; exit 1; }; done
HUELLA=995589212d0daceb6e37e828dcc565765c343aba9bf2b7acbc4f912c8b1be3b3 # electron-v45.8.2-win32-x64.zip, de SHASUMS256.txt
echo "$HUELLA  $ZIP" | sha256sum -c - >/dev/null || { echo "Ese no es el zip oficial de Electron 45.8.2."; exit 1; }
V="$(node -p "require('$AQUI/package.json').version")"; T="$(mktemp -d)"; trap 'rm -rf "$T"' EXIT; P="$T/ORIGEN"; mkdir -p "$P"
unzip -q "$ZIP" -d "$P"; mv "$P/electron.exe" "$P/ORIGEN.exe"; rm -f "$P/resources/default_app.asar"
find "$P/locales" -name '*.pak' ! -name 'es.pak' ! -name 'es-419.pak' ! -name 'en-US.pak' -delete
A="$P/resources/app"; mkdir -p "$A/compartido"; cp "$AQUI"/{main,preload,programas,oido}.cjs "$AQUI/package.json" "$A/"; cp -r "$AQUI/nucleo" "$AQUI/www" "$A/"; cp "$AQUI/../nube/cliente/fame-api.cjs" "$A/compartido/"; cp -rL "$OIDO" "$P/resources/oido"
python3 - "$AQUI/www/icono.png" "$T/origen.ico" <<'P'
import sys; from PIL import Image
Image.open(sys.argv[1]).convert("RGBA").save(sys.argv[2], sizes=[(n, n) for n in (16, 24, 32, 48, 64, 128, 256)])
P
node "$AQUI/empaquetar.mjs" "$HERR" "$P" "$T/origen.ico" "$V"
# Lo que se desinstala es exactamente lo que se instaló, archivo por archivo: si la persona guardó algo ahí, se queda.
(cd "$P"; find . -type f -printf '%P\n' | sort | sed 's|/|\\|g; s|.*|Delete "$INSTDIR\\&"|'; find . -mindepth 1 -type d -printf '%d %P\n' | sort -rn | cut -d' ' -f2- | sed 's|/|\\|g; s|.*|RMDir "$INSTDIR\\&"|') > "$T/borrar.nsh"
cp "$AQUI/instalador.nsi" "$T/"; (cd "$T"; makensis -V2 -INPUTCHARSET UTF8 ${RAPIDO:+-DRAPIDO} ${SESENTA:+-DSESENTA} -DVERSION="$V" -DDE="$P" -DSALE="$SALE/ORIGEN-$V-instalador.exe" -DICONO="$T/origen.ico" instalador.nsi)
du -sm "$P" | cut -f1 | sed 's/$/ MB instalado/'; ls -la "$SALE/ORIGEN-$V-instalador.exe"
