#!/usr/bin/env bash
# Construye la APK sin Gradle. Necesita ANDROID_HOME (build-tools 35.0.1 y platform 35), KEYSTORE y KEYSTORE_PASS (firma). Uso: build.sh salida.apk
set -euo pipefail
cd "$(dirname "$0")"
out=$(realpath -m "${1:?falta la ruta de salida}"); BT="$ANDROID_HOME/build-tools/35.0.1"; JAR="$ANDROID_HOME/platforms/android-35/android.jar"
(cd ../.. && PYTHONPATH=. .venv/bin/python apps/android-prueba/exportar.py)
# Los teléfonos sin actualizar traen un WebView 83: nada más nuevo que eso.
if grep -nE '\|\|=|\?\?=|&&=|replaceAll|replaceChildren|\.at\(|structuredClone|hasOwn\(|findLast' www/{motor,cifrado,app}.js; then echo "JavaScript demasiado nuevo"; exit 1; fi
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT; mkdir -p "$T/apk/assets" "$T/cls" "$T/gen"
cp -r www "$T/apk/assets/www"
"$BT/aapt2" compile --dir res -o "$T/res.zip"
"$BT/aapt2" link -o "$T/base.apk" -I "$JAR" --manifest AndroidManifest.xml --java "$T/gen" "$T/res.zip"
javac -Xlint:-options -encoding UTF-8 --release 11 -cp "$JAR" -d "$T/cls" $(find java "$T/gen" -name '*.java')
"$BT/d8" --release --min-api 28 --lib "$JAR" --output "$T/apk" $(find "$T/cls" -name '*.class')
(cd "$T/apk" && zip -q -r "$T/base.apk" classes.dex assets)
"$BT/zipalign" -f 4 "$T/base.apk" "$T/aligned.apk"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass env:KEYSTORE_PASS --out "$out" "$T/aligned.apk"
"$BT/apksigner" verify "$out"; ls -lh "$out"; sha256sum "$out"
