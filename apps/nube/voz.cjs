"use strict";
const net = require("node:net");

// El socket no se comparte con puerta. Una sola síntesis a la vez, fuera de la cola de texto; las demás esperan su turno.
let turno = Promise.resolve(), esperan = 0;
function sintetizar(p, señal = null) {
  if (esperan >= 4) return Promise.resolve(null);
  esperan++;
  const r = turno.then(() => (señal?.aborted ? null : una(p, señal))).finally(() => { esperan--; });
  turno = r.catch(() => {});
  return r;
}
const una = (p, señal) => new Promise((resolve) => {
  const s = net.connect(process.env.VOZ_SOCKET || "/voz/lia.sock");
  const partes = [];
  let n = 0;
  const cancelar = () => { s.destroy(); resolve(null); };
  señal?.addEventListener("abort", cancelar, { once: true });
  s.setTimeout(45000, cancelar); // la app decide cuánto espera: poco en una llamada, más en una nota de voz
  s.on("connect", () => s.write(JSON.stringify(p) + "\n"));
  s.on("error", cancelar);
  s.on("data", (b) => {
    n += b.length;
    if (n > 720000) cancelar();
    else partes.push(b);
  });
  s.on("end", () => resolve(n >= 4800 && !(n % 2) ? Buffer.concat(partes).toString("base64") : null));
  s.on("close", () => { señal?.removeEventListener("abort", cancelar); resolve(null); });
});
module.exports = { sintetizar };
