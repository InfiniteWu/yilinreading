package top.jorinedu.yilinreading.core.data

import android.content.Context
import java.io.File
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import top.jorinedu.yilinreading.core.common.AppDispatchers
import top.jorinedu.yilinreading.core.common.AppJson
import top.jorinedu.yilinreading.core.model.Book
import top.jorinedu.yilinreading.core.model.BookContent
import top.jorinedu.yilinreading.core.model.BookManifest
import top.jorinedu.yilinreading.core.network.ContentApi

/** 内容站根地址（R2 自定义域名）。学生端只读，不走 Worker 鉴权。 */
object ContentConfig {
    const val AUDIO_ROOT = "https://reading-audio.jorinedu.top"
    const val MANIFEST_URL = "$AUDIO_ROOT/books/manifest.json"
}

sealed interface ManifestState {
    data object Loading : ManifestState

    data class Ready(
        val books: List<Book>,
        val fromRemote: Boolean = false,
        val error: String? = null,
    ) : ManifestState
}

/**
 * 书单：内置 assets 兜底 → 本地缓存 → R2 远端刷新。
 *
 * 远端失败不影响使用（离线也能看到内置书单），只把 error 交给 UI 展示。
 */
class ManifestRepository(
    private val context: Context,
    private val api: ContentApi,
    private val dispatchers: AppDispatchers,
) {
    private val cacheFile: File = File(context.filesDir, "manifest.json")
    private val _state = MutableStateFlow<ManifestState>(ManifestState.Loading)
    val state: StateFlow<ManifestState> = _state.asStateFlow()

    suspend fun load() = withContext(dispatchers.io) {
        val bundled = parseManifest(openBundled())
        val cached = parseManifest(cacheFile.takeIf { it.exists() }?.readText())
        val initial = cached ?: bundled
        _state.value = if (initial == null) {
            ManifestState.Ready(emptyList(), error = "书单解析失败")
        } else {
            ManifestState.Ready(initial.books, fromRemote = cached != null)
        }
    }

    /** 拉远端书单；失败时保留当前内容并记录错误。返回是否成功。 */
    suspend fun refresh(): Boolean = withContext(dispatchers.io) {
        runCatching {
            val text = api.getText(ContentConfig.MANIFEST_URL)
            val manifest = parseManifest(text) ?: error("远端书单解析失败")
            require(manifest.books.isNotEmpty()) { "远端书单为空" }
            cacheFile.writeText(text)
            _state.value = ManifestState.Ready(manifest.books, fromRemote = true)
            true
        }.getOrElse { error ->
            val current = _state.value
            if (current is ManifestState.Ready) {
                _state.value = current.copy(fromRemote = false, error = error.message ?: "刷新失败")
            }
            false
        }
    }

    private fun parseManifest(text: String?): BookManifest? = runCatching {
        text?.let { AppJson.decodeFromString<BookManifest>(it) }
    }.getOrNull()

    private fun openBundled(): String? = runCatching {
        context.assets.open("manifest.json").bufferedReader().use { it.readText() }
    }.getOrNull()
}

/** 课文内容缓存：首次进入某本书时从 R2 下载，之后读本地；按 contentVersion 失效。 */
class BookContentRepository(
    private val context: Context,
    private val api: ContentApi,
    private val dispatchers: AppDispatchers,
) {
    private val contentMemory = mutableMapOf<String, BookContent>()
    private val phonemeMemory = mutableMapOf<String, Map<String, List<String>>>()

    private fun versionKey(book: Book): String = "${book.id}:${book.contentVersion}"

    private fun versionedFile(book: Book, name: String): File =
        File(bookDir(book.id), "${name}_v${book.contentVersion}.json")

    /** 旧版本 App 的缓存文件没有版本后缀；首次读取时迁移为当前版本文件，离线可直接复用。 */
    private fun resolveCacheFile(book: Book, name: String): File {
        val target = versionedFile(book, name)
        if (!target.exists()) {
            val legacy = File(bookDir(book.id), "$name.json")
            if (legacy.exists()) runCatching { legacy.renameTo(target) }
        }
        return target
    }

    suspend fun content(book: Book): Result<BookContent> = withContext(dispatchers.io) {
        val key = versionKey(book)
        contentMemory[key]?.let { return@withContext Result.success(it) }
        runCatching {
            val file = resolveCacheFile(book, "content")
            val text = if (file.exists()) {
                file.readText()
            } else {
                api.getText(url(book, book.contentPath)).also { body ->
                    file.parentFile?.mkdirs()
                    file.writeText(body)
                }
            }
            AppJson.decodeFromString<BookContent>(text).also { contentMemory[key] = it }
        }
    }

    suspend fun phonemes(book: Book): Map<String, List<String>> = withContext(dispatchers.io) {
        val key = versionKey(book)
        phonemeMemory[key]?.let { return@withContext it }
        val value = runCatching {
            val file = resolveCacheFile(book, "phonemes")
            val text = if (file.exists()) {
                file.readText()
            } else {
                api.getText(url(book, book.phonemesPath)).also { body ->
                    file.parentFile?.mkdirs()
                    file.writeText(body)
                }
            }
            AppJson.decodeFromString<Map<String, List<String>>>(text)
        }.getOrElse { emptyMap() }
        phonemeMemory[key] = value
        value
    }

    fun bookDir(bookId: String): File = File(context.filesDir, "books/$bookId")

    /** 音频本地路径：filesDir/books/<id>/audio/<path> */
    fun audioFile(bookId: String, relativePath: String): File =
        File(bookDir(bookId), "audio/$relativePath")

    private fun url(book: Book, path: String): String {
        val root = book.audioBase.substringBefore("/books/")
        return "$root/$path"
    }
}
