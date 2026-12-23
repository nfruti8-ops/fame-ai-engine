"""Hoja A/B a ciegas para personas, a partir de dos reportes de run_scenarios.py con los mismos escenarios.

  python evaluations/make_pairs.py scenarios_v1 scenarios_v2 --out pares_prompt
Genera <out>.csv (sin decir cuál es cuál; columnas vacías para calificar) y <out>_clave.json. Con --score lee la hoja llena.
"""

import argparse
import csv
import json
import random
from collections import Counter
from pathlib import Path

R = Path(__file__).parent / "reports"
RUBRIC = ["comprension_A", "comprension_B", "naturalidad_A", "naturalidad_B", "personaje_A", "personaje_B"]  # 0 mal · 1 regular · 2 bien


def main() -> None:
    a = argparse.ArgumentParser()
    a.add_argument("first")
    a.add_argument("second")
    a.add_argument("--out", required=True)
    a.add_argument("--score", action="store_true")
    a.add_argument("--seed", type=int, default=11)
    o = a.parse_args()
    if o.score:
        key = json.loads((R / f"{o.out}_clave.json").read_text(encoding="utf-8"))
        wins: Counter[str] = Counter()
        rows = [r for r in csv.DictReader((R / f"{o.out}.csv").open(encoding="utf-8-sig")) if r["prefiero"].strip()]
        for r in rows:
            p = r["prefiero"].strip().upper()
            wins[key[r["id"]][p] if p in ("A", "B") else "empate"] += 1
        print(json.dumps({"calificados": len(rows), "preferencias": wins}, ensure_ascii=False))
        return
    x, y = ({(r["character"], r["text"]): r for r in map(json.loads, (R / f"{n}.jsonl").read_text(encoding="utf-8").splitlines())} for n in (o.first, o.second))
    rng, key = random.Random(o.seed), {}
    with (R / f"{o.out}.csv").open("w", newline="", encoding="utf-8-sig") as f:
        w = csv.writer(f)
        w.writerow(["id", "personaje", "categoria", "contexto", "mensaje", "A", "B", "prefiero", *RUBRIC, "comentario"])
        for n, k in enumerate([k for k in x if k in y], 1):
            pair = [(o.first, x[k]), (o.second, y[k])]
            rng.shuffle(pair)
            key[str(n)] = {"A": pair[0][0], "B": pair[1][0]}
            before = " / ".join(f"{t} → {' | '.join(rep)}" for t, rep in x[k]["prior"])
            w.writerow([n, k[0], x[k]["category"], before, k[1], *(" | ".join(p["reply"]) for _, p in pair), *[""] * 8])
    (R / f"{o.out}_clave.json").write_text(json.dumps(key, indent=1) + "\n", encoding="utf-8")
    print(f"{len(key)} pares en evaluations/reports/{o.out}.csv")


if __name__ == "__main__":
    main()
