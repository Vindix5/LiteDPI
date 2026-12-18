package lite.dpi;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.ProxyInfo;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import android.system.OsConstants;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;

public class Vpn extends VpnService {
    static volatile boolean running;
    static volatile int port;
    private ParcelFileDescriptor tun;
    private ServerSocket server;
    private ExecutorService pool;

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent == null || "stop".equals(intent.getAction())) {
            shutdown();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (tun != null) return START_NOT_STICKY;
        try {
            server = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
            port = server.getLocalPort();
            // маленький стек у потоков = меньше памяти
            pool = Executors.newCachedThreadPool(r -> new Thread(null, r, "p", 256 * 1024));
            Builder b = new Builder()
                    .setSession("LiteDPI")
                    .addAddress("10.111.0.1", 32)
                    .addRoute("10.111.0.2", 32)
                    .allowFamily(OsConstants.AF_INET6)
                    .setHttpProxy(ProxyInfo.buildDirectProxy("127.0.0.1", server.getLocalPort()))
                    ;
            SharedPreferences o = getSharedPreferences("s", 0);
            int am = o.getInt("appsMode", 0);
            if (am != 1) b.addDisallowedApplication(getPackageName());
            if (am != 0) for (String a : o.getString("apps", "").split("\n"))
                try {
                    if (am == 1) b.addAllowedApplication(a); else b.addDisallowedApplication(a);
                } catch (Exception ignored) { }
            tun = b.establish();
            running = true;
            ServerSocket s = server;
            pool.execute(() -> {
                try {
                    while (true) {
                        Socket c = s.accept();
                        pool.execute(() -> handle(c));
                    }
                } catch (Exception ignored) { }
            });
        } catch (Exception e) {
            shutdown();
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void handle(Socket accepted) {
        try (Socket client = accepted; Socket remote = new Socket()) {
            SharedPreferences o = getSharedPreferences("s", 0);
            InputStream in = client.getInputStream();
            StringBuilder head = new StringBuilder();
            while (head.indexOf("\r\n\r\n") < 0) {
                int b = in.read();
                if (b < 0 || head.length() > 16384) return;
                head.append((char) b);
            }
            String[] first = head.substring(0, head.indexOf("\r\n")).split(" ");
            boolean https = first[0].equals("CONNECT");
            URL url = new URL(https ? "http://" + first[1] : first[1]);
            String host = url.getHost();
            remote.connect(new InetSocketAddress(host, url.getPort() < 0 ? 80 : url.getPort()), 10000);
            remote.setTcpNoDelay(true);
            boolean fight = want(o, host) && o.getBoolean(https ? "https" : "http", true);
            if (https) {
                client.getOutputStream().write("HTTP/1.1 200 OK\r\n\r\n".getBytes());
                hello(in, remote, host, o, fight);
            } else {
                String h = head.toString().replaceAll("(?i)\r\n(proxy-)?connection:[^\r]*", "")
                        .replaceFirst("\r\n", "\r\nConnection: close\r\n");
                if (fight) h = mix(h, o);
                remote.getOutputStream().write(h.getBytes("ISO-8859-1"));
            }
            pool.execute(() -> pipe(remote, client));
            pipe(client, remote);
        } catch (Exception ignored) { }
    }

    // Список сайтов: 0 = все, 1 = только из списка, 2 = все, кроме списка
    private static boolean want(SharedPreferences o, String host) {
        int mode = o.getInt("hostsMode", 0);
        if (mode == 0) return true;
        boolean listed = false;
        for (String d : o.getString("hosts", "").split("\\s+"))
            if (!d.isEmpty() && (host.equals(d) || host.endsWith("." + d))) listed = true;
        return (mode == 1) == listed;
    }

    // HTTP: смешанный регистр Host, смешанный регистр домена, без пробела после Host:
    private static String mix(String h, SharedPreferences o) {
        int i = h.toLowerCase(java.util.Locale.ROOT).indexOf("\r\nhost:");
        if (i < 0) return h;
        int end = h.indexOf("\r\n", i + 2);
        String name = h.substring(i + 2, i + 7), rest = h.substring(i + 7, end);
        if (o.getBoolean("hmix", false)) name = "hOsT:";
        if (o.getBoolean("dmix", false)) {
            StringBuilder s = new StringBuilder();
            for (int k = 0; k < rest.length(); k++) {
                char c = rest.charAt(k);
                s.append(k % 2 == 0 ? Character.toUpperCase(c) : Character.toLowerCase(c));
            }
            rest = s.toString();
        }
        if (o.getBoolean("rmspace", false)) rest = rest.trim();
        return h.substring(0, i + 2) + name + rest + h.substring(end);
    }

    // HTTPS: делит TLS-запись и/или TCP-пакет с ClientHello, как split / tlsrec / oob в ByeByeDPI
    private void hello(InputStream in, Socket remote, String host, SharedPreferences o, boolean fight)
            throws IOException {
        OutputStream out = remote.getOutputStream();
        DataInputStream data = new DataInputStream(in);
        byte[] head = new byte[5];
        data.readFully(head);
        int len = ((head[3] & 255) << 8) | (head[4] & 255);
        if (!fight || head[0] != 22 || len < 2 || len > 16384) {
            out.write(head);
            return;
        }
        byte[] body = new byte[len];
        data.readFully(body);
        int sni = Math.max(0, new String(body, "ISO-8859-1").indexOf(host));
        byte[] all;
        if (o.getBoolean("tlsrec", true)) {
            int cut = Math.max(1, Math.min(len - 1, o.getInt("tlsPos", 1) + (o.getBoolean("tlsSni", true) ? sni : 0)));
            byte[] a = record(head, body, 0, cut), b = record(head, body, cut, len - cut);
            all = new byte[a.length + b.length];
            System.arraycopy(a, 0, all, 0, a.length);
            System.arraycopy(b, 0, all, a.length, b.length);
        } else {
            all = new byte[5 + len];
            System.arraycopy(head, 0, all, 0, 5);
            System.arraycopy(body, 0, all, 5, len);
        }
        if (o.getInt("pos", 1) == 0 && !o.getBoolean("posSni", false) && o.getInt("method", 0) == 0) {
            out.write(all);
            return;
        }
        int pos = Math.max(1, Math.min(all.length - 1, o.getInt("pos", 1) + (o.getBoolean("posSni", false) ? 5 + sni : 0)));
        out.write(all, 0, pos);
        out.flush();
        if (o.getInt("method", 0) == 1) {
            String c = o.getString("oob", "a");
            remote.sendUrgentData(c.isEmpty() ? 'a' : c.charAt(0));
        } else if (o.getInt("delay", 5) > 0) {
            android.os.SystemClock.sleep(o.getInt("delay", 5));
        }
        out.write(all, pos, all.length - pos);
    }

    private static byte[] record(byte[] head, byte[] body, int from, int n) {
        byte[] r = new byte[5 + n];
        System.arraycopy(head, 0, r, 0, 3);
        r[3] = (byte) (n >> 8);
        r[4] = (byte) n;
        System.arraycopy(body, from, r, 5, n);
        return r;
    }

    private static void pipe(Socket from, Socket to) {
        try (Socket a = from; Socket b = to) {
            byte[] buf = new byte[8192];
            InputStream in = a.getInputStream();
            OutputStream out = b.getOutputStream();
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        } catch (IOException ignored) { }
    }

    private void shutdown() {
        running = false;
        port = 0;
        try {
            if (server != null) server.close();
            if (tun != null) tun.close();
        } catch (IOException ignored) { }
        if (pool != null) pool.shutdown();
        tun = null;
    }

    @Override public void onDestroy() { shutdown(); }

    @Override public void onRevoke() {
        shutdown();
        Net.gone(this);
        stopSelf();
    }
}
