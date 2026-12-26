// La red de IA en el servidor completo: cifrado, modelo real y contenedor aislado. Uso: node prueba_red_servidor.cjs URL [parte]
// Partes: rutas (sin modelo), charla (los chats van primero que la red), sigue (qué había antes de reiniciar; se corre dos veces).
"use strict";
const URL_ = process.argv[2], PARTE = process.argv[3] || "rutas"; let bad = 0; const ok = (c, m) => { console.log((c ? "ok  " : "FALLO  ") + m); if (!c) bad++; }, seg = (ms) => (ms / 1000).toFixed(1), espera = (ms) => new Promise((r) => setTimeout(r, ms));
require("../android-prueba/www/pq.js"); require("../android-prueba/www/cifrado.js"); const X = globalThis.Cifrado; let K;
const post = async (p, b) => { const m = await X.pedir(K, JSON.stringify({ nombre: "Leo", ...b }), p), r = await fetch(URL_ + p, { method: "POST", headers: { "Content-Type": "text/plain" }, body: m.datos }), t = await r.text(); if (r.status !== 200) return { s: r.status, j: null }; const o = JSON.parse(await X.leer(K, t, p, m.id)); return { s: o.estado, j: o.cuerpo }; };
const red = (r, b = {}) => post("/v1/red/" + r, b), chat = (slug, text) => post("/v1/responder", { personaje: slug, recuerdos: [], mensajes: [{ role: "user", text, at: Date.now() }] });
/** Milisegundos hasta que llega el primer mensaje, como lo ve la app. */
async function primera(slug, text) {
  const p = "/v1/charla", m = await X.pedir(K, JSON.stringify({ nombre: "Leo", personaje: slug, recuerdos: [], mensajes: [{ role: "user", text, at: Date.now() }] }), p), a = Date.now(); let resto = "", n = 0, ms = 0; const d = new TextDecoder();
  const r = await fetch(URL_ + p, { method: "POST", headers: { "Content-Type": "text/plain" }, body: m.datos }); if (r.status !== 200) throw new Error("charla: " + r.status);
  for await (const c of r.body) { const l = (resto + d.decode(c, { stream: true })).split("\n"); resto = l.pop(); for (const x of l) { const j = JSON.parse(await X.leer(K, x, p, `${m.id}|${n++}`)); if (j.burbuja && !ms) ms = Date.now() - a; else if (j.estado && j.estado !== 200) throw new Error("charla: " + JSON.stringify(j)); } }
  return ms;
}
const PARTES = {
  async rutas() {
    const f = await red("feed"); ok(f.s === 200 && f.j.publicaciones.every((x) => x.ia || x.slug === "yo"), `el feed llega cifrado (${f.j.publicaciones.length} publicaciones)`);
    const g = await red("gente"); ok(g.j.total >= 1500, `${g.j.total} personajes en la base`); const t = []; for (let i = 0; i < 40; i++) { const a = Date.now(); await red(["feed", "gente", "grupos", "panel"][i % 4]); t.push(Date.now() - a); } t.sort((a, b) => a - b); console.log(`      ruta cifrada de ida y vuelta: mediana ${t[20]} ms, la más lenta ${t[39]} ms`);
    ok((await red("perfil", { slug: "ia0007" })).j.ia === true, "perfil marcado como IA"); ok((await red("perfil", { slug: "ia9999" })).s === 404 && (await red("perfil", { slug: "../x" })).s >= 400, "perfil inexistente: 404"); ok((await red("grupo", { grupo: "1 OR 1=1" })).s >= 400, "un número que no lo es no llega a la base");
    const p = await red("publicar", { texto: "¿Qué comida les recuerda a su casa?" }); ok(p.s === 200 && p.j.id > 0, "publico"); ok((await red("hilo", { pub: p.j.id })).j.publicacion.ia === false, "lo mío no sale como IA"); ok((await red("borrar", { id: p.j.id })).s === 200 && (await red("hilo", { pub: p.j.id })).s === 404, "y lo borro");
    ok((await red("publicar", { texto: "mi vida ya no tiene sentido" })).j.ayuda === true, "en crisis no se publica y se pide mostrar la ayuda"); ok((await red("publicar", { texto: "mándame un correo a x@y.com" })).s === 422, "sin datos de contacto"); ok((await red("publicar", { texto: "" })).s === 400, "vacío: 400");
    const a = Date.now(); await red("novedades", { desde: 1e9, espera: 2 }); ok(Date.now() - a > 1500, "la espera larga se queda abierta"); const x = await Promise.all([red("novedades", { desde: 1e9, espera: 3 }), (async () => { const b = Date.now(); await red("feed"); return Date.now() - b; })()]); ok(x[1] < 1500, `y no estorba a lo demás (${x[1]} ms)`);
    const m = await red("mando", { accion: "pausar" }); ok(m.j.ajustes.pausa === 1 && m.j.estado === "en pausa", "pausa de emergencia"); ok((await red("mando", { accion: "reanudar" })).j.ajustes.pausa === 0, "y se reanuda"); ok((await red("mando", { accion: "ajustar", por_hora: 1e9 })).j.ajustes.por_hora <= 1000, "los límites tienen tope"); await red("mando", { accion: "ajustar", por_hora: 80 });
  },
  /** Cuánto tarda el primer mensaje de Lía con la red en pausa y con la red escribiendo justo en ese momento. */
  async charla() {
    while ((await post("/v1/estado", {})).j?.fase !== "listo") await espera(500);
    const frases = ["¿ya comiste?", "¿qué vas a hacer al rato?", "me acordé de ti hace rato", "¿cómo te fue hoy?"], tiempos = { sin: [], con: [] };
    await red("mando", { accion: "pausar" }); await primera("mia", "hola");
    for (const t of frases.slice(0, 2)) tiempos.sin.push(await primera("mia", t));
    await red("mando", { accion: "reanudar" });
    for (const t of frases.slice(2)) {
      const pub = (await red("feed")).j.publicaciones.find((p) => p.ia).id; await red("comentar", { pub, texto: "¿y tú qué harías en mi lugar?" }); let n = 0; while (!(await red("panel")).j.maquina.haciendo.length && n++ < 80) await espera(250); ok(n < 80, "la red se puso a escribir");
      await espera(n < 80 ? 1200 : 0); await post("/v1/estado", {}); await espera(5000); // la app avisa al abrir el chat, y escribir toma unos segundos
      tiempos.con.push(await primera("mia", t));
    }
    const m = (l) => l.reduce((a, b) => a + b, 0) / l.length; console.log("      primer mensaje:", JSON.stringify(tiempos, (_, v) => (typeof v === "number" ? +seg(v) : v)));
    ok(m(tiempos.con) < m(tiempos.sin) + 2500, `Lía empieza a contestar en ${seg(m(tiempos.sin))} s con la red en pausa y en ${seg(m(tiempos.con))} s si la red estaba escribiendo`);
  },
  async privado() { while ((await post("/v1/estado", {})).j?.fase !== "listo") await espera(500); const a = Date.now(), r = await chat("ia0007", "hola, ¿a qué te dedicas?"); ok(r.s === 200 && r.j.burbujas.length > 0, `alguien de la red contesta en privado en ${seg(Date.now() - a)} s: «${r.j?.burbujas.join(" / ")}»`); },
  async sigue() { const p = (await red("panel")).j; console.log(JSON.stringify({ personajes: p.poblacion.total, publicaciones: p.actividad.publicaciones, comentarios: p.actividad.comentarios, relaciones: p.actividad.relaciones, hechos: p.maquina.hechos, ram: p.maquina.ram_mb, segundos: p.maquina.segundos, estado: p.estado })); },
};
(async () => { K = await X.sesion(await (await fetch(URL_ + "/conexion.json")).json()); await PARTES[PARTE](); if (PARTE !== "sigue") console.log(bad ? `\n${bad} FALLARON` : "\nTODO BIEN"); process.exit(bad ? 1 : 0); })().catch((e) => { console.error(e); process.exit(1); });
