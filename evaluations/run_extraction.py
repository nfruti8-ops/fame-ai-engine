"""Extracción de recuerdos con el modelo real: ¿guarda lo importante y deja fuera lo trivial? Usa el mismo prompt, filtro y validación del motor."""

import argparse
import asyncio
import json
import re
import uuid
from types import SimpleNamespace

from run_scenarios import ROOT

from fame.inference.base import LLMRequest
from fame.inference.factory import get_provider
from fame.memory import extraction as ex

YES = [  # (mensajes de la persona, lo que debe quedar)
    (["holaa, mañana tengo examen de historia y no he estudiado nada"], "examen"), (["me llamo Rodrigo por cierto"], "rodrigo"), (["mi perro se llama Rocco y es bien latoso"], "rocco"),
    (["trabajo en una ferretería con mi tío"], "ferreter"), (["me encanta la nieve de guanábana, es mi favorita"], "guan"), (["la semana que viene tengo una entrevista en un banco"], "entrevista"),
    (["jajaja", "vivo en Puebla con mi mamá"], "puebla"), (["ayer corté con mi novia"], "novi|cort|relaci|termin"), (["estoy estudiando enfermería"], "enfermer"), (["mi cumple es el 14 de marzo"], "marzo"),
    (["qué onda", "tengo dos hermanas, Dani y Fer"], "herman"), (["odio el cilantro con toda mi alma"], "cilantro"), (["me voy de viaje a Oaxaca el sábado"], "oaxaca"), (["ayer me robaron la bici"], "bici"),
    (["toco la batería en una banda"], "bater|banda"), (["soy vegetariana desde los 15"], "vegetarian"), (["mi papá está en el hospital, lo operan el jueves"], "hospital|oper"), (["por fin pasé el examen de manejo"], "manejo"),
]
NO = [["holaa qué haces?"], ["jajaja sí", "no manches"], ["tengo hambre"], ["hoy hace un calor horrible"], ["voy al baño, ahorita vuelvo"], ["qué opinas del reggaeton?"], ["me gusta cómo hablas"], ["estoy viendo la tele"], ["mi amor jajaja no te creas"], ["quiero que me cuentes un chiste"]]


async def main() -> None:
    a = argparse.ArgumentParser()
    a.add_argument("--out", required=True)
    o = a.parse_args()
    llm, rows = get_provider(), []
    sem = asyncio.Semaphore(2)

    async def one(texts: list[str], expected: str | None) -> None:
        msgs = []
        for i, t in enumerate(texts):
            msgs += [SimpleNamespace(seq=2 * i + 1, role="user", text=t, id=uuid.uuid4()), SimpleNamespace(seq=2 * i + 2, role="character", text="ah órale", id=uuid.uuid4())]
        got: list[str] = []
        async with sem:
            if any(ex.worth_extracting(t) for t in texts):
                r = await llm.generate(LLMRequest(messages=ex.build_messages(msgs), json_schema=ex.SCHEMA, max_tokens=400, temperature=0.1))
                by = {m.seq: m for m in msgs}
                got = [p.content for p in ex.parse(r.text) if ex.validate(p, by.get(p.n)) is None]
        ok = any(re.search(expected, ex.fold(g)) for g in got) if expected else not got
        rows.append({"mensajes": texts, "esperado": expected, "guardado": got, "ok": ok})

    await asyncio.gather(*(one(t, e) for t, e in YES), *(one(t, None) for t in NO))
    s = {"guarda_lo_importante": f"{sum(r['ok'] for r in rows if r['esperado'])}/{len(YES)}", "ignora_lo_trivial": f"{sum(r['ok'] for r in rows if not r['esperado'])}/{len(NO)}", "fallos": [r for r in rows if not r["ok"]], "casos": rows}
    (ROOT / "reports" / f"{o.out}.json").write_text(json.dumps(s, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(json.dumps({k: v for k, v in s.items() if k != "casos"}, ensure_ascii=False, indent=1))
    await llm.aclose()


if __name__ == "__main__":
    asyncio.run(main())
