package lite.dpi;

import android.app.AlertDialog;
import android.content.*;
import android.net.VpnService;
import android.os.Bundle;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;

public class Warp extends Base {
    private static final String HOST = "warp-gen.cyb-portal.org";
    // Перехватывает конфиг, когда сайт скачивает или копирует его
    private static final String HOOK = "(function(){if(window.lite)return;window.lite=1;"
            + "var s=function(t){if(typeof t=='string'&&t.indexOf('[Interface]')>=0)Lite.save(t)};"
            + "var B=Blob;window.Blob=function(p,o){s((p||[]).filter(function(x){return typeof x=='string'}).join(''));return new B(p,o)};"
            + "window.Blob.prototype=B.prototype;var c=navigator.clipboard;"
            + "if(c){var w=c.writeText.bind(c);c.writeText=function(t){s(t);return w(t)}}})()";
    private WebView web;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        list();
    }

    private File dir() {
        File d = new File(getFilesDir(), "warp");
        d.mkdirs();
        return d;
    }

    private void list() {
        web = null;
        LinearLayout l = page("Профили");
        LinearLayout actions = new LinearLayout(this);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, -2, 1);
        half.setMargins(dp(4), 0, dp(4), 0);
        actions.addView(button("＋  С сайта", true, this::browse), half);
        actions.addView(button("Из буфера", false, () -> {
            ClipData d = getSystemService(ClipboardManager.class).getPrimaryClip();
            String text = d == null ? "" : String.valueOf(d.getItemAt(0).coerceToText(this));
            if (text.contains("[Interface]")) save(text);
            else Toast.makeText(this, "В буфере нет конфига", Toast.LENGTH_SHORT).show();
            list();
        }), half);
        l.addView(actions);
        item(l, "Обход DPI", strategy(), null);
        File[] files = dir().listFiles();
        Arrays.sort(files);
        for (File f : files) item(l, f.getName(), endpoint(f), f);
        if (files.length == 0) {
            TextView hint = text("Профилей пока нет.\nСгенерируй WARP на сайте — он появится здесь.", 14);
            hint.setAlpha(.6f);
            l.addView(hint);
        }
    }

    private void item(LinearLayout l, String title, String sub, File f) {
        String name = f == null ? "" : f.getName();
        boolean sel = prefs.getString("warp", "").equals(name);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(10), dp(6), dp(10));
        row.setBackground(shape(sel ? (dark ? 0x447C6CFF : 0x335B4BFF) : card, 20));
        row.setOnClickListener(v -> {
            prefs.edit().putString("warp", name).apply();
            if (Net.on() && VpnService.prepare(this) == null) Net.start(this);
            list();
        });
        TextView mark = text(sel ? "●" : "○", 20);
        mark.setTextColor(sel ? accent : ink);
        mark.setPadding(0, 0, dp(14), 0);
        LinearLayout info = column();
        TextView a = text(title, 17), b = text(sub, 13);
        a.setGravity(Gravity.START);
        b.setGravity(Gravity.START);
        a.setPadding(0, 0, 0, 0);
        b.setPadding(0, dp(2), 0, 0);
        b.setAlpha(.6f);
        info.addView(a);
        info.addView(b);
        row.addView(mark);
        row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        if (f != null) {
            row.addView(icon("✎", () -> rename(f)));
            row.addView(icon("🗑", () -> remove(f)));
        }
        LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(-1, -2);
        m.topMargin = dp(10);
        l.addView(row, m);
    }

    private TextView icon(String glyph, Runnable run) {
        TextView t = text(glyph, 20);
        t.setPadding(dp(12), dp(8), dp(12), dp(8));
        t.setOnClickListener(v -> run.run());
        return t;
    }

    private String endpoint(File f) {
        try {
            for (String s : new String(Files.readAllBytes(f.toPath())).split("\n"))
                if (s.trim().startsWith("Endpoint")) return s.substring(s.indexOf('=') + 1).trim();
        } catch (Exception ignored) { }
        return "";
    }

    private void rename(File f) {
        EditText e = new EditText(this);
        e.setText(f.getName());
        new AlertDialog.Builder(this).setTitle("Название").setView(e)
                .setPositiveButton("Готово", (d, w) -> {
                    String n = e.getText().toString().trim().replace("/", "");
                    File g = new File(dir(), n);
                    if (!n.isEmpty() && !g.exists() && f.renameTo(g)) {
                        if (prefs.getString("warp", "").equals(f.getName())) prefs.edit().putString("warp", n).apply();
                        list();
                    } else {
                        Toast.makeText(this, "Такое имя нельзя", Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    private void remove(File f) {
        new AlertDialog.Builder(this).setMessage("Удалить «" + f.getName() + "»?")
                .setPositiveButton("Удалить", (d, w) -> {
                    if (prefs.getString("warp", "").equals(f.getName())) {
                        Net.stop(this);
                        prefs.edit().putString("warp", "").apply();
                    }
                    f.delete();
                    list();
                }).setNegativeButton("Отмена", null).show();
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
