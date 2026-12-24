(function () {
  "use strict";
  const M = globalThis.Motor, N = globalThis.Nativo, app = document.getElementById("app");
  const GB = (b) => (b / 1e9).toFixed(1) + " GB";
  const load = (k, d) => { try { return JSON.parse(localStorage.getItem(k)) ?? d; } catch { return d; } };
  const save = (k, v) => localStorage.setItem(k, JSON.stringify(v));
  /** Crea elementos sin HTML: lo que escriban la persona o el modelo siempre es texto. */
  const h = (tag, props = {}, ...kids) => {
    const e = document.createElement(tag);
    for (const [k, v] of Object.entries(props)) k.startsWith("on") ? e.addEventListener(k.slice(2), v) : k in e && k !== "list" ? (e[k] = v) : e.setAttribute(k, v);
    e.append(...kids.flat().filter((x) => x !== null && x !== undefined && x !== false));
    return e;
  };
  const fill = (e, kids) => { e.textContent = ""; e.append(...kids.flat()); };  // compatible con WebView 83
  const show = (...kids) => fill(app, kids);
  const cfg = load("cfg", {});
  let view = "", ready = false, current = null, onNative = () => {};

  // ---------------------------------------------------------------- puente
  const waiting = new Map();
  let seq = 0;
  const llm = (body) => new Promise((ok, no) => { waiting.set(++seq, { ok, no }); N.pedir(seq, JSON.stringify(body)); }).then((t) => JSON.parse(t).choices[0].message.content);
  window.nativo = (type, d) => {
    if (type === "respuesta") { const w = waiting.get(d.n); waiting.delete(d.n); if (w) d.error ? w.no(new Error(d.error)) : w.ok(d.texto); return; }
    if (type === "caido") { ready = false; if (view === "chat" || view === "lista") return model("El modelo se cerró: seguramente al teléfono le faltó memoria. Cierra otras apps y enciéndelo otra vez."); }
    onNative(type, d);
  };
  window.atras = () => { if (view === "chat") { people(); return true; } if (view === "ajustes") { open(current.ch.slug); return true; } return false; };

  // ---------------------------------------------------------------- inicio y modelo
  function welcome() {
    view = "inicio";
    const ok = h("input", { type: "checkbox" }), name = h("input", { type: "text", maxLength: 40, placeholder: "Cómo te llamas (opcional)", value: cfg.name || "" });
    const go = h("button", { className: "fuerte", disabled: true, onclick: () => { cfg.adult = true; cfg.name = name.value.trim(); save("cfg", cfg); model(); } }, "Continuar");
    ok.addEventListener("change", () => (go.disabled = !ok.checked));
    show(h("div", { className: "pantalla" }, h("h1", {}, "FAME, versión de prueba"),
      h("p", {}, "Chatea con seis personajes. Son personajes de inteligencia artificial, no personas."),
      h("p", { className: "suave" }, "El modelo corre dentro de tu teléfono: tus mensajes no salen de aquí. Puede equivocarse o inventar cosas."),
      name, h("label", { className: "fila" }, ok, h("span", {}, "Tengo 18 años o más")), go));
  }

  function model(message) {
    view = "modelo";
    const s = JSON.parse(N.estado());
    if (!s.arm64) return show(h("div", { className: "pantalla" }, h("h1", {}, "Este teléfono no es compatible"), h("p", {}, "La app necesita un procesador de 64 bits.")));
    const best = s.ram >= 9.5e9 ? "e4b" : "e2b";
    let pick = cfg.model || best;
    const row = (id, title, text) => {
      const m = s.modelos[id], state = m.listo ? "Ya está descargado." : m.parcial ? `Descargado ${GB(m.parcial)} de ${GB(m.total)}.` : `Descarga de ${GB(m.total)}.`;
      return h("label", { className: "opcion fila" }, h("input", { type: "radio", name: "m", checked: pick === id, onchange: () => { pick = id; label(); } }),
        h("span", {}, h("b", {}, title + (id === best && s.ram >= 6.5e9 ? " (recomendado para tu teléfono)" : "")), h("br"), h("span", { className: "suave" }, `${text} ${state}`)));
    };
    const status = h("p", { role: "status" }, message || ""), bar = h("i"), track = h("div", { className: "barra", hidden: true }, bar);
    const go = h("button", { className: "fuerte" }), stop = h("button", { hidden: true, onclick: () => { N.pausar(); status.textContent = "Pausando…"; } }, "Pausar");
    const options = [row("e4b", "Mejor", "Entiende más. Pide un teléfono de 12 GB de RAM."), row("e2b", "Ligero", "Más rápido, pero se confunde más. Pide 8 GB de RAM.")];
    const label = () => (go.textContent = s.modelos[pick].listo ? "Encender" : s.modelos[pick].parcial ? "Seguir descargando" : "Descargar y encender");
    const working = (on) => { go.hidden = on; for (const o of options) o.querySelector("input").disabled = on; };
    go.addEventListener("click", () => { cfg.model = pick; save("cfg", cfg); working(true); status.textContent = "Preparando…"; N.preparar(pick); });
    let t0 = 0, b0 = 0;
    onNative = (type, d) => {
      stop.hidden = track.hidden = type !== "descarga";
      if (type === "descarga") {
        if (!t0) { t0 = Date.now(); b0 = d.hecho; }
        const v = (d.hecho - b0) / Math.max(1, Date.now() - t0), min = v > 0 ? Math.ceil((d.total - d.hecho) / v / 60000) : 0;
        bar.style.width = (100 * d.hecho) / d.total + "%";
        status.textContent = `${Math.floor((100 * d.hecho) / d.total)} % (${GB(d.hecho)} de ${GB(d.total)})` + (Date.now() - t0 > 5000 && min ? `, faltan unos ${min} min` : "") + ". Deja la app abierta.";
      } else if (type === "verificando") status.textContent = "Revisando que llegó completo…";
      else if (type === "encendiendo") status.textContent = "Encendiendo el modelo. Puede tardar un minuto…";
      else if (type === "listo") { ready = true; people(); }
      else if (type === "pausado") model("En pausa. Lo descargado se conserva.");
      else if (type === "error") model(d.mensaje);
    };
    label();
    show(h("div", { className: "pantalla" }, h("h1", {}, "Elige el modelo"), h("p", { className: "suave" }, `Tu teléfono tiene ${GB(s.ram)} de RAM y ${GB(s.libre)} libres. Usa wifi: se descarga una sola vez.`),
      s.ram < 6.5e9 && h("p", {}, "Tu teléfono tiene poca memoria: lo más probable es que el modelo no encienda o se cierre."), ...options, status, track, go, stop));
    if (s.encendido && !message) { ready = true; people(); } else if (s.ocupado) { working(true); status.textContent = "Trabajando…"; }
  }

  // ---------------------------------------------------------------- personajes
  const chatOf = (slug) => ({ messages: [], memories: [], ...load("chat:" + slug, {}), userName: cfg.name });
  const keep = (c) => save("chat:" + c.ch.slug, { messages: c.chat.messages.slice(-400), memories: c.chat.memories.slice(-200) });
  const face = (ch) => h("span", { className: "cara c-" + ch.slug, "aria-hidden": "true" }, ch.name[0]);

  function people() {
    view = "lista"; current = null;
    show(h("div", { className: "pantalla" }, h("h1", {}, "¿Con quién quieres hablar?"),
      M.characters.map((ch) => { const last = chatOf(ch.slug).messages.filter((m) => m.role !== "notice").pop(); return h("button", { className: "persona", onclick: () => open(ch.slug) }, face(ch), h("div", {}, h("b", {}, `${ch.name}, ${ch.age}`), h("span", {}, last ? last.text : ch.occupation))); }),
      h("button", { onclick: () => model(" ") }, "Cambiar de modelo")));
  }

  // ---------------------------------------------------------------- chat
  const chats = {};
  function open(slug) {
    const ch = M.characters.find((c) => c.slug === slug);
    const c = (current = chats[slug] = chats[slug] || { ch, chat: chatOf(slug), busy: false, warmed: false });
    c.chat.userName = cfg.name;
    view = "chat";
    c.state = h("span", {}, "");
    c.thread = h("div", { id: "hilo", role: "log" });
    const input = h("input", { type: "text", placeholder: `Escríbele a ${ch.name}`, maxLength: 600, autocomplete: "off", enterKeyHint: "send" });
    show(h("header", {}, h("button", { "aria-label": "Volver", onclick: people }, "←"), face(ch), h("div", {}, h("b", {}, ch.name), c.state), h("button", { "aria-label": "Ajustes del chat", onclick: settings }, "⋯")), c.thread,
      h("form", { onsubmit: (e) => { e.preventDefault(); const t = input.value.trim(); if (!t) return; input.value = ""; send(c, t); } }, input, h("button", { className: "fuerte", "aria-label": "Enviar" }, "➤")));
    draw(c);
    if (!c.warmed && !c.busy) {
      c.warmed = c.busy = true; draw(c);
      M.warm(ch, c.chat, llm).catch(() => {}).then(() => { c.busy = false; draw(c); run(c); });
    } else run(c);
  }
  function helpCard() {
    const k = M.card;
    return h("div", { className: "ayuda" }, h("b", {}, k.title), k.resources.map((r) => h("a", { href: "tel:" + r.phone.replace(/\s/g, "") }, `${r.name}: ${r.phone} (${r.hours})`)), h("p", {}, k.note));
  }
  function draw(c) {
    if (current !== c || view !== "chat") return;
    const items = c.chat.messages.slice(-120).map((m) => (m.role === "notice" ? (m.kind === "ayuda" ? helpCard() : h("div", { className: "aviso" }, m.text)) : h("div", { className: "b " + m.role }, m.text)));
    if (!c.chat.messages.length) items.push(h("div", { className: "aviso" }, `${c.ch.name} es un personaje de IA. ${c.ch.bio}`));
    if (c.typing) items.push(h("div", { className: "b character escribiendo", "aria-label": "Escribiendo" }, h("i"), h("i"), h("i")));
    if (c.failed) items.push(h("div", { className: "aviso" }, c.failed, h("br"), h("button", { onclick: () => { c.failed = null; run(c); } }, "Reintentar")));
    c.state.textContent = c.typing ? "escribiendo…" : c.busy ? "preparando el chat, puedes ir escribiendo…" : M.life(c.ch, Date.now()).activity;
    fill(c.thread, items);
    c.thread.scrollTop = c.thread.scrollHeight;
  }
  function send(c, text) {
    const now = Date.now(), r = M.inspectInput(text);
    if (r.block) { c.chat.messages.push({ role: "notice", text: "Ese contenido no está permitido y no se envió.", at: now }); keep(c); return draw(c); }
    c.chat.messages.push({ role: "user", text, at: now });
    if (r.flags.has("crisis")) c.chat.messages.push({ role: "notice", kind: "ayuda", at: now }); // antes que la respuesta: el modelo tarda
    const m = M.remember(text, now);
    if (m) c.pendingMemory = [...(c.pendingMemory || []), m];
    c.failed = null; keep(c); draw(c); run(c);
  }
  const wait = (ms) => new Promise((ok) => setTimeout(ok, ms));
  const unanswered = (c) => { const m = c.chat.messages.filter((x) => x.role !== "notice"); return m.length && m[m.length - 1].role === "user"; };
  async function run(c) {
    if (c.busy || c.failed || !unanswered(c)) return;
    c.busy = c.typing = true; draw(c);
    try {
      let r, seen;
      do { // si escribe más mientras el personaje piensa, se contesta a todo junto
        await wait(600);
        seen = c.chat.messages.length;
        r = await M.reply(c.ch, c.chat, llm);
      } while (c.chat.messages.length !== seen && (c.again = (c.again || 0) + 1) < 3);
      c.again = 0;
      for (const [i, t] of r.bubbles.entries()) {
        if (i) { c.typing = true; draw(c); await wait(Math.min(2500, 500 + t.length * 35)); }
        c.chat.messages.push({ role: "character", text: t, at: Date.now() }); c.typing = false; keep(c); draw(c);
      }
      c.chat.memories.push(...(c.pendingMemory || [])); c.pendingMemory = []; keep(c);
    } catch (e) {
      c.failed = "No se pudo generar la respuesta. " + (e.message || "");
    }
    c.busy = c.typing = false; draw(c);
    if (!c.failed && unanswered(c)) run(c);
  }

  // ---------------------------------------------------------------- ajustes
  function settings() {
    const c = current, sure = (b, text, act) => () => { if (b().dataset.ok) act(); else { b().dataset.ok = 1; b().textContent = text; } };
    view = "ajustes";
    const list = c.chat.memories.map((m) => h("li", {}, h("span", {}, m.text), h("button", { "aria-label": "Olvidar", disabled: c.busy, onclick: () => { c.chat.memories = c.chat.memories.filter((x) => x !== m); keep(c); settings(); } }, "Olvidar")));
    const wipe = h("button", { className: "peligro", disabled: c.busy, onclick: sure(() => wipe, "Toca otra vez para borrar todo", () => { c.chat.messages = []; c.chat.memories = []; keep(c); open(c.ch.slug); }) }, "Borrar chat y recuerdos");
    const drop = h("button", { className: "peligro", onclick: sure(() => drop, "Toca otra vez para borrar el modelo", () => { N.borrar(cfg.model); ready = false; model("Modelo borrado."); }) }, "Borrar el modelo del teléfono");
    const log = h("pre");
    show(h("div", { className: "pantalla" }, h("button", { onclick: () => open(c.ch.slug) }, "← Volver al chat"), h("h2", {}, `Lo que ${c.ch.name} recuerda de ti`),
      list.length ? h("ul", {}, list) : h("p", { className: "suave" }, "Todavía nada. Guarda frases como «trabajo en…» o «mañana tengo examen»."), wipe, drop,
      h("button", { onclick: () => (log.textContent = N.registro() || "Vacío") }, "Ver detalles técnicos"), log));
  }

  cfg.adult ? model() : welcome();
})();
