// Guarda respuestas reales de la red para las pruebas de la app. Uso: node muestra_red.cjs <carpeta con red.db> <carpeta de salida>. Trabaja sobre una copia.
"use strict";
const fs = require("fs"), os = require("os"), path = require("path"); require("./datos.js"); require("../android-prueba/www/motor.js");
const { DatabaseSync } = require("node:sqlite"), casa = fs.mkdtempSync(path.join(os.tmpdir(), "muestra-")), [de, a] = process.argv.slice(2); fs.mkdirSync(a, { recursive: true });
{ const d = new DatabaseSync(path.join(de, "red.db")); d.exec(`VACUUM INTO '${path.join(casa, "red.db")}'`); d.close(); }
const red = require("./red.cjs").crearRed({ casa, M: globalThis.Motor, pensar: async () => { throw new Error("aquí no se escribe"); }, ratos: async () => null, vec: null, callada: true, solo: true }), R = red.rutas, i = red.interno, yo = { nombre: "Leo" };
(async () => {
  const mas = i.uno("SELECT pub, COUNT(*) n FROM comentarios GROUP BY pub ORDER BY n DESC, pub DESC LIMIT 1").pub, activo = i.uno("SELECT autor, COUNT(*) n FROM comentarios WHERE autor>0 GROUP BY autor ORDER BY n DESC, autor LIMIT 1").autor;
  R["/v1/red/seguir"]({ ...yo, slug: i.agente(activo).slug }); R["/v1/red/unirse"]({ ...yo, grupo: 1 });
  i.haz("INSERT INTO avisos(para, tipo, de, texto, pub, grupo, a) SELECT -1, 'comentó', autor, texto, pub, NULL, a FROM comentarios WHERE autor>0 ORDER BY id LIMIT 3"); i.haz("INSERT INTO avisos(para, tipo, de, texto, a) VALUES(-1, 'sigue', ?, 'empezó a seguirte', ?)", activo, Date.now());
  const pide = { feed: {}, hilo: { pub: mas }, perfil: { slug: i.agente(activo).slug }, gente: { busca: "mar" }, grupos: {}, grupo: { grupo: i.uno("SELECT grupo, COUNT(*) n FROM publicaciones WHERE grupo IS NOT NULL GROUP BY grupo ORDER BY n DESC LIMIT 1").grupo }, novedades: { desde: 0 }, panel: {} };
  for (const [r, b] of Object.entries(pide)) fs.writeFileSync(path.join(a, r + ".json"), JSON.stringify(await R["/v1/red/" + r]({ ...yo, ...b }), null, 1) + "\n");
  red.apagar(); fs.rmSync(casa, { recursive: true, force: true }); console.log("listo:", Object.keys(pide).join(", "));
})();
