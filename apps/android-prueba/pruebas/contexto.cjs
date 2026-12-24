// El peor caso (chat y recuerdos llenos de mensajes de 600 letras) tiene que caber en los 4096 tokens del modelo.
require("../../nube/datos.js"); require("../www/motor.js");
const URL = process.argv[2], now = Date.now(), long = "mañana tengo examen de anatomía y ando nerviosa ".repeat(13).slice(0, 600);
(async () => {
  let worst = 0;
  for (const ch of Motor.characters) {
    const messages = []; for (let i = 0; i < 80; i++) messages.push({ role: i % 2 ? "character" : "user", text: i + " " + long, at: now - (80 - i) * 1000 });
    for (let i = 0; i < 8; i++) messages.push({ role: "user", text: long, at: now });
    const memories = []; for (let i = 0; i < 200; i++) memories.push({ ...Motor.remember("mañana tengo examen de anatomía", now - i * 1e6), text: i + " " + long.slice(0, 300) });
    let body; await Motor.reply(ch, { messages, memories, userName: "Leo" }, async (b) => { body = body || b; return '{"user_tone":"x","style":"x","messages":["ok"],"should_continue":true}'; }, now).catch(() => {});
    const r = await fetch(URL + "/apply-template", { method: "POST", body: JSON.stringify(body) }).then((x) => x.json());
    const t = await fetch(URL + "/tokenize", { method: "POST", body: JSON.stringify({ content: r.prompt }) }).then((x) => x.json());
    worst = Math.max(worst, t.tokens.length + (body.max_tokens || 0));
  }
  console.log("peor caso:", worst, "de 4096 tokens, respuesta incluida"); process.exit(worst > 4096 ? 1 : 0);
})();
