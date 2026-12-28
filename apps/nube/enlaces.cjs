// Conectar la laptop sin copiar llaves: la laptop enseña un código corto y el dueño lo escribe en su teléfono, donde ya entró.
// El código solo sirve para que él diga «sí, es mi laptop». La llave se entrega una vez, y solo a quien pidió ese código (tiene el secreto).
"use strict";
const crypto = require("crypto");
const LETRAS = "23456789ABCDEFGHJKMNPQRSTUVWXYZ", LARGO = 8, DURA = 10 * 60000, CUANTOS = 40; // sin 0, O, 1, I ni L: se confunden
class Mal extends Error { constructor(code, text) { super(text); this.code = code; } }
const huella = (s) => crypto.createHash("sha256").update(s).digest("hex"), SECRETO = /^[A-Za-z0-9_-]{43}$/;
const limpio = (c) => (typeof c === "string" && c.length < 40 ? c.toUpperCase().replace(/[^0-9A-Z]/g, "") : "");

/** Vive en la memoria: si el servidor se reinicia, la laptop pide otro código. */
function crear(ahora = Date.now) {
  const van = new Map(); // huella del secreto → { codigo, nombre, hasta, llave }
  const barre = () => { for (const [h, v] of van) if (v.hasta <= ahora()) van.delete(h); };
  const de = (secreto) => { barre(); return typeof secreto === "string" && SECRETO.test(secreto) ? van.get(huella(secreto)) : null; };
  return {
    /** La laptop. Pedir otra vez con el mismo secreto cambia el código. */
    pedir({ secreto, nombre }) {
      if (typeof secreto !== "string" || !SECRETO.test(secreto)) throw new Mal(400, "petición no válida");
      nombre = typeof nombre === "string" ? nombre.replace(/[\p{C}\s]+/gu, " ").trim().slice(0, 40) : ""; barre(); const h = huella(secreto);
      if (!van.has(h) && van.size >= CUANTOS) throw new Mal(429, "Hay muchas computadoras pidiendo código. Intenta en unos minutos.");
      let codigo; do codigo = Array.from({ length: LARGO }, () => LETRAS[crypto.randomInt(LETRAS.length)]).join(""); while ([...van.values()].some((v) => v.codigo === codigo));
      van.set(h, { codigo, nombre: nombre || "Mi laptop", hasta: ahora() + DURA, llave: null }); return { codigo, dura: DURA };
    },
    /** La laptop pregunta si ya la aceptaron. La llave sale una sola vez. */
    esperar({ secreto }) {
      const v = de(secreto); if (!v) throw new Mal(410, "Ese código ya venció. Pide otro."); if (!v.llave) return { falta: true };
      van.delete(huella(secreto)); return { llave: v.llave };
    },
    /** El dueño, desde su teléfono: primero ve de qué computadora es y después acepta. */
    mirar(codigo) { barre(); const c = limpio(codigo), v = c.length === LARGO && [...van.values()].find((x) => x.codigo === c && !x.llave); if (!v) throw new Mal(404, "Ese código no existe o ya venció. Revisa el que sale en tu laptop."); return v; },
    aceptar(codigo, hacer) { const v = this.mirar(codigo), k = hacer(v.nombre); v.llave = k.llave; v.hasta = Math.max(v.hasta, ahora() + 2 * 60000); return { id: k.id, nombre: k.nombre }; },
  };
}
module.exports = { crear, LETRAS, LARGO, DURA, CUANTOS };
