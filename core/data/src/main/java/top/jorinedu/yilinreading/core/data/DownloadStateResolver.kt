package top.jorinedu.yilinreading.core.data

/**
 * 书单初始化/刷新时判定本地下载状态的纯逻辑。
 *
 * 配合 [BookAudioManager.detect] 使用：调用方先把待判定的书置为 [DownloadState.Checking]
 * （同协程内无挂起点，UI 首帧即可渲染出中间态，不会误显示「点按下载」），
 * 再根据本地标记写回终态。判定只读磁盘，不依赖网络。
 */
object DownloadStateResolver {
    /**
     * 是否需要对这本书重新判定。
     *
     * 正在下载的书必须跳过：否则会把 WorkManager 正在推进的 [DownloadState.Downloading]
     * 覆盖成 Checking/Idle，导致进度条消失、点击后无法自动进入。
     */
    fun needsDetect(current: DownloadState): Boolean = current !is DownloadState.Downloading

    /**
     * 本地判定结果对应的终态。
     *
     * 无论 ready 真假都必须写回，否则书会永久卡在 [DownloadState.Checking]（「准备中…」）。
     */
    fun detected(ready: Boolean): DownloadState =
        if (ready) DownloadState.Ready else DownloadState.Idle
}
