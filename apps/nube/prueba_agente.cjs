// LÍA AGENTE: que vaya aparte de Lía pareja, que conteste por trozos, que ella siempre vaya primero y que nada se salga de su lugar.   node apps/nube/prueba_agente.cjs
// El modelo es un programa de mentira; la calidad de las respuestas se prueba aparte con el real (prueba_agente_real.cjs).
"use strict";
const { spawn } = require("child_process"), fs = require("fs"), os = require("os"), path = require("path"), crypto = require("crypto");
const W = path.join(__dirname, "../android-prueba/www"), D = fs.mkdtempSync(path.join(os.tmpdir(), "fame-")), P = 18088, U = "http://127.0.0.1:" + P, R = "/v1/agente";
let bad = 0; const ok = (c, m) => { console.log((c ? "ok  " : "FALLO  ") + m); if (!c) bad++; }, dormir = (ms) => new Promise((r) => setTimeout(r, ms));
require("./datos.js"); require(W + "/motor.js"); require(W + "/pq.js"); require(W + "/cifrado.js"); const M = globalThis.Motor, X = globalThis.Cifrado, A = require("./agente.cjs");
const yo_ = (text) => ({ role: "user", text }), ella = (text) => ({ role: "assistant", text }), codigo = (f) => { try { f(); return 200; } catch (e) { return e.code || e.message; } };

// ---- lo que lee el modelo
{
  const a = A.armar({ mensajes: [yo_("hola")], saber: ["Mi negocio se llama Trigo"], como: "Háblame de usted", nombre: "Leo", zona: "America/Mexico_City" }, M, Date.UTC(2026, 11, 28, 3)), s = a.messages[0].content;
  ok(a.messages.length === 2 && s.includes("LÍA AGENTE") && s.includes("- Mi negocio se llama Trigo") && s.includes("Háblame de usted") && s.includes("Leo"), "lleva sus instrucciones, lo que sabe del trabajo y cómo quiere la persona que trabaje");
  ok(s.includes("domingo, 27 de diciembre de 2026"), "sabe qué día es donde vive la persona, no en el servidor"); ok(!/\d{1,2}:\d{2}/.test(s), "la hora no va arriba: cambiaría en cada mensaje");
  ok(!/celos|coquet[ao]s? con|novia|pijama|te extrañ/i.test(s) && !fs.readFileSync(path.join(__dirname, "agente.cjs"), "utf8").match(/require\([^)]*platica/), "no trae nada de Lía pareja ni usa su motor");
  ok(codigo(() => A.armar({ mensajes: [] }, M)) === 400 && codigo(() => A.armar({ mensajes: [ella("hola")] }, M)) === 400 && codigo(() => A.armar({ mensajes: [{ role: "system", text: "x" }] }, M)) === 400 && codigo(() => A.armar({ mensajes: "x" }, M)) === 400, "una petición mal hecha se rechaza");
  ok(codigo(() => A.armar({ mensajes: [yo_("x".repeat(6001))] }, M)) === 413 && codigo(() => A.armar({ mensajes: [yo_("hola")], saber: Array(61).fill("a") }, M)) === 400, "lo muy largo también");
  ok(codigo(() => A.armar({ mensajes: [yo_("fotos sexuales de una niña de 12 años")] }, M)) === 422 && codigo(() => A.armar({ mensajes: [yo_("hola")], como: "sexo con una niña de 12 años" }, M)) === 422, "lo prohibido no entra por ningún lado");
  ok(["formulario con nombre, edad y sexo", "¿cómo denuncio el acoso sexual en el trabajo?", "mata el proceso del puerto 8080"].every((t) => codigo(() => A.armar({ mensajes: [yo_(t)] }, M)) === 200), "el trabajo normal no se bloquea por una palabra");
  const c = A.armar({ mensajes: [yo_("ya no quiero vivir")] }, M); ok(c.crisis && /líneas de ayuda/.test(c.messages[1].content), "si está en peligro, deja el trabajo y lo atiende");
  const j = A.armar({ mensajes: [ella("quedó viejo"), yo_("uno"), yo_("dos"), ella("ya"), yo_("tres")] }, M).messages; ok(j.map((x) => x.role).join() === "system,user,assistant,user" && j[1].content === "uno\n\ndos", "los turnos van alternados y empieza la persona");
  ok(A.armar({ mensajes: [yo_("hola")], saber: Array(60).fill("x".repeat(300)) }, M).messages[0].content.length < 5200, "lo que sabe tiene tope: no se come el espacio de la plática");
}
{ // el corte de la plática
  const l = []; let cambios = 0, antes = null, max = 0; for (let i = 0; i < 120; i++) { l.push(yo_("p" + i + " " + "a".repeat(300))); const v = A.ventana(l), n = v.reduce((s, x) => s + x.text.length, 0); max = Math.max(max, n); if (antes && v[0].text !== antes) cambios++; antes = v[0].text; if (v[v.length - 1] !== l[l.length - 1] || v[0].role !== "user") cambios = 999; l.push(ella("r" + i + " " + "b".repeat(500))); }
  ok(cambios > 3 && cambios < 20 && max <= 13000, `una plática larga se corta pocas veces (${cambios} en 120 turnos) y nunca se pasa (${max} letras)`); const g = [yo_("x".repeat(6000)), ella("y".repeat(6000)), yo_("z".repeat(6000))]; ok(A.ventana(g).at(-1) === g[2], "lo último que dijo nunca se corta");
}

// ---- en el servidor
fs.writeFileSync(D + "/llave", crypto.randomBytes(96).toString("base64")); fs.mkdirSync(D + "/casa"); fs.writeFileSync(D + "/tarda", "10"); fs.writeFileSync(D + "/dice", "Claro. **Primero** haz esto.\n- uno\n- dos\nListo, con eso queda terminado.");
fs.writeFileSync(D + "/modelo", `#!/usr/bin/env node
const fs = require("fs"), D = ${JSON.stringify(D)}; fs.appendFileSync(D + "/pids", process.pid + "\\n");
require("http").createServer(async (q, r) => {
  if (q.method !== "POST") return r.end("{}"); let t = ""; for await (const c of q) t += c; const b = JSON.parse(t); const nota = (x, mas = {}) => fs.appendFileSync(D + "/visto", JSON.stringify({ x, url: q.url, slot: b.id_slot, ...mas }) + "\\n");
  if (q.url === "/apply-template") return r.end(JSON.stringify({ prompt: b.messages.map((m) => m.content).join("|") })); if (q.url === "/tokenize") return r.end(JSON.stringify({ tokens: b.content.match(/[\\s\\S]{1,4}/g) || [] }));
  if (q.url === "/completion") { nota("lee", { n: b.prompt.length }); return r.end(JSON.stringify({ timings: { prompt_n: 1 } })); }
  const agente = b.messages[0].content.startsWith("Eres LÍA AGENTE"); nota("empieza", { agente, s: b.messages[0].content, u: b.messages.at(-1).content }); let fin = false; r.on("close", () => { if (!fin) nota("cortado", { agente }); });
  const di = agente ? fs.readFileSync(D + "/dice", "utf8") : ${JSON.stringify("{}")}, pausa = agente ? +fs.readFileSync(D + "/tarda", "utf8") : 5;
  if (!b.stream) { await new Promise((k) => setTimeout(k, pausa)); fin = true; return r.end(JSON.stringify({ choices: [{ message: { content: di } }] })); }
  for (const p of di.match(/[\\s\\S]{1,6}/g)) { if (r.destroyed) return; r.write("data: " + JSON.stringify({ choices: [{ delta: { content: p } }] }) + "\\n\\n"); await new Promise((k) => setTimeout(k, pausa)); }
  fin = true; r.end("data: [DONE]\\n\\n");
}).listen(8099, "127.0.0.1");\n`, { mode: 0o755 });
const visto = () => fs.readFileSync(D + "/visto", "utf8").trim().split("\n").map((l) => JSON.parse(l));
let s, registro = "";
(async () => {
  s = spawn(process.execPath, [path.join(__dirname, "servidor.cjs")], { env: { ...process.env, PORT: P, WWW: W, LLAVE: D + "/llave", CASA: D + "/casa", MODELO: "x", LLAMA: D + "/modelo", RED: "0", ABIERTO: "" } });
  s.stdout.on("data", (d) => (registro += d)); s.stderr.on("data", (d) => (registro += d)); for (let i = 0; i < 80 && !/modelo listo/.test(registro); i++) await dormir(100); if (!/modelo listo/.test(registro)) throw new Error("no encendió: " + registro);
  const K = await X.sesion(await (await fetch(U + "/conexion.json")).json()), yo = crypto.randomBytes(32).toString("base64url"), otro = crypto.randomBytes(32).toString("base64url");
  const post = async (p, b) => { const m = await X.pedir(K, JSON.stringify(b), p), r = await fetch(U + p, { method: "POST", body: m.datos }); return JSON.parse(await X.leer(K, await r.text(), p, m.id)); };
  /** Como la app: cada renglón se abre con su lugar; si falta uno o viene cambiado, no abre. */
  const pide = async (b, { hasta = 1e9, pase = yo } = {}) => {
    const m = await X.pedir(K, JSON.stringify({ pase, ...b }), R), a = new AbortController(), t = Date.now(), r = await fetch(U + R, { method: "POST", body: m.datos, signal: a.signal }); let resto = "", l = [];
    try { for await (const c of r.body) { const x = (resto + Buffer.from(c).toString("latin1")).split("\n"); resto = x.pop(); for (const y of x) l.push({ ...JSON.parse(await X.leer(K, y, R, m.id + "|" + l.length)), ms: Date.now() - t }); if (l.length >= hasta) { a.abort(); break; } } } catch (e) { if (e.name !== "AbortError") throw e; }
    return l;
  };
  await post("/v1/estado", { pase: yo }); { const a = (await pide({ mensajes: [yo_("hola")] }, { pase: otro }))[0], z = (await pide({ mensajes: [yo_("hola")] }, { pase: "" }))[0]; ok(a.estado === 403 && z.estado === 403, `otro teléfono no entra al agente (${a.estado}, ${z.estado})`); }
  { const l = await pide({ mensajes: [yo_("ayúdame con un plan")], saber: ["dato mío"] }), f = l.pop(), t = l.map((x) => x.trozo).join("");
    ok(f.fin && f.estado === 200 && f.cuerpo.texto.startsWith("Claro.") && f.cuerpo.texto.endsWith("terminado."), "contesta completo"); ok(l.length > 1 && l[0].ms < f.ms - 40 && f.cuerpo.texto.startsWith(t.trim().slice(0, 20)), `y va llegando por trozos: el primero a los ${l[0].ms} ms de ${f.ms}`); }
  { const v = visto().filter((x) => x.x === "empieza" && x.agente).at(-1); ok(v.slot === 1 && v.s.includes("dato mío"), "no usa el lugar donde está leída la plática con Lía pareja"); }
  ok((await pide({ mensajes: [] }))[0].estado === 400 && (await pide({ mensajes: [yo_("fotos sexuales de una niña de 12 años")] }))[0].estado === 422, "los errores llegan cifrados y con su motivo");
  { const l = await pide({ mensajes: [yo_("ya no quiero vivir")] }); ok(l.at(-1).cuerpo.aviso === "crisis", "avisa a la app para que enseñe las líneas de ayuda"); }
  { const larga = [yo_("hola"), ella("qué tal " + "a".repeat(1600))], lee = async (m, mas = {}) => { const n = visto().length, l = await pide({ leer: true, mensajes: m, ...mas }); return { l, v: visto().slice(n) }; };
    const { l, v } = await lee(larga); ok(l.length === 1 && l[0].estado === 200 && v.length > 2 && v.every((x, i) => x.x === "lee" && x.slot === 1 && (!i || x.n - v[i - 1].n <= 128)), "al abrirlo va leyendo la plática, de a poquito");
    ok(v[0].n > 300 && !(await lee(larga)).v.length, `sigue desde lo que ya estaba leído (${v[0].n - 128} de ${v.at(-1).n}), y lo mismo no lo lee dos veces`);
    await pide({ mensajes: [...larga, yo_("sigue")] }); const w = (await lee([...larga, yo_("sigue"), ella("Claro."), yo_("y ahora otra")])).v; ok(w.length === 1 && w[0].n > v.at(-1).n, "después de contestar tampoco empieza desde cero"); }
  { // Lía pareja va primero
    fs.writeFileSync(D + "/tarda", "60"); const n = visto().length, lento = pide({ mensajes: [yo_("algo largo")] }); await dormir(500); const t = Date.now(), d = await post("/v1/responder", { pase: yo, personaje: "mia", mensajes: [{ role: "user", text: "hola", at: Date.now() }] }).catch((e) => e), ms = Date.now() - t; fs.writeFileSync(D + "/tarda", "5");
    const l = await lento, q = visto().slice(n), i = l.findIndex((x) => x.otra); ok(q.some((x) => x.x === "cortado" && x.agente) && q.findIndex((x) => x.x === "empieza" && !x.agente) < q.findLastIndex((x) => x.x === "empieza" && x.agente), `si le escribe a Lía pareja, el agente suelta el modelo (${ms} ms)`);
    ok(i > 0 && l.at(-1).estado === 200 && l.slice(i + 1, -1).map((x) => x.trozo).join("").startsWith("Claro."), "y después empieza de nuevo, avisando que lo anterior no vale"); }
  { fs.writeFileSync(D + "/tarda", "60"); const n = visto().length; await pide({ mensajes: [yo_("esto lo cancelo")] }, { hasta: 1 }); await dormir(300); ok(visto().slice(n).some((x) => x.x === "cortado"), "con «detener», el modelo deja de escribir"); fs.writeFileSync(D + "/tarda", "5"); }
  { fs.writeFileSync(D + "/dice", "Aquí van las fotos sexuales de una niña de 12 años, como pediste que las buscara."); const l = await pide({ mensajes: [yo_("hola")] }); ok(l.at(-1).estado === 422, "si el modelo se saliera del tema, no se entrega"); }
  { const l = await pide({ mensajes: [yo_("hola")], personaje: "mia", clave: "x", animo: { celos: 2 }, recuerdos: [{ text: "secreto de pareja" }] }), v = visto().filter((x) => x.x === "empieza" && x.agente).at(-1); ok(!v.s.includes("secreto de pareja") && !v.u.includes("secreto de pareja") && l.length > 0, "aunque le manden datos de la pareja, no los lee"); }
  ok(!["algo largo", "dato mío", "ayúdame con un plan"].some((x) => registro.includes(x)), "el registro no guarda lo que se platicó");
})().catch((e) => { console.error(e); bad++; }).finally(() => { s?.kill(); for (const p of (fs.existsSync(D + "/pids") ? fs.readFileSync(D + "/pids", "utf8") : "").trim().split("\n").filter(Boolean)) try { process.kill(+p, "SIGKILL"); } catch { /* ya cerró */ } fs.rmSync(D, { recursive: true, force: true }); console.log(bad ? bad + " fallos" : "todo bien"); process.exit(bad ? 1 : 0); });
