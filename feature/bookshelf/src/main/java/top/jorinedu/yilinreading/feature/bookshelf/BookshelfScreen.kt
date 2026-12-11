package top.jorinedu.yilinreading.feature.bookshelf

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.jorinedu.yilinreading.core.data.DownloadState
import top.jorinedu.yilinreading.core.data.ManifestState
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
            TopAppBar(
                title = { Text("选书") },
                actions = {
                    TextButton(
                        onClick = onAccount,
                        modifier = Modifier.semantics {
                            contentDescription = if (loggedIn) "退出登录" else "登录"
                        },
                    ) { Text(if (loggedIn) "退出" else "登录") }
                    TextButton(
                        onClick = onRefresh,
                        modifier = Modifier.semantics { contentDescription = "刷新书单" },
                    ) { Text("刷新") }
                },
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
                                else MaterialTheme.colorScheme.errorContainer
                            )
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                if (state.books.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("暂无书籍")
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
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
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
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
            Text(
                text = statusText(book, downloadState),
                style = MaterialTheme.typography.labelSmall,
                color = when (downloadState) {
                    is DownloadState.Failed -> MaterialTheme.colorScheme.error
                    DownloadState.Ready -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.primary
                },
            )
            if (downloadState is DownloadState.Downloading && downloadState.total > 0) {
                LinearProgressIndicator(
                    progress = { downloadState.done.toFloat() / downloadState.total },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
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
