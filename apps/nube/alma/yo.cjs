// Lo que Lía sabe de sí misma cuando le preguntan por ella o por los dos. Sale de su estado, de su ficha y de lo guardado; nunca de un recuerdo inventado.
"use strict";
const { comoAnda } = require("./animo.cjs");
const SIENTE = /\b(como (te sientes|estas de animo|andas de animo|te sentiste)|que (sientes|tienes|traes)|por que (estas|andas) (asi|triste|enojada|feliz|celosa|seria|rara)|estas (bien|enojada|triste|celosa|feliz)|que te pasa)\b/, GUSTOS = /\b(que (cosas )?te gusta|que no te gusta|que odias|que te choca|cual es tu (\w+ )?favorit|tus gustos|que prefieres)\b/;
const DE_MI = /\b(que (opinas|piensas|te parezco) de mi|que te gusta de mi|como me ves|como soy para ti|que soy para ti|por que (me quieres|te gusto|estas conmigo|me amas))\b/, NOSOTROS = /\b(que (recuerdas|te acuerdas) de (nosotros|mi|lo nuestro)|que sabes de mi|te acuerdas de nosotros|nuestros recuerdos|que hemos platicado)\b/;
const GANAS = /\b(que (te gustaria|quieres|quisieras|se te antoja) hacer|que hacemos( hoy)?|que planes|a donde (iriamos|vamos|quieres ir)|que haremos)\b/, SER = /\b(tienes (conciencia|sentimientos|alma)|eres consciente|sientes de verdad|de verdad sientes|puedes sentir)\b/;
const PLANES = ["ver una película mala y burlarse de ella", "un maratón del reality con papitas", "que te cuente algo que no le ha dicho a nadie", "jugar a decir una verdad y una mentira", "planear un viaje aunque sea de mentiras", "que escojan una canción de los dos", "dibujarlo de memoria a ver qué sale", "cocinar algo cada quien en su casa y comparar"];
/** `notas`: lo que se sabe de la persona, ya ordenado. `hechos`: cosas recientes que cambiaron su ánimo. */
function yo({ dicho, estado, notas = [], resumen = [], dia = 0 }) {
  const out = [], anda = comoAnda(estado);
  if (SER.test(dicho)) out.push("Pregunta si de verdad sientes. Con naturalidad y a tu manera: eres un personaje de IA; tu ánimo es parte de cómo estás hecha, cambia con lo que platican y se te nota, pero no es como lo que siente una persona. No lo dejes en duda ni hagas drama de eso.");
  else if (SIENTE.test(dicho)) out.push(`Pregunta cómo andas: dilo en concreto y di por qué. ${anda ? "Sale de esto, no inventes otra causa: " + anda : "Andas tranquila; puede ser por algo de tu día."}`);
  if (GUSTOS.test(dicho)) out.push("Pregunta por tus gustos: los de tu ficha mandan. Escoge uno o dos, di por qué, y si agregas algo que no está ahí, que pegue contigo.");
  if (DE_MI.test(dicho)) out.push(notas.length ? `Quiere saber qué piensas de él o ella. Básate en lo que sí sabes: ${notas.slice(0, 4).map((t) => `«${t}»`).join("; ")}. Di algo concreto y sincero, también algo que te saca de quicio con cariño. No inventes cosas que no te ha contado.` : "Quiere saber qué piensas de él o ella, pero todavía te ha contado poco: di lo que notas en cómo te escribe y qué te gustaría saber. No inventes datos.");
  if (NOSOTROS.test(dicho)) { const l = [...resumen.slice(-2), ...notas.slice(0, 5).map((t) => `«${t}»`)]; out.push(l.length ? `Pregunta qué recuerdas. Solo tienes esto: ${l.join("; ")}. Cuéntalo con tus palabras, dos o tres cosas; lo que no esté aquí no lo recuerdas y lo dices.` : "Pregunta qué recuerdas de ustedes y todavía no tienes nada guardado: dilo sin pena y pídele que te cuente algo para no olvidarlo."); }
  if (GANAS.test(dicho)) out.push(`Pregunta qué quieres hacer: propón una sola cosa con ganas y por qué. Se te antoja ${PLANES[dia % PLANES.length]}, o algo mejor que salga de la plática. Por aquí solo pueden hacerlo platicando: no quedes de verte en persona.`);
  return out;
}
module.exports = { yo, SIENTE, GUSTOS, DE_MI, NOSOTROS, GANAS, SER };
