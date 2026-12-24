// La interfaz completa en un navegador con tamaño de celular y el servidor REAL. Uso: node interfaz.cjs URL CODIGO apk|web carpeta
const { chromium } = require("playwright");
const URL_ = process.argv[2], CODE = process.argv[3], NATIVE = process.argv[4] === "apk", out = process.argv[5] || ".", path = require("path");
const ok = (c, m) => { if (!c) throw new Error("FALLO: " + m); console.log("ok  " + m); };
(async () => {
  const b = await chromium.launch(), p = await b.newPage({ viewport: { width: 393, height: 780 }, deviceScaleFactor: 2 });
  const errors = []; p.on("pageerror", (e) => errors.push(String(e))); p.on("console", (m) => m.type() === "error" && errors.push(m.text()));
  let fail = false;
  await p.route("**/v1/responder", (r) => (fail ? r.fulfill({ status: 502, contentType: "application/json", body: '{"error":"el modelo no pudo contestar"}' }) : r.continue()));
  if (NATIVE) await p.addInitScript((t) => { window.Nativo = { teclado() { window.teclados = (window.teclados || 0) + 1; }, pegar: () => t }; }, URL_ + "/#" + CODE);
  await p.goto(NATIVE ? "file://" + path.resolve(__dirname, "../www/index.html") : URL_ + "/#" + CODE);
  ok(await p.getByText("Continuar").isDisabled(), "sin confirmar 18 años no avanza");
  await p.getByPlaceholder("Cómo te llamas").fill("Leo"); await p.getByRole("checkbox").check(); await p.getByText("Continuar").click();
  if (NATIVE) {
    await p.locator("input").fill("https://algo.run.app"); await p.getByText("Conectar", { exact: true }).click(); ok(await p.getByText("no está completa").isVisible(), "línea incompleta explicada");
    await p.locator("input").fill(URL_ + "/#" + "x".repeat(30)); await p.getByText("Conectar", { exact: true }).click(); await p.getByText("El código no es correcto").waitFor(); ok(true, "código falso explicado");
    await p.screenshot({ path: out + "/apk-conectar.png" }); await p.getByText("Pegar", { exact: true }).click(); await p.getByText("Conectar", { exact: true }).click();
  } else ok(!p.url().includes("#"), "el código no queda en la barra del navegador");
  await p.getByText("¿Con quién quieres hablar?").waitFor();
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
  await p.reload(); await p.getByText("¿Con quién").waitFor();
  await p.getByText("Mía, 22").click(); ok(await p.locator(".b.user").count() === 4, "el chat sigue ahí al reabrir");
  ok(await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth), "sin desbordes"); if (NATIVE) { await p.getByPlaceholder("Escríbele a").click(); ok(await p.evaluate(() => window.teclados > 0), "tocar el campo pide el teclado"); }
  ok(!errors.filter((e) => !/40[01]|50[23]/.test(e)).length, "sin errores " + errors.join());
  await b.close();
})().catch((e) => { console.error(e.message); process.exit(1); });
