package top.jorinedu.yilinreading.core.network

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import top.jorinedu.yilinreading.core.model.ScorePhoneme
import top.jorinedu.yilinreading.core.model.ScoreResult
import top.jorinedu.yilinreading.core.model.ScoreWord

sealed interface ScoreOutcome {
    data class Success(val result: ScoreResult) : ScoreOutcome
    data object LoginRequired : ScoreOutcome
    data class Failure(val message: String) : ScoreOutcome
}

/**
 * 讯飞 SUNTONE 评分（经 Worker 代理）。与网页版 `/api/score` 同一契约：
 * POST 原始录音字节，`text` 走 query，Bearer token 走 Authorization。
 */
class ScoreApi(
    private val client: HttpClient,
    private val baseUrl: String = "https://suntone.jorinedu.top",
) {
    suspend fun score(audio: ByteArray, text: String, token: String?): ScoreOutcome {
        if (token.isNullOrBlank()) return ScoreOutcome.LoginRequired

        val response = runCatching {
            client.post("$baseUrl/api/score?text=${text.encodeURLParameter()}") {
                header("Authorization", "Bearer $token")
                contentType(ContentType.parse(audioContentType(audio)))
                setBody(audio)
            }
        }.getOrElse { return ScoreOutcome.Failure("网络连接失败，请稍后重试") }

        val body = runCatching { response.bodyAsText() }.getOrDefault("")
        if (response.status == HttpStatusCode.Unauthorized) return ScoreOutcome.LoginRequired
        if (response.status.value !in 200..299) {
            return ScoreOutcome.Failure(errorMessage(response.status.value, body))
        }
        return parseScore(body)
    }

    /** App 用裸 PCM（raw），网页兼容链路仍可能传 Ogg/WebM；按魔数判断。 */
    private fun audioContentType(audio: ByteArray): String {
        if (audio.size >= 4) {
            if (audio[0] == 0x4f.toByte() && audio[1] == 0x67.toByte() &&
                audio[2] == 0x67.toByte() && audio[3] == 0x53.toByte()
            ) {
                return "audio/ogg"
            }
            if (audio[0] == 0x1a.toByte() && audio[1] == 0x45.toByte() &&
                audio[2] == 0xdf.toByte() && audio[3] == 0xa3.toByte()
            ) {
                return "audio/webm"
            }
        }
        return "audio/raw"
    }

    internal fun parseScore(body: String): ScoreOutcome {
        val root = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return ScoreOutcome.Failure("评分结果解析失败")
        val result = (root["result"] as? JsonObject) ?: root
        val overall = result["overall"]?.jsonPrimitive?.doubleOrNull
            ?: return ScoreOutcome.Failure(
                root["message"]?.jsonPrimitive?.contentOrNull ?: "没有拿到评测总分"
            )

        val words = result["words"]?.jsonArray?.mapNotNull { element ->
            runCatching { parseWord(element.jsonObject) }.getOrNull()
        } ?: emptyList()

        return ScoreOutcome.Success(
            ScoreResult(
                total = overall,
                accuracy = result.doubleOrNull("pronunciation"),
                fluency = result.doubleOrNull("fluency"),
                integrity = result.doubleOrNull("integrity"),
                rhythm = result.doubleOrNull("rhythm"),
                speed = result.doubleOrNull("speed"),
                words = words,
                liaison = stringList(result["liaison"]),
                plosion = stringList(result["plosion"]),
            )
        )
    }

    private fun parseWord(word: JsonObject): ScoreWord? {
        val parts = word["word_parts"]?.jsonArray
        val text = parts
            ?.mapNotNull { part ->
                val obj = part.jsonObject
                if (obj["charType"]?.jsonPrimitive?.intOrNull == 1) null else obj["part"]?.jsonPrimitive?.contentOrNull
            }
            ?.joinToString("")
            ?.trim()
            .orEmpty()
        if (text.isEmpty() || text.matches(Regex("(?i)sil|silv|fil|sp"))) return null

        val scores = word["scores"] as? JsonObject
        val phonemes = word["phonemes"]?.jsonArray?.mapNotNull { element ->
            runCatching {
                val obj = element.jsonObject
                ScorePhoneme(
                    text = obj["phoneme"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    score = obj["pronunciation"]?.jsonPrimitive?.doubleOrNull,
                    stress = obj["stress_mark"]?.jsonPrimitive?.intOrNull,
                )
            }.getOrNull()
        } ?: emptyList()

        return ScoreWord(
            text = text,
            score = scores?.get("overall")?.jsonPrimitive?.doubleOrNull,
            prominence = scores?.get("prominence")?.jsonPrimitive?.intOrNull,
            linked = word["linked"]?.jsonPrimitive?.booleanOrNull,
            linkable = word["linkable"]?.jsonPrimitive?.booleanOrNull,
            phonemes = phonemes,
        )
    }

    private fun JsonObject.doubleOrNull(key: String): Double? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.doubleOrNull

    /** liaison / plosion 既可能是字符串数组，也可能是 {first, second} 对象数组。 */
    private fun stringList(element: JsonElement?): List<String> {
        val array = (element as? JsonArray) ?: return emptyList()
        return array.mapNotNull { item ->
            when (item) {
                is JsonPrimitive -> item.contentOrNull
                is JsonObject -> {
                    val first = (item["first"] as? JsonObject)?.get("word")?.jsonPrimitive?.contentOrNull
                    val second = (item["second"] as? JsonObject)?.get("word")?.jsonPrimitive?.contentOrNull
                    if (first != null && second != null) "$first → $second" else null
                }
                else -> null
            }
        }.filter { it.isNotBlank() }
    }

    private fun errorMessage(status: Int, body: String): String {
        val json = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()
        val code = json?.get("code")?.jsonPrimitive?.intOrNull
        val error = json?.get("error")?.jsonPrimitive?.contentOrNull
        return when {
            error == "unsupported_audio" -> "录音格式不受支持，请重试"
            error == "audio_too_short" -> "录音太短，请完整读出句子后重试"
            error == "audio_too_long" -> "录音太长，请控制在 1 分钟内"
            error == "text_required" || error == "text_too_long" -> "本句暂不支持评分"
            error == "score_ip_limit" -> "今天这台设备的评分次数已用完，请明天再试"
            error == "score_global_limit" -> "今天全站评分额度已用完，请明天再试"
            error == "scoring_disabled" -> "评分功能已临时关闭，请联系老师"
            error == "scoring_not_configured" || error == "login_not_configured" -> "评分服务未配置，请联系老师"
            code == 10010 -> "评测服务未开通或额度已用完"
            code == 10114 || code == 10019 -> "评测超时，请重试"
            code == 10043 -> "音频解码失败，请重试"
            code == 10139 -> "评测参数错误，请联系老师"
            status == 413 -> "录音太长，请控制在 1 分钟内"
            status == 415 -> "录音格式不受支持，请重试"
            status == 429 -> "操作过于频繁，请稍后再试"
            status == 502 -> "评测服务暂时不可用，请稍后重试"
            status == 503 -> "评分服务未配置，请联系老师"
            else -> "评分失败，请稍后重试"
        }
    }
}
