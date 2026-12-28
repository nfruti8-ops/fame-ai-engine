// El oído: convierte en texto lo que dices, aquí mismo. El sonido del micrófono no sale de esta computadora ni se guarda.
// Un detector (Silero) nota cuándo empiezas y cuándo te callas; mientras hablas, otro modelo (Kroko, en español) va escribiendo. Los dos corren en el procesador con sherpa-onnx.
"use strict";
const HZ = 16000, VENTANA = 512, ANTES = 0.5, COLA = 1.4;
/** Si te callas justo después de una de estas, ibas a seguir: se te espera más. */
const SIGUE = /(^|[\s,])(y|e|o|u|ni|que|de|del|a|al|en|con|por|para|pero|porque|pues|si|como|cuando|el|la|los|las|un|una|unos|unas|mi|tu|su|este|esta|eso|muy|más|entonces|o sea|bueno|este…|eh|mmm)[,…]?$/i;
const junta = (a, b) => (a && b ? `${a} ${b}` : a || b);

/**
 * `detector`: { oye(ventana) → ¿hay voz? }. `escribe()`: empieza una frase nueva → { pon(muestras), va(), fin() }.
 * `di(aviso)`: { voz: true } al empezar a hablar, { parcial } mientras, { dijo, dura } al terminar y { nada: true } si fue un ruido.
 */
class Oido {
  constructor({ detector, escribe, di, calla = 0.45, espera = 0.9 }) { Object.assign(this, { detector, escribe, di, calla, espera }); this.olvida(); }
  olvida() { this.resto = new Float32Array(0); this.previas = []; this.frase = null; this.mudo = 0; this.lleva = ""; this.antes = ""; this.dura = 0; this.guarda = 0; }
  pon(m) {
    let t = m; if (this.resto.length) { t = new Float32Array(this.resto.length + m.length); t.set(this.resto); t.set(m, this.resto.length); }
    let i = 0; for (; i + VENTANA <= t.length; i += VENTANA) this.#ventana(t.slice(i, i + VENTANA)); this.resto = t.slice(i);
  }
  #ventana(v) {
    const habla = this.detector.oye(v), seg = VENTANA / HZ;
    if (!this.frase) {
      this.previas.push(v); if (this.previas.length > (ANTES * HZ) / VENTANA) this.previas.shift();
      if (this.antes) { this.guarda += seg; if (!habla && this.guarda >= this.espera) return this.#suelta(); }
      if (!habla) return; this.frase = this.escribe(); for (const x of this.previas) this.frase.pon(x); this.previas = []; this.mudo = 0; this.guarda = 0; if (!this.antes) { this.dura = 0; this.di({ voz: true }); } return;
    }
    this.frase.pon(v); this.dura += seg; this.mudo = habla ? 0 : this.mudo + seg; const x = this.frase.va(); if (x && x !== this.lleva) { this.lleva = x; this.di({ parcial: junta(this.antes, x) }); }
    if (this.mudo >= this.calla) this.#cierra(); else if (this.dura > 45) this.#cierra(true); // nadie habla tanto sin respirar: es ruido o una tele
  }
  #cierra(ya = false) {
    const f = this.frase; this.frase = null; f.pon(new Float32Array(COLA * HZ)); const x = f.fin().trim(); this.lleva = ""; this.mudo = 0; this.antes = junta(this.antes, x); this.guarda = 0;
    if (!this.antes) { this.di({ nada: true }); return; } if (ya || !SIGUE.test(this.antes)) this.#suelta(); else this.di({ parcial: this.antes });
  }
  #suelta() { const dijo = this.antes; this.antes = ""; this.guarda = 0; this.di({ dijo, dura: +this.dura.toFixed(2) }); }
  /** Al apagar: lo que iba a medias se termina de escribir. */
  termina() { if (this.frase) this.#cierra(true); else if (this.antes) this.#suelta(); }
}

/** Los modelos de verdad. `carpeta` trae node_modules/ y modelos/. */
function abrir(carpeta, di, opciones = {}) {
  const path = require("path"), s = require(path.join(carpeta, "node_modules", "sherpa-onnx-node")), M = path.join(carpeta, "modelos"), de = (n) => path.join(M, n);
  const r = new s.OnlineRecognizer({ featConfig: { sampleRate: HZ, featureDim: 80 }, modelConfig: { transducer: { encoder: de("encoder.onnx"), decoder: de("decoder.onnx"), joiner: de("joiner.onnx") }, tokens: de("tokens.txt"), numThreads: 2, provider: "cpu", debug: 0 }, decodingMethod: "greedy_search", enableEndpoint: false });
  const v = new s.Vad({ sileroVad: { model: de("silero_vad.onnx"), threshold: 0.5, minSpeechDuration: 0.1, minSilenceDuration: 0.1, windowSize: VENTANA, maxSpeechDuration: 60 }, sampleRate: HZ, numThreads: 1, debug: 0 }, 60);
  const escribe = () => { const st = r.createStream(), va = () => { while (r.isReady(st)) r.decode(st); return r.getResult(st).text.trim(); }; return { pon: (x) => st.acceptWaveform({ sampleRate: HZ, samples: x }), va, fin: () => { st.inputFinished(); return va(); } }; };
  return new Oido({ detector: { oye(x) { v.acceptWaveform(x); while (!v.isEmpty()) v.pop(); return v.isDetected(); } }, escribe, di, ...opciones });
}
module.exports = { Oido, abrir, HZ, VENTANA, SIGUE };
