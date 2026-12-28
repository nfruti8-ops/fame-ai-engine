// El oído corre en su propio proceso: si un modelo se atora, la ventana sigue. Recibe { carpeta } una vez y después pedazos de sonido; contesta lo que oye.
"use strict";
const { abrir } = require("./nucleo/oido.cjs"), puerto = process.parentPort, di = (x) => (puerto ? puerto.postMessage(x) : process.send(x)); let o = null;
const llega = (m) => { try { if (m.carpeta) { const t = Date.now(); o = abrir(m.carpeta, di); di({ listo: true, tardo: Date.now() - t }); } else if (m.olvida) o?.olvida(); else if (m.termina) { o?.termina(); di({ termino: true }); } else o?.pon(new Float32Array(m.buffer ?? m, m.byteOffset || 0, m.byteLength ? m.byteLength / 4 : undefined)); } catch (e) { di({ falla: e.message }); } };
if (puerto) puerto.on("message", (e) => llega(e.data)); else process.on("message", llega);
