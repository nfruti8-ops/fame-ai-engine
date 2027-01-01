// «Di esto en audio: te amo, papi». Lo que pide que diga, palabra por palabra, y con qué tono. No pasa por el modelo: así no lo cambia, no lo resume ni le agrega nada.
"use strict";
const sin = (t) => t.toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "");
const TONOS = [[/\b(coquet[oa]|seductora|sensual|picara)\b/, "atracción"], [/\b(tiern[oa]|cariños[oa]|carinos[oa]|dulce|amoros[oa]|con amor|romantic[oa])\b/, "cariño"], [/\b(enojad[oa]|molest[oa]|furios[oa])\b/, "molestia"], [/\b(celos[oa])\b/, "celos"], [/\b(triste|llorando)\b/, "tristeza"], [/\b(timid[oa]|penos[oa]|con pena)\b/, "timidez"], [/\b(feliz|alegre|content[oa]|riendote|con risa)\b/, "alegría"], [/\b(emocionad[oa]|con emocion|con ganas|gritando)\b/, "entusiasmo"], [/\b(seri[oa]|tranquil[oa]|calmad[oa])\b/, "calma"], [/\b(bajito|susurrando|en secreto|al oido|con sueño|con sueno)\b/, "calma", true]];
const tonoDe = (t) => { const s = sin(t).match(/\b(?:voz|tono|dilo|dimelo|hazlo|modo|toda|asi|muy|bien|como|con|gritando|susurrando|bajito|al oido)\b.*/)?.[0] || ""; const x = TONOS.find(([r]) => r.test(s)); return x ? { siente: x[1], suave: !!x[2] } : null; };
const MANDA = /\b(di|dime|dilo|repite|repiteme|repitelo|lee|leeme|lelo|leelo|graba|grabame|manda|mandame|haz|hazme|quiero|contesta|pon|dices|digas|diga|diciendo)\b/, VOZ = /\b(audio|audios|audito|nota de voz|voz|en voz alta)\b/, FIEL = /\b(exact[oa]|exactamente|tal cual|literal|literalmente|textual|textualmente|palabra por palabra|sin cambiar nada|di esto|dime esto|graba esto|grabame esto|repite esto|lee esto|leeme esto|con esas palabras|estas palabras)\b/;
/** Empieza como algo que se dice, no como algo que se cuenta: «diciendo te amo», no «diciendo lo que sientes». */
const SE_DICE = /^(te (amo|quiero|adoro|extraño|extrano|necesito|deseo|mando|perdono)|hola|buen[oa]s (dias|tardes|noches)|feliz|gracias|perdon|felicidades|mi (amor|vida|cielo|rey|niño|nino)|amor|papi|papito|bebe|nene|corazon|eres|soy tuya|ya te|ven|no te (vayas|olvides|preocupes)|descansa|duerme|animo|que (te vaya|tengas|descanses|sueñes|suenes))\b/;
const pela = (t) => t.replace(/^[\s«"“”'‘’:,.\-–]+|[\s»"“”'‘’]+$/g, "").trim();
/** Lo que dice cómo decirlo, no qué decir. Después de dos puntos todo cuenta, menos el tono; entre comillas no se quita nada. */
const TONO = /[\s,.;]+(?:y )?(?:(?:dilo|dímelo|dimelo) (?:con|en|muy|bien|toda|como|bajito|susurrando|\p{L}+[oa])|con (?:una )?voz|con tono|en tono)(?![\p{L}])[^.!?]*[.!?\s]*$/iu;
const COLA = /[\s,.;]+(?:(?:pero |y )?(?:dilo|dímelo|dimelo|con (?:una |tu )?voz|con tono|en tono|en (?:un )?audio|en (?:una )?nota de voz|por audio|por ?fa(?:vor|vorcito)?|plis|por favor)|(?:pero |y )(?:que sea )?(?:muy |bien |algo )?(?:cort|larg)[oa]\p{L}*)(?![\p{L}])[^.!?]*[.!?\s]*$/iu;
/** { dice, siente, suave } o null. `enAudio`: el teléfono ya entendió que quiere un audio. */
function literal(texto, enAudio = true) {
  if (!enAudio || texto.length > 900) return null; const t = sin(texto);
  const con = (x, resto, cola = null) => { let d = pela(x); const k = cola?.exec(d); if (k && k.index > 0) { resto += " " + k[0]; d = pela(d.slice(0, k.index)); } return /[\p{L}\p{N}]/u.test(d) && d.length <= 700 ? { dice: d.replace(/\s*\n+\s*/g, " "), ...(tonoDe(resto) || {}) } : null; };
  const i = texto.indexOf(":"); if (i > 0 && i < 160) { const antes = sin(texto.slice(0, i)); if (MANDA.test(antes) && (VOZ.test(antes) || FIEL.test(antes)) && !/\d$/.test(antes)) return con(texto.slice(i + 1), texto.slice(0, i), TONO); }
  const q = /[«"“]([^«»"“”]{1,700})[»"”]/.exec(texto); if (q && MANDA.test(t) && (VOZ.test(t) || FIEL.test(t))) return con(q[1], texto.replace(q[0], " "));
  const d = /\b(?:diciendo(?:me|le)?|(?:que |donde |en (?:el|la) que )?(?:me |le )?dig[aá]s?|di|dime|repite|repíteme)\s+(?:en (?:un |una )?(?:audio|nota de voz)[,: ]+)?(?:exactamente |tal cual |literal(?:mente)? |textual(?:mente)? |esto[, ]+)*([^]+)$/iu.exec(texto);
  if (d && (FIEL.test(t) || SE_DICE.test(sin(pela(d[1])))) && !/^(que|lo que|algo|cuanto|como|por que|quien|todo)\b/.test(sin(pela(d[1])))) return con(d[1].replace(/\s+(exactamente|tal cual|literal(mente)?|textual(mente)?)\s*$/i, ""), texto.slice(0, d.index) + " " + (/(exactamente|tal cual)/i.exec(d[1])?.[0] || ""), COLA);
  return null;
}
module.exports = { literal, tonoDe };
