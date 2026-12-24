#!/usr/bin/env bash
# Construye la APK sin Gradle.  Necesita: ANDROID_HOME (build-tools 35.0.1, platform 35, ndk 28.2), LLAMA_DIR (llama.cpp en la revisión de abajo),
# KEYSTORE y KEYSTORE_PASS (firma). Uso: build.sh salida.apk
set -euo pipefail
cd "$(dirname "$0")"
REV=b580dc116e822c85138c7dfcfc396ec60645cb23
out=$(realpath -m "${1:?falta la ruta de salida}"); BT="$ANDROID_HOME/build-tools/35.0.1"; NDK="$ANDROID_HOME/ndk/28.2.13676358"; JAR="$ANDROID_HOME/platforms/android-35/android.jar"
[ "$(git -C "$LLAMA_DIR" rev-parse HEAD)" = "$REV" ] || { echo "llama.cpp debe estar en $REV"; exit 1; }
B="$LLAMA_DIR/build-arm64"
ORIGEN="-Wl,-rpath,'\$ORIGIN'"  # cada biblioteca busca a las demás en su propia carpeta
if [ ! -x "$B/bin/llama-server" ] || [ ! -f "$B/bin/libggml-cpu-android_armv9.2_2.so" ]; then
  cmake -S "$LLAMA_DIR" -B "$B" -G Ninja -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-28 -DANDROID_STL=c++_static \
    -DCMAKE_BUILD_TYPE=Release -DGGML_NATIVE=OFF -DGGML_BACKEND_DL=ON -DGGML_CPU_ALL_VARIANTS=ON -DBUILD_SHARED_LIBS=ON -DGGML_OPENMP=OFF -DLLAMA_OPENSSL=OFF \
    "-DCMAKE_EXE_LINKER_FLAGS=$ORIGEN" "-DCMAKE_SHARED_LINKER_FLAGS=$ORIGEN" "-DCMAKE_MODULE_LINKER_FLAGS=$ORIGEN" \
    -DLLAMA_BUILD_UI=OFF -DLLAMA_USE_PREBUILT_UI=OFF -DLLAMA_BUILD_TESTS=OFF -DLLAMA_BUILD_EXAMPLES=OFF -DLLAMA_BUILD_APP=OFF
  ninja -C "$B" llama-server $(ninja -C "$B" -t targets all | grep -oE '^ggml-cpu-android[^:/]*:' | tr -d : | sort -u)
fi
(cd ../.. && PYTHONPATH=. .venv/bin/python apps/android-prueba/exportar.py)
# Los teléfonos sin actualizar traen un WebView 83: nada más nuevo que eso.
if grep -nE '\|\|=|\?\?=|&&=|replaceAll|replaceChildren|\.at\(|structuredClone|hasOwn\(|findLast' www/{motor,app}.js; then echo "JavaScript demasiado nuevo"; exit 1; fi
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT; mkdir -p "$T/apk/lib/arm64-v8a" "$T/apk/assets" "$T/cls" "$T/gen"
STRIP=$(echo "$NDK"/toolchains/llvm/prebuilt/*/bin/llvm-strip)
for f in "$B"/bin/*.so; do "$STRIP" --strip-unneeded -o "$T/apk/lib/arm64-v8a/$(basename "$f")" "$f"; done
"$STRIP" -o "$T/apk/lib/arm64-v8a/libllama-server.so" "$B/bin/llama-server"  # Android solo deja ejecutar lo que se instala como biblioteca
cp -r www "$T/apk/assets/www"; cp "$LLAMA_DIR/LICENSE" "$T/apk/assets/LICENCIA-llama.cpp.txt"
"$BT/aapt2" compile --dir res -o "$T/res.zip"
"$BT/aapt2" link -o "$T/base.apk" -I "$JAR" --manifest AndroidManifest.xml --java "$T/gen" "$T/res.zip"
javac -Xlint:-options -encoding UTF-8 --release 11 -cp "$JAR" -d "$T/cls" $(find java "$T/gen" -name '*.java')
"$BT/d8" --release --min-api 28 --lib "$JAR" --output "$T/apk" $(find "$T/cls" -name '*.class')
(cd "$T/apk" && zip -q -r "$T/base.apk" classes.dex assets lib)
"$BT/zipalign" -f -P 16 4 "$T/base.apk" "$T/aligned.apk"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass env:KEYSTORE_PASS --out "$out" "$T/aligned.apk"
"$BT/apksigner" verify --verbose "$out" | head -5; ls -lh "$out"; sha256sum "$out"
