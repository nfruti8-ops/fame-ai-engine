// Todo lo que la app sabe hacer, sin saber de ventanas: así se prueba solo, y mañana puede correr en otro lado. La pantalla pide por nombre y recibe el estado.
"use strict";
const path = require("path"), crypto = require("crypto"), { EventEmitter } = require("events"), { Agente, NIVELES } = require("./agente.cjs"), Manos = require("./manos.cjs"), Archivos = require("./archivos.cjs"), Almacen = require("./almacen.cjs"), Servidor = require("./servidor.cjs"), Leer = require("./leer.cjs"), { Viva } = require("./viva.cjs"), { Cifrado } = require("./compartido.cjs"), { fallo } = require("./fallo.cjs");
const AJUSTES = { tema: "auto", letra: 1, quieto: false, nombre: "", asistente: "ORIGEN", panel: true, prendido: true, camara: false, microfono: false, leer: false, volumen: 1, deCamara: "", deMicrofono: "", deBocina: "" };
/** Con doble clic, Windows ejecuta varios de estos: nunca se abren con otro programa, solo se leen aquí. */
const SE_ABREN = new Set("txt md csv tsv json log srt html css xml svg png jpg jpeg gif webp pdf docx xlsx pptx mp3 wav mp4".split(" ")), final = (n) => n.split(".").pop().toLowerCase();
const texto = (x, n = 6000) => { if (typeof x !== "string" || x.length > n) throw fallo("Eso no se puede usar.", 400); return x; };

/**
 * `sistema`: lo que cambia de una computadora a otra. { cifra, descifra, abrir, mostrar, enlace, copiar, avisar, correr, equipo }
 * `sistema.fuentes()`: lo que se puede enseñar, con su miniatura; `sistema.captura(id)`: esa ventana o pantalla en uno o varios JPEG.
 * `aviso`: la dirección pública donde se lee cuál es el servidor. `cada`: milisegundos entre preguntas mientras se espera el sí del celular.
 * `red`: el buscador. `trae`: fetch.
 * `sistema.oido`: { hay(), abre(alOir) → promesa, pon(muestras), cierra() }. Sin él, no se puede hablar pero lo demás sigue igual.
 */
class App extends EventEmitter {
  constructor({ casa, documentos, sistema, red, trae, version = "", aviso = "", cada = 3000, ahora = Date.now }) {
    super(); Object.assign(this, { sistema, trae, version, ahora, aviso, cada }); this.almacen = Almacen.crear(casa); this.ajustes = { ...AJUSTES, ...(this.almacen.leer("ajustes") || {}) }; this.actividad = this.almacen.leer("actividad")?.l || [];
    /** `vista`: la imagen que se acaba de escoger. `dejada`: lo que se puede volver a ver en esta plática sin preguntar. Ninguna se guarda en el disco. */ this.vista = null; this.dejada = null; this.viva = this.#hazViva(); this.vivaDe = ""; this.servidor = null; this.enlace = { como: "sin codigo", dice: "", version: "", modelo: "" }; this.#cargarEnlace();
    this.agente = new Agente({ almacen: this.almacen, archivos: (de) => Archivos.crear(path.join(documentos, "ORIGEN"), path.join(casa, "papelera"), de), red, ahora, correr: (c) => sistema.correr(c), ver: (p, id) => this.#ver(p, id), dejado: (p, id) => p.usa === "mirar" && p.con?.donde === "pantalla" && this.dejada?.de === id, nombre: () => this.ajustes.nombre, pedir: (c, va, s) => this.#pedir(c, va, s) });
    this.agente.on("cambio", (x) => this.#cambio(x)); this.agente.on("raro", (e) => console.error("agente:", e.message)); this.agente.on("avisos", () => this.#relojes()); this.agente.on("hizo", (id, p, bien) => this.#anotar(p.usa, Object.values(p.con || {}).find((v) => typeof v === "string") || "", bien));
    const deViva = (f) => (id, x) => { if (id === this.vivaDe) f(x); }; for (const k of ["escribe", "usa", "otra"]) this.agente.on(k, deViva((x) => this.viva[k](x))); this.agente.on("fallo", deViva(() => this.viva.corto("No pude contestarte. En la pantalla dice por qué."))); this.agente.on("pregunta", deViva((p) => this.viva.corto(p.usa === "mirar" ? "Escoge en la pantalla qué me enseñas." : "Para eso necesito tu permiso. Contéstame en la pantalla.")));
    this.agente.on("termina", (id, t) => { if (this.viva.prendida) { if (id === this.vivaDe) { this.viva.termina(t); setTimeout(() => this.viva.prendida && this.agente.adelanta(), 30).unref?.(); } } else if (this.ajustes.leer) this.leer(t).catch((e) => console.error("voz:", e.message)); this.sistema.avisar("Ya terminó", t.replace(/[#*`|]/g, "").trim().slice(0, 140), false); }); this.agente.on("pregunta", (id, p) => this.sistema.avisar("Necesita tu permiso", p.usa === "mirar" ? `Quiere ver ${p.con.donde === "camara" ? "por la cámara" : "tu pantalla"}.` : `Quiere borrar «${p.con.nombre || "una tarea"}».`, false)); this.#relojes();
  }
  // ---- hablar
  #hazViva() {
    const ido = () => this.vozId, manda = (x) => this.emit("voz", { id: ido(), ...x });
    return new Viva({
      oido: { abre: (f) => { if (!this.sistema.oido?.hay()) throw fallo("A esta instalación le falta el oído. Vuelve a instalar ORIGEN.", 501); return this.sistema.oido.abre(f); }, cierra: () => this.sistema.oido?.cierra() },
      enviar: (t) => { this.vivaDe = this.agente.platica.id; this.agente.enviar(t, { voz: true }); }, detener: () => this.agente.detener(this.vivaDe),
      decir: async (f, s) => { const r = await this.servidor.seguido("/v1/decir", Leer.frase(f), (j) => { if (j.pcm && !s.aborted) { this.viva.sono(); manda({ pcm: j.pcm }); } }, s, 60000); if (r?.pcm && !s.aborted) { this.viva.sono(); manda({ pcm: r.pcm }); } },
      empieza: () => { this.callar(); this.vozId = (this.vozId || 0) + 1; manda({ empieza: true }); }, acaba: () => manda({ fin: true }), callar: () => manda({ calla: true }), baja: (si) => manda({ baja: si }), avisa: (e) => { this.#decir({ viva: e }); this.#adelanta(e); },
    });
  }
  /** Mientras hablas, el servidor ya va leyendo lo que se te entiende: al callar le falta poco. Pocas veces, para no cansarlo. */
  #adelanta(e) {
    const o = this.oyendo || (this.oyendo = { largo: 0, veces: 0 }); if (e.como !== "oye") { o.largo = o.veces = 0; return; }
    if (e.parcial.length >= o.largo + 14 && o.veces < 3) { o.largo = e.parcial.length; o.veces++; this.agente.adelanta(e.parcial); }
  }
  /** Empieza o termina la plática hablada. El micrófono lo abre la pantalla, y solo mientras dura. */
  async hablar(si, silencio = false) {
    if (!si) return this.viva.apaga(); if (!this.servidor) throw fallo("Primero conecta esta computadora con tu servidor.", 412); if (!this.ajustes.prendido) throw fallo("El agente está apagado. Préndelo para que te conteste.", 412); if (!this.ajustes.microfono) throw fallo("El micrófono está apagado en Ajustes.", 412);
    if (this.dicta) this.dictar(false); this.callar(); await this.viva.prende(silencio); this.#anotar("hablar", ""); this.agente.entrar(); // mientras te escucha va leyendo la plática, para contestar antes
  }
  /** Solo escribe lo que dices, para que lo revises antes de mandarlo. */
  async dictar(si) {
    if (!si) { if (this.dicta) { this.dicta = false; this.sistema.oido.termina?.(); this.sistema.oido.cierra(); this.#decir({ dicta: false }); } return; }
    if (!this.ajustes.microfono) throw fallo("El micrófono está apagado en Ajustes.", 412); if (!this.sistema.oido?.hay()) throw fallo("A esta instalación le falta el oído. Vuelve a instalar ORIGEN.", 501); if (this.viva.prendida || this.dicta) return;
    this.dicta = true; this.#decir({ dicta: true }); try { await this.sistema.oido.abre((x) => { if (x.falla) this.dictar(false); else if (x.parcial || x.dijo) this.emit("dictado", x.dijo ? { dijo: x.dijo } : { parcial: x.parcial }); }); } catch (e) { this.dicta = false; this.#decir({ dicta: false }); throw e; }
  }
  // ---- estado
  estado() { const g = this.agente; return { version: this.version, enlace: this.enlace, ajustes: this.ajustes, manos: Manos.MANOS.map(({ id, titulo, hace, usa }) => ({ id, titulo, hace, usa })), niveles: NIVELES, cuaderno: g.cuaderno, platica: g.platica, vivo: g.vivo, fallos: g.fallos, ocupado: g.ocupado, viva: this.viva.e, dicta: !!this.dicta, oido: !!this.sistema.oido?.hay(), dejada: this.dejada, actividad: this.actividad.slice(-200) }; }
  #cambio(x) { const g = this.agente, o = { fallos: g.fallos, ocupado: g.ocupado, vivo: g.vivo }; if (x.cuaderno) o.cuaderno = g.cuaderno; if (x.platica) { o.platica = g.platica; o.cuaderno = g.cuaderno; } this.emit("estado", o); }
  #decir(o) { this.emit("estado", o); }
  #anotar(que, dato, bien = true) { this.actividad = [...this.actividad, { a: this.ahora(), que, dato: String(dato).slice(0, 90), ...(bien ? {} : { mal: true }) }].slice(-500); this.almacen.guardar("actividad", { l: this.actividad }); this.#decir({ actividad: this.actividad.slice(-200) }); }

  // ---- el servidor
  #cargarEnlace() { const g = this.almacen.leer("enlace"); if (!g?.sello) return; let d = null; try { d = JSON.parse(this.sistema.descifra(g.sello)); } catch { /* se movió a otra computadora: hay que conectarla de nuevo */ } if (d) { this.servidor = Servidor.crear(d, Cifrado, this.trae); this.enlace = { ...this.enlace, como: "conectando" }; } }
  #pon(o) { const n = { ...this.enlace, ...o }; if (JSON.stringify(n) === JSON.stringify(this.enlace)) return; this.enlace = n; this.#decir({ enlace: n }); }
  /** La llave se guarda cifrada con la cuenta de Windows: copiar el archivo a otra computadora no sirve. */
  async unir(d, segura = false) {
    const s = Servidor.crear(d, Cifrado, this.trae); let e; try { e = await s.estado(); } catch (x) { if (!segura) throw x; e = {}; } // la del código corto se entrega una vez: se guarda aunque el internet falle justo ahora
    this.almacen.guardar("enlace", { sello: this.sistema.cifra(JSON.stringify(d)) }); this.servidor = s; this.#pon({ como: e.fase === "listo" ? "listo" : "encendiendo", dice: "", version: e.version || "", modelo: e.modelo || "", codigo: "", hasta: 0 }); this.#anotar("conectar", ""); if (e.fase) this.agente.entrar(); else this.revisar();
  }
  /**
   * Pide un código corto y espera a que lo acepten en el celular. El secreto se queda aquí: sin él, el código no le sirve a nadie para sacar la llave.
   * Se puede pedir otro cuando sea; el anterior deja de valer.
   */
  async vincular() {
    const vez = (this.vez = (this.vez || 0) + 1), secreto = crypto.randomBytes(32).toString("base64url"); this.#pon({ codigo: "", hasta: 0 });
    const d = await Servidor.buscar(this.aviso, this.trae), s = Servidor.crear(d, Cifrado, this.trae), r = await s.pedir("/v1/enlazar", { accion: "pedir", secreto, nombre: this.sistema.equipo?.() || "Mi laptop" }, { tope: 20000 }); if (vez !== this.vez) return;
    this.#pon({ codigo: r.codigo, hasta: this.ahora() + r.dura });
    (async () => {
      while (vez === this.vez && this.ahora() < this.enlace.hasta) {
        await new Promise((k) => setTimeout(k, this.cada)); if (vez !== this.vez) return; let x; try { x = await s.pedir("/v1/enlazar", { accion: "esperar", secreto }, { tope: 15000 }); } catch (e) { if (e.codigo === 410) break; continue; } // sin internet un momento: sigue esperando
        if (x.llave && vez === this.vez) { this.vez++; await this.unir({ ...d, l: x.llave }, true); return; }
      }
      if (vez === this.vez) this.#pon({ codigo: "", hasta: 0 });
    })().catch((e) => { if (vez <= this.vez) this.#pon({ codigo: "", hasta: 0, dice: e.message }); });
  }
  async revisar() {
    if (!this.servidor) return; try { const e = await this.servidor.estado(); this.#pon({ como: e.fase === "listo" ? "listo" : "encendiendo", dice: "", version: e.version || "", modelo: e.modelo || "" }); }
    catch (e) { this.#mal(e); }
  }
  #mal(e) { const c = e.codigo; if (c === 401) this.#pon({ como: "sin permiso", dice: "Esta computadora ya no tiene permiso. Conéctala otra vez desde tu celular." }); else if (c === 495) this.#pon({ como: "otro", dice: e.message }); else if (c === 404) this.#pon({ como: "viejo", dice: e.message }); else if (c === 503) this.#pon({ como: "encendiendo", dice: "" }); else if (c === 0) this.#pon({ como: "sin conexion", dice: e.message }); }
  async #pedir(cuerpo, va, señal) {
    if (!this.servidor) throw fallo("Primero conecta esta computadora con tu servidor.", 412); if (!this.ajustes.prendido) throw fallo("El agente está apagado. Préndelo para que siga.", 412);
    try { const r = await this.servidor.agente(cuerpo, va, señal); this.#pon({ como: "listo", dice: "" }); return r; } catch (e) { this.#mal(e); throw e; }
  }
  /** Empieza: revisa la conexión y sigue con lo que quedó a medias. */
  async empezar() { await this.revisar(); if (this.ajustes.prendido && this.enlace.como === "listo") this.agente.entrar(); this.pulso = setInterval(() => { if (!this.agente.ocupado) this.revisar(); }, 60000); this.pulso.unref?.(); }
  cerrar() { clearInterval(this.pulso); clearTimeout(this.reloj); this.viva.apaga(); if (this.dicta) this.dictar(false); this.callar(); this.agente.pausar(); }

  // ---- recordatorios
  #relojes() { clearTimeout(this.reloj); const l = this.agente?.cuaderno.avisos || []; if (!l.length) return; const falta = Math.min(...l.map((x) => x.a)) - this.ahora(); this.reloj = setTimeout(() => { for (const x of this.agente.avisosDebidos()) { this.sistema.avisar("Recordatorio", x.texto, true); this.#anotar("aviso", x.texto); } this.#relojes(); }, Math.min(Math.max(falta, 0), 3600000)); this.reloj.unref?.(); }

  /** Lo único que la pantalla puede pedir. */
  acciones = {
    estado: () => this.estado(),
    // conexión
    codigo: async (t) => { const d = Servidor.leerCodigo(texto(t, 2000)); if (!d) throw fallo("Ese código no es válido. Cópialo completo desde tu celular.", 400); this.vez = (this.vez || 0) + 1; await this.unir(d); }, vincular: () => this.vincular(), revisar: () => this.revisar(),
    desconectar: () => { this.viva.apaga(); this.agente.pausar(); this.servidor = null; this.vez = (this.vez || 0) + 1; this.almacen.guardar("enlace", {}); this.almacen.guardar("enlace", {}); /* dos veces: así tampoco queda en el respaldo */ this.enlace = { como: "sin codigo", dice: "", version: "", modelo: "" }; this.#decir({ enlace: this.enlace }); this.#anotar("desconectar", ""); },
    prender: (si) => { this.#ajustar({ prendido: si === true }); if (si === true) { delete this.agente.fallos[this.agente.platica.id]; this.agente.entrar(); } else { this.viva.apaga(); this.agente.pausar(); } this.#anotar(si === true ? "prender" : "apagar", ""); this.#cambio({ platica: true }); },
    // plática
    enviar: (t) => { if (!this.servidor) throw fallo("Primero conecta esta computadora con tu servidor.", 412); if (!this.ajustes.prendido) throw fallo("El agente está apagado. Préndelo para que te conteste.", 412); return this.agente.enviar(texto(t)); },
    detener: () => this.agente.detener(), seguir: () => this.agente.seguir(), responder: (si) => this.agente.responder(si === true), nueva: () => this.agente.nueva(), abrir: (id) => this.agente.abrir(texto(id, 40)), borrarPlatica: (id) => this.agente.borrar(texto(id, 40)), titular: ({ id, t }) => this.agente.titular(texto(id, 40), texto(t, 200)), borrador: (t) => this.agente.borrador(texto(t)),
    // proyectos, tareas y memoria
    crearProyecto: (n) => this.agente.crearProyecto(texto(n, 200)), usarProyecto: (id) => this.agente.usar(texto(id, 40)), nombrarProyecto: ({ id, n }) => this.agente.nombrar(texto(id, 40), texto(n, 200)), borrarProyecto: (id) => this.agente.borrarProyecto(texto(id, 40)),
    tareaNueva: (t) => { const F = require("./fechas.cjs"), f = F.leer(texto(t, 300), this.ahora()); this.agente.agregarTarea(f?.resto?.length > 2 ? f.resto : t, f?.resto?.length > 2 ? f.a : 0, !!f?.conHora); }, tareaMarcar: ({ n, va }) => { if (!["pendiente", "en curso", "hecha"].includes(va)) throw fallo("Eso no se puede usar.", 400); this.agente.manos.marcar(n, va); }, tareaQuitar: (n) => this.agente.manos.quitar(n), avisoQuitar: (id) => this.agente.quitarAviso(texto(id, 40)),
    saber: ({ t, proyecto = "" }) => { if (!this.agente.saber(texto(t, 400), texto(proyecto, 40))) throw fallo("No se guardó: es muy corto o ya hay 60 datos.", 400); }, olvidar: (x) => this.agente.olvidar(x), como: (t) => this.agente.como(texto(t, 1000)), nivel: (n) => this.agente.nivel(n), apagar: ({ mano, si }) => this.agente.apagar(mano, si === true),
    // archivos
    archivos: (id = "") => ({ carpeta: this.agente.archivos.donde(id), l: this.agente.archivos.lista(id).map((x) => ({ nombre: x.nombre, letras: x.letras, a: x.a, texto: x.texto, abre: SE_ABREN.has(final(x.nombre)) })), tirados: this.agente.archivos.tirados(id) }),
    verArchivo: ({ id = "", nombre }) => this.agente.archivos.leer(id, texto(nombre, 200)), borrarArchivo: ({ id = "", nombre }) => { this.agente.archivos.borrar(id, texto(nombre, 200)); }, recuperarArchivo: ({ id = "", clave }) => { this.agente.archivos.recuperar(id, texto(clave, 300)); },
    traerArchivo: async (id = "") => { const l = await this.sistema.escoger(); return l.map((r) => { const f = this.agente.archivos.traer(id, r); this.#anotar("traer", f.nombre); return f.nombre; }); },
    abrirArchivo: ({ id = "", nombre }) => { const f = this.agente.archivos.hallar(id, texto(nombre, 200)); if (!f) throw fallo("Ese archivo ya no está.", 404); return SE_ABREN.has(final(f.nombre)) ? this.sistema.abrir(f.ruta) : this.sistema.mostrar(f.ruta); }, carpeta: (id = "") => { const d = this.agente.archivos.donde(id); require("fs").mkdirSync(d, { recursive: true }); return this.sistema.abrir(d); },
    // voz y cámara
    leer: (t) => { if (this.viva.prendida) throw fallo("Primero termina de hablar con ella.", 409); return this.leer(texto(t, 20000)); }, callar: () => this.callar(),
    hablar: (x) => this.hablar(x === true), silenciar: (x) => this.viva.silencio(x === true), callo: () => this.viva.callo(), dictar: (x) => this.dictar(x === true),
    mirar: async (jpeg) => { if (!this.ajustes.camara) throw fallo("La cámara está apagada en Ajustes.", 412); return this.mirar(texto(jpeg, 400000)); },
    fuentes: () => this.sistema.fuentes(), ensenar: (x) => this.ensenar(x), dejarDeEnsenar: () => { this.dejada = this.vista = null; this.#decir({ dejada: null }); this.#anotar("tapar", ""); },
    // la app
    ajustes: (o) => this.#ajustar(o), copiar: (t) => this.sistema.copiar(texto(t, 300000)), enlace: (u) => { if (!/^https?:\/\/[^\s]+$/.test(texto(u, 2000))) throw fallo("Ese enlace no se puede abrir.", 400); return this.sistema.enlace(u); }, borrarActividad: () => { this.actividad = []; this.almacen.guardar("actividad", { l: [] }); this.#decir({ actividad: [] }); },
  };
  /** Lo lee con la voz del servidor. Leer otra cosa calla lo anterior. */
  async leer(t) {
    if (!this.servidor) throw fallo("Primero conecta esta computadora con tu servidor.", 412); this.callar(); const c = (this.voz = new AbortController()), id = (this.vozId = (this.vozId || 0) + 1); this.emit("voz", { id, empieza: true });
    try { return await Leer.leer(t, { pide: (cuerpo, va, s) => this.servidor.seguido("/v1/decir", cuerpo, va, s, 60000), alLlegar: (pcm) => { if (!c.signal.aborted) this.emit("voz", { id, pcm }); }, señal: c.signal }); }
    catch (e) { this.emit("voz", { id, calla: true }); throw e.codigo === 503 ? fallo("La voz no está disponible en este momento. Intenta en un minuto.", 503) : e; }
    finally { if (this.voz === c) { this.voz = null; } if (!c.signal.aborted) this.emit("voz", { id, fin: true }); }
  }
  callar() { if (this.voz) { this.voz.abort(); this.voz = null; } this.emit("voz", { id: this.vozId || 0, calla: true }); }
  /** Una foto que la persona tomó o escogió. Se manda solo esa, cifrada, y el servidor no la guarda. */
  async mirar(jpeg) {
    if (!this.servidor) throw fallo("Primero conecta esta computadora con tu servidor.", 412); if (!/^\/9j\/[A-Za-z0-9+/]+={0,2}$/.test(jpeg)) throw fallo("Esa foto no se puede usar.", 400);
    try { const r = await this.servidor.pedir("/v1/ver", { imagenes: [jpeg] }, { tope: 240000 }); this.#anotar("foto", ""); return { ve: String(r.se_ve || r.descripcion || "").trim() }; } catch (e) { this.#anotar("foto", "", false); if (e.codigo === 401) this.#mal(e); throw e; }
  }
  // ---- los ojos
  /** Lo que la persona escogió enseñar. Con `dejar`, eso mismo se puede volver a ver en esta plática sin preguntar, hasta que lo quite o cierre la app. */
  async ensenar({ fuente = "", nombre = "", dejar = false, jpeg = "" } = {}) {
    const p = this.agente.platica; if (jpeg) { if (!this.ajustes.camara) throw fallo("La cámara está apagada en Ajustes.", 412); if (!/^\/9j\/[A-Za-z0-9+/]+={0,2}$/.test(texto(jpeg, 400000))) throw fallo("Esa foto no se puede usar.", 400); this.vista = { de: p.id, imagenes: [jpeg], nombre: "la cámara", pantalla: false }; }
    else { const n = texto(nombre, 300).slice(0, 80), imagenes = await this.sistema.captura(texto(fuente, 200)); if (this.agente.platica.id !== p.id) return; this.vista = { de: p.id, imagenes, nombre: n, pantalla: true }; if (dejar === true) { this.dejada = { de: p.id, fuente, nombre: n }; this.#decir({ dejada: this.dejada }); this.#anotar("ensenar", n); } }
    if (this.agente.platica.pregunta && this.agente.platica.falta?.usa === "mirar") this.agente.responder(true); else this.vista = null;
  }
  async #ver(p, id) {
    let v = this.vista; this.vista = null; if (v?.de !== id) { const d = this.dejada; if (d?.de !== id || p.con?.donde !== "pantalla") return { mal: "No alcanzó a enseñarte nada. Dile que te lo pida otra vez." }; v = { de: id, nombre: d.nombre, pantalla: true, imagenes: await this.sistema.captura(d.fuente).catch((e) => { this.dejada = null; this.#decir({ dejada: null }); throw e; }) }; }
    try { const r = await this.servidor.pedir("/v1/ver", { imagenes: v.imagenes, busca: String(p.con?.busca || "").trim().slice(0, 200) || "qué es y qué dice", pantalla: v.pantalla }, { tope: 240000 }); return r.se_ve ? { ve: `Esto se ve en ${v.nombre}: ${r.se_ve}${/\d/.test(r.se_ve) ? " (Es lo que se alcanza a leer en una imagen: un número o código puede salir mal. Si de él depende algo, dile que lo confirme.)" : ""}` } : { mal: "No se distinguió nada." }; }
    catch (e) { if (e.codigo === 422) return { mal: "Esa imagen no se puede describir aquí." }; if (e.codigo === 501) return { mal: e.message }; this.vista = v; if (e.codigo === 401) this.#mal(e); throw e; } // si falló el internet, «Intentar otra vez» usa la misma imagen
  }
  #ajustar(o) {
    const n = { ...this.ajustes }; if (["auto", "claro", "oscuro"].includes(o.tema)) n.tema = o.tema; if ([0.9, 1, 1.15, 1.3].includes(o.letra)) n.letra = o.letra; for (const k of ["quieto", "panel", "prendido", "camara", "microfono", "leer"]) if (typeof o[k] === "boolean") n[k] = o[k];
    for (const k of ["deCamara", "deMicrofono", "deBocina"]) if (typeof o[k] === "string" && o[k].length <= 200) n[k] = o[k]; if (typeof o.volumen === "number" && o.volumen >= 0 && o.volumen <= 1) n.volumen = o.volumen; for (const k of ["camara", "microfono"]) if (n[k] !== this.ajustes[k]) this.#anotar(k, n[k] ? "prendida" : "apagada"); if (!n.microfono) { this.viva.apaga(); if (this.dicta) this.dictar(false); }
    if (typeof o.nombre === "string") n.nombre = o.nombre.trim().replace(/\s+/g, " ").slice(0, 40); if (typeof o.asistente === "string") n.asistente = o.asistente.trim().replace(/\s+/g, " ").slice(0, 24) || "ORIGEN"; this.ajustes = n; this.almacen.guardar("ajustes", n); this.#decir({ ajustes: n });
  }
  async pide(que, dato) { if (!Object.hasOwn(this.acciones, que)) return { error: "Eso no existe.", codigo: 404 }; try { return { dio: (await this.acciones[que](dato)) ?? null }; } catch (e) { if (e.codigo === undefined) console.error(que, e.message); return { error: e.message || "No se pudo.", codigo: e.codigo ?? 500 }; } }
}
module.exports = { App, AJUSTES, SE_ABREN };
