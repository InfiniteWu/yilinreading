package top.jorinedu.yilinreading.core.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import top.jorinedu.yilinreading.core.common.AppDispatchers
import top.jorinedu.yilinreading.core.common.AppJson
import top.jorinedu.yilinreading.core.model.AudioManifest
import top.jorinedu.yilinreading.core.model.Book
import top.jorinedu.yilinreading.core.network.ContentApi

sealed interface DownloadState {
    data object Idle : DownloadState
    data object Checking : DownloadState

    data class Downloading(
        val done: Int,
        val total: Int,
        val bytesDone: Long,
        val bytesTotal: Long,
    ) : DownloadState

    data object Ready : DownloadState
    data class Failed(val message: String) : DownloadState
}

/** 让 WorkManager 的 Worker 能从 Application 拿到依赖（避免自定义 WorkerFactory）。 */
interface DownloadDependencies {
    val bookAudioManager: BookAudioManager
}

/**
 * 按 audio-manifest.json 逐文件下载音频到 filesDir，下载完成写 `.ready` 标记。
 *
 * - 已存在且大小一致的文件直接跳过（断点续传的简化版：按文件粒度续传）
 * - 每个文件校验 sha256，不一致就失败重试
 * - 下载完成写标记，标记里存 audioBytes，书更新后体积变化会触发重新下载
 */
class BookAudioManager(
    context: Context,
    private val api: ContentApi,
    private val dispatchers: AppDispatchers,
) {
    private val appContext = context.applicationContext
    private val _states = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val states: StateFlow<Map<String, DownloadState>> = _states.asStateFlow()

    fun state(bookId: String): DownloadState = _states.value[bookId] ?: DownloadState.Idle

    fun update(bookId: String, state: DownloadState) {
        _states.value = _states.value + (bookId to state)
    }

    fun audioDir(bookId: String): File = File(appContext.filesDir, "books/$bookId/audio")

    fun localFile(bookId: String, path: String): File = File(audioDir(bookId), path)

    private fun markerFile(bookId: String): File = File(appContext.filesDir, "books/$bookId/.ready")

    private fun workName(bookId: String): String = "download-$bookId"

    /** 只读标记判断是否已就绪，不做全量哈希（避免每次进页面都扫 1372 个文件）。 */
    suspend fun checkReady(book: Book): Boolean = withContext(dispatchers.io) {
        runCatching {
            val marker = markerFile(book.id)
            marker.exists() && marker.readText().trim() == book.audioBytes.toString()
        }.getOrDefault(false)
    }

    /**
     * 根据本地 `.ready` 标记判定一批书的下载状态；只读磁盘，不走网络。
     *
     * 正在下载的书会被跳过，以免覆盖 WorkManager 正在推进的进度与自动进入逻辑。
     * 判定结果无论真假都会写回（见 [DownloadStateResolver.detected]），不会留下 Checking 悬空态。
     */
    suspend fun detect(books: List<Book>): Map<String, DownloadState> =
        withContext(dispatchers.io) {
            books
                .filter { DownloadStateResolver.needsDetect(state(it.id)) }
                .associate { it.id to DownloadStateResolver.detected(checkReady(it)) }
        }

    fun enqueue(book: Book) {
        val request = OneTimeWorkRequestBuilder<BookDownloadWorker>()
            .setInputData(workDataOf(KEY_BOOK to AppJson.encodeToString(Book.serializer(), book)))
            .addTag(workName(book.id))
            .build()
        WorkManager.getInstance(appContext)
            .enqueueUniqueWork(workName(book.id), ExistingWorkPolicy.KEEP, request)
    }

    suspend fun download(book: Book): Boolean = withContext(dispatchers.io) {
        update(book.id, DownloadState.Checking)
        runCatching {
            val (manifest, manifestFromCache) = fetchManifest(book)
            // 音频格式/体积变化（如转码 m4a -> 复用网页版 mp3）时清掉旧文件，
            // 避免新旧两份音频同时占用空间。marker 不存在时不清理，以保留断点续传进度。
            val marker = markerFile(book.id)
            if (marker.exists() && marker.readText().trim() != book.audioBytes.toString()) {
                audioDir(book.id).deleteRecursively()
                marker.delete()
            }
            val total = manifest.files.size
            val totalBytes = manifest.files.sumOf { it.size }
            val done = AtomicInteger(0)
            val bytes = AtomicLong(0L)
            update(book.id, DownloadState.Downloading(done = 0, total = total, bytesDone = 0, bytesTotal = totalBytes))

            // 单文件 20 KB 左右，串行会被 TTFB 拖死；限制 8 并发足够喂满家校带宽。
            val semaphore = Semaphore(DOWNLOAD_CONCURRENCY)
            manifest.files.map { file ->
                async {
                    semaphore.withPermit { ensureFile(book, file, verifyExisting = !manifestFromCache) }
                    val finished = done.incrementAndGet()
                    val finishedBytes = bytes.addAndGet(file.size)
                    update(
                        book.id,
                        DownloadState.Downloading(
                            done = finished,
                            total = total,
                            bytesDone = finishedBytes,
                            bytesTotal = totalBytes,
                        ),
                    )
                }
            }.awaitAll()

            markerFile(book.id).apply {
                parentFile?.mkdirs()
                writeText(book.audioBytes.toString())
            }
            update(book.id, DownloadState.Ready)
            true
        }.getOrElse { error ->
            update(book.id, DownloadState.Failed(error.message ?: "下载失败"))
            false
        }
    }

    /** 释放空间：删掉某本书的音频与标记。 */
    suspend fun remove(bookId: String) = withContext(dispatchers.io) {
        audioDir(bookId).deleteRecursively()
        markerFile(bookId).delete()
        update(bookId, DownloadState.Idle)
    }

    /** 清单缓存与 contentVersion、audioBytes 绑定：书单更新后自动重新拉取清单。 */
    private fun manifestFile(book: Book): File = File(
        appContext.filesDir,
        "books/${book.id}/audio-manifest-v${book.contentVersion}-${book.audioBytes}.json",
    )

    /** 返回（清单, 是否来自本地缓存）。 */
    private suspend fun fetchManifest(book: Book): Pair<AudioManifest, Boolean> {
        val file = manifestFile(book)
        if (file.exists()) {
            val cached = runCatching {
                AppJson.decodeFromString<AudioManifest>(file.readText())
            }.getOrNull()
            if (cached != null) return cached to true
        }
        val root = book.audioBase.substringBefore("/books/")
        val text = api.getText("$root/${book.audioManifest}")
        val manifest = AppJson.decodeFromString<AudioManifest>(text)
        file.parentFile?.mkdirs()
        file.writeText(text)
        return manifest to false
    }

    private fun sha256(data: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }

    private suspend fun ensureFile(
        book: Book,
        file: top.jorinedu.yilinreading.core.model.AudioFile,
        verifyExisting: Boolean,
    ) {
        val target = localFile(book.id, file.path)
        if (target.exists() && target.length() == file.size) {
            // 平时按大小快速跳过；清单刚从网络刷新时复核一次 SHA-256，防止大小相同但内容损坏/过旧。
            if (!verifyExisting) return
            val existing = runCatching { target.readBytes() }.getOrNull()
            if (existing != null && sha256(existing).equals(file.sha256, ignoreCase = true)) return
        }
        // 新书复用网页版 mp3：网页版 URL 带 ?v=16k，App 也要带，
        // 否则会命中边缘缓存里的旧（未压缩）对象，导致 sha256/大小校验失败。
        val version = book.audioVersion?.takeIf { it.isNotBlank() }?.let { "?v=$it" } ?: ""
        val data = api.getBytes(book.audioBase + file.path + version)
        require(data.size.toLong() == file.size) { "文件大小不符：${file.path}" }
        require(sha256(data).equals(file.sha256, ignoreCase = true)) { "校验和不符：${file.path}" }
        target.parentFile?.mkdirs()
        val tmp = File(target.absolutePath + ".part")
        tmp.writeBytes(data)
        if (!tmp.renameTo(target)) {
            target.writeBytes(data)
            tmp.delete()
        }
    }

    companion object {
        const val KEY_BOOK = "book"
        const val DOWNLOAD_CONCURRENCY = 8
    }
}

class BookDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val dependencies = applicationContext as? DownloadDependencies ?: return Result.failure()
        val bookJson = inputData.getString(BookAudioManager.KEY_BOOK) ?: return Result.failure()
        val book = runCatching { AppJson.decodeFromString<Book>(bookJson) }.getOrNull()
            ?: return Result.failure()
        return if (dependencies.bookAudioManager.download(book)) Result.success() else Result.retry()
    }
}
