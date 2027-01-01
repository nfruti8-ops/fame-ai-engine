// API de FAME prueba. Ejecuta el modelo en privado (127.0.0.1) y solo atiende mensajes cifrados para su llave pública.
// Los chats viven en el teléfono y aquí no se guardan ni se registran. Solo atiende al teléfono dueño (ver «dueño»).
// Lo único que se guarda es la red de IA (red.cjs): lo que publican los personajes y lo que la persona decide publicar ahí; y con qué personaje se habló al último («ultima»), sin nada de la plática.
// Otra app puede usar la IA con una llave que el dueño crea desde su teléfono (llaves.cjs, comandos.cjs). Entra por la misma puerta y con el mismo cifrado.
// LÍA AGENTE (agente.cjs) es otro modo del mismo dueño, para trabajar: no comparte instrucciones ni memoria con Lía pareja.
"use strict";
const http = require("http"), os = require("os"), fs = require("fs"), path = require("path"), crypto = require("crypto"), { spawn } = require("child_process");
const WWW = process.env.WWW || path.join(__dirname, "www");
require(path.join(__dirname, "datos.js")); require(path.join(WWW, "motor.js")); require(path.join(WWW, "pq.js")); require(path.join(WWW, "cifrado.js")); // datos.js completo solo aquí; el público va sin fichas
const M = globalThis.Motor, SOCKET = process.env.SOCKET, PORT = SOCKET || +process.env.PORT || 8080, LLM = "http://127.0.0.1:8099";
const C = require(path.join(__dirname, "comandos.cjs")), P = require(path.join(__dirname, "platica.cjs")), A = require(path.join(__dirname, "agente.cjs")); // motor de plática 3; motor.js queda para fotos, informes, resúmenes y seguridad
const X = globalThis.Cifrado, ME = X.servidor(fs.readFileSync(process.env.LLAVE, "utf8").trim());
const hay = (f) => (f && fs.existsSync(f) ? f : null);
// Sin VISTA todo funciona, menos ver fotos. El modelo grande entiende mucho mejor, pero pide 16 GB de memoria; si no cabe o sale lento, se usa el chico.
const CHICO = { nombre: "chico", modelo: process.env.MODELO, vista: hay(process.env.VISTA) }, GRANDE = { nombre: "grande", modelo: hay(process.env.MODELO_GRANDE), vista: hay(process.env.VISTA_GRANDE) };
const LENTO = (+process.env.LENTO || 20) * 1000; // el primer mensaje del modelo grande no debe tardar más que esto
let cual = GRANDE.modelo && os.totalmem() > 15e9 ? GRANDE : CHICO, probado = cual === CHICO;
// Medirlo tarda varios minutos. Si en esta misma máquina ya alcanzó, no se repite en cada encendido.
const MEDIDO = process.env.CASA && path.join(process.env.CASA, "medido"), MAQUINA = [GRANDE.modelo, process.env.HILOS, os.cpus()[0]?.model, Math.round(os.totalmem() / 1e9)].join("|");

// ---------------------------------------------------------------- modelo
const LLAMA = process.env.LLAMA || "/app/llama-server", state = { phase: "encendiendo" };
let proceso = null, tardanzas = 0; // si el modelo se traba, se cierra y «start» lo vuelve a encender
/**
 * Para las llamadas: escribe más rápido de lo que ella habla, pero habla peor. Viene apagado: las llamadas las contesta el mismo del chat.
 * LIGERO_DESDE lo enciende si la máquina tiene más memoria que eso (en bytes). Con 16 GB no cabe junto al grande, y el servidor entero se queda leyendo del disco sin contestar.
 */
const LIGERO = +process.env.LIGERO_DESDE && os.totalmem() > +process.env.LIGERO_DESDE ? hay(process.env.MODELO_LLAMADA) : undefined, LIG = "http://127.0.0.1:8100"; let ligero = false, escribe = 0;
if (!probado && MEDIDO) try { const [m, v] = fs.readFileSync(MEDIDO, "utf8").split("\n"); if (m === MAQUINA) { probado = true; escribe = +v || 0; } } catch { /* todavía no se mide */ }
const deCorrido = () => ligero && !(escribe > 11); // «escribe»: fichas por segundo del modelo de siempre; hablar gasta unas 5, y la voz se lleva buena parte de la máquina
const sleep = (ms) => new Promise((ok) => setTimeout(ok, ms));
async function start() {
  for (;;) {
    try {
      state.phase = "encendiendo";
      const p = spawn(LLAMA, ["-m", cual.modelo, "--host", "127.0.0.1", "--port", "8099", "-t", process.env.HILOS || "8",
        // Dos lugares: en uno vive el chat y en el otro la llamada (ver «lugarDe»). Con uno solo, cada cosa obligaría a releer completa la plática con Lía.
        "-c", String(CELDAS), "-np", "2", "--kv-unified", "--kv-unified-per-slot", "8192", "--no-cache-idle-slots", "-b", "512",
        "--swa-full", "--reasoning", "off", "--cache-ram", cual === GRANDE ? "384" : "1024", ...(cual === GRANDE ? ["-ctk", "q8_0", "-ctv", "q8_0"] : []), // lo leído ocupa la mitad (1 GB menos): sin eso, el grande no cabía completo y releía partes del disco
        ...(cual.vista ? ["--mmproj", cual.vista, "--image-max-tokens", process.env.DETALLE || "510"] : ["--no-mmproj"]), "--no-webui", "--no-slots"], { stdio: ["ignore", "ignore", "pipe"] });
      proceso = p; tardanzas = 0; delChat = 0; ocupa.fill(0); otroLugar(); let tail = ""; p.stderr.on("data", (d) => (tail = (tail + d).slice(-1500)));
      const dead = new Promise((_, no) => { p.on("error", no); p.on("exit", (c) => no(new Error("el modelo se cerró (" + c + ")"))); });
      dead.catch(() => {});
      try {
        for (;;) { if (await Promise.race([fetch(LLM + "/health").then((r) => r.ok, () => false), dead])) break; await Promise.race([sleep(300), dead]); }
        if (!probado) await Promise.race([medir(), dead]);
        state.phase = "listo"; state.modelo = path.basename(cual.modelo).replace(/-it.*$|\.gguf$/i, "").replace(/^\w/, (c) => c.toUpperCase()).replace(/-/g, " "); console.log("modelo listo:", cual.nombre); repasar(); encenderLigero();
        await dead;
      } catch (e) { p.kill("SIGKILL"); await dead.catch(() => {}); if (!e.lento) console.error(tail); throw e; } // hasta que suelte el puerto
    } catch (e) {
      if (e.lento) { cual = CHICO; probado = true; console.log("el modelo grande va lento en esta máquina; se usa el chico"); continue; }
      if (cual === GRANDE && ++caidas >= 2) { cual = CHICO; probado = true; }
      state.phase = "error"; console.error("modelo:", e.message); await sleep(5000);
    }
  }
}
let caidas = 0;
/** Recién encendido, el modelo tarda en leer la ficha del personaje. Se lee desde antes la de la última plática: solo se guarda quién es y si iba el modo íntimo. */
async function encenderLigero() {
  if (!LIGERO || encenderLigero.ya) return; encenderLigero.ya = true;
  for (;;) {
    const p = spawn(LLAMA, ["-m", LIGERO, "--host", "127.0.0.1", "--port", "8100", "-t", process.env.HILOS || "8", // El lugar 0 es la llamada; el 1, la pregunta corta de si quiere seguir.
      "-c", "7168", "-np", "2", "--kv-unified", "--kv-unified-per-slot", "6144", "--no-cache-idle-slots", "-b", "512", "--swa-full", "--reasoning", "off", "--cache-ram", "0", "--no-mmproj", "--no-webui", "--no-slots"], { stdio: "ignore" });
    let vivo = true; const fin = new Promise((ok) => { p.on("error", ok); p.on("exit", ok); }).then(() => (vivo = ligero = false));
    while (vivo && !ligero) { ligero = await fetch(LIG + "/health").then((r) => r.ok, () => false) && vivo; await sleep(300); }
    if (ligero) { console.log("modelo de llamadas listo"); repasar(true); }
    for (let mal = 0; vivo; ) { await Promise.race([sleep(5000), fin]); mal = aprieto() > 25 ? mal + 1 : 0; if (vivo && mal >= 2) { ligero = false; p.kill("SIGKILL"); await fin; console.error("no alcanza la memoria: se apaga el modelo de llamadas y contesta el de siempre"); return; } }
    await sleep(10000);
  }
}
/** Qué parte de los últimos 10 segundos estuvo todo detenido esperando memoria. Mejor una llamada con pausas que un servidor que no contesta. */
const aprieto = () => { try { return +/full avg10=([\d.]+)/.exec(fs.readFileSync("/proc/pressure/memory", "utf8"))[1]; } catch { return 0; } };
const ULTIMA = process.env.CASA && path.join(process.env.CASA, "ultima"); let ultima = "";
function anotar(ch, intimo) { const t = `${ch.slug} ${intimo ? 1 : 0}`; if (!ULTIMA || ch.deLaRed || t === ultima) return; ultima = t; fs.writeFile(ULTIMA, t, { mode: 0o600 }, () => {}); }
async function repasar(porTelefono = false) {
  try {
    const [slug, intimo] = fs.readFileSync(ULTIMA, "utf8").split(" "), ch = M.characters.find((c) => c.slug === slug), a = Date.now(); if (!ch) return;
    if (porTelefono) await queued(() => P.quiereSeguir(llm, "hola", "hola"), true);
    await queued(() => P.warm(ch, { messages: [], memories: [], userName: "", intimo: intimo === "1", ...(porTelefono ? { llamada: true, ligero: true, quien: "" } : {}) }, { llm, vec })); console.log(porTelefono ? "ficha de llamadas leída en" : "ficha leída en", ((Date.now() - a) / 1000).toFixed(1), "s"); if (!porTelefono) porSiMarca(ch, { messages: [], memories: [], userName: "", intimo: intimo === "1" });
  } catch {} // sin nadie anotado no hay qué leer
}
/**
 * El modelo guarda dos cosas leídas. En un lugar vive el chat; en el otro, la misma plática como se lee en una llamada, que es de otra forma. Así, marcar no obliga a leer todo en ese momento ni borra lo leído del chat.
 * Lo demás (resúmenes, otra app, la red) usa el de la llamada, que después se vuelve a leer en un rato libre.
 */
const CELDAS = 10240, ocupa = [0, 0]; let delChat = 0, hayLlamada = false, leidoEnOtro = [];
const otroLugar = () => { hayLlamada = false; leidoEnOtro = []; };
function lugarDe(que) {
  if (que === "llamada") return hayLlamada ? 1 - delChat : delChat;
  if (que !== "chat") { otroLugar(); return 1 - delChat; }
  if (hayLlamada && !ocupa[delChat]) { delChat = 1 - delChat; otroLugar(); } // una llamada muy larga se quedó con todo el espacio: el chat sigue ahí, donde la ficha ya está leída
  return delChat;
}
/** Entre los dos caben 10,240 fichas. Si no alcanza, el modelo borra el que no se está usando. */
const anota = (i, t) => { if (!t) return; ocupa[i] = (t.cache_n || 0) + (t.prompt_n || 0) + (t.predicted_n || 0); if (ocupa[0] + ocupa[1] > CELDAS) { ocupa[1 - i] = 0; if (i === delChat) otroLugar(); } };
/** Un turno de verdad con el modelo grande. La primera vuelta trae el modelo del disco y no cuenta. */
async function medir() {
  const ch = M.characters[0], now = Date.now(), dice = (t) => ({ messages: [{ role: "user", text: "ya llegué", at: now - 9e4 }, { role: "character", text: "por fin, ya te extrañaba", at: now - 8e4 }, { role: "user", text: t, at: now }], memories: [], userName: "" }); let t = 0, todo = 0;
  for (const m of ["hola", "hoy me fue bien mal en el trabajo", "mi jefe me gritó enfrente de todos"]) { const a = Date.now(); let uno = 0; await P.reply(ch, dice(m), { llm: (b, al) => llm(b, al, 600000), vec, alBurbuja: () => { uno ||= Date.now() - a; } }); t = uno; todo = Date.now() - a; }
  console.log("el primer mensaje tarda", (t / 1000).toFixed(1), "s y la respuesta completa", (todo / 1000).toFixed(1), "s"); probado = true; if (t > LENTO) throw Object.assign(new Error("lento"), { lento: true });
  if (MEDIDO) fs.writeFile(MEDIDO, MAQUINA + "\n" + escribe.toFixed(1), { mode: 0o600 }, () => {});
}
/** `alTexto` recibe lo que va escribiendo; si lanza, el modelo deja de escribir. */
const llm = async ({ ligero: porLigero, completo, seguido, lugar, ...body }, alTexto = null, tope = 180000, señal = null, alFin = null) => {
  const donde = porLigero ? body.id_slot : (body.id_slot = lugarDe(lugar));
  const corta = new AbortController(); if (!porLigero && (parado || deFondo) && señal !== deFondo?.signal) alGrande();
  try {
    const r = await fetch((porLigero ? LIG : LLM) + "/v1/chat/completions", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(alTexto ? { ...body, stream: true } : body), signal: AbortSignal.any([AbortSignal.timeout(tope), corta.signal, ...(señal ? [señal] : [])]) });
    if (!r.ok) throw new Error("el modelo respondió " + r.status);
    if (!alTexto) { const j = await r.json(), x = j.choices[0]; if (!porLigero) { tardanzas = 0; anota(donde, j.timings); } return completo ? x : x.message.content; }
    let t = "", resto = ""; const d = new TextDecoder();
    for await (const c of r.body) {
      const l = (resto + d.decode(c, { stream: true })).split("\n"); resto = l.pop(); let mas = "";
      for (const x of l) if (x.startsWith("data: {")) { const j = JSON.parse(x.slice(6)); if (j.error) throw new Error("el modelo falló"); mas += j.choices?.[0]?.delta?.content || ""; if (j.timings) { alFin?.(j.timings); if (!porLigero) anota(donde, j.timings); if (!porLigero && j.timings.predicted_n > 15) escribe = escribe ? escribe * 0.7 + j.timings.predicted_per_second * 0.3 : j.timings.predicted_per_second; } }
      if (mas) { t += mas; if (porLigero || seguido || /[\n.!?]/.test(mas)) alTexto(t); /* por teléfono una oración larga sale desde la coma, sin esperar a que termine */ }
    }
    tardanzas = 0; return t;
  } catch (e) { corta.abort(); if (e.name === "TimeoutError" && !porLigero && ++tardanzas >= 3) reanimar("tres respuestas seguidas sin llegar"); throw e; }
};
// Buscador por significado: un modelo aparte, muy pequeño. Si no está, los recuerdos se buscan solo por palabras.
const SENTIDO = hay(process.env.SENTIDO), VEC = "http://127.0.0.1:8098"; let sentido = false;
const vectores = new Map(), sal = crypto.randomBytes(16), id = (t) => crypto.createHmac("sha256", sal).update(t).digest("base64"); // en memoria y sin el texto
async function vec(textos) {
  if (!sentido) return null;
  const ids = textos.map(id), faltan = [...new Map(textos.map((t, i) => [ids[i], t]).filter(([k]) => !vectores.has(k)))];
  for (let i = 0; i < faltan.length; i += 32) {
    const l = faltan.slice(i, i + 32), r = await fetch(VEC + "/v1/embeddings", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ input: l.map(([, t]) => t.slice(0, 600)) }), signal: AbortSignal.timeout(20000) });
    if (!r.ok) return null; const { data } = await r.json(); data.forEach((d) => vectores.set(l[d.index][0], Float32Array.from(d.embedding)));
  }
  const out = ids.map((k) => vectores.get(k)); while (vectores.size > 6000) vectores.delete(vectores.keys().next().value); return out;
}
(async () => { while (SENTIDO) { const p = spawn(LLAMA, ["-m", SENTIDO, "--embedding", "--pooling", "mean", "--host", "127.0.0.1", "--port", "8098", "-c", "2048", "-b", "512", "-ub", "512", "-np", "4", "-t", "2", "--no-webui", "--no-slots"], { stdio: "ignore" }); const fin = new Promise((ok) => { p.on("error", ok); p.on("exit", ok); }); let vivo = true; fin.then(() => (vivo = sentido = false));
  while (vivo && !sentido) { sentido = await fetch(VEC + "/health").then((r) => r.ok, () => false); await sleep(300); } if (sentido) console.log("buscador de recuerdos listo"); await fin; await sleep(5000); } })();
const reanimar = (por) => { console.error("reinicio el modelo:", por); proceso?.kill("SIGKILL"); };
(async () => { // un proceso vivo que ya no contesta también cuenta como caído
  for (let mal = 0; ; await sleep(+process.env.VIGILA || 20000)) {
    if (state.phase !== "listo" || parado) { mal = 0; continue; }
    mal = await fetch(LLM + "/health", { signal: AbortSignal.timeout(10000) }).then((r) => r.ok, () => false) ? 0 : mal + 1;
    if (mal >= 3) { mal = 0; reanimar("no da señales"); }
  }
})();
let line = Promise.resolve(), waiting = 0; // el modelo atiende de uno en uno
/** La red de IA usa el modelo solo en los ratos libres: si alguien le escribe a un personaje, suelta lo que estaba haciendo y lo retoma después. */
let deLaRed = null, ultimoChat = 0;
async function ratos(job, urgente = false) {
  if (waiting || deLaRed || deLlave || state.phase !== "listo" || Date.now() - ultimoChat < (urgente ? 8000 : 150000)) return null;
  const c = (deLaRed = new AbortController()), r = line.then(() => job(c.signal)); line = r.catch(() => {});
  try { return await r; } catch (e) { throw c.signal.aborted ? new Error("cedió") : e; } finally { deLaRed = null; }
}
async function pensar(messages, grammar, tope, señal, temperature = 0.95) {
  const t = Date.now(); let n = {}; const texto = await llm({ messages, max_tokens: tope, temperature, top_p: 0.95, top_k: 64, min_p: 0.05, cache_prompt: true, chat_template_kwargs: { enable_thinking: false }, grammar }, () => {}, 180000, señal, (x) => (n = x));
  return { texto, leidos: n.prompt_n || 0, escritos: n.predicted_n || 0, ms: Date.now() - t };
}
/** Alguien va a platicar: la red suelta el modelo. La app lo avisa al abrir un chat, para que esté libre cuando mande el mensaje. */
/** Con `deLaptop`, quien habla es el propio agente: pedir su voz no puede cortar lo que él mismo está escribiendo. */
const cede = (porLigero = false, deLaptop = false) => { ultimoChat = Date.now(); deLaRed?.abort(); if (!deLaptop) deLlave?.abort(); if (!porLigero) alGrande(); };
/**
 * En una llamada contesta el modelo ligero. Mientras nadie habla, el grande va leyendo la plática, por si toca algo delicado: eso siempre lo contesta él.
 * En cuanto ella tiene que contestar o se está haciendo su voz, el grande se congela para no quitarle máquina, y después sigue donde iba.
 */
let deFondo = null, parado = null, urgentes = 0;
const descongela = () => { parado?.kill("SIGCONT"); parado = null; }, frena = () => { if (urgentes && deFondo && !parado) { parado = proceso; parado?.kill("SIGSTOP"); } else if (!urgentes) descongela(); };
const urge = async (job) => { urgentes++; frena(); try { return await job(); } finally { urgentes--; frena(); } };
/** Lo que venga le toca al grande: suelta lo que estaba leyendo. */
const alGrande = () => { deFondo?.abort(); deFondo = null; descongela(); };
function alCorriente(ch, chat) {
  clearTimeout(alCorriente.t); alCorriente.t = setTimeout(() => {
    if (waiting || deFondo || state.phase !== "listo") return; const c = (deFondo = new AbortController()); frena();
    P.warm(ch, { ...chat, ligero: "grande" }, { llm: (b) => llm(b, null, 600000, c.signal), vec }).catch(() => {}).then(() => { if (deFondo === c) { deFondo = null; descongela(); } });
  }, 2500); alCorriente.t.unref?.();
}
const queued = (job, porLigero = false) => { waiting++; cede(porLigero); const r = line.then(job); line = r.catch(() => {}).then(() => { waiting--; }); return r; };

/** Leer la plática antes de que haga falta. Si llega algo de otra cosa se suelta, y lo que ya leyó se queda. */
let adelanto = null;
function adelantar(ch, chat) {
  const c = (adelanto = Object.assign(new AbortController(), { llamada: !!chat.llamada })), lee = () => P.warm(ch, chat, { llm: chat.ligero ? llm : (b) => llm(b, null, 180000, c.signal), vec });
  return queued(() => c.signal.aborted ? null : chat.ligero ? urge(lee) : lee(), chat.ligero).catch(() => {}).finally(() => { if (adelanto === c) adelanto = null; });
}
/**
 * Cuando el chat se queda quieto, el modelo va leyendo la plática como se lee en una llamada, por si marca: así lo primero que le digan no espera a eso.
 * Lo hace de a poquito, para soltarlo en un instante si llega un mensaje.
 */
const PASO = 128, CALMA = +process.env.CALMA || 20000;
async function leerDeAPoco({ messages, chat_template_kwargs }, señal) {
  const pide = async (r, b) => { const x = await fetch(LLM + r, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(b), signal: AbortSignal.any([señal, AbortSignal.timeout(90000)]) }); if (!x.ok) throw new Error("el modelo respondió " + x.status); return x.json(); };
  const { prompt } = await pide("/apply-template", { messages, chat_template_kwargs }), { tokens } = await pide("/tokenize", { content: prompt, add_special: true, parse_special: true });
  if (tokens.length + ocupa[delChat] > CELDAS - 500) return; // no caben los dos: el chat va primero
  for (let n = tokens.findIndex((t, i) => t !== leidoEnOtro[i]); n >= 0 && n < tokens.length; ) {
    n = Math.min(n + PASO, tokens.length); const r = await pide("/completion", { prompt: tokens.slice(0, n), n_predict: 0, cache_prompt: true, id_slot: 1 - delChat }); leidoEnOtro = tokens.slice(0, n); anota(1 - delChat, r.timings);
  }
  hayLlamada = true;
}
/** Las fichas de una petición del agente: cuántas son, y cuáles, para saber después qué parte ya está leída. */
async function fichas({ messages }) { const p = async (r, b) => (await fetch(LLM + r, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(b), signal: AbortSignal.timeout(20000) })).json(); try { return (await p("/tokenize", { content: (await p("/apply-template", { messages, chat_template_kwargs: A.FIRME.chat_template_kwargs })).prompt, add_special: true, parse_special: true })).tokens; } catch { return []; } }
/** Hasta dónde son iguales dos lecturas. */
const igualHasta = (a, b) => { let i = 0; while (i < a.length && i < b.length && a[i] === b[i]) i++; return i; };
let turno = 0, luego = null;
const yaNo = () => { turno++; clearTimeout(luego); };
function porSiMarca(ch, chat, vez = 0) {
  yaNo(); if (ch.deLaRed || deCorrido() || vez > 40) return; const yo = turno;
  luego = setTimeout(async () => {
    const listo = await ratos((s) => P.warm(ch, { ...chat, llamada: true, audio: false, cita: "", tarea: "" }, { llm: (b) => leerDeAPoco(b, s), vec }).then(() => true), true).catch(() => false);
    if (!listo && yo === turno) porSiMarca(ch, chat, vez + 1);
  }, CALMA); luego.unref?.();
}

/**
 * Otra app usa el modelo solo cuando el dueño no está platicando ni en una llamada. Si él escribe a la mitad, se suelta y se vuelve a intentar después.
 * Usa el espacio de la red, no el de los chats: así no borra lo que ya se leyó de la plática.
 */
let deLlave = null, /** El agente leyendo por adelantado. */ lectura = null, filaLlaves = Promise.resolve(), enFila = 0;
const QUIETO = +process.env.QUIETO || 15000, ESPERA = +process.env.ESPERA_LLAVE || 100000;
function prestado(job, señal, quieto = QUIETO) {
  if (enFila >= 4) throw new Bad(429, "Hay varias peticiones antes. Intenta en un momento.");
  enFila++;
  const r = filaLlaves.then(async () => {
    const tope = Date.now() + ESPERA;
    for (let i = 0; i < 4; i++) {
      while (waiting || Date.now() - ultimoChat < quieto) { if (señal?.aborted) throw new Error("colgó"); if (Date.now() > tope) throw new Bad(503, "La IA está ocupada en otra plática. Intenta en un minuto."); await sleep(Math.min(300, quieto || 100)); }
      deLaRed?.abort(); const c = (deLlave = new AbortController()), s = AbortSignal.any([c.signal, ...(señal ? [señal] : [])]), t = line.then(() => { if (s.aborted) throw new Error("cedió"); return job(s); }); line = t.catch(() => {});
      try { return await t; } catch (e) { if (!c.signal.aborted || señal?.aborted) throw e; } finally { deLlave = null; }
    }
    throw new Bad(503, "La IA está ocupada en otra plática. Intenta en un minuto.");
  });
  filaLlaves = r.catch(() => {}).then(() => { enFila--; }); return r;
}

// ---------------------------------------------------------------- API
class Bad extends Error { constructor(code, text) { super(text); this.code = code; } }
const str = (v, max) => { if (typeof v !== "string" || v.length > max) throw new Bad(400, "petición no válida"); return v; };
const list = (v, max) => { if (!Array.isArray(v) || v.length > max) throw new Bad(400, "petición no válida"); return v; };
const when = (v, now) => (Number.isFinite(v) ? Math.min(v, now) : now);
const nivel = (o, claves) => { const r = {}; if (o && typeof o === "object") for (const k of claves) if ([0, 1, 2].includes(o[k])) r[k] = o[k]; return r; };
/** La versión que ve la persona en «Acerca de». Va igual que la de la app. */
const ENTREGA = "3.11.0";
const ANIMO = ["carino", "celos", "alegria", "curiosidad", "confianza", "frustracion", "emocion", "energia", "interes"], TRATO = ["coqueteo", "romance", "sensual", "lenguaje"];
const CITA = /^(?:sin hora|cancelada|(?:hoy|mañana|el [a-záéíóú]{5,9} \d{1,2} de [a-z]{4,10}) a las? \d{1,2}(?::\d{2})? de la (?:madrugada|mañana|tarde|noche))$/;
const DE_ANIMO = new Set(P.SIENTE), TAREAS = { recordatorio: "que le recuerdes algo", investigar: "que investigues algo", publicar: "programar una publicación", recordar: "que guardes un recuerdo", olvidar: "que olvides algo" };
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
  const now = Date.now(), ch = M.characters.find((c) => c.slug === b.personaje) || red?.personaje(b.personaje);
  if (!ch) throw new Bad(404, "ese personaje no existe");
  const messages = list(b.mensajes, 1000).map((m) => { if (m?.role !== "user" && m?.role !== "character") throw new Bad(400, "petición no válida"); return { role: m.role, text: str(m.text, 1200), at: when(m.at, now), visto: str(m.visto ?? "", 1500).trim(), menores: m.menores === true, sexual: m.sexual === true }; });
  const memories = list(b.recuerdos ?? [], 300).map((m) => ({ text: str(m?.text, 300), at: when(m.at, now), tipo: m.tipo === "resumen" ? "resumen" : "dato", stable: m.stable === true }));
  if (ch.deLaRed) memories.push(...red.deLaPersona(ch.slug)); // lo que se dijeron en público; al revés nunca: lo privado no llega a la red
  const evitar = list(b.evitar ?? [], 8).map((t) => str(t, 40).trim()).filter(Boolean), tarea = typeof b.tarea === "string" && Object.hasOwn(TAREAS, b.tarea) ? TAREAS[b.tarea] : null;
  return { ch, chat: { messages, memories, userName: str(b.nombre ?? "", 40), siente: DE_ANIMO.has(b.siente?.e) ? { e: b.siente.e, a: when(b.siente.a, now) } : null, pausa: b.pausa === true, animo: nivel(b.animo, ANIMO), trato: nivel(b.trato, TRATO), evitar, tarea, audio: b.audio === true, complace: b.complace === true, cita: typeof b.cita === "string" && CITA.test(b.cita) ? b.cita : null } };
}
const ready = () => { if (state.phase !== "listo") throw new Bad(503, "encendiendo"); if (waiting >= 6) throw new Bad(429, "Hay mucha gente chateando ahora. Intenta en un momento."); };
/** Cada conexión tiene un tope: un mensaje a la vez y 15 por minuto. En una llamada los turnos son más seguidos, y al soltar uno a medias entra el que sigue. */
const people = new Map();
async function fair(who, job, llamada = false) {
  for (let i = 0; llamada && i < 600 && people.get(who)?.busy; i++) await sleep(50); // si le escribió y enseguida le marcó, la llamada espera a que acabe de contestarle ahí
  const now = Date.now(), p = people.get(who) || { busy: false, at: [] };
  p.at = p.at.filter((t) => now - t < 60000);
  if (p.busy || p.at.length >= (llamada ? 45 : 15)) throw new Bad(429, "Vas muy rápido. Espera un momento.");
  p.busy = true; p.at.push(now); people.delete(who); people.set(who, p); if (people.size > 5000) people.delete(people.keys().next().value);
  try { return await job(); } finally { p.busy = false; }
}
const salida = (r) => ({ burbujas: r.bubbles, siente: r.siento, pausa: r.pausa, motor: P.VERSION });
async function contestar(b, who, alBurbuja = null, señal = null) {
  const { ch, chat } = chatFrom(b), last = [];
  for (let i = chat.messages.length - 1; i >= 0 && chat.messages[i].role === "user"; i--) last.push(chat.messages[i].text);
  if (!last.length) throw new Bad(400, "no hay mensaje que contestar");
  if (last.some((t) => M.inspectInput(t).block)) throw new Bad(422, "ese contenido no está permitido");
  ready();
  chat.llamada = b.llamada === true; chat.quien = huella(b) || who;
  chat.intimo = !ch.deLaRed && b.clave !== undefined && (await clave(b.clave));
  chat.ligero = chat.llamada && deCorrido(); clearTimeout(alCorriente.t); yaNo(); if (adelanto && adelanto.llamada !== chat.llamada) adelanto.abort();
  anotar(ch, chat.intimo); const pidio = Date.now(); let empezo = 0, primera = 0, leyo = null; const sale = alBurbuja; if (sale) alBurbuja = (...x) => { primera ||= Date.now(); return sale(...x); };
  const generar = señal ? (body, alTexto) => llm(body, alTexto, 180000, señal, (x) => (leyo ||= x)) : llm;
  const r = await fair(who, () => queued(() => { if (señal?.aborted) throw new Error("colgó"); empezo = Date.now(); return chat.ligero ? urge(() => P.reply(ch, chat, { llm: generar, vec, alBurbuja })) : P.reply(ch, chat, { llm: generar, vec, alBurbuja }); }, chat.ligero), chat.llamada);
  if (chat.llamada && primera) console.log("llamada: primera frase en", ((primera - pidio) / 1000).toFixed(1), "s; esperó", ((empezo - pidio) / 1000).toFixed(1), "s, leyó", leyo?.prompt_n ?? "?", "en", ((leyo?.prompt_ms || 0) / 1000).toFixed(1), "s"); // solo tiempos
  if (!waiting && !señal?.aborted) { // en la llamada, mientras se oye lo que dijo va leyendo para el turno que sigue
    const now = Date.now(), sigue = { ...chat, siente: { e: r.siento, a: now }, pausa: r.pausa, messages: [...chat.messages, ...r.bubbles.map((text) => ({ role: "character", text, at: now, visto: "" }))] };
    if (chat.ligero) alCorriente(ch, sigue); else if (chat.llamada) adelantar(ch, sigue); else porSiMarca(ch, sigue);
  }
  return salida(r);
}
const { LAPTOP } = require("./llaves.cjs"), enlaces = require("./enlaces.cjs").crear();
/** Lo único que alcanza la llave de una laptop. Ni chats, ni red, ni llaves. Las de `SIN_PASE` revisan lo suyo. */
const DE_LAPTOP = new Set(["/v1/agente", "/v1/estado", "/v1/decir", "/v1/ver"]), SIN_PASE = new Set(["/v1/entrar", "/v1/api", "/v1/enlazar"]);
const llaves = require("./llaves.cjs").crear(process.env.CASA, C.NOMBRES, Date.now, C.NOMBRES.filter((n) => C.COMANDOS[n].falta)), propio = async (f) => { try { return await f(); } catch (e) { throw e.code >= 400 && e.code < 500 && !(e instanceof Bad) ? new Bad(e.code, e.message) : e; } };
/** Lo que pide otra app. No recibe ni busca nada del dueño: solo ve lo que viene en la petición. Nunca abre el modo íntimo, aunque mande la clave. */
const POR_LLAVE = {
  pareja: async (b, k, conModelo) => {
    const ch = M.characters.find((c) => c.slug === (b.personaje ?? "mia")); if (!ch) throw new Bad(404, "ese personaje no existe"); // los de la red saben cosas de su dueño: aquí no
    const m = list(b.mensajes, 40); if (m[m.length - 1]?.role !== "user") throw new Bad(400, "El último mensaje debe ser de la persona (role: user).");
    const { chat } = chatFrom({ personaje: ch.slug, nombre: b.nombre, mensajes: m.map((x) => ({ role: x?.role, text: x?.text, at: x?.at })), recuerdos: list(b.recuerdos ?? [], 40).map((t) => ({ text: t, stable: true })) });
    if (chat.messages.some((x) => x.role === "user" && M.inspectInput(x.text).block)) throw new Bad(422, "ese contenido no está permitido");
    chat.quien = "llave:" + k.id; chat.intimo = false;
    const r = await conModelo((llm) => P.reply(ch, chat, { llm, vec })); return { burbujas: r.bubbles, siente: r.siento, ...(chat.messages.slice(-3).some((x) => x.role === "user" && M.isCrisis(x.text)) ? { aviso: "crisis" } : {}) };
  },
  ver: async (b, k, conModelo) => {
    const i = str(b.imagen, 400000); if (!/^\/9j\/[A-Za-z0-9+/]+={0,2}$/.test(i)) throw new Bad(400, "La imagen debe ser JPEG en base64."); if (!cual.vista) throw new Bad(501, "Este servidor todavía no puede ver fotos.");
    const v = await conModelo((llm) => M.mirar([i], false, llm)); if (v.sexual) throw new Bad(422, "ese contenido no está permitido"); return { descripcion: v.se_ve };
  },
  voz: async (b, k, conModelo, señal) => {
    const t = str(b.texto, 145).trim(), siente = b.siente ?? "calma"; if (!t || !DE_ANIMO.has(siente)) throw new Bad(400, "voz no válida"); const r = M.inspectInput(t); if (r.block || r.flags.has("sexual")) throw new Bad(422, "ese contenido no está permitido");
    const pcm = await conModelo(async (_, s) => { const x = await require("./voz.cjs").sintetizar({ texto: hablado(t), voz: 1, siente, suave: b.suave === true, ambiente: "" }, s); if (!x && s.aborted) throw new Error("cedió"); return x; }); if (!pcm) throw new Bad(503, "Voz temporalmente no disponible"); return { pcm, hz: 24000 };
  },
};
/** ¿Está su voz? Se ensaya una frase al encender y de vez en cuando, en ratos libres: así la app puede decirlo, y la primera frase de verdad no espera a que la voz salga del disco. */
let conVoz = null, ensaye = 0;
(async () => {
  for (;;) {
    await sleep(conVoz ? 60000 : 5000); if (state.phase !== "listo" || waiting || urgentes || (conVoz && Date.now() - Math.max(ultimoChat, ensaye) < 900000)) continue;
    const a = Date.now(), si = !!(await require("./voz.cjs").sintetizar({ texto: "Hola, ya estoy aquí contigo.", voz: 1, siente: "calma", suave: false, ambiente: "" })); ensaye = Date.now();
    if (si !== conVoz) console.log(si ? `voz lista: una frase en ${((Date.now() - a) / 1000).toFixed(1)} s` : "la voz no contesta"); conVoz = si;
  }
})();
/** «q», «vdd» o «tmb» se escriben así, pero se dicen completas. */
const hablado = (t) => { const x = M.util.expand(t); return x.length <= 145 ? x : t; };
const routes = {
  /** Con la clave, este teléfono pasa a ser el dueño y el anterior deja de serlo. */
  "/v1/entrar": async (b, who) => { const h = huella(b); if (!h) throw new Bad(400, "petición no válida"); const si = await fair(who, () => clave(b.clave, "fuera")); if (si && !ABIERTO) mudar(h); return { valida: si }; },
  /** Espera hasta 20 s a que el modelo encienda. */
  "/v1/estado": async (b) => { cede(true, b.llave !== undefined); for (let i = 0; i < 40 && state.phase !== "listo"; i++) await sleep(500); return { fase: state.phase, version: ENTREGA, voz: conVoz, ...(state.modelo ? { modelo: state.modelo } : {}) }; },
  "/v1/preparar": async (b, who) => { const { ch, chat } = chatFrom(b); ready(); await fair(who, () => queued(() => P.warm(ch, chat, { llm, vec }))); return {}; },
  /** Por teléfono: lee la plática mientras la otra persona habla. Si el modelo ya está en algo, no hace falta. */
  "/v1/adelantar": async (b, who) => {
    const { ch, chat } = chatFrom(b); chat.llamada = b.llamada === true; if (chat.llamada && waiting && !adelanto?.llamada) { adelanto?.abort(); await line; } // si marca al abrir el chat, no espera a que lo lea; si ella estaba contestando, sigue en cuanto acabe
    if (waiting || state.phase !== "listo") return {}; yaNo();
    chat.ligero = chat.llamada && deCorrido(); chat.quien = huella(b) || who; chat.intimo = !ch.deLaRed && b.clave !== undefined && (await clave(b.clave)); clearTimeout(alCorriente.t);
    if (!waiting) await adelantar(ch, chat); if (chat.ligero) alCorriente(ch, chat); else if (!chat.llamada) porSiMarca(ch, chat); return {};
  },
  "/v1/responder": contestar,
  /** Igual que «responder», pero cada mensaje llega en cuanto está escrito y revisado. */
  "/v1/charla": contestar,
  /** El audio de una frase. Con `seguido`, llega por pedazos conforme se hace. */
  "/v1/decir": async (b, who, alPedazo, señal) => {
    const texto = str(b.texto, 145).trim();
    if (!(M.characters.some(c => c.slug === b.personaje) || red?.personaje(str(b.personaje, 80))) || ![1, 2].includes(b.voz) || !texto || !DE_ANIMO.has(b.siente))
      throw new Bad(400, "voz no válida");
    if (M.inspectInput(texto).block) throw new Bad(422, "ese contenido no está permitido");
    cede(true, b.llave !== undefined);
    const di = (t) => urge(() => require("./voz.cjs").sintetizar({ texto: hablado(t), voz: b.voz, siente: b.siente, suave: b.suave === true, ambiente: ["calle", "movimiento"].includes(b.ambiente) ? b.ambiente : "" }, señal, alPedazo)), llano = texto.replace(/[¡¿]/g, "").replace(/[!?]+/g, ".");
    let pcm = await di(texto); if (!pcm && !señal?.aborted && llano !== texto) pcm = await di(llano); // hay frases que con «¡!» no le salen; así no cambia a la voz del teléfono a media plática
    if (!pcm) throw new Bad(503, "Voz temporalmente no disponible");
    return alPedazo ? { hz: 24000 } : { pcm, hz: 24000 };
  },
  /**
   * LÍA AGENTE, el modo de trabajo. La respuesta llega por trozos conforme se escribe. Es el mismo dueño: no espera como otra app.
   * Si a la mitad Lía pareja tiene algo que contestar, ella va primero; después se empieza de nuevo («otra»). Con `leer` solo lee la plática, para que la primera respuesta no espere a eso.
   */
  "/v1/agente": async (b, who, manda, señal) => propio(async () => {
    let pide = A.armar(b, M); ready(); yaNo();
    let son = await fichas(pide); if (pide.herramientas && son.length > 8192 - 60 - pide.largo) { pide = A.armar(b, M, Date.now(), true); son = await fichas(pide); } // el código y las tablas ocupan más de lo que parece
    const antes = lectura; antes?.abort(); // lo que se leía ya no importa: esto trae más
    if (b.leer === true) {
      const yo = (lectura = new AbortController()); if (!waiting && (!deLlave || antes)) await prestado((s) => leerDeAPoco({ messages: pide.messages, chat_template_kwargs: A.FIRME.chat_template_kwargs }, s), señal ? AbortSignal.any([yo.signal, señal]) : yo.signal, 0).catch(() => {});
      if (lectura === yo) lectura = null; hayLlamada = false; return {};
    }
    const t = Date.now(); let vez = 0;
    const r = await fair("agente:" + (huella(b) || who), () => prestado((s) => {
      if (vez++) manda?.({ otra: true }); const ya = leidoEnOtro; let empezo = false; const l = (body, al, fin) => llm(body, (x) => { empezo = true; return al(x); }, 400000, s, fin);
      return (pide.herramientas ? A.paso(pide, { llm: l, M, manda: (x) => manda?.(x) }) : A.contestar(pide, { llm: l, M, alTrozo: (x) => manda?.({ trozo: x }) })).finally(() => { leidoEnOtro = empezo ? son : son.slice(0, igualHasta(ya, son)); }); // lo leído se queda: el siguiente mensaje sigue desde ahí
    }, señal, 0), true);
    console.log("agente:", r.usa ? "pidió " + r.usa : "contestó", "en", ((Date.now() - t) / 1000).toFixed(1), "s", pide.midio || ""); return r; // sin contenido
  }),
  /** Las llaves del dueño: verlas, crear una (se muestra una sola vez) o borrarla. */
  "/v1/llaves": async (b) => propio(() => (b.accion === "mirar" ? { nombre: enlaces.mirar(b.codigo).nombre } : b.accion === "aceptar" ? enlaces.aceptar(b.codigo, (nombre) => llaves.nueva({ nombre, puede: [LAPTOP] })) : b.accion === "crear" ? llaves.nueva(b) : b.accion === "borrar" ? llaves.borrar(str(b.id, 20)) : llaves.ver())),
  /** Una laptop que todavía no tiene llave: pide un código y espera a que el dueño lo acepte en su teléfono. */
  "/v1/enlazar": async (b, who) => propio(() => (b.accion === "esperar" ? enlaces.esperar(b) : fair("enlazar:" + who, async () => enlaces.pedir(b)))),
  /** Otra app, con su llave. `comando` dice qué quiere; «comandos» enseña lo que puede hacer. */
  "/v1/api": async (b, who, alBurbuja, señal) => propio(async () => {
    const k = llaves.de(b.llave), c = str(b.comando ?? "", 30); if (c === "comandos") return { nombre: k.nombre, puede: k.puede, tope: k.tope, comandos: Object.fromEntries(C.NOMBRES.map((n) => [n, { que: C.COMANDOS[n].que, listo: !C.COMANDOS[n].falta, ejemplo: C.COMANDOS[n].ejemplo }])) };
    if (!Object.hasOwn(C.COMANDOS, c)) throw new Bad(404, "Ese comando no existe. Pide «comandos» para ver la lista."); llaves.permiso(k, c); if (C.COMANDOS[c].falta) throw new Bad(501, C.COMANDOS[c].falta);
    if (state.phase !== "listo") throw new Bad(503, "La IA está encendiendo. Intenta en unos minutos.");
    const t = Date.now(), conModelo = (job) => fair("llave:" + k.id, () => prestado((s) => { if (!llaves.sigue(k)) throw new Bad(401, "Esa llave no existe o ya se borró."); return job(({ lugar, ...body }, alTexto) => llm(body, alTexto, 180000, s), s); }, señal));
    const r = POR_LLAVE[c] ? await POR_LLAVE[c](b, k, conModelo, señal) : await conModelo((llm) => C.hacer(c, b, { llm, M }));
    llaves.anotar(k); console.log("llave:", c, "en", ((Date.now() - t) / 1000).toFixed(1), "s"); return r; // ni quién ni qué pidió
  }),
  /** El personaje escribe primero. Mismo cuerpo que «responder», pero sin nada pendiente de contestar. */
  "/v1/escribir": async (b, who) => {
    const { ch, chat } = chatFrom(b), last = chat.messages[chat.messages.length - 1];
    if (last?.role === "user") throw new Bad(400, "hay un mensaje sin contestar");
    // En crisis nadie inicia plática casual.
    if (chat.messages.some((m) => m.role === "user" && Date.now() - m.at < 24 * 3600e3 && M.isCrisis(m.text))) throw new Bad(409, "ahora no");
    ready();
    const motivo = M.MOTIVOS.includes(b.motivo) || P.MOTIVOS.includes(b.motivo) ? b.motivo : null, plan = str(b.plan ?? "", 300);
    chat.llamada = motivo === "llamar";
    return salida(await fair(who, () => queued(() => P.open(ch, chat, { llm, vec }, Date.now(), motivo, plan))));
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
    if (!cual.vista) throw new Bad(501, "Este servidor todavía no puede ver fotos.");
    ready();
    const v = await fair(who, () => queued(() => M.mirar(imagenes, b.video === true, llm, { busca: str(b.busca ?? "", 200).replace(/[«»\s]+/g, " ").trim(), pantalla: b.pantalla === true })));
    if (v.menores && v.sexual) throw new Bad(422, "ese contenido no está permitido");
    return v;
  },
  /** Lo importante de una etapa de la plática. */
  "/v1/resumir": async (b, who) => { const { ch, chat } = chatFrom(b); ready(); return { puntos: await fair(who, () => queued(() => M.resumir(ch, chat.messages.slice(-160), llm))) }; },
};
/** La red vive aparte: si su base falla o la versión de Node no la trae, los personajes de siempre siguen contestando. */
let red = null;
if (process.env.RED !== "0") try { red = require(path.join(__dirname, "red.cjs")).crearRed({ casa: process.env.RED_CASA || CASA || fs.mkdtempSync(path.join(os.tmpdir(), "red-")), M, pensar, ratos, vec, poblar: +process.env.POBLACION || 1500 }); } catch (e) { console.error("la red de IA no encendió:", e.message); }
const RED = ["feed", "hilo", "perfil", "gente", "grupos", "grupo", "unirse", "seguir", "gustar", "publicar", "comentar", "borrar", "reportar", "novedades", "panel", "mando"];
for (const x of RED) { const url = "/v1/red/" + x; routes[url] = async (b) => { if (!red) throw new Bad(503, "La red de IA no está encendida."); try { return await red.rutas[url](b); } catch (e) { throw e.code >= 400 && e.code < 500 ? new Bad(e.code, e.message) : e; } }; }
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
const porPedazos = (t) => { try { return JSON.parse(t)?.seguido === true; } catch { return false; } };
/** Todo lo que pasa después de abrir el mensaje, errores incluidos, vuelve cifrado. */
async function answer(url, { text, quien }, alBurbuja, señal) {
  const t = Date.now();
  try {
    let b = null; try { b = JSON.parse(text); } catch { /* abajo */ }
    if (!b || typeof b !== "object") throw new Bad(400, "petición no válida");
    if (b.llave !== undefined && DE_LAPTOP.has(url)) await propio(() => { const k = llaves.de(b.llave); llaves.permiso(k, LAPTOP, url !== "/v1/estado"); if (url !== "/v1/estado") llaves.anotar(k); });
    else if (!SIN_PASE.has(url)) pasar(b);
    const cuerpo = await routes[url](b, quien, alBurbuja, señal);
    if (url === "/v1/responder" || url === "/v1/charla" || url === "/v1/escribir") console.log(new Date().toISOString().slice(11, 19), "mensaje contestado en", ((Date.now() - t) / 1000).toFixed(1), "s"); // sin contenido
    return { estado: 200, cuerpo };
  } catch (e) {
    if (señal?.aborted) return { estado: 499, cuerpo: {} };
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
    if (url === "/v1/charla" || url === "/v1/agente" || (url === "/v1/decir" && porPedazos(m.text))) { // un renglón cifrado por mensaje o pedazo de voz; cada uno atado a su lugar, y el último dice que terminó
      let n = 0, fila = Promise.resolve(); res.writeHead(200, { "Content-Type": "text/plain" }); res.flushHeaders();
      const manda = (o) => { const k = n++; fila = fila.then(async () => { res.write((await X.responder(m.ses, JSON.stringify(o), url, m.id + "|" + k)) + "\n"); }); };
      const corte = new AbortController();
      res.once("close", () => { if (!res.writableEnded) corte.abort(); });
      const fin = await answer(url, m, url === "/v1/decir" ? (pcm) => manda({ pcm }) : url === "/v1/agente" ? manda : (t, siente) => manda({ burbuja: t, siente }), corte.signal);
      if (!corte.signal.aborted) manda({ fin: true, ...fin });
      await fila;
      return res.end();
    }
    const corte = new AbortController(); if (url === "/v1/decir" || url === "/v1/api") res.once("close", () => { if (!res.writableEnded) corte.abort(); }); // si la interrumpen, deja de generar esa frase
    const out = await X.responder(m.ses, JSON.stringify(await answer(url, m, null, corte.signal)), url, m.id);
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
process.on("SIGTERM", () => { try { red?.apagar(); } catch { /* ya estaba cerrada */ } process.exit(0); });
