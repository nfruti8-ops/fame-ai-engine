// Los archivos de cada proyecto, en la carpeta ORIGEN de tus documentos. De ahí no sale. Lo que se borra o se reemplaza pasa a la papelera.
"use strict";
const fs = require("fs"), path = require("path"), { liso } = require("./fechas.cjs");
const TOPE = 200000, MUCHOS = 200, EN_PAPELERA = 60;
const DE_TEXTO = new Set("txt md csv json js mjs ts html css xml svg py lua luau java kt sql sh yml yaml ini log tsv srt".split(" "));
/** Nombres que Windows no deja usar, con cualquier terminación. */
const DE_WINDOWS = /^(con|prn|aux|nul|com\d|lpt\d)(\..*)?$/i;

/** Un nombre sin carpetas ni rarezas. Sin terminación conocida queda como .txt. null si no sirve. */
function limpio(n) {
  const x = String(n).trim().replace(/^[«»"']+|[«»"']+$/g, "").replace(/\\/g, "/").split("/").pop().replace(/[^\p{L}\p{N}._ -]/gu, "").replace(/\s+/g, " ").replace(/^[ .]+|[ .]+$/g, "").slice(0, 80);
  if (!/[\p{L}\p{N}]/u.test(x) || DE_WINDOWS.test(x)) return null; return x.includes(".") && DE_TEXTO.has(x.split(".").pop().toLowerCase()) ? x : x.slice(0, 76) + ".txt";
}
/** El nombre de la carpeta de un proyecto, que se pueda leer en el explorador. */
const carpetaDe = (p) => (p ? `${p.nombre.replace(/[<>:"/\\|?*\x00-\x1f]/g, " ").replace(/\s+/g, " ").replace(/[ .]+$/, "").trim().slice(0, 50) || "Proyecto"} (${p.id.slice(0, 4)})` : "General");

/** `raiz`: la carpeta de tus documentos. `papelera`: la de la app. `de(id)`: el proyecto. */
function crear(raiz, papelera, de) {
  /** Su carpeta se reconoce por la clave del final: si le cambian el nombre al proyecto, sigue siendo la misma. */
  const donde = (id) => { const p = id ? de(id) : null; if (id && !p) throw new Error("ese proyecto ya no existe"); let l = []; try { l = p ? fs.readdirSync(raiz) : []; } catch { /* todavía no existe */ } return path.join(raiz, (p && l.find((x) => x.endsWith(`(${p.id.slice(0, 4)})`))) || carpetaDe(p)); };
  const lee = (f) => fs.readFileSync(f, "utf8");
  /** Solo archivos de verdad: un acceso directo o un enlace podría llevar a otra carpeta. */
  function lista(id) { let l; try { l = fs.readdirSync(donde(id), { withFileTypes: true }); } catch { return []; } return l.filter((x) => x.isFile() && !x.name.startsWith(".") && !x.name.startsWith("~$")).map((x) => { const ruta = path.join(donde(id), x.name), s = fs.statSync(ruta); return { nombre: x.name, ruta, letras: s.size, a: s.mtimeMs, texto: DE_TEXTO.has(x.name.split(".").pop().toLowerCase()) }; }).sort((a, b) => b.a - a.a); }
  /** Sin importar mayúsculas ni acentos: «Ventas.csv» y «ventas.csv» son el mismo. */
  function hallar(id, nombre) { const l = lista(id), n = String(nombre).trim(); return l.find((x) => x.nombre === n) || l.find((x) => liso(x.nombre) === liso(n)) || null; }
  function leer(id, nombre) { const f = hallar(id, nombre); if (!f) return null; if (!f.texto) throw new Error("ese archivo no es de texto; por ahora solo leo textos, tablas .csv y programas"); if (f.letras > TOPE * 4) throw new Error("ese archivo es muy grande"); return lee(f.ruta); }
  function tirar(id, f, quitar) {
    fs.mkdirSync(papelera, { recursive: true }); let t = Date.now(); const a = () => path.join(papelera, `${t}~${id || "general"}~${f.nombre}`); while (fs.existsSync(a())) t++;
    fs.copyFileSync(f.ruta, a()); if (quitar) fs.unlinkSync(f.ruta); fs.readdirSync(papelera).sort().reverse().slice(EN_PAPELERA).forEach((x) => fs.unlinkSync(path.join(papelera, x)));
  }
  function guardar(id, nombre, texto) {
    const n = limpio(nombre); if (!n) throw new Error("ese nombre no se puede usar; usa letras, números y puntos, como lista.txt"); if (texto.length > TOPE) throw new Error(`es muy largo: el máximo son ${TOPE / 1000} mil letras`);
    const d = donde(id), h = hallar(id, n); if (!h && lista(id).length >= MUCHOS) throw new Error(`ya hay ${MUCHOS} archivos en este proyecto`); fs.mkdirSync(d, { recursive: true });
    const f = h ? h.ruta : path.join(d, n), t = path.join(d, "." + path.basename(f) + ".tmp"); if (h) { if (h.texto && lee(f) === texto) return h; tirar(id, h, false); }
    fs.writeFileSync(t, texto); fs.renameSync(t, f); if (lee(f) !== texto) throw new Error("no se pudo escribir"); return hallar(id, path.basename(f));
  }
  function tirados(id) { let l; try { l = fs.readdirSync(papelera); } catch { return []; } return l.flatMap((x) => { const m = /^(\d+)~([^~]*)~(.+)$/s.exec(x); return m && m[2] === (id || "general") ? [{ clave: x, a: +m[1], nombre: m[3] }] : []; }).sort((a, b) => b.a - a.a); }
  return {
    raiz, donde, lista, hallar, leer, guardar, tirados,
    /** Le cambiaron el nombre al proyecto. Si algún programa tiene abierta la carpeta, se queda con el de antes y sigue sirviendo. */
    renombrar(id) { const a = donde(id), b = path.join(raiz, carpetaDe(de(id))); if (a !== b && fs.existsSync(a)) try { fs.renameSync(a, b); } catch { /* sigue con el de antes */ } },
    /** Copia un archivo tuyo a la carpeta. El original no se toca. */
    traer(id, ruta) { const n = path.basename(ruta).replace(/[<>:"/\\|?*\x00-\x1f]/g, " ").replace(/^[ .]+|[ .]+$/g, "").slice(-120), s = fs.statSync(ruta), d = donde(id); if (!n || !s.isFile()) throw new Error("eso no es un archivo"); if (s.size > 50e6) throw new Error(`«${n}» pesa más de 50 MB`); if (lista(id).length >= MUCHOS) throw new Error(`ya hay ${MUCHOS} archivos en este proyecto`); fs.mkdirSync(d, { recursive: true }); const h = hallar(id, n); if (path.resolve(ruta) === path.resolve(d, n)) return h; if (h) tirar(id, h, false); fs.copyFileSync(ruta, h ? h.ruta : path.join(d, n)); return hallar(id, h ? h.nombre : n); },
    borrar(id, nombre) { const f = hallar(id, nombre); if (!f) return false; tirar(id, f, true); return !fs.existsSync(f.ruta); },
    /** Vuelve a su lugar. Lo que hubiera con ese nombre pasa a la papelera. */
    recuperar(id, clave) { const x = tirados(id).find((y) => y.clave === clave); if (!x) throw new Error("ya no está en la papelera"); const r = path.join(papelera, x.clave), d = donde(id), h = hallar(id, x.nombre); fs.mkdirSync(d, { recursive: true }); if (h) tirar(id, h, false); fs.copyFileSync(r, h ? h.ruta : path.join(d, x.nombre)); fs.unlinkSync(r); return hallar(id, x.nombre); },
  };
}
module.exports = { crear, limpio, carpetaDe, TOPE, MUCHOS, EN_PAPELERA, DE_TEXTO };
