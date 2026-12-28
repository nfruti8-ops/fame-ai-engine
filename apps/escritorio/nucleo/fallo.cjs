/** Algo que se le puede decir a la persona tal cual. `codigo` es el del servidor; 0 si no hubo conexión. */
"use strict";
class Fallo extends Error { constructor(texto, codigo = 0) { super(texto); this.codigo = codigo; } }
module.exports = { Fallo, fallo: (t, c) => new Fallo(t, c) };
