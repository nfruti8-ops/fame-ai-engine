// Las manos de LÍA AGENTE en la laptop: hace un paso y devuelve en texto lo que de verdad pasó. No manda mensajes, no paga, no entra a cuentas y no sale de su carpeta.
// Es la misma lógica del teléfono (apps/android/…/lia/Manos.kt).
"use strict";
const F = require("./fechas.cjs"), { liso, dia, hora } = F;
/** Cada una se apaga y se prende por separado; apagada, ni siquiera sabe que existe. */
const MANOS = [
  { id: "INTERNET", titulo: "Internet", hace: "Busca en DuckDuckGo y Google Noticias y lee páginas públicas. Solo sale lo que busca, sin tu nombre", usa: ["buscar", "leer_pagina", "cambio"] },
  { id: "CUENTAS", titulo: "Cuentas exactas", hace: "Las hace con calculadora, no de memoria", usa: ["calcular"] },
  { id: "TAREAS", titulo: "Planes y tareas", hace: "Divide un trabajo en pasos y lleva tus pendientes", usa: ["plan", "tareas", "tarea_nueva", "tarea_cambia"] },
  { id: "AVISOS", titulo: "Recordatorios", hace: "Windows te avisa a la hora que le digas, mientras ORIGEN esté abierto", usa: ["recordatorio"] },
  { id: "MEMORIA", titulo: "Memoria del trabajo", hace: "Guarda datos y decisiones, y busca en lo que ya platicaron", usa: ["recordar", "decidir", "buscar_memoria"] },
  { id: "ARCHIVOS", titulo: "Archivos", hace: "Lee y escribe solo en la carpeta ORIGEN de tus documentos", usa: ["archivos", "leer_archivo", "guardar_archivo", "agregar_archivo", "cambiar_archivo", "borrar_archivo"] },
  { id: "PROGRAMAS", titulo: "Probar programas", hace: "Corre JavaScript encerrado: sin internet, sin tus archivos y por pocos segundos", usa: ["correr_js"] },
  { id: "OJOS", titulo: "Ver la pantalla o la cámara", hace: "Solo cuando hace falta, y tú escoges qué enseñarle. Es una imagen, no video, y no se guarda", usa: ["mirar"] },
];
/** Letras que se le dan a leer de una vez: más llenan su atención y la hacen lenta. */
const LEE = 1800, MUCHAS = 200, VAN = ["pendiente", "en curso", "hecha"], VACIAS = new Set("que del los las una uno por para con como cual sobre dijo dije fue".split(" "));
const txt = (p, k) => (typeof p.con?.[k] === "string" ? p.con[k] : ""), mayus = (t) => t.replace(/^./u, (c) => c.toUpperCase()), sinPunto = (t) => t.trim().replace(/\.+$/, "");
/** Borrar siempre se pregunta, sin importar qué más esté permitido. Ver también: quien escoge qué se enseña es la persona. */
const delicado = (p) => p.usa === "borrar_archivo" || p.usa === "mirar" || (p.usa === "tarea_cambia" && txt(p, "estado") === "borrar");
const ordenar = (l) => [...l].sort((a, b) => (b.va === "en curso") - (a.va === "en curso") || a.prioridad - b.prioridad || (a.para || Infinity) - (b.para || Infinity) || a.n - b.n);
/** A veces envuelve el archivo en ``` como si fuera un mensaje. */
const sinCerca = (t) => { const m = /^\s*```[\w-]*\n([\s\S]*?)\n?```\s*$/.exec(t); return m && !m[1].includes("```") ? m[1] : t.trimEnd(); };
const no = (texto) => ({ texto, bien: false }), si = (texto, bien = true) => ({ texto, bien });

/**
 * `libro()` da el cuaderno y `anotar(f)` lo cambia. `platicas()` da las guardadas. `recordar` y `avisar` dicen si se pudo. `correr(codigo)` devuelve lo que imprimió. `ver(paso, plática)` manda la imagen que la persona escogió y dice qué se ve.
 */
function crear({ archivos, red, libro, anotar, platicas, recordar, avisar, correr, ver, ahora = Date.now }) {
  const falta = (pr, p) => { const l = archivos.lista(pr).map((x) => x.nombre); return no(`No existe «${txt(p, "nombre")}». ` + (l.length ? `Hay: ${l.slice(0, 12).join(", ")}.` : "No hay archivos.")); };
  /** Un archivo largo se escribe en varios pasos: se le recuerda en qué palabra iba. */
  const sigue = (p, t) => (p.cortado ? ` Se cortó porque no cupo completo. Continúa con agregar_archivo justo después de: «${t.slice(-90).replace(/\n/g, " ").trim()}»` : "");

  /** Las tareas de este proyecto, con las grandes primero y sus partes debajo. */
  function lista(pr) {
    const t = libro().tareas.filter((x) => x.proyecto === pr), vivas = ordenar(t.filter((x) => x.va !== "hecha")), hechas = t.filter((x) => x.va === "hecha" && !x.de).sort((a, b) => b.hecha - a.hecha).slice(0, 5);
    const una = (x) => { const partes = t.filter((y) => y.de === x.n); return `${x.n}. ${x.titulo} (${[x.va, x.prioridad === 0 ? "prioridad alta" : x.prioridad === 2 ? "prioridad baja" : "", x.para ? `para el ${dia(x.para, x.conHora)}${x.para < ahora() ? ", ya se pasó" : ""}` : "", partes.length ? `${partes.filter((y) => y.va === "hecha").length} de ${partes.length} partes hechas` : ""].filter(Boolean).join(", ")})`; };
    const l = vivas.filter((x) => !x.de || !vivas.some((g) => g.n === x.de)).flatMap((g) => [una(g), ...vivas.filter((x) => x.de === g.n).map((x) => "   " + una(x))]);
    return [...l.slice(0, 30), ...(l.length > 30 ? [`… y ${l.length - 30} más`] : []), ...(hechas.length ? ["Hechas hace poco: " + hechas.map((x) => x.titulo).join(", ")] : [])].join("\n");
  }
  function nueva(p, pr) {
    const t = mayus(sinPunto(txt(p, "titulo"))).slice(0, 120); if (t.length < 2) return no("Falta qué hay que hacer."); const c = libro(), ya = c.tareas.find((x) => x.proyecto === pr && x.va !== "hecha" && liso(x.titulo) === liso(t)); if (ya) return si(`Ya estaba apuntada con el número ${ya.n}.`);
    if (c.tareas.filter((x) => x.va !== "hecha").length >= MUCHAS) return no(`Ya hay ${MUCHAS} tareas pendientes: primero termina o borra algunas.`);
    const d = parseInt(txt(p, "de"), 10), de = c.tareas.some((x) => x.n === d && x.proyecto === pr && !x.de) ? d : 0, para = txt(p, "para").trim(), f = para ? F.cuando(para, ahora()) : null, n = Math.max(0, ...c.tareas.map((x) => x.n)) + 1;
    anotar((k) => ({ ...k, tareas: [...k.tareas, { n, titulo: t, va: "pendiente", prioridad: { alta: 0, baja: 2 }[txt(p, "prioridad")] ?? 1, para: f?.a || 0, conHora: !!f?.conHora, de, proyecto: pr, a: ahora(), hecha: 0 }] }));
    return si(`Apuntada con el número ${n}${de ? `, como parte de la ${de}` : ""}${f ? `, para el ${dia(f.a, f.conHora)}` : para ? `. No entendí la fecha «${para}», quedó sin fecha` : ""}.`);
  }
  const marcar = (n, va) => anotar((c) => ({ ...c, tareas: c.tareas.map((x) => (x.n === n ? { ...x, va, hecha: va === "hecha" ? ahora() : 0 } : x)) })), quitar = (n) => anotar((c) => ({ ...c, tareas: c.tareas.filter((x) => x.n !== n && x.de !== n) }));
  function cambia(p) {
    const x = libro().tareas.find((y) => y.n === parseInt(txt(p, "numero"), 10)), e = txt(p, "estado"); if (!x) return no("No hay una tarea con ese número. Usa «tareas» para verlos.");
    if (e === "borrar") { quitar(x.n); return si(`Se borró «${x.titulo}».`); } if (!VAN.includes(e)) return no("El estado puede ser pendiente, en curso o hecha."); marcar(x.n, e);
    const g = libro().tareas.filter((y) => y.de === x.de && x.de); return si(`«${x.titulo}» quedó ${e}.` + (g.length && g.every((y) => y.va === "hecha") ? ` Con esa, todas las partes de la ${x.de} están hechas.` : ""));
  }
  function decidir(p, pr) {
    const d = sinPunto(txt(p, "decision")), r = sinPunto(txt(p, "razon")); if (d.length < 3) return no("Falta qué se decidió."); const t = (mayus(d) + (r.length > 2 ? `. Razón: ${r}` : "")).slice(0, 400);
    if (libro().decidido.some((x) => x.proyecto === pr && liso(x.texto) === liso(t))) return si("Ya estaba guardada."); anotar((c) => ({ ...c, decidido: [...c.decidido, { texto: t, a: ahora(), proyecto: pr }].slice(-200) })); return si("Decisión guardada.");
  }
  const raices = (t) => new Set((liso(t).match(/[a-z0-9ñ]{3,}/g) || []).map((x) => x.slice(0, 6)).filter((x) => !VACIAS.has(x)));
  /** Lo que más se parece, de todo lo que hay guardado, con su fecha y de dónde es. */
  function memoria(q, en) {
    const r = [...raices(q)]; if (!r.length) return []; const c = libro(), l = [], pr = (id) => { const x = c.proyectos.find((y) => y.id === id); return x ? ` (proyecto ${x.nombre})` : ""; };
    const ve = (t, a, dice, extra = 1) => { const x = [...raices(t)], n = r.filter((w) => x.some((y) => y.startsWith(w) || w.startsWith(y))).length; if (n) l.push([Math.floor((n * 100) / r.length) + extra, a, dice]); }; // lo que se guardó a propósito va antes que lo que solo se platicó
    c.saber.forEach((x) => ve(x.texto, x.a, `Dato: ${x.texto}${pr(x.proyecto)}`)); c.decidido.forEach((x) => ve(x.texto, x.a, `Decisión del ${dia(x.a, false)}: ${x.texto}${pr(x.proyecto)}`)); c.tareas.forEach((x) => ve(x.titulo, x.a, `Tarea ${x.n}: ${x.titulo} (${x.va})${pr(x.proyecto)}`));
    const mia = en.lineas.filter((x) => x.mio).pop()?.id; let k = 0;
    for (const p of platicas()) { if (++k > 150) break; const titulo = c.platicas.find((x) => x.id === p.id)?.titulo || "esta"; for (const x of p.lineas) if (!x.ayuda && !(p.id === en.id && x.id === mia)) for (const f of x.texto.split(/(?<=[.!?])\s+|\n+/)) if (f.length > 12) ve(f, x.a, `Plática «${titulo}», ${dia(x.a, false)}, ${x.mio ? "la persona" : "tú"}: ${f.trim().slice(0, 220)}`, 0); }
    const mejor = Math.max(0, ...l.map((x) => x[0])); return [...new Set(l.filter((x) => x[0] >= mejor / 2).sort((a, b) => b[0] - a[0] || b[1] - a[1]).map((x) => x[2]))].slice(0, 7);
  }

  async function leerPagina(p, en, pide, sitio) {
    const cual = txt(p, "cual"), varias = /^[\s[\]\d,;y]+$/.test(cual) ? [...new Set((cual.match(/\d+/g) || []).map((n) => en.sitios[n - 1]).filter(Boolean))].slice(0, 3) : [], c = cual.trim().replace(/^[[\].]+|[[\].]+$/g, "");
    const u = (/^\d+$/.test(c) ? en.sitios[c - 1]?.url : c.startsWith("http") && (en.sitios.some((x) => x.url === c) || en.lineas.some((x) => x.mio && x.texto.includes(c))) ? c : null) || en.sitios.filter((x) => x.sitio.length > 4 && c.includes(x.sitio)).pop()?.url;
    const pinta = (f, url, n) => `[${sitio({ titulo: f.titulo, sitio: f.sitio, url })}] ${f.titulo.slice(0, n)} (${f.sitio}${f.fecha ? ", " + f.fecha : ""})\n${f.texto}`;
    if (varias.length > 1) { // las lee a la vez y reparte el espacio; si una falla, sirven las demás
      const l = await Promise.all(varias.map((s) => red.abrir(s.url, `${pide} ${p.piensa}`, Math.floor((LEE * 1.2) / varias.length)).catch(() => null))); return si(varias.map((s, i) => (l[i] ? pinta(l[i], s.url, 80) : `[${sitio(s)}] ${s.sitio}: no se pudo abrir.`)).join("\n\n"), l.some(Boolean));
    }
    // Una dirección que no salió de una búsqueda ni la escribió la persona pudo venir de una página con trampa: no se abre.
    if (!u) return no("Esa página no está entre los resultados ni la escribió la persona. " + (en.sitios.length ? `Usa solo el número: ${en.sitios.map((x, i) => `${i + 1} es ${x.sitio}`).slice(-8).join(", ")}.` : "Busca primero y usa el número."));
    return si(pinta(await red.abrir(u, `${pide} ${p.piensa}`, LEE), u, 140));
  }

  const HACE = {
    async buscar(p, en, pide, sitio) {
      const q = txt(p, "consulta").trim(); if (q.length < 2) return no("Falta qué buscar."); const l = await red.enlaces(q);
      if (!l.length) return no(en.pasos.some((x) => x.usa === "buscar" && x.mal) ? "Sin resultados otra vez. Ya no busques. Si es algo que sabes explicar, contéstalo y di que no lo confirmaste en internet; si es un dato que no sabes, dile que no lo encontraste." : "Sin resultados. Prueba con otras palabras.");
      // Se lo recuerda aquí, justo cuando decide qué sigue: en las reglas de arriba no siempre hace caso y vuelve a buscar lo mismo.
      const nota = l.every((f) => en.sitios.some((x) => x.url === f.url)) ? "(Son los mismos de antes: ya no busques, ábrelos con leer_pagina.)" : "(Son resúmenes. Para datos exactos abre los que sirvan con leer_pagina, hasta 3 de una vez.)";
      return si(l.map((f) => `[${sitio({ titulo: f.titulo.slice(0, 140), sitio: f.sitio, url: f.url })}] ${f.titulo.slice(0, 90)} (${f.sitio}${f.fecha ? ", " + f.fecha : ""})\n${f.texto.startsWith("Titular de noticia") ? "Solo es un titular." : f.texto.slice(0, 190)}`).join("\n") + "\n" + nota);
    },
    leer_pagina: leerPagina,
    async mirar(p, en) { const r = await ver(p, en.id); return r.ve ? si(r.ve) : no(r.mal); },
    async cambio(p, en, pide, sitio) {
      const de = txt(p, "de").toUpperCase(), a = txt(p, "a").toUpperCase(); if (!/^[A-Z]{3}$/.test(de) || !/^[A-Z]{3}$/.test(a)) return no("Usa claves de tres letras, como USD y MXN.");
      const r = await red.cambio(de, a), n = sitio({ titulo: `Tipo de cambio ${de} a ${a}`, sitio: r.sitio, url: r.sitio === "frankfurter.dev" ? "https://frankfurter.dev" : "https://www.exchangerate-api.com" }); return si(`[${n}] 1 ${de} = ${String(+r.valor.toFixed(4))} ${a}, al ${r.fecha} (${r.sitio})`);
    },
    plan(p) { const l = (Array.isArray(p.con?.pasos) ? p.con.pasos : []).map((x) => String(x).trim()).filter(Boolean); return l.length < 2 ? no("Un plan lleva de 2 a 6 pasos.") : si(`Plan apuntado, ${l.length} pasos. Sigue con el 1.`); },
    tareas: (p, en) => si(lista(en.proyecto) || "No hay tareas."), tarea_nueva: (p, en) => nueva(p, en.proyecto), tarea_cambia: cambia,
    recordatorio(p) {
      const f = F.cuando(txt(p, "cuando"), ahora()), q = mayus(txt(p, "que").trim()); if (q.length < 2) return no("Falta de qué avisarle."); if (!f) return no("No entendí cuándo. Escríbelo como «mañana a las 9 de la mañana» o «2027-01-05 09:00»; si no dijo cuándo, pregúntale."); if (f.a <= ahora()) return no("Esa hora ya pasó. Pregúntale para cuándo lo quiere.");
      return avisar(q, f.a) ? si(`Listo: esta computadora le avisa el ${dia(f.a, true)}${f.conHora ? "" : `; no dijo hora, quedó a las ${hora(f.a)}`}, si ORIGEN está abierto. Si está cerrado, le avisa al abrirlo.`) : no("No se pudo guardar el recordatorio.");
    },
    recordar: (p) => (recordar(txt(p, "dato").trim()) ? si("Guardado.") : no("No se guardó: es muy corto, ya no caben más o no está permitido.")), decidir: (p, en) => decidir(p, en.proyecto),
    buscar_memoria(p, en) { const l = memoria(txt(p, "que"), en); return l.length ? si(l.join("\n")) : no("No hay nada sobre eso."); },
    archivos(p, en) { const l = archivos.lista(en.proyecto); return si(l.length ? l.slice(0, 40).map((x) => `${x.nombre} (${x.texto ? `${x.letras} letras` : "no es de texto"}, ${dia(x.a, false)})`).join("\n") : "No hay archivos."); },
    leer_archivo(p, en) {
      const t = archivos.leer(en.proyecto, txt(p, "nombre")), i = Math.max(0, parseInt(txt(p, "desde"), 10) || 0); if (t === null) return falta(en.proyecto, p); if (!t) return si("El archivo está vacío."); if (i >= t.length) return no(`Ya no hay más: tiene ${t.length} letras.`);
      return si(t.slice(i, i + LEE) + (t.length > i + LEE ? `\n… (van ${i + LEE} de ${t.length} letras; para seguir usa desde ${i + LEE})` : ""));
    },
    guardar_archivo(p, en) { const t = sinCerca(p.cuerpo || ""); if (!t.trim()) return no("El contenido llegó vacío."); const habia = !!archivos.hallar(en.proyecto, txt(p, "nombre")), f = archivos.guardar(en.proyecto, txt(p, "nombre"), t); return si(`${habia ? "Reemplazado" : "Guardado"} «${f.nombre}»: ${t.length} letras.${sigue(p, t)}`); },
    agregar_archivo(p, en) {
      const h = archivos.hallar(en.proyecto, txt(p, "nombre")), t = sinCerca(p.cuerpo || ""), antes = h ? archivos.leer(en.proyecto, h.nombre) : ""; if (!t.trim()) return no("El contenido llegó vacío."); if (antes && antes.trimEnd().endsWith(t.trim())) return si("Eso ya estaba al final.");
      const x = antes ? antes.replace(/\n+$/, "") + "\n" + t : t, f = archivos.guardar(en.proyecto, h ? h.nombre : txt(p, "nombre"), x); return si(`Agregado a «${f.nombre}»: ahora tiene ${x.length} letras.${sigue(p, t)}`);
    },
    cambiar_archivo(p, en) {
      const h = archivos.hallar(en.proyecto, txt(p, "nombre")), busca = txt(p, "busca"); if (!h) return falta(en.proyecto, p); const t = archivos.leer(en.proyecto, h.nombre), veces = busca ? t.split(busca).length - 1 : 0;
      if (!veces) return no("«busca» no está igual en el archivo. Léelo y cópialo tal cual."); if (veces > 1) return no(`Eso aparece ${veces} veces. Copia un pedazo más largo para que sea uno solo.`); const i = t.indexOf(busca); archivos.guardar(en.proyecto, h.nombre, t.slice(0, i) + txt(p, "pon") + t.slice(i + busca.length)); return si(`Cambiado en «${h.nombre}».`);
    },
    borrar_archivo(p, en) { const h = archivos.hallar(en.proyecto, txt(p, "nombre")); return !h ? falta(en.proyecto, p) : archivos.borrar(en.proyecto, h.nombre) ? si(`«${h.nombre}» se fue a la papelera; ahí se puede recuperar.`) : no("No se pudo borrar."); },
    async correr_js(p, en) { const t = archivos.leer(en.proyecto, txt(p, "nombre")); if (t === null) return falta(en.proyecto, p); const r = await correr(t); return si(r.slice(0, LEE), !r.split("\n").pop().includes("Error")); },
  };
  return {
    lista, marcar, quitar,
    /** `sitio(x)` apunta una página en la plática y devuelve su número. `pide` es lo último que pidió la persona. */
    async hacer(p, en, pide, sitio) { if (!Object.hasOwn(HACE, p.usa)) return no("Esa herramienta no existe en esta computadora."); try { return await HACE[p.usa](p, en, pide, sitio); } catch (e) { return no(`No se pudo: ${e.message || "falló"}.`); } },
  };
}
module.exports = { MANOS, crear, delicado, ordenar, sinCerca, LEE };
