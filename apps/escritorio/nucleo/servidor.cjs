// El enlace con tu servidor. Todo viaja cifrado con el mismo sistema del teléfono (apps/nube/www/cifrado.js) y solo se le habla al servidor de tu código: si su huella no es la misma, no se manda nada.
"use strict";
const { fallo } = require("./fallo.cjs"), crypto = require("crypto");
const SITIO = /^https?:\/\/[A-Za-z0-9]([A-Za-z0-9.-]{0,98}[A-Za-z0-9])?(:\d{2,5})?$/;
const SIN = "No hay conexión con tu servidor. Revisa el internet de esta computadora; si está bien, el servidor puede estar apagado o encendiéndose.", OTRO = "Ese servidor no es el tuyo: su huella cambió. No se le mandó nada.";
const espera = (ms, señal) => new Promise((ok, no) => { const t = setTimeout(ok, ms); señal?.addEventListener("abort", () => { clearTimeout(t); no(fallo("Se detuvo.", 499)); }, { once: true }); });
const huellaDe = (p) => crypto.createHash("sha256").update(Buffer.concat([Buffer.from(p.kem, "base64"), Buffer.from(p.x, "base64")])).digest("hex");

/** El código que da la app del teléfono: dirección, llave y huella del servidor. null si no es uno. */
function leerCodigo(t) {
  const m = /^fame1_([A-Za-z0-9_-]+)$/.exec(String(t || "").replace(/\s+/g, "")); if (!m) return null;
  try { const o = JSON.parse(Buffer.from(m[1], "base64url").toString("utf8")); return SITIO.test(o.u) && /^fame_[A-Za-z0-9_-]{43}$/.test(o.l) && /^[0-9a-f]{64}$/.test(o.h) ? { u: o.u, l: o.l, h: o.h } : null; } catch { return null; }
}

/** `datos`: { u: dirección, l: llave, h: huella }. `cifrado`: el del proyecto. `trae`: fetch, para las pruebas. */
function crear(datos, cifrado, trae = fetch) {
  let publica = null;
  async function sesion(señal) {
    if (!publica) {
      let p; try { const r = await trae(datos.u + "/conexion.json", { redirect: "error", signal: AbortSignal.any([AbortSignal.timeout(15000), ...(señal ? [señal] : [])]) }); p = await r.json(); } catch { throw fallo(señal?.aborted ? "Se detuvo." : SIN, señal?.aborted ? 499 : 0); }
      let h = ""; try { h = p.v === 2 ? huellaDe(p) : ""; } catch { /* no es */ } if (h !== datos.h) throw fallo(OTRO, 495); publica = p;
    }
    return cifrado.sesion(publica);
  }
  const abrir = (j) => { if (j.estado !== 200) throw fallo(j.cuerpo?.error || "El servidor no pudo contestar.", j.estado); return j.cuerpo; };
  const manda = async (ruta, cuerpo, señal) => { const ses = await sesion(señal), m = await cifrado.pedir(ses, JSON.stringify({ ...cuerpo, llave: datos.l }), ruta); return { ses, m, r: await trae(datos.u + ruta, { method: "POST", headers: { "Content-Type": "text/plain" }, body: m.datos, redirect: "error", signal: señal }) }; };
  const viejo = () => fallo("Tu servidor todavía no tiene esta función. Actualízalo y vuelve a intentar.", 404);

  /** Pregunta y espera la respuesta completa. */
  async function pedir(ruta, cuerpo = {}, { señal, tope = 60000 } = {}) {
    const s = AbortSignal.any([AbortSignal.timeout(tope), ...(señal ? [señal] : [])]);
    try { const { ses, m, r } = await manda(ruta, cuerpo, s), t = await r.text(); if (r.status === 404) throw viejo(); return abrir(JSON.parse(await cifrado.leer(ses, t, ruta, m.id))); }
    catch (e) { if (e.codigo !== undefined) throw e; publica = null; throw fallo(señal?.aborted ? "Se detuvo." : SIN, señal?.aborted ? 499 : 0); }
  }
  /** La respuesta llega por renglones, cada uno cifrado y atado a su lugar. Termina en el que trae `fin`: si falta, se cortó. */
  async function seguido(ruta, cuerpo, alLlegar, señal, silencio = 420000) {
    const mudo = new AbortController(), s = AbortSignal.any([mudo.signal, ...(señal ? [señal] : [])]); let reloj; const oye = () => { clearTimeout(reloj); reloj = setTimeout(() => mudo.abort(), silencio); };
    try {
      oye(); const { ses, m, r } = await manda(ruta, cuerpo, s); if (r.status === 404) throw viejo(); const l = r.body.pipeThrough(new TextDecoderStream()).getReader(); let junto = "", n = 0;
      if (r.status !== 200) throw new Error("respondió " + r.status);
      for (;;) {
        const { value, done } = await l.read(); if (done) throw new Error("incompleto"); oye(); junto += value;
        for (let i; (i = junto.indexOf("\n")) >= 0; junto = junto.slice(i + 1)) { const j = JSON.parse(await cifrado.leer(ses, junto.slice(0, i), ruta, m.id + "|" + n++)); if ("fin" in j) { l.cancel().catch(() => {}); return abrir(j); } alLlegar(j); }
      }
    } catch (e) { if (e.codigo !== undefined) throw e; publica = null; throw fallo(señal?.aborted ? "Se detuvo." : SIN, señal?.aborted ? 499 : 0); } finally { clearTimeout(reloj); }
  }
  /** Mientras se enciende o se actualiza, contesta que no está listo: se espera hasta un minuto. */
  async function listo(señal) { for (let i = 0; ; i++) { const e = await pedir("/v1/estado", {}, { señal, tope: 15000 }); if (e.fase === "listo") return e; if (i >= 20) throw fallo("Tu servidor se está encendiendo. Tarda unos minutos.", 503); await espera(3000, señal); } }
  return {
    datos, pedir, seguido, listo, estado: () => pedir("/v1/estado", {}, { tope: 12000 }),
    /** Un paso del agente. Si se corta a la mitad se vuelve a pedir una vez, borrando lo que iba. */
    async agente(cuerpo, alLlegar, señal) {
      let dio = false; const una = () => seguido("/v1/agente", cuerpo, (x) => { dio = true; alLlegar(x); }, señal);
      try { return await una(); } catch (e) { if (cuerpo.leer || (e.codigo !== 0 && e.codigo !== 503)) throw e; if (dio) alLlegar({ otra: true }); await listo(señal); return una(); }
    },
  };
}
/** Dónde está el servidor: el mismo aviso público que lee el teléfono, por HTTPS. Trae la dirección y las llaves públicas; nada secreto. */
async function buscar(aviso, trae = fetch) {
  let p; try { const r = await trae(aviso + "?" + Math.floor(Date.now() / 60000), { redirect: "error", signal: AbortSignal.timeout(15000) }); p = await r.json(); } catch { throw fallo("No se encontró tu servidor. Revisa el internet de esta computadora.", 0); }
  const u = p.url || aviso.slice(0, aviso.lastIndexOf("/")); if (p.v !== 2 || !SITIO.test(u)) throw fallo("No se encontró tu servidor. Intenta más tarde.", 0); return { u, h: huellaDe(p) };
}
module.exports = { crear, buscar, leerCodigo, huellaDe, SITIO, SIN, OTRO };
