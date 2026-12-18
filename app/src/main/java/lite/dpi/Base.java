package lite.dpi;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;

// Общая основа экранов: палитра светлой/тёмной темы и маленькие помощники для интерфейса
abstract class Base extends Activity {
    SharedPreferences prefs;
    boolean dark;
    int bg, card, ink, accent, on;
    ScrollView scroll;

    @Override protected void onCreate(Bundle state) {
        prefs = getSharedPreferences("s", 0);
        palette();
        setTheme(dark ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
        super.onCreate(state);
        style();
    }

    void palette() {
        int t = prefs.getInt("theme", 0);
        int night = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        dark = t == 2 || t == 0 && night == Configuration.UI_MODE_NIGHT_YES;
        bg = dark ? 0xFF0F1230 : 0xFFEEF1FB;
        card = dark ? 0xFF1A1E45 : 0xFFFFFFFF;
        ink = dark ? 0xFFEEF0FF : 0xFF161A3A;
        accent = dark ? 0xFF7C6CFF : 0xFF5B4BFF;
        on = dark ? 0xFF2EE6C5 : 0xFF00A892;
    }

    void style() {
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        getWindow().getDecorView().setSystemUiVisibility(dark ? 0 : 0x2010);
    }

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(ink);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(12), 0, dp(12));
        return t;
    }

    Drawable shape(int color, int radius) {
        GradientDrawable g = new GradientDrawable(), mask = new GradientDrawable();
        g.setColor(color);
        mask.setColor(Color.BLACK);
        g.setCornerRadius(dp(radius));
        mask.setCornerRadius(dp(radius));
        return new RippleDrawable(ColorStateList.valueOf(0x33808080), g, mask);
    }

    TextView button(String s, boolean primary, Runnable run) {
        TextView t = text(s, 16);
        t.setTextColor(primary ? Color.WHITE : ink);
        t.setBackground(shape(primary ? accent : card, 16));
        t.setPadding(dp(16), dp(14), dp(16), dp(14));
        t.setOnClickListener(v -> run.run());
        return t;
    }

    // Страница с заголовком и прокруткой; возвращает контейнер для содержимого
    LinearLayout page(String title) {
        LinearLayout root = column();
        root.setBackgroundColor(bg);
        TextView bar = text("‹   " + title, 22);
        bar.setGravity(Gravity.START);
        bar.setPadding(dp(20), dp(18), dp(20), dp(10));
        bar.setOnClickListener(v -> finish());
        root.addView(bar);
        LinearLayout body = column();
        body.setPadding(dp(16), 0, dp(16), dp(32));
        scroll = new ScrollView(this);
        scroll.addView(body);
        root.addView(scroll);
        setContentView(root);
        return body;
    }

    String strategy() {
        return (prefs.getBoolean("tlsrec", true) ? "tls " + prefs.getInt("tlsPos", 1)
                + (prefs.getBoolean("tlsSni", true) ? "+s" : "") + " · " : "")
                + (prefs.getInt("method", 0) == 1 ? "oob " : "split ") + prefs.getInt("pos", 1)
                + (prefs.getBoolean("posSni", false) ? "+s" : "");
    }
}
