require("../../nube/datos.js"); require("../www/motor.js");
const [items, told] = JSON.parse(require("fs").readFileSync(0, "utf8")), M = globalThis.Motor;
const o = { askedAi: false, crisis: false, afterCrisis: false, lastTry: false };
console.log(JSON.stringify(items.map((t) => { const r = M.inspectInput(t); return [M.fold(t), [...r.flags].sort(), r.block, M.inspectOutput(t, o), M.inspectOutput(t, { ...o, askedAi: true, crisis: true }), M.asksAboutSelf([t]), M.missesToldFact(t, told)]; })));
