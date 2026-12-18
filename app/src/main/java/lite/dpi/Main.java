package lite.dpi;

import android.animation.*;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.*;
import java.util.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.VpnService;
import android.os.*;
import android.view.*;
import android.view.animation.*;
import android.widget.*;

public class Main extends Activity {
    private SharedPreferences prefs;
    private boolean dark;
    private int bg, card, ink, accent, on;
    private Orb orb;
    private TextView status;
    private LinearLayout sheet;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("s", 0);
        build(false);
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        orb.setScaleX(.6f);
        orb.setScaleY(.6f);
        orb.animate().scaleX(1).scaleY(1).setInterpolator(new OvershootInterpolator()).setDuration(700);
    }

    private void build(boolean themed) {
        int old = bg;
        int t = prefs.getInt("theme", 0);
        int night = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        dark = t == 2 || t == 0 && night == Configuration.UI_MODE_NIGHT_YES;
        bg = dark ? 0xFF0F1230 : 0xFFEEF1FB;
        card = dark ? 0xFF1A1E45 : 0xFFFFFFFF;
        ink = dark ? 0xFFEEF0FF : 0xFF161A3A;
        accent = dark ? 0xFF7C6CFF : 0xFF5B4BFF;
        on = dark ? 0xFF2EE6C5 : 0xFF00A892;

        Window w = getWindow();
        w.setStatusBarColor(bg);
        w.setNavigationBarColor(bg);
        w.getDecorView().setSystemUiVisibility(dark ? 0 : 0x2010);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(bg);
        LinearLayout main = column();
        main.setGravity(Gravity.CENTER);
        orb = new Orb(this);
        orb.setContentDescription("Включить или выключить обход");
        orb.setOnClickListener(v -> toggle());
        status = text("", 17);
        TextView settings = pill("Настройки", false);
        settings.setOnClickListener(v -> show(true));
        main.addView(text("LiteDPI", 32));
        main.addView(orb, new LinearLayout.LayoutParams(dp(300), dp(300)));
        main.addView(status);
        main.addView(settings, new LinearLayout.LayoutParams(dp(180), -2));
        ((LinearLayout.LayoutParams) settings.getLayoutParams()).topMargin = dp(36);
        TextView warps = pill("WARP-профили", false);
        warps.setOnClickListener(v -> startActivity(new Intent(this, Warp.class)));
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(dp(180), -2);
        wp.topMargin = dp(8);
        main.addView(warps, wp);
        root.addView(main);

        sheet = column();
        sheet.setPadding(dp(20), dp(12), dp(20), dp(20));
        GradientDrawable panel = new GradientDrawable();
        panel.setColor(card);
        panel.setCornerRadius(dp(28));
        sheet.setBackground(panel);
        sheet.setElevation(dp(16));
        sheet.setClickable(true);
        sheet.addView(text("Тема", 16));
        sheet.addView(choice("theme", "Система", "Светлая", "Тёмная"));
        sheet.addView(text("Способ обхода", 16));
        sheet.addView(choice("mode", "Записи", "Части", "OOB"));
        TextView extra = pill("Ещё настройки", false);
        extra.setOnClickListener(v -> more());
        sheet.addView(extra);
        TextView done = pill("Готово", true);
        done.setOnClickListener(v -> show(false));
        sheet.addView(done);
        sheet.setVisibility(themed ? View.VISIBLE : View.GONE);
        root.addView(sheet, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        setContentView(root);
        refresh();
        if (themed) {
            w.setBackgroundDrawable(new ColorDrawable(old));
            root.post(() -> ViewAnimationUtils.createCircularReveal(root, root.getWidth() / 2,
                    root.getHeight(), 0, (float) Math.hypot(root.getWidth(), root.getHeight()))
                    .setDuration(550).start());
        }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(ink);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(12), 0, dp(12));
        return t;
    }

    private TextView pill(String s, boolean selected) {
        TextView t = text(s, 15);
        paint(t, selected);
        return t;
    }

    private void paint(TextView t, boolean selected) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(16));
        g.setColor(selected ? accent : dark ? 0x22FFFFFF : 0x14161A3A);
        t.setBackground(g);
        t.setTextColor(selected ? Color.WHITE : ink);
    }

    private View choice(String key, String... names) {
        LinearLayout row = new LinearLayout(this);
        TextView[] items = new TextView[names.length];
        for (int i = 0; i < names.length; i++) {
            int n = i;
            items[i] = pill(names[i], prefs.getInt(key, 0) == i);
            items[i].setOnClickListener(v -> {
                prefs.edit().putInt(key, n).apply();
                if (key.equals("theme")) build(true);
                else for (int j = 0; j < items.length; j++) paint(items[j], j == n);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            p.setMargins(dp(4), 0, dp(4), dp(8));
            row.addView(items[i], p);
        }
        return row;
    }

    private void show(boolean open) {
        if (open) {
            sheet.setVisibility(View.VISIBLE);
            sheet.setTranslationY(dp(420));
            sheet.animate().translationY(0).setInterpolator(new DecelerateInterpolator(2)).setDuration(380);
        } else {
            sheet.animate().translationY(sheet.getHeight()).setDuration(240)
                    .withEndAction(() -> sheet.setVisibility(View.GONE));
        }
    }

    @Override public void onBackPressed() {
        if (sheet.getVisibility() == View.VISIBLE) show(false); else super.onBackPressed();
    }

    private void toggle() {
        orb.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if (Net.on()) {
            Net.stop(this);
            refresh();
        } else {
            Intent ask = VpnService.prepare(this);
            if (ask != null) startActivityForResult(ask, 1); else start();
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (result == RESULT_OK) start();
    }

    private void start() {
        Net.start(this);
        refresh();
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean shown;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 1000);
        }
    };

    @Override protected void onResume() {
        super.onResume();
        tick.run();
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    private void refresh() {
        boolean active = Net.on();
        String name = prefs.getString("warp", "");
        status.setText(active ? (Net.warp ? name : "Обход включён") + "\n" + Net.speed
                : "Нажми на кольцо\n" + (name.isEmpty() ? "Режим: обход DPI" : "Режим: " + name));
        if (active != shown) {
            shown = active;
            orb.set(active);
        }
    }

    private AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(this, dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert);
    }

    private EditText field(Context c, LinearLayout l, String label, String value) {
        TextView t = new TextView(c);
        t.setText(label);
        l.addView(t);
        EditText e = new EditText(c);
        e.setText(value);
        l.addView(e);
        return e;
    }

    private int num(EditText e) {
        try {
            return Math.max(0, Math.min(500, Integer.parseInt(e.getText().toString().trim())));
        } catch (NumberFormatException x) {
            return 0;
        }
    }

    private void more() {
        AlertDialog.Builder b = dialog();
        Context c = b.getContext();
        LinearLayout l = column();
        l.setPadding(dp(20), dp(8), dp(20), 0);
        EditText pos = field(c, l, "Позиция разреза (0 = по имени сайта)", "" + prefs.getInt("pos", 0));
        EditText delay = field(c, l, "Задержка между частями, мс", "" + prefs.getInt("delay", 20));
        EditText sites = field(c, l, "Обход только для сайтов (пусто = все)", prefs.getString("sites", ""));
        Runnable save = () -> prefs.edit().putInt("pos", num(pos)).putInt("delay", num(delay))
                .putString("sites", sites.getText().toString()).apply();
        b.setTitle("Настройки обхода").setView(l)
                .setPositiveButton("Сохранить", (d, w) -> save.run())
                .setNeutralButton("Исключения", (d, w) -> {
                    save.run();
                    apps();
                }).show();
    }

    private void apps() {
        PackageManager pm = getPackageManager();
        List<ResolveInfo> found = pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        Set<String> off = new HashSet<>(Arrays.asList(prefs.getString("apps", "").split("\n")));
        off.remove("");
        String[] ids = new String[found.size()];
        CharSequence[] names = new CharSequence[ids.length];
        boolean[] checked = new boolean[ids.length];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = found.get(i).activityInfo.packageName;
            names[i] = found.get(i).loadLabel(pm);
            checked[i] = off.contains(ids[i]);
        }
        dialog().setTitle("Не пускать через VPN")
                .setMultiChoiceItems(names, checked, (d, i, yes) -> {
                    if (yes) off.add(ids[i]); else off.remove(ids[i]);
                })
                .setPositiveButton("Готово", (d, w) -> prefs.edit().putString("apps", String.join("\n", off)).apply())
                .show();
    }

    // Кольцо-логотип: при включении разрывается пополам, крутится и пускает волны
    private class Orb extends View {
        private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private float p = Net.on() ? 1 : 0;
        private ValueAnimator anim;

        Orb(Context c) { super(c); }

        void set(boolean active) {
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(p, active ? 1 : 0).setDuration(700);
            anim.setInterpolator(new OvershootInterpolator());
            anim.addUpdateListener(a -> {
                p = (float) a.getAnimatedValue();
                invalidate();
            });
            anim.start();
        }

        @Override public void setPressed(boolean pressed) {
            super.setPressed(pressed);
            float s = pressed ? .93f : 1;
            animate().scaleX(s).scaleY(s).setDuration(120);
        }

        @Override protected void onDraw(Canvas c) {
            float x = getWidth() / 2f, y = getHeight() / 2f, r = getWidth() * .24f;
            long time = SystemClock.uptimeMillis();
            float q = Math.max(0, Math.min(1, p));
            int color = (int) new ArgbEvaluator().evaluate(q, accent, on);
            brush.setStyle(Paint.Style.FILL);
            brush.setColor(color);
            for (int i = 0; i < 3; i++) {
                float k = (time % 2400 / 2400f + i / 3f) % 1;
                brush.setAlpha((int) (70 * (1 - k) * q));
                c.drawCircle(x, y, r * (1.3f + .75f * k), brush);
            }
            brush.setColor(card);
            c.drawCircle(x, y, r * 1.5f, brush);
            brush.setColor(color);
            c.drawCircle(x, y, r * .24f * (1 + .15f * q * (float) Math.sin(time / 250.0)), brush);
            brush.setStyle(Paint.Style.STROKE);
            brush.setStrokeWidth(r * .3f);
            brush.setStrokeCap(Paint.Cap.ROUND);
            float off = r * (.04f + .2f * p) * .707f;
            c.save();
            c.rotate(q * (time % 9000) / 25f, x, y);
            box.set(x - r - off, y - r - off, x + r - off, y + r - off);
            c.drawArc(box, 135, 180, false, brush);
            box.offset(2 * off, 2 * off);
            c.drawArc(box, 315, 180, false, brush);
            c.restore();
            if (q > .01f) postInvalidateOnAnimation();
        }
    }
}
