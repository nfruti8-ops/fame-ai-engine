// API de FAME prueba. Ejecuta el modelo en privado (127.0.0.1) y solo atiende mensajes cifrados para su llave pública.
// Sin base de datos: los chats viven en el teléfono y aquí no se guardan ni se registran. Solo atiende al teléfono dueño (ver «dueño»).
"use strict";
const http = require("http"), fs = require("fs"), path = require("path"), crypto = require("crypto"), { spawn } = require("child_process");
const WWW = process.env.WWW || path.join(__dirname, "www");
require(path.join(__dirname, "datos.js")); require(path.join(WWW, "motor.js")); require(path.join(WWW, "pq.js")); require(path.join(WWW, "cifrado.js")); // datos.js completo solo aquí; el público va sin fichas
const M = globalThis.Motor, SOCKET = process.env.SOCKET, PORT = SOCKET || +process.env.PORT || 8080, LLM = "http://127.0.0.1:8099";
const X = globalThis.Cifrado, ME = X.servidor(fs.readFileSync(process.env.LLAVE, "utf8").trim()), MODEL = process.env.MODELO;
const VISTA = process.env.VISTA && fs.existsSync(process.env.VISTA) ? process.env.VISTA : null; // sin este archivo todo funciona, menos ver fotos

// ---------------------------------------------------------------- modelo
const state = { phase: "encendiendo" };
let proceso = null, tardanzas = 0; // si el modelo se traba, se cierra y «start» lo vuelve a encender
const sleep = (ms) => new Promise((ok) => setTimeout(ok, ms));
async function start() {
  for (;;) {
    try {
      state.phase = "encendiendo";
      const p = spawn(process.env.LLAMA || "/app/llama-server", ["-m", MODEL, "--host", "127.0.0.1", "--port", "8099", "-c", "4096", "-np", "1", "-t", process.env.HILOS || "8",
        "--swa-full", "--reasoning", "off", "--cache-ram", "1024", ...(VISTA ? ["--mmproj", VISTA] : ["--no-mmproj"]), "--no-webui", "--no-slots"], { stdio: ["ignore", "ignore", "pipe"] });
      proceso = p; tardanzas = 0; let tail = ""; p.stderr.on("data", (d) => (tail = (tail + d).slice(-1500)));
      const dead = new Promise((_, no) => { p.on("error", no); p.on("exit", (c) => no(new Error("el modelo se cerró (" + c + ")"))); });
      dead.catch(() => {});
      try {
        for (;;) { if (await Promise.race([fetch(LLM + "/health").then((r) => r.ok, () => false), dead])) break; await Promise.race([sleep(300), dead]); }
        state.phase = "listo"; console.log("modelo listo");
        await dead;
      } catch (e) { p.kill("SIGKILL"); console.error(tail); throw e; }
    } catch (e) { state.phase = "error"; console.error("modelo:", e.message); await sleep(5000); }
  }
}
const llm = async (body) => {
  try {
    const r = await fetch(LLM + "/v1/chat/completions", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body), signal: AbortSignal.timeout(120000) });
    if (!r.ok) throw new Error("el modelo respondió " + r.status);
    const t = (await r.json()).choices[0].message.content; tardanzas = 0; return t;
  } catch (e) { if (e.name === "TimeoutError" && ++tardanzas >= 3) reanimar("tres respuestas seguidas sin llegar"); throw e; }
};
const reanimar = (por) => { console.error("reinicio el modelo:", por); proceso?.kill("SIGKILL"); };
(async () => { // un proceso vivo que ya no contesta también cuenta como caído
  for (let mal = 0; ; await sleep(+process.env.VIGILA || 20000)) {
    if (state.phase !== "listo") { mal = 0; continue; }
    mal = await fetch(LLM + "/health", { signal: AbortSignal.timeout(10000) }).then((r) => r.ok, () => false) ? 0 : mal + 1;
    if (mal >= 3) { mal = 0; reanimar("no da señales"); }
  }
})();
let line = Promise.resolve(), waiting = 0; // el modelo atiende de uno en uno
const queued = (job) => { waiting++; const r = line.then(job); line = r.catch(() => {}).then(() => { waiting--; }); return r; };

// ---------------------------------------------------------------- API
class Bad extends Error { constructor(code, text) { super(text); this.code = code; } }
const str = (v, max) => { if (typeof v !== "string" || v.length > max) throw new Bad(400, "petición no válida"); return v; };
const list = (v, max) => { if (!Array.isArray(v) || v.length > max) throw new Bad(400, "petición no válida"); return v; };
const when = (v, now) => (Number.isFinite(v) ? Math.min(v, now) : now);
const nivel = (o, claves) => { const r = {}; if (o && typeof o === "object") for (const k of claves) if ([0, 1, 2].includes(o[k])) r[k] = o[k]; return r; };
const ANIMO = ["carino", "celos", "alegria", "curiosidad", "confianza", "frustracion", "emocion", "energia", "interes"], TRATO = ["coqueteo", "romance", "sensual", "lenguaje"];
const TAREAS = { recordatorio: "que le recuerdes algo", investigar: "que investigues algo", publicar: "programar una publicación", recordar: "que guardes un recuerdo", olvidar: "que olvides algo" };
/**
 * Clave del modo íntimo. En el repositorio solo está su huella (scrypt), nunca la clave: quien la sabe la escribe en la app.
 * Comprobarla cuesta segundos a propósito, y hay un tope de intentos para todos juntos.
 */
const ACCESO = JSON.parse(fs.readFileSync(path.join(__dirname, "acceso.json"), "utf8")), sello = crypto.randomBytes(32), buenas = new Set();
const errores = { dueño: [], fuera: [] }; let turnoClave = Promise.resolve(); // cuentas aparte: un extraño que falla no le estorba al dueño
function clave(v, de = "dueño") {
  const c = str(v, 60).normalize("NFKC").trim().toUpperCase(), id = crypto.createHmac("sha256", sello).update(c).digest("hex");
  if (!c) return Promise.resolve(false);
  if (buenas.has(id)) return Promise.resolve(true);
  const r = turnoClave.then(() => new Promise((si, no) => {
    if (buenas.has(id)) return si(true);
    errores[de] = errores[de].filter((t) => Date.now() - t < 3600e3);
    if (errores[de].length >= 10) return no(new Bad(429, "Demasiados intentos con la clave. Espera una hora."));
    crypto.scrypt(c, Buffer.from(ACCESO.sal, "base64"), 32, { N: ACCESO.N, r: ACCESO.r, p: ACCESO.p, maxmem: 256 * ACCESO.N * ACCESO.r }, (e, h) => {
      if (e) return no(e);
      const bien = crypto.timingSafeEqual(h, Buffer.from(ACCESO.huella, "base64")); if (bien) buenas.add(id); else errores[de].push(Date.now()); si(bien);
    });
  }));
  turnoClave = r.catch(() => {}); return r;
}
/**
 * Servidor privado: atiende a un solo teléfono, el dueño. Cada teléfono crea al azar su «pase» y lo manda cifrado; aquí se guarda solo su huella.
 * El primero que llega queda como dueño. Otro teléfono toma su lugar con la clave (/v1/entrar). ABIERTO=1 lo desactiva para las pruebas.
 */
const CASA = process.env.CASA, ABIERTO = process.env.ABIERTO === "1" || !CASA, DUEÑO = CASA && path.join(CASA, "telefono");
let dueño = ""; if (!ABIERTO) { try { dueño = fs.readFileSync(DUEÑO, "utf8").trim(); } catch (e) { if (e.code !== "ENOENT") throw e; } }
const huella = (b) => { const p = typeof b.pase === "string" ? b.pase : ""; return /^[A-Za-z0-9_-]{40,60}$/.test(p) ? crypto.createHash("sha256").update(p).digest("hex") : ""; };
function mudar(h) { fs.writeFileSync(DUEÑO + ".nuevo", h + "\n", { mode: 0o600 }); fs.renameSync(DUEÑO + ".nuevo", DUEÑO); dueño = h; console.log("teléfono registrado"); }
function pasar(b) {
  if (ABIERTO) return; const h = huella(b);
  if (h && !dueño) mudar(h);
  if (!h || !crypto.timingSafeEqual(Buffer.from(h), Buffer.from(dueño))) throw new Bad(403, "Este servidor es privado.");
}
/** Nada de lo que llega se usa sin revisar: solo rol, texto y fecha. */
function chatFrom(b) {
  const now = Date.now(), ch = M.characters.find((c) => c.slug === b.personaje);
  if (!ch) throw new Bad(404, "ese personaje no existe");
  const messages = list(b.mensajes, 1000).map((m) => { if (m?.role !== "user" && m?.role !== "character") throw new Bad(400, "petición no válida"); return { role: m.role, text: str(m.text, 1200), at: when(m.at, now), visto: str(m.visto ?? "", 1500).trim(), menores: m.menores === true, sexual: m.sexual === true }; });
  const memories = list(b.recuerdos ?? [], 300).map((m) => ({ text: str(m?.text, 300), at: when(m.at, now), tipo: m.tipo === "resumen" ? "resumen" : "dato", stable: m.stable === true }));
  const evitar = list(b.evitar ?? [], 8).map((t) => str(t, 40).trim()).filter(Boolean), tarea = typeof b.tarea === "string" && Object.hasOwn(TAREAS, b.tarea) ? TAREAS[b.tarea] : null;
  return { ch, chat: { messages, memories, userName: str(b.nombre ?? "", 40), animo: nivel(b.animo, ANIMO), trato: nivel(b.trato, TRATO), evitar, tarea } };
}
const ready = () => { if (state.phase !== "listo") throw new Bad(503, "encendiendo"); if (waiting >= 6) throw new Bad(429, "Hay mucha gente chateando ahora. Intenta en un momento."); };
/** Cada conexión tiene un tope: un mensaje a la vez y 15 por minuto. */
const people = new Map();
async function fair(who, job) {
  const now = Date.now(), p = people.get(who) || { busy: false, at: [] };
  p.at = p.at.filter((t) => now - t < 60000);
  if (p.busy || p.at.length >= 15) throw new Bad(429, "Vas muy rápido. Espera un momento.");
  p.busy = true; p.at.push(now); people.delete(who); people.set(who, p); if (people.size > 5000) people.delete(people.keys().next().value);
  try { return await job(); } finally { p.busy = false; }
}
const routes = {
  /** Con la clave, este teléfono pasa a ser el dueño y el anterior deja de serlo. */
  "/v1/entrar": async (b, who) => { const h = huella(b); if (!h) throw new Bad(400, "petición no válida"); const si = await fair(who, () => clave(b.clave, "fuera")); if (si && !ABIERTO) mudar(h); return { valida: si }; },
  /** Espera hasta 20 s a que el modelo encienda. */
  "/v1/estado": async () => { for (let i = 0; i < 40 && state.phase !== "listo"; i++) await sleep(500); return { fase: state.phase }; },
  "/v1/preparar": async (b, who) => { const { ch, chat } = chatFrom(b); ready(); await fair(who, () => queued(() => M.warm(ch, chat, llm))); return {}; },
  "/v1/responder": async (b, who) => {
    const { ch, chat } = chatFrom(b), last = [];
    for (let i = chat.messages.length - 1; i >= 0 && chat.messages[i].role === "user"; i--) last.push(chat.messages[i].text);
    if (!last.length) throw new Bad(400, "no hay mensaje que contestar");
    if (last.some((t) => M.inspectInput(t).block)) throw new Bad(422, "ese contenido no está permitido");
    ready();
    chat.intimo = b.clave !== undefined && (await clave(b.clave));
    return { burbujas: (await fair(who, () => queued(() => M.reply(ch, chat, llm)))).bubbles };
  },
  /** El personaje escribe primero. Mismo cuerpo que «responder», pero sin nada pendiente de contestar. */
  "/v1/escribir": async (b, who) => {
    const { ch, chat } = chatFrom(b), last = chat.messages[chat.messages.length - 1];
    if (last?.role === "user") throw new Bad(400, "hay un mensaje sin contestar");
    // En crisis nadie inicia plática casual.
    if (chat.messages.some((m) => m.role === "user" && Date.now() - m.at < 24 * 3600e3 && M.isCrisis(m.text))) throw new Bad(409, "ahora no");
    ready();
    const motivo = M.MOTIVOS.includes(b.motivo) ? b.motivo : null, plan = str(b.plan ?? "", 300);
    return { burbujas: (await fair(who, () => queued(() => M.open(ch, chat, llm, Date.now(), motivo, plan)))).bubbles };
  },
  /** ¿La clave abre el modo íntimo? */
  "/v1/clave": async (b, who) => ({ valida: await fair(who, () => clave(b.clave)) }),
  /** Informe hecho solo con los extractos que trae el teléfono. Este servidor no tiene red. */
  "/v1/investigar": async (b, who) => {
    const pregunta = str(b.pregunta, 300).trim(), r = M.inspectInput(pregunta);
    const fuentes = list(b.fuentes, 6).map((f) => ({ titulo: str(f?.titulo ?? "", 300), sitio: str(f.sitio ?? "", 100), fecha: str(f.fecha ?? "", 60), texto: str(f.texto, 1500) }));
    if (!pregunta || !fuentes.length) throw new Bad(400, "petición no válida");
    if (r.block || r.flags.has("sexual")) throw new Bad(422, "ese tema no se puede investigar aquí");
    ready();
    const informe = await fair(who, () => queued(() => M.investigar(pregunta, fuentes, llm)));
    if (!informe) throw new Bad(409, "Las fuentes no alcanzan para contestar eso.");
    return informe;
  },
  /** Qué se ve en una foto, o en unos momentos de un video. No se guarda nada: la descripción vuelve al teléfono. */
  "/v1/ver": async (b, who) => {
    const imagenes = list(b.imagenes, 4).map((i) => { if (!/^\/9j\/[A-Za-z0-9+/]+={0,2}$/.test(str(i, 400000))) throw new Bad(400, "petición no válida"); return i; }); // solo JPEG
    if (!imagenes.length) throw new Bad(400, "petición no válida");
    if (!VISTA) throw new Bad(501, "Este servidor todavía no puede ver fotos.");
    ready();
    const v = await fair(who, () => queued(() => M.mirar(imagenes, b.video === true, llm)));
    if (v.menores && v.sexual) throw new Bad(422, "ese contenido no está permitido");
    return v;
  },
  /** Lo importante de una etapa de la plática. */
  "/v1/resumir": async (b, who) => { const { ch, chat } = chatFrom(b); ready(); return { puntos: await fair(who, () => queued(() => M.resumir(ch, chat.messages.slice(-60), llm))) }; },
};
const FILES = { "/": ["index.html", "text/html"], "/index.html": ["index.html", "text/html"], "/estilo.css": ["estilo.css", "text/css"], "/datos.js": ["datos.js", "text/javascript"], "/motor.js": ["motor.js", "text/javascript"], "/app.js": ["app.js", "text/javascript"], "/cifrado.js": ["cifrado.js", "text/javascript"], "/pq.js": ["pq.js", "text/javascript"], "/viejo.js": ["viejo.js", "text/javascript"] };
/** Una petición alterada no se abre, y una grabada no se puede repetir. */
const used = new Set();
async function open(sealed, url) {
  try {
    const m = await ME.abrir(sealed, url);
    if (used.has(m.id)) throw new Error("repetida");
    used.add(m.id); if (used.size > 50000) used.delete(used.values().next().value);
    return m;
  } catch { throw new Bad(401, "llave"); }
}
async function read(req) {
  let s = 0; const parts = [];
  for await (const c of req) { if ((s += c.length) > 800000) throw new Bad(413, "demasiado grande"); parts.push(c); }
  return Buffer.concat(parts).toString("latin1");
}
/** Todo lo que pasa después de abrir el mensaje, errores incluidos, vuelve cifrado. */
async function answer(url, { text, quien }) {
  const t = Date.now();
  try {
    let b = null; try { b = JSON.parse(text); } catch { /* abajo */ }
    if (!b || typeof b !== "object") throw new Bad(400, "petición no válida");
    if (url !== "/v1/entrar") pasar(b);
    const cuerpo = await routes[url](b, quien);
    if (url === "/v1/responder" || url === "/v1/escribir") console.log(new Date().toISOString().slice(11, 19), "mensaje contestado en", ((Date.now() - t) / 1000).toFixed(1), "s"); // sin contenido
    return { estado: 200, cuerpo };
  } catch (e) {
    if (e instanceof Bad) return { estado: e.code, cuerpo: { error: e.message } };
    console.error(url, e.message); return { estado: 502, cuerpo: { error: "el modelo no pudo contestar" } };
  }
}
const server = http.createServer(async (req, res) => {
  const url = req.url.split("?")[0], json = (code, o) => res.writeHead(code, { "Content-Type": "application/json; charset=utf-8" }).end(JSON.stringify(o));
  // La APK abre la página desde el teléfono (origen «null»). Sin cookies y con todo cifrado, permitir cualquier origen no regala nada.
  for (const [k, v] of Object.entries({ "Access-Control-Allow-Origin": "*", "X-Content-Type-Options": "nosniff", "Referrer-Policy": "no-referrer", "X-Frame-Options": "DENY", "Cache-Control": "no-store" })) res.setHeader(k, v);
  try {
    if (req.method === "OPTIONS") return res.writeHead(204).end();
    if (req.method === "GET" && url === "/conexion.json") return json(200, { v: 2, ...ME.publica }); // solo datos públicos
    if (req.method === "GET") { const f = Object.hasOwn(FILES, url) && FILES[url]; if (!f) throw new Bad(404, "no existe"); return res.writeHead(200, { "Content-Type": f[1] + "; charset=utf-8" }).end(fs.readFileSync(path.join(WWW, f[0]))); }
    if (req.method !== "POST" || !Object.hasOwn(routes, url)) throw new Bad(404, "no existe");
    const m = await open(await read(req), url);
    const out = await X.responder(m.ses, JSON.stringify(await answer(url, m)), url, m.id);
    res.writeHead(200, { "Content-Type": "text/plain" }).end(out);
  } catch (e) {
    if (!(e instanceof Bad)) console.error(url, e.message); // nunca el texto de los mensajes
    if (e.code === 413) res.setHeader("Connection", "close"); // quedó cuerpo sin leer
    if (!res.headersSent) json(e instanceof Bad ? e.code : 502, { error: e instanceof Bad ? e.message : "el modelo no pudo contestar" });
  }
});
server.requestTimeout = 0;
if (SOCKET) fs.rmSync(SOCKET, { force: true });
server.listen(PORT, () => { if (SOCKET) fs.chmodSync(SOCKET, 0o600); console.log("escuchando"); });
start();
process.on("SIGTERM", () => process.exit(0));
