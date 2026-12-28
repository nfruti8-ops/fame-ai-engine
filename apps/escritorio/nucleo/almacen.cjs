// Lo que la app guarda en esta computadora: el cuaderno del agente y una plática por archivo. Se escribe completo aparte y luego se cambia, para que un apagón no deje nada a medias.
"use strict";
const fs = require("fs"), path = require("path");
const ID = /^[0-9a-f-]{8,36}$/;
function escribe(f, texto) {
  const t = f + ".nuevo"; fs.writeFileSync(t, texto); try { fs.copyFileSync(f, f + ".antes"); } catch { /* es la primera vez */ }
  for (let i = 0; ; i++) try { return fs.renameSync(t, f); } catch (e) { if (i > 8 || !/EPERM|EBUSY|EACCES/.test(e.code)) throw e; Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, 15 * (i + 1)); } // en Windows el antivirus puede tenerlo abierto un instante
}
/** Si el archivo se dañó, sirve el de antes. */
function lee(f) { for (const x of [f, f + ".antes"]) try { const o = JSON.parse(fs.readFileSync(x, "utf8")); if (o && typeof o === "object") return o; } catch { /* el siguiente */ } return null; }
function crear(casa) {
  const P = path.join(casa, "platicas"); fs.mkdirSync(P, { recursive: true }); const de = (id) => { if (!ID.test(id)) throw new Error("clave no válida"); return path.join(P, id + ".json"); };
  return {
    casa, leer: (n) => lee(path.join(casa, n + ".json")), guardar: (n, o) => escribe(path.join(casa, n + ".json"), JSON.stringify(o)),
    platica: (id) => (ID.test(id || "") ? lee(de(id)) : null), guardarPlatica: (p) => escribe(de(p.id), JSON.stringify(p)), borrarPlatica: (id) => { for (const x of [de(id), de(id) + ".antes"]) try { fs.unlinkSync(x); } catch { /* ya no estaba */ } },
  };
}
module.exports = { crear, escribe, lee };
