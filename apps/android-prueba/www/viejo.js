// JavaScript antiguo a propósito: si el navegador interno no entendió app.js, lo dice en vez de dejar la pantalla en blanco.
var app = document.getElementById("app");
if (!app.firstChild) {
  app.style.padding = "24px";
  app.textContent = "Tu teléfono tiene un componente desactualizado. Abre Play Store, busca «Android System WebView», actualízalo y vuelve a abrir esta app.";
}
