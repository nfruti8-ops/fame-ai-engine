"use strict";
// Cambia la clave del modo íntimo:  node apps/nube/cambiar_clave.cjs   (la pide sin mostrarla y guarda solo su huella)
const crypto = require("crypto"), fs = require("fs"), path = require("path");
const P = { N: 2 ** 17, r: 8, p: 12 }, T = process.stdin.isTTY;
if (T) process.stdin.setRawMode(true);
process.stdout.write("Clave nueva (8 letras o más): ");
let s = "", ya = false;
const listo = () => {
  if (ya) return; ya = true;
  if (T) process.stdin.setRawMode(false);
  process.stdin.pause();
  const c = s.trim().toUpperCase();
  if (c.length < 8 || c.length > 60) { console.log("\nDebe tener entre 8 y 60 letras. No cambié nada."); process.exitCode = 1; return; }
  const sal = crypto.randomBytes(16), huella = crypto.scryptSync(c, sal, 32, { ...P, maxmem: 256 * P.N * P.r });
  fs.writeFileSync(path.join(process.env.DESTINO || __dirname, "acceso.json"), JSON.stringify({ ...P, sal: sal.toString("base64"), huella: huella.toString("base64") }) + "\n");
  console.log("\nListo. Reinicia el servidor y escribe la clave nueva en la app.");
};
process.stdin.setEncoding("utf8").on("data", (d) => {
  for (const x of d) {
    if (x === "\u0003") process.exit(1);
    if (x === "\r" || x === "\n") return listo();
    if (x === "\u007f" || x === "\b") s = s.slice(0, -1); else s += x;
  }
}).on("end", () => { listo(); });
