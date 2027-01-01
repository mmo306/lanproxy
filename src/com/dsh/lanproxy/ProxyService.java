package com.dsh.lanproxy;

import android.app.Notification;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;

public class ProxyService extends Service {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable apply = new Runnable() {
        public void run() {
            SharedPreferences sp = getSharedPreferences("lanproxy", MODE_PRIVATE);
            if (!sp.getBoolean("enabled", false)) {
                stopSelf();
                return;
            }
            applyProxy();
            handler.postDelayed(this, 30000);
        }
    };

    public void onCreate() {
        super.onCreate();
        createChannel();
        Notification.Builder b = new Notification.Builder(this)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("局域网代理运行中")
                .setContentText("保持系统代理设置生效")
                .setOngoing(true);
        if (Build.VERSION.SDK_INT >= 26) {
            try { b.getClass().getMethod("setChannelId", String.class).invoke(b, "lanproxy"); } catch (Exception ignored) {}
        }
        startForeground(1001, b.build());
    }

    public int onStartCommand(Intent intent, int flags, int startId) {
        handler.removeCallbacks(apply);
        handler.post(apply);
        return START_STICKY;
    }

    public void onDestroy() {
        handler.removeCallbacks(apply);
        super.onDestroy();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        SharedPreferences sp = getSharedPreferences("lanproxy", MODE_PRIVATE);
        if (sp.getBoolean("enabled", false)) {
            sp.edit().putBoolean("enabled", false).apply();
            try {
                Settings.Global.putString(getContentResolver(), "http_proxy", ":0");
                Settings.Global.putString(getContentResolver(), "global_http_proxy_host", null);
                Settings.Global.putString(getContentResolver(), "global_http_proxy_port", null);
                Settings.Global.putString(getContentResolver(), "global_http_proxy_exclusion_list", null);
            } catch (SecurityException e) {
                if (sp.getBoolean("wdb_paired", false) || "wireless".equals(sp.getString("auth_source", ""))) {
                    new Thread(new Runnable() {
                        public void run() {
                            com.dsh.lanproxy.wdb.WdbShell.exec(ProxyService.this, "settings put global http_proxy :0; settings delete global global_http_proxy_host; settings delete global global_http_proxy_port; settings delete global global_http_proxy_exclusion_list");
                        }
                    }).start();
                }
            }
        }
        stopSelf();
        super.onTaskRemoved(rootIntent);
    }

    public IBinder onBind(Intent intent) { return null; }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            Class<?> c = Class.forName("android.app.NotificationChannel");
            Object ch = c.getConstructor(String.class, CharSequence.class, int.class)
                    .newInstance("lanproxy", "局域网代理", 2);
            Object nm = getSystemService(Class.forName("android.app.NotificationManager"));
            nm.getClass().getMethod("createNotificationChannel", c).invoke(nm, ch);
        } catch (Exception ignored) {}
    }

    private void applyProxy() {
        SharedPreferences sp = getSharedPreferences("lanproxy", MODE_PRIVATE);
        String host = sp.getString("host", "192.168.5.70");
        String port = sp.getString("port", "7890");
        try {
            Settings.Global.putString(getContentResolver(), "http_proxy", host + ":" + port);
            Settings.Global.putString(getContentResolver(), "global_http_proxy_host", host);
            Settings.Global.putString(getContentResolver(), "global_http_proxy_port", port);
            Settings.Global.putString(getContentResolver(), "global_http_proxy_exclusion_list", "localhost,127.0.0.1");
        } catch (SecurityException e) {
            if (sp.getBoolean("wdb_paired", false) || "wireless".equals(sp.getString("auth_source", ""))) {
                final String cmd = "settings put global http_proxy " + host + ":" + port
                    + "; settings put global global_http_proxy_host " + host
                    + "; settings put global global_http_proxy_port " + port
                    + "; settings put global global_http_proxy_exclusion_list localhost,127.0.0.1";
                new Thread(new Runnable() {
                    public void run() { com.dsh.lanproxy.wdb.WdbShell.exec(ProxyService.this, cmd); }
                }).start();
            }
        }
    }
}
