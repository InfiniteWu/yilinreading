package top.jorinedu.yilinreading.feature.study

/** 与网页版一致的四种遮挡模式。 */
val MASK_NAMES = listOf("对照", "遮中文", "遮英文", "首字母")

/**
 * 首字母遮挡：每个单词保留首字母，其余字符用下划线替换，长度保持一致。
 * 与 index.html 的 maskFirst 行为一致（连字符/撇号也算词内字符）。
 */
fun maskFirstLetters(text: String): String =
    Regex("[A-Za-z\\u00C0-\\u024F][A-Za-z\\u00C0-\\u024F'’-]*").replace(text) { match ->
        val word = match.value
        word.first() + "_".repeat((word.length - 1).coerceAtLeast(0))
    }

/** 遮英文：每个单词换成等长的圆点占位，保持长度提示又不泄露拼写。 */
fun maskHideEnglish(text: String): String =
    Regex("[A-Za-z\u00C0-\u024F][A-Za-z\u00C0-\u024F'’-]*").replace(text) { match ->
        "\u00B7".repeat(match.value.length)
    }

/** 按遮挡模式处理英文（mode 2 由 [maskHideEnglish] 处理）。 */
fun maskEnglish(text: String, maskMode: Int): String = when (maskMode) {
    2 -> maskHideEnglish(text)
    3 -> maskFirstLetters(text)
    else -> text
}

/** 英文/中文各自的三档字号（sp）。 */
fun englishFontSize(fontScale: Int): Int = when (fontScale) {
    1 -> 20
    2 -> 23
    else -> 18
}

fun chineseFontSize(fontScale: Int): Int = when (fontScale) {
    1 -> 16
    2 -> 18
    else -> 14
}
