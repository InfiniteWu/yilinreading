package top.jorinedu.yilinreading.feature.shadowing

import kotlin.math.roundToInt
import top.jorinedu.yilinreading.core.model.ScoreResult

private val OPENERS = mapOf(
    "high" to listOf("发音很稳，继续保持！", "读得很清晰，状态不错！"),
    "good" to listOf("整体不错，再打磨一下细节就更好了。", "已经有模有样了，再稳一点就更好了。"),
    "mid" to listOf("大部分都读对了，再稳一点会更好。", "方向对了，把细节补上就好。"),
    "low" to listOf("别着急，慢慢来，先把句子读顺。", "多听两遍，跟着节奏读会轻松很多。"),
)

private val DIM_TIPS = mapOf(
    "accuracy" to "发音得分偏低，建议对照原音逐词模仿。",
    "fluency" to "流利度偏低，试着把句子连贯地读完。",
    "integrity" to "完整度偏低，注意别漏词，跟着原音把每个词读全。",
    "rhythm" to "节奏偏平，试着把重音放在实词上，虚词轻读。",
)

/** 与网页版一致：只讲分数能支撑的事。 */
fun adviceText(result: ScoreResult): String {
    val total = result.total.roundToInt()
    val band = when {
        total >= 90 -> "high"
        total >= 80 -> "good"
        total >= 60 -> "mid"
        else -> "low"
    }
    val pool = OPENERS.getValue(band)
    val parts = mutableListOf(pool[result.words.size % pool.size])

    val dims = listOfNotNull(
        result.accuracy?.let { "accuracy" to it },
        result.fluency?.let { "fluency" to it },
        result.integrity?.let { "integrity" to it },
        result.rhythm?.let { "rhythm" to it },
    )
    val weakest = dims.minByOrNull { it.second }
    val tip = weakest?.takeIf { it.second < 80 }?.let { DIM_TIPS[it.first] }

    if (tip != null) {
        parts += tip
    } else if (band == "high") {
        parts += "可以挑战下一句了。"
        return parts.joinToString("")
    }
    parts += "多跟读两三次会更稳。"
    return parts.joinToString("")
}
