#!/usr/bin/env bash
# Descarga los modelos con revisión fijada y verifica su SHA-256.  scripts/download_model.sh [carpeta]
# COMPLETO=1 baja lo del servidor de la app. TODOS=1 baja también el modelo grande aunque este equipo no lo pueda usar: es para guardar una copia.
set -euo pipefail
dir="${1:-models}"; mkdir -p "$dir"
repo=google/gemma-4-E4B-it-qat-q4_0-gguf
rev=4b4a2c1d584be7264f87aac328a1bc739ce81b6c
bajar() {
  local file=$1 sha=$2 alla=${3:-$1} # nombre en el sitio, si es otro
  # Ya revisado y sin cambios desde entonces: leer 18 GB en cada encendido tardaría muchos minutos.
  [ "$(cat "$dir/$file.ok" 2>/dev/null)" = "$sha $(stat -c %s-%Y "$dir/$file" 2>/dev/null)" ] && return 0
  if [ ! -f "$dir/$file" ]; then
    # Si el sitio de siempre no lo tiene, está el mismo archivo en otro. La huella es la misma: de donde venga, tiene que ser idéntico.
    curl -fL --retry 5 -C - -o "$dir/$file.part" "${SITIO_MODELOS:-https://huggingface.co}/$repo/resolve/$rev/$alla" || curl -fL --retry 5 -C - -o "$dir/$file.part" "https://www.modelscope.cn/models/$repo/resolve/master/$alla" || return 1
    echo "$sha  $dir/$file.part" | sha256sum -c - || { rm -f "$dir/$file.part"; return 1; }
    mv "$dir/$file.part" "$dir/$file"
  else echo "$sha  $dir/$file" | sha256sum -c - || return 1; fi
  echo "$sha $(stat -c %s-%Y "$dir/$file")" > "$dir/$file.ok"
}
bajar gemma-4-E4B_q4_0-it.gguf 676c35070db6dbe52f93e9c864ee0fba4eddea94b9c875d9cb10daff453fbaee || exit 1
# Con qué ve las fotos y los videos (1 GB). Sin ella los personajes siguen contestando, pero a ciegas.
bajar gemma-4-E4B-it-mmproj.gguf 7498a37cb619e55f2fcf87eb931f56e99389ed6d432e4c5c66110694c0d65578 || { rm -f "$dir/gemma-4-E4B-it-mmproj.gguf"; echo "Sin visión por ahora: se intentará la próxima vez."; }
# Lo que sigue solo lo usa el servidor de la app (apps/nube).
[ -n "${COMPLETO:-}" ] || exit 0
# Busca recuerdos por significado (0.13 GB, MIT). Sin él se buscan por palabras.
repo=TwinSunsLLC/multilingual-e5-small-gguf rev=b6cac9615d4ecce28d7f22539b7322d695fc2886
bajar multilingual-e5-small-q8_0.gguf e011debc1208e31bf7b6aebee2d9fc8bd2ca11694a77ed66ac9d0c9d0a877c93 || echo "Sin buscador por significado por ahora."
# El modelo grande (11.7 GB con su visión) entiende mucho mejor, pero necesita 16 GB de memoria y espacio en disco. Si no caben, se queda el de arriba.
grande=gemma-4-26B-A4B-it-UD-Q2_K_XL.gguf vista=gemma-4-26B-mmproj-F16.gguf
[ -n "${TODOS:-}" ] || [ "$(awk '/MemTotal/ {print int($2/1000000)}' /proc/meminfo 2>/dev/null || echo 0)" -ge 15 ] || { echo "Con esta memoria se usa el modelo chico."; exit 0; }
if [ ! -f "$dir/$grande" ] && [ ! -f "$dir/$grande.part" ] && [ "$(df -Pk "$dir" | awk 'NR==2 {print int($4/1000000)}')" -lt 15 ]; then echo "No hay espacio para el modelo grande; se usa el chico."; exit 0; fi
repo=unsloth/gemma-4-26B-A4B-it-GGUF rev=c099eb48e663fd284577b04978a94ffccb261841
bajar "$grande" 2a1d26dfe6ea00a467940a5728316af6edb366bbdba950d65b85d232392fb658 && bajar "$vista" 418a6d8723067cd712235facbbc5cba6c8fbbd413fc1292d2aace5a027d5a42f mmproj-F16.gguf || echo "El modelo grande no está completo; se intentará la próxima vez."
# Para las llamadas (3.3 GB): escribe más rápido, pero habla peor y pide más de 16 GB de memoria. Solo se baja si se pide con LIGERO_DESDE.
[ -n "${LIGERO_DESDE:-}" ] || exit 0
ligero=gemma-4-E2B_q4_0-it.gguf
if [ ! -f "$dir/$ligero" ] && [ ! -f "$dir/$ligero.part" ] && [ "$(df -Pk "$dir" | awk 'NR==2 {print int($4/1000000)}')" -lt 6 ]; then echo "No hay espacio para el modelo de llamadas."; exit 0; fi
repo=google/gemma-4-E2B-it-qat-q4_0-gguf rev=675cff42a74c774d6cb76f76d8eacb49b48c9b93
bajar "$ligero" fa401b55b07ee70a54c6dae3903c783a6e65064312529ea57175cb5f8dec6634 || echo "El modelo de llamadas no está completo; se intentará la próxima vez."
