package com.dsh.lanproxy;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.net.URL;

public class MainActivity extends Activity {
    private EditText hostEdit, portEdit;
    private TextView statusText, resultText;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(56, 40, 56, 40);
        root.setBackgroundColor(Color.rgb(24, 24, 24));

        TextView title = new TextView(this);
        title.setText("局域网代理");
        title.setTextSize(28);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText("填写手机的局域网 IP 和代理端口，例如 192.168.5.70 / 7890");
        hint.setTextSize(16);
        hint.setTextColor(Color.rgb(180, 180, 180));
        hint.setPadding(0, 12, 0, 24);
        root.addView(hint);

        SharedPreferences sp = getSharedPreferences("lanproxy", MODE_PRIVATE);

        hostEdit = new EditText(this);
        hostEdit.setHint("代理 IP，例如 192.168.5.70");
        hostEdit.setSingleLine(true);
        hostEdit.setInputType(InputType.TYPE_CLASS_TEXT);
        hostEdit.setText(sp.getString("host", "192.168.5.70"));
        hostEdit.setTextSize(22);
        root.addView(hostEdit, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        portEdit = new EditText(this);
        portEdit.setHint("端口，默认 7890");
        portEdit.setSingleLine(true);
        portEdit.setInputType(InputType.TYPE_CLASS_NUMBER);
        portEdit.setText(sp.getString("port", "7890"));
        portEdit.setTextSize(22);
        root.addView(portEdit, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 24, 0, 16);

        Button enable = new Button(this);
        enable.setText("启用代理");
        enable.setTextSize(18);
        row.addView(enable, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        Button disable = new Button(this);
        disable.setText("关闭代理");
        disable.setTextSize(18);
        row.addView(disable, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        Button test = new Button(this);
        test.setText("测试连接");
        test.setTextSize(18);
        row.addView(test, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        root.addView(row);

        statusText = new TextView(this);
        statusText.setTextSize(18);
        statusText.setTextColor(Color.rgb(130, 220, 170));
        statusText.setPadding(0, 12, 0, 8);
        root.addView(statusText);

        resultText = new TextView(this);
        resultText.setTextSize(18);
        resultText.setTextColor(Color.WHITE);
        resultText.setPadding(0, 8, 0, 0);
        root.addView(resultText);

        Button refresh = new Button(this);
        refresh.setText("刷新当前状态");
        refresh.setTextSize(16);
        root.addView(refresh, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        enable.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { enableProxy(); } });
        disable.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { disableProxy(); } });
        test.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { testProxy(); } });
        refresh.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { refreshStatus(); } });

        setContentView(root);
        refreshStatus();
        if (getSharedPreferences("lanproxy", MODE_PRIVATE).getBoolean("enabled", false)) startProxyService();
    }

    private String host() { return hostEdit.getText().toString().trim(); }
    private int port() {
        try { return Integer.parseInt(portEdit.getText().toString().trim()); }
        catch (Exception e) { return -1; }
    }

    private void save() {
        getSharedPreferences("lanproxy", MODE_PRIVATE).edit()
            .putString("host", host()).putString("port", String.valueOf(port())).apply();
    }

    private void enableProxy() {
        String h = host();
        int p = port();
        if (h.length() == 0 || p < 1 || p > 65535) {
            show("IP 或端口不正确", false);
            return;
        }
        save();
        getSharedPreferences("lanproxy", MODE_PRIVATE).edit().putBoolean("enabled", true).apply();
        try {
            Settings.Global.putString(getContentResolver(), "http_proxy", h + ":" + p);
            Settings.Global.putString(getContentResolver(), "global_http_proxy_host", h);
            Settings.Global.putString(getContentResolver(), "global_http_proxy_port", String.valueOf(p));
            Settings.Global.putString(getContentResolver(), "global_http_proxy_exclusion_list", "localhost,127.0.0.1");
            startProxyService();
            show("已启用代理：" + h + ":" + p, true);
            refreshStatus();
        } catch (SecurityException e) {
            show("缺少 WRITE_SECURE_SETTINGS 权限。请用 adb 授权一次：pm grant com.dsh.lanproxy android.permission.WRITE_SECURE_SETTINGS", false);
        }
    }

    private void disableProxy() {
        getSharedPreferences("lanproxy", MODE_PRIVATE).edit().putBoolean("enabled", false).apply();
        stopService(new Intent(this, ProxyService.class));
        try {
            Settings.Global.putString(getContentResolver(), "http_proxy", ":0");
            Settings.Global.putString(getContentResolver(), "global_http_proxy_host", null);
            Settings.Global.putString(getContentResolver(), "global_http_proxy_port", null);
            Settings.Global.putString(getContentResolver(), "global_http_proxy_exclusion_list", null);
            show("已关闭代理", true);
            refreshStatus();
        } catch (SecurityException e) {
            show("缺少 WRITE_SECURE_SETTINGS 权限。请用 adb 授权一次：pm grant com.dsh.lanproxy android.permission.WRITE_SECURE_SETTINGS", false);
        }
    }

    private void startProxyService() {
        Intent service = new Intent(this, ProxyService.class);
        try {
            android.content.Context.class.getMethod("startForegroundService", Intent.class).invoke(this, service);
        } catch (Throwable ignored) {
            startService(service);
        }
    }

    private void refreshStatus() {
        String p = Settings.Global.getString(getContentResolver(), "http_proxy");
        statusText.setText("当前 http_proxy: " + (p == null ? "未设置" : p));
    }

    private void testProxy() {
        final String h = host();
        final int p = port();
        if (h.length() == 0 || p < 1 || p > 65535) {
            show("IP 或端口不正确", false);
            return;
        }
        show("正在测试 " + h + ":" + p + " ...", true);
        new Thread(new Runnable() {
            public void run() {
                String msg;
                try {
                    Socket s = new Socket();
                    s.connect(new InetSocketAddress(h, p), 3000);
                    s.close();
                    int code = 0;
                    try {
                        Proxy proxy = new Proxy(Proxy.Type.HTTP, new InetSocketAddress(h, p));
                        HttpURLConnection c = (HttpURLConnection) new URL("https://github.com").openConnection(proxy);
                        c.setConnectTimeout(8000);
                        c.setReadTimeout(8000);
                        c.setRequestMethod("HEAD");
                        code = c.getResponseCode();
                        c.disconnect();
                    } catch (Exception e) {
                        code = -1;
                    }
                    msg = "端口可连接；GitHub 通过代理返回：" + (code > 0 ? String.valueOf(code) : "失败");
                } catch (Exception e) {
                    msg = "连接失败：" + e.getClass().getSimpleName();
                }
                final String out = msg;
                ui.post(new Runnable() { public void run() { resultText.setText(out); } });
            }
        }).start();
    }

    private void show(String s, boolean ok) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
        resultText.setText(s);
        resultText.setTextColor(ok ? Color.rgb(130, 220, 170) : Color.rgb(255, 140, 120));
    }
}
