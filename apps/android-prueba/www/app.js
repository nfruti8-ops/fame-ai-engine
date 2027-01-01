(function () {
  "use strict";
  const M = globalThis.Motor, N = globalThis.Nativo, app = document.getElementById("app");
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
  // El servidor publica aquí su dirección y sus llaves PÚBLICAS cada vez que enciende. La app no lleva ninguna clave.
  const WHERE = globalThis.FAME_PRUEBA || (location.protocol === "file:" ? "https://raw.githubusercontent.com/nfruti8-ops/fame-ai-engine/conexion/conexion.json" : "/conexion.json");
  const HOST = /^(https:\/\/[a-z0-9-]+-8085\.app\.github\.dev|http:\/\/127\.0\.0\.1:\d+)$/;
  const X = globalThis.Cifrado, RESTING = "Los personajes están descansando ahora. Intenta más tarde.";
  let link = null;
  async function connect() {
    let c = null;
    try {
      const r = await fetch(WHERE + "?" + Math.floor(Date.now() / 60000)), j = r.ok ? await r.json() : null;
      if (j && j.v === 2) { c = { url: j.url || location.origin, kem: j.kem, x: j.x }; if (!HOST.test(c.url) && c.url !== location.origin) c = null; }
    } catch { /* sin red o sin publicar: vale la última que funcionó */ }
    if (c) save("conexion", c); else c = load("conexion", null);
    if (!c) throw new Error(navigator.onLine === false ? "No tienes internet. Revisa tu conexión." : RESTING);
    link = { url: c.url, ses: await X.sesion(c) };
  }
  /** Todo va cifrado. text/plain evita la consulta previa del navegador, que algunos túneles rechazan. */
  async function exchange(route, body) {
    if (!link) await connect();
    const { url, ses } = link, m = await X.pedir(ses, JSON.stringify({ ...body, pase: pase() }), route), stop = new AbortController(), t = setTimeout(() => stop.abort(), 280000);
    try {
      const r = await fetch(url + route, { method: "POST", headers: { "Content-Type": "text/plain" }, body: m.datos, signal: stop.signal });
      return JSON.parse(await X.leer(ses, await r.text(), route, m.id));
    } catch { return null; } finally { clearTimeout(t); }
  }
  /** Identifica a este navegador ante el servidor, que solo atiende a un teléfono. Se crea aquí, al azar. */
  const pase = () => { let p = load("pase", ""); if (!p) { p = btoa(String.fromCharCode(...crypto.getRandomValues(new Uint8Array(32)))).replace(/\+/g, "-").replace(/\//g, "_").replace(/=/g, ""); save("pase", p); } return p; };
  async function api(route, body) {
    let j = await exchange(route, body);
    if (!j) { link = null; j = await exchange(route, body); } // el servidor pudo cambiar de dirección o de llave: la busca otra vez
    if (!j) { link = null; throw new Error(navigator.onLine === false ? "No tienes internet. Revisa tu conexión." : RESTING); }
    if (j.estado === 200) return j.cuerpo;
    throw Object.assign(new Error(j.estado === 502 ? "No pude contestar esta vez." : j.cuerpo.error), { status: j.estado });
  }
  let waking = null;
  const awake = () => (waking = waking || (async () => {
    for (let i = 0; i < 12; i++) { const s = await api("/v1/estado", {}); if (s.fase === "listo") return; await wait(1000); }
    throw new Error(RESTING);
  })().finally(() => { waking = null; }));
  const payload = (c) => ({ personaje: c.ch.slug, nombre: cfg.name || "", recuerdos: c.chat.memories, mensajes: c.chat.messages.filter((m) => m.role !== "notice").slice(-1000).map(({ role, text, at }) => ({ role, text, at })) });

  window.atras = () => { if (view === "chat") { people(); return true; } if (view === "ajustes") { open(current.ch.slug); return true; } return false; };

  // ---------------------------------------------------------------- inicio
  function welcome() {
    view = "inicio";
    const ok = h("input", { type: "checkbox" }), name = h("input", { type: "text", maxLength: 40, placeholder: "Tu nombre", autocomplete: "off", value: cfg.name || "" });
    const go = h("button", { className: "fuerte", disabled: true, onclick: () => { cfg.adult = true; cfg.name = name.value.trim(); save("cfg", cfg); people(); } }, "Registrarme");
    const check = () => (go.disabled = !(ok.checked && name.value.trim()));
    ok.addEventListener("change", check); name.addEventListener("input", check);
    show(h("div", { className: "pantalla" }, h("h1", {}, "Te damos la bienvenida a FAME"),
      h("p", {}, "Regístrate y chatea con seis personajes. Son inteligencia artificial, no personas, y pueden equivocarse."),
      name, h("label", { className: "fila" }, ok, h("span", {}, "Tengo 18 años o más")), go,
      h("p", { className: "suave" }, "Tu perfil y tus chats se guardan solo en este teléfono. Los mensajes viajan cifrados para poder contestarte.")));
  }

  // ---------------------------------------------------------------- personajes
  const chatOf = (slug) => ({ messages: [], memories: [], ...load("chat:" + slug, {}), userName: cfg.name });
  const keep = (c) => save("chat:" + c.ch.slug, { messages: c.chat.messages.slice(-400), memories: c.chat.memories.slice(-200) });
  const face = (ch) => h("span", { className: "cara c-" + ch.slug, "aria-hidden": "true" }, ch.name[0]);

  function people() {
    view = "lista"; current = null;
    show(h("div", { className: "pantalla" }, h("h1", {}, "¿Con quién quieres hablar?"),
      M.characters.map((ch) => { const last = chatOf(ch.slug).messages.filter((m) => m.role !== "notice").pop(); return h("button", { className: "persona", onclick: () => open(ch.slug) }, face(ch), h("div", {}, h("b", {}, `${ch.name}, ${ch.age}`), h("span", {}, last ? last.text : ch.occupation))); })));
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
      c.failed = null; c.warmed = c.busy = true; c.note = "conectando…"; draw(c);
      awake().then(() => api("/v1/preparar", payload(c)))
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
    if (c.failed) items.push(h("div", { className: "aviso" }, c.failed, h("br"), h("button", { onclick: () => { c.failed = null; c.warmed ? run(c) : open(c.ch.slug); } }, "Reintentar")));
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
          await awake();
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
  delete cfg.url; delete cfg.code; save("cfg", cfg); // la versión 0.3 pedía pegar una línea
  cfg.adult && cfg.name ? people() : welcome();
})();
