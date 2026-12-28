// La ventana de ORIGEN. La pantalla no tiene acceso a nada de la computadora: solo puede pedir lo que está en `acciones` (nucleo/app.cjs).
"use strict";
const { app, BrowserWindow, ipcMain, shell, clipboard, Notification, safeStorage, session, nativeTheme, Menu, dialog } = require("electron"), path = require("path");
if (process.env.ORIGEN_CASA) app.setPath("userData", process.env.ORIGEN_CASA); // para las pruebas
const ID = "mx.fame.origen"; app.setName("ORIGEN"); if (process.platform === "win32") app.setAppUserModelId(ID);
const { App } = require("./nucleo/app.cjs"), { crear: buscador } = require("./nucleo/investigar.cjs"), { correr } = require("./programas.cjs"), HOJA = path.join(__dirname, "www", "index.html");
let w = null, o = null;

const sistema = {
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
    ipcMain.handle("pide", (e, que, dato) => (e.senderFrame?.url.startsWith("file:") && e.sender === w?.webContents ? o.pide(String(que), dato) : { error: "No." })); ventana(); o.empezar();
  });
  app.on("window-all-closed", () => { o?.cerrar(); app.quit(); });
}
