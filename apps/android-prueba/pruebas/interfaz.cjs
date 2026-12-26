// La interfaz completa en un navegador con tamaño de celular y el servidor REAL. Uso: node interfaz.cjs URL apk|web carpeta
const { chromium } = require("playwright");
const URL_ = process.argv[2], NATIVE = process.argv[3] === "apk", out = process.argv[4] || ".", path = require("path");
const ok = (c, m) => { if (!c) throw new Error("FALLO: " + m); console.log("ok  " + m); };
(async () => {
  const b = await chromium.launch(), p = await b.newPage({ viewport: { width: 393, height: 780 }, deviceScaleFactor: 2 });
  const errors = []; p.on("pageerror", (e) => errors.push(String(e))); p.on("console", (m) => m.type() === "error" && errors.push(m.text()));
  let fail = false;
  await p.route("**/v1/responder", (r) => (fail ? r.fulfill({ status: 502, contentType: "text/html", body: "<h1>Bad gateway</h1>" }) : r.continue()));
  const GH = "https://raw.githubusercontent.com/nfruti8-ops/fame-ai-engine/conexion/conexion.json**"; let github = "apagado";
  if (NATIVE) {
    await p.addInitScript(() => { window.Nativo = { teclado() { window.teclados = (window.teclados || 0) + 1; } }; });
    await p.route(GH, async (r) => (github === "apagado" ? r.fulfill({ status: 404, body: "" }) : r.fulfill({ headers: { "Access-Control-Allow-Origin": "*" }, json: { ...(await (await fetch(URL_ + "/conexion.json")).json()), url: github } })));
  }
  await p.goto(NATIVE ? "file://" + path.resolve(__dirname, "../www/index.html") : URL_);
  const reg = p.getByText("Registrarme", { exact: true }); await p.screenshot({ path: out + "/apk-registro.png" });
  ok(await reg.isDisabled(), "sin datos no deja registrarse"); await p.getByPlaceholder("Tu nombre").fill("Leo"); ok(await reg.isDisabled(), "sin confirmar 18 años tampoco");
  await p.getByRole("checkbox").check(); await reg.click();
  await p.getByText("¿Con quién quieres hablar?").waitFor();
  ok(await p.locator(".persona").count() === 6, "seis personajes"); await p.screenshot({ path: out + "/apk-lista.png" });
  if (NATIVE) {
    await p.getByText("Emma, 23").click(); await p.getByText("están descansando").waitFor(); ok(true, "servidor apagado: aviso sencillo"); await p.getByLabel("Volver").click();
    github = "https://malo.example"; await p.getByText("Emma, 23").click(); await p.getByText("están descansando").waitFor(); ok(true, "una dirección ajena no se acepta"); await p.getByLabel("Volver").click();
    github = URL_;
  }
  ok(!/servidor|clave|llave|https?:|API|modelo/i.test(await p.locator("body").innerText()), "nada técnico a la vista");
  await p.getByText("Lía, 22").click();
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
  await p.reload(); await p.getByText("¿Con quién").waitFor();
  await p.getByText("Lía, 22").click(); ok(await p.locator(".b.user").count() === 4, "el chat sigue ahí al reabrir");
  ok(await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth), "sin desbordes"); if (NATIVE) { await p.getByPlaceholder("Escríbele a").click(); ok(await p.evaluate(() => window.teclados > 0), "tocar el campo pide el teclado"); }
  ok(!errors.filter((e) => !/40[014]|50[23]/.test(e)).length, "sin errores " + errors.join());
  await b.close();
})().catch((e) => { console.error(e.message); process.exit(1); });
