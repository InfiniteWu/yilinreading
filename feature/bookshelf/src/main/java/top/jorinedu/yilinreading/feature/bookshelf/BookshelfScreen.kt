package top.jorinedu.yilinreading.feature.bookshelf

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.jorinedu.yilinreading.core.data.DownloadState
import top.jorinedu.yilinreading.core.data.ManifestState
import top.jorinedu.yilinreading.core.designsystem.InfoCard
import top.jorinedu.yilinreading.core.designsystem.YilinDimens
import top.jorinedu.yilinreading.core.model.Book

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookshelfScreen(
    state: ManifestState,
    downloadStates: Map<String, DownloadState>,
    openBook: String?,
    onBookClick: (Book) -> Unit,
    onOpenBook: (String) -> Unit,
    onOpenBookHandled: () -> Unit,
    onRefresh: () -> Unit,
    loggedIn: Boolean,
    onAccount: () -> Unit,
) {
    LaunchedEffect(openBook) {
        if (openBook != null) {
            onOpenBook(openBook)
            onOpenBookHandled()
        }
    }

    Scaffold(
        topBar = {
            // 启动首屏：品牌渐变 + 极淡斜纹，文字统一用 onPrimary 保证对比度。
            val headerBrush = brandHeaderBrush()
            val stripeColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.06f)
            val actionColors = ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
            TopAppBar(
                title = {
                    Text(
                        text = "选书",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                },
                actions = {
                    TextButton(
                        onClick = onAccount,
                        colors = actionColors,
                        modifier = Modifier.semantics {
                            contentDescription = if (loggedIn) "退出登录" else "登录"
                        },
                    ) { Text(if (loggedIn) "退出" else "登录") }
                    TextButton(
                        onClick = onRefresh,
                        colors = actionColors,
                        modifier = Modifier.semantics { contentDescription = "刷新书单" },
                    ) { Text("刷新") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                modifier = Modifier
                    .background(headerBrush)
                    .drawBehind { drawBrandStripes(stripeColor) },
            )
        },
    ) { padding ->
        when (state) {
            ManifestState.Loading -> Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            is ManifestState.Ready -> Column(Modifier.fillMaxSize().padding(padding)) {
                state.error?.let { message ->
                    // 有缓存时只提示「离线」，不把 DNS/网络异常原文抛给用户。
                    val offline = state.books.isNotEmpty()
                    Text(
                        text = if (offline) "离线：未能刷新书单，正在使用本地缓存" else "书单加载失败：$message",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (offline) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (offline) MaterialTheme.colorScheme.surfaceVariant
                                else MaterialTheme.colorScheme.errorContainer,
                            )
                            .padding(horizontal = YilinDimens.PagePadding, vertical = 8.dp),
                    )
                }
                if (state.books.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("暂无书籍")
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(
                            start = YilinDimens.PagePadding,
                            end = YilinDimens.PagePadding,
                            top = YilinDimens.PagePadding,
                            bottom = 8.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(YilinDimens.CardGap),
                        verticalArrangement = Arrangement.spacedBy(YilinDimens.CardGap),
                        modifier = Modifier.weight(1f),
                    ) {
                        items(state.books, key = { it.id }) { book ->
                            BookCard(
                                book = book,
                                downloadState = downloadStates[book.id] ?: DownloadState.Idle,
                                onClick = { onBookClick(book) },
                            )
                        }
                    }
                }
                PoweredByJorinFooter()
            }
        }
    }
}

@Composable
private fun BookCard(book: Book, downloadState: DownloadState, onClick: () -> Unit) {
    InfoCard(onClick = onClick, borderColor = cardBorderColor(downloadState)) {
        // 身份信息成组，状态推到卡片底部（亲近原则）。
        Text(
            text = book.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${book.grade} 年级 · ${book.volume} 册",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (book.edition.isNotBlank()) {
            Text(
                text = book.edition,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = statusText(book, downloadState),
            style = MaterialTheme.typography.labelSmall,
            color = statusColor(downloadState),
        )
        if (downloadState is DownloadState.Downloading && downloadState.total > 0) {
            LinearProgressIndicator(
                progress = { downloadState.done.toFloat() / downloadState.total },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun statusColor(state: DownloadState): Color = when (state) {
    is DownloadState.Failed -> MaterialTheme.colorScheme.error
    DownloadState.Ready -> MaterialTheme.colorScheme.primary
    DownloadState.Checking -> MaterialTheme.colorScheme.secondary
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** 按下载状态给卡片描边：绿=可进入、灰=需下载、橙=进行中、红=失败。 */
@Composable
private fun cardBorderColor(state: DownloadState): Color = when (state) {
    DownloadState.Ready -> MaterialTheme.colorScheme.primary
    DownloadState.Checking, is DownloadState.Downloading -> MaterialTheme.colorScheme.secondary
    is DownloadState.Failed -> MaterialTheme.colorScheme.error
    DownloadState.Idle -> MaterialTheme.colorScheme.outline
}

/** 品牌渐变：以当前主题主色为基准向深/浅各偏移一点，深色主题自动适配。 */
@Composable
private fun brandHeaderBrush(): Brush {
    val base = MaterialTheme.colorScheme.primary
    return Brush.horizontalGradient(
        listOf(
            base.blend(Color.Black, 0.12f),
            base,
            base.blend(Color.White, 0.10f),
        ),
    )
}

private fun Color.blend(other: Color, ratio: Float): Color = Color(
    red = red * (1f - ratio) + other.red * ratio,
    green = green * (1f - ratio) + other.green * ratio,
    blue = blue * (1f - ratio) + other.blue * ratio,
    alpha = alpha,
)

/** 极淡斜纹，叠在品牌渐变之上，不影响文字对比度。 */
private fun DrawScope.drawBrandStripes(color: Color) {
    val step = 32.dp.toPx()
    val strokeWidth = 10.dp.toPx()
    var x = -size.height
    while (x < size.width + size.height) {
        drawLine(
            color = color,
            start = Offset(x, 0f),
            end = Offset(x + size.height, size.height),
            strokeWidth = strokeWidth,
        )
        x += step
    }
}

@Composable
private fun PoweredByJorinFooter() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Powered by ",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
        )
        Text(
            text = "JorinEducation",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
        )
    }
}

private fun statusText(book: Book, state: DownloadState): String = when (state) {
    DownloadState.Idle -> "点按下载 · ${formatBytes(book.audioBytes)}"
    DownloadState.Checking -> "准备中…"
    is DownloadState.Downloading -> {
        val percent = if (state.bytesTotal > 0) state.bytesDone * 100 / state.bytesTotal else 0
        "下载中 ${state.done}/${state.total} · $percent%"
    }
    DownloadState.Ready -> "已下载 ✓ 点按进入"
    is DownloadState.Failed -> "下载失败：${state.message}（点按重试）"
}

private fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "音频未就绪"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format("%.1f MB", bytes / 1024.0 / 1024.0)
}
