# CianGram (TelePilot)

An open-source third-party Telegram client for Android, built on the
official TDLib. No root required. All features are unlocked — no ads,
no paywall, no tracking. All data stays on your device.

Current version: **0.2.79**. Download the APK from
[Releases](https://github.com/cian529/telepilot/releases) or the
[website](https://cian.198112.xyz/app/ciangram/).

## Highlights

- **Built-in AI agent** — tell it a goal in plain language; it makes a
  plan, runs read-only steps automatically, and reports back. It works
  across all your accounts at once: search chats and messages, summarize
  unread, find what someone said, send messages, mute / pin / archive,
  and batch mark everything read in one step. Providers switch
  automatically (Groq / Gemini / Cloudflare Workers AI, bring your own
  free key). Deleting messages, leaving groups and kicking members are
  hard-blocked.
- **AI tools** — AI reply drafting, chat summaries, an AI assistant,
  and voice-to-text transcription, on the same three providers.
- **Auto-translate** — foreign-language messages are translated inline
  automatically (Chinese is left as-is).
- **Multi-account** — more than the official three accounts online at
  once, with a merged "all accounts" inbox, one-tap mark-all-read, and
  posting to the same group from a different account.
- **Themes & chat backgrounds** — custom theme colors, chat wallpapers,
  bubble transparency, font size, and an optional Liquid Glass look.
- **Everyday Telegram** — voice messages, photo albums, polls, group
  management, scheduled sending, original-quality photos, playback
  speed, folders, sticker packs, proxy settings, two-step verification,
  and guard-bot join verification.

## Build

```sh
./gradlew assembleDebug
```

Debug builds are signed with the committed `app/debug.keystore`
(PKCS12), so every build carries the same signature and installs over
the previous one. Release builds are unsigned (CI artifact only).

Requires JDK 17, Android SDK 34, Gradle 8.9 (wrapper included).
TDLib is pulled as a prebuilt AAR: `io.github.tdlib-android:core:0.1.3`
+ `ktx:0.1.3` (Maven Central, bundles TDLib 1.8.71). No NDK build
needed. Log in with your phone number; email verification is supported
when Telegram asks for it.

## License

Apache License 2.0. Copyright 2026 cien121.

---

# CianGram（TelePilot）

开源的第三方 Telegram 安卓客户端，基于官方 TDLib，免 root。
全部功能开放，无广告、无付费墙、无追踪，所有数据只存本机。

当前版本：**0.2.79**。APK 下载：
[Releases](https://github.com/cian529/telepilot/releases) 或
[官网](https://cian.198112.xyz/app/ciangram/)。

## 主要功能

- **内置 AI 智能体** — 用中文说出目标，它先给计划、只读步骤自动
  执行、最后中文汇报。跨全部账号工作：搜聊天和消息、汇总未读、
  找某人发言、发消息、静音 / 置顶 / 归档、一步批量标全部已读。
  AI 接口三家自动切换（Groq / Gemini / Cloudflare Workers AI，
  自备免费 Key）。删消息、退群、踢人硬性禁止。
- **AI 工具** — AI 写回复、聊天总结、AI 助手、语音转文字，
  同样三家接口。
- **自动翻译** — 外语消息自动内嵌翻译，中文不译。
- **多账号** — 超过官方三个账号同时在线，合并收件箱、一键全部
  已读、同群换号发消息。
- **主题与聊天背景** — 主题颜色、聊天壁纸、气泡透明度、字体
  大小，可选 Liquid Glass 液态玻璃外观。
- **日常功能** — 语音消息、多图相册、投票、群管理、定时发送、
  原图发送、倍速播放、文件夹、贴纸包、代理设置、两步验证、
  加群守卫机器人验证。

## 构建

```sh
./gradlew assembleDebug
```

debug 包用仓库里的 `app/debug.keystore`（PKCS12）签名，每次构建
签名一致，可覆盖升级安装。release 包未签名（仅作 CI 产物）。

需要 JDK 17、Android SDK 34、Gradle 8.9（已含 wrapper）。
TDLib 用预编译 AAR 引入：`io.github.tdlib-android:core:0.1.3` +
`ktx:0.1.3`（Maven Central，内置 TDLib 1.8.71），不需要本地编
NDK。用手机号登录，Telegram 要求时支持邮箱验证。

## 协议

Apache License 2.0。Copyright 2026 cien121。
