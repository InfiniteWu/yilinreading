package top.jorinedu.yilinreading.core.data

import org.junit.Assert.assertEquals
import org.junit.Test
import top.jorinedu.yilinreading.core.common.AppJson
import top.jorinedu.yilinreading.core.model.BookManifest

class ManifestParseTest {

    private val json = """
        {
          "version": 1,
          "books": [
            {"id":"7a","grade":"7","volume":"A","title":"七年级上册","contentVersion":2,
             "contentPath":"books/7a/content.json","audioBase":"https://example.test/books/7a/audio/",
             "audioManifest":"books/7a/audio-manifest.json","phonemesPath":"books/7a/phonemes.json","audioBytes":100},
            {"id":"7b","grade":"7","volume":"B","title":"七年级下册","contentVersion":2,
             "contentPath":"books/7b/content.json","audioBase":"https://example.test/books/7b/audio/",
             "audioManifest":"books/7b/audio-manifest.json","phonemesPath":"books/7b/phonemes.json","audioBytes":200}
          ]
        }
    """.trimIndent()

    @Test
    fun `书单支持多本书且路径独立`() {
        val manifest = AppJson.decodeFromString<BookManifest>(json)
        assertEquals(2, manifest.books.size)
        assertEquals(listOf("7a", "7b"), manifest.books.map { it.id })
        assertEquals("https://example.test/books/7b/audio/", manifest.books[1].audioBase)
        assertEquals(200L, manifest.books[1].audioBytes)
    }

    @Test
    fun `未知字段不会破坏解析`() {
        val withExtras = json.replaceFirst("\"version\": 1", "\"version\": 1, \"generatedAt\": \"2026-12-11\"")
        val manifest = AppJson.decodeFromString<BookManifest>(withExtras)
        assertEquals(2, manifest.books.size)
    }
}
