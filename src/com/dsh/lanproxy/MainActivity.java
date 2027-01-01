package com.dsh.lanproxy;

import android.app.Activity;
import android.app.Dialog;
import android.app.ProgressDialog;
import android.app.AlertDialog;
import android.content.Context;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Build;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.dsh.lanproxy.wdb.AdbClient;
import com.dsh.lanproxy.wdb.AdbPairClient;
import com.dsh.lanproxy.wdb.WdbShell;

import org.json.JSONArray;
import org.json.JSONObject;

import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuRemoteProcess;

import java.io.ByteArrayOutputStream;
import java.io.File;
import android.view.Window;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Proxy;
import java.net.Socket;
import java.net.URL;
import java.security.PrivateKey;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class MainActivity extends Activity {
    private static final int BG = Color.rgb(13, 17, 23);
    private static final int CARD = Color.rgb(22, 27, 34);
    private static final int STROKE = Color.rgb(48, 54, 61);
    private static final int FIELD = Color.rgb(31, 38, 48);
    private static final int ACCENT = Color.rgb(88, 166, 255);
    private static final int TEXT = Color.rgb(230, 237, 243);
    private static final int MUTED = Color.rgb(139, 148, 158);
    private static final int OK = Color.rgb(63, 185, 80);
    private static final int ERR = Color.rgb(248, 81, 73);
    private static final String REPO_URL = "https://github.com/mmo306/lanproxy";
    private static final String UPDATE_API = "https://api.github.com/repos/mmo306/lanproxy/releases/latest";
    private static final String SHIZUKU_PKG = "moe.shizuku.privileged.api";
    private static final String COOLAPK_URL = "https://www.coolapk.com/u/32880053";
    private static final String AUTHOR = "@维西小e";
    private static final String REPO_LABEL = "@delay no more(mmo306)";
    private static final String PERM = android.Manifest.permission.WRITE_SECURE_SETTINGS;
    private static final String COOLAPK_LABEL = "@广东人过冬靠的是一身正气";

    private EditText hostEdit, portEdit;
    private String localIp;
    private TextView ipText, statusText, resultText, permText, scanStatus;
    private TextView[] authRows;
    private TextView lanCacheLink;
    private ProgressDialog updateProgress;
    private Button checkUpdateBtn;
    private Dialog updateDialogObj, downloadDialog;
    private ProgressBar downloadBar;
    private TextView downloadStatus;
    private LinearLayout authContent;
    private TextView authToggle;
    private Spinner spinner;
    private ArrayAdapter<String> spinnerAdapter;
    private final List<String[]> profiles = new ArrayList<String[]>();
    private boolean suppressSpinner = false;
    private int selectedProfile = -1;
    private SharedPreferences sp;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable autoCloseRunnable = new Runnable() {
        public void run() { closeProxySilently(); }
    };
    private final Shizuku.OnRequestPermissionResultListener shizukuListener = new Shizuku.OnRequestPermissionResultListener() {
        public void onRequestPermissionResult(int requestCode, int grantResult) {
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                ui.post(new Runnable() { public void run() { runShizukuGrant(); } });
            } else {
                ui.post(new Runnable() { public void run() { show("Shizuku 授权被拒绝", false); } });
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sp = getSharedPreferences("lanproxy", MODE_PRIVATE);
        try { Shizuku.addRequestPermissionResultListener(shizukuListener); } catch (Throwable ignored) { }
        loadProfiles();
        setContentView(buildUi());
        refreshStatus();
        refreshPermission();
        detectIp();
        updateLanCacheLink(loadCachedDevices().size());
        checkUpdate(false);
        if (sp.getBoolean("enabled", false)) startProxyService();
    }

    @Override
    protected void onResume() {
        super.onResume();
        detectIp();
        refreshPermission();
        refreshStatus();
        verifyAuthState();
    }

    /** 实时校验当前记录的授权来源是否仍有效；失效则清除勾选并刷新界面。 */
    private void verifyAuthState() {
        final String src = sp.getString("auth_source", "");
        final boolean paired = sp.getBoolean("wdb_paired", false);
        if (src.length() == 0 && !paired) return;
        new Thread(new Runnable() {
            public void run() {
                boolean changed = false;
                final String[] note = new String[]{null};
                if ("shizuku".equals(src) && !shizukuReady()) {
                    sp.edit().remove("auth_source").apply();
                    note[0] = "Shizuku 授权已失效，已刷新授权状态";
                    changed = true;
                } else if ("root".equals(src) && !hasWriteSecureSettings()) {
                    sp.edit().remove("auth_source").apply();
                    note[0] = "Root 授权已失效，已刷新授权状态";
                    changed = true;
                }
                boolean wirelessSrc = "wireless".equals(src);
                if (wirelessSrc || paired) {
                    boolean alive = WdbShell.probe(MainActivity.this);
                    if (!alive) {
                        if (wirelessSrc) { sp.edit().remove("auth_source").apply(); note[0] = "无线调试连接已断开，已刷新授权状态"; changed = true; }
                        if (paired) { sp.edit().putBoolean("wdb_paired", false).apply(); changed = true; }
                    }
                }
                final boolean ch = changed;
                final String msg = note[0];
                ui.post(new Runnable() {
                    public void run() {
                        refreshPermission();
                        refreshAuthList();
                        if (ch && msg != null) { resultText.setTextColor(MUTED); resultText.setText(msg); }
                    }
                });
            }
        }).start();
    }

    @Override
    protected void onStart() {
        super.onStart();
        ui.removeCallbacks(autoCloseRunnable);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (!isChangingConfigurations() && sp != null && sp.getBoolean("enabled", false)) {
            ui.removeCallbacks(autoCloseRunnable);
            ui.postDelayed(autoCloseRunnable, 600);
        }
    }

    @Override
    protected void onDestroy() {
        if (isFinishing()) {
            ui.removeCallbacks(autoCloseRunnable);
            closeProxySilently();
        }
        super.onDestroy();
    }

    /** 退出/切后台时静默关闭代理：停止保活服务并复位系统代理（无权限时走无线调试 Shell）。 */
    private void closeProxySilently() {
        try {
            if (sp == null) return;
            if (!sp.getBoolean("enabled", false)) return;
            sp.edit().putBoolean("enabled", false).apply();
            stopService(new Intent(this, ProxyService.class));
            try {
                Settings.Global.putString(getContentResolver(), "http_proxy", ":0");
                Settings.Global.putString(getContentResolver(), "global_http_proxy_host", null);
                Settings.Global.putString(getContentResolver(), "global_http_proxy_port", null);
                Settings.Global.putString(getContentResolver(), "global_http_proxy_exclusion_list", null);
            } catch (SecurityException se) {
                new Thread(new Runnable() {
                    public void run() {
                        WdbShell.exec(MainActivity.this, "settings put global http_proxy :0; settings delete global global_http_proxy_host; settings delete global global_http_proxy_port; settings delete global global_http_proxy_exclusion_list");
                    }
                }).start();
            }
        } catch (Throwable ignored) { }
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private GradientDrawable round(int fill, int radiusDp, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) g.setStroke(dp(1), strokeColor);
        return g;
    }

    private int darken(int color, float f) {
        int r = (int) (Color.red(color) * f);
        int g = (int) (Color.green(color) * f);
        int b = (int) (Color.blue(color) * f);
        return Color.rgb(r, g, b);
    }

    private Drawable clickableBg(int fill, int radiusDp, int strokeColor, int rippleColor) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, round(darken(fill, 0.78f), radiusDp, strokeColor));
        states.addState(new int[]{}, round(fill, radiusDp, strokeColor));
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), states, null);
    }

    private void attachPress(View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View view, android.view.MotionEvent event) {
                int action = event.getActionMasked();
                if (action == android.view.MotionEvent.ACTION_DOWN) {
                    view.animate().scaleX(0.96f).scaleY(0.96f).alpha(0.85f).setDuration(80).start();
                } else if (action == android.view.MotionEvent.ACTION_UP
                        || action == android.view.MotionEvent.ACTION_CANCEL) {
                    view.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(140).start();
                }
                return false;
            }
        });
    }

    private TextView linkText(String text) {
        TextView tv = title(text, 13, ACCENT, true);
        tv.setPadding(dp(8), dp(6), dp(8), dp(6));
        tv.setBackground(clickableBg(Color.TRANSPARENT, 10, 0, Color.argb(60, 88, 166, 255)));
        attachPress(tv);
        return tv;
    }

    private void openLink(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            show("无法打开链接：" + url, false);
        }
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(14));
        box.setBackground(round(CARD, 20, STROKE));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        box.setLayoutParams(lp);
        return box;
    }

    private TextView title(String text, int sizeSp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(sizeSp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private Button button(String text, boolean primary) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(primary ? Color.WHITE : ACCENT);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(primary
            ? clickableBg(ACCENT, 14, 0, Color.argb(90, 255, 255, 255))
            : clickableBg(FIELD, 14, STROKE, Color.argb(60, 88, 166, 255)));
        b.setPadding(dp(12), dp(10), dp(12), dp(10));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        attachPress(b);
        return b;
    }

    private EditText field(String hint, String value, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(16);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setSingleLine(true);
        e.setInputType(inputType);
        e.setBackground(round(FIELD, 12, STROKE));
        e.setPadding(dp(12), dp(12), dp(12), dp(12));
        return e;
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);

        final boolean land = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        if (land) root.setPadding(dp(14), dp(10), dp(14), dp(10));
        else root.setPadding(dp(18), dp(18), dp(18), dp(18));

        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.HORIZONTAL);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        brand.addView(logo, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView appTitle = title("局域网代理", 26, TEXT, true);
        appTitle.setPadding(dp(10), 0, 0, 0);
        brand.addView(appTitle);
        root.addView(brand);
        TextView sub = title("把系统 HTTP 代理指向局域网内的代理服务器", 13, MUTED, false);
        sub.setPadding(0, dp(4), 0, land ? dp(8) : dp(16));
        root.addView(sub);

        LinearLayout leftCol, rightCol;
        if (land) {
            LinearLayout cols = new LinearLayout(this);
            cols.setOrientation(LinearLayout.HORIZONTAL);
            cols.setBaselineAligned(false);
            leftCol = new LinearLayout(this);
            leftCol.setOrientation(LinearLayout.VERTICAL);
            rightCol = new LinearLayout(this);
            rightCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            llp.rightMargin = dp(10);
            cols.addView(leftCol, llp);
            cols.addView(rightCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            root.addView(cols, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            leftCol = root;
            rightCol = root;
        }

        // 本机 IP 卡片
        LinearLayout ipCard = card();
        ipCard.addView(title("本机设备 IP", 14, MUTED, false));
        LinearLayout ipRow = new LinearLayout(this);
        ipRow.setOrientation(LinearLayout.HORIZONTAL);
        ipRow.setGravity(Gravity.CENTER_VERTICAL);
        ipRow.setPadding(0, dp(4), 0, 0);
        ipText = title("检测中…", 22, ACCENT, true);
        ipRow.addView(ipText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView redetect = title("重新检测", 14, ACCENT, true);
        redetect.setPadding(dp(10), dp(6), dp(4), dp(6));
        redetect.setBackground(clickableBg(Color.TRANSPARENT, 10, 0, Color.argb(60, 88, 166, 255)));
        attachPress(redetect);
        redetect.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { detectIp(); }
        });
        ipRow.addView(redetect);
        ipCard.addView(ipRow);
        TextView ipHint = title("代理服务器（如手机）需与本机处于同一局域网", 12, MUTED, false);
        ipHint.setPadding(0, dp(2), 0, 0);
        ipCard.addView(ipHint);
        Button scanBtn = button("扫描局域网设备", false);
        scanBtn.setTextSize(14);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(10);
        scanBtn.setLayoutParams(slp);
        scanBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { scanLanDevices(); } });
        ipCard.addView(scanBtn);
        scanStatus = title("", 12, MUTED, false);
        scanStatus.setPadding(0, dp(6), 0, 0);
        ipCard.addView(scanStatus);
        lanCacheLink = title("", 12, ACCENT, false);
        lanCacheLink.getPaint().setFlags(lanCacheLink.getPaint().getFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        lanCacheLink.setGravity(Gravity.END);
        lanCacheLink.setPadding(0, dp(4), 0, 0);
        lanCacheLink.setVisibility(View.GONE);
        lanCacheLink.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showLanDialog(loadCachedDevices()); }
        });
        ipCard.addView(lanCacheLink, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        leftCol.addView(ipCard);

        // 授权模块（可折叠：点击标题展开/收起二级内容）
        LinearLayout authCard = card();
        LinearLayout authHeader = new LinearLayout(this);
        authHeader.setOrientation(LinearLayout.HORIZONTAL);
        authHeader.setGravity(Gravity.CENTER_VERTICAL);
        authHeader.setPadding(0, dp(2), 0, dp(2));
        LinearLayout authTitleBox = new LinearLayout(this);
        authTitleBox.setOrientation(LinearLayout.VERTICAL);
        authTitleBox.addView(title("授权模块", 16, TEXT, true));
        permText = title("", 13, ERR, false);
        permText.setPadding(0, dp(2), 0, 0);
        authTitleBox.addView(permText);
        authHeader.addView(authTitleBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        authToggle = title("展开 ▾", 14, ACCENT, true);
        authToggle.setPadding(dp(8), dp(6), dp(4), dp(6));
        authHeader.addView(authToggle);
        authHeader.setBackground(clickableBg(Color.TRANSPARENT, 12, 0, Color.argb(40, 88, 166, 255)));
        attachPress(authHeader);
        authCard.addView(authHeader);

        authContent = new LinearLayout(this);
        authContent.setOrientation(LinearLayout.VERTICAL);
        authContent.setPadding(0, dp(8), 0, 0);

        final TextView tutorialToggle = title("授权教程 ▾", 12, ACCENT, false);
        tutorialToggle.getPaint().setFlags(tutorialToggle.getPaint().getFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        tutorialToggle.setPadding(0, 0, dp(6), dp(4));
        final TextView tutorialText = title(
            "1. 已 root：直接点「一键授权」，会自动执行 su 授权。\n"
            + "2. Android 11+ 未 root：打开 开发者选项 → 无线调试 → 使用配对码配对设备，点「无线调试」按钮，填入系统弹窗显示的 6 位配对码和 IP 地址:端口，连接端口可留空自动发现。\n"
            + "3. 已装 Shizuku：启动 Shizuku 服务后点「Shizuku 授权」。\n"
            + "4. 其他情况：用另一台设备执行 adb shell pm grant com.dsh.lanproxy android.permission.WRITE_SECURE_SETTINGS。",
            12, MUTED, false);
        tutorialText.setLineSpacing(dp(2), 1.15f);
        tutorialText.setPadding(0, 0, 0, dp(6));
        tutorialText.setVisibility(View.GONE);
        tutorialToggle.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean show = tutorialText.getVisibility() != View.VISIBLE;
                tutorialText.setVisibility(show ? View.VISIBLE : View.GONE);
                tutorialToggle.setText(show ? "授权教程 ▴" : "授权教程 ▾");
            }
        });
        authContent.addView(tutorialToggle);
        authContent.addView(tutorialText);

        LinearLayout permRow = new LinearLayout(this);
        permRow.setOrientation(LinearLayout.HORIZONTAL);
        permRow.setGravity(Gravity.CENTER_VERTICAL);
        permRow.setPadding(0, dp(2), 0, 0);
        Button grant = button("一键授权", true);
        grant.setTextSize(14);
        grant.setPadding(dp(14), dp(8), dp(14), dp(8));
        permRow.addView(grant);
        TextView permHint = title("已 root 设备点「一键授权」直接 su 授权；未 root 用 Shizuku 或无线调试配对", 12, MUTED, false);
        permHint.setPadding(dp(10), 0, 0, 0);
        permRow.addView(permHint, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        authContent.addView(permRow);

        LinearLayout authRow = new LinearLayout(this);
        authRow.setOrientation(LinearLayout.HORIZONTAL);
        authRow.setPadding(0, dp(8), 0, 0);
        Button shizukuBtn = button("Shizuku 授权", false);
        shizukuBtn.setTextSize(14);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        alp.rightMargin = dp(8);
        authRow.addView(shizukuBtn, alp);
        Button wifiBtn = button("无线调试", false);
        wifiBtn.setTextSize(14);
        authRow.addView(wifiBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        authContent.addView(authRow);

        TextView checkTitle = title("授权检测", 13, MUTED, false);
        checkTitle.setPadding(0, dp(12), 0, 0);
        authContent.addView(checkTitle);
        String[] names = new String[]{"Root 授权", "Shizuku 授权", "无线调试授权", "系统代理权限"};
        authRows = new TextView[names.length];
        for (int i = 0; i < names.length; i++) {
            authRows[i] = title("○ " + names[i], 14, MUTED, false);
            authRows[i].setPadding(0, dp(6), 0, 0);
            authContent.addView(authRows[i]);
        }
        authCard.addView(authContent);

        boolean expanded = sp.getBoolean("auth_expanded", false);
        authContent.setVisibility(expanded ? View.VISIBLE : View.GONE);
        authToggle.setText(expanded ? "收起 ▴" : "展开 ▾");
        authHeader.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean show = authContent.getVisibility() != View.VISIBLE;
                authContent.setVisibility(show ? View.VISIBLE : View.GONE);
                authToggle.setText(show ? "收起 ▴" : "展开 ▾");
                sp.edit().putBoolean("auth_expanded", show).apply();
            }
        });
        leftCol.addView(authCard);

        // 代理地址卡片
        LinearLayout proxyCard = card();
        proxyCard.addView(title("代理服务器地址", 14, MUTED, false));
        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setPadding(0, dp(10), 0, 0);
        hostEdit = field("代理 IP，例如 192.168.5.70", sp.getString("host", "192.168.5.70"), InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.7f);
        hlp.rightMargin = dp(8);
        inputRow.addView(hostEdit, hlp);
        portEdit = field("端口", sp.getString("port", "7890"), InputType.TYPE_CLASS_NUMBER);
        portEdit.setTextSize(16);
        inputRow.addView(portEdit, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f));
        proxyCard.addView(inputRow);

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setPadding(0, dp(12), 0, 0);
        Button enable = button("启用代理", true);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        blp.rightMargin = dp(8);
        row1.addView(enable, blp);
        Button disable = button("关闭代理", false);
        row1.addView(disable, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        proxyCard.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setPadding(0, dp(8), 0, 0);
        Button test = button("测试连接", false);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tlp.rightMargin = dp(8);
        row2.addView(test, tlp);
        Button refresh = button("刷新状态", false);
        row2.addView(refresh, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        proxyCard.addView(row2);

        statusText = title("", 13, OK, false);
        statusText.setPadding(0, dp(10), 0, 0);
        proxyCard.addView(statusText);

        resultText = title("", 13, TEXT, false);
        resultText.setPadding(0, dp(4), 0, 0);
        proxyCard.addView(resultText);
        rightCol.addView(proxyCard);

        // 配置方案卡片
        LinearLayout profileCard = card();
        profileCard.addView(title("配置方案", 14, MUTED, false));
        TextView ph = title("为常用地址起个名字，换设备时直接切换，无需重新输入", 12, MUTED, false);
        ph.setPadding(0, dp(2), 0, dp(8));
        profileCard.addView(ph);

        spinnerAdapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getView(position, convertView, parent);
                tv.setTextSize(15);
                tv.setTextColor(TEXT);
                tv.setPadding(dp(12), dp(11), dp(12), dp(11));
                return tv;
            }
            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getDropDownView(position, convertView, parent);
                tv.setTextSize(15);
                tv.setTextColor(TEXT);
                tv.setBackgroundColor(CARD);
                tv.setPadding(dp(14), dp(12), dp(14), dp(12));
                return tv;
            }
        };

        spinner = new Spinner(this);
        spinner.setBackground(round(FIELD, 12, STROKE));
        spinner.setPadding(dp(4), dp(2), dp(4), dp(2));
        spinner.setAdapter(spinnerAdapter);
        profileCard.addView(spinner, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout prow = new LinearLayout(this);
        prow.setOrientation(LinearLayout.HORIZONTAL);
        prow.setPadding(0, dp(10), 0, 0);
        Button saveProfile = button("保存当前配置", false);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        plp.rightMargin = dp(8);
        prow.addView(saveProfile, plp);
        Button delProfile = button("删除配置", false);
        prow.addView(delProfile, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        profileCard.addView(prow);
        rightCol.addView(profileCard);

        // 关于模块（独立卡片，默认收起，放最底部；含检查更新与作者/仓库/酷安/版本）
        LinearLayout aboutCard = card();
        LinearLayout aboutHeader = new LinearLayout(this);
        aboutHeader.setOrientation(LinearLayout.HORIZONTAL);
        aboutHeader.setGravity(Gravity.CENTER_VERTICAL);
        aboutHeader.setPadding(0, dp(2), 0, dp(2));
        LinearLayout aboutTitleBox = new LinearLayout(this);
        aboutTitleBox.setOrientation(LinearLayout.VERTICAL);
        aboutTitleBox.addView(title("关于", 16, TEXT, true));
        String ver = "2.1";
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) { }
        TextView aboutSub = title("版本 v" + ver, 12, MUTED, false);
        aboutSub.setPadding(0, dp(2), 0, 0);
        aboutTitleBox.addView(aboutSub);
        aboutHeader.addView(aboutTitleBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        final TextView aboutToggle = title("展开 ▾", 14, ACCENT, true);
        aboutToggle.setPadding(dp(8), dp(6), dp(4), dp(6));
        aboutHeader.addView(aboutToggle);
        aboutHeader.setBackground(clickableBg(Color.TRANSPARENT, 12, 0, Color.argb(40, 88, 166, 255)));
        attachPress(aboutHeader);
        aboutCard.addView(aboutHeader);

        final LinearLayout aboutContent = new LinearLayout(this);
        aboutContent.setOrientation(LinearLayout.VERTICAL);
        aboutContent.setGravity(Gravity.CENTER_HORIZONTAL);
        aboutContent.setPadding(0, dp(10), 0, dp(4));

        checkUpdateBtn = button("检查更新", false);
        checkUpdateBtn.setTextSize(14);
        checkUpdateBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { checkUpdate(true); }
        });
        aboutContent.addView(checkUpdateBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView authorTv = title("作者  " + AUTHOR, 13, MUTED, false);
        authorTv.setPadding(0, dp(12), 0, 0);
        aboutContent.addView(authorTv);

        LinearLayout repoRow = new LinearLayout(this);
        repoRow.setOrientation(LinearLayout.HORIZONTAL);
        repoRow.setGravity(Gravity.CENTER_VERTICAL);
        repoRow.addView(title("仓库", 13, MUTED, false));
        TextView repoLink = linkText(REPO_LABEL);
        repoLink.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openLink(REPO_URL); }
        });
        repoRow.addView(repoLink);
        aboutContent.addView(repoRow);

        LinearLayout coolRow = new LinearLayout(this);
        coolRow.setOrientation(LinearLayout.HORIZONTAL);
        coolRow.setGravity(Gravity.CENTER_VERTICAL);
        coolRow.addView(title("酷安", 13, MUTED, false));
        TextView coolLink = linkText(COOLAPK_LABEL);
        coolLink.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openLink(COOLAPK_URL); }
        });
        coolRow.addView(coolLink);
        aboutContent.addView(coolRow);

        TextView verText = title("版本 v" + ver, 12, MUTED, false);
        verText.setPadding(0, dp(6), 0, 0);
        aboutContent.addView(verText);

        aboutCard.addView(aboutContent);
        boolean aboutExpanded = sp.getBoolean("about_expanded", false);
        aboutContent.setVisibility(aboutExpanded ? View.VISIBLE : View.GONE);
        aboutToggle.setText(aboutExpanded ? "收起 ▴" : "展开 ▾");
        aboutHeader.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean show = aboutContent.getVisibility() != View.VISIBLE;
                aboutContent.setVisibility(show ? View.VISIBLE : View.GONE);
                aboutToggle.setText(show ? "收起 ▴" : "展开 ▾");
                sp.edit().putBoolean("about_expanded", show).apply();
            }
        });
        rightCol.addView(aboutCard);

        scroll.addView(root);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (suppressSpinner) return;
                applyProfile(position);
            }
            public void onNothingSelected(AdapterView<?> parent) { }
        });

        enable.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { enableProxy(); } });
        disable.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { disableProxy(); } });
        test.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { testProxy(); } });
        refresh.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { refreshStatus(); verifyAuthState(); } });
        grant.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { grantPermissionFlow(); } });
        shizukuBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { shizukuFlow(); } });
        wifiBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { wirelessDebuggingFlow(); } });
        saveProfile.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { askSaveProfile(); } });
        delProfile.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { askDeleteProfile(); } });
        refreshProfileSpinner();
        return scroll;
    }

    // ---------- 系统代理权限 ----------

    private boolean hasWriteSecureSettings() {
        if (Build.VERSION.SDK_INT >= 23) {
            return checkSelfPermission(PERM) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private void refreshPermission() {
        if (permText == null) return;
        boolean ok = hasWriteSecureSettings();
        if (ok) {
            permText.setText("已授权，可修改系统代理");
            permText.setTextColor(OK);
        } else if ("wireless".equals(sp.getString("auth_source", ""))) {
            permText.setText("已通过无线调试 Shell 控制代理");
            permText.setTextColor(OK);
        } else {
            permText.setText("未授权，代理无法生效");
            permText.setTextColor(ERR);
        }
        refreshAuthList();
    }

    private boolean hasRootBinary() {
        String[] paths = new String[]{"/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/system/sbin/su", "/vendor/bin/su"};
        for (String path : paths) {
            try { if (new java.io.File(path).exists()) return true; } catch (Throwable ignored) { }
        }
        return false;
    }

    private boolean shizukuReady() {
        try {
            return isInstalled(SHIZUKU_PKG) && Shizuku.pingBinder()
                && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) { return false; }
    }

    private void refreshAuthList() {
        if (authRows == null) return;
        boolean perm = hasWriteSecureSettings();
        String src = sp.getString("auth_source", "");
        boolean rootUsed = perm && "root".equals(src);
        boolean shizukuUsed = perm && "shizuku".equals(src);
        boolean wirelessUsed = "wireless".equals(src);
        boolean paired = sp.getBoolean("wdb_paired", false);

        // Root
        if (rootUsed) { authRows[0].setText("✓ Root 授权：已用于授权"); authRows[0].setTextColor(OK); }
        else if (hasRootBinary()) { authRows[0].setText("○ Root 权限可用，未用于授权"); authRows[0].setTextColor(MUTED); }
        else { authRows[0].setText("○ Root：未检测到"); authRows[0].setTextColor(MUTED); }
        // Shizuku
        if (shizukuUsed) { authRows[1].setText("✓ Shizuku 授权：已用于授权"); authRows[1].setTextColor(OK); }
        else if (shizukuReady()) { authRows[1].setText("○ Shizuku 已就绪，未用于授权"); authRows[1].setTextColor(MUTED); }
        else { authRows[1].setText("○ Shizuku：未运行或未授权"); authRows[1].setTextColor(MUTED); }
        // 无线调试
        if (wirelessUsed) { authRows[2].setText("✓ 无线调试授权：已通过 Shell 控制代理"); authRows[2].setTextColor(OK); }
        else if (paired) { authRows[2].setText("○ 无线调试已配对，未用于本次授权"); authRows[2].setTextColor(MUTED); }
        else { authRows[2].setText("○ 无线调试：未配对"); authRows[2].setTextColor(MUTED); }
        // 系统权限
        if (perm) { authRows[3].setText("✓ 系统代理权限：已授予"); authRows[3].setTextColor(OK); }
        else if (wirelessUsed) { authRows[3].setText("○ 系统代理权限未授予（已通过无线调试 Shell 控制代理）"); authRows[3].setTextColor(MUTED); }
        else { authRows[3].setText("○ 系统代理权限：未授予"); authRows[3].setTextColor(ERR); }
    }

    private void markAuthSource(String src) {
        sp.edit().putString("auth_source", src).apply();
        refreshAuthList();
    }

    private void grantPermissionFlow() {
        if (hasWriteSecureSettings()) {
            show("已获得 WRITE_SECURE_SETTINGS 权限", true);
            refreshPermission();
            return;
        }
        // 1) 已 root 设备：尝试直接 su 授权
        boolean rooted = false;
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "pm grant " + getPackageName() + " " + PERM});
            rooted = p.waitFor() == 0;
        } catch (Exception ignored) { }
        if (rooted && hasWriteSecureSettings()) {
            markAuthSource("root");
            refreshPermission();
            show("已通过 root 完成授权", true);
            return;
        }
        // 2) Shizuku 已就绪时优先用 Shizuku 执行
        if (shizukuReady()) {
            shizukuFlow();
            return;
        }
        // 3) 已配对过无线调试：直接复用无线 ADB 自动执行授权
        if (sp.getBoolean("wdb_paired", false)) {
            autoWirelessGrant();
            return;
        }
        String cmd = "adb shell pm grant " + getPackageName() + " " + PERM;
        String localCmd = "pm grant " + getPackageName() + " " + PERM;
        new AlertDialog.Builder(this)
            .setTitle("需要 ADB 授权")
            .setMessage("WRITE_SECURE_SETTINGS 是系统签名级权限，普通应用无法弹窗申请。\n\n"
                + "方式一：在另一台设备（手机/电脑）执行：\n" + cmd + "\n\n"
                + "方式二：已 root 的设备直接执行：\n" + localCmd + "\n\n"
                + "电视/盒子可先在开发者选项开启「网络调试 / ADB 调试」，再在同一局域网用 adb connect <电视IP>:5555 后执行。")
            .setPositiveButton("复制命令", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int which) {
                    try {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(ClipData.newPlainText("adb grant", "adb shell pm grant " + getPackageName() + " " + PERM));
                        show("命令已复制", true);
                    } catch (Exception e) { show("复制失败", false); }
                }
            })
            .setNeutralButton("无线调试配对", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int which) {
                    wirelessDebuggingFlow();
                }
            })
            .setNegativeButton("关闭", null)
            .show();
    }

    // ---------- Shizuku / 无线调试授权 ----------

    private boolean isInstalled(String pkg) {
        try { getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Exception e) { return false; }
    }

    private void shizukuFlow() {
        if (hasWriteSecureSettings()) { show("已获得权限，无需再次授权", true); refreshPermission(); return; }
        if (!isInstalled(SHIZUKU_PKG)) {
            new AlertDialog.Builder(this)
                .setTitle("未安装 Shizuku")
                .setMessage("Shizuku 可以通过无线调试或 root 提供服务，让本应用无需电脑即可执行授权命令。\n\n请先安装并启动 Shizuku（可在酷安或 GitHub 获取）。")
                .setPositiveButton("打开下载页", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        openLink("https://github.com/RikkaApps/Shizuku/releases");
                    }
                })
                .setNegativeButton("关闭", null).show();
            return;
        }
        if (!Shizuku.pingBinder()) {
            new AlertDialog.Builder(this)
                .setTitle("Shizuku 服务未运行")
                .setMessage("请先打开 Shizuku，按提示通过「无线调试」或 root 启动服务，再回到这里点击「Shizuku 授权」。")
                .setPositiveButton("打开 Shizuku", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        try {
                            Intent i = getPackageManager().getLaunchIntentForPackage(SHIZUKU_PKG);
                            if (i != null) startActivity(i);
                        } catch (Exception e) { show("无法打开 Shizuku", false); }
                    }
                })
                .setNegativeButton("关闭", null).show();
            return;
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            runShizukuGrant();
        } else {
            Shizuku.requestPermission(1);
        }
    }

    private void runShizukuGrant() {
        show("正在通过 Shizuku 授权…", true);
        new Thread(new Runnable() {
            public void run() {
                String err = null;
                try {
                    java.lang.reflect.Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
                    m.setAccessible(true);
                    ShizukuRemoteProcess proc = (ShizukuRemoteProcess) m.invoke(null,
                        new String[]{"sh", "-c", "pm grant " + getPackageName() + " " + PERM}, null, null);
                    proc.waitFor();
                } catch (Throwable t) {
                    err = t.getClass().getSimpleName();
                }
                final String e = err;
                ui.post(new Runnable() {
                    public void run() {
                        refreshPermission();
                        if (hasWriteSecureSettings()) { markAuthSource("shizuku"); show("已通过 Shizuku 完成授权", true); }
                        else show("Shizuku 授权失败" + (e == null ? "" : "：" + e), false);
                    }
                });
            }
        }).start();
    }

    private String readAssetText(String name) {
        try {
            InputStream in = getAssets().open("shizuku/" + name);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
            return new String(bos.toByteArray(), "UTF-8");
        } catch (Throwable t) { return null; }
    }

    private EditText numInput(String hint, String value, int type) {
        EditText e = field(hint, value, type);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        e.setLayoutParams(lp);
        return e;
    }

    private void wirelessDebuggingFlow() {
        if (hasWriteSecureSettings()) { show("已获得权限，无需再次授权", true); refreshPermission(); return; }
        if (Build.VERSION.SDK_INT < 30) {
            new AlertDialog.Builder(this)
                .setTitle("无线调试（Android 11 以下）")
                .setMessage("本机 ADB 配对需要 Android 11+ 的「无线调试」功能。\n\n"
                    + "Android 11 以下可先在另一台设备执行：\nadb tcpip 5555\nadb connect <本机IP>:5555\n"
                    + "再执行：\nadb shell pm grant " + getPackageName() + " " + PERM + "\n\n"
                    + "已 root 的设备直接点「一键授权」即可。")
                .setPositiveButton("复制 tcpip 命令", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        try {
                            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                            cm.setPrimaryClip(ClipData.newPlainText("adb", "adb tcpip 5555"));
                            show("命令已复制：adb tcpip 5555", true);
                        } catch (Exception e) { show("复制失败", false); }
                    }
                })
                .setNeutralButton("打开开发者选项", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        try { startActivity(new Intent("android.settings.APPLICATION_DEVELOPMENT_SETTINGS")); }
                        catch (Exception e) { show("无法打开开发者选项", false); }
                    }
                })
                .setNegativeButton("关闭", null).show();
            return;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(4));
        TextView tip = title("在系统「无线调试 → 使用配对码配对设备」弹窗中可以看到：\n• WLAN 配对码（6 位）\n• IP 地址和端口（如 192.168.5.70:35135）\n\n把配对码和端口填到下面，连接端口可留空自动发现。应用会用内置密钥完成配对并执行授权命令。", 12, MUTED, false);
        tip.setLineSpacing(dp(2), 1.1f);
        box.addView(tip);
        final EditText codeEdit = field("WLAN 配对码（系统弹窗里的 6 位数字）", "", InputType.TYPE_CLASS_NUMBER);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(8);
        codeEdit.setLayoutParams(clp);
        box.addView(codeEdit);
        final EditText pairAddrEdit = field("配对地址，如 192.168.5.70:35135", sp.getString("wdb_pair_addr", ""), InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dp(8);
        pairAddrEdit.setLayoutParams(plp);
        box.addView(pairAddrEdit);
        final EditText connectPortEdit = field("连接端口（可留空，自动发现）", sp.getString("wdb_connect_port", ""), InputType.TYPE_CLASS_NUMBER);
        LinearLayout.LayoutParams cplp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cplp.topMargin = dp(8);
        connectPortEdit.setLayoutParams(cplp);
        box.addView(connectPortEdit);

        AlertDialog.Builder b = new AlertDialog.Builder(this)
            .setTitle("无线调试配对并授权")
            .setView(box)
            .setPositiveButton("开始配对", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int which) {
                    String code = codeEdit.getText().toString().trim();
                    if (code.length() != 6) { show("请输入系统弹窗里的 6 位配对码", false); return; }
                    String addr = pairAddrEdit.getText().toString().trim();
                    int pp = parsePort(addr);
                    if (pp < 1 || pp > 65535) { show("配对地址不正确，应类似 192.168.5.70:35135", false); return; }
                    int cp = -1;
                    String cps = connectPortEdit.getText().toString().trim();
                    if (cps.length() > 0) {
                        try { cp = Integer.parseInt(cps); } catch (Exception e) { cp = -1; }
                        if (cp < 1 || cp > 65535) { show("连接端口不正确", false); return; }
                    }
                    sp.edit().putString("wdb_pair_addr", addr).putString("wdb_connect_port", cp > 0 ? String.valueOf(cp) : "").apply();
                    wirelessPairAndGrant(pp, code, cp);
                }
            })
            .setNeutralButton("无线调试设置", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int which) {
                    try { startActivity(new Intent("android.settings.WIRELESS_DEBUGGING_SETTINGS")); }
                    catch (Exception e) { show("无法打开无线调试设置", false); }
                }
            })
            .setNegativeButton("关闭", null);
        b.show();
    }

    private int parsePort(String addr) {
        if (addr == null) return -1;
        addr = addr.trim();
        int idx = addr.lastIndexOf(':');
        if (idx < 0) return -1;
        try { return Integer.parseInt(addr.substring(idx + 1)); } catch (Exception e) { return -1; }
    }

    /** 通过 mDNS 发现无线调试连接端口（_adb-tls-connect）。 */
    private int mdnsConnectPort() {
        try {
            final AtomicInteger port = new AtomicInteger(-1);
            final CountDownLatch latch = new CountDownLatch(1);
            final NsdManager nsd = (NsdManager) getSystemService(Context.NSD_SERVICE);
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
            latch.await(3500, TimeUnit.MILLISECONDS);
            try { nsd.stopServiceDiscovery(l); } catch (Throwable ignored) { }
            if (port.get() > 0) return port.get();
        } catch (Throwable ignored) { }
        return -1;
    }

    /** 兜底：读取 /proc/net/tcp(6) 的 LISTEN 端口，范围 30000-65535 作为候选。 */
    private List<Integer> procListenPorts() {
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

    /** 依次尝试候选端口建立 ADB 连接并执行授权命令。 */
    private int tryConnectAndGrant(PrivateKey key, String certPem, List<Integer> ports, final StringBuilder out) {
        for (Integer portBox : ports) {
            int port = portBox.intValue();
            for (String host : new String[]{"127.0.0.1", "::1"}) {
                AdbClient c = new AdbClient();
                c.tls = false;
                c.setClientCert(key, certPem);
                try {
                    if (c.connect(host, port, key)) {
                        String r = c.shell("pm grant " + getPackageName() + " " + PERM);
                        if (out != null && r != null) out.append(r.trim());
                        c.close();
                        return port;
                    }
                } catch (Throwable ignored) { }
                try { c.close(); } catch (Throwable ignored) { }
            }
        }
        return -1;
    }

    /** 读取系统属性 service.adb.tls.port（无线调试开启时通常为连接端口）。 */
    private int getPropConnectPort() {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"getprop", "service.adb.tls.port"});
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()));
            String line = br.readLine();
            br.close();
            p.waitFor();
            if (line != null) {
                line = line.trim();
                if (line.length() > 0) {
                    int port = Integer.parseInt(line);
                    if (port > 0 && port <= 65535) return port;
                }
            }
        } catch (Throwable ignored) { }
        return -1;
    }

    /** 兜底：并发扫描本机 30000-65535 的开放端口（仅取前 8 个），用于找不到蓝牙/属性端口时。 */
    private List<Integer> scanOpenLocalPorts() {
        final List<Integer> open = java.util.Collections.synchronizedList(new ArrayList<Integer>());
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(96);
        for (int port = 30000; port <= 65535; port++) {
            if (open.size() >= 8) break;
            final int p = port;
            pool.execute(new Runnable() {
                public void run() {
                    if (open.size() >= 8) return;
                    Socket so = new Socket();
                    try {
                        so.connect(new InetSocketAddress("127.0.0.1", p), 120);
                        open.add(p);
                    } catch (Throwable ignored) { }
                    finally { try { so.close(); } catch (Throwable ignored) { } }
                }
            });
        }
        pool.shutdown();
        try { pool.awaitTermination(10, TimeUnit.SECONDS); } catch (Throwable ignored) { }
        pool.shutdownNow();
        return new ArrayList<Integer>(open);
    }

    /** 收集无线调试连接端口候选：缓存端口 → 系统属性 → mDNS → /proc 监听 → 端口扫描。 */
    private List<Integer> wirelessCandidates() {
        List<Integer> candidates = new ArrayList<Integer>();
        try {
            String cached = sp.getString("wdb_conn_port", "");
            if (cached.length() > 0) {
                int cp = Integer.parseInt(cached);
                if (cp >= 1 && cp <= 65535) candidates.add(cp);
            }
        } catch (Throwable ignored) { }
        int prop = getPropConnectPort();
        if (prop > 0 && !candidates.contains(prop)) candidates.add(prop);
        int mdns = mdnsConnectPort();
        if (mdns > 0 && !candidates.contains(mdns)) candidates.add(mdns);
        for (Integer p : procListenPorts()) if (!candidates.contains(p)) candidates.add(p);
        if (candidates.isEmpty()) candidates.addAll(scanOpenLocalPorts());
        return candidates;
    }

    /** 复用已配对的无线调试自动执行 pm grant。 */
    private void autoWirelessGrant() {
        show("正在通过已配对的无线调试执行授权…", true);
        new Thread(new Runnable() {
            public void run() {
                String msg;
                boolean ok = false;
                try {
                    String keyPem = readAssetText("adbkey.txt");
                    String certPem = readAssetText("adbcert.txt");
                    PrivateKey key = AdbClient.loadKey(keyPem);
                    List<Integer> candidates = wirelessCandidates();
                    StringBuilder out = new StringBuilder();
                    int port = tryConnectAndGrant(key, certPem, candidates, out);
                    if (port > 0) sp.edit().putString("wdb_conn_port", String.valueOf(port)).apply();
                    if (port > 0 && hasWriteSecureSettings()) {
                        ok = true;
                        msg = "已通过无线调试完成授权";
                    } else if (port > 0) {
                        // 系统拒绝 shell 授予该权限（Android 15/16 常见），改为验证 shell 通道可直接设置代理
                        String probe = WdbShell.exec(MainActivity.this, "settings get global http_proxy");
                        if (probe != null) {
                            ok = true;
                            msg = "无线调试已连接；系统不允许 shell 授予权限，将直接通过无线调试写入系统代理设置";
                        } else {
                            msg = "无线调试已连接，但无法执行 shell 命令";
                        }
                    } else {
                        sp.edit().remove("auth_source").putBoolean("wdb_paired", false).apply();
                        msg = "未连接到无线调试（请确认无线调试已开启），已清除失效的无线调试授权，可点「无线调试」重新配对";
                    }
                } catch (Throwable t) {
                    msg = "无线调试授权异常：" + (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage());
                }
                final boolean fok = ok;
                final String fm = msg;
                ui.post(new Runnable() {
                    public void run() {
                        refreshPermission();
                        if (fok) markAuthSource("wireless");
                        refreshAuthList();
                        show(fm, fok);
                    }
                });
            }
        }).start();
    }

    private void wirelessPairAndGrant(final int pairPort, final String code, final int userConnectPort) {
        show("正在配对并授权，请保持系统配对弹窗不要关闭…", true);
        new Thread(new Runnable() {
            public void run() {
                String msg;
                boolean ok = false;
                try {
                    String keyPem = readAssetText("adbkey.txt");
                    String certPem = readAssetText("adbcert.txt");
                    AdbPairClient.Result pr = AdbPairClient.pair("127.0.0.1", pairPort, code, keyPem, certPem);
                    if (!pr.ok) {
                        msg = "配对失败：" + pr.message;
                    } else {
                        PrivateKey key = AdbClient.loadKey(keyPem);
                        List<Integer> candidates = new ArrayList<Integer>();
                        if (userConnectPort > 0) candidates.add(userConnectPort);
                        else candidates.addAll(wirelessCandidates());
                        StringBuilder out = new StringBuilder();
                        int connectedPort = tryConnectAndGrant(key, certPem, candidates, out);
                        sp.edit().putBoolean("wdb_paired", true).apply();
                        if (connectedPort > 0) sp.edit().putString("wdb_conn_port", String.valueOf(connectedPort)).apply();
                        if (connectedPort > 0 && hasWriteSecureSettings()) {
                            ok = true;
                            msg = "无线调试配对并授权成功";
                        } else if (connectedPort > 0) {
                            String probe = WdbShell.exec(MainActivity.this, "settings get global http_proxy");
                            if (probe != null) {
                                ok = true;
                                msg = "无线调试配对成功；系统不允许 shell 授予权限，将直接通过无线调试写入系统代理设置";
                            } else {
                                msg = "已配对，但无法执行 shell 命令";
                            }
                        } else {
                            msg = "配对成功，但未找到可用的连接端口，请在无线调试页面查看端口后手动填写";
                        }
                    }
                } catch (Throwable t) {
                    msg = "无线调试授权异常：" + (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage());
                }
                final boolean fok = ok;
                final String fm = msg;
                ui.post(new Runnable() {
                    public void run() {
                        refreshPermission();
                        if (fok) markAuthSource("wireless");
                        refreshAuthList();
                        show(fm, fok);
                    }
                });
            }
        }).start();
    }

    // ---------- 检查更新 ----------

    private int versionCodeOf(String tag) {
        try {
            String t = tag == null ? "" : tag.trim();
            if (t.startsWith("v") || t.startsWith("V")) t = t.substring(1);
            String[] p = t.split("\\.");
            return Integer.parseInt(p[0]) * 10000 + (p.length > 1 ? Integer.parseInt(p[1]) * 100 : 0);
        } catch (Throwable e) { return 0; }
    }

    private int currentVersionCode() {
        try {
            String v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            int c = versionCodeOf(v);
            return c > 0 ? c : 0;
        } catch (Throwable e) { return 0; }
    }

    private void checkUpdate(final boolean manual) {
        if (manual && checkUpdateBtn != null) { checkUpdateBtn.setText("正在检查…"); }
        new Thread(new Runnable() {
            public void run() {
                String tag = null, body = null, apkUrl = null;
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(UPDATE_API).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(8000);
                    c.setRequestProperty("Accept", "application/vnd.github+json");
                    c.setRequestProperty("User-Agent", "lanproxy-android");
                    if (c.getResponseCode() == 200) {
                        InputStream in = c.getInputStream();
                        ByteArrayOutputStream bos = new ByteArrayOutputStream();
                        byte[] buf = new byte[4096]; int n;
                        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                        in.close();
                        JSONObject o = new JSONObject(new String(bos.toByteArray(), "UTF-8"));
                        tag = o.optString("tag_name", "");
                        body = o.optString("body", "");
                        JSONArray assets = o.optJSONArray("assets");
                        if (assets != null) {
                            for (int i = 0; i < assets.length(); i++) {
                                JSONObject a = assets.getJSONObject(i);
                                String nm = a.optString("name", "");
                                if (nm.endsWith(".apk")) { apkUrl = a.optString("browser_download_url", ""); break; }
                            }
                        }
                    }
                    c.disconnect();
                } catch (Throwable ignored) { }
                final String ftag = tag, fbody = body, furl = apkUrl;
                ui.post(new Runnable() {
                    public void run() {
                        if (ftag == null || ftag.length() == 0) {
                            if (manual) { setCheckBtnText("检查失败"); toastOnly("检查更新失败，请检查网络后重试"); }
                            return;
                        }
                        int latest = versionCodeOf(ftag);
                        int cur = currentVersionCode();
                        if (latest <= cur) {
                            if (manual) { setCheckBtnText("已是最新"); toastOnly("已是最新版本 v" + currentVersionName()); }
                            return;
                        }
                        String skipped = sp.getString("skip_update_tag", "");
                        if (!manual && ftag.equals(skipped)) return;
                        if (furl == null || furl.length() == 0) {
                            if (manual) { setCheckBtnText("检查失败"); toastOnly("最新版本未找到 APK 下载链接"); }
                            return;
                        }
                        if (checkUpdateBtn != null) checkUpdateBtn.setText("检查更新");
                        showUpdateDialog(ftag, fbody, furl);
                    }
                });
            }
        }).start();
    }

    private String currentVersionName() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (Throwable t) { return "?"; }
    }

    private void showUpdateDialog(final String tag, String body, final String apkUrl) {
        String msg = body == null ? "" : body.trim();
        if (msg.length() == 0) msg = "发布页未填写更新说明。";
        if (updateDialogObj != null && updateDialogObj.isShowing()) updateDialogObj.dismiss();

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(round(CARD, 20, STROKE));
        panel.setPadding(dp(20), dp(18), dp(20), dp(14));

        panel.addView(title("发现新版本 " + tag, 19, TEXT, true));
        TextView sub = title("最新发行版简介", 12, MUTED, false);
        sub.setPadding(0, dp(3), 0, dp(10));
        panel.addView(sub);

        ScrollView sv = new ScrollView(this);
        TextView bodyTv = title(msg, 13, TEXT, false);
        bodyTv.setLineSpacing(dp(2), 1.2f);
        sv.addView(bodyTv);
        panel.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(200)));

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);
        btnRow.setPadding(0, dp(14), 0, 0);

        TextView neverBtn = title("不再提醒", 12, ACCENT, false);
        neverBtn.getPaint().setFlags(neverBtn.getPaint().getFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        neverBtn.setPadding(dp(2), dp(8), dp(2), dp(8));
        neverBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                sp.edit().putString("skip_update_tag", tag).apply();
                if (updateDialogObj != null) updateDialogObj.dismiss();
                toastOnly("已设置不再提醒该版本");
            }
        });
        btnRow.addView(neverBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        Button cancelBtn = button("取消", false);
        cancelBtn.setTextSize(14);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f);
        clp.rightMargin = dp(8);
        btnRow.addView(cancelBtn, clp);

        Button updateBtn = button("更新", true);
        updateBtn.setTextSize(14);
        btnRow.addView(updateBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f));
        panel.addView(btnRow);

        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(panel);
        d.setCanceledOnTouchOutside(true);
        updateDialogObj = d;
        cancelBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } });
        updateBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { d.dismiss(); startDownloadApk(apkUrl); }
        });
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.9f), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        d.show();
    }

    private Dialog buildDownloadDialog() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(round(CARD, 20, STROKE));
        panel.setPadding(dp(20), dp(18), dp(20), dp(16));
        panel.addView(title("正在下载更新", 18, TEXT, true));
        downloadStatus = title("准备下载…", 13, MUTED, false);
        downloadStatus.setPadding(0, dp(8), 0, dp(12));
        panel.addView(downloadStatus);
        downloadBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        downloadBar.setMax(100);
        downloadBar.setProgress(0);
        downloadBar.setProgressTintList(ColorStateList.valueOf(ACCENT));
        downloadBar.setProgressBackgroundTintList(ColorStateList.valueOf(STROKE));
        panel.addView(downloadBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10)));
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(panel);
        d.setCancelable(false);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.86f), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        return d;
    }

    private void startDownloadApk(final String url) {
        downloadDialog = buildDownloadDialog();
        downloadDialog.show();
        new Thread(new Runnable() {
            public void run() {
                File out = null;
                String err = null;
                try {
                    File dir = getExternalFilesDir("apk");
                    if (dir == null) dir = getFilesDir();
                    dir.mkdirs();
                    out = new File(dir, "lanproxy-update.apk");
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(10000);
                    c.setReadTimeout(30000);
                    c.setInstanceFollowRedirects(true);
                    c.setRequestProperty("User-Agent", "lanproxy-android");
                    int code = c.getResponseCode();
                    if (code != 200) throw new java.io.IOException("HTTP " + code);
                    long total = c.getContentLength();
                    InputStream in = c.getInputStream();
                    FileOutputStream fos = new FileOutputStream(out);
                    byte[] buf = new byte[8192];
                    long done = 0; int n; long last = 0;
                    while ((n = in.read(buf)) > 0) {
                        fos.write(buf, 0, n);
                        done += n;
                        long now = System.currentTimeMillis();
                        if (now - last > 200) {
                            last = now;
                            final int pct = total > 0 ? (int) (done * 100 / total) : -1;
                            final long doneKb = done / 1024;
                            final long totalKb = total / 1024;
                            ui.post(new Runnable() { public void run() {
                                if (downloadBar != null) downloadBar.setProgress(pct >= 0 ? pct : 0);
                                if (downloadStatus != null) downloadStatus.setText("已下载 " + (pct >= 0 ? pct + "%" : doneKb + " KB") + " / 共 " + (totalKb > 0 ? totalKb + " KB" : "未知大小"));
                            }});
                        }
                    }
                    fos.flush(); fos.close(); in.close(); c.disconnect();
                } catch (Throwable t) {
                    err = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
                }
                final File fout = out;
                final String ferr = err;
                ui.post(new Runnable() {
                    public void run() {
                        if (downloadDialog != null && downloadDialog.isShowing()) { try { downloadDialog.dismiss(); } catch (Throwable ignored) { } }
                        if (ferr != null || fout == null || fout.length() == 0) {
                            toastOnly("下载失败：" + (ferr == null ? "文件为空" : ferr));
                            return;
                        }
                        toastOnly("下载完成，正在打开安装器…");
                        installApk(fout);
                    }
                });
            }
        }).start();
    }

    private void installApk(File f) {
        try {
            Uri uri = Uri.parse("content://" + UpdateProvider.AUTHORITY + "/apk");
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            toastOnly("无法打开安装器：" + (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage()));
        }
    }

    // ---------- 本机 IP ----------

    private void detectIp() {
        String ip = null;
        int bestScore = 99;
        try {
            Enumeration<NetworkInterface> ifs = NetworkInterface.getNetworkInterfaces();
            while (ifs != null && ifs.hasMoreElements()) {
                NetworkInterface ni = ifs.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                String n = ni.getName() == null ? "" : ni.getName().toLowerCase();
                int score = 2;
                if (n.startsWith("wlan") || n.startsWith("swlan") || n.startsWith("ap")) score = 0;
                else if (n.startsWith("eth") || n.startsWith("rndis") || n.startsWith("usb")) score = 1;
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress a = addrs.nextElement();
                    if (!(a instanceof Inet4Address) || a.isLoopbackAddress() || !a.isSiteLocalAddress()) continue;
                    if (score < bestScore) {
                        bestScore = score;
                        ip = a.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) { }
        localIp = ip;
        ipText.setText(ip == null ? "未检测到局域网 IP" : ip);
    }

    // ---------- 局域网设备扫描 ----------

    private void scanLanDevices() {
        if (localIp == null) detectIp();
        if (localIp == null) { show("未检测到本机局域网 IP，请先连接 Wi-Fi", false); return; }
        final String lip = localIp;
        scanStatus.setTextColor(MUTED);
        scanStatus.setText("正在扫描局域网设备，请稍候…");
        new Thread(new Runnable() {
            public void run() {
                final List<String[]> devs = scanLan(lip);
                ui.post(new Runnable() {
                    public void run() {
                        scanStatus.setTextColor(OK);
                        scanStatus.setText("扫描完成，共发现 " + devs.size() + " 台设备");
                        saveCachedDevices(devs);
                        showLanDialog(devs);
                    }
                });
            }
        }).start();
    }

    /** 扫描同网段设备：ping 并发探测 + /proc/net/arp 缓存，再尝试反查主机名。 */
    private List<String[]> scanLan(String myIp) {
        String[] seg = myIp.split("\\.");
        String base = seg[0] + "." + seg[1] + "." + seg[2] + ".";
        java.util.Map<String, String> macs = new java.util.HashMap<String, String>();
        try {
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader("/proc/net/arp"));
            String line;
            boolean first = true;
            while ((line = br.readLine()) != null) {
                if (first) { first = false; continue; }
                String[] cols = line.trim().split("\\s+");
                if (cols.length >= 4 && !"00:00:00:00:00:00".equals(cols[3])) macs.put(cols[0], cols[3]);
            }
            br.close();
        } catch (Throwable ignored) { }

        final java.util.Set<String> found = java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<String>());
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(48);
        final CountDownLatch latch = new CountDownLatch(254);
        for (int i = 1; i <= 254; i++) {
            final String host = base + i;
            if (host.equals(myIp)) { latch.countDown(); continue; }
            pool.execute(new Runnable() {
                public void run() {
                    try {
                        Process pr = Runtime.getRuntime().exec(new String[]{"/system/bin/ping", "-c", "1", "-W", "1", host});
                        if (pr.waitFor() == 0) found.add(host);
                    } catch (Throwable ignored) { }
                    finally { latch.countDown(); }
                }
            });
        }
        try { latch.await(12, TimeUnit.SECONDS); } catch (Throwable ignored) { }
        pool.shutdownNow();
        found.addAll(macs.keySet());

        List<String> sorted = new ArrayList<String>(found);
        java.util.Collections.sort(sorted, new java.util.Comparator<String>() {
            public int compare(String a, String b) {
                try { return Integer.compare(Integer.parseInt(a.substring(a.lastIndexOf('.') + 1)), Integer.parseInt(b.substring(b.lastIndexOf('.') + 1))); }
                catch (Exception e) { return a.compareTo(b); }
            }
        });
        // 先尝试 SSDP/UPnP 与 NetBIOS 获取真实设备名
        final java.util.Map<String, String> ssdp = ssdpNames();
        List<String[]> out = new ArrayList<String[]>();
        java.util.concurrent.ExecutorService dnsPool = java.util.concurrent.Executors.newFixedThreadPool(16);
        for (final String ip : sorted) {
            String name = "未知设备";
            String upnp = ssdp.get(ip);
            if (upnp != null && upnp.length() > 0) name = upnp;
            if (name.equals("未知设备")) {
                String nb = netbiosName(ip);
                if (nb != null && nb.length() > 0) name = nb;
            }
            if (name.equals("未知设备")) {
                try {
                    java.util.concurrent.Future<String> f = dnsPool.submit(new java.util.concurrent.Callable<String>() {
                        public String call() {
                            try { return InetAddress.getByName(ip).getCanonicalHostName(); } catch (Throwable t) { return null; }
                        }
                    });
                    String n = f.get(600, TimeUnit.MILLISECONDS);
                    if (n != null && n.length() > 0 && !n.equals(ip)) name = n;
                } catch (Throwable ignored) { }
            }
            String rawName = name;
            String custom = getCustomName(ip);
            String display = (custom != null && custom.length() > 0) ? (custom + "(" + rawName + ")") : rawName;
            String mac = macs.get(ip);
            out.add(new String[]{display, ip, mac == null ? "" : mac, rawName});
        }
        dnsPool.shutdownNow();
        return out;
    }

    private JSONObject customNames() {
        try { return new JSONObject(sp.getString("lan_names", "{}")); }
        catch (Throwable t) { return new JSONObject(); }
    }

    private String getCustomName(String ip) {
        try { return customNames().optString(ip, ""); } catch (Throwable t) { return ""; }
    }

    private void setCustomName(String ip, String name) {
        try {
            JSONObject o = customNames();
            if (name == null || name.trim().length() == 0) o.remove(ip); else o.put(ip, name.trim());
            sp.edit().putString("lan_names", o.toString()).apply();
        } catch (Throwable ignored) { }
    }

    private void askRenameDevice(final String ip, final String current, final List<String[]> devs) {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        String oldCustom = getCustomName(ip);
        input.setText(oldCustom.length() > 0 ? oldCustom : ("未知设备".equals(current) ? "" : current));
        input.setHint("设备名称，例如：客厅电视");
        input.setSelectAllOnFocus(true);
        input.setPadding(dp(20), dp(12), dp(20), dp(12));
        new AlertDialog.Builder(this)
            .setTitle("修改设备名称  " + ip)
            .setView(input)
            .setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int which) {
                    String nm = input.getText().toString().trim();
                    setCustomName(ip, nm);
                    for (String[] item : devs) {
                        if (item[1].equals(ip)) {
                            String raw = item.length > 3 ? item[3] : item[0];
                            item[3] = raw;
                            item[0] = nm.length() == 0 ? raw : (nm + "(" + raw + ")");
                            break;
                        }
                    }
                    saveCachedDevices(devs);
                    show("已保存设备名称", true);
                    ui.post(new Runnable() { public void run() { showLanDialog(devs); } });
                }
            })
            .setNeutralButton("恢复默认", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int which) {
                    setCustomName(ip, "");
                    show("已恢复默认名称，重新扫描后生效", true);
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void saveCachedDevices(List<String[]> devs) {
        try {
            JSONArray arr = new JSONArray();
            for (String[] d : devs) {
                JSONObject o = new JSONObject();
                o.put("name", d[0]); o.put("ip", d[1]); o.put("mac", d[2] == null ? "" : d[2]);
                o.put("raw", d.length > 3 ? d[3] : d[0]);
                arr.put(o);
            }
            sp.edit().putString("lan_devices", arr.toString()).apply();
        } catch (Throwable ignored) { }
        updateLanCacheLink(devs.size());
    }

    private List<String[]> loadCachedDevices() {
        List<String[]> out = new ArrayList<String[]>();
        try {
            String raw = sp.getString("lan_devices", "");
            if (raw.length() == 0) return out;
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String nm = o.optString("name");
                String rawName = o.optString("raw", "");
                if (rawName.length() == 0) {
                    int p1 = nm.indexOf("(");
                    rawName = (p1 > 0 && nm.endsWith(")")) ? nm.substring(p1 + 1, nm.length() - 1) : nm;
                }
                out.add(new String[]{nm, o.optString("ip"), o.optString("mac"), rawName});
            }
        } catch (Throwable ignored) { }
        return out;
    }

    private void updateLanCacheLink(int count) {
        if (lanCacheLink == null) return;
        if (count <= 0) { lanCacheLink.setVisibility(View.GONE); return; }
        lanCacheLink.setVisibility(View.VISIBLE);
        lanCacheLink.setText("查看已保存的局域网设备（" + count + "）▸");
    }

    /** SSDP/UPnP 发现：发送 M-SEARCH，读取 LOCATION 指向的 XML 里的 friendlyName。 */
    private java.util.Map<String, String> ssdpNames() {
        final java.util.Map<String, String> names = new java.util.HashMap<String, String>();
        final java.util.Map<String, String> locations = new java.util.LinkedHashMap<String, String>();
        DatagramSocket sock = null;
        try {
            String msg = "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 1\r\nST: ssdp:all\r\n\r\n";
            byte[] data = msg.getBytes("UTF-8");
            sock = new DatagramSocket();
            sock.setSoTimeout(1200);
            sock.send(new DatagramPacket(data, data.length, InetAddress.getByName("239.255.255.250"), 1900));
            long end = System.currentTimeMillis() + 2200;
            byte[] buf = new byte[2048];
            while (System.currentTimeMillis() < end) {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                try { sock.receive(p); } catch (Throwable t) { break; }
                String resp = new String(p.getData(), 0, p.getLength(), "UTF-8");
                String ip = p.getAddress().getHostAddress();
                int i = resp.toLowerCase().indexOf("location:");
                if (i >= 0) {
                    int e = resp.indexOf('\r', i);
                    if (e < 0) e = resp.indexOf('\n', i);
                    if (e > i) {
                        String loc = resp.substring(i + 9, e).trim();
                        if (loc.startsWith("http") && !locations.containsKey(ip)) locations.put(ip, loc);
                    }
                }
            }
        } catch (Throwable ignored) { }
        finally { if (sock != null) try { sock.close(); } catch (Throwable ignored) { } }
        for (java.util.Map.Entry<String, String> en : locations.entrySet()) {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(en.getValue()).openConnection();
                c.setConnectTimeout(600); c.setReadTimeout(600);
                if (c.getResponseCode() == 200) {
                    InputStream in = c.getInputStream();
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] b = new byte[2048]; int n; int total = 0;
                    while ((n = in.read(b)) > 0 && total < 32768) { bos.write(b, 0, n); total += n; }
                    in.close();
                    String xml = new String(bos.toByteArray(), "UTF-8");
                    String nm = tagValue(xml, "friendlyName");
                    if (nm == null || nm.length() == 0) nm = tagValue(xml, "modelName");
                    if (nm != null && nm.length() > 0 && !nm.equals("Unknown")) names.put(en.getKey(), nm);
                }
            } catch (Throwable ignored) { }
            finally { if (c != null) c.disconnect(); }
        }
        return names;
    }

    private String tagValue(String xml, String tag) {
        try {
            int i = xml.indexOf("<" + tag + ">");
            if (i < 0) return null;
            i += tag.length() + 2;
            int e = xml.indexOf("</" + tag + ">", i);
            if (e < 0) return null;
            String v = xml.substring(i, e).trim();
            return v.length() > 48 ? v.substring(0, 48) : v;
        } catch (Throwable t) { return null; }
    }

    /** NetBIOS 节点状态查询（UDP 137），可拿到 Windows/Samba/NAS 的计算机名。 */
    private String netbiosName(String ip) {
        DatagramSocket ds = null;
        try {
            byte[] req = new byte[50];
            req[0] = 0x12; req[1] = 0x34; req[2] = 0x00; req[3] = 0x00;
            req[4] = 0x00; req[5] = 0x01; req[6] = 0; req[7] = 0;
            req[8] = 0; req[9] = 0; req[10] = 0; req[11] = 0;
            int p = 12;
            req[p++] = 0x20;
            req[p++] = 'C'; req[p++] = 'K'; // '*' (0x2A) 的 NetBIOS 编码
            for (int i = 1; i < 16; i++) { req[p++] = 'A'; req[p++] = 'A'; }
            req[p++] = 0x00;
            req[p++] = 0x00; req[p++] = 0x21; // NBSTAT
            req[p++] = 0x00; req[p++] = 0x01; // IN
            ds = new DatagramSocket();
            ds.setSoTimeout(450);
            ds.send(new DatagramPacket(req, p, InetAddress.getByName(ip), 137));
            byte[] buf = new byte[1024];
            DatagramPacket resp = new DatagramPacket(buf, buf.length);
            ds.receive(resp);
            int len = resp.getLength();
            if (len < 60) return null;
            // 跳过 12 字节头 + 2 字节名称指针 + 10 字节 type/class/ttl/rdlen + 1 字节 num_names
            int off = 12;
            if ((buf[off] & 0xC0) == 0xC0) off += 2; else { return null; }
            off += 10; // type(2)+class(2)+ttl(4)+rdlength(2)
            if (off >= len) return null;
            int num = buf[off] & 0xFF; off += 1;
            for (int i = 0; i < num && off + 18 <= len; i++) {
                int start = off;
                StringBuilder sb = new StringBuilder();
                for (int j = 0; j < 15; j++) {
                    int ch = buf[start + j] & 0xFF;
                    if (ch == 0) break;
                    if (ch >= 32 && ch < 127) sb.append((char) ch);
                }
                int suffix = buf[start + 15] & 0xFF;
                int flags = (buf[start + 16] & 0xFF) | ((buf[start + 17] & 0xFF) << 8);
                String nm = sb.toString().trim();
                boolean group = (flags & 0x8000) != 0;
                if (!group && nm.length() > 0 && (suffix == 0x00 || suffix == 0x20)) return nm;
                off += 18;
            }
        } catch (Throwable ignored) { }
        finally { if (ds != null) try { ds.close(); } catch (Throwable ignored) { } }
        return null;
    }

    private void showLanDialog(List<String[]> devs) {
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(20), dp(8), dp(20), dp(8));
        if (devs.isEmpty()) {
            list.addView(title("未发现局域网设备，请确认 Wi-Fi 已开启且与设备在同一网段", 13, MUTED, false));
        }
        for (final String[] d : devs) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(10), 0, dp(10));
            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            TextView nameTv = title(d[0], 14, TEXT, true);
            nameTv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { askRenameDevice(d[1], d.length > 3 ? d[3] : d[0], devs); }
            });
            txt.addView(nameTv);
            if (d[2] != null && d[2].length() > 0) {
                TextView macTv = title(d[2], 11, MUTED, false);
                macTv.setPadding(0, dp(2), 0, 0);
                txt.addView(macTv);
            }
            row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            final String ipStr = d[1];
            TextView ipTv = title(d[1] + "  ⧉复制", 13, ACCENT, false);
            ipTv.setPadding(dp(8), dp(6), dp(2), dp(6));
            ipTv.setBackground(clickableBg(Color.TRANSPARENT, 8, 0, Color.argb(50, 88, 166, 255)));
            ipTv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    try {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(ClipData.newPlainText("ip", ipStr));
                        show("已复制 IP：" + ipStr, true);
                    } catch (Exception e) { show("复制失败", false); }
                }
            });
            row.addView(ipTv);
            TextView renameTv = title("改名", 12, MUTED, false);
            renameTv.getPaint().setFlags(renameTv.getPaint().getFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
            renameTv.setPadding(dp(8), dp(6), 0, dp(6));
            renameTv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { askRenameDevice(d[1], d.length > 3 ? d[3] : d[0], devs); }
            });
            row.addView(renameTv);
            list.addView(row);
            View divider = new View(this);
            divider.setBackgroundColor(STROKE);
            list.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        }
        ScrollView sv = new ScrollView(this);
        sv.addView(list);
        new AlertDialog.Builder(this)
            .setTitle("局域网设备（" + devs.size() + "）")
            .setView(sv)
            .setPositiveButton("关闭", null)
            .show();
    }

    // ---------- 配置方案 ----------

    private void loadProfiles() {
        profiles.clear();
        String raw = sp.getString("profiles", "");
        if (raw.length() == 0) return;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                profiles.add(new String[]{o.optString("name"), o.optString("host"), o.optString("port")});
            }
        } catch (Exception ignored) { }
    }

    private void persistProfiles() {
        try {
            JSONArray arr = new JSONArray();
            for (String[] p : profiles) {
                JSONObject o = new JSONObject();
                o.put("name", p[0]);
                o.put("host", p[1]);
                o.put("port", p[2]);
                arr.put(o);
            }
            sp.edit().putString("profiles", arr.toString()).apply();
        } catch (Exception ignored) { }
    }

    private void refreshProfileSpinner() {
        suppressSpinner = true;
        spinnerAdapter.clear();
        for (String[] p : profiles) spinnerAdapter.add(p[0] + "  ·  " + p[1] + ":" + p[2]);
        spinnerAdapter.notifyDataSetChanged();
        String last = sp.getString("last_profile", "");
        selectedProfile = -1;
        for (int i = 0; i < profiles.size(); i++) {
            if (profiles.get(i)[0].equals(last)) { selectedProfile = i; break; }
        }
        if (profiles.isEmpty()) {
            selectedProfile = -1;
        } else if (selectedProfile < 0) {
            selectedProfile = 0;
        }
        if (selectedProfile >= 0) spinner.setSelection(selectedProfile);
        suppressSpinner = false;
    }

    private void applyProfile(int position) {
        if (position < 0 || position >= profiles.size()) return;
        selectedProfile = position;
        String[] p = profiles.get(position);
        hostEdit.setText(p[1]);
        portEdit.setText(p[2]);
        sp.edit().putString("host", p[1]).putString("port", p[2]).putString("last_profile", p[0]).apply();
        if (sp.getBoolean("enabled", false)) startProxyService();
        refreshStatus();
        show("已切换到配置：" + p[0], true);
    }

    private void askSaveProfile() {
        final String h = host();
        final int p = port();
        if (h.length() == 0 || p < 1 || p > 65535) {
            show("IP 或端口不正确", false);
            return;
        }
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("配置名称，例如：家里电视");
        String last = sp.getString("last_profile", "");
        input.setText(last.length() > 0 ? last : h + ":" + p);
        input.setSelectAllOnFocus(true);
        input.setPadding(dp(20), dp(12), dp(20), dp(12));

        new AlertDialog.Builder(this)
            .setTitle("保存配置")
            .setMessage("为 " + h + ":" + p + " 起个名字")
            .setView(input)
            .setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int which) {
                    String name = input.getText().toString().trim();
                    if (name.length() == 0) { show("配置名称不能为空", false); return; }
                    boolean updated = false;
                    for (String[] item : profiles) {
                        if (item[0].equals(name)) {
                            item[1] = h;
                            item[2] = String.valueOf(p);
                            updated = true;
                            break;
                        }
                    }
                    if (!updated) profiles.add(new String[]{name, h, String.valueOf(p)});
                    sp.edit().putString("last_profile", name).apply();
                    persistProfiles();
                    refreshProfileSpinner();
                    show(updated ? "已更新配置：" + name : "已保存配置：" + name, true);
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void askDeleteProfile() {
        if (profiles.isEmpty()) { show("还没有已保存的配置", false); return; }
        if (selectedProfile < 0 || selectedProfile >= profiles.size()) selectedProfile = 0;
        final int idx = selectedProfile;
        final String name = profiles.get(idx)[0];
        new AlertDialog.Builder(this)
            .setTitle("删除配置")
            .setMessage("确定删除「" + name + "」吗？")
            .setPositiveButton("删除", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int which) {
                    profiles.remove(idx);
                    sp.edit().remove("last_profile").apply();
                    persistProfiles();
                    refreshProfileSpinner();
                    show("已删除配置：" + name, true);
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    // ---------- 代理操作（原有逻辑） ----------

    private String host() { return hostEdit.getText().toString().trim(); }

    private int port() {
        try { return Integer.parseInt(portEdit.getText().toString().trim()); }
        catch (Exception e) { return -1; }
    }

    private void save() {
        sp.edit().putString("host", host()).putString("port", String.valueOf(port())).apply();
    }

    private void enableProxy() {
        String h = host();
        int p = port();
        if (h.length() == 0 || p < 1 || p > 65535) {
            show("IP 或端口不正确", false);
            return;
        }
        save();
        sp.edit().putBoolean("enabled", true).apply();
        try {
            Settings.Global.putString(getContentResolver(), "http_proxy", h + ":" + p);
            Settings.Global.putString(getContentResolver(), "global_http_proxy_host", h);
            Settings.Global.putString(getContentResolver(), "global_http_proxy_port", String.valueOf(p));
            Settings.Global.putString(getContentResolver(), "global_http_proxy_exclusion_list", "localhost,127.0.0.1");
            startProxyService();
            show("已启用代理：" + h + ":" + p, true);
            refreshStatus();
        } catch (SecurityException e) {
            shellApplyProxy(h, p);
        }
    }

    private void shellApplyProxy(final String h, final int p) {
        show("正在通过无线调试 Shell 设置系统代理…", true);
        new Thread(new Runnable() {
            public void run() {
                String cmd = "settings put global http_proxy " + h + ":" + p
                    + "; settings put global global_http_proxy_host " + h
                    + "; settings put global global_http_proxy_port " + p
                    + "; settings put global global_http_proxy_exclusion_list localhost,127.0.0.1";
                String r = WdbShell.exec(MainActivity.this, cmd);
                final boolean ok = r != null;
                ui.post(new Runnable() {
                    public void run() {
                        refreshPermission();
                        if (ok) { markAuthSource("wireless"); show("已通过无线调试设置系统代理：" + h + ":" + p, true); }
                        else show("缺少权限，且无线调试未连接；请先在「授权模块」完成无线调试配对", false);
                        refreshStatus();
                    }
                });
            }
        }).start();
    }

    private void shellClearProxy() {
        new Thread(new Runnable() {
            public void run() {
                WdbShell.exec(MainActivity.this, "settings put global http_proxy :0; settings delete global global_http_proxy_host; settings delete global global_http_proxy_port; settings delete global global_http_proxy_exclusion_list");
                ui.post(new Runnable() { public void run() { refreshStatus(); } });
            }
        }).start();
    }

    private void disableProxy() {
        sp.edit().putBoolean("enabled", false).apply();
        stopService(new Intent(this, ProxyService.class));
        try {
            Settings.Global.putString(getContentResolver(), "http_proxy", ":0");
            Settings.Global.putString(getContentResolver(), "global_http_proxy_host", null);
            Settings.Global.putString(getContentResolver(), "global_http_proxy_port", null);
            Settings.Global.putString(getContentResolver(), "global_http_proxy_exclusion_list", null);
            show("已关闭代理", true);
            refreshStatus();
        } catch (SecurityException e) {
            if (sp.getBoolean("wdb_paired", false) || "wireless".equals(sp.getString("auth_source", ""))) {
                shellClearProxy();
                show("已通过无线调试关闭代理", true);
            } else {
                show("缺少 WRITE_SECURE_SETTINGS 权限。请用 adb 授权一次：adb shell pm grant com.dsh.lanproxy android.permission.WRITE_SECURE_SETTINGS", false);
            }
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
        boolean on = p != null && !p.equals(":0") && p.length() > 0;
        statusText.setText("当前状态：" + (on ? "已启用  " + p : "未启用"));
        statusText.setTextColor(on ? OK : MUTED);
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
                ui.post(new Runnable() { public void run() { resultText.setText(out); resultText.setTextColor(TEXT); } });
            }
        }).start();
    }

    private void toastOnly(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    /** 在「检查更新」按钮上显示结果文字，2.5 秒后恢复为“检查更新”。 */
    private void setCheckBtnText(final String text) {
        if (checkUpdateBtn == null) return;
        checkUpdateBtn.setText(text);
        checkUpdateBtn.postDelayed(new Runnable() {
            public void run() {
                if (checkUpdateBtn != null) checkUpdateBtn.setText("检查更新");
            }
        }, 2500);
    }

    private void show(String s, boolean ok) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
        resultText.setText(s);
        resultText.setTextColor(ok ? OK : ERR);
    }
}
