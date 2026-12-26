#!/usr/bin/env bash
# Descarga el modelo y su pieza de visión con revisión fijada y verifica su SHA-256.  scripts/download_model.sh [carpeta]
set -euo pipefail
dir="${1:-models}"; mkdir -p "$dir"
repo=google/gemma-4-E4B-it-qat-q4_0-gguf
rev=4b4a2c1d584be7264f87aac328a1bc739ce81b6c
bajar() {
  local file=$1 sha=$2
  [ -f "$dir/$file" ] || curl -fL --retry 5 -C - -o "$dir/$file.part" "https://huggingface.co/$repo/resolve/$rev/$file"
  [ -f "$dir/$file" ] || mv "$dir/$file.part" "$dir/$file"
  echo "$sha  $dir/$file" | sha256sum -c -
}
bajar gemma-4-E4B_q4_0-it.gguf 676c35070db6dbe52f93e9c864ee0fba4eddea94b9c875d9cb10daff453fbaee
# Con qué ve las fotos y los videos (1 GB). Sin ella los personajes siguen contestando, pero a ciegas.
bajar gemma-4-E4B-it-mmproj.gguf 7498a37cb619e55f2fcf87eb931f56e99389ed6d432e4c5c66110694c0d65578 || { rm -f "$dir/gemma-4-E4B-it-mmproj.gguf"; echo "Sin visión por ahora: se intentará la próxima vez."; }
