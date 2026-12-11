package top.jorinedu.yilinreading.core.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 只保存显示偏好；按产品要求不记录学习进度、上次书目或评分历史。 */
data class DisplaySettings(
    val showCn: Boolean = true,
    val maskMode: Int = 0,
    val fontScale: Int = 0,
    val loopMode: Int = 0,
)

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val SHOW_CN = booleanPreferencesKey("show_cn")
        val MASK = intPreferencesKey("mask_mode")
        val FONT = intPreferencesKey("font_scale")
        val LOOP = intPreferencesKey("loop_mode")
    }

    val settings: Flow<DisplaySettings> = context.settingsDataStore.data.map { prefs ->
        DisplaySettings(
            showCn = prefs[Keys.SHOW_CN] ?: true,
            maskMode = prefs[Keys.MASK] ?: 0,
            fontScale = prefs[Keys.FONT] ?: 0,
            loopMode = prefs[Keys.LOOP] ?: 0,
        )
    }

    suspend fun setShowCn(value: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_CN] = value }
    }

    suspend fun setMaskMode(value: Int) {
        context.settingsDataStore.edit { it[Keys.MASK] = value }
    }

    suspend fun setFontScale(value: Int) {
        context.settingsDataStore.edit { it[Keys.FONT] = value }
    }

    suspend fun setLoopMode(value: Int) {
        context.settingsDataStore.edit { it[Keys.LOOP] = value }
    }
}
