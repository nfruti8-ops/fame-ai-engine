// Llaves para que otra app use la IA. Las crea y las borra el dueño desde su teléfono.
// La llave completa se muestra una sola vez; aquí queda su huella, qué puede hacer y cuántas veces se usó. Nunca lo que pidió.
"use strict";
const fs = require("fs"), path = require("path"), crypto = require("crypto");
/** La de una laptop usa el agente, la voz y la cámara, y nada más: no entra por /v1/api. Cuenta cada paso, por eso su límite es otro. */
const LAPTOP = "laptop", TOPE_LAPTOP = 3000;
const TOPES = [50, 200, 1000], CUANTAS = 10, LLAVE = /^fame_[A-Za-z0-9_-]{43}$/;
const huella = (l) => crypto.createHash("sha256").update(l).digest("hex"), dia = (t) => new Date(t).toISOString().slice(0, 10);
class Mal extends Error { constructor(code, text) { super(text); this.code = code; } }

function crear(casa, posibles, ahora = Date.now, faltan = []) {
  const donde = casa && path.join(casa, "llaves.json"); let l = [];
  if (donde) try { l = JSON.parse(fs.readFileSync(donde, "utf8")); } catch (e) { if (e.code !== "ENOENT") throw e; }
  const guardar = () => { if (!donde) return; fs.writeFileSync(donde + ".nuevo", JSON.stringify(l), { mode: 0o600 }); fs.renameSync(donde + ".nuevo", donde); };
  const hoy = (k) => (k.dia === dia(ahora()) ? k.hoy : 0);
  const publico = (k) => ({ id: k.id, nombre: k.nombre, puede: k.puede, tope: k.tope, creada: k.creada, ultima: k.ultima, usos: k.usos, hoy: hoy(k) });
  return {
    ver: () => ({ llaves: l.map(publico), comandos: posibles, faltan, topes: TOPES }),
    nueva({ nombre, puede, tope }) {
      nombre = typeof nombre === "string" ? nombre.replace(/\s+/g, " ").trim() : "";
      if (!nombre || nombre.length > 40) throw new Mal(400, "Ponle un nombre de hasta 40 letras.");
      const laptop = Array.isArray(puede) && puede.length === 1 && puede[0] === LAPTOP; if (laptop) tope = TOPE_LAPTOP;
      if (!laptop) if (!Array.isArray(puede) || !puede.length || puede.length > posibles.length || !puede.every((c) => posibles.includes(c))) throw new Mal(400, "Elige qué puede hacer.");
      if (!laptop && !TOPES.includes(tope)) throw new Mal(400, "Elige un límite al día.");
      if (l.length >= CUANTAS) throw new Mal(409, `Ya tienes ${CUANTAS} llaves. Borra una para crear otra.`);
      const llave = "fame_" + crypto.randomBytes(32).toString("base64url"), k = { id: crypto.randomBytes(6).toString("hex"), h: huella(llave), nombre, puede: [...new Set(puede)], tope, creada: ahora(), ultima: 0, usos: 0, dia: "", hoy: 0 };
      l.push(k); guardar(); return { llave, ...publico(k) };
    },
    borrar(id) { const n = l.length; l = l.filter((k) => k.id !== id); if (l.length === n) throw new Mal(404, "Esa llave ya no existe."); guardar(); return {}; },
    /** De quién es. Una llave borrada deja de servir al momento. */
    de(llave) {
      const h = typeof llave === "string" && LLAVE.test(llave) ? Buffer.from(huella(llave)) : null, k = h && l.find((x) => crypto.timingSafeEqual(Buffer.from(x.h), h));
      if (!k) throw new Mal(401, "Esa llave no existe o ya se borró."); return k;
    },
    /** Antes de usar el modelo: ¿puede hacer esto y le queda para hoy? */
    permiso(k, comando, gasta = true) {
      if (!k.puede.includes(comando)) throw new Mal(403, `Esta llave no tiene permiso para «${comando}».`);
      if (gasta && hoy(k) >= k.tope) throw new Mal(429, `Esta llave llegó a su límite de ${k.tope} al día.`);
    },
    sigue: (k) => l.includes(k),
    anotar(k) { k.hoy = hoy(k) + 1; k.dia = dia(ahora()); k.usos++; k.ultima = ahora(); guardar(); },
  };
}
module.exports = { crear, TOPES, CUANTAS, LAPTOP, TOPE_LAPTOP };
