// La ventana de ORIGEN. La pantalla no tiene acceso a nada de la computadora: solo puede pedir lo que está en `acciones` (nucleo/app.cjs).
"use strict";
const { app, BrowserWindow, desktopCapturer, screen, utilityProcess, ipcMain, shell, clipboard, Notification, safeStorage, session, nativeTheme, Menu, dialog } = require("electron"), path = require("path");
if (process.env.ORIGEN_CASA) app.setPath("userData", process.env.ORIGEN_CASA); // para las pruebas
const ID = "mx.fame.origen"; app.setName("ORIGEN"); if (process.platform === "win32") app.setAppUserModelId(ID);
const { App } = require("./nucleo/app.cjs"), { crear: buscador } = require("./nucleo/investigar.cjs"), { correr } = require("./programas.cjs"), HOJA = path.join(__dirname, "www", "index.html");
let w = null, o = null;

/** El oído: un proceso aparte que se abre al hablar y se cierra solo a los diez minutos de no usarse, para devolver la memoria. */
const CARPETA = process.env.ORIGEN_OIDO || path.join(process.resourcesPath, "oido"), oido = {
  p: null, listo: null, alOir: null, reloj: null, hay: () => require("fs").existsSync(path.join(CARPETA, "modelos", "encoder.onnx")),
  abre(f) {
    clearTimeout(this.reloj); this.alOir = f; if (this.p) this.p.postMessage({ olvida: true });
    else { const p = (this.p = utilityProcess.fork(path.join(__dirname, "oido.cjs"), [], { serviceName: "ORIGEN oído" })); this.listo = new Promise((si, no) => { p.on("message", (x) => { if (x.listo) si(); else if (x.falla) no(new Error("El oído no pudo abrir en esta computadora.")), this.alOir?.({ falla: "El oído se detuvo. Vuelve a intentar." }); else this.alOir?.(x); }); p.on("exit", () => { no(new Error("El oído no pudo abrir en esta computadora.")); if (this.p === p) { this.p = null; this.alOir?.({ falla: "El oído se cerró. Vuelve a intentar." }); } }); }); this.listo.catch(() => {}); p.postMessage({ carpeta: CARPETA }); }
    return this.listo;
  },
  pon(m) { if (this.alOir) this.p?.postMessage(m); }, termina() { this.p?.postMessage({ termina: true }); }, cierra() { const f = this.alOir; setTimeout(() => { if (this.alOir === f) this.alOir = null; }, 400); clearTimeout(this.reloj); this.reloj = setTimeout(() => this.mata(), 600000); }, mata() { const p = this.p; this.p = null; this.alOir = null; p?.kill(); },
};
const PANTALLA = (id) => id.startsWith("screen:"), espera = (ms) => new Promise((f) => setTimeout(f, ms)), falla = (t) => Object.assign(new Error(t), { codigo: 409 });
/** La imagen en JPEG, completa y sin pasarse de lo que cabe en una petición. En dos mitades tardaba el doble y perdía los encabezados de las tablas. */
const jpeg = (img) => { for (let c = 88; ; c -= 12) { const j = img.toJPEG(c); if (j.length * 1.34 < 390000 || c < 30) return j.toString("base64"); } };
const sistema = {
  /** Lo que se puede enseñar ahora: las pantallas y las ventanas abiertas, menos esta. */
  async fuentes() {
    const de = (t) => desktopCapturer.getSources({ types: [t], thumbnailSize: { width: 400, height: 250 } }).catch(() => []), l = [...(await de("screen")), ...(await de("window"))], yo = w?.getMediaSourceId().split(":")[1], n = l.filter((s) => PANTALLA(s.id)).length; let k = 0;
    return l.filter((s) => !s.thumbnail.isEmpty() && (PANTALLA(s.id) || (s.name && s.id.split(":")[1] !== yo))).slice(0, 25).map((s) => ({ id: s.id, nombre: PANTALLA(s.id) ? (n > 1 ? `Pantalla ${++k}` : "Toda la pantalla") : s.name.slice(0, 120), pantalla: PANTALLA(s.id), foto: s.thumbnail.toDataURL() }));
  },
  /** Una sola imagen, en el momento. Al enseñar la pantalla completa, esta ventana se hace invisible para la captura: se ve lo que hay detrás. */
  async captura(id) {
    const d = screen.getAllDisplays().reduce((x, y) => (y.size.width * y.scaleFactor > x.size.width * x.scaleFactor ? y : x)), a = Math.min(1920, Math.round(d.size.width * d.scaleFactor)), tapa = PANTALLA(id) && process.platform === "win32" && w; if (tapa) { w.setContentProtection(true); await espera(120); }
    try { const s = (await desktopCapturer.getSources({ types: [PANTALLA(id) ? "screen" : "window"], thumbnailSize: { width: a, height: Math.round((a * d.size.height) / d.size.width) } })).find((x) => x.id === id); if (!s) throw falla("Esa ventana ya se cerró. Escoge otra."); if (s.thumbnail.isEmpty()) throw falla("Esa ventana está minimizada. Ábrela y vuelve a intentar."); return [jpeg(s.thumbnail)]; }
    finally { if (tapa) w?.setContentProtection(false); }
  },
  oido,
  cifra(t) { if (!safeStorage.isEncryptionAvailable()) throw Object.assign(new Error("Esta computadora no deja guardar la llave de forma segura."), { codigo: 500 }); return safeStorage.encryptString(t).toString("base64"); }, descifra: (t) => safeStorage.decryptString(Buffer.from(t, "base64")),
  async abrir(f) { const e = await shell.openPath(f); if (e) throw Object.assign(new Error("Windows no pudo abrirlo."), { codigo: 500 }); }, mostrar: (f) => shell.showItemInFolder(f), enlace: (u) => shell.openExternal(u), copiar: (t) => clipboard.writeText(t), correr, equipo: () => require("os").hostname(),
  /** La persona escoge los archivos; nadie más. */
  async escoger() { const r = await dialog.showOpenDialog(w, { title: "Agregar archivos", properties: ["openFile", "multiSelections"] }); return r.canceled ? [] : r.filePaths; },
  /** Si la ventana está a la vista no hace falta avisar, salvo un recordatorio. */
  avisar(titulo, cuerpo, siempre) { if (!siempre && w?.isFocused()) return; if (!Notification.isSupported()) return; const n = new Notification({ title: titulo, body: cuerpo }); n.on("click", () => { if (w) { if (w.isMinimized()) w.restore(); w.show(); w.focus(); } }); n.show(); },
};
function ventana() {
  const p = o.almacen.leer("ventana") || {}; w = new BrowserWindow({ width: p.width || 1240, height: p.height || 800, ...(Number.isInteger(p.x) ? { x: p.x, y: p.y } : {}), minWidth: 380, minHeight: 480, show: false, title: "ORIGEN", autoHideMenuBar: true, backgroundColor: nativeTheme.shouldUseDarkColors ? "#000000" : "#ffffff", icon: path.join(__dirname, "www", "icono.png"), webPreferences: { preload: path.join(__dirname, "preload.cjs"), contextIsolation: true, sandbox: true, nodeIntegration: false, spellcheck: false } });
  w.once("ready-to-show", () => w.show()); w.on("close", () => o.almacen.guardar("ventana", w.getNormalBounds())); w.on("closed", () => (w = null)); w.webContents.setWindowOpenHandler(() => ({ action: "deny" })); w.webContents.on("will-navigate", (e) => e.preventDefault()); w.loadFile(HOJA);
}
if (!app.requestSingleInstanceLock()) app.quit();
else {
  app.on("second-instance", () => { if (w) { if (w.isMinimized()) w.restore(); w.focus(); } });
  app.whenReady().then(() => {
    if (process.env.ORIGEN_CASA && process.platform === "linux") safeStorage.setUsePlainTextEncryption(true); // en las pruebas no hay llavero; en Windows siempre se cifra con la cuenta
    Menu.setApplicationMenu(null); const nuestra = (c) => !!w && c === w.webContents, puede = (que, tipos) => (que === "media" ? tipos.length > 0 && tipos.every((t) => (t === "video" ? o.ajustes.camara : t === "audio" ? o.ajustes.microfono : o.ajustes.camara || o.ajustes.microfono)) : que === "speaker-selection");
    session.defaultSession.setPermissionRequestHandler((c, que, si, d) => si(nuestra(c) && puede(que, d.mediaTypes || []))); session.defaultSession.setPermissionCheckHandler((c, que, _, d) => nuestra(c) && puede(que, [d.mediaType || "unknown"])); // cámara y micrófono: solo si están prendidos en Ajustes
    o = new App({ casa: app.getPath("userData"), documentos: process.env.ORIGEN_DOCUMENTOS || app.getPath("documents"), sistema, red: buscador(), version: app.getVersion(), aviso: process.env.ORIGEN_CONEXION || require("./package.json").conexion });
    if (process.platform === "win32") { const l = path.join(app.getPath("appData"), "Microsoft/Windows/Start Menu/Programs/ORIGEN.lnk"); try { if (require("fs").existsSync(l)) shell.writeShortcutLink(l, "update", { target: process.execPath, appUserModelId: ID }); } catch { /* sin esto solo faltan los avisos de Windows */ } }
    let junto = null; const manda = () => { const x = junto; junto = null; if (w && !w.isDestroyed()) w.webContents.send("estado", x); };
    o.on("estado", (x) => { if (junto) Object.assign(junto, x); else { junto = { ...x }; setTimeout(manda, 33); } }); // a lo más 30 veces por segundo
    o.on("voz", (x) => { if (w && !w.isDestroyed()) w.webContents.send("voz", x); });
    o.on("dictado", (x) => { if (w && !w.isDestroyed()) w.webContents.send("dictado", x); }); ipcMain.on("oye", (e, m) => { if (e.sender === w?.webContents && e.senderFrame?.url.startsWith("file:") && m instanceof Float32Array && m.length <= 8000 && (o.viva.prendida || o.dicta)) oido.pon(m); });
    ipcMain.handle("pide", (e, que, dato) => (e.senderFrame?.url.startsWith("file:") && e.sender === w?.webContents ? o.pide(String(que), dato) : { error: "No." })); ventana(); o.empezar();
  });
  app.on("window-all-closed", () => { o?.cerrar(); oido.mata(); app.quit(); });
}
