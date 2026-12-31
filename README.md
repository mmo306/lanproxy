# 局域网代理（LanProxy）

一个极简的 Android 小工具：把设备的系统全局 HTTP 代理指向同一局域网内的一台代理服务器，并在后台持续保持生效。

主要用于 **Android TV / 电视盒子** 这类不方便安装代理客户端、应用里也没有代理设置的设备：在手机（或电脑）上开启一个监听局域网地址的 HTTP 代理，再让电视通过本应用把系统流量交给手机上的代理转发，从而解决电视端部分应用直连不畅的问题。

- 包名：`com.dsh.lanproxy`
- 版本：2.0（versionCode 11）
- 安装包：[`apk/lanproxy-2.0.apk`](apk/lanproxy-2.0.apk)（约 3.7 MB，含 Conscrypt 库）

> 本应用**本身不是代理服务器，也不转发流量**，它只负责修改/维持 Android 的系统代理设置。真正的代理（如 Clash、v2rayNG、Squid 等局域网 HTTP 代理）需要另行在手机或其他设备上运行。

## 使用场景

```
电视 / 盒子（本应用）  ──局域网 HTTP 代理──▶  手机（代理软件，如 192.168.5.70:7890） ──▶ 互联网
```

1. 手机与电视连接同一个 Wi-Fi / 局域网。
2. 在手机上开启局域网 HTTP 代理（通常端口为 7890、8080 等），确认手机的局域网 IP。
3. 在电视上安装 `lanproxy-1.2.apk`，填写代理 IP 和端口。
4. 点击「启用代理」，电视上遵循系统代理的应用即可经手机代理访问网络。

作者：@维西小e ｜ 仓库：@delay no more(mmo306) ｜ 酷安：@广东人过冬靠的是一身正气

## 设备最低支持

| 项目 | 要求 |
| --- | --- |
| 系统版本 | Android 6.0（API 23）及以上，targetSdk 28 |
| CPU 架构 | 无原生库（纯 Java，仅 `classes.dex`），**armeabi-v7a / arm64-v8a / x86 全架构通用**，arm7 电视盒子可直接安装 |
| 存储占用 | APK 约 19 KB，安装后占用可忽略 |
| 网络 | 设备与代理主机在同一局域网，能访问代理端口 |
| 权限 | 首次需通过 adb 授予 `WRITE_SECURE_SETTINGS`（见下） |

> 本应用仅适配 Android，不能用于其他系统；电视端需要有可用的 adb 或能通过其他方式授予该权限。

## 具体功能

0. **局域网设备扫描 + 授权教程（v2.0）**
   - 本机 IP 卡片新增「扫描局域网设备」：并发 ping 同网段 + 读取 ARP 缓存，反查主机名；弹窗列出设备名称、IP、MAC，点击 IP 即可复制；
   - 授权模块内「一键授权」按钮上方新增小字下划线的「授权教程 ▾」，点击展开/收起二级教程，说明 Root / 无线调试 / Shizuku / ADB 四种授权方式。
1. **无线调试配对简化 + 可折叠授权模块（v1.9）**
   - 「无线调试」弹窗只需填系统配对弹窗里的 **WLAN 配对码（6 位）** 和 **IP 地址和端口**（如 192.168.5.70:35135）；连接端口可留空，应用自动通过 mDNS（`_adb-tls-connect`）或 /proc 监听端口发现；配对后自动执行 `pm grant`；
   - 「系统代理权限」与「授权检测」合并为可折叠的「授权模块」卡片：点击标题展开/收起，展开后有一键授权、Shizuku 授权、无线调试及 Root/Shizuku/无线调试/系统权限检测勾选列表。
1. **应用内无线调试配对 + 授权检测（v1.8）**
   - 「无线调试」按钮不再只是跳转：Android 11+ 会弹出配对框，填入配对端口、6 位配对码、无线调试连接端口，应用内置 adb 密钥完成 SPAKE2 配对（等价 `adb pair`），再用 TLS + ADB 协议直连执行 `pm grant`，全程无需电脑；
   - 已 root 设备点「一键授权」直接 `su -c pm grant` 完成授权；
   - 新增「授权检测」列表：Root / Shizuku / 无线调试 / 系统代理权限逐项显示，实际用于授权的来源打 ✓；
   - 说明：Android 11 以下没有系统无线调试，仍需 `adb tcpip 5555` 或 root。
1. **Shizuku 与无线调试入口（v1.6）**
   - 权限卡片新增「Shizuku 授权」：检测 Shizuku 安装与运行状态，请求 Shizuku 权限后直接执行 `pm grant`，无需电脑；未安装/未启动时给出提示并可跳转；
   - 权限卡片新增「无线调试」：Android 11+ 直接打开系统无线调试设置；Android 11 以下提示先用 `adb tcpip 5555` 开启（或使用设备自带的网络调试开关）；
   - 应用图标更换为卡通读书少女图标。
1. **权限卡片与一键授权（v1.5）**
   - 首页显示 `WRITE_SECURE_SETTINGS` 授权状态（已授权/未授权）；
   - 点击「一键授权」：已 root 设备会自动尝试 `su -c pm grant`；未 root 时弹出 ADB 命令，可一键复制命令或直接打开开发者选项；
   - 说明：该权限为系统签名级权限，普通应用无法弹窗申请，纯 App 内单按钮无法绕过 ADB/root 完成授权。
1. **界面与版本（v1.4）**
   - 新增圆角蓝色无线信号风格应用图标，页面顶部同步显示图标；
   - 按钮、链接、重新检测等控件加入涟漪 + 按压缩放反馈；
   - 软件底部显示：作者 `@维西小e`、仓库链接 `@delay no more(mmo306)`、酷安主页链接 `@广东人过冬靠的是一身正气`（→ https://www.coolapk.com/u/32880053）、当前版本号；
   - 发行页与仓库 README 同步标注版本号。
1. **界面与配置（v1.3）**
   - 深色圆角卡片式界面，适配小屏电视/手机；
   - **本机设备 IP 自动检测**：进入页面自动识别当前局域网 IPv4（优先 wlan/eth），可点「重新检测」；
   - **配置方案保存与切换**：可把当前 IP、端口保存为自定义名称（如「家里电视」），之后在配置下拉框里一键切换；同名保存会更新该配置，支持删除，切换时若代理已启用会立即按新地址生效；
   - 页面底部「我的仓库」署名区，点击「跳转」打开项目地址 `https://github.com/mmo306/lanproxy`。
2. **启用代理**
   - 校验 IP 与端口（1–65535），保存到 SharedPreferences；
   - 写入系统设置：`http_proxy`、`global_http_proxy_host`、`global_http_proxy_port`；
   - 设置排除列表 `localhost,127.0.0.1`，避免本机回环流量走代理；
   - 启动常驻前台服务。
2. **关闭代理**
   - 将 `http_proxy` 复位为 `:0`，清空其余 `global_http_proxy_*` 项；
   - 停止前台服务并清除「已启用」标记。
3. **测试连接**
   - 先做 TCP 连接测试（3 秒超时）；
   - 再以该代理发起 `HEAD https://github.com`，返回状态码表示代理可用性。
4. **状态刷新**
   - 实时读取并显示当前系统的 `http_proxy` 值（未设置时显示"未设置"）。
5. **代理保活服务**
   - 前台服务 + 常驻通知「局域网代理运行中」；
   - 每 30 秒重写一遍代理设置，防止系统或其他应用将其改回；
   - `START_STICKY`，被系统回收后尽量自动重启。
6. **开机处理**
   - 收到 `BOOT_COMPLETED` 后清空系统代理并重置启用标记，避免开机后代理地址失效导致设备无法联网。
7. **配置记忆**
   - 自动记住上次填写的 IP / 端口；若上次处于启用状态，重新打开应用时会自动启动保活服务。

## 安装与授权

```bash
# 安装
adb install -r apk/lanproxy-1.2.apk

# 授予修改系统代理所需的权限（必须，仅需一次）
adb shell pm grant com.dsh.lanproxy android.permission.WRITE_SECURE_SETTINGS
```

也可以在电视/盒子的「开发者选项 → USB 调试」开启后，通过同一局域网的 `adb connect <电视IP>:5555` 执行上面第二条命令。

没有该权限时，应用能打开、能测试连接，但启用/关闭代理会提示授权失败。

## 权限说明

| 权限 | 用途 |
| --- | --- |
| `INTERNET` | 测试代理连通性 |
| `ACCESS_NETWORK_STATE` | 读取网络状态 |
| `WRITE_SECURE_SETTINGS` | 修改系统全局代理设置（需 adb 授予） |
| `FOREGROUND_SERVICE` | 运行代理保活前台服务 |
| `RECEIVE_BOOT_COMPLETED` | 开机清理代理设置 |

## 注意事项

- 本应用修改的是**系统全局 HTTP 代理**，只对主动读取该设置的应用生效；不遵循系统代理的应用（如部分视频类 App、使用私有网络栈的应用）不会走代理。
- 它不是 VPN、不是透明代理，也不做 DNS 劫持；HTTPS 流量走 HTTP CONNECT 隧道，由代理端负责后续转发。
- 卸载、关闭或更换代理主机前，建议先点击「关闭代理」，或执行：
  ```bash
  adb shell settings put global http_proxy :0
  ```
- 部分厂商 ROM 可能会限制后台服务或开机广播，若保活失效可关闭电池优化。
- 安装包使用自签名测试证书（`CN=Test`），仅适合自用/侧载，不是应用商店发布签名。
- 请在自有设备与家庭网络上使用，并遵守所在地法律法规及网络服务条款。

## 源码结构

```
.
├── AndroidManifest.xml
├── res/values/strings.xml
├── src/com/dsh/lanproxy/
│   ├── MainActivity.java    # 界面、代理启用/关闭/测试/状态
│   ├── ProxyService.java    # 前台保活服务，每 30 秒重写代理设置
│   └── BootReceiver.java    # 开机清理代理
└── apk/lanproxy-2.0.apk     # 已签名安装包（最新）
apk/lanproxy-1.9.apk     # 历史版本
apk/lanproxy-1.8.apk     # 历史版本
apk/lanproxy-1.6.apk     # 历史版本
apk/lanproxy-1.5.apk     # 历史版本
apk/lanproxy-1.4.apk     # 历史版本
apk/lanproxy-1.3.apk     # 历史版本
apk/lanproxy-1.2.apk     # 上一版
```

源码为纯 Java（Android SDK API 23 编译，无第三方依赖），可直接用 Android SDK build-tools（`aapt2` + `javac` + `d8` + `zipalign` + `apksigner`）构建。
