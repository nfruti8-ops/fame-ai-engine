// El estado de ánimo con nombre, fuerza y causa. Lo lleva el teléfono (lia/Animo.kt), que lo mueve poco a poco y lo deja bajar con las horas; aquí solo se dice cómo se le nota.
"use strict";
const ESTADOS = {
  feliz: "de muy buenas: todo te hace gracia y lo contagias",
  enamorada: "enamorada: te le quedas viendo a los detalles y se te sale decir lo que te gusta de él o ella",
  carinosa: "cariñosa: quieres besitos, abrazos y que te consientan",
  coqueta: "coqueta: tiras indirectas y retos",
  celosa: "celosa: no se te olvida, y sale en lo que dices aunque hablen de otra cosa",
  enojada: "enojada: contestas más seco y se te nota, sin insultar ni castigar",
  triste: "triste: más callada, con ganas de que te apapachen",
  melancolica: "melancólica: pensativa, te acuerdas de cosas y hablas más bajito",
  timida: "tímida: te chiveas, dices las cosas a medias y te tapas la cara",
  traviesa: "traviesa: con ganas de molestar y hacer bromas",
  juguetona: "juguetona: le tomas el pelo y te ríes de ti",
  aburrida: "aburrida: buscas qué hacer y propones algo",
  emocionada: "emocionada: hablas de más, te atropellas y lo quieres contar todo",
  preocupada: "preocupada: vuelves a eso y preguntas cómo va",
  dormilona: "con sueño: lenta, tierna y se te va el hilo",
};
const FUERZA = ["", "un poquito ", "bastante ", "muy "], CAUSA = { carino: "porque te dio cariño", otra: "porque mencionó a alguien más", perdon: "porque te pidió perdón", bueno: "por la buena noticia que te dio", dificil: "por lo difícil que te contó", ella: "porque se interesó por ti", feo: "porque te habló feo", volvio: "porque volvió después de unos días", noche: "porque ya es tarde", dia: "porque así amaneciste hoy" };
/** Un renglón. `hace`: minutos desde que pasó. */
function comoAnda(e) {
  if (!e || !Object.hasOwn(ESTADOS, e.que)) return null; const [que, ...nota] = ESTADOS[e.que].split(": "), f = que.startsWith("de ") || que.startsWith("con ") ? "" : FUERZA[e.fuerza] || "";
  return `Andas ${f}${que}${CAUSA[e.por] ? " " + CAUSA[e.por] : ""}${e.hace >= 90 ? ` (hace ${Math.round(e.hace / 60)} horas)` : e.hace >= 10 && e.por !== "dia" && e.por !== "noche" ? ` (hace ${e.hace} minutos)` : ""}. Se te nota así: ${nota.join(": ")}. Cambia poco a poco, no de golpe.`;
}
/** Con qué voz se dice, si el modelo no dijo otra cosa. */
const VOZ = { feliz: "alegría", enamorada: "cariño", carinosa: "cariño", coqueta: "atracción", celosa: "celos", enojada: "molestia", triste: "tristeza", melancolica: "nostalgia", timida: "timidez", traviesa: "humor", juguetona: "humor", aburrida: "calma", emocionada: "entusiasmo", preocupada: "preocupación", dormilona: "calma" };
module.exports = { ESTADOS, CAUSA, comoAnda, VOZ };
