package mx.fame.prueba;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.inputmethod.InputMethodManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.File;

/** Muestra el chat. La IA está en el servidor: aquí no hay modelo, claves ni permisos aparte de Internet. */
public class MainActivity extends Activity {
    private WebView web;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        // La versión 0.1 guardaba aquí el modelo (3 a 5 GB) y ya no se usa.
        File[] old = getFilesDir().listFiles((d, n) -> n.startsWith("gemma-4-") && (n.endsWith(".gguf") || n.endsWith(".gguf.part")));
        if (old != null) for (File f : old) f.delete();

        web = new WebView(this);
        web.setBackgroundColor(0xFF16131C);
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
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
        web.requestFocus();
        web.loadUrl("file:///android_asset/www/index.html");
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.atras && window.atras()", r -> { if (!"true".equals(r)) moveTaskToBack(true); });
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }

    /** Lo único que la página puede pedirle al teléfono. */
    private class Bridge {
        @JavascriptInterface
        public void teclado() {
            runOnUiThread(() -> {
                web.requestFocus();
                getSystemService(InputMethodManager.class).showSoftInput(web, 0);
            });
        }

        /** Solo cuando la persona toca «Pegar». */
        @JavascriptInterface
        public String pegar() {
            ClipData c = getSystemService(ClipboardManager.class).getPrimaryClip();
            CharSequence t = c == null || c.getItemCount() == 0 ? null : c.getItemAt(0).coerceToText(MainActivity.this);
            return t == null ? "" : t.toString();
        }
    }
}
