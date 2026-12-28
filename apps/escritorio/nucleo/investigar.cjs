// Busca y lee páginas públicas. No usa ninguna llave ni cuenta, y nunca manda tu nombre ni tu plática: solo lo que se busca.
// Es la misma lógica del teléfono (apps/android/…/lia/Investigacion.kt).
"use strict";
const https = require("https"), dns = require("dns"), net = require("net");
const { liso } = require("./fechas.cjs");
const TOPE = 3000000, TITULAR = "Titular de noticia", cod = encodeURIComponent;
const ACTUAL = /\b(noticias?|hoy|ayer|ultim[oa]s?|recientes?|actual(es|mente|idad)?|semana|mes|ahorita|paso con|quien gano|20[2-9]\d)\b/;
const VACIAS = new Set("que cual cuales como donde cuando cuanto cuanta cuantos quien por para sobre los las una uno del con son esta este hay mas fue ser sera tiene the mejor dime saber quiero noticia noticias ultima ultimas ultimo ultimos reciente recientes hoy".split(" "));

/** Solo páginas públicas con https: nada de la red de tu casa ni de esta computadora. */
function segura(u) { try { const x = new URL(u), h = x.hostname.toLowerCase(); return x.protocol === "https:" && !x.port && !x.username && !x.password && h.includes(".") && !net.isIP(h.replace(/^\[|\]$/g, "")) && !/\.(local|localhost|internal|lan|home|corp)\.?$/.test(h); } catch { return false; } }
/** Direcciones que no son de internet: la propia máquina, la red de la casa o la del proveedor. */
function privada(ip) {
  if (net.isIPv4(ip)) { const [a, b] = ip.split(".").map(Number); return a === 0 || a === 10 || a === 127 || a >= 224 || (a === 100 && b >= 64 && b < 128) || (a === 169 && b === 254) || (a === 172 && b >= 16 && b < 32) || (a === 192 && (b === 168 || b === 0)) || (a === 198 && (b === 18 || b === 19)); }
  const x = ip.toLowerCase(), v4 = /^::(?:ffff:)?(\d+\.\d+\.\d+\.\d+)$/.exec(x); return v4 ? privada(v4[1]) : !/^[23]/.test(x); // de las IPv6, solo 2000::/3 es internet
}
/** La dirección se revisa justo al conectar: aunque el nombre cambie de lugar a medio camino, nunca se conecta a algo privado. */
const mirar = (host, op, cb) => dns.lookup(host, { ...op, all: true }, (e, l) => { if (e) return cb(e); const m = l.find((x) => privada(x.address)); if (m || !l.length) return cb(new Error("enlace no permitido")); return op.all ? cb(null, l) : cb(null, l[0].address, l[0].family); });

function una(u, datos, señal) {
  return new Promise((ok, no) => {
    const q = https.request(u, { method: datos ? "POST" : "GET", lookup: mirar, signal: señal, timeout: 15000, headers: { "User-Agent": "ORIGEN/0.1", "Accept-Language": "es", Accept: "text/html,application/json,application/xml;q=0.9,text/plain;q=0.8", ...(datos ? { "Content-Type": "application/x-www-form-urlencoded", "Content-Length": Buffer.byteLength(datos) } : {}) } }, (r) => {
      const tipo = r.headers["content-type"] || "", c = r.statusCode;
      if (c >= 300 && c < 400) { r.resume(); return r.headers.location ? ok({ va: new URL(r.headers.location, u).href }) : no(new Error("sin destino")); }
      if (c !== 200) { r.resume(); return no(new Error("la página respondió " + c)); }
      if (tipo && !/text|json|xml/.test(tipo)) { r.destroy(); return no(new Error("no es una página de texto")); }
      const l = []; let n = 0; const fin = () => { let d; try { d = new TextDecoder((/charset="?([\w-]+)/i.exec(tipo) || [])[1] || "utf-8"); } catch { d = new TextDecoder(); } ok({ texto: d.decode(Buffer.concat(l)) }); };
      r.on("data", (x) => { l.push(x); if ((n += x.length) >= TOPE) { r.destroy(); fin(); } }); r.on("end", fin); r.on("error", no);
    });
    q.on("timeout", () => q.destroy(new Error("la página tardó demasiado"))); q.on("error", no); q.end(datos);
  });
}
/** Sigue hasta 4 saltos y revisa cada uno. */
async function traer(u, datos, señal) { for (let i = 0; i < 5; i++) { if (!segura(u)) throw new Error("enlace no permitido"); const r = await una(u, datos, señal); if (!r.va) return r.texto; u = r.va; } throw new Error("demasiadas redirecciones"); }

const LETRAS = { nbsp: " ", quot: '"', "#39": "'", apos: "'", lt: "<", gt: ">", aacute: "á", eacute: "é", iacute: "í", oacute: "ó", uacute: "ú", ntilde: "ñ", amp: "&" };
const sinEtiquetas = (h) => h.replace(/<[^>]+>/g, " ").replace(/&(?:(nbsp|quot|#39|apos|lt|gt|[aeiou]acute|ntilde|amp)|#(\d{2,6}));/g, (_, k, n) => { if (k) return LETRAS[k]; try { return String.fromCodePoint(+n); } catch { return " "; } }).replace(/\s+/g, " ").trim();
/** «¿cuánto mide la torre Eiffel?» → «mide torre Eiffel». */
const claves = (p) => p.split(/[^\p{L}\p{N}.-]+/u).filter((x) => { const d = liso(x); return x.length > 1 && !VACIAS.has(d) && (d.length > 2 || /\d/.test(d)); }).join(" ").slice(0, 120);
/** Un titular entra si trae al menos dos tercios de lo que se preguntó. */
const alCaso = (titulo, q) => { const r = [...new Set(q.split(" ").filter((x) => x.length > 2).map((x) => liso(x).slice(0, 5)))], t = liso(titulo); return r.length > 0 && r.filter((x) => t.includes(x)).length * 3 >= r.length * 2; };
const sitioDe = (u) => new URL(u).hostname.replace(/^www\./, ""), sinRepetir = (l) => l.filter((x, i) => l.findIndex((y) => y.url === x.url) === i);

function resultados(h) {
  const dice = [...h.matchAll(/<td class=['"]result-snippet['"]>([\s\S]*?)<\/td>/g)].map((m) => [m.index, sinEtiquetas(m[1])]), l = [...h.matchAll(/<a [^>]*href="([^"]+)"[^>]*class=['"]result-link['"][^>]*>([\s\S]*?)<\/a>/g)];
  return sinRepetir(l.flatMap((m, i) => { const x = m[1].replace(/&amp;/g, "&"), d = /[?&]uddg=([^&]+)/.exec(x); let u = x; if (d) try { u = decodeURIComponent(d[1]); } catch { return []; }
    if (!segura(u) || /(^|\.)duckduckgo\.com$/.test(new URL(u).hostname)) return []; const de = m.index + m[0].length, hasta = l[i + 1]?.index ?? h.length;
    return [{ titulo: sinEtiquetas(m[2]), sitio: sitioDe(u), url: u, fecha: "", texto: (dice.find(([k]) => k >= de - 1 && k <= hasta) || [0, ""])[1] }]; }));
}

/** El texto de la página sin perder tablas ni precios: cada fila va en un renglón y los pedazos cortos seguidos van juntos («Horno de gas · $18,900»). */
function cuerpo(h) {
  const vende = [...h.matchAll(/<script[^>]*application\/ld\+json[^>]*>([\s\S]*?)<\/script>/gi)].map((m) => m[1]).filter((j) => j.includes('"Product"')).slice(0, 12).flatMap((j) => {
    const de = (k) => (new RegExp(`"${k}"\\s*:\\s*"?([^",}\\]]{1,140})`).exec(j) || [])[1]?.trim(), n = de("name"), p = de("price") ?? de("lowPrice"); return n && p ? [sinEtiquetas(`${n}: precio ${p} ${de("priceCurrency") || ""}`)] : []; });
  const s = h.replace(/<!--[\s\S]*?-->|<(script|style|noscript|nav|footer|aside|svg|select|button)\b[\s\S]*?<\/\1>/gi, " ").replace(/\s+/g, " ").replace(/<\/t[dh]>\s*<t[dh]\b/gi, " | <td").replace(/<\/?(p|div|li|ul|ol|tr|table|h[1-6]|section|article|br|dt|dd|header|main)\b[^>]*>/gi, "\n");
  const l = vende; let junto = ""; const suelta = () => { if (junto.length > 25 || (junto.length > 8 && /\d/.test(junto))) l.push(junto); junto = ""; };
  for (const x of s.split("\n")) { const r = sinEtiquetas(x).replace(/^[ |]+|[ |]+$/g, ""); if (r.length < 2) continue; if (r.length > 70) { suelta(); l.push(r); } else { if (junto.length + r.length > 160) suelta(); junto += (junto ? " · " : "") + r; } }
  suelta(); return [...new Set(l)].join("\n");
}
/** Lo primero de la página y las frases que más tienen que ver con lo que se busca, en su orden. */
function relevante(t, busca, tope = 880) {
  const f = t.split(/(?<=[.!?])\s+|\n+/).map((x) => x.trim()).filter((x) => x.length >= 20 && x.length <= 500 && !x.startsWith("==")); if (!f.length) return t.slice(0, tope);
  const r = claves(busca).split(" ").filter((x) => x.length > 2).map((x) => liso(x).slice(0, 5)), peso = f.map((x, i) => { const y = liso(x); return r.filter((w) => y.includes(w)).length * 10 + (i < 2 ? 12 : 0) + (/\d/.test(x) ? 2 : 0) - Math.floor(i / 40); });
  const orden = f.map((_, i) => i).sort((a, b) => peso[b] - peso[a] || a - b), van = []; let n = 0; for (const i of orden) { n += f[i].length + 1; if (n > tope) break; van.push(i); }
  return (van.length ? van : [orden[0]]).sort((a, b) => a - b).map((i) => f[i]).join(" ").slice(0, tope);
}

/** `trae(url, datos)` se puede cambiar en las pruebas. */
function crear(trae = traer) {
  const json = async (u) => JSON.parse(await trae(u)), callado = (p) => p.catch(() => []);
  async function wikipedia(q, idioma = "es") {
    const base = `https://${idioma}.wikipedia.org/w/api.php?action=query&format=json&formatversion=2`, j = await json(`${base}&generator=search&gsrlimit=2&gsrsearch=${cod(q)}&prop=info&inprop=url`), p = (j.query?.pages || []).sort((a, b) => (a.index ?? 9) - (b.index ?? 9));
    return Promise.all(p.map(async (x) => ({ titulo: x.title, sitio: "Wikipedia", url: x.fullurl, fecha: String(x.touched || "").slice(0, 10), texto: relevante((await json(`${base}&prop=extracts&explaintext=1&pageids=${x.pageid}`)).query.pages[0].extract || "", q) })));
  }
  /** El buscador público solo da titulares: así se marcan, para no aparentar que se leyó la nota. */
  async function noticias(q) {
    const h = await trae(`https://news.google.com/rss/search?q=${cod(q)}&hl=es-419&gl=MX&ceid=MX:es-419`);
    return [...h.matchAll(/<item>([\s\S]*?)<\/item>/g)].slice(0, 30).map((m) => { const c = (n) => sinEtiquetas(((new RegExp(`<${n}[^>]*>([\\s\\S]*?)</${n}>`).exec(m[1]) || [])[1] || "").replace(/^<!\[CDATA\[|\]\]>$/g, "")), f = new Date(c("pubDate")), medio = c("source"), t = c("title").endsWith(" - " + medio) ? c("title").slice(0, -medio.length - 3) : c("title"); return { titulo: t, sitio: medio || "Google Noticias", url: c("link"), fecha: isNaN(f) ? "" : f.toISOString().slice(0, 10), texto: `${TITULAR} (no se leyó la nota completa): ${t}` }; }).filter((x) => alCaso(x.titulo, q)).slice(0, 3);
  }
  return {
    wikipedia, noticias,
    /** Lo que trae un buscador público, sin llave ni cuenta. Si no contesta, quedan Wikipedia y las noticias. */
    async enlaces(q) {
      const [w, n] = await Promise.all([callado(trae("https://lite.duckduckgo.com/lite/", `q=${cod(q)}&kl=mx-es`).then(resultados)), ACTUAL.test(liso(q)) ? callado(noticias(claves(q))) : []]), web = w.slice(0, 5);
      return sinRepetir([...(web.length ? web : await callado(wikipedia(claves(q)))), ...n.slice(0, web.length ? 2 : 3)]);
    },
    async abrir(u, busca, tope) {
      const h = await trae(u), titulo = sinEtiquetas((/<title[^>]*>([\s\S]*?)<\/title>/i.exec(h) || [])[1] || ""), fecha = (/(?:article:published_time|datePublished)"[^>]{0,12}?(?:content=|:)\s*"(\d{4}-\d{2}-\d{2})/.exec(h) || [])[1] || "", texto = relevante(cuerpo(h), busca, tope);
      if (!texto.trim()) throw new Error("la página no trae texto que se pueda leer"); return { titulo: (titulo || u).slice(0, 140), sitio: sitioDe(u), url: u, fecha, texto };
    },
    /** A cuánto está una moneda. */
    async cambio(de, a) {
      try { const j = await json(`https://open.er-api.com/v6/latest/${de}`), v = +j.rates[a]; if (!(v > 0)) throw 0; return { valor: v, fecha: new Date(j.time_last_update_utc).toISOString().slice(0, 10), sitio: "open.er-api.com" }; }
      catch { const j = await json(`https://api.frankfurter.dev/v1/latest?base=${de}&symbols=${a}`), v = +j.rates?.[a]; if (!(v > 0)) throw new Error("no hay datos de esa moneda"); return { valor: v, fecha: j.date, sitio: "frankfurter.dev" }; }
    },
  };
}
module.exports = { crear, traer, segura, privada, resultados, cuerpo, relevante, claves, alCaso, sinEtiquetas, TITULAR };
