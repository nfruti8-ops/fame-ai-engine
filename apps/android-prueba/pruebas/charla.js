// Conversación real con la lógica de la app.   node charla.js URL [personaje] [mensaje ...]
require("../../nube/datos.js"); require("../www/motor.js");
const M = globalThis.Motor, [url, slug = "mia", ...say] = process.argv.slice(2);
const llm = async (b) => { const r = await fetch(url + "/v1/chat/completions", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(b) }); const j = await r.json(); if (!r.ok) throw new Error(JSON.stringify(j)); llm.t = j.timings; return j.choices[0].message.content; };
(async () => {
  const ch = M.characters.find((c) => c.slug === slug), chat = { messages: [], memories: [], userName: "Alex" };
  await M.warm(ch, chat, llm); console.log(`[ficha: ${llm.t.prompt_n} tokens]`);
  for (const text of say) {
    const now = Date.now(); chat.messages.push({ role: "user", text, at: now });
    const r = await M.reply(ch, chat, llm, now), m = M.remember(text, now); if (m) chat.memories.push(m);
    for (const b of r.bubbles) chat.messages.push({ role: "character", text: b, at: Date.now() });
    console.log(`> ${text}\n  ${ch.name}: ${r.bubbles.join(" | ")}   (${((Date.now() - now) / 1000).toFixed(1)} s, ${llm.t.prompt_n} tok nuevos${r.rejected.length ? ", descartadas: " + r.rejected : ""}${m ? ", guardado" : ""}${r.flags.has("crisis") ? ", TARJETA DE AYUDA" : ""})`);
  }
})().catch((e) => { console.error("FALLO", e); process.exit(1); });
