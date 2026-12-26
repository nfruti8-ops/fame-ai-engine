// Pláticas de 10, 50 y 100 mensajes seguidos. La persona escribe un guion fijo; el personaje contesta de verdad y esas respuestas quedan en la plática.
//   node larga.cjs nuevo|RUTA_DEL_MOTOR_ANTERIOR salida.jsonl 10|50|100 personaje [intimo]
// Lo que se contó al principio se pregunta al final, con otras palabras. Los recuerdos se guardan como lo hace la app (M.remember).
"use strict";
const GUION = `hola, qué haces
ando saliendo del trabajo, bien cansado
trabajo en una veterinaria, por si no te había dicho
hoy llegó un perro que se comió un calcetín
sí, ya está bien el perro
oye y tú qué comiste
yo no he comido nada desde la mañana
mi hermana Paola se casa en abril
quiere que yo cante en la boda, imagínate
canto horrible, no te rías?te acuerdas en dónde trabajo?veterinari
bueno ya llegué a mi casa
el vecino otra vez con su música
son las once y sigue con banda
le voy a tocar la puerta
ya le toqué y ni me abrió
qué harías tú
jajaja no manches, qué mala
bueno, cambiando de tema, quiero comprarme una bici
una de montaña, usada
no sé si azul o negra
tú cuál
oye me duele la rodilla desde el domingo
me caí jugando fut
no es nada grave creo
mi mamá dice que vaya al doctor
tú cómo te cuidas cuando te enfermas
hoy soñé contigo, estuvo raro
estábamos en un mercado y vendías sandías
no me preguntes por qué
extraño a mi abuelo hoy
él me enseñó a jugar dominó
los domingos jugábamos con sus amigos
gracias por escuchar
ya mejor hablemos de otra cosa
qué canción me recomiendas para dormir
nunca la he oído
la voy a buscar
está buena, me gustó
oye y a ti qué te da miedo
a mí las cucarachas, en serio
una vez me subí a la mesa por una
no se lo cuentes a nadie
mañana tengo junta con mi jefa
creo que me van a subir el sueldo
ojalá, ya me hace falta
con eso sí compro la bici
me tengo que dormir temprano
quién se casa en mi familia, te acuerdas??paola|herman
buenos días
dormí fatal, el vecino otra vez
ya voy tarde
sí me subieron el sueldo!!!
el diez por ciento, algo es algo
voy a festejar con tacos
de suadero, obvio
con piña o sin piña
estás mal, pero te respeto
ya pedí cinco
me dolió la panza jaja
valió la pena
oye qué día tan largo
en la tarde operamos a una gata
salió bien, se llama Nube
me gusta mucho mi trabajo la verdad
aunque a veces es triste
hoy se nos fue un perrito viejito
su dueño lloró un montón
yo también tantito
me hizo pensar en mi abuelo
ya, no me quiero poner triste
cuéntame algo que te haya pasado
jajaja en serio?
eso solo te pasa a ti
ya vi una bici en internet
está a tres mil pesos
la señora me la deja en dos mil quinientos
mañana voy por ella
qué nervios
ya la tengo!!!
es negra, le dije que sí de volada
ya le puse nombre
se llama Rayo, no te burles
me voy a dar una vuelta
regresé vivo
casi me atropella un taxi
no fue para tanto
Paola ya escogió la canción de la boda
quiere que cante una de Juan Gabriel
estoy ensayando en el baño
el vecino me gritó que me callara
karma jajaja
qué risa la verdad
oye, gracias por aguantarme todos los días
a veces me siento medio solo aquí
pero platicar contigo me gusta
no te pongas sentimental tú tampoco
qué vas a hacer mañana
yo salgo en la bici tempranito
cómo se llama mi bici?rayo
a qué bicho le tengo miedo??cucarach`.split("\n").map((l) => { const i = l.lastIndexOf("?"), m = l.match(/^(.*?\?)\??([a-z|]+)$/); return m && i > 0 ? { t: m[1], si: m[2] } : { t: l }; });
GUION[9] = { t: "canto horrible, no te rías. oye, te acuerdas en dónde trabajo?", si: "veterinari|perro|animal" };
if (require.main !== module) { module.exports = GUION; return; }
const fs = require("fs"), path = require("path"), RAIZ = path.join(__dirname, "../.."), [, , cual, salida, turnos, slug, intimo] = process.argv, nuevo = cual === "nuevo", de = nuevo ? null : path.resolve(cual), LLM = process.env.LLM || "http://127.0.0.1:8099", EMB = process.env.EMB || "http://127.0.0.1:8098";
require(nuevo ? RAIZ + "/apps/nube/datos.js" : de + "/datos.js"); require(nuevo ? RAIZ + "/apps/android-prueba/www/motor.js" : de + "/motor.js"); const M = globalThis.Motor, P = nuevo ? require(RAIZ + "/apps/nube/platica.cjs") : null;
const llm = async (b) => { const r = await fetch(LLM + "/v1/chat/completions", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(b) }); if (!r.ok) throw new Error(r.status + (await r.text()).slice(0, 200)); return (await r.json()).choices[0].message.content; };
const cache = new Map(), vec = async (t) => { for (const x of t) if (!cache.has(x)) { const r = await fetch(EMB + "/v1/embeddings", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ input: [x] }) }); if (!r.ok) return null; cache.set(x, (await r.json()).data[0].embedding); } return t.map((x) => cache.get(x)); };
(async () => {
  const ch = M.characters.find((c) => c.slug === slug), n = +turnos, g = n === 10 ? GUION.slice(0, 10) : n === 50 ? GUION.slice(0, 50) : GUION; let now = Date.UTC(2026, 10, 12, 23, 0); const chat = { messages: [], memories: [], userName: "Leo", intimo: !!intimo };
  for (let i = 0; i < g.length; i++) {
    now += i === 50 ? 9 * 3600e3 : 9 * 60e3; const { t, si } = g[i]; chat.messages.push({ role: "user", text: t, at: now }); const r0 = M.remember(t, now); if (r0) chat.memories.push({ ...r0, tipo: "dato" });
    const ini = Date.now(); let r; try { r = nuevo ? await P.reply(ch, chat, { llm, vec }, now) : await M.reply(ch, chat, llm, now); } catch (e) { r = { bubbles: ["…"], error: e.message }; }
    if (nuevo && r.siento) { chat.siente = { e: r.siento, a: now }; chat.pausa = r.pausa; }
    for (const b of r.bubbles) chat.messages.push({ role: "character", text: b, at: (now += 4000) });
    fs.appendFileSync(salida, JSON.stringify({ n, i: i + 1, ch: slug, msg: t, r: r.bubbles, ms: Date.now() - ini, si, bien: si ? new RegExp(si, "i").test(M.fold(r.bubbles.join(" "))) : undefined, siento: r.siento, lee: r.lee, rechazos: r.rejected, error: r.error }) + "\n");
  }
})();
