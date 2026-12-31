package com.dsh.lanproxy;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.Settings;

public class BootReceiver extends BroadcastReceiver {
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        SharedPreferences sp = context.getSharedPreferences("lanproxy", Context.MODE_PRIVATE);
        sp.edit().putBoolean("enabled", false).apply();
        try {
            Settings.Global.putString(context.getContentResolver(), "http_proxy", ":0");
            Settings.Global.putString(context.getContentResolver(), "global_http_proxy_host", null);
            Settings.Global.putString(context.getContentResolver(), "global_http_proxy_port", null);
            Settings.Global.putString(context.getContentResolver(), "global_http_proxy_exclusion_list", null);
        } catch (SecurityException e) {
            if (sp.getBoolean("wdb_paired", false)) {
                final Context ctx = context;
                new Thread(new Runnable() {
                    public void run() {
                        com.dsh.lanproxy.wdb.WdbShell.exec(ctx, "settings put global http_proxy :0; settings delete global global_http_proxy_host; settings delete global global_http_proxy_port; settings delete global global_http_proxy_exclusion_list");
                    }
                }).start();
            }
        }
    }
}
