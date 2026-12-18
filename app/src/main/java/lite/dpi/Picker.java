package lite.dpi;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

// Подбор стратегии: пробует готовые наборы настроек на сайтах и показывает, какие работают
public class Picker extends Base {
    static final String HOSTS = "www.youtube.com\ni.ytimg.com\ndiscord.com\ngateway.discord.gg";
    private static final String[] KEYS = {"method", "pos", "posSni", "tlsrec", "tlsPos", "tlsSni", "delay"};
    private static final String[] NAMES = {"TLS 1+SNI · split 1", "Только TLS 1+SNI", "Только split 1",
            "split 1+SNI", "TLS 1+SNI · OOB 1", "OOB 1+SNI", "TLS 3+SNI · split 2", "TLS 5 · split 1+SNI",
            "split 3 · задержка 30"};
    // метод, позиция, от SNI, TLS-запись, TLS-позиция, TLS от SNI, задержка
    private static final int[][] SET = {{0, 1, 0, 1, 1, 1, 5}, {0, 0, 0, 1, 1, 1, 0}, {0, 1, 0, 0, 1, 1, 5},
            {0, 1, 1, 0, 1, 1, 5}, {1, 1, 0, 1, 1, 1, 5}, {1, 1, 1, 0, 1, 1, 5}, {0, 2, 0, 1, 3, 1, 10},
            {0, 1, 1, 1, 5, 0, 10}, {0, 3, 0, 0, 1, 1, 30}};
    private final TextView[] rows = new TextView[NAMES.length];
    private final int[] score = new int[NAMES.length];
    private boolean busy, done;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout l = page("Подбор");
        TextView info = text("Включи обход DPI и нажми «Начать». Приложение проверит стратегии на сайтах "
                + "из списка (Списки → Сайты для подбора) и покажет, какие работают. Нажми на результат, чтобы применить.", 14);
        info.setAlpha(.7f);
        info.setGravity(Gravity.START);
        l.addView(info);
        l.addView(button("Начать подбор", true, this::start));
        for (int i = 0; i < rows.length; i++) {
            int n = i;
            rows[i] = text("", 15);
            rows[i].setGravity(Gravity.START);
            rows[i].setPadding(dp(16), dp(12), dp(16), dp(12));
            rows[i].setBackground(shape(card, 18));
            rows[i].setOnClickListener(v -> apply(n));
            show(i, "");
            LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(-1, -2);
            m.topMargin = dp(8);
            l.addView(rows[i], m);
        }
    }

    private void show(int n, String result) {
        rows[n].setText((n + 1) + ". " + NAMES[n] + (result.isEmpty() ? "" : "\n" + result));
    }

    private void apply(int n) {
        if (!done) return;
        put(SET[n]);
        Toast.makeText(this, "Применено: " + NAMES[n], Toast.LENGTH_SHORT).show();
    }

    private void put(int[] v) {
        SharedPreferences.Editor e = prefs.edit();
        for (int i = 0; i < KEYS.length; i++)
            if (i == 2 || i == 3 || i == 5) e.putBoolean(KEYS[i], v[i] == 1); else e.putInt(KEYS[i], v[i]);
        e.commit();
    }

    private int[] cur() {
        int[] v = new int[KEYS.length];
        for (int i = 0; i < v.length; i++)
            v[i] = i == 2 || i == 3 || i == 5 ? (prefs.getBoolean(KEYS[i], SET[0][i] == 1) ? 1 : 0)
                    : prefs.getInt(KEYS[i], SET[0][i]);
        return v;
    }

    private void start() {
        if (!Vpn.running || Vpn.port == 0 || Net.warp) {
            Toast.makeText(this, "Сначала включи обход DPI (профиль без WARP)", Toast.LENGTH_LONG).show();
            return;
        }
        if (busy) return;
        busy = true;
        done = false;
        String[] hosts = prefs.getString("testHosts", HOSTS).trim().split("\\s+");
        int[] saved = cur();
        new Thread(() -> {
            ExecutorService pool = Executors.newFixedThreadPool(4);
            try {
                for (int i = 0; i < SET.length; i++) {
                    int n = i;
                    put(SET[i]);
                    runOnUiThread(() -> show(n, "проверяю…"));
                    List<Future<Boolean>> tests = new ArrayList<>();
                    for (String h : hosts) tests.add(pool.submit(() -> reach(h)));
                    int ok = 0;
                    for (Future<Boolean> t : tests) if (t.get()) ok++;
                    score[i] = ok;
                    String text = ok + " из " + hosts.length;
                    runOnUiThread(() -> show(n, text));
                }
            } catch (Exception ignored) { }
            pool.shutdown();
            put(saved);
            busy = false;
            done = true;
            runOnUiThread(this::best);
        }).start();
    }

    private void best() {
        int b = 0;
        for (int i = 1; i < score.length; i++) if (score[i] > score[b]) b = i;
        if (score[b] > 0) {
            rows[b].setBackground(shape(dark ? 0x447C6CFF : 0x335B4BFF, 18));
            show(b, "★ " + score[b] + " — лучшая, нажми чтобы применить");
        }
    }

    private boolean reach(String host) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL("https://" + host).openConnection(
                    new Proxy(Proxy.Type.HTTP, new InetSocketAddress("127.0.0.1", Vpn.port)));
            c.setConnectTimeout(4000);
            c.setReadTimeout(4000);
            c.setRequestMethod("HEAD");
            c.setRequestProperty("Connection", "close");
            c.setInstanceFollowRedirects(false);
            c.getResponseCode();
            c.disconnect();
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
