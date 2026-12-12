package com.chan.telepilot.data

/**
 * 一个 Telegram 账号：对应一个独立的 TDLib 实例 + 独立数据库目录。
 * 账号列表由 AccountStore（核心模块）持久化，只存 id / 手机号 / 显示名，
 * 不存任何登录凭证——登录态由 TDLib 自己存在各账号的数据库目录里。
 */
data class TdLibAccount(
    val id: String,
    val phone: String,
    val displayName: String,
)

/**
 * 登录授权状态（TDLib AuthorizationState 的精简版，供 UI 观察）。
 * 核心模块把 TdApi.AuthorizationState 翻译成这个。
 */
sealed class AuthState {
    object WaitingParameters : AuthState()
    object WaitPhoneNumber : AuthState()
    object WaitCode : AuthState()
    object WaitPassword : AuthState()
    object WaitRegistration : AuthState()
    // 0.2.72：邮箱登录验证——服务器要求先验证登录邮箱时 TDLib 进这两个状态
    // （输手机号后由服务器决定，不是客户端能主动选的入口；之前当错误处理，
    // 导致设了登录邮箱的号在 CianGram 里登不上去）。
    // WaitEmailCode 带脱敏邮箱（如 c***@gmail.com）与验证码长度。
    object WaitEmailAddress : AuthState()
    data class WaitEmailCode(val emailPattern: String, val codeLength: Int) : AuthState()
    object Ready : AuthState()
    object LoggingOut : AuthState()
    object Closed : AuthState()
    data class Error(val message: String) : AuthState()
}

/** 聊天类型：供聊天列表分类标签过滤用，由 ChatRepository.toChatItem 填充。 */
enum class ChatType { Private, Bot, Group, Channel, Secret, Unknown }

/** 通讯录里的一人：loadContacts() 返回。username 是 @用户名（可空，无用户名为空串）。 */
data class ContactItem(
    val userId: Long,
    val name: String,
    val phone: String,
    val avatarFileId: Int,
    val isBot: Boolean,
    val username: String = "",
)

/** 一个已登录会话（设备页用）：GetActiveSessions 的映射，只留展示要用的字段。 */
data class ActiveSessionInfo(
    val id: Long,
    val deviceModel: String,
    val applicationName: String,
    val platform: String,
    val ipAddress: String,
    val location: String,
    val logInDate: Long,
    val lastActiveDate: Long,
    val isCurrent: Boolean,
    /** 当前会话的应用版本（TDLib 不返回版本号，只对当前会话填 APP_VERSION）。 */
    val applicationVersion: String = "",
)

/** 聊天列表里的一行对话。lastMessageTime 是 Unix 秒，0 表示没有消息。 */
data class ChatItem(
    val id: Long,
    val title: String,
    val lastMessageText: String,
    val lastMessageTime: Long,
    val unreadCount: Int,
    /** 对方/群头像小图的 TDLib file id，0 表示没有头像。 */
    val avatarFileId: Int,
    val isChannel: Boolean,
    val type: ChatType = ChatType.Unknown,
    val isContact: Boolean = false,
    /** 0.2.8：置顶（ChatPosition.isPinned）、静音（muteFor > 0）、已归档（在归档列表里）。 */
    val isPinned: Boolean = false,
    val isMuted: Boolean = false,
    val isArchived: Boolean = false,
    /** 0.2.8：草稿文本（Chat.draftMessage），列表里显示“草稿：…”；空表示没有草稿。 */
    val draftText: String = "",
    /**
     * 0.2.42：对方已删号（私聊/密聊的 peer 是 UserTypeDeleted）。服务端给的
     * chat.title 是空串，不标出来列表就只剩绿色“?”头像 + 空名字 + “[消息]”
     * 预览；UI 用 [displayTitle] 显示“已删除账号”。
     */
    val isDeletedAccount: Boolean = false,
    /**
     * 0.2.67：统一收件箱——这条对话属于哪个账号（TdLibAccount.id）。
     * ChatRepository.toChatItem 回填；空表示未知/当前账号（旧构造点、
     * 兜底 ChatItem 不用改）。合并列表靠它找行所属账号的仓库与色点，
     * 点开跨号对话时靠它先切号。
     */
    val accountId: String = "",
) {
    /**
     * 0.2.42：显示用标题。已删号的对话显示“已删除账号”（调用方传本地化
     * 文案 text.deletedAccount），否则显示原标题。
     */
    fun displayTitle(deletedAccountLabel: String): String =
        if (isDeletedAccount) deletedAccountLabel else title
}

/** 一条消息。photoFileId 非 0 表示是图片消息（取最大的那个尺寸的 file id）。 */
data class ChatMessage(
    val id: Long,
    val chatId: Long,
    val senderName: String,
    val text: String,
    val time: Long,
    val isOutgoing: Boolean,
    val photoFileId: Int,
    val isSponsored: Boolean,
    /** 引用回复的原消息所属对话，0 表示没有引用（msg.replyTo）。 */
    val replyToChatId: Long = 0,
    /** 引用回复的原消息 id，0 表示没有引用（msg.replyTo）。 */
    val replyToMessageId: Long = 0,
    /** 频道/群组消息的浏览数（msg.interactionInfo.viewCount），0 表示无/不显示。 */
    val viewCount: Int = 0,
    /** 发送者的 userId（MessageSenderUser 时），0 表示非用户发送者；发消息人头像用。 */
    val senderUserId: Long = 0,
    /** 链接预览（MessageText.linkPreview，0.2.7）：没有链接消息时为 null。 */
    val linkPreview: LinkPreviewData? = null,
    /** 表情回应（interactionInfo.reactions，0.2.7）：空表示没有回应。 */
    val reactions: List<MessageReactionData> = emptyList(),
    /** 评论/回复数（interactionInfo.replyInfo.replyCount，0.2.7）：频道消息用。 */
    val replyCount: Int = 0,
    /** 评论者的 userId（interactionInfo.replyInfo.recentReplierIds 里 MessageSenderUser 的部分，
     * 0.2.14：评论行头像叠堆用；最多取前 3 个）。 */
    val recentReplierUserIds: List<Long> = emptyList(),
    /** 是不是频道帖子（msg.isChannelPost，0.2.7）：频道帖子才显示评论行。 */
    val isChannelPost: Boolean = false,
    /** 翻译模块填：自动翻译后的文本，null 表示未翻译/翻译失败。 */
    var translation: String? = null,
    /** 0.2.8：语音消息（MessageVoiceNote）：时长秒数，0 表示不是语音消息。 */
    val voiceDurationSec: Int = 0,
    // 0.2.40：语音文件 id（转文字要先经 TDLib 下到本地再发 Groq Whisper）。
    val voiceFileId: Int = 0,
    /** 0.2.41：语音波形（VoiceNote.waveform，5-bit 值 0~31，最多 100 字节；气泡里画波形条用）。 */
    val voiceWaveform: ByteArray = byteArrayOf(),
    /** 0.2.8：视频消息（MessageVideo）：视频文件 id / 时长 / 缩略图 file id，0 表示不是视频。 */
    val videoFileId: Int = 0,
    val videoDurationSec: Int = 0,
    val videoThumbFileId: Int = 0,
    /** 0.2.8：动图消息（MessageAnimation，GIF/MP4）：文件 id / 时长 / 缩略图，0 表示不是动图。 */
    val animationFileId: Int = 0,
    val animationDurationSec: Int = 0,
    val animationThumbFileId: Int = 0,
    /** 0.2.8：贴纸消息（MessageSticker）：贴纸文件 id；isAnimatedSticker 为 true 表示 .tgs 动态贴纸（0.2.44 起用 Lottie 渲染；MessageAnimatedEmoji 的贴纸也走这三个字段）。 */
    val stickerFileId: Int = 0,
    val isAnimatedSticker: Boolean = false,
    /** 0.2.36：视频贴纸（MessageSticker，format 是 StickerFormatWebm）：.webm 文件，
     * BitmapFactory 解不出来，本版显示缩略图/首帧、点按用系统播放器打开。 */
    val isVideoSticker: Boolean = false,
    /** 0.2.36：贴纸缩略图 file id（sticker.thumbnail.file.id），0 表示没有缩略图。 */
    val stickerThumbFileId: Int = 0,
    /** 0.2.79：是不是动态表情（MessageAnimatedEmoji 映射进上面的贴纸字段）；
     * true 时省电页的“动态表情符号”开关管它，false 的普通动态贴纸归“动态贴纸”开关。 */
    val isAnimatedEmoji: Boolean = false,
    /** 内联键盘（msg.replyMarkup，0.2.33）：行列表，空表示没有键盘；只含 Url / LoginUrl 两种可点开的按钮，其他类型不映射。 */
    val inlineKeyboard: List<List<InlineKeyboardButtonData>> = emptyList(),
    /** 0.2.46：相册分组 id（msg.mediaAlbumId，javap 核对过 1.8.71 有这个字段）：
     * 同一相册的几条消息共享一个非 0 值；0 表示不在相册里。显示端按它分组拼宫格。 */
    val mediaAlbumId: Long = 0,
    /** 0.2.73：文件消息（MessageDocument）：文件 id / 文件名 / 大小字节 / MIME，
     * 0 表示不是文件消息；气泡里按文件行渲染，点按下载后用系统应用打开。 */
    val documentFileId: Int = 0,
    val documentFileName: String = "",
    val documentFileSize: Long = 0,
    val documentMimeType: String = "",
    /** 0.2.74：投票消息（MessagePoll），null 表示不是投票；气泡里渲染问题 + 选项 + 票数，点选投票。 */
    val poll: PollData? = null,
    /** 0.2.74：位置消息（MessageLocation），null 表示不是位置；气泡里显示经纬度 + 打开地图。 */
    val location: LocationData? = null,
    /** 0.2.74：联系人名片（MessageContact），null 表示不是名片；气泡里显示姓名 + 电话，点按拨号。 */
    val contact: ContactData? = null,
)

/** 投票消息的数据（0.2.74，TDLib 1.8.71 Poll/PollOption 的精简映射；javap 核过：PollOption.id 是 String，SetPollAnswer 的 optionIds 是 IntArray，投票时 id 转 int）。 */
data class PollData(
    val id: Long,
    val question: String,
    val options: List<PollOptionData>,
    val totalVoterCount: Int,
    val isAnonymous: Boolean,
    val allowsMultipleAnswers: Boolean,
    val allowsRevoting: Boolean,
    val isClosed: Boolean,
    val isQuiz: Boolean,
    /** 服务端允不允许看结果（Poll.canSeeResults）；没投过票的匿名投票可能不让看，没投就只显示选项。 */
    val canSeeResults: Boolean,
)

data class PollOptionData(
    /** 选项 id（String，如 "0"；投票时转 int 传给 SetPollAnswer）。 */
    val id: String,
    val text: String,
    val voterCount: Int,
    val votePercentage: Int,
    val isChosen: Boolean,
)

/** 位置消息的数据（0.2.74，MessageLocation.location）。 */
data class LocationData(
    val latitude: Double,
    val longitude: Double,
)

/** 联系人名片的数据（0.2.74，MessageContact.contact）。 */
data class ContactData(
    val phoneNumber: String,
    val firstName: String,
    val lastName: String,
    /** 对方在 Telegram 上的 userId，0 表示不是 Telegram 用户 / 未知。 */
    val userId: Long,
)

/** 内联键盘上的一个按钮（0.2.33/0.2.34）：kind 为 "url"、"login_url" 或 "callback"。 */
data class InlineKeyboardButtonData(
    val text: String,
    val kind: String,
    /** Url 类型：直接打开的链接。 */
    val url: String = "",
    /** LoginUrl 类型：GetLoginUrl 要用的 buttonId。 */
    val buttonId: Long = 0L,
    /** Callback 类型：GetCallbackQueryAnswer 要用的原始 data。
     * ByteArray 在 data class 里按引用判等——按钮只按 id 比较（列表
     * 用 id 查下标），不影响行为。 */
    val callbackData: ByteArray = byteArrayOf(),
)

/** 链接预览卡片的数据（0.2.7，TDLib MessageText.linkPreview 的精简映射）。 */
data class LinkPreviewData(
    val url: String,
    val siteName: String,
    val title: String,
    val description: String,
    /** 预览缩略图 file id（LinkPreviewTypePhoto/Video 里取最大尺寸），0 表示没有图。 */
    val thumbFileId: Int = 0,
    /** 0.2.14：服务端让不让显示大图（TdApi.LinkPreview.showLargeMedia）。
     * 官方逻辑（ChatMessageCell.isSmallImageLinkPreviewType + force_large/small_media）：
     * 默认有图就大图展示（全宽放正文下方），只有小图类型（app/profile/article/telegram_*）
     * 才缩右边小图；TDLib 把服务端这个判断收敛成 showLargeMedia，直接照它做。 */
    val showLargeMedia: Boolean = false,
    /** 0.2.14：大图放描述上面还是下面（TdApi.LinkPreview.showMediaAboveDescription）。 */
    val showMediaAboveDescription: Boolean = false,
    /** 0.2.14：大图宽高（取的那个尺寸的原值，算显示比例用；0 表示未知，按 16:9）。 */
    val thumbWidth: Int = 0,
    val thumbHeight: Int = 0,
)

/** 一条表情回应（0.2.7）：表情 + 数量 + 是不是我点的。 */
data class MessageReactionData(
    val emoji: String,
    val count: Int,
    val isChosen: Boolean,
)

/** 两步验证状态（0.2.7，GetPasswordState 的精简映射）。 */
data class PasswordStateInfo(
    val hasPassword: Boolean,
    val hint: String,
    val hasRecoveryEmail: Boolean,
    /** 恢复邮箱正在等验证码确认（换邮箱后未验证完时为 true）。 */
    val recoveryEmailPending: Boolean,
    /** 0.2.8：登录邮箱的掩码（如 "c***@gmail.com"），空表示未设登录邮箱。 */
    val loginEmailAddressPattern: String = "",
)

/** 一个已阻止的发送者（0.2.7）：用户或频道/群组其一有 id。 */
data class BlockedSender(
    val userId: Long = 0,
    val chatId: Long = 0,
    val name: String,
)

/** 我自己的名称颜色（0.2.7，GetMe 的 accent 相关字段）。 */
data class MyAccentInfo(
    val accentColorId: Int,
    val backgroundCustomEmojiId: Long,
    val profileAccentColorId: Int,
    val profileBackgroundCustomEmojiId: Long,
)

/** 一个贴纸包（0.2.7，StickerSetInfo 的精简映射）。 */
data class StickerSetItem(
    val id: Long,
    val title: String,
    val name: String,
    val size: Int,
    val isOfficial: Boolean,
    val isArchived: Boolean,
)

/** 一条动态（0.2.8，GetChatActiveStories / GetChatArchivedStories 的精简映射）。 */
data class StoryItem(
    val storyId: Int,
    val date: Long,
    /** 封面缩略图 file id，0 表示没有图（本版只显示照片动态）。 */
    val thumbFileId: Int = 0,
    /** 是不是“密友”动态。 */
    val isForCloseFriends: Boolean = false,
)

/** 一个已添加的代理（0.2.8，GetProxies 的精简映射）。 */
data class ProxyItem(
    val id: Int,
    val server: String,
    val port: Int,
    /** socks5 / http / mtproto。 */
    val type: String,
    val username: String = "",
    val isEnabled: Boolean = false,
    val comment: String = "",
)

/** 推荐文件夹（0.2.8，GetRecommendedChatFolders 的精简映射；folder 原对象由仓库直接返回，页面不再另建）。 */
data class RecommendedFolderItem(
    val name: String,
    val description: String,
)

/** 流量统计（0.2.8，GetNetworkStatistics 的精简映射，单位字节）。 */
data class NetworkUsageData(
    val sentBytes: Long,
    val receivedBytes: Long,
    /** 按文件类型分的接收字节（照片/视频/文件/音频/其他），键是中文名。 */
    val receivedByType: Map<String, Long> = emptyMap(),
)

/** 商业信息（0.2.8，UserFullInfo.businessInfo 的精简映射）。 */
data class BusinessInfoData(
    /** 问候语 shortcutId，0 表示没开问候语。 */
    val greetingShortcutId: Int = 0,
    /** 离开消息 shortcutId，0 表示没开离开消息。 */
    val awayShortcutId: Int = 0,
    /** 有没有位置/营业时间/开始页等（只用于展示“已开通”状态）。 */
    val hasLocation: Boolean = false,
    val hasOpeningHours: Boolean = false,
    val hasStartPage: Boolean = false,
)

/** 个人频道候选（0.2.8，GetSuitablePersonalChats 的精简映射）。 */
data class PersonalChatOption(
    val chatId: Long,
    val title: String,
)
