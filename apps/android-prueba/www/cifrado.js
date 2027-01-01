// Cifrado de extremo a extremo entre la app y el servidor. El mismo archivo corre en los dos lados.
// La app solo lleva datos públicos. Cada vez que se abre crea su propia clave con las llaves PÚBLICAS del servidor, combinando ML-KEM-768 (el estándar
// poscuántico FIPS 203) y X25519: para leer un mensaje habría que romper los dos. Después, AES-256-GCM.
// Límite: quien robe la llave privada del servidor podría leer lo que hubiera grabado antes.
(function (G) {
  "use strict";
  const enc = new TextEncoder(), dec = new TextDecoder(), S = () => G.crypto.subtle, PQ = G.PQ, HEAD = 1088 + 32;
  const b64 = (u) => { let s = ""; for (let i = 0; i < u.length; i += 8192) s += String.fromCharCode.apply(null, u.subarray(i, i + 8192)); return btoa(s); };
  const raw = (s) => Uint8Array.from(atob(s), (c) => c.charCodeAt(0));
  const join = (...p) => { const o = new Uint8Array(p.reduce((n, x) => n + x.length, 0)); let i = 0; for (const x of p) { o.set(x, i); i += x.length; } return o; };
  /** Dos claves, una por sentido, atadas a esta conversación y a este servidor. */
  async function derivar(sk, sx, pub, head) {
    const base = await S().importKey("raw", join(sk, sx), "HKDF", false, ["deriveKey"]), salt = await S().digest("SHA-256", join(pub.kem, pub.x, head));
    const k = (info) => S().deriveKey({ name: "HKDF", hash: "SHA-256", salt, info: enc.encode("fame-prueba-2 " + info) }, base, { name: "AES-GCM", length: 256 }, false, ["encrypt", "decrypt"]);
    return { head, ida: await k("ida"), vuelta: await k("vuelta") };
  }
  async function sello(key, text, ligado) {
    const iv = G.crypto.getRandomValues(new Uint8Array(12));
    return { iv, c: new Uint8Array(await S().encrypt({ name: "AES-GCM", iv, additionalData: enc.encode(ligado) }, key, enc.encode(text))) };
  }
  const abre = async (key, all, ligado) => dec.decode(await S().decrypt({ name: "AES-GCM", iv: all.subarray(0, 12), additionalData: enc.encode(ligado) }, key, all.subarray(12)));

  // ---- app
  async function sesion(publica) {
    const pub = { kem: raw(publica.kem), x: raw(publica.x) }, k = PQ.kem.encapsulate(pub.kem), e = PQ.x.keygen();
    return derivar(k.sharedSecret, PQ.x.getSharedSecret(e.secretKey, pub.x), pub, join(k.cipherText, e.publicKey));
  }
  /** `ruta` no viaja cifrada, pero ata el mensaje a su destino; `id` ata la respuesta a su pregunta. */
  async function pedir(ses, text, ruta) { const s = await sello(ses.ida, text, ruta); return { id: b64(s.iv), datos: b64(join(ses.head, s.iv, s.c)) }; }
  const leer = (ses, datos, ruta, id) => abre(ses.vuelta, raw(datos), ruta + "|" + id);

  // ---- servidor (llave privada: 96 bytes al azar en base64)
  function servidor(privada) {
    const b = raw(privada);
    if (b.length !== 96) throw new Error("llave no válida");
    const kem = PQ.kem.keygen(b.subarray(0, 64)), xs = b.subarray(64), pub = { kem: kem.publicKey, x: PQ.x.getPublicKey(xs) };
    return {
      publica: { kem: b64(pub.kem), x: b64(pub.x) },
      async abrir(datos, ruta) {
        const all = raw(datos), head = all.slice(0, HEAD);
        if (all.length < HEAD + 28) throw new Error("incompleto");
        const ses = await derivar(PQ.kem.decapsulate(head.subarray(0, 1088), kem.secretKey), PQ.x.getSharedSecret(xs, head.subarray(1088)), pub, head);
        return { ses, quien: b64(head.subarray(0, 15)), id: b64(all.subarray(HEAD, HEAD + 12)), text: await abre(ses.ida, all.subarray(HEAD), ruta) };
      },
    };
  }
  async function responder(ses, text, ruta, id) { const s = await sello(ses.vuelta, text, ruta + "|" + id); return b64(join(s.iv, s.c)); }
  G.Cifrado = { sesion, pedir, leer, servidor, responder };
})(globalThis);
