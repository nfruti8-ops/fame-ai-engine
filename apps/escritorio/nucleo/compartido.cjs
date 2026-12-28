/** Lo que ya existe en el proyecto y se usa tal cual: el cifrado y las herramientas del agente. Al empaquetar se copian a `compartido/`. */
"use strict";
const fs = require("fs"), path = require("path"), junto = path.join(__dirname, "..", "compartido"), nube = path.join(__dirname, "..", "..", "nube");
const de = (corto, largo) => { const f = path.join(junto, corto); return require(fs.existsSync(f) ? f : path.join(nube, largo)); };
de("fame-api.cjs", "cliente/fame-api.cjs"); // deja puesto globalThis.Cifrado
module.exports = { Cifrado: globalThis.Cifrado, aWav: de("fame-api.cjs", "cliente/fame-api.cjs").aWav };
