# TelePilot

A free and open-source third-party Telegram client for Android, built on the
official TDLib. No root required.

- **Auto-translate** — translate messages in chat (v1).
- **No ads** — sponsored messages in large channels are not rendered (v1).
- **Multi-account** — several Telegram accounts in one app (v1).
- **Themes & chat backgrounds** — make your own theme and chat wallpaper (v1).

Current version: 0.2.62 (CianGram). Website: [cian.198112.xyz/app/ciangram/](https://cian.198112.xyz/app/ciangram/) — download the latest APK and read the full feature list.

## Status

**0.1.0 — skeleton / spike.** The app starts TDLib and shows a status screen
with the TDLib version and the current authorization state. No login, chat
list or messaging yet — those come in v1 after the skeleton is verified on a
real phone.

TDLib is pulled as a prebuilt AAR: `io.github.tdlib-android:core:0.1.3` +
`ktx:0.1.3` (Maven Central, bundles TDLib 1.8.71). No NDK build needed.

## API credentials

Telegram login needs an `api_id` / `api_hash` from https://my.telegram.org
(API development tools). The skeleton uses Telegram's public test credentials
(api_id 94575) against the test DC; replace `TdLibConfig` in
`app/src/main/java/com/chan/telepilot/tdlib/TdLibManager.kt` with the real
credentials before any production login.

No account, no ads, no tracking. All data stays on your device.

## Build

```sh
./gradlew assembleDebug
```

Debug builds are signed with the committed `app/debug.keystore` (PKCS12), so
every build carries the same signature and installs over the previous one.
Release builds are unsigned (CI artifact only).

Requires JDK 17, Android SDK 34, Gradle 8.9 (wrapper included).

## License

Apache License 2.0. Copyright 2026 cien121.

---

# TelePilot

免费开源的第三方 Telegram 安卓客户端，基于官方 TDLib，免 root。

- **自动翻译** — 聊天里直接翻译消息（v1）。
- **去广告** — 大频道的赞助消息不渲染（v1）。
- **多账号** — 一个 App 登多个 Telegram 账号（v1）。
- **主题与聊天背景** — 自己做自己想要的主题和聊天背景（v1）。

当前版本：0.2.62（CianGram）。官网：[cian.198112.xyz/app/ciangram/](https://cian.198112.xyz/app/ciangram/)，下载最新 APK、看完整功能介绍。

## 状态

**0.1.0 —— 骨架验证版。**App 启动 TDLib，首页状态屏显示 TDLib 版本与当前
授权状态。暂无登录、聊天列表、收发消息——骨架在真机验证通过后再做 v1。

TDLib 用预编译 AAR 引入：`io.github.tdlib-android:core:0.1.3` +
`ktx:0.1.3`（Maven Central，内置 TDLib 1.8.71）。不需要本地编 NDK。

## API 凭证

Telegram 登录需要去 https://my.telegram.org（API development tools）申请
`api_id` / `api_hash`。骨架用 Telegram 公开的测试凭证（api_id 94575）连
测试 DC；正式登录前把 `app/src/main/java/com/chan/telepilot/tdlib/TdLibManager.kt`
里的 `TdLibConfig` 换成正式凭证。

无需账号，无广告，无追踪。所有数据只存本机。

## 构建

```sh
./gradlew assembleDebug
```

debug 包用仓库里的 `app/debug.keystore`（PKCS12）签名，每次构建签名一致，
可覆盖升级安装。release 包未签名（仅作 CI 产物）。

需要 JDK 17、Android SDK 34、Gradle 8.9（已含 wrapper）。

## 协议

Apache License 2.0。Copyright 2026 cien121。
