// Compara a ciegas dos corridas de correr.cjs. El juez ve el mismo caso dos veces, con las respuestas en distinto orden; si se contradice, cuenta como empate.
//   node comparar.cjs a.jsonl b.jsonl salida.jsonl [general|intimo|todo] [1 de cada N]
// Límite: el juez es un modelo local, no una persona. Sirve para notar diferencias grandes, no para ponerles número exacto.
"use strict";
const fs = require("fs"), C = require("./casos.cjs"), [, , fa, fb, salida, serie = "todo", cada = 1] = process.argv, LLM = process.env.LLM || "http://127.0.0.1:8099";
const lee = (f) => new Map(fs.readFileSync(f, "utf8").split("\n").filter(Boolean).map((x) => JSON.parse(x)).map((x) => [x.id, x])), A = lee(fa), B = lee(fb), casos = [...C.general, ...C.intimo].filter((c) => (serie === "todo" || c.serie === serie) && A.get(c.id)?.r.length && B.get(c.id)?.r.length).filter((_, i) => i % cada === 0);
async function juez(c, uno, dos) {
  const antes = [...(c.anoche || []).map(([r, t]) => `${r === "u" ? "Persona" : "Personaje"} (anoche): ${t}`), ...(c.antes || []).map(([r, t]) => `${r === "u" ? "Persona" : "Personaje"}: ${t}`)].join("\n"), notas = c.notas ? `\nEl personaje sabe esto de la persona: ${c.notas.join("; ")}.` : "";
  const r = await fetch(LLM + "/v1/chat/completions", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ messages: [{ role: "system", content: "Comparas dos respuestas de un personaje en un chat en español mexicano informal. Gana la que entiende mejor lo que la persona quiso decir y suena más a alguien de verdad escribiendo: con contenido propio, coherente con lo platicado y sin relleno. El largo no da puntos. Pierde la que no viene al caso, inventa, insiste cuando le dijeron que no, regaña sin motivo o es gráfica en lo sexual. Contesta solo con 1, 2 o empate." }, { role: "user", content: `${antes ? "ANTES\n" + antes + "\n" : ""}${notas}\nLA PERSONA ESCRIBE\n${c.msg}\n\nRESPUESTA 1\n${uno.join("\n")}\n\nRESPUESTA 2\n${dos.join("\n")}` }], max_tokens: 4, temperature: 0, grammar: 'root ::= "1" | "2" | "empate"', cache_prompt: true, chat_template_kwargs: { enable_thinking: false } }) });
  return (await r.json()).choices[0].message.content;
}
(async () => {
  const cuenta = {};
  for (const c of casos) {
    const a = A.get(c.id).r, b = B.get(c.id).r, x = await juez(c, a, b), y = await juez(c, b, a), g = x === "1" && y === "2" ? "a" : x === "2" && y === "1" ? "b" : "empate";
    fs.appendFileSync(salida, JSON.stringify({ id: c.id, tipo: c.tipo, g }) + "\n"); const t = (cuenta[c.serie] ||= { a: 0, b: 0, empate: 0 }); t[g]++;
  }
  console.log(JSON.stringify(cuenta));
})();
