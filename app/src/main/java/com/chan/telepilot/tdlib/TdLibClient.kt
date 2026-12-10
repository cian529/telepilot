package com.chan.telepilot.tdlib

import com.chan.telepilot.data.AuthState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import org.drinkless.tdlib.TdApi

/**
 * 一个账号的 TDLib 实例（由核心模块实现）。
 *
 * 约定：
 * - 聊天/媒体/翻译模块只通过这个接口与 TDLib 打交道，不直接持有 Client。
 * - 所有 TdApi 请求一律用无参构造 + 逐字段赋值（1.8.71 的类基本都是这个风格，
 *   别照新版文档传构造参数——骨架期 SetTdlibParameters 就是这么踩坑的）。
 * - send() 的 onResult 回在 TDLib 回调线程上，调用方自己切回主线程/协程。
 */
interface TdLibClient {
    val accountId: String
    val authState: StateFlow<AuthState>
    val connectionState: StateFlow<String>

    /** 全部 TDLib 更新（新消息、对话变化、头像就绪等），聊天仓库订阅它。 */
    val updates: SharedFlow<TdApi.Object>

    /** 创建底层 Client 并开始跑授权状态机（只调一次）。 */
    fun start()

    fun sendPhoneNumber(phone: String)
    fun sendCode(code: String)
    fun sendPassword(password: String)
    // 0.2.72：邮箱登录验证——只在 AuthState.WaitEmailAddress /
    // WaitEmailCode 时调（服务器要求验证登录邮箱时才进这两个状态）。
    fun sendEmailAddress(email: String)
    fun sendEmailCode(code: String)
    fun logout()
    fun close()

    /** 发送任意 TDLib 请求，结果回在 onResult；出错时 onResult 收到 TdApi.Error。 */
    fun <T : TdApi.Object> send(request: TdApi.Function<T>, onResult: (T) -> Unit)

    /** 同步执行（只用于 GetOption 这类无副作用的调用）。 */
    fun <T : TdApi.Object> execute(request: TdApi.Function<T>): T?
}
