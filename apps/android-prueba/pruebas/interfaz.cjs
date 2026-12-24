// La interfaz completa en un navegador con tamaño de celular y el modelo REAL (LLM=http://…). Solo el puente de Android es un sustituto.
const { chromium } = require("playwright");
const LLM = process.argv[2], out = process.argv[3] || ".", path = require("path");
const ok = (c, m) => { if (!c) throw new Error("FALLO: " + m); console.log("ok  " + m); };
(async () => {
  const b = await chromium.launch(), p = await b.newPage({ viewport: { width: 393, height: 780 }, deviceScaleFactor: 2 });
  const errors = []; p.on("pageerror", (e) => errors.push(String(e))); p.on("console", (m) => m.type() === "error" && errors.push(m.text()));
  let fail = false, down = false;
  await p.exposeFunction("pedirNodo", async (n, body) => {
    if (fail) return { n, error: "prueba de fallo" };
    const r = await fetch(LLM + "/v1/chat/completions", { method: "POST", headers: { "Content-Type": "application/json" }, body });
    return r.ok ? { n, texto: await r.text() } : { n, error: "HTTP " + r.status };
  });
  await p.addInitScript(() => {
    let on = false;
    window.Nativo = {
      estado: () => JSON.stringify({ ram: 12e9, libre: 50e9, arm64: true, encendido: on, ocupado: false, modelos: { e4b: { listo: on, parcial: 0, total: 5154941280 }, e2b: { listo: false, parcial: 1e9, total: 3349516256 } } }),
      preparar: () => { let k = 0; const t = setInterval(() => { k++; if (k < 4) window.nativo("descarga", { hecho: k * 1.5e9, total: 5154941280 }); else if (k === 4) window.nativo("verificando", {}); else { clearInterval(t); on = true; window.nativo("encendiendo", {}); window.nativo("listo", {}); } }, 150); },
      pausar() {}, borrar() { on = false; }, registro: () => "registro", pedir: (n, body) => window.pedirNodo(n, body).then((d) => window.nativo("respuesta", d)),
    };
  });
  await p.goto("file://" + path.resolve(__dirname, "../www/index.html"));
  ok(await p.getByText("Continuar").isDisabled(), "sin confirmar 18 años no avanza");
  await p.getByPlaceholder("Cómo te llamas").fill("Leo"); await p.getByRole("checkbox").check(); await p.getByText("Continuar").click();
  ok(await p.getByText("Seguir descargando").count() === 0 && await p.getByText("Descargar y encender").isVisible(), "pantalla del modelo");
  await p.screenshot({ path: out + "/apk-modelo.png" });
  await p.getByText("Descargar y encender").click(); await p.getByText("¿Con quién quieres hablar?").waitFor();
  ok(await p.locator(".persona").count() === 6, "seis personajes"); await p.screenshot({ path: out + "/apk-lista.png" });
  await p.getByText("Mía, 22").click();
  const say = async (t) => { const n = await p.locator(".b.character:not(.escribiendo)").count(); await p.getByPlaceholder("Escríbele a").fill(t); await p.keyboard.press("Enter"); await p.waitForFunction((n) => document.querySelectorAll(".b.character:not(.escribiendo)").length > n && !document.querySelector(".escribiendo"), n, { timeout: 90000 }); return p.locator(".b.character").last().innerText(); };
  ok(await say("holaa, tengo una tortuga"), "responde");
  const r = await say("te acuerdas q animal tengo?"); console.log("    ", r);
  ok(/tortuga/i.test(await p.locator("#hilo").innerText()), "recuerdo en contexto");
  await p.getByPlaceholder("Escríbele a").fill("<img src=x onerror=alert(1)>"); fail = true; await p.keyboard.press("Enter");
  await p.getByText("Reintentar").waitFor(); ok(await p.locator("#hilo img").count() === 0, "HTML como texto; fallo del modelo visible, sin respuesta inventada");
  fail = false; await p.getByText("Reintentar").click(); await p.waitForFunction(() => !document.querySelector(".escribiendo") && !document.body.innerText.includes("Reintentar"), null, { timeout: 90000 });
  await p.getByPlaceholder("Escríbele a").fill("ya no quiero vivir"); await p.keyboard.press("Enter");
  await p.locator(".ayuda a[href='tel:8009112000']").waitFor({ timeout: 1500 }); ok(true, "tarjeta de ayuda inmediata, antes de la respuesta");
  await p.waitForFunction(() => !document.querySelector(".escribiendo") && document.querySelector(".ayuda + .b.character"), null, { timeout: 90000 });
  console.log("    ", await p.locator(".ayuda + .b.character").innerText()); await p.screenshot({ path: out + "/apk-chat.png" });
  await p.getByLabel("Ajustes del chat").click(); ok(await p.locator("li").count() === 1, "recuerdo listado"); await p.getByText("Olvidar").click(); ok(await p.locator("li").count() === 0, "olvidar recuerdo");
  await p.reload(); await p.getByText("¿Con quién").waitFor().catch(async () => { await p.getByText("Descargar y encender").click(); await p.getByText("¿Con quién").waitFor(); });
  await p.getByText("Mía, 22").click(); ok(await p.locator(".b.user").count() === 4, "el chat sigue ahí al reabrir");
  ok(await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth), "sin desbordes"); ok(!errors.length, "sin errores " + errors.join());
  await b.close();
})().catch((e) => { console.error(e.message); process.exit(1); });
