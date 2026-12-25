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
  let view = "", current = null;

  // ---------------------------------------------------------------- servidor
  const wait = (ms) => new Promise((ok) => setTimeout(ok, ms));
  const LINK = /(https:\/\/[^\s\/#]+|http:\/\/127\.0\.0\.1:\d+)\/?#([\w-]{43})(?![\w-])/;
  const X = globalThis.Cifrado;
  let keys = null, keysOf = "";
  /** Todo va cifrado con la clave del enlace, y la clave no se envía. text/plain evita la consulta previa del navegador, que algunos túneles rechazan. */
  async function api(route, body) {
    if (keysOf !== cfg.code) { keys = await X.claves(cfg.code); keysOf = cfg.code; }
    const sealed = await X.sellar(keys.ida, JSON.stringify(body), route), stop = new AbortController(), t = setTimeout(() => stop.abort(), 280000);
    let r, text;
    try {
      r = await fetch(cfg.url + route, { method: "POST", headers: { "Content-Type": "text/plain" }, body: sealed, signal: stop.signal });
      text = await r.text();
    } catch { throw new Error("No se pudo llegar al servidor. Revisa tu internet y que esté encendido."); } finally { clearTimeout(t); }
    if (r.status === 401 && text.includes('"codigo"')) throw Object.assign(new Error("La clave no es la de este servidor. Cámbiala en «Cambiar de servidor»."), { status: 401 });
    let j;
    try { j = JSON.parse(await X.abrir(keys.vuelta, text, route + "|" + X.id(sealed))); } catch { throw new Error("El servidor está apagado o cerrado al público. Enciéndelo e intenta otra vez."); }
    if (j.estado === 200) return j.cuerpo;
    throw Object.assign(new Error(j.cuerpo.error), { status: j.estado });
  }
  /** El servidor se duerme cuando nadie lo usa, para no gastar. Lo despierta y va contando cómo va. */
  let waking = null;
  const awake = (tell) => (waking = waking || (async () => {
    for (let fase = "", errors = 0; ; ) {
      const s = await api("/v1/estado", { fase });
      fase = s.fase;
      if (fase === "listo") return;
      if (fase === "error") { if (++errors > 3) throw new Error("El servidor no pudo encender el modelo."); await wait(3000); }
      tell(fase === "descargando" ? `despertando al servidor, ${Math.floor(s.avance * 100)} %` : "despertando al servidor, ya casi");
    }
  })().finally(() => { waking = null; }));
  const payload = (c) => ({ personaje: c.ch.slug, nombre: cfg.name || "", recuerdos: c.chat.memories, mensajes: c.chat.messages.filter((m) => m.role !== "notice").slice(-1000).map(({ role, text, at }) => ({ role, text, at })) });

  window.atras = () => { if (view === "chat") { people(); return true; } if (view === "ajustes") { open(current.ch.slug); return true; } return false; };

  // ---------------------------------------------------------------- inicio y conexión
  const next = () => (!cfg.adult ? welcome() : !cfg.url ? connect() : people());
  function welcome() {
    view = "inicio";
    const ok = h("input", { type: "checkbox" }), name = h("input", { type: "text", maxLength: 40, placeholder: "Cómo te llamas (opcional)", value: cfg.name || "" });
    const go = h("button", { className: "fuerte", disabled: true, onclick: () => { cfg.adult = true; cfg.name = name.value.trim(); save("cfg", cfg); next(); } }, "Continuar");
    ok.addEventListener("change", () => (go.disabled = !ok.checked));
    show(h("div", { className: "pantalla" }, h("h1", {}, "FAME, versión de prueba"),
      h("p", {}, "Chatea con seis personajes. Son personajes de inteligencia artificial, no personas."),
      h("p", { className: "suave" }, "Tus mensajes van cifrados a tu servidor para generar la respuesta, y no se guardan ahí. Los chats se guardan en este teléfono. La IA puede equivocarse o inventar cosas."),
      name, h("label", { className: "fila" }, ok, h("span", {}, "Tengo 18 años o más")), go));
  }
  function connect() {
    view = "conectar";
    const box = h("input", { type: "text", placeholder: "https://…/#…", autocomplete: "off", autocapitalize: "off", spellcheck: false }), status = h("p", { role: "status" });
    const go = h("button", { className: "fuerte", onclick: async () => {
      const m = LINK.exec(box.value);
      if (!m) { status.textContent = "Esa línea no está completa. Debe empezar con https:// y llevar un # con la clave."; return; }
      const old = { url: cfg.url, code: cfg.code };
      cfg.url = m[1]; cfg.code = m[2]; go.disabled = true; status.textContent = "Conectando…";
      try { await api("/v1/estado", {}); save("cfg", cfg); people(); } catch (e) { Object.assign(cfg, old); go.disabled = false; status.textContent = e.status === 401 ? "La clave no es correcta. Copia la línea completa." : e.message; }
    } }, "Conectar");
    show(h("div", { className: "pantalla" }, h("h1", {}, "Conecta tu servidor"), h("p", {}, "Pega la línea que te dio el servidor al publicarlo."), box,
      N && h("button", { onclick: () => { box.value = N.pegar(); } }, "Pegar"), go, status, cfg.url && h("button", { onclick: people }, "Cancelar")));
  }

  // ---------------------------------------------------------------- personajes
  const chatOf = (slug) => ({ messages: [], memories: [], ...load("chat:" + slug, {}), userName: cfg.name });
  const keep = (c) => save("chat:" + c.ch.slug, { messages: c.chat.messages.slice(-400), memories: c.chat.memories.slice(-200) });
  const face = (ch) => h("span", { className: "cara c-" + ch.slug, "aria-hidden": "true" }, ch.name[0]);

  function people() {
    view = "lista"; current = null;
    show(h("div", { className: "pantalla" }, h("h1", {}, "¿Con quién quieres hablar?"),
      M.characters.map((ch) => { const last = chatOf(ch.slug).messages.filter((m) => m.role !== "notice").pop(); return h("button", { className: "persona", onclick: () => open(ch.slug) }, face(ch), h("div", {}, h("b", {}, `${ch.name}, ${ch.age}`), h("span", {}, last ? last.text : ch.occupation))); }),
      h("button", { onclick: connect }, "Cambiar de servidor")));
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
      c.warmed = c.busy = true; c.note = "conectando…"; draw(c);
      awake((t) => { c.note = t; draw(c); }).then(() => { c.note = "preparando el chat…"; draw(c); return api("/v1/preparar", payload(c)); })
        .catch((e) => { c.warmed = false; if (e.status !== 429) c.failed = e.message; }).then(() => { c.busy = false; c.note = ""; draw(c); run(c); });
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
    c.state.textContent = c.note ? c.note : c.typing ? "escribiendo…" : M.life(c.ch, Date.now()).activity;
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
  const unanswered = (c) => { const m = c.chat.messages.filter((x) => x.role !== "notice"); return m.length && m[m.length - 1].role === "user"; };
  async function run(c) {
    if (c.busy || c.failed || !unanswered(c)) return;
    c.busy = c.typing = true; draw(c);
    try {
      let r, seen;
      do { // si escribe más mientras el personaje piensa, se contesta a todo junto
        await wait(600);
        seen = c.chat.messages.length;
        try { r = await api("/v1/responder", payload(c)); } catch (e) {
          if (e.status !== 503) throw e; // se durmió: lo despierta y repite
          await awake((t) => { c.note = t; draw(c); }); c.note = "";
          r = await api("/v1/responder", payload(c));
        }
      } while (c.chat.messages.length !== seen && (c.again = (c.again || 0) + 1) < 3);
      c.again = 0;
      for (const [i, t] of r.burbujas.entries()) {
        if (i) { c.typing = true; draw(c); await wait(Math.min(2500, 500 + t.length * 35)); }
        c.chat.messages.push({ role: "character", text: t, at: Date.now() }); c.typing = false; keep(c); draw(c);
      }
      c.chat.memories.push(...(c.pendingMemory || [])); c.pendingMemory = []; keep(c);
    } catch (e) {
      c.failed = e.message; c.note = "";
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
    show(h("div", { className: "pantalla" }, h("button", { onclick: () => open(c.ch.slug) }, "← Volver al chat"), h("h2", {}, `Lo que ${c.ch.name} recuerda de ti`),
      list.length ? h("ul", {}, list) : h("p", { className: "suave" }, "Todavía nada. Guarda frases como «trabajo en…» o «mañana tengo examen»."), wipe));
  }

  // Algunos teclados no salen solos dentro de una app como esta: al tocar un campo se le pide a Android que lo abra.
  if (N) document.addEventListener("click", (e) => { if (e.target.matches && e.target.matches("input[type=text]")) { e.target.focus(); N.teclado(); } });
  const link = LINK.exec(location.href); // abierto desde el navegador con la dirección completa
  if (link) { cfg.url = link[1]; cfg.code = link[2]; save("cfg", cfg); history.replaceState(null, "", location.pathname); }
  next();
})();
