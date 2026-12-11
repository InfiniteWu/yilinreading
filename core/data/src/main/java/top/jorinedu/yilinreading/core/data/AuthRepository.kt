package top.jorinedu.yilinreading.core.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.authDataStore by preferencesDataStore(name = "auth")

/**
 * 登录 token 的持久化。S5 会接上用户名密码登录与 Keystore 加密；
 * 现在先提供读写接口，评分链路用 null 表示未登录。
 */
class AuthRepository(private val context: Context) {

    private val tokenKey = stringPreferencesKey("token")
    private val cipher = TokenCipher()

    /** 对外只暴露明文 token；磁盘上是 Keystore 加密后的密文（含 enc: 前缀）。 */
    val token: Flow<String?> = context.authDataStore.data.map { prefs ->
        prefs[tokenKey]?.let(::decode)
    }

    suspend fun currentToken(): String? = token.first()

    suspend fun setToken(value: String?) {
        context.authDataStore.edit { prefs ->
            if (value.isNullOrBlank()) {
                prefs.remove(tokenKey)
            } else {
                prefs[tokenKey] = ENC_PREFIX + cipher.encrypt(value)
            }
        }
    }

    suspend fun clear() = setToken(null)

    private fun decode(raw: String): String? =
        if (raw.startsWith(ENC_PREFIX)) cipher.decrypt(raw.removePrefix(ENC_PREFIX)) else raw

    private companion object {
        const val ENC_PREFIX = "enc:"
    }
}
