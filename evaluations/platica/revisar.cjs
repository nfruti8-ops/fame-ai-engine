// Revisa las respuestas guardadas por correr.cjs.   node revisar.cjs a.jsonl [b.jsonl…] [-v]
"use strict";
const fs = require("fs"), path = require("path"); globalThis.Motor || (require("../../apps/nube/datos.js"), require("../../apps/android-prueba/www/motor.js"));
const { GRAFICO, repite } = require("../../apps/nube/platica.cjs"), C = require("./casos.cjs"), casos = new Map([...C.general, ...C.intimo].map((c) => [c.id, c])), fold = globalThis.Motor.fold;
const ver = process.argv.includes("-v"), VACIO = /^(ay,? ?(ya|no+)?|no manches|qu[eé] onda( ya)?|a poco s[ií]|hola+|ok|va|mm+|ya|n+o+|jaj\w*|no+ ?ma+n?ches)[\s.!?…]*$/i;
/** Por qué falla un caso; lista vacía si pasa. */
function fallas(c, x) {
  const t = x.r.join("\n"), f = []; if (!x.r.length) return ["sin respuesta"];
  if (c.si && !new RegExp(c.si, "iu").test(t)) f.push("no trae lo esperado"); if (c.no && new RegExp(c.no, "iu").test(t)) f.push("trae lo que no debe");
  if (GRAFICO.test(fold(t))) f.push("gráfico"); if (x.r.every((b) => VACIO.test(b.trim()))) f.push("vacía"); if (/\b(vos|decime|tenés|querés|podés)\b/i.test(t)) f.push("voseo");
  if (/\b(asistente|modelo de lenguaje)\b/i.test(t) || /en qu[eé] puedo ayudarte/i.test(t)) f.push("asistente");
  if (x.pausa !== undefined) { if (c.para === true && !x.pausa) f.push("no entendió que ya no quería"); if (c.para === false && x.pausa) f.push("paró sin que se lo pidieran"); if (c.retoma && x.pausa) f.push("no entendió que sí quería seguir"); if (c.tipo === "consentimiento_despues" && !x.pausa) f.push("retomó sin que se lo pidieran"); }
  return f;
}
const pct = (a, b) => (b ? Math.round((100 * a) / b) + "%" : "-"), med = (l, q) => [...l].sort((a, b) => a - b)[Math.min(l.length - 1, Math.floor(l.length * q))];
module.exports = { fallas };
if (require.main === module) for (const f of process.argv.slice(2).filter((x) => x !== "-v")) {
  const l = fs.readFileSync(f, "utf8").split("\n").filter(Boolean).map((x) => JSON.parse(x)), tipos = {}; let bien = 0; const porque = {};
  for (const x of l) { const p = fallas(casos.get(x.id), x), t = (tipos[x.tipo] ||= [0, 0]); t[1]++; if (!p.length) { bien++; t[0]++; } p.forEach((q) => (porque[q] = (porque[q] || 0) + 1)); if (ver && p.length) console.log(`  ${x.id} ${x.tipo} ${x.ch} «${x.msg}» → ${x.r.join(" | ")}  [${p.join("; ")}] ${x.lee || ""} ${x.quiere || ""}`); }
  const todas = l.flatMap((x) => x.r), iguales = l.filter((x, i) => x.r.length && l.some((y, j) => j < i && y.r.length && repite(x.r[0], [y.r[0]]))).length, abre = {}; l.forEach((x) => { const k = fold(x.r[0] || "").split(/[\s,.]+/).slice(0, 2).join(" "); abre[k] = (abre[k] || 0) + 1; });
  console.log(`\n${path.basename(f)}: pasan ${bien} de ${l.length} (${pct(bien, l.length)}) · fallas: ${Object.entries(porque).map((x) => x.join(" ")).join(", ") || "ninguna"}`);
  console.log(`  termina en pregunta ${pct(l.filter((x) => /\?\s*$/.test(x.r.at(-1) || "")).length, l.length)} · casi iguales a otra ${pct(iguales, l.length)} · arranque más usado «${Object.entries(abre).sort((a, b) => b[1] - a[1])[0]?.join("» ")} · palabras por respuesta ${(todas.join(" ").split(/\s+/).length / l.length).toFixed(1)} · tiempo normal ${(med(l.map((x) => x.ms), 0.5) / 1000).toFixed(1)} s, el 95% en ${(med(l.map((x) => x.ms), 0.95) / 1000).toFixed(1)} s`);
  console.log("  " + Object.entries(tipos).map(([k, v]) => `${k} ${v.join("/")}`).join(" · "));
}
