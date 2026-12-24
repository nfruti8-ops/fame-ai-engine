package mx.fame.prueba;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.StatFs;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.ServerSocket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/** Muestra el chat y maneja lo que JavaScript no puede: descargar el modelo y ejecutar llama-server DENTRO del teléfono. */
public class MainActivity extends Activity {
    /** id, archivo, bytes, SHA-256, dirección con revisión fijada. */
    static final String[][] MODELS = {
        {"e4b", "gemma-4-E4B_q4_0-it.gguf", "5154941280", "676c35070db6dbe52f93e9c864ee0fba4eddea94b9c875d9cb10daff453fbaee",
            "https://huggingface.co/google/gemma-4-E4B-it-qat-q4_0-gguf/resolve/4b4a2c1d584be7264f87aac328a1bc739ce81b6c/gemma-4-E4B_q4_0-it.gguf"},
        {"e2b", "gemma-4-E2B_q4_0-it.gguf", "3349516256", "fa401b55b07ee70a54c6dae3903c783a6e65064312529ea57175cb5f8dec6634",
            "https://huggingface.co/google/gemma-4-E2B-it-qat-q4_0-gguf/resolve/675cff42a74c774d6cb76f76d8eacb49b48c9b93/gemma-4-E2B_q4_0-it.gguf"},
    };

    private WebView web;
    private final ExecutorService work = Executors.newSingleThreadExecutor();  // descargar y arrancar, de uno en uno
    private final ExecutorService talk = Executors.newSingleThreadExecutor();  // el modelo atiende una petición a la vez
    private final ArrayDeque<String> log = new ArrayDeque<>();
    private volatile Process server;
    private volatile int port;
    private volatile String key;
    private volatile String running;
    private volatile boolean cancel;
    private volatile boolean busy;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.setBackgroundColor(0xFF16131C);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setAllowFileAccess(false);  // las páginas de assets se abren igual
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String s = r.getUrl().toString();
                if (s.startsWith("tel:")) startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse(s)));  // abre el marcador; llama la persona
                return true;  // nada externo se carga junto al puente
            }
        });
        web.addJavascriptInterface(new Bridge(), "Nativo");
        setContentView(web);
        web.loadUrl("file:///android_asset/www/index.html");
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.atras && window.atras()", r -> { if (!"true".equals(r)) moveTaskToBack(true); });
    }

    @Override
    protected void onDestroy() {
        cancel = true;
        stopServer();
        work.shutdownNow();
        talk.shutdownNow();
        web.destroy();
        super.onDestroy();
    }

    /** Avisa a la página: window.nativo(tipo, datos). */
    private void tell(String type, JSONObject data) {
        String js = "window.nativo(" + JSONObject.quote(type) + "," + data + ")";
        runOnUiThread(() -> web.evaluateJavascript(js, null));
    }

    private static JSONObject obj(Object... kv) {
        try {
            JSONObject o = new JSONObject();
            for (int i = 0; i < kv.length; i += 2) o.put((String) kv[i], kv[i + 1]);
            return o;
        } catch (org.json.JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String[] model(String id) {
        for (String[] m : MODELS) if (m[0].equals(id)) return m;
        throw new IllegalArgumentException("modelo desconocido");
    }

    private File file(String[] m) { return new File(getFilesDir(), m[1]); }

    private File part(String[] m) { return new File(getFilesDir(), m[1] + ".part"); }

    private void awake(boolean on) {
        runOnUiThread(() -> {
            if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        });
    }

    // ---------------------------------------------------------------- descarga

    private void download(String[] m) throws Exception {
        File part = part(m);
        long total = Long.parseLong(m[2]);
        int failures = 0;
        while (part.length() < total) {
            long have = part.length();
            if (new StatFs(getFilesDir().getPath()).getAvailableBytes() < total - have + 300_000_000L)
                throw new IOException("No hay espacio suficiente: faltan " + (total - have) / 1_000_000 + " MB libres.");
            HttpURLConnection c = (HttpURLConnection) new URL(m[4]).openConnection();
            c.setConnectTimeout(20000);
            c.setReadTimeout(30000);
            c.setRequestProperty("Range", "bytes=" + have + "-");
            c.setRequestProperty("Accept-Encoding", "identity");
            try {
                int code = c.getResponseCode();
                if (code != 206 && !(code == 200 && have == 0)) throw new IOException("El servidor del modelo respondió " + code);
                try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(part, true)) {
                    byte[] b = new byte[1 << 17];
                    long shown = 0;
                    for (int n; (n = in.read(b)) > 0; ) {
                        if (cancel) return;
                        out.write(b, 0, n);
                        have += n;
                        failures = 0;
                        if (System.currentTimeMillis() - shown > 500) {
                            shown = System.currentTimeMillis();
                            tell("descarga", obj("hecho", have, "total", total));
                        }
                    }
                }
            } catch (IOException e) {  // se cortó la red: continúa donde se quedó
                if (++failures > 8) throw new IOException("Se cortó la descarga (" + e.getMessage() + "). Toca otra vez y sigue donde se quedó.");
                Thread.sleep(2000L * failures);
            } finally {
                c.disconnect();
            }
        }
        tell("verificando", new JSONObject());
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(part)) {
            byte[] b = new byte[1 << 20];
            for (int n; (n = in.read(b)) > 0; ) {
                if (cancel) return;
                sha.update(b, 0, n);
            }
        }
        StringBuilder hex = new StringBuilder();
        for (byte x : sha.digest()) hex.append(String.format("%02x", x));
        if (!hex.toString().equals(m[3])) {
            part.delete();
            throw new IOException("El archivo llegó dañado y se borró. Descárgalo otra vez.");
        }
        if (!part.renameTo(file(m))) throw new IOException("No se pudo guardar el modelo.");
    }

    // ---------------------------------------------------------------- modelo

    private void stopServer() {
        Process p = server;
        server = null;
        if (p != null) p.destroyForcibly();
    }

    private void startServer(String[] m) throws Exception {
        if (server != null && server.isAlive() && m[0].equals(running)) return;
        stopServer();  // cambió de modelo
        running = m[0];
        String libs = getApplicationInfo().nativeLibraryDir;
        try (ServerSocket s = new ServerSocket(0)) { port = s.getLocalPort(); }
        byte[] r = new byte[24];
        new SecureRandom().nextBytes(r);
        StringBuilder k = new StringBuilder();
        for (byte x : r) k.append(String.format("%02x", x));
        key = k.toString();  // cambia en cada arranque: otra app del teléfono no puede usar el modelo
        int threads = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() - 2));
        ProcessBuilder b = new ProcessBuilder(libs + "/libllama-server.so", "-m", file(m).getPath(), "--host", "127.0.0.1", "--port", "" + port,
            "-c", "4096", "-np", "1", "-t", "" + threads, "-ub", "256", "--swa-full", "--reasoning", "off", "--cache-ram", "0", "--no-mmproj",
            "--no-webui", "--no-slots", "-fit", "off");
        Map<String, String> env = b.environment();
        env.put("LD_LIBRARY_PATH", libs);
        env.put("LLAMA_API_KEY", key);
        env.put("HOME", getFilesDir().getPath());
        env.put("TMPDIR", getCacheDir().getPath());
        b.directory(new File(libs)).redirectErrorStream(true);
        Process p = b.start();
        server = p;
        new Thread(() -> {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                for (String l; (l = in.readLine()) != null; ) synchronized (log) {
                    log.add(l);
                    if (log.size() > 80) log.poll();
                }
            } catch (IOException ignored) { }
            if (server == p) {
                server = null;
                tell("caido", new JSONObject());
            }
        }, "registro").start();
        for (int i = 0; i < 480 && p.isAlive(); i++) {
            if (cancel) return;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/health").openConnection(Proxy.NO_PROXY);
                c.setConnectTimeout(1000);
                c.setReadTimeout(2000);
                int code = c.getResponseCode();
                c.disconnect();
                if (code == 200) return;
            } catch (IOException ignored) { }
            Thread.sleep(500);
        }
        stopServer();
        throw new IOException("El modelo no pudo arrancar en este teléfono. Puede faltarle memoria: cierra otras apps o usa el ligero.");
    }

    private String chat(String body) throws IOException {
        if (server == null) throw new IOException("El modelo está apagado");
        HttpURLConnection c = (HttpURLConnection) new URL("http://127.0.0.1:" + port + "/v1/chat/completions").openConnection(Proxy.NO_PROXY);
        c.setConnectTimeout(5000);
        c.setReadTimeout(600000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("Authorization", "Bearer " + key);
        try {
            c.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
            int code = c.getResponseCode();
            StringBuilder s = new StringBuilder();
            try (BufferedReader in = new BufferedReader(new InputStreamReader(code < 400 ? c.getInputStream() : c.getErrorStream(), StandardCharsets.UTF_8))) {
                for (String l; (l = in.readLine()) != null; ) s.append(l).append('\n');
            }
            if (code != 200) throw new IOException("El modelo respondió " + code);
            return s.toString();
        } finally {
            c.disconnect();
        }
    }

    /** Lo único que la página puede pedirle al teléfono. */
    class Bridge {
        @JavascriptInterface
        public String estado() {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(mi);
            JSONObject have = new JSONObject();
            try {
                for (String[] m : MODELS) have.put(m[0], obj("listo", file(m).exists(), "parcial", part(m).length(), "total", Long.parseLong(m[2])));
            } catch (org.json.JSONException e) { throw new IllegalStateException(e); }
            return obj("ram", mi.totalMem, "libre", new StatFs(getFilesDir().getPath()).getAvailableBytes(), "modelos", have,
                "arm64", android.os.Build.SUPPORTED_64_BIT_ABIS.length > 0, "encendido", server != null, "ocupado", busy).toString();
        }

        /** Descarga si hace falta y enciende el modelo. */
        @JavascriptInterface
        public void preparar(String id) {
            String[] m = model(id);
            if (busy) return;
            busy = true;
            cancel = false;
            work.execute(() -> {
                awake(true);
                try {
                    if (!file(m).exists()) download(m);
                    if (cancel) { tell("pausado", new JSONObject()); return; }
                    tell("encendiendo", new JSONObject());
                    startServer(m);
                    if (cancel) tell("pausado", new JSONObject()); else tell("listo", new JSONObject());
                } catch (Exception e) {
                    tell("error", obj("mensaje", String.valueOf(e.getMessage())));
                } finally {
                    busy = false;
                    awake(false);
                }
            });
        }

        @JavascriptInterface
        public void pausar() { cancel = true; }

        @JavascriptInterface
        public void borrar(String id) {
            cancel = true;
            stopServer();
            file(model(id)).delete();
            part(model(id)).delete();
        }

        @JavascriptInterface
        public void pedir(int n, String body) {
            talk.execute(() -> {
                awake(true);
                try {
                    tell("respuesta", obj("n", n, "texto", chat(body)));
                } catch (Exception e) {
                    tell("respuesta", obj("n", n, "error", String.valueOf(e.getMessage())));
                } finally {
                    awake(false);
                }
            });
        }

        @JavascriptInterface
        public String registro() {
            synchronized (log) { return String.join("\n", log); }
        }
    }
}
