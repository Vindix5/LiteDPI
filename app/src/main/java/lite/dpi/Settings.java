package lite.dpi;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.*;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.*;
import java.util.*;

public class Settings extends Activity {
    private SharedPreferences prefs;
    private ScrollView scroll;

    @Override protected void onCreate(Bundle state) {
        prefs = getSharedPreferences("s", 0);
        int t = prefs.getInt("theme", 0);
        setTheme(t == 1 ? android.R.style.Theme_DeviceDefault_Light_NoActionBar
                : t == 2 ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_DayNight);
        super.onCreate(state);
        setTitle("Настройки");
        draw();
    }

    private void draw() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(40, 24, 40, 80);
        head(l, "Оформление");
        choice(l, "Тема", "theme", "Как в системе", "Светлая", "Тёмная");
        head(l, "Обход DPI");
        toggle(l, "Обходить HTTP", "http", true);
        toggle(l, "Обходить HTTPS", "https", true);
        choice(l, "Метод разреза", "method", "Split", "OOB");
        input(l, "Позиция разреза", "pos", "1", true);
        toggle(l, "Считать от имени сайта (SNI)", "posSni", false);
        input(l, "Символ OOB", "oob", "a", false);
        toggle(l, "Делить TLS-запись", "tlsrec", true);
        input(l, "Позиция TLS-разреза", "tlsPos", "1", true);
        toggle(l, "TLS-разрез от имени сайта (SNI)", "tlsSni", true);
        input(l, "Задержка между частями, мс", "delay", "5", true);
        toggle(l, "HTTP: Host в смешанном регистре", "hmix", false);
        toggle(l, "HTTP: домен в смешанном регистре", "dmix", false);
        toggle(l, "HTTP: убрать пробел после Host:", "rmspace", false);
        head(l, "Сайты");
        choice(l, "Режим", "hostsMode", "Все сайты", "Только из списка", "Все, кроме списка");
        input(l, "Список сайтов", "hosts", "", false);
        head(l, "Приложения");
        choice(l, "Режим", "appsMode", "Все приложения", "Только выбранные", "Все, кроме выбранных");
        String a = prefs.getString("apps", "");
        row(l, "Выбрать приложения", (a.isEmpty() ? 0 : a.split("\n").length) + " выбрано", this::apps);

        int y = scroll == null ? 0 : scroll.getScrollY();
        scroll = new ScrollView(this);
        scroll.addView(l);
        setContentView(scroll);
        ScrollView s = scroll;
        s.post(() -> s.scrollTo(0, y));
    }

    private void head(LinearLayout l, String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(13);
        t.setAllCaps(true);
        t.setAlpha(.6f);
        t.setPadding(0, 48, 0, 8);
        l.addView(t);
    }

    private void row(LinearLayout l, String title, String value, Runnable click) {
        TextView t = new TextView(this);
        t.setText(title + "\n" + value);
        t.setTextSize(16);
        t.setPadding(0, 20, 0, 20);
        t.setOnClickListener(v -> click.run());
        l.addView(t);
    }

    private void toggle(LinearLayout l, String title, String key, boolean def) {
        Switch s = new Switch(this);
        s.setText(title);
        s.setTextSize(16);
        s.setPadding(0, 20, 0, 20);
        s.setChecked(prefs.getBoolean(key, def));
        s.setOnCheckedChangeListener((v, on) -> prefs.edit().putBoolean(key, on).apply());
        l.addView(s);
    }

    private void choice(LinearLayout l, String title, String key, String... names) {
        row(l, title, names[prefs.getInt(key, 0)], () -> new AlertDialog.Builder(this)
                .setTitle(title).setItems(names, (d, i) -> {
                    prefs.edit().putInt(key, i).apply();
                    if (key.equals("theme")) recreate(); else draw();
                }).show());
    }

    private void input(LinearLayout l, String title, String key, String def, boolean number) {
        String now = number ? "" + prefs.getInt(key, Integer.parseInt(def)) : prefs.getString(key, def);
        row(l, title, now.isEmpty() ? "—" : now.replace("\n", ", "), () -> {
            EditText e = new EditText(this);
            e.setText(now);
            if (number) {
                e.setInputType(InputType.TYPE_CLASS_NUMBER);
                e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4)});
            }
            new AlertDialog.Builder(this).setTitle(title).setView(e)
                    .setPositiveButton("Готово", (d, w) -> {
                        String v = e.getText().toString().trim();
                        if (number) prefs.edit().putInt(key, v.isEmpty() ? 0 : Integer.parseInt(v)).apply();
                        else prefs.edit().putString(key, v).apply();
                        draw();
                    }).show();
        });
    }

    private void apps() {
        PackageManager pm = getPackageManager();
        List<ResolveInfo> found = pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        Set<String> chosen = new HashSet<>(Arrays.asList(prefs.getString("apps", "").split("\n")));
        chosen.remove("");
        String[] ids = new String[found.size()];
        CharSequence[] names = new CharSequence[ids.length];
        boolean[] checked = new boolean[ids.length];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = found.get(i).activityInfo.packageName;
            names[i] = found.get(i).loadLabel(pm);
            checked[i] = chosen.contains(ids[i]);
        }
        new AlertDialog.Builder(this).setTitle("Приложения")
                .setMultiChoiceItems(names, checked, (d, i, yes) -> {
                    if (yes) chosen.add(ids[i]); else chosen.remove(ids[i]);
                })
                .setPositiveButton("Готово", (d, w) -> {
                    prefs.edit().putString("apps", String.join("\n", chosen)).apply();
                    draw();
                }).show();
    }
}
