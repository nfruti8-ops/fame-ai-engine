// Prueba un programa de JavaScript encerrado: en una ventana oculta, sin internet, sin archivos y sin nada de la app. A los pocos segundos se cierra pase lo que pase.
"use strict";
const { BrowserWindow, session } = require("electron"), SEGUNDOS = 5, TOPE = 4000;
let n = 0;
/** Lo que imprimió. Si falló, el último renglón dice el error. */
async function correr(codigo) {
  const s = session.fromPartition("programa-" + ++n, { cache: false }); s.webRequest.onBeforeRequest((d, si) => si({ cancel: !/^(data|blob):/.test(d.url) })); s.setPermissionRequestHandler((_, __, si) => si(false)); s.setPermissionCheckHandler(() => false);
  const w = new BrowserWindow({ show: false, width: 200, height: 200, webPreferences: { session: s, sandbox: true, contextIsolation: true, nodeIntegration: false, javascript: true, webgl: false, backgroundThrottling: false } }); w.webContents.setWindowOpenHandler(() => ({ action: "deny" })); w.webContents.on("will-navigate", (e) => e.preventDefault());
  const dentro = `(() => { const l = []; let n = 0; const T = ${TOPE}, dice = (x) => { if (typeof x === "string") return x; try { const j = JSON.stringify(x); return j === undefined ? String(x) : j; } catch { return String(x); } }, pon = (...a) => { const t = a.map(dice).join(" "); n += t.length; if (n < T) l.push(t); else if (l.at(-1) !== "…") l.push("…"); };
    for (const k of ["log", "info", "warn", "error", "debug", "table"]) console[k] = pon; for (const k of ["fetch", "XMLHttpRequest", "WebSocket", "EventSource", "importScripts", "indexedDB", "caches", "Worker"]) try { self[k] = undefined; } catch {}
    const fin = (e) => self.postMessage([...l, ...(e ? [(e.name || "Error") + ": " + (e.message || e)] : [])].join("\\n")); self.onunhandledrejection = (e) => { e.preventDefault(); fin(e.reason || "Error"); }; self.onerror = (m) => { fin({ name: String(m).split(":")[0].replace("Uncaught ", ""), message: String(m).split(":").slice(1).join(":").trim() }); return true; };
    self.onmessage = async (m) => { try { await (0, eval)("(async () => {" + m.data + "\\n})()"); await new Promise((r) => setTimeout(r, 0)); fin(); } catch (e) { fin(e); } }; })();`;
  let reloj; const tarde = new Promise((f) => (reloj = setTimeout(() => f(`Error: no terminó en ${SEGUNDOS} segundos`), SEGUNDOS * 1000 + 1500)));
  try {
    await w.loadURL("data:text/html;charset=utf-8," + encodeURIComponent(`<meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'unsafe-eval' 'unsafe-inline' blob:; worker-src blob:"><title>x</title>`));
    const r = await Promise.race([tarde, w.webContents.executeJavaScript(`new Promise((f) => { const w = new Worker(URL.createObjectURL(new Blob([${JSON.stringify(dentro)}]))), t = setTimeout(() => { w.terminate(); f("Error: no terminó en ${SEGUNDOS} segundos"); }, ${SEGUNDOS * 1000}); w.onmessage = (e) => { clearTimeout(t); w.terminate(); f(String(e.data)); }; w.onerror = (e) => { clearTimeout(t); f("SyntaxError: " + (e.message || "no se pudo leer")); }; w.postMessage(${JSON.stringify(String(codigo)).replace(/[\u2028\u2029]/g, "")}); })`)]);
    return r.trim() || "(no imprimió nada)";
  } catch (e) { return "Error: " + e.message; } finally { clearTimeout(reloj); if (!w.isDestroyed()) w.destroy(); }
}
module.exports = { correr };
