"""JSON Schema (subconjunto propio) -> GBNF compacto para llama.cpp.

Motivo medido: con `response_format=json_schema`, el endpoint de chat de llama.cpp genera una gramática que
admite un bloque de razonamiento, y Gemma 4 lo abría en ~50 % de los turnos aunque estuviera desactivado
(35 s perdidos). La gramática directa lo impide y evita espacios inútiles en el JSON.
"""

import json
from typing import Any

# Sin llaves, corchetes, <, > ni | dentro del texto: así no se cuelan restos de plantilla en una burbuja.
# Solo alfabeto latino, puntuación y emojis: el modelo a veces remataba con «】，» u otros signos ajenos.
CHAR = r'([^"\\{}\[\]<>|\x00-\x1F\u0400-\u1FFF\u2E80-\uD7FF\uF900-\uFE0E\uFE10-\uFFFF] | "\\" ["])'


def _lit(s: str) -> str:
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"') + '"'


def to_gbnf(schema: dict[str, Any]) -> str:
    rules: list[str] = []

    def visit(node: dict[str, Any], name: str) -> str:
        if "enum" in node:
            body = " | ".join(_lit(json.dumps(v, ensure_ascii=False)) for v in node["enum"])
        elif node["type"] == "object":
            parts = []
            for i, (k, v) in enumerate(node["properties"].items()):
                parts += [_lit(("{" if i == 0 else ",") + json.dumps(k) + ":"), visit(v, f"{name}-{k.replace('_', '-')}")]
            body = " ".join([*parts, '"}"'])
        elif node["type"] == "array":
            item = visit(node["items"], f"{name}-i")
            lo, hi = node.get("minItems", 0), node["maxItems"]
            some = f'{item} ("," {item}){{{max(lo - 1, 0)},{hi - 1}}}'
            body = f'"[" {some} "]"' if lo else f'"[" ({some})? "]"'
        elif node["type"] == "string":
            body = f'"\\"" {CHAR}{{{node.get("minLength", 0)},{node.get("maxLength", 500)}}} "\\""'
        elif node["type"] == "integer":
            body = "[0-9]{1,6}"
        elif node["type"] == "boolean":
            body = '"true" | "false"'
        else:
            raise ValueError(f"esquema no soportado: {node}")
        rules.append(f"{name} ::= {body}")
        return name

    visit(schema, "root")
    return "\n".join(reversed(rules))
