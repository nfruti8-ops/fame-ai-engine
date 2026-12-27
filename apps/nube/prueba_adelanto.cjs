// Leer antes de que haga falta: el chat y la llamada tienen cada uno su lugar en el modelo, y leer por adelantado nunca hace esperar a nadie.   node apps/nube/prueba_adelanto.cjs
// El modelo es un programa de mentira que anota qué le piden y en qué lugar. Los tiempos de verdad se miden aparte.
"use strict";
const { spawn } = require("child_process"), fs = require("fs"), os = require("os"), path = require("path"), crypto = require("crypto");
const D = fs.mkdtempSync(path.join(os.tmpdir(), "fame-")), P = 18088, U = "http://127.0.0.1:" + P; require("./cliente/fame-api.cjs"); const X = globalThis.Cifrado;
let bad = 0; const ok = (c, m) => { console.log((c ? "ok  " : "FALLO  ") + m); if (!c) bad++; }, dormir = (ms) => new Promise((r) => setTimeout(r, ms));
fs.writeFileSync(D + "/llave", crypto.randomBytes(96).toString("base64")); fs.mkdirSync(D + "/casa"); fs.writeFileSync(D + "/visto", ""); const tarda = (ms, paso = 5) => fs.writeFileSync(D + "/tarda", ms + " " + paso); tarda(0);
fs.writeFileSync(D + "/modelo", `#!/usr/bin/env node
const fs = require("fs"), D = ${JSON.stringify(D)}; fs.appendFileSync(D + "/pids", process.pid + "\\n");
const fichas = (t) => (t.match(/[^]{1,3}/g) || []).map((x) => [...x].reduce((a, c) => a * 131 + c.charCodeAt(0), 7));
require("http").createServer(async (q, r) => {
  if (q.method !== "POST") return r.end("{}"); let t = ""; for await (const c of q) t += c; const b = JSON.parse(t), da = (x) => r.end(JSON.stringify(x)), [ms, paso] = fs.readFileSync(D + "/tarda", "utf8").split(" ").map(Number);
  if (q.url === "/apply-template") return da({ prompt: b.messages.map((m) => m.role + ": " + m.content).join("\\n") }); if (q.url === "/tokenize") return da({ tokens: fichas(b.content) });
  const u = b.messages ? b.messages[b.messages.length - 1].content : "", todo = b.messages ? fichas(b.messages.map((m) => m.role + ": " + m.content).join("\\n")).length : b.prompt.length;
  const nota = (x) => fs.appendFileSync(D + "/visto", JSON.stringify({ x, r: q.url, slot: b.id_slot, n: todo, solo: b.max_tokens === 1, tel: u.includes("hablando por teléfono"), a: Date.now() }) + "\\n"); nota("empieza");
  let fin = false; r.on("close", () => { if (!fin) nota("cortado"); }); await new Promise((k) => setTimeout(k, b.messages ? ms : paso)); if (r.destroyed) return; fin = true; nota("termina");
  const timings = { cache_n: 0, prompt_n: todo, predicted_n: 1 }; if (!b.messages) return da({ content: "", timings });
  da({ choices: [{ message: { content: u.includes("hablando por teléfono") ? "[calma] Aquí ando en la casa, y ya casi me duermo.\\n" : "siento: calma\\n> aquí en la casa\\n> ya casi me duermo\\n> y tú qué onda?\\n" } }], timings });
}).listen(8099, "127.0.0.1");\n`, { mode: 0o755 });
let registro = ""; const s = spawn(process.execPath, [path.join(__dirname, "servidor.cjs")], { env: { ...process.env, PORT: P, WWW: path.join(__dirname, "../android-prueba/www"), LLAVE: D + "/llave", CASA: D + "/casa", MODELO: "x", VISTA: D + "/llave", LLAMA: D + "/modelo", RED: "0", CALMA: "200", ABIERTO: "" } });
s.stdout.on("data", (d) => (registro += d)); s.stderr.on("data", (d) => (registro += d));
const visto = () => fs.readFileSync(D + "/visto", "utf8").trim().split("\n").filter(Boolean).map((l) => JSON.parse(l)), pasos = (l) => l.filter((v) => v.r === "/completion" && v.x === "empieza");
const hasta = async (f, ms = 14000) => { for (const t = Date.now(); Date.now() - t < ms; await dormir(50)) if (f()) return true; return false; };
(async () => {
  if (!(await hasta(() => /modelo listo/.test(registro)))) throw new Error("no encendió: " + registro);
  const K = await X.sesion(await (await fetch(U + "/conexion.json")).json()), yo = crypto.randomBytes(32).toString("base64url"), T = Date.now();
  const post = async (p, b) => { const m = await X.pedir(K, JSON.stringify({ pase: yo, ...b }), p), r = await fetch(U + p, { method: "POST", headers: { "Content-Type": "text/plain" }, body: m.datos }); return JSON.parse(await X.leer(K, await r.text(), p, m.id)); };
  const msj = Array.from({ length: 40 }, (_, i) => ({ role: i % 2 ? "character" : "user", text: (i % 2 ? "yo aquí en la cafetería " : "hola qué tal tu día ") + i, at: T - (60 - i) * 60000 })), con = (...l) => ({ personaje: "mia", nombre: "Leo", recuerdos: [], mensajes: [...msj, ...l.map((t, i) => ({ role: i % 2 ? "character" : "user", text: t, at: T - 9000 + i * 1000 }))] });
  await post("/v1/estado", {}); const uno = await post("/v1/responder", con("qué haces")); let v = visto().filter((y) => y.r !== "/completion"), n0 = visto().length;
  ok(uno.estado === 200 && v[v.length - 1].slot === 0 && !v[v.length - 1].tel, "el chat tiene su lugar");
  const sigue = con("qué haces", "aquí en la casa"); sigue.mensajes.push({ role: "character", text: "ya casi me duermo", at: T }, { role: "character", text: "y tú qué onda?", at: T });

  const llego = await hasta(() => { const l = pasos(visto()); return l.length > 3 && Date.now() - l[l.length - 1].a > 600; }), p = pasos(visto());
  ok(llego && p.every((y) => y.slot === 1), "con el chat quieto, lee la plática como en una llamada, en el otro lugar"); ok(p.every((y, i) => y.n - (i ? p[i - 1].n : 0) <= 128), `la lee de a poquito (${p.length} pasos)`);
  n0 = visto().length; await post("/v1/adelantar", { ...sigue, llamada: true }); await post("/v1/responder", { ...sigue, mensajes: [...sigue.mensajes, { role: "user", text: "hola amor", at: Date.now() }], llamada: true }); await dormir(200);
  v = visto().slice(n0); ok(v.length > 3 && v[0].tel && v.every((y) => y.slot === 1), "si marca, la llamada usa lo que ya se leyó y no borra el chat");
  n0 = visto().length; await post("/v1/responder", con("ya colgué", "va", "qué cenaste")); v = visto().slice(n0); ok(v.length > 0 && v.every((y) => y.slot === 0 && !y.tel), "al volver, el chat sigue en su lugar");

  tarda(0, 700); n0 = visto().length; const empezo = await hasta(() => pasos(visto().slice(n0)).length); let t = Date.now(); const dos = await post("/v1/responder", con("oye", "qué", "ya llegué")); const ms = Date.now() - t; v = visto().slice(n0);
  ok(empezo && dos.estado === 200 && ms < 500 && v.some((y) => y.r === "/completion" && y.x === "cortado"), `si llega un mensaje mientras lee, lo suelta y contesta (${ms} ms)`);
  tarda(1500, 5); n0 = visto().length; const chat = post("/v1/adelantar", con("qué tal")); await hasta(() => visto().length > n0, 2000); tarda(0); t = Date.now(); await post("/v1/adelantar", { ...sigue, llamada: true }); const tel = Date.now() - t; await chat; v = visto().slice(n0);
  ok(tel < 700 && v.some((y) => y.x === "cortado" && !y.tel) && v.some((y) => y.x === "termina" && y.tel), `si marca al abrir el chat, la llamada no espera a que lo lea (${tel} ms)`);
  n0 = visto().length; await post("/v1/resumir", con("nos vemos", "va", "bye")); v = visto().slice(n0); ok(v.length > 0 && v.every((y) => y.slot === 1), "un resumen no borra lo leído del chat");
  n0 = visto().length; await post("/v1/adelantar", { ...sigue, llamada: true }); v = visto().slice(n0); ok(v.length > 0 && v[0].slot === 0, "si algo más usó el lugar de la llamada, parte de la ficha del chat, que ya está leída");
  tarda(4500); n0 = visto().length; const escrito = post("/v1/responder", con("ahorita te marco")); await hasta(() => visto().length > n0, 2000); tarda(0); const lee = post("/v1/adelantar", { ...sigue, llamada: true }), habla = await post("/v1/responder", { ...sigue, mensajes: [...sigue.mensajes, { role: "user", text: "hola, ya te marqué", at: Date.now() }], llamada: true }); await lee;
  ok((await escrito).estado === 200 && habla.estado === 200 && habla.cuerpo.burbujas.length > 0, "si le escribe y enseguida le marca, contesta las dos cosas");
  ok(!/error|Error/.test(registro), "sin errores en el registro" + (/error|Error/.test(registro) ? ": " + registro.slice(-600) : ""));
})().catch((e) => { console.error(e); bad++; }).finally(() => { s.kill(); for (const p of fs.readFileSync(D + "/pids", "utf8").trim().split("\n")) try { process.kill(+p, "SIGKILL"); } catch { /* ya cerró */ } fs.rmSync(D, { recursive: true, force: true }); console.log(bad ? bad + " fallos" : "todo bien"); process.exit(bad ? 1 : 0); });
