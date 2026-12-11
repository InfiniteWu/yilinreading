package top.jorinedu.yilinreading.core.network

import io.ktor.client.HttpClient
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

sealed interface LoginOutcome {
    data class Success(
        val token: String,
        val expiresAt: Long,
        val displayName: String,
        val role: String,
    ) : LoginOutcome

    data class Failure(val message: String) : LoginOutcome
}

/** App 账号登录：用户名 + 密码换长期 token（账号由老师批量导入，不开放注册）。 */
class AuthApi(
    private val client: HttpClient,
    private val baseUrl: String = "https://suntone.jorinedu.top",
) {
    suspend fun login(username: String, password: String): LoginOutcome {
        val body = buildJsonObject {
            put("username", username)
            put("password", password)
        }.toString()

        val response = runCatching {
            client.post("$baseUrl/api/app-login") {
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }.getOrElse { return LoginOutcome.Failure("网络连接失败，请稍后重试") }

        val text = runCatching { response.bodyAsText() }.getOrDefault("")
        val json = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()

        if (response.status.value !in 200..299) {
            return LoginOutcome.Failure(errorMessage(response.status.value, json))
        }
        val token = json?.get("token")?.jsonPrimitive?.contentOrNull
            ?: return LoginOutcome.Failure("登录响应异常，请联系老师")
        val user = json["user"] as? JsonObject
        return LoginOutcome.Success(
            token = token,
            expiresAt = json["expiresAt"]?.jsonPrimitive?.longOrNull ?: 0L,
            displayName = user?.get("displayName")?.jsonPrimitive?.contentOrNull.orEmpty(),
            role = user?.get("role")?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
    }

    private fun errorMessage(status: Int, json: JsonObject?): String {
        val error = json?.get("error")?.jsonPrimitive?.contentOrNull
        return when {
            error == "invalid_credentials" -> "用户名或密码不正确"
            error == "login_not_configured" -> "登录服务未配置，请联系老师"
            error == "login_unavailable" -> "登录服务暂时不可用，请稍后重试"
            error == "bad_request" -> "请求格式错误"
            status == 429 -> "尝试太频繁，请稍后再试"
            status == 403 -> "账号已停用，请联系老师"
            else -> "登录失败，请稍后重试"
        }
    }
}
