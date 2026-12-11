package top.jorinedu.yilinreading.feature.shadowing

import org.junit.Assert.assertTrue
import org.junit.Test
import top.jorinedu.yilinreading.core.model.ScoreResult
import top.jorinedu.yilinreading.core.model.ScoreWord

class AdviceTest {

    @Test
    fun `高分且无短板只鼓励`() {
        val result = ScoreResult(
            total = 95.0,
            accuracy = 96.0,
            fluency = 94.0,
            integrity = 95.0,
            rhythm = 93.0,
            words = listOf(ScoreWord("good"), ScoreWord("morning")),
        )
        val advice = adviceText(result)
        assertTrue(advice.isNotBlank())
        assertTrue(advice.contains("挑战下一句"))
    }

    @Test
    fun `低分给出针对性建议`() {
        val result = ScoreResult(
            total = 58.0,
            accuracy = 55.0,
            fluency = 70.0,
            integrity = 90.0,
            rhythm = 80.0,
        )
        val advice = adviceText(result)
        assertTrue(advice.contains("发音"))
    }

    @Test
    fun `缺失维度不影响建议生成`() {
        val result = ScoreResult(total = 82.0, accuracy = 85.0)
        val advice = adviceText(result)
        assertTrue(advice.isNotBlank())
    }
}
