// Cómo se enseña lo que contesta: títulos, listas, tablas y código. Todo se arma con nodos de texto: nada de lo que escriba el modelo o traiga una página puede volverse parte de la app.
"use strict";
const nodo = (que, clase = "", ...hijos) => { const n = document.createElement(que); if (clase) n.className = clase; for (const h of hijos.flat(Infinity)) if (h !== null && h !== undefined && h !== false) n.append(h); return n; };
const PUNTO = /^(\s*)([-*•]|\d{1,3}[.)])\s+(.*)$/, TITULO = /^#{1,6}\s+(.*)$/, RAYA = /^([-*_])\1{2,}$/, BAJO = /^\|?[\s:|-]+\|?$/;
const DENTRO = /`([^`\n]+)`|\*\*(.+?)\*\*(?!\*)|\[([^\]\n]{1,200})\]\((https?:\/\/[^\s)]+)\)|(https?:\/\/[^\s<>«»"')\]]+)|(?<![\p{L}\p{N}*])\*(?=\S)([^*\n]+)(?<=\S)\*(?![\p{L}\p{N}*])|(?<![\p{L}\p{N}_])_([^_\n]+)_(?![\p{L}\p{N}_])|\[(\d{1,3})\]/gu;

/** Negritas, cursivas, código y enlaces dentro de un renglón. `sitios` son las páginas numeradas de la plática: [2] lleva a la suya. */
function renglon(t, sitios = []) {
  const f = document.createDocumentFragment(); let i = 0; const enlace = (dice, u, clase = "") => { const a = nodo("a", clase, dice); a.href = u; a.title = u; return a; };
  for (const m of t.matchAll(DENTRO)) {
    if (m[8] && !sitios[m[8] - 1]) continue; f.append(t.slice(i, m.index)); i = m.index + m[0].length;
    if (m[1]) f.append(nodo("code", "", m[1])); else if (m[2]) f.append(nodo("strong", "", renglon(m[2], sitios))); else if (m[3]) f.append(enlace(m[3], m[4])); else if (m[5]) { const u = m[5].replace(/[.,;:!?]+$/, ""); f.append(enlace(u, u), m[5].slice(u.length)); }
    else if (m[6] || m[7]) f.append(nodo("em", "", m[6] || m[7])); else { const s = sitios[m[8] - 1], a = enlace(m[8], s.url, "cita"); a.title = `${s.titulo}\n${s.sitio}`; a.setAttribute("aria-label", `Fuente ${m[8]}: ${s.sitio}`); f.append(a); }
  }
  f.append(t.slice(i)); return f;
}
/** El texto completo, por partes. */
function conFormato(t, sitios = [], alCopiar = () => {}) {
  const f = document.createDocumentFragment(), l = t.replace(/\r/g, "").split("\n"); let p = [], lista = null, ultimo = null; const cierra = () => { if (p.length) { const n = nodo("p"); p.forEach((x, k) => { if (k) n.append(nodo("br")); n.append(renglon(x, sitios)); }); f.append(n); } p = []; }, fuera = () => { cierra(); lista = null; };
  for (let i = 0; i < l.length; i++) {
    const x = l[i], s = x.trim(), pt = PUNTO.exec(x);
    if (s.startsWith("```")) { fuera(); const c = []; i++; while (i < l.length && !l[i].trim().startsWith("```")) c.push(l[i++]); const texto = c.join("\n").trimEnd(), b = nodo("button", "copiar", "Copiar"); b.type = "button"; b.onclick = () => { alCopiar(texto); b.textContent = "Copiado"; setTimeout(() => (b.textContent = "Copiar"), 1600); }; f.append(nodo("div", "codigo", nodo("div", "de", s.slice(3).trim() || "texto", b), nodo("pre", "", nodo("code", "", texto)))); }
    else if (!s) cierra();
    else if (RAYA.test(s)) { fuera(); f.append(nodo("hr")); }
    else if (TITULO.test(s)) { fuera(); f.append(nodo("h3", "", renglon(TITULO.exec(s)[1].replace(/[# ]+$/, "").replace(/^\*\*(.*)\*\*$/, "$1"), sitios))); }
    else if (pt) {
      cierra(); const nivel = Math.min(3, Math.floor(pt[1].replace(/\t/g, "  ").length / 2)), num = /\d/.test(pt[2]), que = num ? "OL" : "UL"; let en = lista;
      if (!en) { en = nodo(que.toLowerCase()); if (num) en.start = parseInt(pt[2], 10); f.append(en); lista = en; } else if (nivel > 0 && en.lastElementChild) { let d = en; for (let k = 0; k < nivel && d.lastElementChild; k++) { let h = d.lastElementChild.querySelector(":scope > ul, :scope > ol"); if (!h) { h = nodo(que.toLowerCase()); d.lastElementChild.append(h); } d = h; } en = d; } else if (en.tagName !== que) { en = nodo(que.toLowerCase()); if (num) en.start = parseInt(pt[2], 10); f.append(en); lista = en; }
      ultimo = nodo("li", "", renglon(pt[3], sitios)); en.append(ultimo);
    } else if (s.startsWith("|") && s.split("|").length > 2) {
      fuera(); const filas = []; while (i < l.length && l[i].trim().startsWith("|")) { const y = l[i++].trim(); if (!BAJO.test(y)) filas.push(y.replace(/^\||\|$/g, "").split("|").map((z) => z.trim())); } i--;
      if (filas.length) { const c = nodo("table", "", nodo("thead", "", nodo("tr", "", filas[0].map((z) => nodo("th", "", renglon(z, sitios))))), nodo("tbody", "", filas.slice(1).map((r) => nodo("tr", "", r.map((z) => { const d = nodo("td", /^[*$\d.,% -]+$/.test(z) ? "num" : "", renglon(z, sitios)); return d; }))))); f.append(nodo("div", "tabla", c)); }
    } else if (lista && ultimo && /^\s{2,}/.test(x) && l[i - 1]?.trim()) ultimo.append(nodo("br"), renglon(s, sitios));
    else { lista = null; p.push(x.trimEnd()); }
  }
  cierra(); return f;
}

// ---- lo que hizo, dicho como lo diría una persona
const dato = (p, k) => (typeof p.con?.[k] === "string" ? p.con[k] : ""), citado = (t) => { t = t.trim(); return `«${t.length > 60 ? t.slice(0, 58).trimEnd() + "…" : t}»`; };
const deDonde = (p) => { const l = [...new Set((p.salio || "").split("\n\n").map((x) => /^\[\d+] .*\(([^,()]+)[^()]*\)/.exec(x.split("\n")[0])?.[1]).filter(Boolean))]; return l.length > 1 ? l.slice(0, -1).join(", ") + " y " + l.at(-1) : l[0]; };
/** Lo que pensó. Si no le cupo, termina en una palabra completa. */
const frase = (t) => { t = (t || "").trim(); return t.length < 105 || /[.!?…»)"]$/.test(t) ? t : t.replace(/\s+\S*$/, "").replace(/[,;:]+$/, "") + "…"; };
const DICE = {
  buscar: (p) => `Buscó ${citado(dato(p, "consulta"))}`, leer_pagina: (p) => `Leyó ${deDonde(p) || "una página"}`, cambio: (p) => p.salio.replace(/^\[\d+] /, "").replace(/, al .*/s, ""), calcular: (p) => { const n = p.salio.split("\n").length; return n > 1 ? `Hizo ${n} cuentas` : p.salio || dato(p, "cuenta"); }, plan: () => "Hizo un plan", tareas: () => "Revisó tus tareas", tarea_nueva: (p) => `Apuntó ${citado(dato(p, "titulo"))}`,
  tarea_cambia: (p) => (dato(p, "estado") === "borrar" ? `Borró la tarea ${dato(p, "numero")}` : p.salio.split(" Con esa")[0].replace(/\.+$/, "")), recordatorio: (p) => `Puso un recordatorio: ${dato(p, "que")}`, recordar: (p) => `Guardó en su memoria ${citado(dato(p, "dato"))}`, decidir: (p) => `Guardó la decisión ${citado(dato(p, "decision"))}`, buscar_memoria: (p) => `Buscó en su memoria ${citado(dato(p, "que"))}`,
  archivos: () => "Revisó los archivos", leer_archivo: (p) => `Leyó ${dato(p, "nombre")}`, guardar_archivo: (p) => `Escribió ${dato(p, "nombre")}`, agregar_archivo: (p) => `Agregó a ${dato(p, "nombre")}`, cambiar_archivo: (p) => `Cambió ${dato(p, "nombre")}`, borrar_archivo: (p) => `Borró ${dato(p, "nombre")}`, correr_js: (p) => `Probó ${dato(p, "nombre")}`, mirar: (p) => (p.con?.donde === "camara" ? "Vio por la cámara" : "Vio tu pantalla"),
};
const NO_PUDO = { buscar: "No encontró", leer_pagina: "No pudo leer la página", cambio: "No pudo ver el tipo de cambio", borrar_archivo: "No borró", correr_js: "Falló al probar", mirar: "No pudo ver", recordatorio: "No puso el recordatorio" };
const dice = (p) => (p.mal ? `${NO_PUDO[p.usa] || "No se pudo"}${p.usa === "buscar" ? " " + citado(dato(p, "consulta")) : dato(p, "nombre") ? " " + dato(p, "nombre") : ""}` : (DICE[p.usa] || (() => p.usa.replace(/_/g, " ")))(p));
const HACE = {
  buscar: (p) => `Buscando ${citado(dato(p, "consulta"))}`, leer_pagina: (p) => (/\d+\D+\d+/.test(dato(p, "cual")) && !dato(p, "cual").startsWith("http") ? "Leyendo varias páginas" : "Leyendo la página"), cambio: (p) => `Viendo a cuánto está ${dato(p, "de").toUpperCase()}`, calcular: (p) => (dato(p, "cuenta").includes(";") ? "Haciendo las cuentas" : "Haciendo la cuenta"), plan: () => "Haciendo un plan", tareas: () => "Con tus tareas", tarea_nueva: () => "Con tus tareas", tarea_cambia: () => "Con tus tareas", recordatorio: () => "Poniendo el recordatorio",
  recordar: () => "Guardándolo en su memoria", decidir: () => "Guardándolo en su memoria", buscar_memoria: () => "Buscando en su memoria", archivos: () => "Revisando los archivos", leer_archivo: (p) => `Leyendo ${dato(p, "nombre")}`, guardar_archivo: (p) => `Escribiendo ${dato(p, "nombre")}`, agregar_archivo: (p) => `Escribiendo ${dato(p, "nombre")}`, cambiar_archivo: (p) => `Cambiando ${dato(p, "nombre")}`, borrar_archivo: (p) => `Borrando ${dato(p, "nombre")}`, correr_js: (p) => `Probando ${dato(p, "nombre")}`, mirar: (p) => (p.con?.donde === "camara" ? "Viendo lo que le enseñaste" : "Viendo tu pantalla"),
};
const haciendo = (p) => (HACE[p.usa] || (() => "Trabajando"))(p);
