"use strict";
const net = require("node:net");

// El socket no se comparte con puerta. Una sola síntesis a la vez, fuera de la cola de texto; las demás esperan su turno.
let turno = Promise.resolve(), esperan = 0;
/** El audio completo en base64, o null si no salió. Con `alPedazo`, cada parte se entrega en cuanto está hecha y al final solo dice si hubo algo. */
function sintetizar(p, señal = null, alPedazo = null) {
  if (esperan >= 4) return Promise.resolve(null);
  esperan++;
  const r = turno.then(() => (señal?.aborted ? null : una(p, señal, alPedazo))).finally(() => { esperan--; });
  turno = r.catch(() => {});
  return r;
}
const una = (p, señal, alPedazo) => new Promise((resolve) => {
  const s = net.connect(process.env.VOZ_SOCKET || "/voz/lia.sock");
  const partes = [];
  let n = 0, falta = Buffer.alloc(0);
  const cancelar = () => { s.destroy(); resolve(alPedazo && n && !señal?.aborted ? true : null); }; // lo que ya se oyó no se repite
  señal?.addEventListener("abort", cancelar, { once: true });
  s.setTimeout(45000, cancelar); // la app decide cuánto espera: poco en una llamada, más en una nota de voz
  s.on("connect", () => s.write(JSON.stringify(alPedazo ? { ...p, seguido: true } : p) + "\n"));
  s.on("error", cancelar);
  s.on("data", (b) => {
    if (!alPedazo) { n += b.length; if (n > 720000) cancelar(); else partes.push(b); return; }
    falta = Buffer.concat([falta, b]); // cuatro bytes dicen cuánto mide cada pedazo; el que mide 0 es el final
    while (falta.length >= 4) {
      const m = falta.readUInt32LE(0);
      if (m % 2 || n + m > 720000) return cancelar();
      if (falta.length < 4 + m) return;
      if (m) { n += m; alPedazo(falta.subarray(4, 4 + m).toString("base64")); }
      falta = falta.subarray(4 + m);
    }
  });
  s.on("end", () => (alPedazo ? cancelar() : resolve(n >= 4800 && !(n % 2) ? Buffer.concat(partes).toString("base64") : null)));
  s.on("close", () => { señal?.removeEventListener("abort", cancelar); resolve(null); });
});
module.exports = { sintetizar };
