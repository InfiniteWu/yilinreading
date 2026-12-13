package top.jorinedu.yilinreading.feature.shadowing

/**
 * 音素按词分组，对齐网页版 `renderPhonemeGroups`：
 * 音素数组里的 `"|"` 是词边界，仅用于面板分组展示，本身不是音素。
 * 连续分隔符、空组会被忽略。
 */
object PhonemeGroups {
    fun split(phonemes: List<String>): List<List<String>> {
        val groups = mutableListOf<List<String>>()
        var current = mutableListOf<String>()
        for (phoneme in phonemes) {
            when {
                phoneme == "|" -> {
                    if (current.isNotEmpty()) {
                        groups += current
                        current = mutableListOf()
                    }
                }
                phoneme.isNotBlank() -> current += phoneme
            }
        }
        if (current.isNotEmpty()) groups += current
        return groups
    }
}
