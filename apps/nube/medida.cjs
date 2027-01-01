// Qué tan largo lo pidió y qué quiere que diga. Solo mira las palabras: no usa el modelo.
const { fold } = globalThis.Motor;

const LARGO = "larg[oa]s?|larguit[oa]s?|largot[ea]s?|larguisim[oa]s?|extens[oa]s?|detallad[oa]s?", CORTO = "cort[oa]s?|cortit[oa]s?|cortisim[oa]s?|breves?|brevecit[oa]s?";
/** Estas solo cuentan pegadas a lo que pide: «un audio rápido» sí, «contesta rápido» no. */
const LARGO_JUNTO = "grandes?|grandot[ea]s?|enormes?", CORTO_JUNTO = "chiquit[oa]s?|pequen[oa]s?|resumid[oa]s?|rapid[oa]s?|rapidit[oa]s?";
const es = (l) => { const r = new RegExp(`^(?:${l})$`); return (x) => r.test(x); }, esLargo = es(`${LARGO}|${LARGO_JUNTO}`), vaJunto = es(`${LARGO_JUNTO}|${CORTO_JUNTO}`);
const PALABRA = new RegExp(`(?<![a-zñ])(?:${LARGO}|${CORTO}|${LARGO_JUNTO}|${CORTO_JUNTO})(?![a-zñ])`, "g"), COMO = "asi|muy|bien|mas|super|un|poco|poquito|medio|algo|que|sea|sean|de|voz|texto|tan|bastante|demasiado|re";
/** Lo que se puede pedir largo o corto. */
const COSAS = "audios?|audit[oa]s?|notas?|notitas?|mensajes?|mensajit[oa]s?|msjs?|textos?|textit[oa]s?|respuestas?|cartas?|cartitas?|historias?|cuentos?|cuentit[oa]s?|chistes?|poemas?|poesias?|versos?|rimas?|raps?|cancion(?:es|cita)?|explicacion|descripcion|resumen|parrafos?|saludos?|frases?|dedicatorias?|relatos?|recetas?|listas?|oracion(?:es)?|anecdotas?|chismes?|unos?|una|otr[oa]s?|eso|esto|version", esCosa = es(COSAS);
/** «El pelo largo», «un día muy largo», «a larga distancia»: ahí la palabra habla de otra cosa. */
const esAjena = es("pelo|cabello|dias?|faldas?|vestidos?|pantalon(?:es)?|shorts?|mangas?|playeras?|blusas?|botas?|viajes?|caminos?|semanas?|mes(?:es)?|anos?|tiempos?|noches?|tardes?|mananas?|vidas?|pelis?|peliculas?|series?|plazos?|filas?|colas?|esperas?|juntas?|reunion(?:es)?|clases?|fin|puentes?|piernas?|manos?|brazos?|nombres?|distancias?|ratos?|turnos?|jornadas?|trayectos?|calles?|temporadas?|carreteras?|libros?|horas?|horarios?|proceso|tramites?|siestas?|vacaciones|examen(?:es)?|tareas?|trabajos?|cables?|barba|pestanas|cuellos?|paseos?|vuelos?|relacion(?:es)?|orejas?|patas?|cita|videos?|fotos?");
/** Le pide algo a ella: «mándame», «que me cuentes», «quiero», «te dije que…». */
const PIDE = /\b(manda(me|s|melo|r|rme|rmelo)?|mandes|envia(me|s|melo|r|rme)?|envies|pasa(me|melo)|haz(me|lo|la|melo|mela)?|hace(s|r|rme|rlo)|hagas(lo)?|cuenta(me|s|melo|mela)?|cuentes|contar(me)?|conta(me)|contando(me)?|di(me|lo|melo|gas|ces)?|decir(me|lo)?|diciendo(me|lo)?|escrib(e|eme|es|as|ir|irme|elo)|contest(a|as|es|ar|ame|amelo)|respond(e|es|as|er|eme)|platica(me|s|melo)|platiques|explica(me|s|melo|lo)?|expliques|describe(me|lo)?|grab(a|ame|es|as|ar|arme)|quiero|quisiera|queria|dame|echa(me|te)|canta(me|s)?|cantes|inventa(me|te|s)?|regala(me)|ponme|sean?|seas|diga|dedica(me)|habla(me|s)?|hables|puedes|podrias|recita(me)?|leeme|necesito|ocupo|repite(lo|melo)?|pedi|dije|(te|ya) digo|prefiero|me (gustan?|encantan?))\b/;
const YO = /\bte (mande|mando|envie|envio|escribi|escribo|conte|cuento|deje|dejo|hice|grabe|grabo|voy a|quiero (mandar|contar|decir|escribir)|puedo|iba a)\b/;
/** Se queja de cómo le salió: quiere lo contrario de lo que dice. */
const HICISTE = /\b(mandaste|enviaste|hiciste|grabaste|contaste|dijiste|escribiste|contestaste|respondiste|diste|hablaste)\b/, SUELES = /\b(mandas|envias|grabas|escribes|contestas|respondes|hablas|haces|dices|cuentas)\b(?! (un|una|uno|otro|otra|algo)\b)/;
const SALIO = "sigue|sigue (?:estando|saliendo|siendo)|otra vez|estuv(?:o|ieron)|sali(?:o|eron)|qued(?:o|aron)|fue(?:ron)?|eran?|sono|sonaron|estan?|es|son|parecio|hizo", ESTUVO = new RegExp(`\\b(?:${SALIO}) (?:(?:${COMO}|siempre) )*$`), NO_SALIO = new RegExp(`\\bno (?:(?:me|te|se|lo|la|le) ){0,2}(?:${SALIO}|${HICISTE.source.slice(3, -3)})\\b`);
/** «No tan largo», «no me escribas tan largo», «que no sea corto». «No, más largo» es más largo. */
const NEGADA = /\b(?:no|nunca|menos|nada|ni|sin) (?:(?:tan|muy|demasiado) |(?!mas )(?:[a-zñ]+ ){1,5})$|\bmenos $/;
/** Casi lo único que dice: «más largo», «que sea corto porfa», «un poema cortito». Se mira palabra por palabra. */
const deAntes = es(`no|si|ya|ay|oye|amor|mi|bebe|mejor|hazl[oa]|lo|quiero|ahora|entonces|porfa|por|menos|manches|se|dije|${COMO}|${COSAS}|${LARGO}|${CORTO}`), deDespues = es(`porfa(?:vor)?|por|favor|amor|mi|bebe|please|si|va|ya|eh|no|ahora|esta|vez|mejor|gracias|un|el|de|tus?|jaja\\w*|tendido|dije|escribes|hablas|contestas|${COSAS}|${LARGO}|${CORTO}`);
const todas = (t, vale) => t.split(" ").every((x) => !x || vale(x));
/** «Un cuento largo para dormir», «un mensajito corto de buenos días»: nombra lo que quiere, sin decir «mándame». */
const NOMBRA = new RegExp(`^(?:(?:amor|oye|si|mejor|ahora|y) )*(?:un|una|otr[oa]) (?:${COSAS}) (?:(?:${COMO}) )*$`), SIGUE = /^ (de|para|con|sobre|que|diciendo|donde|en|hablando|contando\w*|y)\b/;

const NUMEROS = { un: 1, una: 1, uno: 1, dos: 2, tres: 3, cuatro: 4, cinco: 5, seis: 6, siete: 7, ocho: 8, nueve: 9, diez: 10, quince: 15, veinte: 20, treinta: 30, cuarenta: 40, cincuenta: 50, sesenta: 60, noventa: 90, cien: 100, doscientas: 200, medio: 0.5 }, N = `\\d{1,3}|${Object.keys(NUMEROS).join("|")}`, numero = (x) => NUMEROS[x] ?? +x;
const DURA = new RegExp(`(^|.*?\\b(?:de|dure[ns]?|durar|dura)\\b )(?:(?:mas|minimo|maximo|al|menos|por|lo|como|unos|casi|de|solo|nomas) )*(${N}) ?(segundos?|segs?|s|minutos?|mins?)\\b( y medio)?`), PALABRAS = new RegExp(`\\b(?:de|en|con|unas|minimo) (?:(?:como|unas|minimo|al|menos) )*(${N}) palabras\\b`), MENSAJES = new RegExp(`\\b(?:en|manda|mandame|mandes|escribe|escribeme|quiero|con|solo|nomas) ((?<=\\b(?:solo|nomas) )(?:manda|mandame|escribe|escribeme) |un solo |solo un |solo |nomas )?(${N})?(?: solo)? ?(?:mensajes?|mensajit[oa]s?|renglon(?:es)?|lineas?)\\b`);
const MUCHO = /\b(alarga(lo|la|le|te)|extiendete|explayate|(escribe|habla)(me)? mas$|mas detalles|con (todos? (los |y )?|lujo de |muchos |mas )?detalles?|a detalle|detalladamente|con pelos y senales|dure[n]? (mas|mucho|bastante|un buen rato)|(duro|dura|duran|duraron) (muy |bien |bastante )?(poco|poquito|nada)|(sin|no) (la |lo )?cort(ar|es)(lo|la|te)?$)\b/;
const POCO = /\b(acorta(lo|la|le)?|recorta(lo|la)|resume(lo|la|melo|mela|me)|abrevia(lo|la)|al grano|en (una (sola )?|pocas |dos |tres )(palabras?|frases?|oracion|linea)|con una (sola )?(palabra|frase)|(escribe|habla)(me)? menos|no (me )?(escribas|hables|digas|mandes) tanto|mucho texto|sin tanto rollo|solo lo importante|dure[n]? (poco|poquito|menos)|(duro|dura) (mucho|demasiado)|si o (un )?no|brevemente|(solo|nomas) (me )?(di|diga|digas|dime))\b/;
/** Medido con su voz. */
const POR_SEGUNDO = 2.8;

/** Como se escribe en un chat: «q», «xfa», «+ largo». */
const APODOS = [[/\+/g, " mas "], [/\b[xp]q\b/g, "por que"], [/\b[qk]\b/g, "que"], [/\bd\b/g, "de"], [/\bta\b/g, "esta"], [/\b(xfa\w*|xfis|xfavor|pf|pls|plz|plis)\b/g, "porfa"], [/\bnm+[me]?s\b/g, "no manches"], [/\bbuen[oa]s (dias|tardes|noches)\b/g, "saludo"]];
const plano = (t) => APODOS.reduce((a, [r, b]) => a.replace(r, b), fold(t)).replace(/[^a-z0-9ñ.,;:!?¿¡\n]+/g, " ").trim();
/** De cada «largo» o «corto» sale lo que quiere: true largo, false corto. null si esa palabra hablaba de otra cosa. */
function voto(frase, m, pide) {
  const antes = frase.slice(0, m.index), luego = frase.slice(m.index + m[0].length), w = antes.trim().split(" ").filter(Boolean), k = w.findLastIndex((x) => esCosa(x) || esAjena(x)), cosa = k >= 0 && esCosa(w[k]), entre = w.slice(k + 1);
  if (k >= 0 && !cosa && entre.length < 5) return null; // «el pelo largo», «el día fue muy largo»
  const sigue = luego.trim().split(" ").filter((x) => !/^(el|la|los|las|mi|tu|su|esta|estuvo|fue|este|ese|esa|se|me|hizo)$/.test(x))[0] || "";
  if (esAjena(sigue) || (/^ (el|la|los|las|mi|tu|su|un|una) /.test(luego) && !esCosa(sigue))) return null; // «largo rato», «larga la junta», «corta la llamada»
  if (vaJunto(m[0]) && !(cosa && entre.every(es(COMO)))) return null;
  if (YO.test(antes) || (m[0] === "corta" && !antes)) return null; // «corta ya»
  const sola = (todas(antes, deAntes) && todas(luego, deDespues)) || (NOMBRA.test(antes) && SIGUE.test(luego)), larga = esLargo(m[0]), quiso = /\b(pedi|dije|digo|queria|quiero|haz(me|lo|la)?|manda(me)?|sean?)\b/.test(antes) || /\bpor ?fa/.test(luego);
  const falto = NO_SALIO.test(antes), sale = ESTUVO.test(antes) && (cosa || (w.length < 7 && todas(luego, deDespues) && !/\b(hoy|ayer|anoche)\b/.test(antes))), queja = !falto && !quiso && (HICISTE.test(antes) || SUELES.test(antes) || sale || (sola && /^((ay|no|oye|amor|mi|por que|no manches) )*((muy|tan|demasiado|que)|(?<=(ay|manches) )(bien|super)) $/.test(antes)));
  if (!sola && !queja && !falto && !pide) return null;
  const alReves = queja || (!falto && (NEGADA.test(antes) || (/\bno $/.test(antes) && new RegExp(PALABRA.source).test(antes)))); // «largo no corto»
  return { larga: larga !== alReves, otra: queja || falto || /\b(mas|tan) $/.test(antes) };
}
/**
 * Qué tan largo lo pidió: { es: "largo" | "corto" | "justo", palabras?, mensajes?, otra? }, o null si no dijo nada de eso.
 * `otra`: lo compara con lo que ya le mandó («más largo», «estuvo muy corto»), así que quiere lo mismo pero de otro tamaño.
 */
function medida(texto) {
  const t = plano(texto), pide = PIDE.test(t), con = {}, l = [];
  const s = DURA.exec(t), n = PALABRAS.exec(t), k = MENSAJES.exec(t);
  const que = s?.[1].trim().split(" ").at(-2) || ""; // «un cuento de un minuto», no «una siesta de 30»
  if (s && !esAjena(que) && (/\b(audi|notas? de voz|dure|durar)/.test(t) || (pide && (esCosa(que) || que === "algo")) || (/^(un[oa]? |otro |pero |que sea |mejor )*(de |que dure )?$/.test(s[1]) && t.length < 45))) con.palabras = Math.round(Math.min(120, Math.max(3, numero(s[2]) * (s[3][0] === "m" ? 60 : 1) + (s[4] ? 30 : 0))) * POR_SEGUNDO);
  else if (n && pide) con.palabras = Math.min(330, Math.max(1, numero(n[1])));
  if (k && pide | /^(en|solo|nomas) /.test(k[0]) && (/solo|nomas|manda|escribe/.test(k[1] || "") || (k[2] && (numero(k[2]) > 1 || /^en /.test(k[0]))))) con.mensajes = Math.min(12, Math.max(1, Math.round(numero(k[2] || "un"))));
  for (const frase of t.split(/[.,;:!?¿¡\n]+|\b(?:pero|y|aunque|porque)\b/).map((x) => x.trim()).filter(Boolean)) for (const m of frase.matchAll(PALABRA)) { const v = voto(frase, m, pide); if (v) l.push(v); }
  const quiere = new Set(l.map((x) => x.larga)); if (quiere.size > 1) return null; // «¿largo o corto?»
  const tam = quiere.size ? (l[0].larga ? "largo" : "corto") : MUCHO.test(t) ? "largo" : POCO.test(t) ? "corto" : con.palabras ? (con.palabras > 100 ? "largo" : con.palabras < 40 ? "corto" : "justo") : con.mensajes ? (con.mensajes < 3 ? "corto" : "justo") : null;
  return tam ? { es: tam, ...con, ...(l.some((x) => x.otra) || (!l.length && /\b(duro|dura|duraron|duran|dure mas|dure menos|menos|tanto|alarga|acorta|resume|extiende|mucho texto)/.test(t)) ? { otra: true } : {}) } : null;
}

/** «Escríbeme más corto», «no me mandes audios tan largos»: no es solo para esta vez, vale un día. «Siempre» o «de ahora en adelante» vale hasta que diga otra cosa. */
const SIEMPRE = /\b(siempre|nunca|de ahora en adelante|a partir de (ahora|hoy)|desde (ahora|hoy)|de aqui en adelante|cada (vez|mensaje|audio)|todos? (tus|los)|ya no)\b/, VARIOS = /\b(mensajes|mensajitos|audios|audiitos|respuestas|textos)\b/, MANERA = new RegExp(`\\b(?:(?:me )?(?:escribes?|contestas?|respondes?|hablas?)|escribeme|escribas|contestame|contestes|respondeme|respondas|hablame|hables|escribir(?:me)?) (?:(?:${COMO}) )*(?:${LARGO}|${CORTO})\\b`);
const NORMAL = /\b(escribe|escribeme|contesta|contestame|responde|respondeme|habla|hablame|manda|mandame|hazlos?)\b.{0,24}\b(normal|normales|como siempre|como antes|como quieras|como tu quieras)\b/;
const DONDE = { audio: (t) => /\baudi/.test(t), llamada: (t) => !/\b(audi|escrib|mensaj|texto)/.test(t), chat: (t) => !/\baudi/.test(t) };
/** Cómo pidió que le conteste en general. Manda lo último que dijo; «escríbeme normal» lo quita. `suyos`: lo que ha escrito ({ text, at }), del más viejo al más nuevo; `donde`: «chat», «audio» o «llamada». */
function costumbre(suyos, donde, now = Date.now()) {
  for (const { text, at } of suyos.slice(-150).reverse()) {
    if (!/larg|cort|brev|detall|normal|siempre|antes|quieras|tanto|menos/i.test(text)) continue;
    const t = plano(text), fijo = SIEMPRE.test(t); if (NORMAL.test(t)) return null;
    if (!DONDE[donde](t) || !(fijo || (now - at < 864e5 && (VARIOS.test(t) || MANERA.test(t) || /\bno (me )?(escribas|hables|digas) tanto\b/.test(t))))) continue;
    const m = medida(text); if (m && m.es !== "justo" && !m.mensajes && !m.palabras) return { es: m.es, siempre: true };
  }
  return null;
}

/** Lo que queda al quitar la pura petición. Si no queda nada, no dijo de qué quiere que hable. */
const RELLENO = new RegExp(`\\b(?:hola|oye|amor|mi|bebe|corazon|cielo|vida|hermosa|preciosa|bonita|linda|porfa|por|favor|please|ahora|ahorita|ya|si|y|o|pero|que|se|me|te|lo|la|le|un|una|uno|otr[oa]|algo|algun[oa]?|cosa|cual|alguna|manda\\w*|mandes|envi[ae]\\w*|pasa\\w*|haz\\w*|hagas|grab[ae]\\w*|cuent[ae]\\w*|conta\\w*|platica\\w*|platiques|di|dime\\w*|quiero|quisiera|puedes|podrias|echa\\w*|contesta\\w*|responde\\w*|habl[ae]\\w*|escuchar\\w*|oir\\w*|voz|audios?|audit[oa]s?|notas?|notitas?|mensajes?|de|en|con|a|el|tuy[oa]|tu|muy|mas|bien|tan|no|mejor|menos|${COMO}|${LARGO}|${CORTO}|${LARGO_JUNTO}|${CORTO_JUNTO}|dure[n]?|\\d+|${Object.keys(NUMEROS).join("|")}|segundos?|segs?|s|minutos?|mins?|como|unos|minimo|maximo|al|vez|esta|va|ok|jaja\\w*|dije|pedi|largo)\\b`, "g");
const sinTema = (texto) => !/[a-zñ]/.test(plano(texto).replace(RELLENO, " "));

/** «Mándame un audio diciendo que me amas»: lo que quiere oír, con sus palabras y sin lo de largo o corto. «» si es algo como «saludando a mi mamá»; null si no pide que diga nada en especial. */
const DICIENDO = /(?:\bdici[eé]ndo(?:me|le|les|nos)?|\b(?:que|donde|en (?:el|la) (?:que|cual)) (?:solo |nom[aá]s |s[oó]lo )?(?:me |le |les |nos )?dig[aá](?:s|n)?|\by (?:que )?(?:solo |nom[aá]s )?(?:me |le |les )?(?:d[ií](?:me|le|les)?|digas)|\bpara decir(?:me|le|les)?)(?![\p{L}])[\s:,]*([^]+)/iu, HACIENDO = /\b(saludando\w*|salud[ae]\w*|felicit[ae]\w*|felicitando\w*|cantando\w*|cant[ae](me|nos|s)?|leyendo\w*|deseando\w*|dando(me|le))\b/;
/** «Dime te amo en un audio». «Dime qué hiciste en un audio» es una pregunta. */
const DIME = /\b(?:di|dime|dile)\s+(?!(?:algo|lo|qu[eé]|c[oó]mo|por qu[eé]|cu[aá]\w*|d[oó]nde|qui[eé]n\w*|si|todo|la|las|los|un|una|en|por|con)(?![\p{L}]))(.+?)\s+(?:en|por|con)\s+(?:un |una |otro )?(?:audio|audito|nota de voz)/iu;
const COLA_MEDIDA = new RegExp(`(?:[\\s,.;:]+(?:pero|y|que sea|que dure|que este|de|como|en|un|una|muy|bien|m[aá]s|algo|as[ií]|porfa(?:vor)?|por favor|plis|xfa|audio|por audio|\\d+|${Object.keys(NUMEROS).join("|")}|segundos?|segs?|minutos?|mins?|${LARGO}|${CORTO}|larguísim[oa]|cortísim[oa]))+[\\s.!?]*$`, "i");
function queDiga(texto) {
  const x = (DICIENDO.exec(texto) || DIME.exec(texto))?.[1]?.replace(/\n+/g, " ").trim(); if (!x) return HACIENDO.test(plano(texto)) ? "" : null;
  const cola = COLA_MEDIDA.exec(x), corta = cola && (medida(cola[0]) || /audio|porfa|favor/i.test(cola[0])) ? x.slice(0, cola.index) : x;
  return corta.replace(/^[«"“'\s]+|[»"”'\s,.]+$/g, "").slice(0, 280) || "";
}

module.exports = { medida, costumbre, sinTema, queDiga, plano, POR_SEGUNDO };
