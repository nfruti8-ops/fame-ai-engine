// El único paso entre la pantalla y la computadora.
"use strict";
const { contextBridge, ipcRenderer } = require("electron");
contextBridge.exposeInMainWorld("puente", { pide: (que, dato) => ipcRenderer.invoke("pide", que, dato), oye: (muestras) => ipcRenderer.send("oye", muestras), alDictar: (f) => { ipcRenderer.on("dictado", (_, x) => f(x)); }, alOir: (f) => { ipcRenderer.on("voz", (_, x) => f(x)); }, alCambiar: (f) => { ipcRenderer.on("estado", (_, x) => f(x)); } });
