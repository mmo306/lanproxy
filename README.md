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

## 说明

- 只修改系统全局 HTTP 代理，对不遵循系统代理的应用无效
- 卸载或更换代理前建议先点「关闭代理」，或执行 `adb shell settings put global http_proxy :0`
- 请在自有设备与家庭网络上使用，并遵守所在地法律法规及网络服务条款

## 下载与更新日志

所有版本 APK 与每次更新说明见 **[Releases](../../releases)**。

作者：@维西小e ｜ 仓库：@delay no more(mmo306) ｜ 酷安：@广东人过冬靠的是一身正气
