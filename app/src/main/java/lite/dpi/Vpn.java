package lite.dpi;

import android.content.Intent;
import android.net.ProxyInfo;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;
import android.system.OsConstants;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;

public class Vpn extends VpnService {
    static volatile boolean running;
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
            // маленький стек у потоков = меньше памяти
            pool = Executors.newCachedThreadPool(r -> new Thread(null, r, "p", 256 * 1024));
            Builder b = new Builder()
                    .setSession("LiteDPI")
                    .addAddress("10.111.0.1", 32)
                    .addRoute("10.111.0.2", 32)
                    .allowFamily(OsConstants.AF_INET6)
                    .setHttpProxy(ProxyInfo.buildDirectProxy("127.0.0.1", server.getLocalPort()))
                    .addDisallowedApplication(getPackageName());
            for (String a : getSharedPreferences("s", 0).getString("apps", "").split("\n"))
                try { b.addDisallowedApplication(a); } catch (Exception ignored) { }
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
            remote.connect(new InetSocketAddress(url.getHost(),
                    url.getPort() < 0 ? 80 : url.getPort()), 10000);
            remote.setTcpNoDelay(true);
            OutputStream out = remote.getOutputStream();
            if (https) {
                client.getOutputStream().write("HTTP/1.1 200 OK\r\n\r\n".getBytes());
                sendHello(in, remote, url.getHost());
            } else {
                String h = head.toString().replaceAll("(?i)\r\n(proxy-)?connection:[^\r]*", "")
                        .replaceFirst("\r\n", "\r\nConnection: close\r\n");
                out.write(h.getBytes("ISO-8859-1"));
            }
            pool.execute(() -> pipe(remote, client));
            pipe(client, remote);
        } catch (Exception ignored) { }
    }

    // Делит первый TLS-пакет (ClientHello) посередине имени сайта на две части
    private void sendHello(InputStream in, Socket remote, String host) throws IOException {
        OutputStream out = remote.getOutputStream();
        DataInputStream data = new DataInputStream(in);
        byte[] head = new byte[5];
        data.readFully(head);
        int len = ((head[3] & 255) << 8) | (head[4] & 255);
        if (head[0] != 22 || len < 2 || len > 16384) {
            out.write(head);
            return;
        }
        byte[] body = new byte[len];
        data.readFully(body);
        int at = new String(body, "ISO-8859-1").indexOf(host);
        int cut = at < 0 ? 1 : at + Math.max(1, host.length() / 2);
        android.content.SharedPreferences o = getSharedPreferences("s", 0);
        String sites = o.getString("sites", "").trim();
        boolean match = sites.isEmpty();
        for (String d : sites.split("\\s+")) if (!d.isEmpty() && host.endsWith(d)) match = true;
        if (!match) cut = 0;
        else if (o.getInt("pos", 0) > 0) cut = Math.min(o.getInt("pos", 0), len - 1);
        int mode = cut == 0 ? 1 : o.getInt("mode", 0);
        if (mode == 0) {
            writeRecord(out, head, body, 0, cut);
            writeRecord(out, head, body, cut, len - cut);
            return;
        }
        byte[] all = new byte[5 + len];
        System.arraycopy(head, 0, all, 0, 5);
        System.arraycopy(body, 0, all, 5, len);
        if (cut == 0) {
            out.write(all);
            return;
        }
        out.write(all, 0, 5 + cut);
        out.flush();
        if (mode == 2) remote.sendUrgentData('a');
        else android.os.SystemClock.sleep(o.getInt("delay", 20));
        out.write(all, 5 + cut, len - cut);
    }

    private static void writeRecord(OutputStream out, byte[] head, byte[] body, int from, int n)
            throws IOException {
        byte[] r = new byte[5 + n];
        System.arraycopy(head, 0, r, 0, 3);
        r[3] = (byte) (n >> 8);
        r[4] = (byte) n;
        System.arraycopy(body, from, r, 5, n);
        out.write(r);
        out.flush();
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
        try {
            if (server != null) server.close();
            if (tun != null) tun.close();
        } catch (IOException ignored) { }
        if (pool != null) pool.shutdown();
        tun = null;
    }

    @Override public void onDestroy() { shutdown(); }

    @Override public void onRevoke() { shutdown(); stopSelf(); }
}
