package top.jorinedu.yilinreading.media

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlayerState(
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
)

/**
 * 单例 ExoPlayer 播放本地 m4a。
 *
 * 只提供「播一句」和「播一句并等待结束」两种能力：连续播放、句间停顿、循环
 * 都由 ViewModel 的播放循环控制（这样句与句之间可以插入 0.5 s 静音）。
 */
class AudioPlayerController(
    context: Context,
    scope: CoroutineScope,
) {
    private val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext).build()
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var completion: CompletableDeferred<Unit>? = null
    private var ticker: Job? = null

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    completion?.complete(Unit)
                    completion = null
                }
                _state.update {
                    it.copy(
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                        durationMs = player.duration.coerceAtLeast(0L),
                    )
                }
            }
        })

        ticker = scope.launch {
            while (true) {
                _state.update {
                    it.copy(
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                        durationMs = player.duration.coerceAtLeast(0L),
                    )
                }
                delay(200)
            }
        }
    }

    /** 播放一个音频，不等结束（用于「播完就停」的单句播放）。 */
    fun playOne(uri: Uri) {
        finishPending()
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.play()
    }

    /** 播放一个音频并挂起，直到播完（或被下一次播放请求打断）。 */
    suspend fun playAndWait(uri: Uri) {
        finishPending()
        val deferred = CompletableDeferred<Unit>()
        completion = deferred
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.play()
        deferred.await()
    }

    fun pause() = player.pause()

    fun play() = player.play()

    fun stop() {
        finishPending()
        player.pause()
        player.clearMediaItems()
    }

    fun seekTo(positionMs: Long) = player.seekTo(positionMs.coerceAtLeast(0L))

    private fun finishPending() {
        completion?.complete(Unit)
        completion = null
    }
}
