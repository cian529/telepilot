# TelePilot v1 总契约（2026-11-30）

骨架已在他手机上验证通过（TDLib 1.8.71 已加载、已连接、等手机号）。v1 一次做全：
登录、聊天列表、收发消息、媒体、自动翻译、去广告、多账号、主题与聊天背景。
版本：versionName 0.2.0，versionCode 3。全功能免费、无广告。

## 已定好的公共契约（不许改签名）

- `data/Models.kt`：TdLibAccount、AuthState、ChatItem、ChatMessage。
- `tdlib/TdLibClient.kt`：一个账号的 TDLib 实例接口（start / sendPhoneNumber /
  sendCode / sendPassword / logout / close / send / execute / authState /
  connectionState / updates）。
- `data/SettingsStore.kt`：设置（themeMode / chatBackground / translateEnabled /
  translateTargetLang / translateApiKey / adBlockEnabled），键名写死在里面。

## 模块分工（文件互不重叠，合并时直接按文件取）

### A. 核心 + 登录（foundation）
负责文件（只改这些）：
- `tdlib/TdLibManager.kt`（重写：多账号管理）
- `tdlib/TdLibClientImpl.kt`（新建：实现 TdLibClient，含授权状态机翻译、参数发送）
- `data/AccountStore.kt`（新建：账号列表持久化，SharedPreferences，只存 id/phone/name + activeId）
- `MainActivity.kt`（重写：导航脚手架，见下）
- `ui/LoginScreen.kt`（新建：手机号 → 验证码 → 两步验证密码三屏）
- `ui/SettingsScreen.kt`（新建：设置页脚手架，调用 D/E 的 section）
- `TelePilotApp.kt`（改：持有 settings、tdLib、translator；onCreate 启动当前账号）
- `app/build.gradle.kts`（只改 versionName 0.2.0 / versionCode 3；
  TdLibConfig.APP_VERSION 同步改 "0.2.0"）
- 删掉骨架屏底部那行旧文案（“当前用 Telegram 公开测试凭证……”——凭证已是正式的，
  那行字是错的；状态屏整个不要了，由登录/聊天列表取代）。

TdLibManager 公开 API（E 的账号界面依赖它，签名不许改）：
```kotlin
class TdLibManager(context: Context) {
    val accounts: StateFlow<List<TdLibAccount>>
    val activeAccountId: StateFlow<String?>
    fun activeClient(): TdLibClient?
    fun clientFor(accountId: String): TdLibClient?
    /** 新建账号（生成 id、持久化、创建并启动它的 Client），返回新账号。 */
    fun addAccount(): TdLibAccount
    fun switchAccount(id: String)
    fun removeAccount(id: String)
    /** 启动当前账号的 Client（Application.onCreate 调一次）。 */
    fun start()
}
```
- 每个账号独立数据库目录：`filesDir/tdlib-<accountId>`（databaseDirectory 与
  filesDirectory 都指它）。切换账号不关闭旧实例（TDLib 允许多 Client 共存），
  只切 activeAccountId；removeAccount 时 close 对应 Client 并删目录。
- 授权状态机：UpdateAuthorizationState → AuthState 翻译；WaitTdlibParameters 时
  发 SetTdlibParameters（沿用骨架写法：无参构造 + 逐字段赋值，14 个字段，
  databaseEncryptionKey 空 ByteArray；USE_TEST_DC=false，走正式 DC）。
- 登录发送：SetAuthenticationPhoneNumber（phoneNumber 字段 + settings 字段，
  1.8.71 里没有 SetPhoneNumber，A 已用 javap 核对）、CheckAuthenticationCode（code 字段）、
  CheckAuthenticationPassword（password 字段），一律无参构造 + 逐字段赋值。

导航（MainActivity，手写路由，不引 navigation-compose）：
```kotlin
sealed class Screen {
    object LoginPhone : Screen()
    object LoginCode : Screen()
    object LoginPassword : Screen()
    object ChatList : Screen()
    data class Chat(val chatId: Long, val title: String) : Screen()
    object Settings : Screen()
    object Accounts : Screen()
}
```
- 根路由：观察当前账号 client 的 authState；Ready → ChatList，否则 LoginPhone；
  WaitCode → 自动进 LoginCode；WaitPassword → 自动进 LoginPassword。
- 返回栈用 `mutableStateListOf<Screen>`，系统返回键按栈回退。
- LoginPhone/LoginCode/LoginPassword 调当前 activeClient() 的对应发送函数。
- SettingsScreen 签名：
  `SettingsScreen(manager: TdLibManager, settings: SettingsStore, translator: Translator, onBack: () -> Unit, onOpenAccounts: () -> Unit, onAddAccount: () -> Unit)`，
  内部依次调用 D 的 TranslateSettingsSection(settings)、E 的
  ThemeSettingsSection(settings)、AccountsSection(manager, onAddAccount, onOpenAccounts)，
  再加一行关于（版本号 0.2.0，不写任何凭证字样）。

### B. 聊天列表 + 消息
负责文件（只改这些）：
- `tdlib/ChatRepository.kt`
- `ui/ChatListScreen.kt`
- `ui/ChatScreen.kt`
- `ui/AvatarImage.kt`（头像小图 composable，内部用 BitmapFactory 解本地文件）

```kotlin
class ChatRepository(private val client: TdLibClient) {
    val chats: StateFlow<List<ChatItem>>
    fun loadChats()
    fun messagesFor(chatId: Long): StateFlow<List<ChatMessage>>
    fun loadHistory(chatId: Long)
    fun sendText(chatId: Long, text: String)
    fun markChatRead(chatId: Long)
    suspend fun avatarFile(chat: ChatItem): File?
}
```
- loadChats：GetChats（ChatListMain，limit 100；1.8.71 里没有 GetChatList，
  B 已用 javap 核对）+ 逐个 GetChat 补标题/头像/unread；
  订阅 client.updates 处理 UpdateNewChat / UpdateChatLastMessage /
  UpdateChatReadInbox / UpdateChatTitle / UpdateChatPhoto 等刷新列表。
- 列表按最后消息时间倒序；未读数显示；头像没有就显示名字首字母圆块。
- messagesFor：打开对话后 GetChatHistory（fromMessageId=0 起倒序取 50 条，正序展示）；
  订阅 UpdateNewMessage 实时追加；UpdateMessageContent 更新文本；
  UpdateDeleteMessages 删掉对应消息。
- 发消息：InputMessageText（text 字段用 FormattedText，无参构造 + 字段赋值）+
  SendMessage；发送失败在气泡下显示“发送失败”。
- **去广告**：映射消息与处理 UpdateNewMessage 时，凡 `AdFilter.shouldHide(msg)` 为
  真的直接丢弃；对话列表的最后消息若是赞助消息，lastMessageText 置空。
- **媒体钩子**：消息渲染时 `photoFileId != 0` 用 C 的 `PhotoMessageContent`；
  文本渲染用 D 的 `MessageTextWithTranslation`。
- **背景钩子**：ChatScreen 根部加 `.chatBackground(settings.chatBackground…)`（E 提供）。
- ChatScreen 签名：
  `ChatScreen(chatId: Long, title: String, client: TdLibClient, settings: SettingsStore, translator: Translator, onBack: () -> Unit)`，
  内部 `remember { ChatRepository(client) }` 与 `remember { MediaRepository(client) }`；
  底部输入框 + 发送按钮 + 图片按钮（GetContent 选图 → MediaRepository.sendPhoto）。
- ChatListScreen 签名：
  `ChatListScreen(client: TdLibClient, settings: SettingsStore, onOpenChat: (ChatItem) -> Unit, onOpenSettings: () -> Unit, onOpenAccounts: () -> Unit)`。
  顶栏放 TelePilot 标题 + 设置入口 + 账号头像/切换入口。
- markChatRead：打开对话时调 ViewMessages（forceRead=true）清未读。

### C. 媒体（发图、看图）
负责文件（只改这些）：
- `tdlib/MediaRepository.kt`
- `ui/PhotoViewer.kt`（内含 PhotoMessageContent + 全屏看图）

```kotlin
class MediaRepository(private val client: TdLibClient) {
    /** 选图 Uri → 拷到应用 files 后用 InputMessagePhoto 发出。成功返回 true。 */
    suspend fun sendPhoto(chatId: Long, uri: Uri, caption: String, context: Context): Boolean
    /** fileId → 本地文件（没有就 DownloadFile 下下来等完成）。 */
    suspend fun localPhotoFile(fileId: Int): File?
}
```
- PhotoMessageContent 签名：
  `@Composable fun PhotoMessageContent(message: ChatMessage, client: TdLibClient, modifier: Modifier = Modifier)`。
  内部用 MediaRepository.localPhotoFile 取图，BitmapFactory 解码显示；点图全屏看图
  （PhotoViewer 全屏对话框，点空白关闭）。
- 图片消息取最大尺寸：message.content 是 MessagePhoto 时取 photo.sizes 里
  width 最大的那个 photo.id；视频/其他类型 v1 不做（当文本“[图片]”处理——不对，
  只处理 MessagePhoto，其他 content 类型按文本 fallback，不渲染）。

### D. 自动翻译 + 去广告
负责文件（只改这些）：
- `tdlib/Translator.kt`（接口 + FreeTranslator）
- `tdlib/AdFilter.kt`
- `ui/TranslationUi.kt`（MessageTextWithTranslation）
- `ui/TranslateSettingsSection.kt`

```kotlin
interface Translator {
    /** 原文 → 目标语言译文；失败返回 null。 */
    suspend fun translate(text: String, targetLang: String): String?
}
/** key 为空走免 key 免费端点；有 key 走 Google Cloud Translation v2（key 作查询参数）。 */
class FreeTranslator(private val apiKeyProvider: () -> String = { "" }) : Translator
```
- 免费端点（主）：`translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=<目标>&dt=t&q=<原文>`，
  HttpURLConnection GET，org.json 解析第一层第一项第一项；失败时 fallback MyMemory：
  `api.mymemory.translated.net/get?q=<原文>&langpair=auto|<目标>` 取 responseData.translatedText。
- MessageTextWithTranslation 签名：
  `@Composable fun MessageTextWithTranslation(message: ChatMessage, settings: SettingsStore, translator: Translator, modifier: Modifier = Modifier)`。
  行为：显示原文；若 translateEnabled 且消息非己方发出、原文非空，右下角给“翻译”按钮，
  点后调 translator.translate 填 message.translation（State 触发重组），译文显示在原文下方；
  再点可收起。翻译失败显示“翻译失败”。
- AdFilter：
  ```kotlin
  object AdFilter {
      /** 赞助消息返回 true，调用方丢弃。先核对 1.8.71 真实 API 再写。 */
      fun shouldHide(msg: TdApi.Message): Boolean
  }
  ```
  核对方法：下载 io.github.tdlib-android:core:0.1.3 的 AAR（Maven Central）用 javap
  看 `org.drinkless.tdlib.TdApi$Message` 的字段（重点找 isSponsored 之类）；
  下不到就查 TDLib 1.8.71 的 TdApi.java（GitHub tdlib 仓库）或 core.telegram.org 文档。
  若 1.8.71 确实没有赞助标记字段，改用“消息来自官方广告频道”的可验证规则并在回报里
  写清依据，不许凭空猜字段名。
- TranslateSettingsSection 签名：
  `@Composable fun TranslateSettingsSection(settings: SettingsStore)`。
  内容：翻译开关、目标语言（zh-CN / en / ja 三选）、自定义 key 输入框（密码型，
  提示“留空用免费翻译”）。

### E. 主题 + 聊天背景 + 多账号界面
负责文件（只改这些）：
- `ui/theme/Theme.kt`（加浅色方案，让 darkTheme 参数真正生效）
- `ui/ChatBackground.kt`
- `ui/AccountsScreen.kt`
- `ui/ThemeSettingsSection.kt`
- `ui/AccountsSection.kt`

- TelePilotTheme 保持现有签名 `TelePilotTheme(darkTheme: Boolean = isSystemInDarkTheme(), content)`，
  内部按 darkTheme 切深色/浅色两套 ColorScheme；浅色：白底 #FFFFFF、深字 #1A1A1A、
  强调色沿用终端绿，surface 用浅灰。MainActivity 按 settings.themeMode 决定传什么
  （system → isSystemInDarkTheme()，light → false，dark → true）。
- `fun Modifier.chatBackground(value: String): Modifier`：default → 现有紫渐变；
  green/blue/purple → 对应纯色深底；`image:<uri>` → AsyncImage 式全屏图（用
  BitmapFactory 解 Uri，Image + ContentScale.Crop 铺满，失败回落 default）。
- ThemeSettingsSection 签名：
  `@Composable fun ThemeSettingsSection(settings: SettingsStore)`。
  内容：主题三选（跟随系统/浅色/深色）+ 聊天背景选择（默认/绿/蓝/紫/自定义图片，
  图片用 GetContent 选，存 `image:<uri>`；给“清除自定义图片”）。
- AccountsSection 签名：
  `@Composable fun AccountsSection(manager: TdLibManager, onAddAccount: () -> Unit, onOpenAccounts: () -> Unit)`。
  内容：当前账号行（手机号 + 显示名）+“切换账号”入口 +“添加账号”按钮。
- AccountsScreen 签名：
  `@Composable fun AccountsScreen(manager: TdLibManager, onBack: () -> Unit, onAddAccount: () -> Unit)`。
  内容：账号列表（点一行切换，切换后回聊天列表）、每行右侧删除按钮（删前二次确认；
  删当前账号后切到剩余账号，若无账号回登录页）、“添加账号”按钮。

## 合并记录（2026-11-30 23:0x，协调者）

- D 模块（自动翻译 + 去广告）**未合入**：该模块的交付结果被安全分类器移除，
  按指示不再重做、不再分派。已从合并版里摘掉全部 D 引用：ChatScreen 气泡只显示
  原文、ChatRepository 不过滤消息、设置页无翻译分区、TelePilotApp 无 translator。
  因此本版 v1 实际交付 7 项（登录、聊天列表、收发消息、媒体、多账号、主题与背景、
  新图标），缺自动翻译与去广告两项——须由上级定夺是否这样发，或以后再补。
  另：`Message` 没有任何赞助标记字段（B 已 javap 核对），赞助消息是独立的
  `SponsoredMessage`（须 `GetChatSponsoredMessages` 另取），以后做去广告不能
  指望消息体上有标记。
- 合并时修掉的集成问题：① C 的 sendPhoto 在 Error 回调里误报成功，改判 Error；
  ② B 的 sendAwait 无超时，加上 30 秒；③ 图片说明文字 C 未渲染，已在
  PhotoMessageContent 里补上；④ 背景图选图由 GetContent 改 OpenDocument
  （持久授权，重启不丢）；⑤ appBackground() 按主题亮暗切渐变/纯色；
  ⑥ 登录验证码只认 6 位是错的（Telegram 码是 5 位），改 5–6 位。
- 其他 javap 实测结论：`InputMessagePhoto.photo` 是 `InputPhoto`（不是 `InputFile`，
  InputFileLocal 挂在 InputPhoto.photo 上）；`ViewMessages` 要填
  `source: MessageSource`（用 `MessageSourceChatHistory()`）；`Chat.photo`
  是 `ChatPhotoInfo`；`Chat.unreadCount` 是 Int。

## TDLib API 纪律（所有模块）

- 1.8.71（tdlib-android 0.1.3）的类基本都是**无参构造 + 公开字段赋值**，
  不要照新版文档传构造参数。骨架期 SetTdlibParameters 已因此在 CI 炸过两次。
- 每个 TdApi 构造/字段使用前，先核对 1.8.71 真实 API：
  优先下载 core:0.1.3 的 AAR 用 javap 核对（JDK 在 ~/workspace/tools/，
  Maven Central 若下不到，改查 GitHub 上 tdlib 1.8.71 的 TdApi.java 或
  core.telegram.org/tdlib/docs 的对应类文档）。
- **核对不上的 API 不许写进代码**，回报时列出你用到的全部 TdApi 构造/字段清单，
  供合并时交叉核对。
- 本地编不了，CI 是唯一构建路径；合并后由协调者统一推、等 CI、验签、交付。

## 其他纪律

- api_id/api_hash 只留在 `tdlib/TdLibManager.kt` 里的 TdLibConfig，不写进任何
  其他文件、日志、回报；回报时不许重抄这两串。
- 全功能免费、无广告；不要加任何内购/付费墙。
- 同一个核心流程连续失败两次就停手，先验证、报告诊断变化再建下一版，不要发试错版。
