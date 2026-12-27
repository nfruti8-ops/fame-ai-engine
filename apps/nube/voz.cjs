"use strict";
const net = require("node:net");

// El socket no se comparte con puerta. Una sola síntesis a la vez, fuera de la cola de texto.
let ocupada = false;
async function sintetizar(p) {
  if (ocupada) return null;
  ocupada = true;
  try {
    return await new Promise((resolve) => {
      const s = net.connect(process.env.VOZ_SOCKET || "/voz/lia.sock");
      const partes = [];
      let n = 0;
      const cancelar = () => { s.destroy(); resolve(null); };
      s.setTimeout(18000, cancelar);
      s.on("connect", () => s.write(JSON.stringify(p) + "\n"));
      s.on("error", cancelar);
      s.on("data", (b) => {
        n += b.length;
        if (n > 720000) cancelar();
        else partes.push(b);
      });
      s.on("end", () => resolve(n >= 4800 && !(n % 2) ? Buffer.concat(partes).toString("base64") : null));
      s.on("close", () => resolve(null));
    });
  } finally { ocupada = false; }
}
module.exports = { sintetizar };
