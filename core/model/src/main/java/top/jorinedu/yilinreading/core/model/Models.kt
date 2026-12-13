package top.jorinedu.yilinreading.core.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/** 书单里的一本书。字段与 content/manifest.json 对应。 */
@Immutable
@Serializable
data class Book(
    val id: String,
    val grade: String = "",
    val volume: String = "",
    val title: String = "",
    val edition: String = "",
    val contentPath: String = "",
    val phonemesPath: String = "",
    val audioManifest: String = "",
    val audioBase: String = "",
    /** 音频 URL 的版本查询参数；新书复用网页版 mp3 时需带 v=16k 绕过旧边缘缓存。 */
    val audioVersion: String? = null,
    val contentVersion: Int = 1,
    val audioBytes: Long = 0,
    val cover: String? = null,
)

@Immutable
@Serializable
data class BookManifest(
    val version: Int = 1,
    val books: List<Book> = emptyList(),
)

@Immutable
@Serializable
data class Section(
    val id: String,
    val name: String,
    val en: String = "",
)

@Immutable
@Serializable
data class Note(
    val en: String = "",
    val cn: String = "",
)

@Immutable
@Serializable
data class Line(
    val en: String,
    val cn: String = "",
    val role: String = "",
    val audio: String = "",
    val start: Double = 0.0,
    val end: Double = 0.0,
)

@Immutable
@Serializable
data class Word(
    val en: String,
    val pos: String = "",
    val cn: String = "",
    val phonetic: String = "",
    val example: String = "",
    val audio: String = "",
    val exampleAudio: String = "",
)

@Immutable
@Serializable
data class Part(
    val id: String,
    val section: String,
    val key: String = "",
    val title: String = "",
    val note: Note = Note(),
    val duration: Double = 0.0,
    val lines: List<Line> = emptyList(),
)

/**
 * 单元。故意不叫 `Unit`：会遮蔽 `kotlin.Unit`，导致同包内所有返回 Unit 的函数出问题。
 */
@Immutable
@Serializable
data class BookUnit(
    val no: Int,
    val title: String = "",
    val titleCn: String = "",
    val words: List<Word> = emptyList(),
    val parts: List<Part> = emptyList(),
)

@Immutable
@Serializable
data class BookContent(
    val version: Int = 1,
    val bookId: String,
    val sections: List<Section> = emptyList(),
    val units: List<BookUnit> = emptyList(),
)

@Immutable
@Serializable
data class AudioFile(
    val path: String,
    val size: Long,
    val sha256: String,
)

@Immutable
@Serializable
data class AudioManifest(
    val version: Int = 1,
    val bookId: String,
    val files: List<AudioFile> = emptyList(),
)
