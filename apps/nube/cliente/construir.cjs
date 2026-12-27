// Junta el cifrado y el cliente en un solo archivo.   node apps/nube/cliente/construir.cjs   (con --revisa solo comprueba que esté al día)
"use strict";
const fs = require("fs"), path = require("path"), W = path.join(__dirname, "../../android-prueba/www"), lee = (f) => fs.readFileSync(f, "utf8").trim();
const t = `// FAME para otras apps. Generado por apps/nube/cliente/construir.cjs: no se edita a mano. Cómo se usa: docs/LLAVES.md
// Funciona en Node 20 o más reciente, sin instalar nada. No lleva llaves ni direcciones: todo viene en tu código de conexión.
// En una página web el código quedaría a la vista de cualquiera: úsalo desde un servidor.
${lee(W + "/pq.js")}
${lee(W + "/cifrado.js")}
(function () {
const Cifrado = globalThis.Cifrado;
${lee(path.join(__dirname, "fuente.js"))}
})();
`, a = path.join(__dirname, "fame-api.cjs");
if (process.argv[2] === "--revisa") { const si = fs.existsSync(a) && fs.readFileSync(a, "utf8") === t; console.log(si ? "al día" : "hay que volver a generarlo"); process.exit(si ? 0 : 1); }
fs.writeFileSync(a, t); console.log("listo:", Math.round(t.length / 1024), "KB");
