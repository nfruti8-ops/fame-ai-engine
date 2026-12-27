// ---- cliente
const RUTA = "/v1/api";
class FameError extends Error { constructor(codigo, texto) { super(texto); this.name = "FameError"; this.codigo = codigo; } }
/** El código que da la app trae la dirección del servidor, la llave y la huella del servidor. Trátalo como una contraseña. */
function abrirCodigo(codigo) {
  const m = /^fame1_([A-Za-z0-9_-]+)$/.exec(String(codigo || "").trim()); let o = null;
  if (m) try { o = JSON.parse(new TextDecoder().decode(Uint8Array.from(atob(m[1].replace(/-/g, "+").replace(/_/g, "/")), (c) => c.charCodeAt(0)))); } catch { /* abajo */ }
  if (!o || !/^https?:\/\/[^\s/]+$/.test(o.u) || !/^fame_[A-Za-z0-9_-]{43}$/.test(o.l) || !/^[0-9a-f]{64}$/.test(o.h)) throw new FameError(400, "El código de conexión no es válido. Cópialo completo desde la app.");
  return o;
}
async function huellaDe(p) {
  const raw = (s) => Uint8Array.from(atob(s), (c) => c.charCodeAt(0)), a = raw(p.kem), b = raw(p.x), t = new Uint8Array(a.length + b.length); t.set(a); t.set(b, a.length);
  return [...new Uint8Array(await globalThis.crypto.subtle.digest("SHA-256", t))].map((x) => x.toString(16).padStart(2, "0")).join("");
}
class Fame {
  constructor(codigo, { espera = 240000 } = {}) { this.c = abrirCodigo(codigo); this.espera = espera; this.publica = null; }
  /** La primera vez pide las llaves públicas y comprueba que sean de tu servidor. Si alguien se puso en medio, no se manda nada. */
  async conectar() {
    if (this.publica) return this.publica; let p;
    try { const r = await fetch(this.c.u + "/conexion.json", { signal: AbortSignal.timeout(15000), redirect: "error" }); p = await r.json(); } catch { throw new FameError(0, "No hay conexión con el servidor."); }
    if (p.v !== 2 || (await huellaDe(p)) !== this.c.h) throw new FameError(495, "El servidor no es el de este código. No se mandó nada.");
    return (this.publica = p);
  }
  async pedir(comando, datos = {}) {
    const ses = await Cifrado.sesion(await this.conectar()), m = await Cifrado.pedir(ses, JSON.stringify({ ...datos, comando, llave: this.c.l }), RUTA); let j;
    try {
      const r = await fetch(this.c.u + RUTA, { method: "POST", headers: { "Content-Type": "text/plain" }, body: m.datos, signal: AbortSignal.timeout(this.espera), redirect: "error" }), t = await r.text();
      if (r.status === 404) throw new FameError(404, "El servidor todavía no tiene la versión con llaves."); j = JSON.parse(await Cifrado.leer(ses, t, RUTA, m.id));
    } catch (e) { if (e instanceof FameError) throw e; throw new FameError(0, e.name === "TimeoutError" ? "Tardó demasiado." : "No hay conexión con el servidor."); }
    if (j.estado !== 200) throw new FameError(j.estado, j.cuerpo?.error || "Algo falló."); return j.cuerpo;
  }
  comandos() { return this.pedir("comandos"); }
  texto(pregunta, mas = {}) { return this.pedir("texto", { ...mas, pregunta }); }
  razonar(pregunta) { return this.pedir("razonar", { pregunta }); }
  pareja(mensajes, mas = {}) { return this.pedir("pareja", { ...mas, mensajes: typeof mensajes === "string" ? [{ role: "user", text: mensajes }] : mensajes }); }
  resumir(texto, forma = "corto") { return this.pedir("resumir", { texto, forma }); }
  traducir(texto, idioma) { return this.pedir("traducir", { texto, idioma }); }
  corregir(texto) { return this.pedir("corregir", { texto }); }
  clasificar(texto, opciones) { return this.pedir("clasificar", { texto, opciones }); }
  extraer(texto, campos) { return this.pedir("extraer", { texto, campos }); }
  ideas(tema, cuantas = 5) { return this.pedir("ideas", { tema, cuantas }); }
  ver(imagen) { return this.pedir("ver", { imagen }); }
  voz(texto, siente = "calma") { return this.pedir("voz", { texto, siente }); }
  imagen(datos) { return this.pedir("imagen", datos); }
  video(datos) { return this.pedir("video", datos); }
}
/** El audio llega sin encabezado; con esto cualquier reproductor lo abre. */
function aWav(pcm, hz) { const h = Buffer.alloc(44); h.write("RIFF", 0); h.writeUInt32LE(36 + pcm.length, 4); h.write("WAVEfmt ", 8); h.writeUInt32LE(16, 16); h.writeUInt16LE(1, 20); h.writeUInt16LE(1, 22); h.writeUInt32LE(hz, 24); h.writeUInt32LE(hz * 2, 28); h.writeUInt16LE(2, 32); h.writeUInt16LE(16, 34); h.write("data", 36); h.writeUInt32LE(pcm.length, 40); return Buffer.concat([h, pcm]); }
/**
 * Puente: para apps hechas en otro lenguaje o que ya hablan el formato de chat de OpenAI. Escucha solo en este equipo y cifra lo que sale.
 * «model» elige el comando: texto, razonar o pareja.
 */
function puente(fame, puerto = 8787) {
  const http = require("http"), dice = (res, code, o) => res.writeHead(code, { "Content-Type": "application/json; charset=utf-8" }).end(JSON.stringify(o)), falla = (res, e) => dice(res, e.codigo >= 400 ? e.codigo : 502, { error: { message: e.message, type: "fame", code: e.codigo ?? null } });
  return new Promise((listo, mal) => {
    const s = http.createServer(async (req, res) => {
      try {
        if (!/^(127\.0\.0\.1|localhost)(:\d+)?$/.test(req.headers.host || "") || req.headers.origin) return dice(res, 403, { error: { message: "Solo para programas de este equipo." } }); // una página web no debe poder usar tu llave
        const url = req.url.split("?")[0]; let t = ""; for await (const c of req) { t += c; if (t.length > 800000) return dice(res, 413, { error: { message: "Es demasiado grande." } }); }
        if (req.method === "GET" && url === "/v1/models") return dice(res, 200, { object: "list", data: (await fame.comandos()).puede.filter((x) => ["texto", "razonar", "pareja"].includes(x)).map((id) => ({ id, object: "model", owned_by: "fame" })) });
        if (req.method !== "POST") return dice(res, 404, { error: { message: "No existe." } });
        let b; try { b = JSON.parse(t); } catch { return dice(res, 400, { error: { message: "El cuerpo no es JSON." } }); }
        const directo = /^\/v1\/comando\/([a-z]+)$/.exec(url); if (directo) return dice(res, 200, await fame.pedir(directo[1], b));
        if (url !== "/v1/chat/completions") return dice(res, 404, { error: { message: "No existe." } });
        if (b.stream) return dice(res, 400, { error: { message: "Este puente contesta completo: usa stream: false." } });
        const plano = (m) => (Array.isArray(m.content) ? m.content.filter((x) => x.type === "text").map((x) => x.text).join("\n") : String(m.content ?? "")), l = Array.isArray(b.messages) ? b.messages : [], modo = l.filter((m) => m.role === "system" || m.role === "developer").map(plano).join("\n"), p = l.filter((m) => m.role === "user" || m.role === "assistant"), u = p[p.length - 1], cual = ["razonar", "pareja"].includes(b.model) ? b.model : "texto"; let sale;
        if (u?.role !== "user") return dice(res, 400, { error: { message: "El último mensaje debe ser de la persona." } });
        if (cual === "pareja") sale = (await fame.pareja(p.slice(-40).map((m) => ({ role: m.role === "assistant" ? "character" : "user", text: plano(m) })))).burbujas.join("\n");
        else if (cual === "razonar") { const r = await fame.razonar(plano(u)); sale = r.pasos.map((x, i) => `${i + 1}. ${x}`).join("\n") + "\n\n" + r.respuesta; }
        else sale = (await fame.texto(plano(u), { mensajes: p.slice(0, -1).slice(-20).map((m) => ({ role: m.role, text: plano(m) })), ...(modo ? { instrucciones: modo } : {}) })).texto;
        dice(res, 200, { id: "fame-" + Date.now(), object: "chat.completion", created: Math.floor(Date.now() / 1000), model: cual, choices: [{ index: 0, message: { role: "assistant", content: sale }, finish_reason: "stop" }] });
      } catch (e) { falla(res, e); }
    });
    s.on("error", mal); s.listen(puerto, "127.0.0.1", () => listo(s));
  });
}
if (typeof module === "object" && module.exports) module.exports = { Fame, FameError, puente, aWav };
else globalThis.Fame = Fame;
if (typeof require === "function" && typeof module === "object" && require.main === module) (async () => {
  const [que, ...resto] = process.argv.slice(2), codigo = process.env.FAME_CODIGO;
  if (!que || !codigo) { console.log("Uso:  FAME_CODIGO=fame1_…  node fame-api.cjs comandos\n      node fame-api.cjs texto \"tu pregunta\"\n      node fame-api.cjs razonar | pareja | corregir | resumir | ideas \"…\"\n      node fame-api.cjs traducir \"hola\" inglés\n      node fame-api.cjs voz \"Hola\" saludo.wav\n      node fame-api.cjs ver foto.jpg\n      node fame-api.cjs puente [puerto]"); process.exit(que ? 1 : 0); }
  const f = new Fame(codigo), fs = require("fs");
  if (que === "puente") { const p = +resto[0] || 8787; await puente(f, p); return console.log(`Listo en http://127.0.0.1:${p}/v1  (model: texto, razonar o pareja)`); }
  if (que === "voz") { const r = await f.voz(resto[0]); fs.writeFileSync(resto[1] || "voz.wav", aWav(Buffer.from(r.pcm, "base64"), r.hz)); return console.log("guardado"); }
  if (que === "ver") return console.log((await f.ver(fs.readFileSync(resto[0]).toString("base64"))).descripcion);
  if (!["comandos", "texto", "razonar", "pareja", "corregir", "resumir", "ideas", "traducir"].includes(que)) throw new FameError(404, "Ese comando no se usa así. Mira docs/LLAVES.md.");
  console.log(JSON.stringify(await f[que](...resto), null, 2));
})().catch((e) => { console.error(e.message); process.exit(1); });
