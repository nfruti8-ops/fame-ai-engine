// Test Studio: cliente de desarrollo. Todo el texto entra por textContent: nunca se interpreta como HTML.
const $ = (id) => document.getElementById(id);
const h = (tag, props = {}, ...kids) => {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(props)) {
    if (v == null || v === false) continue;
    if (k === "class") el.className = v;
    else if (k.startsWith("on")) el.addEventListener(k.slice(2), v);
    else if (k === "css") for (const [p, x] of Object.entries(v)) el.style.setProperty(p, x);
    else if (k in el && (typeof v !== "string" || (k === "value" && tag === "textarea"))) el[k] = v; // textarea ignora el atributo value
    else el.setAttribute(k, v);
  }
  el.append(...kids.flat(9).filter((x) => x != null && x !== false));
  return el;
};
const COLORS = { mia: "#c7573f", valeria: "#6d4c7d", akira: "#38507a", luna: "#b0701a", zoe: "#2f7a4b", emma: "#4a7c8c" };
const S = { token: null, user: null, chars: [], char: null, conv: null, tab: "memory", cursor: "0-0", ws: null, msgs: new Map(), before: null, gen: 0, retry: 500 };

const fmtTime = (d) => new Date(d).toLocaleTimeString("es-MX", { hour: "2-digit", minute: "2-digit" });
const fmtDate = (d) => new Date(d).toLocaleString("es-MX", { weekday: "short", day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" });
const sec = (x) => (x == null ? "–" : `${(+x).toFixed(1)} s`);
const ms = (x) => (x == null ? "–" : x >= 1000 ? `${(x / 1000).toFixed(1)} s` : `${Math.round(x)} ms`);
const avatar = (c) => h("div", { class: "avatar", css: { "--c": COLORS[c.slug] || "#4a7c74" }, "aria-hidden": "true" }, c.name[0]);

function toast(t) {
  $("toast").textContent = t;
  $("toast").classList.add("on");
  clearTimeout(toast.t);
  toast.t = setTimeout(() => $("toast").classList.remove("on"), 3200);
}

async function api(path, { method = "GET", body, params } = {}) {
  const url = new URL(path, location.origin);
  for (const [k, v] of Object.entries(params || {})) if (v != null) url.searchParams.set(k, v);
  const r = await fetch(url, { method, headers: { ...(S.token && { Authorization: `Bearer ${S.token}` }), ...(body && { "Content-Type": "application/json" }) }, body: body && JSON.stringify(body) });
  if (r.status === 401 && S.token) logout("La sesión terminó. Vuelve a entrar.");
  if (!r.ok) {
    const d = (await r.json().catch(() => ({}))).detail;
    const msg = typeof d === "string" ? d : Array.isArray(d) ? d.map((x) => `${x.field || x.loc?.at(-1) || ""}: ${x.error || x.msg}`).join(" · ") : d?.message || `Error ${r.status}`;
    throw Object.assign(new Error(msg), { status: r.status });
  }
  return r.status === 204 ? null : r.json();
}
const guard = (fn) => async (...a) => { try { return await fn(...a); } catch (e) { toast(e.message); } };
function ask(text, yes = "Borrar") {
  $("confirm-text").textContent = text;
  $("confirm-yes").textContent = yes;
  $("confirm").returnValue = "no";
  $("confirm").showModal();
  return new Promise((ok) => $("confirm").addEventListener("close", () => ok($("confirm").returnValue === "yes"), { once: true }));
}

/* ---------- sesión ---------- */
$("login-form").addEventListener("submit", async (e) => {
  e.preventDefault();
  const f = Object.fromEntries(new FormData(e.target));
  try {
    const tz = Intl.DateTimeFormat().resolvedOptions().timeZone;
    const s = await api("/v1/auth/dev-session", { method: "POST", body: { username: f.username, display_name: f.display_name || null, age_status: f.age_status, timezone: tz } });
    S.token = s.token;
    S.user = f.username;
    sessionStorage.setItem("fame", JSON.stringify({ token: s.token, user: f.username }));
    await start();
  } catch (err) { $("login-error").textContent = err.message; }
});
function logout(msg) {
  S.token = null;
  closeWs();
  sessionStorage.removeItem("fame");
  $("studio").hidden = true;
  $("login").hidden = false;
  $("login-error").textContent = msg || "";
}
$("logout").onclick = guard(async () => { await api("/v1/auth/session", { method: "DELETE" }); logout(); });

async function start() {
  S.chars = await api("/v1/characters");
  $("login").hidden = true;
  $("studio").hidden = false;
  $("who").textContent = `Sesión: ${S.user}`;
  drawTabs();
  const saved = localStorage.getItem("fame-char");
  await select(S.chars.find((c) => c.slug === saved) || S.chars[0]);
}

/* ---------- personajes ---------- */
function drawChars() {
  $("characters").replaceChildren(...S.chars.map((c) => h("li", {}, h("button", { "aria-current": String(c.id === S.char?.id), onclick: guard(() => select(c)) }, avatar(c), h("span", {}, c.name, h("small", {}, `${c.age}, ${c.city}`))))));
}
async function select(c) {
  S.char = c;
  localStorage.setItem("fame-char", c.slug);
  $("studio").style.setProperty("--who", COLORS[c.slug] || "#4a7c74");
  document.querySelector(".rail").classList.remove("open");
  drawChars();
  $("chat-name").textContent = c.name;
  $("chat-avatar").replaceChildren(avatar(c));
  await openChat();
  refreshPresence();
  renderTab();
}
async function refreshPresence() {
  const id = S.char.id;
  const d = await api(`/v1/characters/${id}`).catch(() => null);
  if (d && id === S.char.id) $("presence").textContent = `${d.presence.activity} · allá son las ${d.presence.local_time.slice(11, 16)}`;
}

/* ---------- chat ---------- */
async function openChat() {
  closeWs();
  S.msgs.clear();
  $("messages").replaceChildren();
  setPhase("AVAILABLE");
  S.conv = await api("/v1/conversations", { method: "POST", body: { character_id: S.char.id } });
  const t = await api(`/v1/conversations/${S.conv.id}/ws-ticket`, { method: "POST" }); // el cursor se toma ANTES del historial: nada se pierde
  const page = await api(`/v1/conversations/${S.conv.id}/messages`, { params: { limit: 40 } });
  page.items.forEach((m) => S.msgs.set(m.id, m));
  S.before = page.next_before;
  S.cursor = t.cursor;
  drawMessages(true);
  setPhase(S.conv.phase);
  connect(t.ticket);
}
$("older").onclick = guard(async () => {
  const box = $("scroll"), from = box.scrollHeight;
  const p = await api(`/v1/conversations/${S.conv.id}/messages`, { params: { limit: 40, before: S.before } });
  p.items.forEach((m) => S.msgs.set(m.id, m));
  S.before = p.next_before;
  drawMessages(false);
  box.scrollTop = box.scrollHeight - from;
});
function drawMessages(stick) {
  const list = [...S.msgs.values()].sort((a, b) => (a.seq ?? 1e9) - (b.seq ?? 1e9));
  const out = [];
  let prev = null, day = null;
  list.forEach((m, i) => {
    const d = m.sent_at && new Date(m.sent_at).toDateString();
    if (d && d !== day) out.push(h("li", { class: "day" }, new Date(m.sent_at).toLocaleDateString("es-MX", { weekday: "long", day: "numeric", month: "long" })));
    day = d || day;
    out.push(h("li", { class: `msg ${m.role} ${prev !== m.role ? "turn" : ""}`, "data-id": m.id }, m.text));
    const next = list[i + 1];
    if (!next || next.role !== m.role) {
      const st = m.role === "user" ? { pending: "enviando…", received: "entregado", read: "leído", failed: "no se envió" }[m.status] || "" : m.trigger === "initiative" ? "escribió por su cuenta" : "";
      out.push(h("li", { class: `meta ${m.role}` }, [m.sent_at && fmtTime(m.sent_at), st].filter(Boolean).join(" · ")));
    }
    prev = m.role;
  });
  $("messages").replaceChildren(...out, ...(S.notices || []));
  $("older").hidden = !S.before;
  if (stick) $("scroll").scrollTop = $("scroll").scrollHeight;
}
const PHASES = { WAITING_TO_READ: "Todavía no lee tu mensaje", READING: "Leyendo", PREPARING_RESPONSE: "Pensando qué contestar", TYPING: "Escribiendo", BUSY: "Con ocupaciones: puede tardar en leer", SLEEPING: "Durmiendo: puede tardar en leer", OFFLINE_SIMULATED: "Fuera de línea (simulado)" };
function setPhase(p) {
  $("typing").hidden = p !== "TYPING";
  $("phase").textContent = PHASES[p] || "";
  if (p === "TYPING") $("scroll").scrollTop = $("scroll").scrollHeight;
}
function notice(...kids) { const n = h("li", { class: "notice" }, ...kids); $("messages").append(n); $("scroll").scrollTop = 1e9; return n; }

function onEvent(e) {
  if (e.id) S.cursor = e.id;
  const d = e.data;
  if (e.type === "character.state") setPhase(d.phase);
  else if (e.type === "message.created") {
    if (d.client_message_id) S.msgs.delete(`local-${d.client_message_id}`);
    S.msgs.set(d.id, { ...S.msgs.get(d.id), ...d });
    drawMessages(true);
    if (d.role === "character") soonRefresh();
  } else if (e.type === "message.read") { d.ids.forEach((i) => S.msgs.has(i) && (S.msgs.get(i).status = "read")); drawMessages(false); }
  else if (e.type === "memory.updated" && S.tab === "memory") renderTab();
  else if (e.type === "safety.notice") notice(h("strong", {}, d.title), ...d.resources.map((r) => h("p", {}, `${r.name}: `, h("a", { href: `tel:${r.phone.replace(/\D/g, "")}` }, r.phone), ` (${r.hours})`)), h("p", { class: "hint" }, d.note));
  else if (e.type === "generation.failed") {
    const n = notice(h("p", {}, "El modelo no pudo generar una respuesta. No se inventó ninguna."), h("button", { class: "quiet", onclick: guard(async () => { await api(`/v1/conversations/${S.conv.id}/retry`, { method: "POST" }); n.remove(); }) }, "Reintentar"));
  }
}
let refreshT;
const soonRefresh = () => { clearTimeout(refreshT); refreshT = setTimeout(() => { if (["relationship", "timing", "diagnostics"].includes(S.tab)) renderTab(); }, 700); };

function closeWs() { S.gen++; S.ws?.close(); S.ws = null; link(false); }
const link = (on) => { $("link").dataset.state = on ? "on" : "off"; $("link").textContent = on ? "en vivo" : "sin conexión"; };
function connect(ticket) {
  const gen = ++S.gen, conv = S.conv.id;
  const ws = new WebSocket(`${location.protocol === "https:" ? "wss" : "ws"}://${location.host}/v1/ws?ticket=${encodeURIComponent(ticket)}&after=${S.cursor}`);
  S.ws = ws;
  ws.onopen = () => { S.retry = 500; link(true); };
  ws.onmessage = (m) => gen === S.gen && onEvent(JSON.parse(m.data));
  ws.onclose = () => {
    if (gen !== S.gen) return;
    link(false);
    setTimeout(async () => { // reconexión: retoma desde el último evento recibido
      if (gen !== S.gen || !S.token) return;
      try { connect((await api(`/v1/conversations/${conv}/ws-ticket`, { method: "POST" })).ticket); } catch { S.gen === gen && ws.onclose(); }
    }, (S.retry = Math.min(S.retry * 2, 15000)));
  };
}

$("composer").addEventListener("submit", async (e) => {
  e.preventDefault();
  const text = $("text").value.trim();
  if (!text || !S.conv) return;
  $("text").value = "";
  $("text").style.height = "auto";
  const cmid = crypto.randomUUID(), key = `local-${cmid}`;
  S.msgs.set(key, { id: key, seq: null, role: "user", text, status: "pending" });
  drawMessages(true);
  try {
    const r = await api(`/v1/conversations/${S.conv.id}/messages`, { method: "POST", body: { text, client_message_id: cmid } });
    S.msgs.delete(key);
    if (!S.msgs.has(r.message.id)) S.msgs.set(r.message.id, r.message);
  } catch (err) { if (S.msgs.has(key)) S.msgs.get(key).status = "failed"; toast(err.message); }
  drawMessages(true);
});
$("text").addEventListener("keydown", (e) => { if (e.key === "Enter" && !e.shiftKey && !e.isComposing) { e.preventDefault(); $("composer").requestSubmit(); } });
$("text").addEventListener("input", (e) => { e.target.style.height = "auto"; e.target.style.height = `${e.target.scrollHeight}px`; });
$("reset").onclick = guard(async () => { if (await ask(`Se borrarán el chat, los recuerdos y la relación con ${S.char.name}.`, "Reiniciar todo")) { closeWs(); await api(`/v1/conversations/${S.conv.id}`, { method: "DELETE", params: { forget: true } }); await openChat(); renderTab(); toast("Todo empezó de cero"); } });
$("remove").onclick = guard(async () => { if (await ask(`Se borrarán los mensajes con ${S.char.name}. Los recuerdos se conservan.`, "Borrar chat")) { closeWs(); await api(`/v1/conversations/${S.conv.id}`, { method: "DELETE" }); await openChat(); toast("Chat borrado"); } });
$("open-rail").onclick = () => document.querySelector(".rail").classList.toggle("open");
$("open-panel").onclick = () => document.querySelector(".panel").classList.add("open");
document.querySelector(".panel").prepend(h("button", { class: "quiet close", onclick: () => document.querySelector(".panel").classList.remove("open") }, "Cerrar"));

/* ---------- inspectores ---------- */
const TABS = { memory: ["Memoria", viewMemory], relationship: ["Relación", viewRelationship], life: ["Vida", viewLife], timing: ["Tiempos", viewTiming], config: ["Ajustes", viewConfig], diagnostics: ["Diagnóstico", viewDiagnostics] };
function drawTabs() {
  $("tabs").replaceChildren(...Object.entries(TABS).map(([k, [label]]) => h("button", { role: "tab", "aria-selected": String(k === S.tab), onclick: () => { S.tab = k; drawTabs(); renderTab(); } }, label)));
}
let renderN = 0;
async function renderTab() {
  const n = ++renderN;
  try {
    const nodes = await TABS[S.tab][1]();
    if (n === renderN) $("view").replaceChildren(...[nodes].flat(3).filter(Boolean));
  } catch (e) { if (n === renderN) $("view").replaceChildren(h("p", { class: "error" }, e.message)); }
}
const meter = (label, v) => h("div", { class: "meter" }, h("span", {}, label), h("div", { class: "bar" }, h("i", { css: { width: `${Math.round(v * 100)}%` } })), h("b", {}, v.toFixed(2)));

async function viewMemory() {
  const list = await api(`/v1/memories/${S.char.id}`);
  if (!list.length) return h("p", { class: "empty" }, `${S.char.name} todavía no recuerda nada de ti. Cuéntale algo concreto, por ejemplo «mañana tengo examen», y aparecerá aquí con su procedencia.`);
  const TYPE = { semantic: "dato", episodic: "acontecimiento", narrative: `lo dijo ${S.char.name}` };
  return list.map((m) => {
    const box = h("div", { class: "item" });
    const show = () => box.replaceChildren(
      h("div", {}, m.content), h("small", {}, `Dijiste: «${m.evidence}»`.replace("Dijiste", m.source === "character_said" ? "Dijo" : m.source === "user_correction" ? "Mensaje original" : "Dijiste")),
      h("div", { class: "row" }, h("span", { class: "pill" }, TYPE[m.type]), h("span", { class: `pill ${m.certainty === "confirmed" ? "ok" : "warn"}` }, m.certainty === "confirmed" ? "confirmado" : "inferido"), m.source === "user_correction" && h("span", { class: "pill" }, "corregido por ti"), m.event_at && h("span", { class: "pill" }, `fecha: ${fmtDate(m.event_at)}`), h("span", { class: "pill" }, `guardado ${fmtDate(m.created_at)}`)),
      m.revisions.length < 2 ? "" : h("details", {}, h("summary", {}, `${m.revisions.length} versiones`), ...m.revisions.map((r) => h("div", { class: "hint" }, `${fmtDate(r.at)} · ${{ create: "creado", update: "actualizado", correct: "corregido" }[r.action]}: ${r.current.content}`))),
      h("div", { class: "row end" }, h("button", { class: "quiet", onclick: edit }, "Corregir"), h("button", { class: "quiet", onclick: guard(async () => { if (await ask(`${S.char.name} olvidará «${m.content}».`, "Olvidar")) { await api(`/v1/memories/${m.id}`, { method: "DELETE" }); renderTab(); } }) }, "Olvidar")));
    const edit = () => { const i = h("input", { value: m.content, maxlength: "200", "aria-label": "Recuerdo corregido" }); box.replaceChildren(h("form", { class: "row", onsubmit: guard(async (e) => { e.preventDefault(); await api(`/v1/memories/${m.id}`, { method: "PATCH", body: { content: i.value } }); renderTab(); }) }, i, h("button", { class: "primary" }, "Guardar"), h("button", { class: "quiet", type: "button", onclick: show }, "Cancelar"))); i.focus(); };
    show();
    return box;
  });
}

const STAGE = { strangers: "Desconocidos", acquaintances: "Conocidos", early_friendship: "Amistad inicial", trusted: "Confianza", close_friends: "Amistad cercana", romantic_interest: "Interés romántico", romantic_relationship: "Relación romántica", adult_intimacy: "Intimidad adulta" };
const MOOD = { upset: "molesto", tense: "tenso", calm: "en calma", happy: "buen humor", excited: "con mucha energía" };
async function viewRelationship() {
  const r = await api(`/v1/relationships/${S.char.id}`), m = r.mood;
  return [
    h("p", { class: "big" }, STAGE[r.stage]), h("p", { class: "hint" }, `${r.active_days} días con conversación. Estos valores los calcula el servidor; aquí solo se consultan.`),
    h("h3", {}, "Relación"), meter("Confianza", r.trust), meter("Afinidad", r.affinity), meter("Familiaridad", r.familiarity), r.romance_available ? meter("Romance", r.romance) : h("p", { class: "hint" }, "Romance no disponible: requiere mayoría de edad verificada y activarlo en Ajustes."),
    h("h3", {}, `Ánimo simulado: ${MOOD[m.mood] || m.mood}`), meter("Agrado", m.valence), meter("Energía", m.energy), meter("Curiosidad", m.curiosity), meter("Interés social", m.social_interest), meter("Estrés", m.stress),
    h("h3", {}, "Registro de cambios"),
    r.events.length ? r.events.map((e) => h("div", { class: "item" }, h("div", {}, e.reason), h("small", {}, `${fmtDate(e.at)} · ${Object.entries(e.deltas).map(([k, v]) => `${{ trust: "confianza", affinity: "afinidad", familiarity: "familiaridad", romance: "romance" }[k]} ${v > 0 ? "+" : ""}${v.toFixed(3)}`).join(", ") || "sin cambio numérico"} · reglas ${e.rules_version}`))) : h("p", { class: "empty" }, "Aún no hay cambios."),
  ];
}

const AV = { available: "disponible", busy: "ocupado", sleeping: "durmiendo", offline: "fuera de línea" };
const DAYS = ["L", "M", "X", "J", "V", "S", "D"];
async function viewLife() {
  const l = await api(`/v1/characters/${S.char.id}/life`), c = await api("/v1/dev/clock");
  const [hh, mm] = l.local_time.slice(11, 16).split(":").map(Number), today = (new Date(`${l.local_time.slice(0, 10)}T12:00:00`).getDay() + 6) % 7;
  const strip = h("div", { class: "day-strip", role: "img", "aria-label": "Rutina de hoy" });
  const seg = (a, b, k, t) => strip.append(h("i", { class: k, title: t, css: { left: `${a / 14.4}%`, width: `${(b - a) / 14.4}%` } }));
  for (const b of l.schedule) {
    if (b.availability === "available") continue;
    const wraps = b.end_min <= b.start_min;
    if (b.weekdays.includes(today)) seg(b.start_min, wraps ? 1440 : b.end_min, b.availability, b.activity);
    if (wraps && b.weekdays.includes((today + 6) % 7)) seg(0, b.end_min, b.availability, b.activity);
  }
  strip.append(h("i", { class: "now", css: { left: `${(hh * 60 + mm) / 14.4}%` } }));
  const hm = (m) => `${String(Math.floor(m / 60) % 24).padStart(2, "0")}:${String(m % 60).padStart(2, "0")}`;
  const jump = (n, t) => h("button", { class: "quiet", onclick: guard(async () => { await api("/v1/dev/clock", { method: "POST", body: { hours: n } }); refreshPresence(); renderTab(); toast(`El reloj avanzó ${t}`); }) }, `+${t}`);
  return [
    h("p", { class: "big" }, l.activity[0].toUpperCase() + l.activity.slice(1)), h("p", { class: "hint" }, `${AV[l.availability]} · en ${l.timezone} son las ${l.local_time.slice(11, 16)} · hasta ${fmtDate(l.until)}`),
    h("h3", {}, "Hoy"), strip, h("div", { class: "hours" }, ...["0", "6", "12", "18", "24"].map((x) => h("span", {}, x))), h("p", { class: "hint" }, "Verde: disponible. Ámbar: ocupado. Azul: durmiendo."),
    h("h3", {}, "Reloj narrativo"), h("p", { class: "hint" }, `Desplazado ${c.offset_hours} h para todo este servidor de desarrollo. Solo avanza.`), h("div", { class: "row" }, jump(1, "1 h"), jump(6, "6 h"), jump(24, "1 día"), jump(72, "3 días")),
    h("h3", {}, "Acontecimientos"),
    l.events.length ? l.events.map((e) => h("div", { class: "item" }, h("div", {}, e.title), e.outcome && h("small", {}, e.outcome), h("div", { class: "row" }, h("span", { class: `pill ${e.status === "ongoing" ? "warn" : e.status === "done" ? "ok" : ""}` }, { planned: "planeado", ongoing: "en curso", done: "ocurrió" }[e.status]), h("span", { class: "pill" }, fmtDate(e.starts_at)), e.with_character && h("span", { class: "pill" }, `con ${S.chars.find((x) => x.slug === e.with_character)?.name || e.with_character}`)))) : h("p", { class: "empty" }, "Nada fuera de la rutina en estos días."),
    h("h3", {}, "Rutina semanal"), h("table", {}, ...l.schedule.map((b) => h("tr", {}, h("td", {}, `${hm(b.start_min)}–${hm(b.end_min)}`), h("td", {}, b.weekdays.map((d) => DAYS[d]).join(" ")), h("td", {}, b.activity)))),
    h("details", {}, h("summary", {}, "Bitácora del simulador"), ...l.simulation_log.map((x) => h("div", { class: "hint" }, `${fmtDate(x.at)} · ${{ planned: "planeó", ongoing: "empezó", done: "terminó" }[x.kind] || x.kind} ${x.detail.key}`))),
  ];
}

async function viewTiming() {
  const t = await api(`/v1/conversations/${S.conv.id}/timing`);
  const gens = t.generations.filter((g) => !["memory", "summary"].includes(g.purpose));
  if (!gens.length) return h("p", { class: "empty" }, "Envía un mensaje para medir una respuesta: aquí verás la inferencia real separada de las pausas simuladas.");
  const L = [["k-wait", "espera para leer"], ["k-read", "lectura"], ["k-infer", "inferencia real"], ["k-type", "escritura"]];
  return [h("div", { class: "legend" }, ...L.map(([k, l]) => h("span", {}, h("i", { class: k }), l))),
    ...gens.map((g) => {
      const typing = g.bubbles.reduce((a, b) => a + (b.typing_s || 0) + (b.gap_s || 0), 0);
      const parts = [["k-wait", g.detail.wait_s || 0], ["k-read", g.detail.reading_s || 0], ["k-infer", (g.inference_ms || 0) / 1000], ["k-type", typing]], sum = parts.reduce((a, p) => a + p[1], 0) || 1;
      return h("div", { class: "item" },
        h("div", { class: "row" }, h("span", { class: `pill ${g.status === "ok" ? "ok" : g.status === "failed" ? "bad" : "warn"}` }, { ok: "enviada", superseded: "descartada por un mensaje nuevo", failed: "falló" }[g.status] || g.status), h("span", { class: "pill" }, { reply: "respuesta", initiative: "iniciativa", continuation: "continuación" }[g.purpose] || g.purpose), h("small", {}, fmtDate(g.at))),
        g.status === "ok" && h("div", { class: "stack" }, ...parts.map(([k, v]) => h("i", { class: k, title: sec(v), css: { width: `${(v / sum) * 100}%` } }))),
        g.status === "ok" && h("small", {}, `leer ${sec(g.detail.wait_s)} + ${sec(g.detail.reading_s)} · modelo ${ms(g.inference_ms)} (primer token ${ms(g.ttft_ms)}, cola ${ms(g.queue_ms)}) · escribir ${sec(typing)} · memoria ${ms(g.memory_ms)}`), h("br"),
        g.status === "ok" && h("small", {}, `${g.prompt_tokens} tokens de contexto (${g.cached_tokens ?? 0} en caché), ${g.completion_tokens} generados a ${g.tokens_per_s?.toFixed(1) ?? "–"}/s${g.attempts > 1 ? ` · ${g.attempts} intentos: ${g.detail.rejections.join(", ")}` : ""}`),
        ...g.bubbles.map((b) => h("div", { class: "hint" }, `${{ sent: "✓", cancelled: "✕", typing: "…", pending: "·" }[b.status]} ${sec(b.typing_s)} «${b.text}»${b.cancel_reason ? ` (cancelada: ${b.cancel_reason})` : ""}`)));
    })];
}

async function viewConfig() {
  const v = await api("/v1/settings", { params: { character_id: S.char.id } }), ini = await api("/v1/initiatives");
  const u = v.user, c = v.character, eff = v.effective;
  const save = (scope, key, value) => guard(async () => { try { await api("/v1/settings", { method: "PATCH", params: { character_id: S.char.id }, body: { [scope]: { [key]: value } } }); toast("Guardado"); } finally { renderTab(); } })();
  const slider = (scope, key, label, val, min = 0, max = 1, step = 0.05) => { const o = h("output", {}, (+val).toFixed(2)); return h("label", { class: "field" }, h("span", {}, label, o), h("input", { type: "range", min: String(min), max: String(max), step: String(step), value: String(val), oninput: (e) => (o.textContent = (+e.target.value).toFixed(2)), onchange: (e) => save(scope, key, +e.target.value) })); };
  const pick = (scope, key, label, val, opts) => h("label", { class: "field" }, label, h("select", { onchange: (e) => save(scope, key, opts.find((o) => String(o[0]) === e.target.value)[0]) }, ...opts.map(([x, t]) => h("option", { value: String(x), selected: x === val }, t))));
  const flag = (scope, key, label, val) => h("label", { class: "field" }, label, h("input", { type: "checkbox", checked: val, onchange: (e) => save(scope, key, e.target.checked) }));
  const field = (label, el) => h("label", { class: "field wide" }, label, el);
  const adult = v.eligibility.age_status === "adult_verified";
  return [
    h("h3", {}, `Cómo escribe ${S.char.name} contigo`),
    slider("character", "informality", "Informalidad", eff.informality), slider("character", "emoji", "Emojis", eff.emoji), slider("character", "humor", "Humor", eff.humor), slider("character", "initiative", "Iniciativa", eff.initiative),
    pick("character", "length", "Longitud", eff.length, [["short", "Corta"], ["medium", "Media"], ["long", "Larga"]]), pick("character", "max_bubbles", "Burbujas seguidas, máximo", eff.max_bubbles, [1, 2, 3, 4].map((x) => [x, String(x)])),
    field("Intereses extra, separados por comas", h("input", { value: c.extra_interests.join(", "), onchange: (e) => save("character", "extra_interests", e.target.value.split(",").map((x) => x.trim()).filter(Boolean)) })),
    field("Ambientación (280 caracteres)", h("textarea", { rows: "2", maxlength: "280", value: c.narrative_note, onchange: (e) => save("character", "narrative_note", e.target.value) })),
    flag("character", "blocked", `Bloquear a ${S.char.name}`, c.blocked),
    h("button", { class: "quiet", onclick: guard(async () => { await api("/v1/settings", { method: "PATCH", params: { character_id: S.char.id }, body: { character: { informality: null, emoji: null, humor: null, initiative: null, length: null, max_bubbles: null, extra_interests: [], narrative_note: "" } } }); toast("Personalidad original restaurada"); renderTab(); }) }, "Restaurar personalidad original"),
    h("h3", {}, "Ritmo"), pick("user", "pace", "Modo", u.pace, [["instant", "Instantáneo"], ["fast", "Rápido"], ["normal", "Normal"], ["realistic", "Realista (puede tardar horas)"]]), slider("user", "read_speed", "Velocidad de lectura", u.read_speed, 0.25, 4, 0.25), slider("user", "typing_speed", "Velocidad de escritura", u.typing_speed, 0.25, 4, 0.25),
    h("h3", {}, "Mensajes espontáneos"), flag("user", "initiative_enabled", "Permitir que me escriban", u.initiative_enabled), flag("user", "initiative_paused", "En pausa", u.initiative_paused), pick("user", "initiative_max_per_day", "Máximo por día", u.initiative_max_per_day, [0, 1, 2, 3, 4, 5, 6].map((x) => [x, String(x)])),
    h("div", { class: "field" }, "Horario silencioso", h("div", { class: "row" }, ...["start", "end"].map((k) => h("input", { type: "time", value: u.quiet_hours[k], "aria-label": k === "start" ? "Desde" : "Hasta", onchange: (e) => e.target.value && save("user", "quiet_hours", { ...u.quiet_hours, [k]: e.target.value }) })))),
    h("h3", {}, "Privacidad y romance"), flag("user", "memory_enabled", "Recordar lo que cuento", u.memory_enabled), flag("user", "memory_store_sensitive", "Recordar también temas de salud y creencias", u.memory_store_sensitive),
    adult ? flag("user", "romance_opt_in", "Permitir historias románticas", u.romance_opt_in) : h("p", { class: "hint" }, "Las historias románticas requieren una sesión con mayoría de edad verificada."),
    h("h3", {}, "Iniciativas programadas"),
    ini.length ? ini.slice(0, 12).map((i) => h("div", { class: "item" }, h("div", {}, i.brief), h("div", { class: "row" }, h("span", { class: "pill" }, { pending: "pendiente", queued: "en cola", sent: "enviada", skipped: "omitida", cancelled: "cancelada", expired: "caducó" }[i.status]), h("span", { class: "pill" }, fmtDate(i.due_at)), i.reason && h("small", {}, i.reason), i.status === "pending" && h("button", { class: "quiet", onclick: guard(async () => { await api(`/v1/initiatives/${i.id}`, { method: "DELETE" }); renderTab(); }) }, "Cancelar")))) : h("p", { class: "empty" }, "No hay ninguna."),
  ];
}

async function viewDiagnostics() {
  const d = await api("/v1/diagnostics");
  const NAME = { postgres: "PostgreSQL", redis: "Redis", worker: "Worker", model: "Modelo" }, P = { reply: "Respuestas", initiative: "Iniciativas", continuation: "Continuaciones", memory: "Memoria", summary: "Resúmenes" };
  return [
    h("h3", {}, "Servicios"), h("div", { class: "row" }, ...Object.entries(d.services).map(([k, s]) => h("span", { class: `pill ${s.ok ? "ok" : "bad"}` }, `${NAME[k]}: ${s.ok ? "funciona" : "no responde"}`))),
    d.models[0] && h("p", { class: "hint" }, `Modelo ${d.models[0].model} · prompt ${d.models[0].prompt} · reglas ${d.models[0].rules}`),
    h("h3", {}, "Inferencia, últimas 24 h"),
    Object.keys(d.generations).length ? h("table", {}, h("tr", {}, ...["", "n", "p50", "p95", "p99", "tok/s"].map((x, i) => h("th", { class: i ? "n" : "" }, x))), ...Object.entries(d.generations).map(([k, g]) => h("tr", {}, h("td", {}, P[k] || k), h("td", { class: "n" }, String(g.count)), ...g.inference_ms.map((x) => h("td", { class: "n" }, ms(x))), h("td", { class: "n" }, g.tokens_per_s?.toFixed(1) ?? "–")))) : h("p", { class: "empty" }, "Todavía no hay generaciones."),
    d.generations.reply && h("p", { class: "hint" }, `Primer token p50 ${ms(d.generations.reply.ttft_ms[0])} · contexto medio ${Math.round(d.generations.reply.prompt_tokens_avg)} tokens, ${Math.round(d.generations.reply.cached_tokens_avg)} en caché · búsqueda en memoria p95 ${ms(d.generations.reply.memory_ms[1])}`),
    h("h3", {}, "Resultados"), h("div", { class: "row" }, ...Object.entries(d.status).map(([k, n]) => h("span", { class: `pill ${k === "failed" ? "bad" : ""}` }, `${{ ok: "correctas", superseded: "descartadas", failed: "fallidas" }[k] || k}: ${n}`)), h("span", { class: "pill" }, `conversaciones activas: ${d.active_conversations}`)),
    h("h3", {}, "Cola de trabajos"), h("table", {}, ...d.jobs.map((j) => h("tr", {}, h("td", {}, j.kind), h("td", {}, { done: "hechos", pending: "pendientes", running: "en curso", failed: "fallidos", cancelled: "cancelados" }[j.status] || j.status), h("td", { class: "n" }, String(j.count))))),
    h("h3", {}, "Errores recientes"), d.recent_errors.length ? d.recent_errors.map((e) => h("div", { class: "item" }, h("div", {}, e.error), h("small", {}, `${e.kind}${e.at ? ` · ${fmtDate(e.at)}` : ""}`))) : h("p", { class: "empty" }, "Ninguno."),
    h("button", { class: "quiet", onclick: renderTab }, "Actualizar"),
  ];
}

/* ---------- arranque ---------- */
setInterval(() => { if (S.token && S.char && !document.hidden) refreshPresence(); }, 60000);
const saved = JSON.parse(sessionStorage.getItem("fame") || "null");
if (saved) { S.token = saved.token; S.user = saved.user; start().catch(() => logout()); } else $("login").hidden = false;
