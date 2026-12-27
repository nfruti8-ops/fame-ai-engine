// El servidor atiende a un solo teléfono y se levanta solo.   node apps/nube/prueba_privado.cjs   (CLAVE=… prueba además el cambio de teléfono)
// Aquí el modelo es un programa de mentira: solo se prueban el candado y la vigilancia, no las respuestas.
"use strict";
const { spawn } = require("child_process"), fs = require("fs"), os = require("os"), path = require("path"), crypto = require("crypto");
const W = path.join(__dirname, "../android-prueba/www"), D = fs.mkdtempSync(path.join(os.tmpdir(), "fame-")), P = 18085, U = "http://127.0.0.1:" + P;
let bad = 0; const ok = (c, m) => { console.log((c ? "ok  " : "FALLO  ") + m); if (!c) bad++; }, dormir = (ms) => new Promise((r) => setTimeout(r, ms));
require(W + "/pq.js"); require(W + "/cifrado.js"); const X = globalThis.Cifrado, nuevo = () => crypto.randomBytes(32).toString("base64url");
fs.writeFileSync(D + "/llave", crypto.randomBytes(96).toString("base64")); fs.mkdirSync(D + "/casa");
fs.writeFileSync(D + "/modelo", `#!/usr/bin/env node\nrequire("fs").appendFileSync(${JSON.stringify(D + "/pids")}, process.pid + "\\n"); require("http").createServer((q, r) => r.end("{}")).listen(8099, "127.0.0.1");\n`, { mode: 0o755 });
let s, registro = ""; const encender = async () => {
  s = spawn(process.execPath, [path.join(__dirname, "servidor.cjs")], { env: { ...process.env, PORT: P, WWW: W, LLAVE: D + "/llave", CASA: D + "/casa", MODELO: "x", LLAMA: D + "/modelo", VIGILA: "300", ABIERTO: "" } });
  s.stdout.on("data", (d) => (registro += d)); s.stderr.on("data", (d) => (registro += d));
  for (let i = 0; i < 50; i++) { if (await fetch(U + "/conexion.json").then(() => true, () => false)) return; await dormir(100); } throw new Error("no encendió: " + registro);
};
const apagar = () => new Promise((r) => { s.on("exit", r); s.kill(); }), pids = () => fs.readFileSync(D + "/pids", "utf8").trim().split("\n").map(Number);
(async () => {
  await encender(); const K = await X.sesion(await (await fetch(U + "/conexion.json")).json());
  const post = async (p, b) => { const m = await X.pedir(K, JSON.stringify(b), p), r = await fetch(U + p, { method: "POST", headers: { "Content-Type": "text/plain" }, body: m.datos }); return JSON.parse(await X.leer(K, await r.text(), p, m.id)); };
  const yo = nuevo(), otro = nuevo(), E = "/v1/estado";
  ok((await post(E, {})).estado === 403, "sin pase no entra, aunque aún no haya dueño"); ok((await post(E, { pase: "corto" })).estado === 403, "un pase mal hecho no entra");
  ok((await post(E, { pase: yo })).cuerpo.fase === "listo", "el primer teléfono queda como dueño");
  for (const r of [E, "/v1/decir", "/v1/preparar", "/v1/adelantar", "/v1/responder", "/v1/escribir", "/v1/clave", "/v1/investigar", "/v1/resumir"]) ok((await post(r, { pase: otro, personaje: "mia", mensajes: [] })).estado === 403, "otro teléfono no entra a " + r);
  const voz = { pase: yo, personaje: "mia", texto: "Hola, ¿cómo va tu día?", voz: 1, siente: "alegría" };
  ok((await post("/v1/decir", { ...voz, voz: 3 })).estado === 400, "perfil inexistente");
  ok((await post("/v1/decir", { ...voz, texto: "x".repeat(146) })).estado === 400, "límite de síntesis");
  if (process.env.VOZ_SOCKET) {
    for (const i of [1, 2]) {
      const r = await post("/v1/decir", { ...voz, voz: i, personaje: i === 1 ? "mia" : "luna", ambiente: "calle" });
      ok(r.estado === 200 && r.cuerpo.hz === 24000 && Buffer.from(r.cuerpo.pcm, "base64").length > 12000, "audio cifrado de Lia voz " + i);
    }
  }
  const h = fs.readFileSync(D + "/casa/telefono", "utf8"); ok(!h.includes(yo) && /^[0-9a-f]{64}\n$/.test(h), "guarda la huella, no el pase"); ok(!registro.includes(yo), "el registro no muestra el pase");
  await apagar(); for (const p of pids()) try { process.kill(p); } catch { /* ya cerró */ } await encender();
  ok((await post(E, { pase: otro })).estado === 403 && (await post(E, { pase: yo })).estado === 200, "tras reiniciar sigue siendo del mismo teléfono");
  ok((await post("/v1/entrar", { pase: otro, clave: "no es esta" })).cuerpo.valida === false && (await post(E, { pase: otro })).estado === 403, "con otra clave no se cambia de teléfono");
  if (process.env.CLAVE) {
    ok((await post("/v1/entrar", { pase: otro, clave: process.env.CLAVE })).cuerpo.valida === true && (await post(E, { pase: otro })).estado === 200, "con la clave entra el teléfono nuevo");
    ok((await post(E, { pase: yo })).estado === 403, "y el anterior deja de entrar");
  }
  const dueño = process.env.CLAVE ? otro : yo, viejo = pids().pop();
  process.kill(viejo, "SIGSTOP"); for (let i = 0; i < 100 && pids().pop() === viejo; i++) await dormir(500);
  ok(pids().pop() !== viejo && (await post(E, { pase: dueño })).cuerpo.fase === "listo", "si el modelo se traba, se cierra y vuelve solo");
  const n = pids().pop(); process.kill(n, "SIGKILL"); for (let i = 0; i < 40 && pids().pop() === n; i++) await dormir(500);
  ok(pids().pop() !== n && (await post(E, { pase: dueño })).cuerpo.fase === "listo", "si el modelo se cierra, vuelve solo");
})().catch((e) => { console.error(e); bad++; }).finally(() => { s.kill(); for (const p of pids()) try { process.kill(p, "SIGKILL"); } catch { /* ya cerró */ } fs.rmSync(D, { recursive: true, force: true }); console.log(bad ? bad + " fallos" : "todo bien"); process.exit(bad ? 1 : 0); });
