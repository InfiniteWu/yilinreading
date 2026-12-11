package top.jorinedu.yilinreading.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreApiTest {

    private val api = ScoreApi(HttpClient(OkHttp))

    private val sample = """
        {
          "overall": 92.5,
          "pronunciation": 96,
          "fluency": 88,
          "integrity": 100,
          "rhythm": 99,
          "speed": 130,
          "words": [
            {"word_parts":[{"charType":0,"part":"Good"}],"scores":{"overall":95,"prominence":1},
             "phonemes":[{"phoneme":"ɡ","pronunciation":100,"stress_mark":0}]},
            {"word_parts":[{"charType":0,"part":"sil"}],"scores":{"overall":0}},
            {"word_parts":[{"charType":0,"part":"morning"}],"scores":{"overall":88}}
          ],
          "liaison": ["Good^morning"],
          "plosion": []
        }
    """.trimIndent()

    @Test
    fun `解析总分与维度`() {
        val outcome = api.parseScore(sample)
        assertTrue(outcome is ScoreOutcome.Success)
        val result = (outcome as ScoreOutcome.Success).result
        assertEquals(92.5, result.total, 0.001)
        assertEquals(96.0, result.accuracy!!, 0.001)
        assertEquals(88.0, result.fluency!!, 0.001)
        assertEquals(99.0, result.rhythm!!, 0.001)
        assertEquals(listOf("Good^morning"), result.liaison)
    }

    @Test
    fun `过滤静音标记词并与网页一致`() {
        val outcome = api.parseScore(sample) as ScoreOutcome.Success
        assertEquals(2, outcome.result.words.size)
        assertEquals("Good", outcome.result.words[0].text)
        assertEquals(95.0, outcome.result.words[0].score!!, 0.001)
        assertEquals(1, outcome.result.words[0].phonemes.size)
    }

    @Test
    fun `result 包一层也能解析`() {
        val wrapped = """{"result": $sample}"""
        val outcome = api.parseScore(wrapped)
        assertTrue(outcome is ScoreOutcome.Success)
        assertEquals(92.5, (outcome as ScoreOutcome.Success).result.total, 0.001)
    }

    @Test
    fun `缺总分时报错`() {
        val outcome = api.parseScore("""{"message":"评测结果为空"}""")
        assertTrue(outcome is ScoreOutcome.Failure)
        assertEquals("评测结果为空", (outcome as ScoreOutcome.Failure).message)
    }
}
