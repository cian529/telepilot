package com.chan.telepilot.data

import android.content.Context

/**
 * 账号列表持久化（SharedPreferences）。
 *
 * 只存 id / 手机号 / 显示名 + 当前账号 id，不存任何登录凭证——
 * 登录态由 TDLib 自己存在各账号的数据库目录（filesDir/tdlib-<accountId>）里。
 *
 * 存储格式：一条记录 "id\u0001phone\u0001displayName"，记录之间用 \u0002 分隔；
 * 字段里的分隔符在保存时替换为空格，避免解析错位。
 */
class AccountStore(context: Context) {
    private val prefs = context.getSharedPreferences("telepilot_accounts", Context.MODE_PRIVATE)

    fun load(): List<TdLibAccount> {
        val raw = prefs.getString(KEY_ACCOUNTS, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split(RECORD_SEP).mapNotNull { record ->
            val parts = record.split(FIELD_SEP)
            if (parts.size < 3) null else TdLibAccount(parts[0], parts[1], parts[2])
        }
    }

    fun loadActiveId(): String? = prefs.getString(KEY_ACTIVE_ID, null)

    /**
     * 添加账号前正在用的账号 id（0.2.18，登录页回退用）。
     * addAccount() 切到新账号之前记下它；escapeFromLogin() 成功/失败
     * 后都清掉。单独一个 key：别和账号列表放一起，免得解析错位。
     */
    fun loadReturnToId(): String? = prefs.getString(KEY_RETURN_TO_ID, null)

    fun setReturnToId(id: String?) {
        prefs.edit().putString(KEY_RETURN_TO_ID, id).apply()
    }

    fun save(accounts: List<TdLibAccount>, activeId: String?) {
        val raw = accounts.joinToString(RECORD_SEP.toString()) { account ->
            listOf(account.id, account.phone, account.displayName)
                .joinToString(FIELD_SEP.toString()) { sanitize(it) }
        }
        prefs.edit()
            .putString(KEY_ACCOUNTS, raw)
            .putString(KEY_ACTIVE_ID, activeId)
            .apply()
    }

    fun add(account: TdLibAccount) {
        val list = load().toMutableList()
        if (list.none { it.id == account.id }) {
            list.add(account)
        }
        save(list, loadActiveId())
    }

    fun remove(id: String) {
        val list = load().filter { it.id != id }
        val activeId = loadActiveId().takeIf { it != id }
        save(list, activeId)
    }

    fun setActive(id: String?) {
        prefs.edit().putString(KEY_ACTIVE_ID, id).apply()
    }

    /** 登录成功后回填手机号/显示名（GetMe 的结果），null 的字段保持原值。 */
    fun update(id: String, phone: String?, displayName: String?) {
        val list = load().map { account ->
            if (account.id == id) {
                account.copy(
                    phone = phone ?: account.phone,
                    displayName = displayName ?: account.displayName,
                )
            } else {
                account
            }
        }
        save(list, loadActiveId())
    }

    private fun sanitize(value: String): String =
        value.replace(FIELD_SEP, ' ').replace(RECORD_SEP, ' ')

    companion object {
        private const val KEY_ACCOUNTS = "accounts"
        private const val KEY_ACTIVE_ID = "active_id"
        private const val KEY_RETURN_TO_ID = "return_to_account_id"
        private const val FIELD_SEP = '\u0001'
        private const val RECORD_SEP = '\u0002'
    }
}
