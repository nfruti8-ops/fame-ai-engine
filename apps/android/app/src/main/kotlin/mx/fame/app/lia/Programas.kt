package mx.fame.app.lia

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import mx.fame.app.nucleo.Motor

/**
 * Corre un programa en JavaScript, encerrado: una página vacía, sin internet, sin archivos y sin ningún puente hacia la app.
 * Va en un trabajador aparte, que se apaga si tarda o si imprime demasiado. Lo único que sale es el texto que imprime.
 */
class Programas(private val ctx: Context) {
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun correr(codigo: String): String = withContext(Dispatchers.Main) {
        var murio = false; val w = runCatching { WebView(ctx) }.getOrElse { return@withContext "Error: este teléfono no puede correr programas." }
        try {
            w.settings.run { javaScriptEnabled = true; blockNetworkLoads = true; allowFileAccess = false; allowContentAccess = false; domStorageEnabled = false; cacheMode = WebSettings.LOAD_NO_CACHE; setGeolocationEnabled(false) }
            suspendCancellableCoroutine { lista ->
                w.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(v: WebView, u: String?) { if (lista.isActive) lista.resume(Unit) }
                    override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = true
                    override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? = if (r.url.scheme.orEmpty().startsWith("http")) WebResourceResponse("text/plain", "utf-8", 403, "No", emptyMap(), "".byteInputStream()) else null
                    override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { murio = true; if (lista.isActive) lista.resume(Unit); return true }
                }
                w.loadDataWithBaseURL(null, PAGINA, "text/html", "utf-8", null)
            }
            suspend fun js(x: String): String = if (murio) "null" else suspendCancellableCoroutine { r -> w.evaluateJavascript(x) { if (r.isActive) r.resume(it ?: "null") } }
            js("corre(${JsonPrimitive(codigo)})")
            repeat(LIMITE / 100 + 20) { delay(100); if (murio) return@withContext "Error: usó demasiada memoria y se detuvo."; val s = js("fin"); if (s != "null") return@withContext Motor.JSON.parseToJsonElement(s).jsonPrimitive.content }
            "Error: tardó demasiado y se detuvo."
        } finally { w.destroy() }
    }

    companion object {
        const val LIMITE = 5_000
        /** Va antes del programa, todo en un renglón, para que los números de renglón de sus errores salgan bien. */
        private val ANTES = """
            const __s=self.setTimeout.bind(self),__c=self.clearTimeout.bind(self),__pon=self.postMessage.bind(self);let __n=0;const __v=new Set(),__ve=()=>__s(()=>{if(!__v.size)__pon({fin:1})},0);
            const __t=(x)=>{if(typeof x==="string")return x;if(x instanceof Error)return x.name+": "+x.message;if(typeof x==="function"||typeof x==="symbol"||typeof x==="bigint"||x===undefined)return String(x);if(x instanceof Map)return "Map "+JSON.stringify([...x]);if(x instanceof Set)return "Set "+JSON.stringify([...x]);try{return JSON.stringify(x)}catch(e){return String(x)}};
            const __d=(...a)=>{if(++__n>400)throw new Error("imprimió demasiado");__pon({t:a.map(__t).join(" ").slice(0,2000)})};
            self.console={log:__d,info:__d,debug:__d,warn:__d,table:__d,error:(...a)=>__d("(error)",...a),assert:(c,...a)=>{if(!c)__d("(error) no se cumplió:",...a)},time(){},timeEnd(){},group:__d,groupEnd(){},dir:__d};
            self.setTimeout=(f,m,...a)=>{const i=__s(()=>{try{f(...a)}finally{__v.delete(i);__ve()}},m);__v.add(i);return i};self.clearTimeout=(i)=>{__c(i);if(__v.delete(i))__ve()};
            self.setInterval=(f,m,...a)=>{const o={};const g=()=>{o.i=__s(()=>{if(!__v.has(k))return;try{f(...a)}finally{if(__v.has(k))g()}},m)};const k=Math.random();__v.add(k);g();return k};self.clearInterval=(k)=>{if(__v.delete(k))__ve()};self.setImmediate=(f,...a)=>self.setTimeout(f,0,...a);
            self.print=__d;self.module={exports:{}};self.exports=self.module.exports;self.process={argv:[],env:{},exit(){throw new Error("process.exit")},stdout:{write:(x)=>__d(String(x).replace(/\n$/,""))}};self.require=(m)=>{throw new Error("aquí no hay módulos («"+m+"»): usa solo JavaScript")};
            for(const k of ["fetch","XMLHttpRequest","WebSocket","EventSource","importScripts","indexedDB","caches","WebTransport","BroadcastChannel","Worker","SharedWorker"])try{Object.defineProperty(self,k,{value:undefined,configurable:false,writable:false})}catch(e){}
        """.trimIndent().replace(Regex("\n\\s*"), "")
        private val PAGINA = """
            <!doctype html><meta charset="utf-8"><meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'unsafe-inline' 'unsafe-eval' blob:; worker-src blob:; connect-src 'none'">
            <script>
            var fin = null, dicho = [];
            function corre(codigo) {
              var w, acaba = function (error) { if (fin !== null) return; clearTimeout(t); if (w) w.terminate(); if (error) dicho.push(error); fin = dicho.join("\n").slice(0, 6000) || "(no imprimió nada)"; };
              var t = setTimeout(function () { acaba("Error: tardó más de ${LIMITE / 1000} segundos y se detuvo."); }, $LIMITE);
              try { w = new Worker(URL.createObjectURL(new Blob([${JsonPrimitive(ANTES)} + "\n" + codigo + "\n;__ve();"], { type: "text/javascript" }))); } catch (e) { return acaba("Error: " + e.message); }
              w.onmessage = function (e) { if (e.data.fin) acaba(); else dicho.push(e.data.t); };
              w.onerror = function (e) { e.preventDefault(); acaba(/process\.exit/.test(e.message) ? "" : "Error: " + String(e.message || "no se pudo leer el programa").replace(/^Uncaught (Error: )?/, "") + (e.lineno > 1 ? " (renglón " + (e.lineno - 1) + ")" : "")); };
            }
            </script>
        """.trimIndent()
    }
}
