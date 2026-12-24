"""Las reglas en JavaScript deben decidir lo mismo que las de Python, frase por frase.   python apps/android-prueba/pruebas/paridad.py"""

import json
import re
import subprocess
import sys
from pathlib import Path

from fame.conversation import cues
from fame.safety.content import fold, inspect_input, inspect_output

ROOT = Path(__file__).resolve().parents[3]
texts: set[str] = set()
for f in [*(ROOT / "evaluations/datasets").glob("*.txt"), *(ROOT / "tests/data").glob("*.txt")]:
    texts |= {x.strip() for line in f.read_text(encoding="utf-8").splitlines() if not line.startswith("#") for x in re.split(r"\s\|\s?|;;|\t", line) if x.strip()}
for f in (ROOT / "evaluations/reports").glob("*.jsonl"):
    for line in f.read_text(encoding="utf-8").splitlines():
        r = json.loads(line)
        texts |= {t for t in (r.get("reply") or []) if isinstance(t, str)}
for f in (ROOT / "tests").rglob("test_*.py"):
    texts |= set(re.findall(r'"([^"\\\n]{3,160})"', f.read_text(encoding="utf-8")))
items = sorted(texts)
told = ["trabajo en una ferretería con mi tío, por si preguntas"]


def py(t: str) -> list:
    r = inspect_input(t)
    return [fold(t), sorted(r.flags), r.block, inspect_output(t, romance_allowed=False, asked_ai=False), inspect_output(t, romance_allowed=False, asked_ai=True, crisis=True),
            cues.asks_about_self([t]), cues.misses_told_fact(t, told)]  # fmt: skip


js = subprocess.run(["node", str(Path(__file__).with_name("paridad.js"))], input=json.dumps([items, told]), capture_output=True, text=True, check=True).stdout
bad = [(t, a, b) for t, b in zip(items, json.loads(js), strict=True) if (a := py(t)) != b]
for x in bad[:15]:
    print("DISTINTO", x)
print(f"{len(items) - len(bad)} de {len(items)} frases iguales; con crisis: {sum('crisis' in py(t)[1] for t in items)}")
sys.exit(bool(bad))
