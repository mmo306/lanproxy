# 局域网代理（LanProxy）

一个极简的 Android 小工具：把设备的系统 HTTP 代理指向同一局域网内的代理服务器，适合 Android TV / 电视盒子等不方便装代理客户端的设备，让电视通过手机上的局域网代理访问网络。

> 本应用本身不是代理服务器，也不转发流量，它只负责修改并保持 Android 的系统代理设置。

## 主要功能

- 一键设置 / 关闭系统 HTTP 代理，测试代理连通性，前台服务保持代理生效
- 多种授权方式：Root、Shizuku、无线调试配对（应用内完成 `adb pair` 并自动授权）以及 ADB 命令，授权状态实时检测
- 代理地址配置方案命名保存与切换
- 局域网设备扫描：显示设备名称、IP、MAC，IP 可复制，支持自定义设备名称（`自定义名称(原设备名称)`）

## 设备最低支持

- Android 6.0（API 23）及以上
- 纯 Java、无原生库：armeabi-v7a / arm64-v8a / x86 全架构通用，arm7 电视盒子可直接安装
- 需与代理主机在同一局域网

## 安装与授权

```bash
adb install -r lanproxy-<版本>.apk
adb shell pm grant com.dsh.lanproxy android.permission.WRITE_SECURE_SETTINGS
```

第二条只需执行一次；也可在应用内的「授权模块」中通过 Root / Shizuku / 无线调试完成授权（Android 11 以下没有系统无线调试时需 `adb tcpip 5555` 或 root）。

## 与 ffay/lanproxy 的区别

本项目与 GitHub 上的 **ffay/lanproxy** 没有任何关系，也不是它的分支或客户端：

- **ffay/lanproxy**：Java 开发的内网穿透 / 反向代理（端口转发）服务端 + 客户端项目
- **本项目（mmo306/lanproxy，包名 `com.dsh.lanproxy`）**：Android 端小工具，只负责把 Android 系统的 HTTP 代理指向你已有的局域网代理服务器，**本身不提供代理服务器、不做端口转发/内网穿透**

## 安全性说明

- **不监听端口、不转发流量**：本应用不会对外提供代理服务，也不会把本机变成代理节点；它只修改系统 `http_proxy` 设置
- **数据传输加密**：本应用本身不代理流量也不额外加密流量；HTTPS 等 TLS 加密由目标网站与你的代理端完成，HTTP 明文流量是否加密取决于你使用的代理（如 Clash 等）的配置
- **无线调试配对**：应用内置专属 ADB 密钥，采用 Android 官方无线调试的 TLS 1.3 + SPAKE2 配对协议（等价 `adb pair`），密钥仅保存在应用私有目录，仅用于本机执行授权，不会上传
- **授权可控**：修改系统代理需要 Root / Shizuku / 无线调试 / ADB 明确授权，可随时撤销；卸载或不再使用时请先关闭代理，确认 `adb shell settings put global http_proxy :0` 已复位
- 请仅在自有设备与家庭网络中使用

## 说明

- 只修改系统全局 HTTP 代理，对不遵循系统代理的应用无效
- 卸载或更换代理前建议先点「关闭代理」，或执行 `adb shell settings put global http_proxy :0`
- 请在自有设备与家庭网络上使用，并遵守所在地法律法规及网络服务条款

## 下载与更新日志

所有版本 APK 与每次更新说明见 **[Releases](../../releases)**。

作者：@维西小e ｜ 仓库：@delay no more(mmo306) ｜ 酷安：@广东人过冬靠的是一身正气
