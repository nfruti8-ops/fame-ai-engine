// Cámara, micrófono y bocinas de esta computadora. Nada se prende solo: la cámara y el micrófono abren cuando la persona los prueba o toma una foto, y se cierran al terminar.
"use strict";
const Aparatos = (() => {
  const enUso = { camara: false, microfono: false, voz: false }; let ctx = null, gana = null, mira = null, hasta = 0, vozDe = 0, suenan = new Set(), alUsar = () => {}, alSecar = () => {};
  const usa = (que, si) => { if (enUso[que] !== si) { enUso[que] = si; alUsar(); } };
  const FALLA = { NotAllowedError: "Windows no dio permiso. Revisa Configuración, Privacidad y seguridad.", NotFoundError: "No se encontró ninguno conectado.", NotReadableError: "Lo está usando otro programa. Ciérralo e intenta otra vez.", OverconstrainedError: "El que tenías elegido ya no está conectado. Escoge otro." };
  const razon = (e) => FALLA[e.name] || "No se pudo abrir. Revisa que esté bien conectado.";
  async function lista() { const l = await navigator.mediaDevices.enumerateDevices(), de = (k, n) => l.filter((d) => d.kind === k && d.deviceId && d.deviceId !== "communications").map((d, i) => ({ id: d.deviceId === "default" ? "" : d.deviceId, nombre: d.deviceId === "default" ? "Automático" : d.label || `${n} ${i + 1}` })); return { camaras: de("videoinput", "Cámara"), microfonos: de("audioinput", "Micrófono"), bocinas: de("audiooutput", "Bocina") }; }
  /** Abre uno y avisa que está en uso. `cierra` siempre lo apaga, pase lo que pase con la ventana. */
  async function abre(que, id) {
    const s = await navigator.mediaDevices.getUserMedia(que === "camara" ? { video: { ...(id ? { deviceId: { exact: id } } : {}), width: { ideal: 1280 }, height: { ideal: 720 } } } : { audio: { ...(id ? { deviceId: { exact: id } } : {}), echoCancellation: true, noiseSuppression: true } });
    usa(que, true); const cierra = () => { document.removeEventListener("visibilitychange", mira); for (const t of s.getTracks()) t.stop(); usa(que, false); }, mira = () => { if (document.hidden) { cierra(); s.alCerrar?.(); } }; document.addEventListener("visibilitychange", mira); for (const t of s.getTracks()) t.onended = () => { cierra(); s.alCerrar?.(); }; return { s, cierra };
  }
  // ---- bocinas
  async function salida(id = "", volumen = 1) { ctx ||= new AudioContext({ sampleRate: 24000 }); if (!gana) { gana = ctx.createGain(); gana.connect(ctx.destination); mira = ctx.createAnalyser(); mira.fftSize = 512; gana.connect(mira); } gana.gain.value = volumen; if (ctx.sinkId !== id) await ctx.setSinkId(id).catch(() => ctx.setSinkId("")); if (ctx.state === "suspended") await ctx.resume(); return ctx; }
  function suena(b, cuando) { const n = ctx.createBufferSource(); n.buffer = b; n.connect(gana); suenan.add(n); n.onended = () => { suenan.delete(n); if (suenan.size) return; if (vozDe < 0) usa("voz", false); alSecar(); }; n.start(cuando); return cuando + b.duration; }
  /** Qué tan fuerte suena ahora mismo, de 0 a 1. */
  const pulso = new Float32Array(512); function nivel() { if (!mira || !suenan.size) return 0; mira.getFloatTimeDomainData(pulso); return Math.sqrt(pulso.reduce((n, x) => n + x * x, 0) / 512); }
  function callar() { for (const n of suenan) { n.onended = null; try { n.stop(); } catch { /* no había empezado */ } } suenan.clear(); hasta = 0; vozDe = 0; usa("voz", false); }
  /** Pedazos de voz: 16 bits, 24 kHz. Se ponen uno tras otro sin huecos. */
  let fila = Promise.resolve();
  function oye(x, a) {
    if (x.calla) return callar(); if (x.baja !== undefined) { if (gana) gana.gain.setTargetAtTime(a.volumen * (x.baja ? 0.25 : 1), ctx.currentTime, 0.04); return; } if (x.empieza) { callar(); vozDe = x.id; usa("voz", true); fila = salida(a.deBocina, a.volumen); return; }
    fila = fila.then(() => {
      if (x.fin) { if (vozDe === x.id) { vozDe = -1; if (!suenan.size) { usa("voz", false); alSecar(); } } return; } if (vozDe !== x.id) return;
      const c = Uint8Array.from(atob(x.pcm), (l) => l.charCodeAt(0)), v = new DataView(c.buffer), n = c.length >> 1, b = ctx.createBuffer(1, n, 24000), d = b.getChannelData(0); for (let i = 0; i < n; i++) d[i] = v.getInt16(i * 2, true) / 32768; hasta = suena(b, Math.max(hasta, ctx.currentTime + 0.12));
    }).catch(() => callar());
  }
  /** Tres notas cortas hechas aquí mismo: prueba la bocina sin depender del servidor. */
  async function tono(a) { await salida(a.deBocina, a.volumen); [523, 659, 784].forEach((h, i) => { const b = ctx.createBuffer(1, 6000, 24000), d = b.getChannelData(0); for (let k = 0; k < 6000; k++) d[k] = Math.sin(2 * Math.PI * h * k / 24000) * 0.3 * Math.min(1, k / 300, (6000 - k) / 2400); suena(b, ctx.currentTime + 0.05 + i * 0.2); }); }
  /** Una foto en JPEG que quepa en una petición. */
  async function foto(de) {
    const an = de.videoWidth || de.width, al = de.videoHeight || de.height; let lado = 1280; for (let i = 0; i < 6; i++) { const e = Math.min(1, lado / Math.max(an, al)), c = document.createElement("canvas"); c.width = Math.round(an * e); c.height = Math.round(al * e); c.getContext("2d").drawImage(de, 0, 0, c.width, c.height); const t = c.toDataURL("image/jpeg", 0.82 - i * 0.05).split(",")[1]; if (t.length <= 380000) return t; lado *= 0.8; } throw new Error("grande");
  }
  return { enUso, lista, abre, razon, oye, callar, nivel, tono, foto, salida, set alUsar(f) { alUsar = f; }, set alSecar(f) { alSecar = f; } };
})();
