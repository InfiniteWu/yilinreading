package top.jorinedu.yilinreading.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 可选的真实联调测试：需要环境变量 SCORE_TOKEN（App 登录 token）与 SCORE_AUDIO（Ogg/Opus 录音路径）。
 * 未设置时自动跳过，不会在 CI 里跑。
 *
 * 本地跑法：
 *   SCORE_TOKEN=... SCORE_AUDIO=/path/to.ogg ./gradlew :core:network:testDebugUnitTest
 */
class ScoreApiLiveTest {

    @Test
    fun `真实接口评分`() {
        val token = System.getenv("SCORE_TOKEN").orEmpty()
        val audioPath = System.getenv("SCORE_AUDIO").orEmpty()
        assumeTrue("未设置 SCORE_TOKEN / SCORE_AUDIO，跳过联调", token.isNotBlank() && audioPath.isNotBlank())
        val audio = File(audioPath).readBytes()

        val api = ScoreApi(HttpClient(OkHttp))
        val outcome = runBlocking { api.score(audio, "Good morning, class.", token) }

        assertTrue("评分失败：$outcome", outcome is ScoreOutcome.Success)
        val result = (outcome as ScoreOutcome.Success).result
        assertTrue("总分应大于 0", result.total > 0)
        assertTrue("应返回逐词结果", result.words.isNotEmpty())
    }
}
