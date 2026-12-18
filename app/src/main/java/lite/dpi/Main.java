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
    private TextView status, speed, profile;
    private int themeSet;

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
        themeSet = t;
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
        status = text("", 22);
        speed = text("", 16);
        speed.setAlpha(.7f);
        main.addView(orb, new LinearLayout.LayoutParams(dp(300), dp(300)));
        main.addView(status);
        main.addView(speed);
        root.addView(main);

        TextView gear = text("⚙", 26);
        gear.setPadding(dp(20), dp(16), dp(20), dp(16));
        gear.setContentDescription("Настройки");
        gear.setOnClickListener(v -> startActivity(new Intent(this, Settings.class)));
        root.addView(gear, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END));

        profile = text("", 16);
        profile.setPadding(dp(20), dp(18), dp(20), dp(18));
        GradientDrawable chip = new GradientDrawable();
        chip.setColor(card);
        chip.setCornerRadius(dp(24));
        profile.setBackground(chip);
        profile.setElevation(dp(4));
        profile.setOnClickListener(v -> startActivity(new Intent(this, Warp.class)));
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        pl.setMargins(dp(24), 0, dp(24), dp(28));
        root.addView(profile, pl);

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
        if (prefs.getInt("theme", 0) != themeSet) build(true);
        tick.run();
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    private void refresh() {
        boolean active = Net.on();
        String name = prefs.getString("warp", "");
        status.setText(active ? "Включено" : "Выключено");
        speed.setText(active ? Net.speed : "Нажми на кольцо");
        profile.setText("Профиль:  " + (name.isEmpty() ? "Обход DPI" : name) + "   ›");
        if (active != shown) {
            shown = active;
            orb.set(active);
        }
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
