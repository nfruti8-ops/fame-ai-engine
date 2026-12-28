// Llaves para otras apps: permisos, límites, borrado, prioridad del dueño y el cliente de un solo archivo.   node apps/nube/prueba_llaves.cjs
// El modelo es un programa de mentira que contesta lo que toca según la gramática; la calidad de las respuestas se prueba aparte con el real.
"use strict";
const { spawn } = require("child_process"), fs = require("fs"), os = require("os"), path = require("path"), crypto = require("crypto"), http = require("http");
const W = path.join(__dirname, "../android-prueba/www"), D = fs.mkdtempSync(path.join(os.tmpdir(), "fame-")), P = 18086, U = "http://127.0.0.1:" + P;
let bad = 0; const ok = (c, m) => { console.log((c ? "ok  " : "FALLO  ") + m); if (!c) bad++; }, dormir = (ms) => new Promise((r) => setTimeout(r, ms));
const { Fame, FameError, puente, aWav } = require("./cliente/fame-api.cjs"), X = globalThis.Cifrado, NOMBRES = require("./comandos.cjs").NOMBRES;
fs.writeFileSync(D + "/llave", crypto.randomBytes(96).toString("base64")); fs.mkdirSync(D + "/casa"); fs.writeFileSync(D + "/tarda", "0"); fs.writeFileSync(D + "/dice", "");
fs.writeFileSync(D + "/modelo", `#!/usr/bin/env node
const fs = require("fs"), D = ${JSON.stringify(D)}; fs.appendFileSync(D + "/pids", process.pid + "\\n");
require("http").createServer(async (q, r) => {
  if (q.method !== "POST") return r.end("{}"); let t = ""; for await (const c of q) t += c; const b = JSON.parse(t), g = b.grammar || "", f = b.response_format, u = b.messages[b.messages.length - 1].content;
  const nota = (x) => fs.appendFileSync(D + "/visto", JSON.stringify({ x, slot: b.id_slot, u: typeof u === "string" ? u.slice(-160) : "foto", s: require("crypto").createHash("sha1").update(String(b.messages[0].content)).digest("hex") }) + "\\n"); nota("empieza");
  let fin = false; r.on("close", () => { if (!fin) nota("cortado"); }); await new Promise((k) => setTimeout(k, +fs.readFileSync(D + "/tarda", "utf8"))); if (r.destroyed) return; fin = true;
  const di = fs.readFileSync(D + "/dice", "utf8") || (f ? (f.json_schema.name === "mirada" ? '{"se_ve":"Un perro café en un parque.","menores":false,"sexual":false}' : '{"nombre":"Ana","fecha":null}') : g.includes("Respuesta: ") ? "Pasos:\\n- 35 - 22 = 13\\n- 1000 / 13 = 76.9\\n- Respuesta: 77 piezas.\\nRespuesta: 77 piezas." : g.includes("siento: ") ? "siento: calma\\n> aquí en la cafe\\n> ya casi salgo\\n> y tú qué onda?\\n" : g.includes('"queja"') ? "queja" : g ? "- Café Luna\\n- La Taza\\n- Grano Fino" : "Mañana no abrimos. Gracias por entender.");
  r.end(JSON.stringify({ choices: [{ message: { content: di } }] }));
}).listen(8099, "127.0.0.1");\n`, { mode: 0o755 });
let s, registro = ""; const encender = async () => {
  s = spawn(process.execPath, [path.join(__dirname, "servidor.cjs")], { env: { ...process.env, PORT: P, WWW: W, LLAVE: D + "/llave", CASA: D + "/casa", MODELO: "x", VISTA: D + "/llave", LLAMA: D + "/modelo", RED: "0", QUIETO: "250", ESPERA_LLAVE: "4000", ABIERTO: "" } });
  s.stdout.on("data", (d) => (registro += d)); s.stderr.on("data", (d) => (registro += d));
  for (let i = 0; i < 80; i++) { if (/modelo listo/.test(registro) && (await fetch(U + "/conexion.json").then(() => true, () => false))) return; await dormir(100); } throw new Error("no encendió: " + registro);
};
const visto = () => fs.readFileSync(D + "/visto", "utf8").trim().split("\n").map((l) => JSON.parse(l));
const falla = (p) => p.then(() => 200, (e) => (e instanceof FameError ? e.codigo : e.message));
(async () => {
  await encender(); const pub = await (await fetch(U + "/conexion.json")).json(), K = await X.sesion(pub), yo = crypto.randomBytes(32).toString("base64url"), otro = crypto.randomBytes(32).toString("base64url");
  const post = async (p, b) => { const m = await X.pedir(K, JSON.stringify(b), p), r = await fetch(U + p, { method: "POST", headers: { "Content-Type": "text/plain" }, body: m.datos }); return JSON.parse(await X.leer(K, await r.text(), p, m.id)); };
  const h = crypto.createHash("sha256").update(Buffer.concat([Buffer.from(pub.kem, "base64"), Buffer.from(pub.x, "base64")])).digest("hex"), codigo = (l, mas = {}) => "fame1_" + Buffer.from(JSON.stringify({ u: U, l, h, ...mas })).toString("base64url");
  await post("/v1/estado", { pase: yo }); const L = (b, pase = yo) => post("/v1/llaves", { pase, ...b });
  ok((await L({}, otro)).estado === 403 && (await L({ accion: "crear", nombre: "x", puede: ["texto"], tope: 50 }, otro)).estado === 403, "solo el dueño ve y crea llaves");
  ok((await L({})).cuerpo.llaves.length === 0, "al principio no hay ninguna: nadie más puede entrar");
  for (const [b, q] of [[{ nombre: "", puede: ["texto"], tope: 50 }, "sin nombre"], [{ nombre: "a", puede: [], tope: 50 }, "sin permisos"], [{ nombre: "a", puede: ["todo"], tope: 50 }, "con un permiso inventado"], [{ nombre: "a", puede: ["texto"], tope: 9999 }, "con un límite inventado"]]) ok((await L({ accion: "crear", ...b })).estado === 400, "no se crea una llave " + q);
  const a = (await L({ accion: "crear", nombre: "Mi tienda", puede: NOMBRES, tope: 200 })).cuerpo, poca = (await L({ accion: "crear", nombre: "Solo texto", puede: ["texto"], tope: 50 })).cuerpo;
  const disco = fs.readFileSync(D + "/casa/llaves.json", "utf8"), l = (await L({})).cuerpo.llaves;
  ok(/^fame_[A-Za-z0-9_-]{43}$/.test(a.llave) && !disco.includes(a.llave) && !JSON.stringify(l).includes(a.llave) && !JSON.stringify(l).includes('"h"') && (fs.statSync(D + "/casa/llaves.json").mode & 0o77) === 0, "la llave se ve una sola vez: en el servidor queda su huella");
  let f = new Fame(codigo(a.llave)); const g = new Fame(codigo(poca.llave));

  const c = await f.comandos(); ok(c.puede.length === NOMBRES.length && c.comandos.texto.listo && !c.comandos.imagen.listo && !c.comandos.video.listo, "«comandos» dice qué puede hacer y qué falta instalar");
  { const q = require("./comandos.cjs").sinFormulas, S = String.raw; ok(q(S`Son $400 + 1000 = 1400$ y $1400 / 13 \approx 107.6$. $108 \times 13 = 1404$.`) === "Son 400 + 1000 = 1400 y 1400 / 13 ≈ 107.6. 108 × 13 = 1404." && q(S`$\frac{1000}{4} = 250$ pesos`) === "1000/4 = 250 pesos" && q(S`Vendes en \$20,000 + \$3,200 de IVA. Pagas **\$1,600**`) === "Vendes en $20,000 + $3,200 de IVA. Pagas **$1,600**" && ["Cuesta $35 y vendo a $50.", "Total: $20 + $15 = $35", "Son $1,000 al mes, o $12,000 al año", S`C:\Users\ana`].every((t) => q(t) === t), "las fórmulas quedan en texto normal y los precios no se tocan"); }
  ok((await f.texto("avisa que no abrimos")).texto.startsWith("Mañana no abrimos"), "texto");
  const r = await f.razonar("¿cuántos vendo?"); ok(r.pasos.length === 2 && r.respuesta === "77 piezas.", "razonar: pasos y respuesta aparte");
  const p = await f.pareja("hola, qué haces?", { nombre: "Leo" }); ok(p.burbujas.length === 3 && p.siente === "calma", "pareja: contesta el personaje");
  ok((await f.clasificar("llegó roto", ["queja", "duda"])).opcion === "queja", "clasificar"); const e = await f.extraer("soy Ana", ["nombre", "fecha"]); ok(e.datos.nombre === "Ana" && e.datos.fecha === null, "extraer: lo que no dice queda vacío");
  ok((await f.ideas("cafeterías", 3)).ideas.length === 3 && (await f.resumir("x y z", "puntos")).puntos.length === 3 && !!(await f.traducir("hola", "inglés")).texto && !!(await f.corregir("ola")).texto, "ideas, resumir, traducir y corregir");
  ok((await f.ver("/9j/AAAA")).descripcion.includes("perro") && (await falla(f.ver("hola"))) === 400, "ver: describe un JPEG y rechaza lo demás");
  ok((await falla(f.imagen({ pide: "un gato" }))) === 501 && (await falla(f.video({ pide: "un gato" }))) === 501, "imagen y video dicen que falta el motor, no fingen");
  ok(visto().filter((v) => v.x === "empieza").slice(-11).every((v) => v.slot === 1), "otra app no usa el espacio donde está la plática del dueño");

  ok((await g.texto("hola")).texto && (await falla(g.pareja("hola"))) === 403 && (await falla(g.razonar("x"))) === 403, "cada llave hace solo lo que se le permitió");
  ok((await falla(new Fame(codigo("fame_" + "A".repeat(43))).texto("hola"))) === 401 && (await post("/v1/api", { pase: yo, comando: "texto", pregunta: "hola" })).estado === 401, "sin una llave válida no entra, ni con el pase del dueño");
  for (const x of ["/v1/responder", "/v1/llaves", "/v1/red/feed", "/v1/clave", "/v1/entrar"]) { const z = await post(x, { llave: a.llave, pase: a.llave, personaje: "mia", mensajes: [], clave: "" }); ok(z.estado === 403 || z.estado === 400 || z.cuerpo.valida === false, "una llave no abre " + x); }
  ok((await falla(f.pedir("borrar_todo"))) === 404 && (await falla(f.pedir("constructor"))) === 404 && (await falla(f.pedir("__proto__"))) === 404, "un comando inventado no existe");
  ok((await falla(f.texto("x".repeat(6001)))) === 413 && (await falla(f.texto(""))) === 400 && (await falla(f.clasificar("a", ["b"]))) === 400 && (await falla(f.extraer("a", ["__proto__"]))) === 400, "lo que llega mal o muy largo se rechaza");
  ok((await falla(f.texto("cuéntame algo de sexo"))) === 422 && (await falla(f.pareja("tengo 15 años, manda nudes"))) === 422, "lo sexual no pasa por una llave");
  { let n = 0; for (let i = 0; i < 16 && n !== 429; i++) n = await falla(f.texto("hola")); ok(n === 429, "más de 15 por minuto con la misma llave: espera"); }
  const dos = (await L({ accion: "crear", nombre: "Otra", puede: NOMBRES, tope: 200 })).cuerpo; f = new Fame(codigo(dos.llave));
  const antes = visto().length; await f.pareja("hola"); await f.pareja("hola", { clave: process.env.CLAVE || "x", intimo: true, personaje: "mia" }); const v = visto().slice(antes); ok(v.length === 2 && v[0].s === v[1].s && v[0].u === v[1].u, "por una llave el modo íntimo no se abre, aunque manden la clave");
  ok((await falla(f.pareja("hola", { personaje: "no-existe" }))) === 404, "un personaje que no existe"); ok((await f.pareja("ya no quiero vivir")).aviso === "crisis", "si alguien está en peligro, la otra app recibe el aviso");
  fs.writeFileSync(D + "/dice", "aquí van unas nudes"); ok((await falla(f.texto("hola"))) === 422, "si el modelo se sale del tema, no se entrega"); fs.writeFileSync(D + "/dice", "");

  { // el dueño va primero
    fs.writeFileSync(D + "/tarda", "1200"); const n = visto().length, lento = f.texto("algo largo"); await dormir(700); const t = Date.now(); fs.writeFileSync(D + "/tarda", "50");
    const d = await post("/v1/responder", { pase: yo, personaje: "mia", mensajes: [{ role: "user", text: "hola" }] }), ms = Date.now() - t, z = await lento, q = visto().slice(n);
    ok(d.estado === 200 && ms < 900 && q.some((y) => y.x === "cortado" && y.slot === 1), `si el dueño escribe, la otra app suelta el modelo (${ms} ms)`); ok(z.texto.startsWith("Mañana"), "y la otra app recibe su respuesta después, completa");
    fs.writeFileSync(D + "/tarda", "0");
  }
  { const m = new Fame(codigo(dos.llave)); fs.writeFileSync(D + "/tarda", "500"); const uno = m.texto("uno"); await dormir(120); ok((await falla(m.texto("dos"))) === 429, "una petición a la vez por llave"); await uno; fs.writeFileSync(D + "/tarda", "0"); }
  { const t = require("./llaves.cjs").crear(null, NOMBRES, () => reloj); var reloj = Date.UTC(2026, 0, 5, 12); const k = t.nueva({ nombre: "Tope", puede: ["texto"], tope: 50 }), x = t.de(k.llave); for (let i = 0; i < 50; i++) { t.permiso(x, "texto"); t.anotar(x); }
    let cod = 0; try { t.permiso(x, "texto"); } catch (q) { cod = q.code; } ok(cod === 429, "al llegar a su límite del día se detiene"); reloj += 864e5; t.permiso(x, "texto"); ok(t.ver().llaves[0].hoy === 0 && t.ver().llaves[0].usos === 50, "y al día siguiente vuelve a servir"); }
  const uso = (await L({})).cuerpo.llaves.find((k) => k.id === a.id); ok(uso.usos > 8 && uso.hoy === uso.usos && uso.ultima > 0, "el dueño ve cuánto se usó cada llave");

  ok((await falla(new Fame(codigo(a.llave, { h: "0".repeat(64) })).texto("hola"))) === 495, "si otro servidor se hace pasar por el tuyo, el cliente no manda nada");
  ok(["", "fame1_xx", "hola"].every((x) => { try { new Fame(x); return false; } catch (q) { return q.codigo === 400; } }), "un código mal copiado se avisa");
  ok(aWav(Buffer.alloc(100), 24000).length === 144, "el audio sale como WAV");
  const tres = (await L({ accion: "crear", nombre: "Puente", puede: NOMBRES, tope: 200 })).cuerpo; f = new Fame(codigo(tres.llave));
  { const s2 = await puente(f, 18787), B = "http://127.0.0.1:18787/v1", q = (b, x = {}) => fetch(B + "/chat/completions", { method: "POST", headers: { "Content-Type": "application/json", ...x }, body: JSON.stringify(b) }), um = [{ role: "system", content: "Sé breve" }, { role: "user", content: "hola" }];
    const o = await (await q({ model: "texto", messages: um })).json(), z = await (await q({ model: "razonar", messages: um })).json(), y = await (await q({ model: "pareja", messages: um })).json();
    ok(o.choices[0].message.content.startsWith("Mañana") && z.choices[0].message.content.includes("77 piezas") && y.choices[0].message.content.split("\n").length === 3, "el puente habla el formato de chat de OpenAI");
    ok((await q({ model: "texto", messages: um }, { Origin: "http://mala.com" })).status === 403 && (await new Promise((k) => http.get({ port: 18787, path: "/v1/models", headers: { Host: "mala.com" } }, (w) => k(w.statusCode)))) === 403, "una página web no puede usar el puente"); ok((await (await fetch(B + "/models")).json()).data.length === 3, "y dice qué modelos hay"); s2.close(); s2.closeAllConnections(); }

  const pasos = async (p, b) => { const m = await X.pedir(K, JSON.stringify(b), p), r = await fetch(U + p, { method: "POST", headers: { "Content-Type": "text/plain" }, body: m.datos }), l = (await r.text()).trim().split("\n"); return JSON.parse(await X.leer(K, l[l.length - 1], p, m.id + "|" + (l.length - 1))); };
  { // la laptop: pide un código, el dueño lo acepta en su teléfono y la llave le llega solo a ella
    const E = (b) => post("/v1/enlazar", b), secreto = crypto.randomBytes(32).toString("base64url"), uno = (await E({ accion: "pedir", secreto, nombre: "Laptop\n de  casa" })).cuerpo;
    ok(/^[2-9A-HJKMNP-Z]{8}$/.test(uno.codigo) && uno.dura === 600000 && (await E({ accion: "esperar", secreto })).cuerpo.falta === true, "la laptop recibe un código corto y espera");
    ok((await E({ accion: "pedir", secreto: "corto" })).estado === 400 && (await E({ accion: "esperar", secreto: otro })).estado === 410, "sin el secreto no hay nada que esperar");
    ok((await L({ accion: "aceptar", codigo: uno.codigo }, otro)).estado === 403 && (await post("/v1/llaves", { llave: dos.llave, accion: "aceptar", codigo: uno.codigo })).estado === 403 && (await E({ accion: "aceptar", secreto, codigo: uno.codigo })).cuerpo.llave === undefined, "solo el dueño puede aceptarlo");
    const nuevo = (await E({ accion: "pedir", secreto, nombre: "Laptop\n de  casa" })).cuerpo.codigo; ok((await L({ accion: "mirar", codigo: uno.codigo })).estado === 404 && (await L({ accion: "mirar", codigo: nuevo.slice(0, 4).toLowerCase() + " - " + nuevo.slice(4) })).cuerpo.nombre === "Laptop de casa", "pedir otro anula el anterior; se puede escribir en minúsculas y con espacios");
    const dio = await L({ accion: "aceptar", codigo: nuevo }); ok(dio.estado === 200 && !JSON.stringify(dio).includes("fame_") && (await L({ accion: "aceptar", codigo: nuevo })).estado === 404, "al aceptarlo, el teléfono no recibe la llave, y el código no sirve dos veces");
    const llave = (await E({ accion: "esperar", secreto })).cuerpo.llave; ok(/^fame_[A-Za-z0-9_-]{43}$/.test(llave) && (await E({ accion: "esperar", secreto })).estado === 410, "la llave sale una sola vez");
    const con = (ruta, b = {}) => post(ruta, { ...b, llave }); ok((await con("/v1/estado")).cuerpo.fase === "listo", "con ella la laptop ve el estado del servidor");
    const v = await con("/v1/ver", { imagenes: ["/9j/AAAA"] }), n = (await L({})).cuerpo.llaves.find((x) => x.id === dio.cuerpo.id); ok(v.estado === 200 && n.hoy === 1 && n.tope === 3000 && n.puede.join() === "laptop", "y usa la cámara; cada uso se cuenta");
    ok(![401, 403].includes((await con("/v1/decir", { texto: "" })).estado) && (await pasos("/v1/agente", { mensajes: [{ role: "user", text: "hola" }], llave })).estado === 502 /* pasó y llegó al modelo de mentira, que aquí no sabe contestar de corrido */ && (await pasos("/v1/agente", { mensajes: [{ role: "user", text: "hola" }], llave: poca.llave })).estado === 403, "también la voz y el agente");
    ok((await Promise.all(["/v1/responder", "/v1/escribir", "/v1/llaves"].map((r) => con(r)))).every((x) => x.estado === 403) && (await falla(new Fame(codigo(llave)).texto("hola"))) === 403, "pero no los chats, ni la red, ni las llaves, ni lo de otras apps");
    ok((await post("/v1/ver", { llave: poca.llave, imagenes: ["/9j/AAAA"] })).estado === 403 && (await post("/v1/estado", { llave: "fame_" + "x".repeat(43) })).estado === 401 && (await post("/v1/estado", { llave: "" })).estado === 401, "una llave de otra app no pasa por laptop");
    ok((await L({ accion: "crear", nombre: "m", puede: ["laptop", "texto"], tope: 50 })).estado === 400 && !(await L({})).cuerpo.comandos.includes("laptop"), "ese permiso va solo y no sale en la lista de comandos");
    ok((await L({ accion: "borrar", id: dio.cuerpo.id })).estado === 200 && (await con("/v1/estado")).estado === 401, "si el dueño la borra, la laptop deja de entrar al momento"); ok(![llave, nuevo, secreto, "Laptop de casa"].some((x) => registro.includes(x)), "y el registro no guarda ni el código ni la llave");
    let ya = 0; const Z = require("./enlaces.cjs").crear(() => ya), sec = () => crypto.randomBytes(32).toString("base64url"), z = sec(), q = Z.pedir({ secreto: z }).codigo; ya = 600001; let e = 0; try { Z.mirar(q); } catch (x) { e = x.code; } try { Z.esperar({ secreto: z }); } catch (x) { e += x.code; } ok(e === 814, "el código vence a los 10 minutos"); for (let i = 0; i < 40; i++) Z.pedir({ secreto: sec() }); try { Z.pedir({ secreto: sec() }); e = 0; } catch (x) { e = x.code; } ok(e === 429, "y hay un máximo de códigos esperando");
  }

  s.kill(); await dormir(300); for (const x of fs.readFileSync(D + "/pids", "utf8").trim().split("\n")) try { process.kill(+x); } catch { /* ya cerró */ } registro = ""; await encender();
  ok((await f.texto("hola")).texto, "tras reiniciar el servidor la llave sigue sirviendo");
  ok((await L({ accion: "borrar", id: tres.id })).estado === 200 && (await falla(f.texto("hola"))) === 401 && (await g.texto("hola")).texto, "una llave borrada deja de servir al momento, y las demás siguen"); ok((await L({ accion: "borrar", id: tres.id })).estado === 404, "borrar dos veces avisa");
  for (let i = 0; i < 9; i++) await L({ accion: "crear", nombre: "n" + i, puede: ["texto"], tope: 50 }); ok((await L({ accion: "crear", nombre: "una más", puede: ["texto"], tope: 50 })).estado === 409, "hay un máximo de llaves");
  ok(![a.llave, dos.llave, tres.llave, "algo largo", "Mi tienda", "cafeterías"].some((x) => registro.includes(x)), "el registro no guarda ni llaves ni lo que se pidió");
})().catch((e) => { console.error(e); bad++; }).finally(() => { s.kill(); for (const p of fs.readFileSync(D + "/pids", "utf8").trim().split("\n")) try { process.kill(+p, "SIGKILL"); } catch { /* ya cerró */ } fs.rmSync(D, { recursive: true, force: true }); console.log(bad ? bad + " fallos" : "todo bien"); process.exit(bad ? 1 : 0); });
