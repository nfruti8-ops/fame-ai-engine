#!/usr/bin/env bash
# Junta el oído de ORIGEN: la librería y los modelos, cada uno con su huella.   bash apps/escritorio/bajar_oido.sh <carpeta> [win|linux]
# Todo corre en la computadora de la persona: lo que dice no se manda a ningún servicio de voz.
set -euo pipefail
mkdir -p "$1"; D="$(realpath "$1")"; PARA="${2:-win}"; T="$D/.bajado"; mkdir -p "$T" "$D/modelos" "$D/node_modules"
baja() { [ -f "$T/$1" ] || curl -fsSL --retry 3 -o "$T/$1" "$2"; echo "$3  $T/$1" | sha256sum -c - >/dev/null || { echo "La huella de $1 no coincide."; exit 1; }; }
pone() { mkdir -p "$D/node_modules/$2"; tar xzf "$T/$1" --strip-components=1 -C "$D/node_modules/$2"; }
G=https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models; N=https://registry.npmjs.org; K=sherpa-onnx-streaming-zipformer-es-kroko-2025-08-06
baja nodo.tgz $N/sherpa-onnx-node/-/sherpa-onnx-node-1.13.8.tgz db2a7b8b18d950b6e9ca5c1c919afec33fd3dd2bfef1aade0bea5a9fe7a1f0f1; pone nodo.tgz sherpa-onnx-node
if [ "$PARA" = win ]; then baja win.tgz $N/sherpa-onnx-win-x64/-/sherpa-onnx-win-x64-1.13.8.tgz fe522f02a5c113c2567a43982107ef41ae517f9a431931e90731e7e4d4341073; pone win.tgz sherpa-onnx-win-x64
else baja linux.tgz $N/sherpa-onnx-linux-x64/-/sherpa-onnx-linux-x64-1.13.8.tgz 13291bcd825da5858ca27a35443e9a2c229a40616c0910086de2db12c5c9312c; pone linux.tgz sherpa-onnx-linux-x64; fi
baja silero_vad.onnx $G/silero_vad.onnx 9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6; cp "$T/silero_vad.onnx" "$D/modelos/"
baja kroko.tar.bz2 $G/$K.tar.bz2 31b2230a95d23290b308b393da930015a4b2105cb3abb9367aed35f7fcf29cf1; tar xjf "$T/kroko.tar.bz2" --strip-components=1 -C "$D/modelos" $K/{encoder,decoder,joiner}.onnx $K/tokens.txt
(cd "$D/modelos"; sha256sum -c - >/dev/null) <<'H'
2d9f5ef87d1a5257f8a6687e21501c56f3aa2fcbfcfab9364dcc4ce4e06ae81b  encoder.onnx
d4ce176b94b25f7acc88717bc3f704fcf5d6e131aaac2e0cabab3885541181ee  decoder.onnx
dae35df88d676e320fcdb99217328e66dcf722bf11b0f2459e14ddb5b982ded5  joiner.onnx
1be5e0a58e05d06d327df4c6b7b5e4f8aba01da6981eb016fcaceafc6a56680f  tokens.txt
H
cat > "$D/LICENCIAS.txt" <<'L'
El oído de ORIGEN usa programas y modelos libres, sin cambios:

- sherpa-onnx 1.13.8, de k2-fsa. Licencia Apache 2.0. https://github.com/k2-fsa/sherpa-onnx
- ONNX Runtime, de Microsoft. Licencia MIT. https://github.com/microsoft/onnxruntime
- Kroko ASR, modelo de español de la comunidad, de Banafo. Licencia CC BY-SA. https://huggingface.co/Banafo/Kroko-ASR
- Silero VAD, de Silero Team. Licencia MIT. https://github.com/snakers4/silero-vad
L
rm -rf "$T"; du -sm "$D" | cut -f1 | sed 's/$/ MB de oído/'
