// Entiende «mañana a las 5», «el lunes en la noche», «en media hora» o «el 3 de mayo». No adivina: si no hay fecha, devuelve null.
// Es la misma lógica del teléfono (apps/android/…/lia/Fechas.kt).
"use strict";
const NUM = { un: 1, una: 1, dos: 2, tres: 3, cuatro: 4, cinco: 5, seis: 6, siete: 7, ocho: 8, nueve: 9, diez: 10, once: 11, doce: 12, quince: 15, veinte: 20, treinta: 30 };
const N = `(\\d{1,3}|${Object.keys(NUM).join("|")})`, DIAS = ["domingo", "lunes", "martes", "miercoles", "jueves", "viernes", "sabado"];
const MESES = ["enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"];
const EN = new RegExp(`\\b(?:en|dentro de) ${N} (minutos?|mins?|horas?|dias?|semanas?)\\b(?: y media\\b)?`), MEDIA = /\b(?:en|dentro de) media hora\b/;
const HORA = new RegExp(`\\ba las? ${N}(?:[:.](\\d{2})| y (media|cuarto|${N}))?(?: ?(?:hrs|horas))?(?: ?(am|pm|a\\.m\\.|p\\.m\\.)| (?:de|en) la (manana|tarde|noche|madrugada))?(?![\\w])`);
const PARTE = /\b(?:en|por) la (manana|tarde|noche)\b|\bal? medio ?dia\b|\ba medianoche\b/, RELATIVO = /\b(pasado manana|manana|hoy)\b/;
const SEMANA = new RegExp(`\\b(?:el |este |el proximo )(${DIAS.join("|")})(?: que (?:viene|entra))?\\b`), FECHA = new RegExp(`\\bel (?:dia )?(\\d{1,2})(?: de (${MESES.join("|")}))?\\b`);
const PROXIMA = /\bla (?:proxima semana|semana que (?:viene|entra))\b/;

/** Sin acentos y en minúsculas, pero con las mismas posiciones que el original. */
const PLANAS = { á: "a", é: "e", í: "i", ó: "o", ú: "u", ü: "u", ñ: "n" };
const liso = (t) => t.replace(/[^\x00-\x40\x5b-\x7f]/g, (c) => { const x = c.toLowerCase(); return PLANAS[x] ?? (x.length === 1 ? x : c); });
const num = (s) => (/^\d+$/.test(s) ? +s : NUM[s] || 0), mismoDia = (a, b) => new Date(a).toDateString() === new Date(b).toDateString();
const medianoche = (t) => { const d = new Date(t); d.setHours(0, 0, 0, 0); return d.getTime(); };

/** { a, conHora, resto } — `resto` es el texto sin las palabras de la fecha. */
function leer(texto, ahora = Date.now()) {
  const t = liso(texto), usados = [], toma = (m) => { usados.push([m.index, m.index + m[0].length]); return m; }, tapa = (s, [a, b]) => s.slice(0, a) + "·".repeat(b - a) + s.slice(b);
  const c = new Date(ahora); c.setSeconds(0, 0);
  const fin = (conHora) => ({ a: c.getTime(), conHora, resto: [...usados].sort((x, y) => y[0] - x[0]).reduce((s, [a, b]) => s.slice(0, a) + s.slice(b), texto).replace(/\s+/g, " ").replace(/^[ ,.]+|[ ,.]+$/g, "") });
  let m = MEDIA.exec(t), dia = false; if (m) { toma(m); c.setMinutes(c.getMinutes() + 30); return fin(true); }
  if ((m = EN.exec(t))) {
    toma(m); const n = num(m[1]), u = m[2];
    if (u.startsWith("min")) c.setMinutes(c.getMinutes() + n); else if (u.startsWith("hora")) c.setMinutes(c.getMinutes() + n * 60 + (m[0].endsWith("y media") ? 30 : 0)); else { c.setDate(c.getDate() + (u.startsWith("dia") ? n : 7 * n)); dia = true; }
    if (!dia) return fin(true);
  }
  const h = HORA.exec(t); if (h) toma(h);
  let libre = usados.reduce(tapa, t); // «9 de la mañana» no es el día de mañana
  const p = h ? null : PARTE.exec(libre), parte = p ? toma(p)[0] : null; if (p) libre = tapa(libre, usados[usados.length - 1]);
  if ((m = RELATIVO.exec(libre))) { toma(m); dia = true; c.setDate(c.getDate() + { hoy: 0, manana: 1, "pasado manana": 2 }[m[0]]); }
  else if ((m = SEMANA.exec(libre))) { toma(m); dia = true; const f = (DIAS.indexOf(m[1]) - c.getDay() + 7) % 7; c.setDate(c.getDate() + (f || 7)); }
  else if ((m = PROXIMA.exec(libre))) { toma(m); dia = true; c.setDate(c.getDate() + 7); }
  else if ((m = FECHA.exec(libre))) {
    const d = +m[1], mes = MESES.indexOf(m[2]), x = new Date(c); if (mes >= 0) x.setMonth(mes, 1); const queria = x.getMonth(); x.setDate(d);
    if (d >= 1 && d <= 31 && x.getMonth() === queria) { // «31 de febrero» no existe
      if (medianoche(x) < medianoche(ahora)) { if (mes >= 0) x.setFullYear(x.getFullYear() + 1); else x.setMonth(x.getMonth() + 1); }
      toma(m); dia = true; c.setTime(x.getTime());
    }
  }
  if (!dia && !h && !parte) return null;
  if (h) {
    let hr = num(h[1]); if (hr > 23) return null; const min = h[2] !== undefined ? +h[2] : h[3] === undefined ? 0 : h[3] === "media" ? 30 : h[3] === "cuarto" ? 15 : num(h[3]); if (min > 59) return null;
    const suf = (h[5] || "")[0] || "", q = h[6] || "", claro = !!suf || !!q || hr > 12 || hr === 0;
    if (suf === "p" || q === "tarde" || q === "noche") { if (hr < 12) hr += 12; else if (hr === 12 && q === "noche") { hr = 0; c.setDate(c.getDate() + 1); } } else if (suf === "a" || q === "manana" || q === "madrugada") { if (hr === 12) hr = 0; } else if (!claro && hr >= 1 && hr <= 6) hr += 12;
    c.setHours(hr, min);
    if (c.getTime() <= ahora) { if (!claro && hr < 12 && mismoDia(c, ahora)) c.setHours(c.getHours() + 12); if (c.getTime() <= ahora && !(dia && mismoDia(c, ahora))) c.setDate(c.getDate() + 1); }
    return c.getTime() > ahora ? fin(true) : null;
  }
  if (parte && parte.includes("medianoche")) c.setDate(c.getDate() + 1);
  c.setHours(!parte ? 9 : parte.includes("tarde") ? 16 : parte.includes("medianoche") ? 0 : parte.includes("noche") ? 20 : parte.includes("manana") ? 9 : 12, 0);
  if (c.getTime() <= ahora) { if (parte && !dia) c.setDate(c.getDate() + 1); else return dia ? { ...fin(false), a: ahora } : null; }
  return fin(!!parte);
}

/** También «28 de diciembre», «lunes» y «2026-12-28 09:00». */
function cuando(t, ahora = Date.now()) {
  const x = String(t).trim(), m = /^(\d{4})-(\d{2})-(\d{2})(?:[ T](\d{1,2}):(\d{2}))?/.exec(x);
  if (m) { const d = new Date(+m[1], +m[2] - 1, +m[3], m[4] === undefined ? 9 : +m[4], m[5] === undefined ? 0 : +m[5]); return d.getMonth() === +m[2] - 1 && d.getDate() === +m[3] && +(m[4] ?? 9) < 24 && +(m[5] ?? 0) < 60 ? { a: d.getTime(), conHora: m[4] !== undefined, resto: "" } : null; }
  const y = /^\d{1,2} de \p{L}+/u.test(x) || /^(lunes|martes|mi[eé]rcoles|jueves|viernes|s[aá]bado|domingo)\b/i.test(x) ? "el " + x : x;
  return leer(y.replace(/,? (\d{1,2}:\d{2})\b/, " a las $1").replace("a las a las", "a las"), ahora);
}
const SEMANAL = ["domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado"];
const hora = (t) => { const d = new Date(t); return d.getHours() + ":" + String(d.getMinutes()).padStart(2, "0"); };
const dia = (t, conHora) => { const d = new Date(t); return `${SEMANAL[d.getDay()]} ${d.getDate()} de ${MESES[d.getMonth()]}${conHora ? " a las " + hora(t) : ""}`; };
module.exports = { leer, cuando, dia, hora, liso };
