package top.jorinedu.yilinreading.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText

/**
 * 从 R2 公共域名读取书单 / 课文 / 音频清单。
 *
 * 这里只做“取文本/取字节”，JSON 解析交给上层（core:data）。
 */
class ContentApi(private val client: HttpClient) {

    suspend fun getText(url: String): String {
        val response = client.get(url)
        check(response.status.value in 200..299) { "HTTP ${response.status.value}: $url" }
        return response.bodyAsText()
    }

    suspend fun getBytes(url: String): ByteArray {
        val response = client.get(url)
        check(response.status.value in 200..299) { "HTTP ${response.status.value}: $url" }
        return response.bodyAsBytes()
    }

    fun close() {
        client.close()
    }
}

fun createContentHttpClient(): HttpClient = HttpClient(OkHttp) {
    expectSuccess = false
    install(HttpTimeout) {
        connectTimeoutMillis = 10_000
        requestTimeoutMillis = 30_000
    }
}
