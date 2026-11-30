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
)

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
    /** 翻译模块填：自动翻译后的文本，null 表示未翻译/翻译失败。 */
    var translation: String? = null,
)
