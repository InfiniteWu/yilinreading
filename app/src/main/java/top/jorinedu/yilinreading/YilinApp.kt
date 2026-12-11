package top.jorinedu.yilinreading

import android.app.Application
import android.content.Context
import top.jorinedu.yilinreading.core.common.AppDispatchers
import top.jorinedu.yilinreading.core.common.DefaultAppDispatchers
import top.jorinedu.yilinreading.core.data.BookAudioManager
import top.jorinedu.yilinreading.core.data.BookContentRepository
import top.jorinedu.yilinreading.core.data.DownloadDependencies
import top.jorinedu.yilinreading.core.data.ManifestRepository
import top.jorinedu.yilinreading.core.data.SettingsRepository
import top.jorinedu.yilinreading.core.network.ContentApi
import top.jorinedu.yilinreading.core.network.createContentHttpClient
import top.jorinedu.yilinreading.media.AudioPlayerController
import top.jorinedu.yilinreading.media.VoiceRecorder
import top.jorinedu.yilinreading.core.data.AuthRepository
import top.jorinedu.yilinreading.core.network.AuthApi
import top.jorinedu.yilinreading.core.network.ScoreApi
import top.jorinedu.yilinreading.feature.shadowing.ShadowingController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 手动依赖注入：项目只有十来个 ViewModel，用容器 + ViewModelProvider.Factory 就够，
 * 不需要注解处理器（也避开了 KSP 与 Kotlin 2.5 的版本对齐问题）。
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val httpClient = createContentHttpClient()

    val dispatchers: AppDispatchers = DefaultAppDispatchers
    val contentApi: ContentApi = ContentApi(httpClient)
    val manifestRepository = ManifestRepository(appContext, contentApi, dispatchers)
    val contentRepository = BookContentRepository(appContext, contentApi, dispatchers)
    val settingsRepository = SettingsRepository(appContext)
    val bookAudioManager = BookAudioManager(appContext, contentApi, dispatchers)

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val audioPlayer = AudioPlayerController(appContext, appScope)

    val authRepository = AuthRepository(appContext)
    val authApi = AuthApi(httpClient)
    private val scoreApi = ScoreApi(httpClient)
    private val voiceRecorder = VoiceRecorder(appContext, appScope)
    val shadowingController = ShadowingController(
        context = appContext,
        recorder = voiceRecorder,
        player = audioPlayer,
        scoreApi = scoreApi,
        authRepository = authRepository,
        scope = appScope,
    )
}

class YilinApp : Application(), DownloadDependencies {
    lateinit var container: AppContainer
        private set

    override val bookAudioManager: BookAudioManager
        get() = container.bookAudioManager

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
