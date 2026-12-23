// Mueve TODOS los controles del Studio y comprueba que el servidor los guardó. No necesita el modelo.  node scripts/studio_controls.cjs [url]
const { chromium } = require("playwright");
const [url = "http://127.0.0.1:8000/studio/"] = process.argv.slice(2);
const assert = (c, m) => { if (!c) throw new Error("FALLO: " + m); console.log("ok  " + m); };
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 1360, height: 860 } });
  p.setDefaultTimeout(8000);
  const errors = [];
  p.on("console", (m) => m.type() === "error" && errors.push(m.text()));
  p.on("pageerror", (e) => errors.push(String(e)));
  const enter = async (name, age) => {
    await p.goto(url);
    await p.fill("[name=username]", name);
    await p.fill("[name=display_name]", "<img src=x onerror=window.__xss=1>");
    await p.selectOption("[name=age_status]", age);
    await p.click("#login-form .primary");
    await p.waitForSelector("#link[data-state=on]");
  };
  const tab = async (t) => { await p.click(`#tabs button:has-text('${t}')`); await p.waitForSelector("#view > *"); };
  const read = () => p.$$eval("#view input, #view select, #view textarea", (els) => els.map((e) => [e.closest("label")?.childNodes[0]?.textContent || e.getAttribute("aria-label"), e.type === "checkbox" ? e.checked : e.value]));
  await enter("ctl-" + Date.now(), "adult_verified");
  assert(await p.evaluate(() => { const t = [...document.querySelectorAll("#tabs button")].at(-1), q = t.parentElement.getBoundingClientRect(); return t.getBoundingClientRect().right <= q.right + 1; }), "todas las pestañas caben");

  await tab("Ajustes");
  await p.waitForSelector("#view input[type=range]");
  const n = (await read()).length;
  const want = [];
  for (let i = 0; i < n; i++) {
    const done = p.waitForResponse((r) => r.url().includes("/v1/settings") && r.request().method() === "PATCH");
    const w = await p.$$eval("#view input, #view select, #view textarea", (els, i) => {
      const e = els[i];
      if (e.type === "checkbox") { if (/Bloquear/.test(e.closest("label").textContent)) return null; e.click(); return e.checked; }
      if (e.type === "range") e.value = String(+e.value > (+e.min + +e.max) / 2 ? +e.min + +e.step : +e.max - +e.step);
      else if (e.tagName === "SELECT") e.selectedIndex = (e.selectedIndex + 1) % e.options.length;
      else if (e.type === "time") e.value = e.value === "22:15" ? "07:45" : "22:15";
      else e.value = "ajedrez";
      e.dispatchEvent(new Event("change", { bubbles: true }));
      return e.value;
    }, i);
    if (w === null) { done.catch(() => {}); want.push(null); continue; }
    const r = await done;
    if (r.status() !== 200) throw new Error(`FALLO: control ${i} -> ${r.status()} ${await r.text()}`);
    want.push(w);
    await p.waitForResponse((r) => r.url().includes("/v1/initiatives"));
    await p.waitForTimeout(60);
  }
  await p.reload();
  await p.waitForSelector("#link[data-state=on]");
  await tab("Ajustes");
  await p.waitForSelector("#view input[type=range]");
  const got = await read();
  got.forEach(([label, v], i) => { if (want[i] !== null) assert(String(v) === String(want[i]), `persiste: ${label} = ${v}`); });
  await p.click("button:has-text('Restaurar personalidad original')");
  await p.waitForSelector(".toast.on:has-text('restaurada')");
  await p.waitForFunction(() => { const t = document.querySelector("#view textarea"); return t && t.value === ""; });
  assert((await read())[6][1] === "" && (await read())[0][1] !== String(want[0]), "restaurar personalidad");

  await tab("Vida");
  await p.waitForSelector("button:has-text('+1 h')");
  const hour = () => p.locator("#view .hint").first().innerText();
  const h0 = await hour();
  await p.click("button:has-text('+1 h')");
  await p.waitForFunction((t) => document.querySelector("#view .hint")?.innerText !== t, h0);
  assert((await hour()) !== h0, "el reloj narrativo avanza");

  await p.fill("#text", "<img src=x onerror=window.__xss=1><b>hola</b>");
  await p.press("#text", "Enter");
  await p.waitForSelector(".msg.user");
  assert((await p.locator(".msg.user").last().innerText()).includes("<b>hola</b>"), "el HTML se muestra como texto");
  assert((await p.evaluate(() => window.__xss)) === undefined && (await p.locator("#app img[src=x], .msg img").count()) === 0, "sin XSS en mensaje ni nombre");
  await p.click("#remove");
  await p.click("#confirm button[value=no]");
  assert((await p.locator(".msg.user").count()) === 1, "cancelar un borrado no borra");
  await p.click("#remove");
  await p.click("#confirm-yes");
  await p.waitForFunction(() => !document.querySelector(".msg"));
  assert(true, "borrar chat");
  await p.click("#logout");
  await p.waitForSelector("#login-form", { state: "visible" });
  await p.reload();
  assert(await p.locator("#login-form").isVisible(), "cerrar sesión invalida la sesión");
  assert(errors.length === 0, "sin errores de consola " + errors.join(" | "));
  await b.close();
})().catch((e) => { console.error(e.message); process.exit(1); });
