// Corre junto al micrófono: junta una décima de segundo y la entrega. No guarda nada.
class Micro extends AudioWorkletProcessor {
  constructor() { super(); this.b = new Float32Array(1600); this.n = 0; }
  process([e]) { const c = e?.[0]; if (c) for (const x of c) { this.b[this.n++] = x; if (this.n === 1600) { this.port.postMessage(this.b); this.b = new Float32Array(1600); this.n = 0; } } return true; }
}
registerProcessor("micro", Micro);
