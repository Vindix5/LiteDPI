package lite.dpi;

import android.app.AlertDialog;
import android.content.*;
import android.content.pm.*;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;

public class Settings extends Base {
    private LinearLayout cur;
    private int p;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        p = getIntent().getIntExtra("p", 0);
        draw();
    }

    private void draw() {
        int y = scroll == null ? 0 : scroll.getScrollY();
        LinearLayout l = page(new String[]{"Редактор", "Настройки", "Списки"}[p]);
        if (p == 0) {
            head(l, "Разрез");
            toggle("Обходить HTTP", "http", true);
            toggle("Обходить HTTPS", "https", true);
            choice("Метод", "method", "Split", "OOB");
            input("Позиция разреза (0 = без разреза)", "pos", "1", true);
            toggle("Считать от имени сайта (SNI)", "posSni", false);
            input("Символ OOB", "oob", "a", false);
            input("Задержка между частями, мс", "delay", "5", true);
            head(l, "TLS-запись");
            toggle("Делить TLS-запись", "tlsrec", true);
            input("Позиция разреза", "tlsPos", "1", true);
            toggle("Считать от имени сайта (SNI)", "tlsSni", true);
            head(l, "HTTP");
            toggle("Host в смешанном регистре", "hmix", false);
            toggle("Домен в смешанном регистре", "dmix", false);
            toggle("Убрать пробел после Host:", "rmspace", false);
            TextView reset = button("Сбросить настройки обхода", false, () -> {
                SharedPreferences.Editor e = prefs.edit();
                for (String k : "http https method pos posSni oob delay tlsrec tlsPos tlsSni hmix dmix rmspace".split(" "))
                    e.remove(k);
                e.apply();
                draw();
            });
            LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(-1, -2);
            m.topMargin = dp(24);
            l.addView(reset, m);
        } else if (p == 1) {
            head(l, "Оформление");
            choice("Тема", "theme", "Как в системе", "Светлая", "Тёмная");
            toggle("Анимация запуска", "intro", true);
            head(l, "Уведомление");
            toggle("Скорость в уведомлении", "notif", true);
        } else {
            head(l, "Сайты");
            choice("Режим", "hostsMode", "Все сайты", "Только из списка", "Все, кроме списка");
            input("Список сайтов", "hosts", "", false);
            input("Сайты для подбора стратегии", "testHosts", Picker.HOSTS, false);
            head(l, "Приложения");
            choice("Режим", "appsMode", "Все приложения", "Только выбранные", "Все, кроме выбранных");
            String a = prefs.getString("apps", "");
            row("Выбрать приложения", (a.isEmpty() ? 0 : a.split("\n").length) + " выбрано", this::apps);
        }
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    private void head(LinearLayout l, String s) {
        TextView t = text(s, 13);
        t.setTextColor(accent);
        t.setAllCaps(true);
        t.setGravity(Gravity.START);
        t.setPadding(dp(8), dp(20), 0, dp(8));
        l.addView(t);
        cur = column();
        cur.setBackground(shape(card, 20));
        cur.setPadding(dp(16), dp(4), dp(16), dp(4));
        l.addView(cur);
    }

    private void row(String title, String value, Runnable click) {
        LinearLayout r = column();
        r.setPadding(0, dp(12), 0, dp(12));
        r.setOnClickListener(v -> click.run());
        TextView a = text(title, 16), b = text(value, 14);
        a.setGravity(Gravity.START);
        b.setGravity(Gravity.START);
        a.setPadding(0, 0, 0, 0);
        b.setPadding(0, dp(2), 0, 0);
        b.setAlpha(.6f);
        r.addView(a);
        r.addView(b);
        cur.addView(r);
    }

    private void toggle(String title, String key, boolean def) {
        Switch s = new Switch(this);
        s.setText(title);
        s.setTextColor(ink);
        s.setTextSize(16);
        s.setPadding(0, dp(12), 0, dp(12));
        s.setChecked(prefs.getBoolean(key, def));
        s.setOnCheckedChangeListener((v, yes) -> prefs.edit().putBoolean(key, yes).apply());
        cur.addView(s);
    }

    private void choice(String title, String key, String... names) {
        row(title, names[prefs.getInt(key, 0)], () -> new AlertDialog.Builder(this)
                .setTitle(title).setItems(names, (d, i) -> {
                    prefs.edit().putInt(key, i).apply();
                    if (key.equals("theme")) recreate(); else draw();
                }).show());
    }

    private void input(String title, String key, String def, boolean number) {
        String now = number ? "" + prefs.getInt(key, Integer.parseInt(def)) : prefs.getString(key, def);
        row(title, now.isEmpty() ? "—" : now.replace("\n", ", "), () -> {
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
