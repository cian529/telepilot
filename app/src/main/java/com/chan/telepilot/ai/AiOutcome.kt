package com.chan.telepilot.ai

/** AI 调用结果（0.2.40）：成功带文本，失败带可给用户看的错误原因。 */
sealed class AiOutcome {
    class Ok(val text: String) : AiOutcome()
    class Err(val error: AiError, val detail: String = "") : AiOutcome()
}

/** 失败分类：只分用户能理解的几类，HTTP 码放 detail 里，不直接把英文原样抛给用户。 */
enum class AiError {
    NoNetwork,
    Timeout,
    InvalidKey,
    RateLimited,
    HttpError,
    ParseFailed,
    NetworkError,
}
