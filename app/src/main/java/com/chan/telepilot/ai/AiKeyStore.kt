package com.chan.telepilot.ai

import android.content.Context
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * AI Key 存本机加密存储（0.2.40，照 TerShell 0.13.0 的 AiKeyStore 做法）。
 * EncryptedSharedPreferences（MasterKey.AES256_GCM + AES256_SIV），只存本机，
 * 不进任何备份/导出。Key 值只读出来放 Authorization 头，绝不写日志。
 */
class AiKeyStore(context: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        context,
        PREFS_NAME,
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    fun get(provider: AiProvider): String? =
        prefs.getString(keyName(provider), null)?.takeIf { it.isNotBlank() }

    fun set(provider: AiProvider, key: String) {
        prefs.edit().putString(keyName(provider), key.trim()).apply()
    }

    fun clear(provider: AiProvider) {
        prefs.edit().remove(keyName(provider)).apply()
    }

    private fun keyName(provider: AiProvider): String = "${provider.id}_api_key"

    companion object {
        private const val PREFS_NAME = "telepilot_ai"
        private const val TAG = "AiKeyStore"

        /** 安全自检：只记“有没有”，不记值。 */
        fun logKeyPresence(tag: String, provider: AiProvider, present: Boolean) {
            Log.d(tag, "AI key presence provider=${provider.id} present=$present")
        }
    }
}
