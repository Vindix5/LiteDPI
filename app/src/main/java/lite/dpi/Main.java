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

public class Main extends Base {
    private boolean cold;
    private Orb orb;
    private TextView status, speed, profile;
    private int themeSet;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        boolean first = state == null && prefs.getBoolean("intro", true);
        cold = first;
        build(false);
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        orb.setScaleX(.6f);
        orb.setScaleY(.6f);
        orb.animate().scaleX(1).scaleY(1).setInterpolator(new OvershootInterpolator()).setDuration(700).setStartDelay(first ? 1300 : 0);
    }

    private void build(boolean themed) {
        int old = bg;
        palette();
        style();
        themeSet = prefs.getInt("theme", 0);
        Window w = getWindow();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(bg);
        LinearLayout main = column();
        main.setPadding(dp(14), 0, dp(14), dp(16));
        LinearLayout mid = column();
        mid.setGravity(Gravity.CENTER);
        orb = new Orb(this);
        orb.setContentDescription("Включить или выключить обход");
        orb.setOnClickListener(v -> toggle());
        status = text("", 22);
        speed = text("", 16);
        speed.setAlpha(.7f);
        profile = text("", 14);
        profile.setBackground(shape(card, 22));
        profile.setPadding(dp(20), dp(10), dp(20), dp(10));
        profile.setOnClickListener(v -> startActivity(new Intent(this, Warp.class)));
        LinearLayout.LayoutParams chip = new LinearLayout.LayoutParams(-2, -2);
        chip.topMargin = dp(12);
        mid.addView(orb, new LinearLayout.LayoutParams(dp(250), dp(250)));
        mid.addView(status);
        mid.addView(speed);
        mid.addView(profile, chip);
        main.addView(mid, new LinearLayout.LayoutParams(-1, 0, 1));

        String[] icons = {"✎", "⚙", "⚡", "☰"}, names = {"Редактор", "Настройки", "Подбор", "Списки"};
        for (int r = 0; r < 2; r++) {
            LinearLayout line = new LinearLayout(this);
            for (int k = 0; k < 2; k++) {
                int i = r * 2 + k;
                LinearLayout tile = column();
                tile.setGravity(Gravity.CENTER);
                tile.setBackground(shape(card, 24));
                tile.setPadding(0, dp(14), 0, dp(10));
                TextView icon = text(icons[i], 26);
                icon.setTextColor(accent);
                icon.setPadding(0, 0, 0, 0);
                tile.addView(icon);
                tile.addView(text(names[i], 15));
                tile.setOnClickListener(v -> startActivity(i == 2 ? new Intent(this, Picker.class)
                        : new Intent(this, Settings.class).putExtra("p", i == 3 ? 2 : i)));
                LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -2, 1);
                cell.setMargins(dp(6), dp(6), dp(6), dp(6));
                line.addView(tile, cell);
            }
            main.addView(line);
        }
        root.addView(main);
        if (cold && !themed) root.addView(new Intro(this));
        cold = false;

        setContentView(root);
        refresh();
        if (themed) {
            w.setBackgroundDrawable(new ColorDrawable(old));
            root.post(() -> ViewAnimationUtils.createCircularReveal(root, root.getWidth() / 2,
                    root.getHeight(), 0, (float) Math.hypot(root.getWidth(), root.getHeight()))
                    .setDuration(550).start());
        }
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
        profile.setText(name.isEmpty() ? "Обход DPI  ·  " + strategy() + "  ›" : name + "  ›");
        if (active != shown) {
            shown = active;
            orb.set(active);
        }
    }

    // Заставка: половинки кольца слетаются, точка вспыхивает, затем всё растворяется
    private class Intro extends View {
        private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private float t;

        Intro(Context c) {
            super(c);
            setClickable(true);
            ValueAnimator a = ValueAnimator.ofFloat(0, 1).setDuration(1900);
            a.addUpdateListener(v -> {
                t = (float) v.getAnimatedValue();
                invalidate();
            });
            a.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator x) {
                    ViewGroup g = (ViewGroup) getParent();
                    if (g != null) g.removeView(Intro.this);
                }
            });
            a.start();
        }

        private float part(float from, float to) {
            return Math.max(0, Math.min(1, (t - from) / (to - from)));
        }

        @Override protected void onDraw(Canvas c) {
            float x = getWidth() / 2f, y = getHeight() / 2f, r = getWidth() * .2f;
            float in = part(0, .45f), pop = part(.4f, .65f), out = part(.72f, 1);
            float k = 1 - (float) Math.pow(1 - in, 3);
            int fade = (int) (255 * (1 - out));
            c.drawColor((fade << 24) | (bg & 0xFFFFFF));
            float off = r * (.2f + 1.8f * (1 - k)) * .707f;
            int alpha = (int) (fade * Math.min(1, in * 2));
            brush.setStyle(Paint.Style.STROKE);
            brush.setStrokeWidth(r * .3f);
            brush.setStrokeCap(Paint.Cap.ROUND);
            c.save();
            c.scale(1 + out * 1.4f, 1 + out * 1.4f, x, y);
            c.rotate((1 - k) * 220 + out * 90, x, y);
            box.set(x - r - off, y - r - off, x + r - off, y + r - off);
            brush.setColor(accent);
            brush.setAlpha(alpha);
            c.drawArc(box, 135, 180, false, brush);
            box.offset(2 * off, 2 * off);
            brush.setColor(on);
            brush.setAlpha(alpha);
            c.drawArc(box, 315, 180, false, brush);
            c.restore();
            brush.setStyle(Paint.Style.FILL);
            brush.setColor(ink);
            brush.setAlpha(fade);
            c.drawCircle(x, y, r * .24f * pop * (1 + .5f * (float) Math.sin(pop * Math.PI)), brush);
            brush.setTextAlign(Paint.Align.CENTER);
            brush.setTextSize(r * .42f);
            brush.setLetterSpacing(.2f);
            brush.setAlpha((int) (fade * pop));
            c.drawText("LiteDPI", x, y + r * 2.3f, brush);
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
