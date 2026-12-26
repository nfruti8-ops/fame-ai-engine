// El peor caso (chat y recuerdos llenos de mensajes de 600 letras) tiene que caber en los 4096 tokens del modelo.
require("../../nube/datos.js"); require("../www/motor.js");
const URL = process.argv[2], now = Date.now(), long = "mañana tengo examen de anatomía y ando nerviosa ".repeat(13).slice(0, 600);
(async () => {
  let worst = 0;
  for (const ch of Motor.characters) {
    const messages = []; for (let i = 0; i < 80; i++) messages.push({ role: i % 2 ? "character" : "user", text: i + " " + long, at: now - (80 - i) * 1000, visto: i % 2 ? "" : "4 fotos. " + long });
    for (let i = 0; i < 8; i++) messages.push({ role: "user", text: long, at: now, visto: "4 fotos. " + long + long });
    const memories = []; for (let i = 0; i < 200; i++) memories.push({ ...Motor.remember("mañana tengo examen de anatomía", now - i * 1e6), text: i + " " + long.slice(0, 300) });
    memories.push({ text: long.slice(0, 300), at: now, tipo: "resumen" });
    const extra = { animo: { celos: 2, carino: 2, frustracion: 2, emocion: 2 }, trato: { coqueteo: 2, romance: 2, sensual: 2, lenguaje: 2 }, evitar: Array(8).fill("un tema que no quiero tocar para nada hoy"), tarea: "que le recuerdes algo", intimo: true };
    let body; await Motor.reply(ch, { messages, memories, userName: "Leo", ...extra }, async (b) => { body = body || b; return '{"user_tone":"x","style":"x","messages":["ok"],"should_continue":true}'; }, now).catch(() => {});
    const r = await fetch(URL + "/apply-template", { method: "POST", body: JSON.stringify(body) }).then((x) => x.json());
    const t = await fetch(URL + "/tokenize", { method: "POST", body: JSON.stringify({ content: r.prompt }) }).then((x) => x.json());
    worst = Math.max(worst, t.tokens.length + (body.max_tokens || 0));
  }
  console.log("peor caso:", worst, "de 4096 tokens, respuesta incluida"); process.exit(worst > 4096 ? 1 : 0);
})();
