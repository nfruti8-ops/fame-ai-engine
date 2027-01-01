// Cómo le dice de cariño. Lo escoge el programa, no el modelo: así no repite siempre el mismo ni lo mete en cada mensaje.
"use strict";
const TIERNO = ["mi amor", "amorcito", "corazón", "mi vida", "mi cielo", "bebé", "corazoncito", "amolcito", "colazoncito"], DE = {
  el: { juego: ["papi", "papito", "nene", "mi rey", "papi", "precioso"], tierno: [...TIERNO, "mi niño"] },
  ella: { juego: ["mami", "nena", "mi reina", "preciosa", "mamacita"], tierno: [...TIERNO, "mi niña"] },
  neutro: { juego: ["bebé", "corazón", "mi amor"], tierno: TIERNO },
};
const TODOS = [...new Set(Object.values(DE).flatMap((x) => [...x.juego, ...x.tierno]))].sort((a, b) => b.length - a.length), sin = (t) => t.toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "");
const HAY = new RegExp(`(?<![a-zñ])(?:${TODOS.map(sin).join("|")}|amor)(?![a-zñ])`, "g");
/** Qué apodos ha usado, turno por turno, del más reciente al más viejo. */
const usados = (turnos) => turnos.map((t) => sin(t).match(HAY) || []).reverse();
/**
 * El de esta vez, o "" si ahora no toca. `suyos`: lo que ella dijo en cada turno, del más viejo al más nuevo. `cada`: 0 nunca, 1 a veces, 2 seguido.
 * Nunca dos turnos seguidos (salvo en «seguido»), y el que menos ha usado.
 */
function apodo({ de = "neutro", cada = 1, suyos = [], juego = false, azar = 0 }) {
  if (!cada || !DE[de]) return ""; const u = usados(suyos), hace = u.findIndex((l) => l.length); if (hace >= 0 && hace < (cada === 2 ? 1 : 2)) return ""; if (cada === 1 && hace < 0 && suyos.length && azar % 3 === 2) return "";
  const l = [...new Set(DE[de][juego ? "juego" : "tierno"])], vez = (x) => { const i = u.findIndex((y) => y.includes(sin(x))); return i < 0 ? 99 : i; }, max = Math.max(...l.map(vez)), libres = l.filter((x) => vez(x) >= (max === 99 ? 99 : max - 3)); return libres[azar % libres.length];
}
module.exports = { apodo, usados, DE, TODOS };
