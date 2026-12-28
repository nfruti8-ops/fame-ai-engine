// La plática hablada: junta el oído, el agente y la voz. Decide cuándo te toca a ti, cuándo a ella y qué pasa si la interrumpes.
"use strict";
const { frases } = require("./leer.cjs"), { liso } = require("./fechas.cjs");
/** Esto no es una petición: solo quieres que se calle. */
const CALLATE = /^(ya|oye|no|lia|bueno|ok)?\s*(para|parale|alto|espera|esperate|detente|callate|silencio|basta|stop|dejalo|deja|olvidalo|ya|ya no|ya estuvo)(\s+(ya|ahi|un momento|tantito|por favor|lia))*$/;
const calla = (t) => CALLATE.test(liso(t).replace(/[^\p{L}\p{N}\s]/gu, " ").replace(/\s+/g, " ").trim());
/** Mientras hace algo con una herramienta no se queda muda. Solo dice lo que de verdad está haciendo, una vez por petición. */
const AVISA = { buscar: "Déjame buscarlo.", leer_pagina: "Déjame revisarlo.", cambio: "Déjame ver a cómo está.", guardar_archivo: "Va, lo escribo.", agregar_archivo: "Va, lo agrego.", correr_js: "Lo pruebo y te digo." };
const palabras = (t) => liso(t).match(/[\p{L}\p{N}]{3,}/gu) || [];
/** ¿Lo que se oyó es ella misma saliendo por la bocina? */
function eco(oido, dicho) { const o = palabras(oido); if (o.length < 2) return false; const d = new Set(palabras(dicho)); return o.filter((x) => d.has(x)).length / o.length >= 0.75; }

/**
 * Lo que va escribiendo se dice por frases, en orden. La primera sale en cuanto está completa.
 * `di(frase, señal)`: promesa que termina cuando esa frase ya se mandó a la bocina.
 */
class Habla {
  constructor(di, alAcabar) { this.di = di; this.alAcabar = alAcabar; this.corte = new AbortController(); this.fila = []; this.van = 0; this.dicho = ""; this.cerrada = false; this.corre = false; }
  /** Todo lo escrito hasta ahora. Solo se dicen las frases que ya terminaron. */
  va(t) { const r = t.slice(this.van), m = [...r.matchAll(/[.!?…]+["»)]?(\s+|\n)/g)].pop(), n = Math.max(m ? m.index + m[0].length : 0, r.lastIndexOf("\n") + 1); if (n > 0) { this.van += n; this.#mete(r.slice(0, n)); } }
  /** Una frase suelta, aparte de lo escrito. */
  aparte(t) { this.#mete(t); }
  /** Se empieza a escribir otra vez desde cero: lo que falte de decir de la versión anterior ya no se dice. */
  otra() { this.van = 0; this.fila = []; }
  cierra(t) { if (this.cerrada) return; if (t) { this.#mete(t.slice(this.van)); this.van = t.length; } this.cerrada = true; this.#sigue(); }
  para() { this.corte.abort(); this.fila = []; this.cerrada = true; }
  #mete(t) { if (this.cerrada) return; this.fila.push(...frases(t)); this.#sigue(); }
  async #sigue() {
    if (this.corre || this.corte.signal.aborted) return; this.corre = true;
    while (this.fila.length && !this.corte.signal.aborted) { const f = this.fila.shift(); this.dicho += " " + f; try { await this.di(f, this.corte.signal); } catch (e) { if (this.corte.signal.aborted) break; this.fallo = e; if (![0, 503].includes(e.codigo)) { this.fila = []; break; } } } // una frase que no salió no calla a las demás
    this.corre = false; if (this.cerrada && !this.fila.length && !this.corte.signal.aborted) this.alAcabar?.(this.fallo);
  }
}

/**
 * Estados: «apagada», «prepara» (abre el oído), «escucha», «oye» (estás hablando), «piensa» y «habla».
 * `oido`: { abre(alOir) → promesa, cierra() }. `enviar(texto)`, `detener()`, `decir(frase, señal)`, `callar()` y `baja(si)` son de la app. `avisa(estado)` cada vez que cambia algo.
 */
class Viva {
  constructor({ oido, enviar, detener, decir, callar, baja, empieza, acaba, avisa }) { Object.assign(this, { oido, enviar, detener, decir, callar, baja, empieza, acaba, avisa }); this.e = { como: "apagada", parcial: "", falla: "", silencio: false }; this.habla = null; this.suena = false; this.contesta = false; this.reciente = ""; }
  /** Hay algo sonando, o por sonar. Si solo está pensando con la boca cerrada, no. */
  get hablando() { return this.suena || !!(this.habla && (this.habla.corre || this.habla.fila.length)); }
  get prendida() { return this.e.como !== "apagada"; }
  #pon(o) { const n = { ...this.e, ...o }; if (JSON.stringify(n) === JSON.stringify(this.e)) return; this.e = n; this.avisa(n); }
  async prende(silencio = false) {
    if (this.prendida) return; const vez = (this.vez = (this.vez || 0) + 1); this.#pon({ como: "prepara", parcial: "", falla: "", silencio }); this.reciente = "";
    try { await this.oido.abre((x) => vez === this.vez && this.#oye(x)); } catch (e) { if (vez === this.vez) this.#pon({ como: "apagada", falla: e.message }); throw e; } if (vez === this.vez) this.#pon({ como: "escucha" });
  }
  apaga(falla = "") { if (!this.prendida) return; this.vez++; this.#corta(); this.oido.cierra(); this.#pon({ como: "apagada", parcial: "", falla, silencio: false }); }
  /** Silenciar el micrófono sin colgar. */
  silencio(si) { if (this.prendida) this.#pon({ silencio: si === true, parcial: "" }); }
  /** Lo que toca ahora, viendo si ella sigue hablando o pensando. */
  #toca() { if (this.prendida) this.#pon({ como: this.hablando ? "habla" : this.contesta ? "piensa" : "escucha", parcial: "" }); }
  #corta() { this.habla?.para(); this.habla = null; if (this.suena) this.callar(); this.suena = false; }

  #oye(x) {
    if (x.falla) return this.apaga(x.falla); if (!this.prendida || this.e.silencio) return;
    if (x.voz) { if (this.hablando) this.baja(true); else this.#pon({ como: "oye", parcial: "" }); return; }
    if (x.parcial) { // ya hay palabras: no era un ruido
      if (this.hablando) { if (eco(x.parcial, this.reciente + " " + (this.habla?.dicho || ""))) return; this.#calla(); } this.#pon({ como: "oye", parcial: x.parcial }); return;
    }
    if (x.nada) { this.baja(false); this.#toca(); return; }
    if (x.dijo) {
      const suya = this.hablando; if (suya && eco(x.dijo, this.reciente + " " + (this.habla?.dicho || ""))) { this.baja(false); return; }
      if (suya) this.#calla(); if (calla(x.dijo)) { if (this.contesta) { this.contesta = false; this.detener(); } this.#toca(); return; }
      if (this.habla) this.#corta(); this.contesta = true; this.reciente = ""; this.dijo = x.dijo; this.#pon({ como: "piensa", parcial: "" }); this.enviar(x.dijo);
    }
  }
  /** La interrumpiste: se calla al momento, y si todavía estaba escribiendo, también para. */
  #calla() { const seguia = this.contesta; this.#corta(); if (seguia) { this.contesta = false; this.detener(); } }

  // ---- lo que va haciendo el agente con lo que le dijiste
  #una() { return (this.habla ||= (this.empieza(), new Habla((f, s) => { this.#pon({ como: "habla", parcial: "" }); this.reciente = (this.reciente + " " + f).slice(-600); this.suena = true; return this.decir(f, s); }, (fallo) => { this.habla = null; this.acaba(); if (fallo) this.#pon({ falla: fallo.message }); }))); }
  escribe(t) { if (this.prendida && this.contesta && t) this.#una().va(t); }
  usa(que) { if (this.prendida && this.contesta && AVISA[que] && this.avisado !== this.dijo) { this.avisado = this.dijo; this.#una().aparte(AVISA[que]); } }
  otra() { this.habla?.otra(); }
  termina(t) { if (!this.prendida || !this.contesta) return; this.contesta = false; this.#una().cierra(t); }
  /** Algo salió mal, o necesita que contestes en la pantalla. */
  corto(t) { if (!this.prendida || !this.contesta) return; this.contesta = false; const h = this.#una(); h.otra(); h.cierra(t); }
  /** Llegó sonido a la bocina, y la bocina se quedó sin nada que sonar. */
  sono() { this.suena = true; }
  callo() { this.suena = false; if (this.e.como === "habla") this.#toca(); }
}
module.exports = { Viva, Habla, calla, eco, AVISA };
