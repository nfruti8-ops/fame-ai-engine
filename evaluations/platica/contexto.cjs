// ¿Cabe el peor chat posible? Cuenta tokens con el modelo encendido.  node contexto.cjs [tope]
"use strict";
require("../../apps/nube/datos.js"); require("../../apps/android-prueba/www/motor.js"); const M = globalThis.Motor, P = require("../../apps/nube/platica.cjs"), LLM = process.env.LLM || "http://127.0.0.1:8099", TOPE = +process.argv[2] || 8192;
const post = async (p, b) => (await fetch(LLM + p, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(b) })).json(), H = 3600e3, now = Date.now(), largo = (n, s = 0) => "ñandú exámenes güey chilaquiles ".repeat(60).slice(s, s + n);
(async () => {
  let peor = 0;
  for (const ch of M.characters) for (const vale of ["anoche", "mío", "x"]) {
    const messages = Array.from({ length: 400 }, (_, i) => ({ role: i % 2 ? "character" : "user", text: largo(1200, i % 30), at: now - (400 - i) * 0.12 * H, visto: "" })); messages.push(...Array.from({ length: 3 }, (_, i) => ({ role: "user", text: `${vale === "anoche" ? "te acuerdas de anoche " : vale === "mío" ? "te acuerdas de mi perro? " : ""}${largo(1150, i)}`, at: now, visto: largo(1400) })));
    const memories = [...Array.from({ length: 200 }, (_, i) => ({ text: largo(290, i % 25), at: now - i * H, stable: true, tipo: "dato" })), ...Array.from({ length: 5 }, () => ({ text: largo(300), at: now, tipo: "resumen" }))];
    const c = await P.arma(ch, { messages, memories, userName: largo(40), intimo: true, siente: { e: "atracción", a: now }, evitar: Array(8).fill(largo(40)), trato: { coqueteo: 2, romance: 2, sensual: 2, lenguaje: 2 }, animo: { carino: 2, celos: 2, alegria: 2 }, tarea: "que investigues algo" }, now);
    const { prompt } = await post("/apply-template", { messages: c.messages, chat_template_kwargs: { enable_thinking: false } }), n = (await post("/tokenize", { content: prompt })).tokens.length + 320 + 60; peor = Math.max(peor, n); console.log(ch.slug, vale, n, "de", TOPE, c.intimate ? "íntimo" : "");
  }
  process.exit(peor > TOPE ? 1 : 0);
})();
