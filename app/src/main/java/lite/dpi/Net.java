package lite.dpi;

import android.app.*;
import android.content.*;
import android.net.TrafficStats;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import java.io.*;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import org.amnezia.awg.backend.GoBackend;
import org.amnezia.awg.backend.Tunnel;
import org.amnezia.awg.config.Config;

final class Net {
    static volatile boolean warp;
    static String speed = "";
    private static volatile boolean busy;
    private static GoBackend backend;
    private static Tunnel tunnel;
    private static Context app;
    private static long rx, tx;
    private static final Handler ui = new Handler(Looper.getMainLooper());

    static boolean on() { return warp || Vpn.running; }

    static void start(Context c) {
        SharedPreferences o = c.getSharedPreferences("s", 0);
        String name = o.getString("warp", "");
        if (name.isEmpty()) {
            if (warp) setWarp(c, null);
            Vpn.running = true;
            c.startService(new Intent(c, Vpn.class));
        } else {
            stopVpn(c);
            try {
                String conf = new String(Files.readAllBytes(new File(c.getFilesDir(), "warp/" + name).toPath()));
                String apps = o.getString("apps", "").trim().replace("\n", ", ");
                int am = o.getInt("appsMode", 0);
                if (am != 0 && !apps.isEmpty()) conf = conf.replace("[Interface]",
                        "[Interface]\n" + (am == 1 ? "Included" : "Excluded") + "Applications = " + apps);
                setWarp(c, conf);
            } catch (IOException e) {
                Toast.makeText(c, "Профиль не найден", Toast.LENGTH_SHORT).show();
            }
        }
        watch(c);
    }

    static void gone(Context c) {
        speed = "";
        c.getSystemService(NotificationManager.class).cancel(1);
    }

    static void stop(Context c) {
        stopVpn(c);
        if (warp) setWarp(c, null);
    }

    private static void stopVpn(Context c) {
        if (!Vpn.running) return;
        c.startService(new Intent(c, Vpn.class).setAction("stop"));
        Vpn.running = false;
    }

    private static void setWarp(Context c, String conf) {
        app = c.getApplicationContext();
        warp = conf != null;
        new Thread(() -> {
            synchronized (Net.class) {
                try {
                    if (backend == null) {
                        backend = new GoBackend(app);
                        tunnel = (Tunnel) Proxy.newProxyInstance(Tunnel.class.getClassLoader(),
                                new Class<?>[]{Tunnel.class}, (p, m, a) -> {
                            switch (m.getName()) {
                                case "getName": case "toString": return "warp";
                                case "onStateChange":
                                    // другой VPN отобрал туннель: гасим уведомление
                                    if (!busy && a[0] == Tunnel.State.DOWN) {
                                        warp = false;
                                        gone(app);
                                    }
                                    return null;
                                case "hashCode": return 1;
                                case "equals": return p == a[0];
                                default: return m.getReturnType() == boolean.class ? Boolean.FALSE : null;
                            }
                        });
                    }
                    busy = true;
                    backend.setState(tunnel, Tunnel.State.DOWN, null);
                    if (conf != null) backend.setState(tunnel, Tunnel.State.UP,
                            Config.parse(new ByteArrayInputStream(conf.getBytes())));
                } catch (Throwable e) {
                    warp = false;
                    ui.post(() -> Toast.makeText(app, "WARP: " + e, Toast.LENGTH_LONG).show());
                } finally {
                    busy = false;
                }
            }
        }).start();
    }

    private static void watch(Context c) {
        app = c.getApplicationContext();
        rx = TrafficStats.getUidRxBytes(android.os.Process.myUid());
        tx = TrafficStats.getUidTxBytes(android.os.Process.myUid());
        ui.removeCallbacks(tick);
        ui.postDelayed(tick, 1000);
    }

    private static String size(long b) {
        return b >= 1048576 ? String.format("%.1f МБ", b / 1048576.0) : b / 1024 + " КБ";
    }

    private static final Runnable tick = new Runnable() {
        @Override public void run() {
            NotificationManager nm = app.getSystemService(NotificationManager.class);
            if (!on()) {
                speed = "";
                nm.cancel(1);
                return;
            }
            long r = TrafficStats.getUidRxBytes(android.os.Process.myUid());
            long t = TrafficStats.getUidTxBytes(android.os.Process.myUid());
            speed = "↓ " + size(r - rx) + "/с   ↑ " + size(t - tx) + "/с";
            rx = r;
            tx = t;
            if (!app.getSharedPreferences("s", 0).getBoolean("notif", true)) nm.cancel(1); else {
            nm.createNotificationChannel(new NotificationChannel("s", "Скорость", NotificationManager.IMPORTANCE_LOW));
            nm.notify(1, new Notification.Builder(app, "s")
                    .setSmallIcon(R.drawable.fg)
                    .setContentTitle(warp ? "WARP включён" : "Обход включён")
                    .setContentText(speed)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setContentIntent(PendingIntent.getActivity(app, 0,
                            new Intent(app, Main.class), PendingIntent.FLAG_IMMUTABLE))
                    .build());
            }
            ui.postDelayed(this, 1000);
        }
    };
}
