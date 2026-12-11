package top.jorinedu.yilinreading.core.common

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json

/**
 * 全局 JSON 配置。R2 上的 JSON 后续可能加字段，忽略未知键保证旧版 App 仍能解析。
 */
val AppJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

interface AppDispatchers {
    val io: CoroutineDispatcher
    val default: CoroutineDispatcher
}

object DefaultAppDispatchers : AppDispatchers {
    override val io: CoroutineDispatcher = Dispatchers.IO
    override val default: CoroutineDispatcher = Dispatchers.Default
}
