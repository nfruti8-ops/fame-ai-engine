// La plática hablada, sin micrófono ni modelos: cuándo contesta, cómo parte lo que dice y qué pasa al interrumpirla.   node apps/escritorio/prueba_viva.cjs [carpeta con los modelos del oído y un audio .wav]
"use strict";
const { Oido, VENTANA, HZ, abrir } = require("./nucleo/oido.cjs"), { Viva, Habla, calla, eco } = require("./nucleo/viva.cjs"), espera = (ms = 5) => new Promise((f) => setTimeout(f, ms));
let bad = 0; const ok = (c, m, e = "") => { if (!c) bad++; console.log((c ? "ok  " : "FALLO  ") + m + (c || !e ? "" : "\n       " + e)); }, igual = (a, b, m) => ok(JSON.stringify(a) === JSON.stringify(b), m, JSON.stringify(a) + "\n       " + JSON.stringify(b));

/** Un oído de mentira: cada ventana trae en su primera muestra 0 (silencio) o el número de la palabra que se está diciendo. */
function oye(guion, palabras, opciones = {}) {
  const dijo = []; let t = 0; const o = new Oido({ detector: { oye: (v) => v[0] > 0 }, escribe: () => { const van = []; return { pon: (x) => { const k = x[0]; if (k > 0 && van.at(-1) !== palabras[k]) van.push(palabras[k]); }, va: () => van.join(" "), fin: () => van.join(" ") }; }, di: (x) => dijo.push({ t: +t.toFixed(1), ...x }), ...opciones });
  for (const [seg, k] of guion) { const n = Math.round((seg * HZ) / VENTANA); for (let i = 0; i < n; i++) { t += VENTANA / HZ; const v = new Float32Array(VENTANA); v[0] = k; o.pon(v.subarray(0, 300)); o.pon(v.subarray(300)); } } return dijo;
}
(async () => {
  { // el oído
    const P = ["", "hola", "qué", "hora", "es", "y", ""], a = oye([[1, 0], [0.4, 1], [0.3, 0], [0.5, 2], [0.3, 3], [1.5, 0]], P); igual(a.map((x) => Object.keys(x)[1]), ["voz", "parcial", "parcial", "parcial", "dijo"], "avisa cuando empiezas, va escribiendo y avisa cuando terminas"); ok(a.at(-1).dijo === "hola qué hora" && a.at(-1).t - 2.5 < 0.6, "una pausa corta no corta la frase, y contesta medio segundo después de callarte", JSON.stringify(a.at(-1)));
    const b = oye([[0.5, 1], [0.3, 5], [0.7, 0], [0.5, 3], [1.2, 0]], P).filter((x) => x.dijo); igual(b.map((x) => x.dijo), ["hola y hora"], "si te quedas en «y», espera a que sigas"); const c = oye([[0.5, 1], [0.3, 5], [2, 0]], P).filter((x) => x.dijo); ok(c.length === 1 && c[0].dijo === "hola y" && c[0].t > 2, "y si no sigues, no se queda esperando para siempre", JSON.stringify(c));
    igual(oye([[0.3, 0], [0.2, 6], [1, 0]], P).map((x) => Object.keys(x)[1]), ["voz", "nada"], "un ruido no es una frase"); ok(oye([[50, 1], [1, 0]], P).some((x) => x.dijo && x.t < 47), "algo que nunca se calla no se acumula sin fin"); igual(oye([[3, 0]], P), [], "en silencio no hace nada");
  }
  { // lo que cuenta como «cállate» y lo que es eco
    for (const t of ["Para", "para ya", "Espera un momento", "¡Cállate!", "ya", "Bueno ya estuvo", "no, espera", "Detente por favor"]) ok(calla(t), `«${t}» la calla`); for (const t of ["Para mañana necesito harina", "espera a que llegue el correo y me avisas", "ya terminé la lista", "deja la tarea para el lunes", "hola", "para qué sirve esto"]) ok(!calla(t), `«${t}» sí es algo que contestar`);
    ok(eco("el horno cuesta dieciocho mil", " El horno cuesta dieciocho mil pesos.") && !eco("cuánto cuesta el otro horno chico", "El horno cuesta dieciocho mil pesos.") && !eco("sí", "sí claro"), "distingue su propia voz saliendo por la bocina");
  }
  { // por frases
    const dijo = [], h = new Habla(async (f) => { dijo.push(f); await espera(2); }, () => dijo.push("FIN")); h.va("Cla"); h.va("Claro que sí. Mañ"); igual(dijo, ["Claro que sí."], "la primera frase sale en cuanto está completa"); h.va("Claro que sí. Mañana cuesta $1,250.50 y ya"); ok(dijo.length === 1, "un punto dentro de un número no corta"); h.cierra("Claro que sí. Mañana cuesta $1,250.50 y ya."); await espera(20); igual(dijo, ["Claro que sí.", "Mañana cuesta $1,250.50 y ya.", "FIN"], "lo demás sigue en orden y avisa al acabar");
    const d2 = [], k = new Habla(async (f, s) => { d2.push(f); await espera(10); if (s.aborted) throw new Error("corte"); }, () => d2.push("FIN")); const larga = "Esta es una frase larga que ya no se junta con la que sigue porque pasa de sesenta letras."; k.va(larga + " " + larga + " "); k.para(); await espera(30); igual(d2, [larga], "al pararla no dice lo que faltaba"); ok(!d2.includes("FIN"), "ni avisa que acabó");
  }
  /** Una plática completa con todo de mentira. */
  const arma = (o = {}) => {
    const hizo = [], est = []; let alOir, v; v = new Viva({ oido: { abre: async (f) => { alOir = f; if (o.sinOido) throw new Error("Falta el oído."); }, cierra: () => hizo.push("cierra") }, enviar: (t) => hizo.push("envía " + t), detener: () => hizo.push("detiene"), decir: async (f, s) => { hizo.push("dice " + f); await espera(3); if (s.aborted) throw new Error("corte"); }, callar: () => hizo.push("calla"), baja: (si) => hizo.push(si ? "baja" : "sube"), empieza: () => hizo.push("empieza"), acaba: () => hizo.push("acaba"), avisa: (e) => { if (est.at(-1) !== e.como) est.push(e.como); } });
    return { v, hizo, est, oye: (...l) => l.forEach((x) => alOir(x)) };
  };
  {
    const { v, hizo, est, oye } = arma(); await v.prende(); oye({ voz: true }, { parcial: "qué hora" }, { dijo: "qué hora es" }); v.escribe("Son las"); v.escribe("Son las tres. Ya casi"); await espera(2); v.termina("Son las tres. Ya casi sales."); await espera(20); igual(hizo, ["envía qué hora es", "empieza", "dice Son las tres.", "dice Ya casi sales.", "acaba"], "oye, pregunta y contesta por frases"); v.callo(); igual(est, ["prepara", "escucha", "oye", "piensa", "habla", "escucha"], "y al terminar de sonar vuelve a escuchar");
  }
  {
    const { v, hizo, est, oye } = arma(); await v.prende(); oye({ dijo: "cuéntame del horno" }); v.escribe("Primero lo primero. Luego lo demás. Y"); await espera(1); oye({ voz: true }); ok(hizo.includes("baja") && !hizo.includes("calla"), "si oye algo mientras habla, primero baja la voz"); oye({ nada: true }); ok(hizo.at(-1) === "sube" && est.at(-1) === "habla", "si era un ruido, sigue");
    oye({ voz: true }, { parcial: "oye mejor el chico" }); ok(hizo.includes("calla") && hizo.includes("detiene") && est.at(-1) === "oye", "si son palabras, se calla y deja de escribir"); oye({ dijo: "oye mejor el chico" }); await espera(10); ok(hizo.at(-1) === "envía oye mejor el chico" && est.at(-1) === "piensa", "y contesta a lo nuevo"); const n = hizo.length; v.termina(""); v.apaga(); ok(hizo.slice(n).includes("cierra") && est.at(-1) === "apagada", "al colgar se cierra el micrófono");
  }
  {
    const { v, hizo, est, oye } = arma(); await v.prende(); oye({ dijo: "busca hornos" }); v.usa("buscar"); v.usa("leer_pagina"); v.usa("calcular"); await espera(10); igual(hizo.filter((x) => x.startsWith("dice")), ["dice Déjame buscarlo."], "mientras busca lo dice, una sola vez"); v.termina("El más barato cuesta 17,320 pesos."); await espera(10); oye({ voz: true }, { dijo: "el más barato cuesta" }); ok(!hizo.some((x) => x.startsWith("envía el más")), "no se contesta a sí misma"); v.callo(); oye({ dijo: "para" }); ok(!hizo.includes("envía para") && est.at(-1) === "escucha", "«para» no se manda como pregunta");
    oye({ dijo: "borra la lista" }); v.corto("Necesito tu permiso en la pantalla."); await espera(10); ok(hizo.includes("dice Necesito tu permiso en la pantalla."), "si necesita permiso lo dice"); v.silencio(true); const n = hizo.length; oye({ voz: true }, { dijo: "secreto" }); ok(hizo.length === n, "con el micrófono en silencio no hace caso a nada"); v.apaga(); v.escribe("Hola. "); v.termina("Hola."); ok(hizo.length === n + 1 || hizo.at(-1) === "cierra" || hizo.at(-1) === "calla", "apagada ya no habla", hizo.slice(n).join());
  }
  { const { v, est } = arma({ sinOido: true }); let e = ""; await v.prende().catch((x) => (e = x.message)); ok(e === "Falta el oído." && est.at(-1) === "apagada" && v.e.falla === e, "si el oído no abre, lo dice y queda apagada"); }
  const [carpeta, wav] = process.argv.slice(2); if (carpeta) {
    const s = require(require("path").resolve(carpeta, "node_modules/sherpa-onnx-node")), w = s.readWave(wav), r = w.sampleRate / HZ, n = Math.floor(w.samples.length / r), m = new Float32Array(n + 3 * HZ); for (let i = 0; i < n; i++) { const p = i * r, a = Math.floor(p); m[i + HZ] = w.samples[a] + ((w.samples[a + 1] || 0) - w.samples[a]) * (p - a); }
    let ya = 0, peor = 0; const l = [], o = abrir(require("path").resolve(carpeta), (x) => l.push({ ...x, t: ya / HZ })), t0 = Date.now(); for (let i = 0; i < m.length; i += 1600) { ya = i + 1600; const a = Date.now(); o.pon(m.slice(i, i + 1600)); peor = Math.max(peor, Date.now() - a); }
    const f = l.find((x) => x.dijo); ok(f && f.dijo.split(" ").length > 4, `el oído de verdad escribe: «${f?.dijo}»`); ok(peor < 100, `y va al paso: el peor pedazo de 100 ms tardó ${peor} ms; ${((Date.now() - t0) / 1000 / (m.length / HZ)).toFixed(3)} veces el tiempo real`); ok(f.t - (n / HZ + 1) < 0.8, `terminó ${(f.t - n / HZ - 1).toFixed(2)} s después de callarse`);
  }
  console.log(bad ? bad + " fallos" : "todo bien"); process.exit(bad ? 1 : 0);
})();
