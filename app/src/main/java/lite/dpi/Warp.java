package lite.dpi;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.net.VpnService;
import android.os.Bundle;
import android.webkit.*;
import android.widget.*;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;

public class Warp extends Activity {
    private static final String HOST = "warp-gen.cyb-portal.org";
    // Перехватывает конфиг, когда сайт скачивает или копирует его
    private static final String HOOK = "(function(){if(window.lite)return;window.lite=1;"
            + "var s=function(t){if(typeof t=='string'&&t.indexOf('[Interface]')>=0)Lite.save(t)};"
            + "var B=Blob;window.Blob=function(p,o){s((p||[]).filter(function(x){return typeof x=='string'}).join(''));return new B(p,o)};"
            + "window.Blob.prototype=B.prototype;var c=navigator.clipboard;"
            + "if(c){var w=c.writeText.bind(c);c.writeText=function(t){s(t);return w(t)}}})()";
    private SharedPreferences prefs;
    private WebView web;

    @Override protected void onCreate(Bundle state) {
        prefs = getSharedPreferences("s", 0);
        int t = prefs.getInt("theme", 0);
        setTheme(t == 1 ? android.R.style.Theme_DeviceDefault_Light_NoActionBar
                : t == 2 ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_DayNight);
        super.onCreate(state);
        list();
    }

    private File dir() {
        File d = new File(getFilesDir(), "warp");
        d.mkdirs();
        return d;
    }

    private Button button(LinearLayout l, String text, Runnable run) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(v -> run.run());
        l.addView(b);
        return b;
    }

    private void list() {
        web = null;
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(32, 96, 32, 32);
        button(l, "Сгенерировать на сайте", this::browse);
        button(l, "Вставить конфиг из буфера", () -> {
            ClipData d = getSystemService(ClipboardManager.class).getPrimaryClip();
            String text = d == null ? "" : String.valueOf(d.getItemAt(0).coerceToText(this));
            if (text.contains("[Interface]")) save(text);
            else Toast.makeText(this, "В буфере нет конфига", Toast.LENGTH_SHORT).show();
            list();
        });
        TextView hint = new TextView(this);
        hint.setText("Нажми, чтобы выбрать. Удерживай, чтобы удалить.");
        l.addView(hint);
        row(l, "Обход DPI (без WARP)", "");
        File[] files = dir().listFiles();
        Arrays.sort(files);
        for (File f : files) {
            row(l, f.getName(), f.getName()).setOnLongClickListener(v -> {
                new AlertDialog.Builder(this).setMessage("Удалить " + f.getName() + "?")
                        .setPositiveButton("Удалить", (d, w) -> {
                            if (prefs.getString("warp", "").equals(f.getName())) {
                                Net.stop(this);
                                prefs.edit().putString("warp", "").apply();
                            }
                            f.delete();
                            list();
                        }).show();
                return true;
            });
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(l);
        setContentView(scroll);
    }

    private Button row(LinearLayout l, String title, String name) {
        String mark = prefs.getString("warp", "").equals(name) ? "●  " : "○  ";
        return button(l, mark + title, () -> {
            prefs.edit().putString("warp", name).apply();
            if (Net.on() && VpnService.prepare(this) == null) Net.start(this);
            list();
        });
    }

    private void browse() {
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.addJavascriptInterface(this, "Lite");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return !HOST.equals(r.getUrl().getHost());
            }
            @Override public void onPageFinished(WebView v, String url) {
                v.evaluateJavascript(HOOK, null);
            }
        });
        web.loadUrl("https://" + HOST + "/warp-generator");
        setContentView(web);
    }

    @JavascriptInterface public synchronized void save(String text) {
        if (!text.contains("[Interface]") || !text.contains("PrivateKey")) return;
        try {
            for (File f : dir().listFiles())
                if (new String(Files.readAllBytes(f.toPath())).equals(text)) return;
            int n = 1;
            while (new File(dir(), "WARP " + n).exists()) n++;
            String name = "WARP " + n;
            Files.write(new File(dir(), name).toPath(), text.getBytes());
            runOnUiThread(() -> Toast.makeText(this, "Добавлено: " + name, Toast.LENGTH_SHORT).show());
        } catch (Exception e) {
            runOnUiThread(() -> Toast.makeText(this, "Не сохранилось", Toast.LENGTH_SHORT).show());
        }
    }

    @Override public void onBackPressed() {
        if (web != null) list(); else super.onBackPressed();
    }
}
