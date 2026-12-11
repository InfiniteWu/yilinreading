package top.jorinedu.yilinreading.core.model

import androidx.compose.runtime.Immutable

@Immutable
data class ScorePhoneme(
    val text: String = "",
    val score: Double? = null,
    val stress: Int? = null,
)

@Immutable
data class ScoreWord(
    val text: String,
    val score: Double? = null,
    val prominence: Int? = null,
    val linked: Boolean? = null,
    val linkable: Boolean? = null,
    val phonemes: List<ScorePhoneme> = emptyList(),
)

@Immutable
data class ScoreResult(
    val total: Double,
    val accuracy: Double? = null,
    val fluency: Double? = null,
    val integrity: Double? = null,
    val rhythm: Double? = null,
    val speed: Double? = null,
    val words: List<ScoreWord> = emptyList(),
    val liaison: List<String> = emptyList(),
    val plosion: List<String> = emptyList(),
    val advice: String = "",
)
