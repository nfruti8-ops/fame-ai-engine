"""Sonda rápida de voz: mismo mensaje a varios personajes, sin base de datos. Sirve para afinar prompts."""

import argparse
import asyncio
import json
import random

from fame.config import get_settings
from fame.inference.base import LLMRequest
from fame.inference.factory import get_provider
from fame.personality.profile import load_yaml
from fame.personality.prompt import assistant_turn, final_turn, system_prompt
from fame.personality.settings import CharacterSettings, effective
from fame.personality.stylizer import stylize
from fame.schemas.plan import wire_schema

CTX = [
    "Para ti son las 20:10 del miércoles. Ahora mismo: con un rato libre.",
    "Relación: conocidos que se caen bien: ligero, sin apodos cariñosos.",
    "Ánimo: de buen humor.",
    "Trato de amistad: sin coqueteo ni romance.",
]


async def main() -> None:
    a = argparse.ArgumentParser()
    a.add_argument("slugs")
    a.add_argument("texts", nargs="+")
    a.add_argument("--temp", type=float, default=get_settings().llm_temperature)
    o = a.parse_args()
    d = get_settings().characters_dir
    slugs = [p.stem for p in sorted(d.glob("*.yaml"))] if o.slugs == "all" else o.slugs.split(",")  # noqa: ASYNC240
    for slug in slugs:
        p = load_yaml(d / f"{slug}.yaml")
        cfg = effective(p, CharacterSettings())
        msgs = [{"role": "system", "content": system_prompt(p, cfg)}]
        print(f"== {p.name}")
        for t in o.texts:
            r = await get_provider().generate(
                LLMRequest(
                    messages=[*msgs, {"role": "user", "content": final_turn(CTX, [t])}],
                    json_schema=wire_schema(cfg["max_bubbles"]),
                    temperature=o.temp,
                )
            )
            out = json.loads(r.text)
            msgs += [{"role": "user", "content": t}, {"role": "assistant", "content": assistant_turn(out["messages"])}]
            print(
                f"  {t}\n     -> {' | '.join(stylize(m, p.voice.texting, cfg['informality'], random.Random(t), out['user_tone'] == 'sad') for m in out['messages'])}   <{out['user_tone']}/{out['style']}> {r.total_ms / 1000:.1f}s"
            )


asyncio.run(main())
