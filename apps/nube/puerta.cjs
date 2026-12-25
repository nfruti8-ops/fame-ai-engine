// La única pieza con red. Pasa bytes entre el puerto y el servidor aislado; todo lo de los chats va cifrado y no tiene la clave.
"use strict";
const net = require("net"), SOCKET = process.env.SOCKET;
const server = net.createServer((a) => {
  const b = net.connect(SOCKET), end = () => { a.destroy(); b.destroy(); };
  a.on("error", end).on("close", end); b.on("error", end).on("close", end);
  a.setTimeout(300000, end); a.pipe(b).pipe(a);
});
server.maxConnections = 64;
server.listen(+process.env.PORT || 8085, "0.0.0.0");
process.on("SIGTERM", () => process.exit(0));
