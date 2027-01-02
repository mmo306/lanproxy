# 局域网代理（LanProxy）

**安卓局域网代理 / 系统 HTTP 代理切换工具：电视、盒子没法设置代理？用这个应用把系统 HTTP 代理指到手机上的局域网代理，点两下就能上网。**

很多电视、电视盒子里的应用没有代理设置，也装不了代理客户端。只要手机和电视在同一个局域网，在手机上开好代理（如 Clash 的 7890 端口），再用本应用把电视的系统 HTTP 代理指过去即可。支持免 Root 改 WiFi 代理：用 Shizuku 改代理，或用系统「无线调试」在应用内配对授权，也可以由另一台设备通过远程 ADB 授权。

![界面截图](docs/screenshot.png)

## 能帮你解决什么

- **免 Root 也能改系统代理**：用 Shizuku 或系统「无线调试」在应用内配对，点一下自动授权；也可以用另一台手机/电脑通过**远程 ADB** 执行一次授权；已 Root 的设备点「一键授权」直接生效
- **不用反复输 IP 端口**：把常用代理地址命名保存（如「家里」「公司」），换网络时下拉切换
- **帮你找到手机 IP**：自动显示本机 IP，还能扫描局域网里的设备名称、IP、MAC，点击复制、支持改名
- **授权失效会自动发现**：实时检测授权状态，无线调试断开或 Shizuku 停止就自动清除勾选，不会留假状态
- **代理不会被系统悄悄关掉**：前台服务定时重写系统代理设置

## 兼容性

- 支持 **Root / Shizuku / 无线调试配对（Android 11+）/ 远程 ADB 命令** 多种授权方式
- **纯 Java、无原生库**：armeabi-v7a / arm64-v8a / x86 全架构通用，arm7 电视盒子可直接安装
- Android 6.0（API 23）及以上

## 使用前提

- 设备与代理主机在同一局域网，能访问代理端口（如 192.168.5.70:7890）

## 安装与授权

```bash
adb install -r lanproxy-<版本>.apk
adb shell pm grant com.dsh.lanproxy android.permission.WRITE_SECURE_SETTINGS
```

第二条只需执行一次；也可在应用内的「授权模块」中通过 Root / Shizuku / 无线调试完成授权，或用另一台手机/电脑通过远程 ADB（`adb connect <设备IP>:5555` 后执行上面的 `pm grant`）授权（Android 11 以下没有系统无线调试时需 `adb tcpip 5555` 或 root）。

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

## ☕ 支持 lanproxy

lanproxy 完全免费，没有广告，也没有跟踪，是我用自己的时间修改和维护的。如果你喜欢，请我喝杯咖啡，可以帮助我继续改进它。谢谢！

<a href="https://afdian.com/a/mmo306"><img src="docs/afdian.png" width="260" alt="Buy me a coffee" /></a>

<br/>

## 同作者其他作品

<table>
  <tr>
    <td width="150" align="center"><a href="https://github.com/mmo306/MyBBTV"><img src="docs/mybbtv_icon.png" width="110" alt="MyBB TV" /></a></td>
    <td>
      <a href="https://github.com/mmo306/MyBBTV"><b>MyBB TV（MyBBTV）</b></a><br/>
      开源 B站第三方 Android TV 电视客户端，仿云视听小电视界面：全屏视频流、弹幕字幕、空降助手 SponsorBlock、合集、稍后再看、历史进度、收藏夹、搜索番剧、投币三连、1080P / 4K；Kotlin + Media3，支持 Android TV / 电视盒子 / 手机 / 平板。
    </td>
  </tr>
</table>

