package lite.dpi;

import android.animation.*;
import android.app.Activity;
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
        if (Vpn.running) {
            startService(new Intent(this, Vpn.class).setAction("stop"));
            Vpn.running = false;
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
        Vpn.running = true;
        startService(new Intent(this, Vpn.class));
        refresh();
        orb.postDelayed(this::refresh, 600);
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        status.setText(Vpn.running ? "Обход включён" : "Нажми на кольцо, чтобы включить");
        orb.set(Vpn.running);
    }

    // Кольцо-логотип: при включении разрывается пополам, крутится и пускает волны
    private class Orb extends View {
        private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private float p = Vpn.running ? 1 : 0;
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
