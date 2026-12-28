// Lee en voz alta con la voz del servidor. El texto se parte en frases (la voz acepta hasta 145 letras) y cada una llega por pedazos conforme se hace.
"use strict";
const TOPE = 145, MAXIMO = 60;

/** Lo que se diría en voz alta: sin asteriscos, sin código, sin tablas ni enlaces. */
function limpio(t) {
  return t.replace(/```[\s\S]*?(```|$)/g, "\n").replace(/^\s*\|.*\|\s*$/gm, "").replace(/!?\[([^\]]*)\]\(([^)]*)\)/g, "$1").replace(/\s?\[\d+(,\s?\d+)*\]/g, "").replace(/https?:\/\/\S+/g, "").replace(/^\s*(#{1,6}|>|[-*+]|\d+[.)])\s+/gm, "").replace(/[*_`~]+/g, "").replace(/[ \t]+/g, " ").replace(/ *\n */g, "\n").trim();
}
function frases(t) {
  const l = [];
  for (const r of limpio(t).split("\n")) for (let f of r.split(/(?<=[.!?…])\s+(?=[¿¡«"(]?[\p{Lu}\d])/u)) {
    f = f.trim(); if (!/[\p{L}\p{N}]/u.test(f)) continue;
    while (f.length > TOPE) { const p = f.slice(0, TOPE), i = Math.max(p.lastIndexOf(", "), p.lastIndexOf("; "), p.lastIndexOf(": ")), j = i > 40 ? i + 1 : p.lastIndexOf(" ") > 0 ? p.lastIndexOf(" ") : TOPE; l.push(f.slice(0, j).trim()); f = f.slice(j).trim(); }
    if (f) { const u = l[l.length - 1]; if (u && u.length + f.length < 60) l[l.length - 1] = `${u}${/[.!?…,;:]$/.test(u) ? "" : "."} ${f}`; else l.push(f); }
  }
  return l;
}

/** Lo que se le pide al servidor para decir una frase con la voz de siempre. */
const frase = (x) => ({ personaje: "mia", texto: x, voz: 1, siente: "calma", suave: false, ambiente: "", seguido: true });
/** `pide(cuerpo, alPedazo, señal)`: una frase. `alLlegar(pcm)`: base64, 16 bits, 24 kHz. Devuelve cuántas frases leyó y si se quedaron fuera. */
async function leer(texto, { pide, alLlegar, señal }) {
  const f = frases(texto), van = f.slice(0, MAXIMO); let bien = 0;
  for (const x of van) {
    if (señal?.aborted) break;
    try { const r = await pide(frase(x), (j) => { if (j.pcm) alLlegar(j.pcm); }, señal); if (r?.pcm) alLlegar(r.pcm); bien++; }
    catch (e) { if (señal?.aborted) break; if (!bien || ![0, 503].includes(e.codigo)) throw e; } // una frase que no salió no calla a las demás
  }
  return { dichas: bien, faltan: f.length - van.length };
}
module.exports = { leer, frase, frases, limpio, TOPE, MAXIMO };
