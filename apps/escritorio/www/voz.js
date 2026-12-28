// Hablar con ella y dictar. Aquí solo se abre el micrófono y se pinta lo que pasa: el sonido se vuelve texto en esta misma computadora (oido.cjs) y ahí se acaba.
"use strict";
const Voz = (() => {
  let c = null, ctx = null, nivel = 0, panel = null, base = "";
  async function abre() {
    if (c) return; c = await Aparatos.abre("microfono", E.ajustes.deMicrofono);
    try { ctx = new AudioContext({ sampleRate: 16000 }); await ctx.audioWorklet.addModule("micro.js"); const n = new AudioWorkletNode(ctx, "micro", { numberOfOutputs: 0 }); ctx.createMediaStreamSource(c.s).connect(n); n.port.onmessage = (e) => { let s = 0; for (const x of e.data) s += x * x; nivel = Math.sqrt(s / e.data.length); if (!E.viva.silencio) puente.oye(e.data); }; c.s.alCerrar = () => { c = null; cierra(); puente.pide("hablar", false); puente.pide("dictar", false); }; }
    catch (e) { cierra(); throw e; }
  }
  function cierra() { nivel = 0; ctx?.close().catch(() => {}); ctx = null; const x = c; c = null; x?.cierra(); }
  /** La primera vez se pregunta: prender el micrófono es decisión de la persona. */
  async function permiso() { if (!E.oido) { aviso("A esta instalación le falta el oído. Vuelve a instalar ORIGEN."); return false; } if (E.ajustes.microfono) return true; if (!(await pregunta("¿Prender el micrófono?", "Se usa solo mientras hablas o dictas, y arriba del botón de conexión se ve cuándo está prendido. Lo que dices se convierte en texto en esta computadora: el sonido no sale de aquí ni se guarda.", { si: "Prender" }))) return false; await pide("ajustes", { microfono: true }); return true; }
  const prende = async (que) => { if (!(await permiso())) return false; try { await abre(); } catch (e) { aviso(Aparatos.razon(e)); return false; } if ((await pide(que, true)) === undefined) { cierra(); return false; } return true; };
  async function hablar() { if (E.viva.como !== "apagada") return; if (["sin codigo", "sin permiso"].includes(E.enlace.como)) return ir("ajustes"); if (vista !== "agente") ir("agente"); await prende("hablar"); }
  async function dictar() { if (E.dicta) { await pide("dictar", false); return; } base = caja.t.value.trim(); await prende("dictar"); caja.t.focus(); }
  /** Lo que se va oyendo aparece en el cuadro de escribir, para revisarlo antes de mandarlo. */
  function dicta(x) { if (!caja?.c.isConnected) return; const junto = (base ? base + " " : "") + (x.dijo || x.parcial); if (x.dijo) base = junto; caja.t.value = junto; caja.t.dispatchEvent(new Event("input")); }

  const DICE = { prepara: ["Preparando el oído", "La primera vez tarda unos segundos."], escucha: ["Te escucho", "Habla cuando quieras."], oye: ["Te escucho", ""], piensa: ["Pensando", ""], habla: ["Hablando", "Si hablas, se calla y te escucha."] };
  /** El lugar de escribir, mientras se habla. El símbolo se mueve con el sonido de verdad: el tuyo o el de ella. */
  function hazPanel() {
    const s = simbolo(52, true), late = nodo("div", "late", s), dice = nodo("b"), sub = nodo("span"), mudo = iconito("microfono", "", () => pide("silenciar", !E.viva.silencio)), fin = boton("Terminar", () => pide("hablar", false), "b fuerte"), n = nodo("div", "caja hablada", late, nodo("div", "que", dice, sub), mudo, fin); n.setAttribute("role", "group"); n.setAttribute("aria-label", "Plática hablada"); dice.setAttribute("role", "status");
    const quieto = () => raiz.dataset.quieto !== undefined || matchMedia("(prefers-reduced-motion: reduce)").matches; let ya = 0;
    const mide = () => { if (!n.isConnected) return; const v = E.viva, x = quieto() ? 0 : v.como === "habla" ? Aparatos.nivel() * 4 : v.silencio ? 0 : v.como === "oye" || v.como === "escucha" ? nivel * 6 : 0; ya += (Math.min(1, x) - ya) * (x > ya ? 0.45 : 0.14); late.style.setProperty("--n", ya.toFixed(3)); requestAnimationFrame(mide); };
    const pinta = () => { const v = E.viva, [a, b] = v.silencio && v.como !== "habla" && v.como !== "piensa" ? ["Micrófono en silencio", "No te oye hasta que lo prendas."] : DICE[v.como] || ["", ""]; if (dice.textContent !== a) dice.textContent = a; sub.textContent = v.parcial || b; sub.classList.toggle("dicho", !!v.parcial); n.dataset.como = v.como; mover(s, v.como === "piensa" ? "voz" : null); const m = v.silencio ? "Prender el micrófono" : "Silenciar el micrófono"; mudo.title = m; mudo.setAttribute("aria-label", m); mudo.setAttribute("aria-pressed", v.silencio); };
    panel = { n, pinta }; pinta(); requestAnimationFrame(() => { mide(); fin.focus({ preventScroll: true }); }); return n;
  }
  /** Al cambiar el estado. true si hay que pintar otra vez el lugar de escribir. */
  function cambia(x, antes) {
    if (x.viva?.falla && x.viva.falla !== antes.viva.falla) aviso(x.viva.falla); const era = antes.viva.como !== "apagada", es = E.viva.como !== "apagada"; if (!es && !E.dicta && (era || antes.dicta)) cierra(); if (x.viva && panel?.n.isConnected) panel.pinta(); return era !== es;
  }
  return { hablar, dictar, dicta, hazPanel, cambia, get va() { return E.viva.como !== "apagada"; } };
})();
