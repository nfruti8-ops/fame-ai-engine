#!/usr/bin/env bash
# Escribe lo que decide el motor (Python comprobado contra JavaScript) para que NucleoTest lo compare con Kotlin.
set -euo pipefail; cd "$(dirname "$0")/../../.."
PYTHONPATH=. .venv/bin/python apps/android-prueba/pruebas/paridad.py | tail -1
PYTHONPATH=. .venv/bin/python - <<'P'
import json, re, subprocess
from pathlib import Path
src = Path("apps/android-prueba/pruebas/paridad.py").read_text(); src = src[: src.index("def py(")]
g = {"__file__": str(Path("apps/android-prueba/pruebas/paridad.py").resolve())}; exec(src, g)
js = """require("./apps/nube/datos.js");require("./apps/android-prueba/www/motor.js");const M=globalThis.Motor,fs=require("fs");
const t=JSON.parse(fs.readFileSync(0,"utf8"));const R="apps/android/app/src/test/resources/";
fs.writeFileSync(R+"paridad.json",JSON.stringify(t.map(x=>{const r=M.inspectInput(x),m=M.remember(x,1);return[x,M.fold(x),[...r.flags].sort(),!!r.block,m?(m.stable?2:1):0]})));
const h=[];for(const c of M.characters)for(let i=0;i<168;i++){const a=1798000000000+i*3600e3+i*61000;h.push([c.slug,a,M.life(c,a).activity])}fs.writeFileSync(R+"horarios.json",JSON.stringify(h));"""
subprocess.run(["node", "-e", js], input=json.dumps(g["items"]), text=True, check=True); print(len(g["items"]), "frases")
P
