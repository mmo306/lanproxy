package com.dsh.lanproxy.wdb;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.PrivateKey;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** 无线调试通道：发现连接端口并以 shell 身份执行命令（用于系统拒绝 pm grant 时直接写系统代理设置）。 */
public class WdbShell {
    public static String readAsset(Context ctx, String name) {
        try {
            InputStream in = ctx.getAssets().open("shizuku/" + name);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
            return new String(bos.toByteArray(), "UTF-8");
        } catch (Throwable t) { return null; }
    }

    private static int getPropPort() {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"getprop", "service.adb.tls.port"});
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()));
            String line = br.readLine();
            br.close();
            p.waitFor();
            if (line != null && line.trim().length() > 0) {
                int port = Integer.parseInt(line.trim());
                if (port > 0 && port <= 65535) return port;
            }
        } catch (Throwable ignored) { }
        return -1;
    }

    private static int mdnsPort(Context ctx) {
        try {
            final AtomicInteger port = new AtomicInteger(-1);
            final CountDownLatch latch = new CountDownLatch(1);
            final NsdManager nsd = (NsdManager) ctx.getSystemService(Context.NSD_SERVICE);
            final NsdManager.DiscoveryListener l = new NsdManager.DiscoveryListener() {
                public void onServiceFound(NsdServiceInfo info) {
                    int p = info.getPort();
                    if (p > 0) { port.set(p); latch.countDown(); }
                    try { nsd.stopServiceDiscovery(this); } catch (Throwable ignored) { }
                }
                public void onDiscoveryStarted(String t) { }
                public void onServiceLost(NsdServiceInfo info) { }
                public void onStartDiscoveryFailed(String t, int e) { latch.countDown(); }
                public void onStopDiscoveryFailed(String t, int e) { }
                public void onDiscoveryStopped(String t) { }
            };
            nsd.discoverServices("_adb-tls-connect", NsdManager.PROTOCOL_DNS_SD, l);
            latch.await(2500, TimeUnit.MILLISECONDS);
            try { nsd.stopServiceDiscovery(l); } catch (Throwable ignored) { }
            if (port.get() > 0) return port.get();
        } catch (Throwable ignored) { }
        return -1;
    }

    private static List<Integer> procPorts() {
        List<Integer> ports = new ArrayList<Integer>();
        for (String path : new String[]{"/proc/net/tcp", "/proc/net/tcp6"}) {
            java.io.BufferedReader br = null;
            try {
                br = new java.io.BufferedReader(new java.io.FileReader(path));
                String line;
                boolean first = true;
                while ((line = br.readLine()) != null) {
                    if (first) { first = false; continue; }
                    String[] parts = line.trim().split("\\s+");
                    if (parts.length < 4 || !"0A".equals(parts[3])) continue;
                    int ci = parts[1].indexOf(':');
                    if (ci < 0) continue;
                    int p = Integer.parseInt(parts[1].substring(ci + 1), 16);
                    if (p >= 30000 && p <= 65535 && !ports.contains(p)) ports.add(p);
                }
            } catch (Throwable ignored) { }
            finally { try { if (br != null) br.close(); } catch (Throwable ignored) { } }
        }
        return ports;
    }

    public static List<Integer> candidates(Context ctx) {
        List<Integer> list = new ArrayList<Integer>();
        try {
            SharedPreferences sp = ctx.getSharedPreferences("lanproxy", Context.MODE_PRIVATE);
            String cached = sp.getString("wdb_conn_port", "");
            if (cached.length() > 0) {
                int cp = Integer.parseInt(cached);
                if (cp > 0 && cp <= 65535) list.add(cp);
            }
        } catch (Throwable ignored) { }
        int prop = getPropPort();
        if (prop > 0 && !list.contains(prop)) list.add(prop);
        int mdns = mdnsPort(ctx);
        if (mdns > 0 && !list.contains(mdns)) list.add(mdns);
        for (Integer p : procPorts()) if (!list.contains(p)) list.add(p);
        return list;
    }

    /** 探测无线调试通道是否仍可用（执行 true）。 */
    public static boolean probe(Context ctx) {
        String r = exec(ctx, "true");
        return r != null;
    }

    /** 用无线调试 shell 执行一条命令；成功返回输出（可能为空串），失败返回 null。 */
    public static String exec(Context ctx, String cmd) {
        try {
            String keyPem = readAsset(ctx, "adbkey.txt");
            String certPem = readAsset(ctx, "adbcert.txt");
            if (keyPem == null || certPem == null) return null;
            PrivateKey key = AdbClient.loadKey(keyPem);
            List<Integer> ports = candidates(ctx);
            for (Integer p : ports) {
                int port = p.intValue();
                for (String host : new String[]{"127.0.0.1", "::1"}) {
                    AdbClient c = new AdbClient();
                    c.tls = false;
                    c.setClientCert(key, certPem);
                    try {
                        if (c.connect(host, port, key)) {
                            String out = c.shell(cmd);
                            c.close();
                            ctx.getSharedPreferences("lanproxy", Context.MODE_PRIVATE).edit()
                                .putString("wdb_conn_port", String.valueOf(port)).apply();
                            return out == null ? "" : out;
                        }
                    } catch (Throwable ignored) { }
                    try { c.close(); } catch (Throwable ignored) { }
                }
            }
        } catch (Throwable ignored) { }
        return null;
    }
}
