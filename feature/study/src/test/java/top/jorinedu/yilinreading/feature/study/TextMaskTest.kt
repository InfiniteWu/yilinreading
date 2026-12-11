package top.jorinedu.yilinreading.feature.study

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import top.jorinedu.yilinreading.core.model.Word

class TextMaskTest {

    @Test
    fun `首字母遮挡保留首字母与长度`() {
        assertEquals("G___ m______, c____.", maskFirstLetters("Good morning, class."))
        assertEquals("I__ W___ X_____.", maskFirstLetters("I'm Wang Xinyue."))
        assertEquals("H_, I__ Z____ M__. M_ E______ n___ i_ A__.", maskFirstLetters("Hi, I'm Zhang Min. My English name is Amy."))
    }

    @Test
    fun `非首字母模式不改写英文`() {
        val text = "Good morning, class."
        assertEquals(text, maskEnglish(text, 0))
        assertEquals(text, maskEnglish(text, 1))
        assertEquals(maskHideEnglish(text), maskEnglish(text, 2))
        assertEquals(maskFirstLetters(text), maskEnglish(text, 3))
        // 遮英文：等长圆点占位，不泄露拼写但保留长度
        assertEquals("\u00B7\u00B7\u00B7\u00B7 \u00B7\u00B7\u00B7\u00B7\u00B7\u00B7\u00B7, \u00B7\u00B7\u00B7\u00B7\u00B7.",
            maskHideEnglish(text))
    }

    @Test
    fun `字号三档递进`() {
        assertTrue(englishFontSize(0) < englishFontSize(1))
        assertTrue(englishFontSize(1) < englishFontSize(2))
        assertTrue(chineseFontSize(0) < chineseFontSize(1))
        assertTrue(chineseFontSize(1) < chineseFontSize(2))
    }

    @Test
    fun `生词高亮命中基础词形与后缀`() {
        val words = listOf(
            Word(en = "greet", cn = "问好"),
            Word(en = "introduce", cn = "介绍"),
            Word(en = "each other", cn = "互相"),
        )
        val line = buildLineText("Please greet and introduce each other.", words, Color.Green)
        assertEquals(3, line.spans.size)
        assertEquals(listOf("greet", "introduce", "each other"), line.spans.map { it.word.en })

        val withSuffix = buildLineText("She greets and introduces herself.", words, Color.Green)
        assertEquals(2, withSuffix.spans.size)
        assertEquals("greet", withSuffix.spans[0].word.en)
        assertEquals("introduce", withSuffix.spans[1].word.en)
        // 区间必须覆盖带后缀的完整词形
        assertEquals("greets", withSuffix.annotated.text.substring(withSuffix.spans[0].start, withSuffix.spans[0].end))
    }

    @Test
    fun `生词表为空时不产生高亮`() {
        val line = buildLineText("Hello world.", emptyList(), Color.Green)
        assertTrue(line.spans.isEmpty())
        assertEquals("Hello world.", line.annotated.text)
    }
}
