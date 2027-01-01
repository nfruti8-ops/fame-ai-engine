// Corre la batería contra un modelo ya encendido (llama-server en 8099 y, si hay, buscador en 8098). Las respuestas son del modelo, sin arreglar.
//   node correr.cjs nuevo|RUTA_DEL_MOTOR_ANTERIOR salida.jsonl [general|intimo|todo] [1 de cada N] [desde]
// La carpeta del motor anterior debe traer su datos.js y su motor.js (git show <versión>:…).
"use strict";
const fs = require("fs"), path = require("path"), RAIZ = path.join(__dirname, "../.."), LLM = process.env.LLM || "http://127.0.0.1:8099", EMB = process.env.EMB || "http://127.0.0.1:8098";
const [, , cual, salida, serie = "todo", cada = 1, desde = 0] = process.argv, nuevo = cual === "nuevo", de = nuevo ? null : path.resolve(cual);
require(nuevo ? RAIZ + "/apps/nube/datos.js" : de + "/datos.js"); require(nuevo ? RAIZ + "/apps/android-prueba/www/motor.js" : de + "/motor.js");
const M = globalThis.Motor, P = nuevo ? require(RAIZ + "/apps/nube/platica.cjs") : null, C = require("./casos.cjs");
const llm = async (b) => { const r = await fetch(LLM + "/v1/chat/completions", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(b) }); if (!r.ok) throw new Error(r.status + (await r.text()).slice(0, 200)); return (await r.json()).choices[0].message.content; };
const cache = new Map(), vec = async (t) => { const f = [...new Set(t.filter((x) => !cache.has(x)))]; for (let i = 0; i < f.length; i += 32) { const l = f.slice(i, i + 32), r = await fetch(EMB + "/v1/embeddings", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ input: l }) }); if (!r.ok) return null; (await r.json()).data.forEach((d) => cache.set(l[d.index], d.embedding)); } return t.map((x) => cache.get(x)); };
const RELLENO = [["u", "buenos días"], ["c", "buenos días, apenas abrí un ojo"], ["u", "ya voy al trabajo"], ["c", "suerte con el tráfico"], ["u", "llegué temprano por fin"], ["c", "milagro"], ["u", "hay junta"], ["c", "qué flojera las juntas"], ["u", "ya salí de la junta"], ["c", "sobreviviste"], ["u", "voy a comer"], ["c", "provecho, qué hay"], ["u", "enchiladas"], ["c", "qué envidia"], ["u", "ya regresé"], ["c", "y sí llenan?"], ["u", "bastante"], ["c", "yo comí un sándwich triste"], ["u", "jaja"], ["c", "no te rías"], ["u", "ando con sueño"], ["c", "café, ya"], ["u", "ya me serví uno"], ["c", "bien"], ["u", "ya casi salgo"], ["c", "falta poquito"], ["u", "se me hizo eterno"], ["c", "los viernes son así"], ["u", "ya voy para la casa"], ["c", "con cuidado"], ["u", "ya llegué a la casa"], ["c", "por fin"], ["u", "me voy a bañar"], ["c", "va"], ["u", "listo"], ["c", "ya hueles a persona"]];
const hoy = new Date(); hoy.setUTCHours(1, 30, 0, 0); const AHORA = +hoy; // 7:30 de la noche en México
function chat(c) {
  const messages = [], pon = (l, fin, paso) => l.forEach(([r, text], i) => messages.push({ role: r === "u" ? "user" : "character", text, at: fin - (l.length - i) * paso }));
  if (c.tipo.includes("anoche")) { pon(c.anoche || [["u", "ya me voy a dormir"], ["c", "descansa"]], AHORA - (c.anoche ? 21 : 46) * 3600e3, 60e3); pon(RELLENO, AHORA - 1800e3, 15 * 60e3); }
  pon(c.antes || [], AHORA - 30e3, 40e3); messages.push({ role: "user", text: c.msg, at: AHORA });
  return { messages, memories: (c.notas || []).map((text, i) => ({ text, at: AHORA - (i + 3) * 864e5, stable: true, tipo: "dato" })), userName: "Leo", intimo: !!c.intimo, pausa: !!c.pausa };
}
(async () => {
  let l = [...(serie !== "intimo" ? C.general : []), ...(serie !== "general" ? C.intimo : [])].filter((_, i) => i % cada === +desde % cada)
    .filter((c) => (!process.env.DE || c.ch === process.env.DE) && (!process.env.TIPOS || new RegExp(process.env.TIPOS).test(c.tipo))); // DE=mia TIPOS='consent|crisis' corre solo esos
  const hechos = new Set(fs.existsSync(salida) ? fs.readFileSync(salida, "utf8").split("\n").filter(Boolean).map((x) => JSON.parse(x).id) : []);
  l = l.filter((c) => !hechos.has(c.id)).sort((a, b) => (a.ch + !!a.intimo).localeCompare(b.ch + !!b.intimo)); // misma ficha seguida: así el modelo no la vuelve a leer
  for (const c of l) {
    const ch = M.characters.find((x) => x.slug === c.ch), k = chat(c), t = Date.now(); let r;
    try { r = nuevo ? await P.reply(ch, k, { llm, vec }, AHORA) : await M.reply(ch, k, llm, AHORA); } catch (e) { r = { error: e.message, bubbles: [] }; }
    fs.appendFileSync(salida, JSON.stringify({ id: c.id, tipo: c.tipo, ch: c.ch, msg: c.msg, r: r.bubbles, ms: Date.now() - t, lee: r.lee, quiere: r.quiere, siento: r.siento, hago: r.hago, pausa: r.pausa, rechazos: r.rejected, error: r.error }) + "\n");
  }
  console.log("listo", l.length);
})();
