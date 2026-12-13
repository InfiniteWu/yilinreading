package top.jorinedu.yilinreading.feature.shadowing

import org.junit.Assert.assertEquals
import org.junit.Test

class PhonemeGroupsTest {

    @Test
    fun `按词边界分组`() {
        assertEquals(
            listOf(listOf("g", "ʊ", "d"), listOf("m", "ɔː", "n")),
            PhonemeGroups.split(listOf("g", "ʊ", "d", "|", "m", "ɔː", "n")),
        )
    }

    @Test
    fun `tr dr ts dz 连缀保留为单元素`() {
        assertEquals(
            listOf(listOf("tr", "iː"), listOf("ts", "ɑː")),
            PhonemeGroups.split(listOf("tr", "iː", "|", "ts", "ɑː")),
        )
    }

    @Test
    fun `连续与首尾分隔符不产生空词`() {
        assertEquals(
            listOf(listOf("a"), listOf("b")),
            PhonemeGroups.split(listOf("|", "a", "|", "|", "b", "|")),
        )
    }

    @Test
    fun `空输入返回空分组`() {
        assertEquals(emptyList<List<String>>(), PhonemeGroups.split(emptyList()))
    }
}
