// LÍA AGENTE en la laptop. Trabaja por pasos: el servidor piensa y dice qué toca; esta computadora lo hace con sus manos, le devuelve lo que salió y así hasta que contesta.
// Es la misma lógica del teléfono (apps/android/…/nucleo/Agente.kt). Nada de esto toca a LÍA: ella vive en el teléfono.
"use strict";
const crypto = require("crypto"), { EventEmitter } = require("events"), { liso, dia } = require("./fechas.cjs"), Manos = require("./manos.cjs"), { Fallo } = require("./fallo.cjs");
const LARGO = 6000, CABEN = 60, DEMASIADOS = 24, NIVELES = ["instantaneo", "medio", "alto"];
const DIJO_NO = "La persona dijo que no. No lo intentes otra vez.", VACIO = { platicas: [], abierta: null, saber: [], como: "", decidido: [], tareas: [], proyectos: [], proyecto: "", avisos: [], apagadas: [], nivel: "medio" };
const nuevoId = () => crypto.randomUUID().slice(0, 13), corto = (t) => t.trim().replace(/[\s<>«»]+/g, " ").trim().slice(0, 60);
/** El primer renglón, cortado en palabra. */
const titulo = (t) => { const x = t.split("\n").find((y) => y.trim()).trim(); return x.length <= 44 ? x : x.slice(0, 44).replace(/\s+\S*$/, "").replace(/[,.:;¿¡]+$/, "") + "…"; };
/** Se corta de 40 en 40, para que lo que el servidor ya leyó le siga sirviendo. */
const sobran = (n, tope) => (n <= tope ? 0 : Math.ceil((n - tope) / 40) * 40);

/**
 * Avisa con «cambio» cada vez que algo se mueve: { cuaderno }, { platica } o { vivo }.
 * `dejado(paso, plática)`: la persona ya dio permiso para eso en esta plática.
 * `pedir(cuerpo, alLlegar, señal)` manda la petición y entrega lo que va pasando: {trozo}, {piensa}, {usa}, y {otra} cuando hay que borrar lo escrito y empezar de nuevo.
 */
class Agente extends EventEmitter {
  constructor({ almacen, archivos, red, correr, ver, dejado = () => false, pedir, nombre = () => "", zona = () => Intl.DateTimeFormat().resolvedOptions().timeZone, ahora = Date.now }) {
    super(); Object.assign(this, { almacen, archivos: typeof archivos === "function" ? archivos((id) => this.enProyecto(id)) : archivos, pedir, dejado, nombre, zona, ahora });
    this.cuaderno = { ...VACIO, ...(almacen.leer("cuaderno") || {}) }; this.platica = almacen.platica(this.cuaderno.abierta) || this.#limpia(); /** Plática → lo que está haciendo en este momento. */ this.vivo = {}; this.fallos = {}; this.trabajos = new Map(); this.turno = Promise.resolve(); this.leyendo = null;
    this.manos = Manos.crear({ archivos: this.archivos, red, correr, ver, ahora, libro: () => this.cuaderno, anotar: (f) => this.#anotar(f), platicas: () => this.#todas(), recordar: (t) => this.saber(t, this.cuaderno.proyecto), avisar: (t, a) => this.#avisar(t, a) });
  }
  #limpia() { return { id: nuevoId(), lineas: [], borrador: "", detenida: false, pasos: [], falta: null, pregunta: false, sitios: [], proyecto: this.cuaderno.proyecto }; }
  *#todas() { for (const x of this.cuaderno.platicas) { const p = this.#de(x.id); if (p.lineas.length) yield p; } }
  #anotar(f) { this.cuaderno = f(this.cuaderno); this.almacen.guardar("cuaderno", this.cuaderno); this.emit("cambio", { cuaderno: true }); }
  #de(id) { return this.platica.id === id ? this.platica : this.almacen.platica(id) || { ...this.#limpia(), id }; }
  #cambiar(id, f) { const p = f(this.#de(id)); if (this.platica.id === id) this.platica = p; this.almacen.guardarPlatica(p); this.emit("cambio", { platica: id }); }
  #vivo(id, f) { const v = f ? f(this.vivo[id] || { escribe: "", piensa: "", paso: 0 }) : null; if (v) this.vivo[id] = v; else delete this.vivo[id]; this.emit("cambio", { vivo: id }); }
  puede() { return Manos.MANOS.filter((m) => !this.cuaderno.apagadas.includes(m.id)).flatMap((m) => m.usa); }
  pendiente(p) { return p.lineas.filter((x) => !x.ayuda).pop()?.mio === true; }
  get ocupado() { return this.trabajos.size > 0; }

  // ---- pláticas
  nueva() { if (!this.platica.lineas.length) return; this.platica = this.#limpia(); this.#anotar((c) => ({ ...c, abierta: null })); this.emit("cambio", { platica: this.platica.id }); }
  abrir(id) { if (this.platica.id !== id) { const p = this.almacen.platica(id); if (!p) return; this.platica = p; this.#anotar((c) => ({ ...c, abierta: id, proyecto: p.proyecto })); this.emit("cambio", { platica: id }); } this.entrar(); }
  borrar(id) { this.#parar(id); delete this.fallos[id]; this.almacen.borrarPlatica(id); this.#anotar((c) => ({ ...c, platicas: c.platicas.filter((x) => x.id !== id), abierta: c.abierta === id ? null : c.abierta })); if (this.platica.id === id) { this.platica = this.#limpia(); this.emit("cambio", { platica: this.platica.id }); } }
  titular(id, t) { const x = t.trim().slice(0, 60); if (x) this.#anotar((c) => ({ ...c, platicas: c.platicas.map((y) => (y.id === id ? { ...y, titulo: x } : y)) })); }
  borrador(t) { t = t.slice(0, LARGO); if (this.platica.borrador !== t && (this.platica.lineas.length || t)) { this.platica = { ...this.platica, borrador: t }; if (this.platica.lineas.length) this.almacen.guardarPlatica(this.platica); } }
  #parar(id) { const t = this.trabajos.get(id); this.trabajos.delete(id); t?.abort(); this.#vivo(id, null); }

  /** Si estaba contestando, deja eso y contesta a todo junto. */
  enviar(texto, { voz = false } = {}) {
    const t = texto.trim().slice(0, LARGO); if (!t) return false; const id = this.platica.id, a = this.ahora(); this.#parar(id); delete this.fallos[id];
    this.#cambiar(id, (p) => { const iba = [...p.pasos, ...(p.falta ? [{ ...p.falta, salio: p.pregunta ? DIJO_NO : "No se alcanzó a hacer.", mal: true }] : [])]; // lo que ya había hecho de lo anterior se queda a la vista, y también lo ve el modelo
      return { ...p, lineas: [...p.lineas, ...(iba.length ? [{ id: nuevoId(), mio: false, texto: "", a, cortada: true, pasos: iba }] : []), { id: nuevoId(), mio: true, texto: t, a, ...(voz ? { voz } : {}) }], borrador: voz ? p.borrador : "", detenida: false, pasos: [], falta: null, pregunta: false }; });
    const i = this.cuaderno.platicas.find((x) => x.id === id); this.#anotar((c) => ({ ...c, abierta: id, platicas: [i ? { ...i, a } : { id, titulo: titulo(t), a, proyecto: this.platica.proyecto }, ...c.platicas.filter((x) => x.id !== id)] })); this.#contestar(id); return true;
  }
  /** Al ver la pantalla: sigue con lo que quedó a medias, o va leyendo la plática para contestar antes. */
  entrar() {
    const p = this.platica; if (this.pendiente(p)) { if (!p.detenida && !p.pregunta && !this.fallos[p.id]) this.#contestar(p.id); }
    else if (!this.leyendo && !this.ocupado) this.adelanta();
  }
  /** Que el servidor vaya leyendo la plática, sin contestar. `dice`: lo que se le alcanza a oír a la persona, aunque no haya acabado; así, cuando calle, casi todo está leído. */
  adelanta(dice = "") {
    if (this.ocupado) return; const p = this.platica, s = new AbortController(); this.leyendo?.abort(); this.leyendo = s;
    Promise.resolve(this.pedir(this.cuerpo(dice ? { ...p, lineas: [...p.lineas, { id: "", mio: true, texto: dice, a: this.ahora(), voz: true }] } : p, true), () => {}, s.signal)).catch(() => {}).finally(() => { if (this.leyendo === s) this.leyendo = null; });
  }
  seguir(id = this.platica.id) { delete this.fallos[id]; this.#cambiar(id, (p) => ({ ...p, detenida: false })); this.#contestar(id); }
  /** Tu respuesta a lo que pidió permiso para hacer. */
  responder(si, id = this.platica.id) { const p = this.#de(id), f = p.falta; if (!f || !p.pregunta) return; this.#cambiar(id, (x) => (si ? { ...x, falta: { ...f, permitido: true }, pregunta: false } : { ...x, pasos: [...x.pasos, { ...f, salio: DIJO_NO, mal: true, a: this.ahora() }], falta: null, pregunta: false })); this.#contestar(id); }
  /** Lo que ya había escrito se queda; si no llevaba nada, tu mensaje espera a que digas «seguir». */
  detener(id = this.platica.id) { const iba = (this.vivo[id]?.escribe || "").trim(); this.#parar(id); this.#cambiar(id, (p) => (iba.length > 20 ? { ...p, lineas: [...p.lineas, { id: nuevoId(), mio: false, texto: iba, a: this.ahora(), cortada: true, pasos: p.pasos }], pasos: [], falta: null, pregunta: false } : { ...p, detenida: true })); }
  /** Se apaga el agente: se queda quieto y lo pendiente sigue cuando se prenda. */
  pausar() { this.leyendo?.abort(); for (const id of [...this.trabajos.keys()]) this.#parar(id); }

  cuerpo(p, leer = false) {
    const l = p.lineas.filter((x) => !x.ayuda), usa = this.puede(), c = this.cuaderno, van = l.slice(sobran(l.length, 120)), con = new Set(); let caben = 60000; // los pasos de hace mucho ya no los lee: no viajan
    const pasos = (x) => x.map((y) => ({ usa: y.usa, con: y.con, piensa: (y.piensa || "").slice(0, 450), ...(y.paso ? { paso: y.paso } : {}), ...(y.cuerpo ? { cuerpo: y.cuerpo.slice(0, 40000) } : {}), salio: y.salio.slice(0, 2600), ...(y.mal ? { mal: true } : {}) }));
    for (let i = van.length - 1; i >= 0; i--) { caben -= (van[i].pasos || []).reduce((n, x) => n + x.salio.length + (x.cuerpo || "").length + 200, 0); if (caben <= 0) break; con.add(i); }
    const proyecto = this.enProyecto(p.proyecto), decidido = c.decidido.filter((x) => x.proyecto === p.proyecto).slice(-30), nombre = this.nombre().trim().slice(0, 40);
    return {
      mensajes: van.map((x, i) => ({ role: x.mio ? "user" : "assistant", text: x.texto.slice(0, LARGO), ...(x.voz ? { voz: true } : {}), ...(!x.mio && usa.length && (x.piensa || x.pasos?.length) ? { piensa: (x.piensa || "").slice(0, 450), ...(x.paso ? { paso: x.paso } : {}), ...(con.has(i) ? { pasos: pasos(x.pasos || []) } : {}) } : {}) })),
      ...(usa.length ? { herramientas: usa, ...(p.pasos.length ? { pasos: pasos(p.pasos) } : {}) } : {}),
      saber: [...c.saber.filter((x) => p.proyecto && x.proyecto === p.proyecto), ...c.saber.filter((x) => !x.proyecto)].slice(0, CABEN).map((x) => x.texto.slice(0, 300)),
      ...(decidido.length ? { decidido: decidido.map((x) => `${dia(x.a, false)}: ${x.texto}`.slice(0, 460)) } : {}), ...(proyecto ? { proyecto: proyecto.nombre.slice(0, 60) } : {}), ...(c.como ? { como: c.como.slice(0, 1000) } : {}), ...(c.nivel !== "medio" ? { nivel: c.nivel } : {}),
      ...(nombre ? { nombre } : {}), zona: this.zona(), ...(leer ? { leer: true } : {}),
    };
  }
  /** De una en una: el servidor contesta a cada quien por turnos. */
  #enTurno(f) { const r = this.turno.then(f); this.turno = r.catch(() => {}); return r; }

  async #contestar(id) {
    if (this.trabajos.has(id) || !this.pendiente(this.#de(id))) return; this.leyendo?.abort(); const s = new AbortController(), mio = () => this.trabajos.get(id) === s; // si ya hay otro en su lugar, lo de este no cuenta
    this.trabajos.set(id, s); this.#vivo(id, () => ({ escribe: "", piensa: "", paso: 0, desde: this.ahora() }));
    try {
      for (;;) {
        let f = this.#de(id).falta;
        if (!f) {
          const r = await this.#enTurno(() => (mio() ? this.pedir(this.cuerpo(this.#de(id)), (x) => mio() && this.#llega(id, x), s.signal) : null)); if (!mio()) return; if (!r.usa) { this.#termina(id, r); return; }
          if (this.#de(id).pasos.length >= DEMASIADOS) throw new Fallo("Se me hizo muy largo y no llegué a nada. Pídemelo por partes.", 508); f = this.#paso(r); this.#cambiar(id, (p) => ({ ...p, falta: f }));
        }
        if (Manos.delicado(f) && !f.permitido && !this.dejado(f, id)) { this.#cambiar(id, (p) => ({ ...p, pregunta: true })); this.emit("pregunta", id, f); return; }
        this.#vivo(id, (v) => ({ ...v, piensa: f.piensa, paso: f.paso, hace: f, escribe: "", revisa: false })); const t = this.ahora(), en = this.#de(id);
        const r = f.salio ? { texto: f.salio, bien: !f.mal } : !this.puede().includes(f.usa) ? { texto: "Esa herramienta está apagada.", bien: false } : await this.manos.hacer(f, en, en.lineas.filter((x) => x.mio).pop()?.texto || "", (x) => this.#sitio(id, x)); if (!mio()) return;
        this.#cambiar(id, (p) => ({ ...p, pasos: [...p.pasos, { ...f, salio: r.texto, mal: !r.bien, a: t, tardo: this.ahora() - t }], falta: null })); this.emit("hizo", id, f, r.bien); this.#vivo(id, (v) => ({ ...v, piensa: "", paso: 0, hace: null }));
      }
    } catch (e) { if (!mio()) return; if (e.codigo === 422) this.#noSeVale(id, e); else { this.fallos[id] = { mensaje: e.message, codigo: e.codigo || 0 }; if (!e.codigo && !(e instanceof Fallo)) this.emit("raro", e); } this.emit("fallo", id, e.message); } finally { if (mio()) { this.trabajos.delete(id); this.#vivo(id, null); this.emit("cambio", { platica: id }); } }
  }
  /** El servidor no acepta ese mensaje: no se queda en la plática, porque estorbaría a todo lo que sigue. */
  #noSeVale(id, e) { this.fallos[id] = { mensaje: e.message, codigo: 422 }; this.#cambiar(id, (p) => { const l = [...p.lineas], i = l.findLastIndex((x) => x.mio); if (i >= 0) l.splice(i, 1); return { ...p, lineas: l, pasos: [], falta: null, pregunta: false }; }); if (!this.#de(id).lineas.length) this.#anotar((c) => ({ ...c, platicas: c.platicas.filter((x) => x.id !== id) })); }
  /** Lo que el servidor va contando mientras piensa. */
  #llega(id, x) {
    if (x.trozo !== undefined) { this.#vivo(id, (v) => ({ ...v, cede: false, escribe: v.escribe + x.trozo })); this.emit("escribe", id, this.vivo[id].escribe); return; }
    if (x.otra) this.emit("otra", id); if (x.otra) return this.#vivo(id, (v) => (x.revisa ? { ...v, escribe: "", revisa: true } : { ...v, escribe: "", piensa: "", paso: 0, hace: null, cede: true }));
    if (x.piensa !== undefined) this.#vivo(id, (v) => ({ ...v, cede: false, piensa: x.piensa, paso: x.paso || 0, hace: null })); if (x.usa) { this.#vivo(id, (v) => ({ ...v, hace: this.#paso(x) })); this.emit("usa", id, x.usa); }
  }
  #paso(r) { return { usa: r.usa, con: r.con || {}, piensa: r.piensa || "", paso: r.paso || 0, cuerpo: r.cuerpo || "", salio: r.salio || "", mal: r.mal === true, cortado: r.cortado === true }; }
  #termina(id, r) {
    if (!r.texto) throw new Fallo("No pude contestar esta vez.", 502); const a = this.ahora();
    this.#cambiar(id, (p) => ({ ...p, lineas: [...p.lineas, { id: nuevoId(), mio: false, texto: r.texto, a, piensa: r.piensa || "", ...(!r.piensa && p.lineas.findLast((x) => x.mio)?.voz ? { voz: true } : {}), paso: r.paso || 0, dudas: r.sin_fuente || [], pasos: p.pasos }, ...(r.aviso === "crisis" && !p.lineas.at(-1)?.ayuda ? [{ id: nuevoId(), mio: false, texto: "", a, ayuda: true }] : [])], pasos: [], falta: null })); this.emit("termina", id, r.texto);
  }
  #sitio(id, s) { const i = this.#de(id).sitios.findIndex((x) => x.url === s.url); if (i >= 0) return i + 1; this.#cambiar(id, (p) => ({ ...p, sitios: [...p.sitios, s] })); return this.#de(id).sitios.length; }

  // ---- proyectos, tareas y recordatorios
  enProyecto(id) { return this.cuaderno.proyectos.find((x) => x.id === id) || null; }
  /** null si ese nombre no se puede usar. */
  crearProyecto(nombre) { const n = corto(nombre); if (n.length < 2 || this.cuaderno.proyectos.length >= 50) return null; let p = this.cuaderno.proyectos.find((x) => liso(x.nombre) === liso(n)); if (!p) { p = { id: nuevoId(), nombre: n, a: this.ahora() }; this.#anotar((c) => ({ ...c, proyectos: [p, ...c.proyectos] })); } this.usar(p.id); return p; }
  /** Lo que platiques desde ahora va ahí. Lo anterior se queda donde estaba. */
  usar(id) { if (id && !this.enProyecto(id)) return; if (id === this.platica.proyecto && id === this.cuaderno.proyecto) return; this.#anotar((c) => ({ ...c, proyecto: id })); if (this.platica.lineas.length) this.nueva(); else { this.platica = { ...this.platica, proyecto: id }; this.emit("cambio", { platica: this.platica.id }); } }
  nombrar(id, nombre) { const n = corto(nombre); if (n.length < 2 || !this.enProyecto(id)) return false; this.#anotar((c) => ({ ...c, proyectos: c.proyectos.map((x) => (x.id === id ? { ...x, nombre: n } : x)) })); this.archivos.renombrar(id); return true; }
  /** Se van sus tareas, datos y decisiones. Las pláticas se quedan fuera de proyecto, y su carpeta de archivos no se toca: es tuya. */
  borrarProyecto(id) {
    if (!this.enProyecto(id)) return; for (const x of this.cuaderno.platicas) if (x.proyecto === id) this.#cambiar(x.id, (p) => ({ ...p, proyecto: "" })); if (this.platica.proyecto === id) this.platica = { ...this.platica, proyecto: "" };
    const sin = (l) => l.filter((x) => x.proyecto !== id); this.#anotar((c) => ({ ...c, proyectos: c.proyectos.filter((x) => x.id !== id), proyecto: c.proyecto === id ? "" : c.proyecto, saber: sin(c.saber), decidido: sin(c.decidido), tareas: sin(c.tareas), platicas: c.platicas.map((x) => (x.proyecto === id ? { ...x, proyecto: "" } : x)) }));
  }
  nivel(n) { if (NIVELES.includes(n) && n !== this.cuaderno.nivel) this.#anotar((c) => ({ ...c, nivel: n })); }
  apagar(mano, si) { if (Manos.MANOS.some((m) => m.id === mano)) this.#anotar((c) => ({ ...c, apagadas: si ? [...new Set([...c.apagadas, mano])] : c.apagadas.filter((x) => x !== mano) })); }
  agregarTarea(t, para = 0, conHora = false) { const x = t.trim().slice(0, 120); if (x.length < 2) return; this.#anotar((c) => ({ ...c, tareas: [...c.tareas, { n: Math.max(0, ...c.tareas.map((y) => y.n)) + 1, titulo: x.replace(/^./u, (y) => y.toUpperCase()), va: "pendiente", prioridad: 1, para, conHora, de: 0, proyecto: c.proyecto, a: this.ahora(), hecha: 0 }] })); }
  #avisar(texto, a) { if (!this.cuaderno.avisos.some((x) => x.a === a && x.texto === texto)) this.#anotar((c) => ({ ...c, avisos: [...c.avisos, { id: nuevoId(), texto: texto.slice(0, 200), a }] })); this.emit("avisos"); return true; }
  quitarAviso(id) { this.#anotar((c) => ({ ...c, avisos: c.avisos.filter((x) => x.id !== id) })); this.emit("avisos"); }
  /** Los que ya llegaron a su hora. */
  avisosDebidos() { const t = this.ahora(), l = this.cuaderno.avisos.filter((x) => x.a <= t); if (l.length) this.#anotar((c) => ({ ...c, avisos: c.avisos.filter((x) => x.a > t) })); return l; }

  // ---- lo que sabe y cómo trabaja
  /** false si no se puede guardar. */
  saber(t, proyecto = "") { const x = t.trim().replace(/\s+/g, " ").slice(0, 300), l = this.cuaderno.saber.filter((y) => y.proyecto === proyecto); if (x.length < 3 || l.length >= CABEN) return false; if (!l.some((y) => liso(y.texto) === liso(x))) this.#anotar((c) => ({ ...c, saber: [...c.saber, { texto: x, a: this.ahora(), proyecto }] })); return true; }
  olvidar(x) { const es = (y) => y.a === x.a && y.texto === x.texto; this.#anotar((c) => ({ ...c, saber: c.saber.filter((y) => !es(y)), decidido: c.decidido.filter((y) => !es(y)) })); }
  como(t) { this.#anotar((c) => ({ ...c, como: t.trim().slice(0, 1000) })); }
}
module.exports = { Agente, Fallo, titulo, sobran, NIVELES, DIJO_NO, LARGO, DEMASIADOS };
