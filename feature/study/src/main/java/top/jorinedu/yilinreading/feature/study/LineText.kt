package top.jorinedu.yilinreading.feature.study

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import top.jorinedu.yilinreading.core.model.Word

/** 句子里的一个生词区间（用于点击命中）。 */
data class WordSpan(val start: Int, val end: Int, val word: Word)

data class LineText(val annotated: AnnotatedString, val spans: List<WordSpan>)

/**
 * 把句子里的生词标成高亮片段（对应网页版的绿色生词）。
 *
 * 匹配规则与 index.html 的 highlight 一致：词首/词尾不能紧邻字母，允许 s/es/ed/ing/d 后缀。
 * 这里返回区间而不是 Compose 的 LinkAnnotation：自绘点击比依赖 Text 的内建 link 命中更可控。
 */
fun buildLineText(text: String, words: List<Word>, linkColor: Color): LineText {
    if (words.isEmpty() || text.isBlank()) {
        return LineText(AnnotatedString(text), emptyList())
    }

    val byLower = words.associateBy { it.en.lowercase() }
    val pattern = buildWordPattern(words) ?: return LineText(AnnotatedString(text), emptyList())
    val spans = mutableListOf<WordSpan>()

    val annotated = buildAnnotatedString {
        append(text)
        pattern.findAll(text).forEach { match ->
            val base = match.groupValues.getOrNull(1)?.lowercase() ?: return@forEach
            val word = byLower[base] ?: return@forEach
            val start = match.range.first
            val end = match.range.last + 1
            addStyle(SpanStyle(color = linkColor, fontWeight = FontWeight.SemiBold), start, end)
            spans += WordSpan(start, end, word)
        }
    }
    return LineText(annotated, spans)
}

private fun buildWordPattern(words: List<Word>): Regex? {
    val escaped = words
        .map { it.en.trim() }
        .filter { it.isNotEmpty() }
        .sortedByDescending { it.length }
        .map { Regex.escape(it) }
    if (escaped.isEmpty()) return null
    return Regex(
        "(?<![A-Za-z])(" + escaped.joinToString("|") + ")(s|es|ed|ing|d)?(?![A-Za-z])",
        RegexOption.IGNORE_CASE,
    )
}
