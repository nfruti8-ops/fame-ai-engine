// Cifrado de extremo a extremo entre la app y el servidor. El mismo archivo corre en los dos lados.
// La clave (256 bits al azar) va después del # del enlace, y esa parte los navegadores nunca la envían: GitHub, el wifi o cualquier intermediario
// solo ven datos cifrados. AES-256-GCM con clave ya compartida resiste a computadoras cuánticas: no hay intercambio RSA ni de curvas que romper.
// Límite: no hay secreto hacia adelante; quien consiga el enlace puede leer lo que haya grabado antes. Para eso se cambia el código.
(function (G) {
  "use strict";
  const enc = new TextEncoder(), dec = new TextDecoder(), S = () => G.crypto.subtle;
  const b64 = (u) => { let s = ""; for (let i = 0; i < u.length; i += 8192) s += String.fromCharCode.apply(null, u.subarray(i, i + 8192)); return btoa(s); };
  const raw = (s) => Uint8Array.from(atob(s), (c) => c.charCodeAt(0));
  /** Dos claves distintas, una por sentido: un mensaje de ida no puede hacerse pasar por uno de vuelta. */
  async function claves(code) {
    const bytes = raw(code.replace(/-/g, "+").replace(/_/g, "/") + "=");
    if (bytes.length !== 32) throw new Error("código no válido");
    const base = await S().importKey("raw", bytes, "HKDF", false, ["deriveKey"]);
    const k = (info) => S().deriveKey({ name: "HKDF", hash: "SHA-256", salt: enc.encode("fame-prueba-1"), info: enc.encode(info) }, base, { name: "AES-GCM", length: 256 }, false, ["encrypt", "decrypt"]);
    return { ida: await k("ida"), vuelta: await k("vuelta") };
  }
  /** `ligado` no viaja, pero tiene que coincidir al abrir: ata cada mensaje a su ruta y cada respuesta a su pregunta. */
  async function sellar(key, text, ligado) {
    const iv = G.crypto.getRandomValues(new Uint8Array(12)), c = new Uint8Array(await S().encrypt({ name: "AES-GCM", iv, additionalData: enc.encode(ligado) }, key, enc.encode(text)));
    const all = new Uint8Array(12 + c.length); all.set(iv); all.set(c, 12);
    return b64(all);
  }
  async function abrir(key, sealed, ligado) {
    const all = raw(sealed);
    return dec.decode(await S().decrypt({ name: "AES-GCM", iv: all.subarray(0, 12), additionalData: enc.encode(ligado) }, key, all.subarray(12)));
  }
  const id = (sealed) => sealed.slice(0, 16); // los 12 bytes al azar: identifican la petición
  G.Cifrado = { claves, sellar, abrir, id };
})(globalThis);
