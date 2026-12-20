package top.jorinedu.yilinreading.feature.study

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.jorinedu.yilinreading.core.designsystem.YilinDimens
import top.jorinedu.yilinreading.core.model.Line
import top.jorinedu.yilinreading.core.model.Part
import top.jorinedu.yilinreading.core.model.Section
import top.jorinedu.yilinreading.core.model.Word
import top.jorinedu.yilinreading.feature.shadowing.ShadowingSheet
import top.jorinedu.yilinreading.feature.shadowing.ShadowingUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyScreen(
    state: StudyUiState,
    onBack: () -> Unit,
    onSectionSelect: (String) -> Unit,
    onPartSelect: (String) -> Unit,
    onLineClick: (Int) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onSeek: (Float) -> Unit,
    onCycleLoop: () -> Unit,
    onToggleCn: () -> Unit,
    onCycleMask: () -> Unit,
    onCycleFont: () -> Unit,
    onPlayWord: (Int) -> Unit,
    onPlayWordExample: (Word) -> Unit,
    onWordClick: (Word) -> Unit,
    onDismissWordSheet: () -> Unit,
    onToggleWordPlayAll: () -> Unit,
    onToggleDictation: () -> Unit,
    shadowingState: ShadowingUiState,
    onShadowingClick: (Int) -> Unit,
    onCloseShadowing: () -> Unit,
    onToggleShadowingRecord: () -> Unit,
    onPlayShadowingOriginal: () -> Unit,
    onPlayShadowingMine: () -> Unit,
    onCompareShadowing: () -> Unit,
    onScoreShadowing: () -> Unit,
) {
    val context = LocalContext.current
    var pendingShadowLine by remember { mutableStateOf<Int?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val index = pendingShadowLine
        pendingShadowLine = null
        if (granted && index != null) onShadowingClick(index)
    }
    val requestShadowing: (Int) -> Unit = { index ->
        val granted = context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) {
            onShadowingClick(index)
        } else {
            pendingShadowLine = index
            permissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (state.unitTitle.isBlank()) "课文" else state.unitTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (state.unitTitleCn.isNotBlank()) {
                            Text(
                                text = state.unitTitleCn,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(
                        onClick = onToggleCn,
                        modifier = Modifier.semantics {
                            contentDescription = if (state.settings.showCn) "隐藏中文译文" else "显示中文译文"
                        },
                    ) {
                        Text(if (state.settings.showCn) "中文" else "中文关")
                    }
                    TextButton(
                        onClick = onCycleMask,
                        modifier = Modifier.semantics {
                            contentDescription = "遮挡模式：" +
                                MASK_NAMES[state.settings.maskMode.coerceIn(0, 3)] + "，点按切换"
                        },
                    ) {
                        Text(MASK_NAMES[state.settings.maskMode.coerceIn(0, 3)])
                    }
                    TextButton(
                        onClick = onCycleFont,
                        modifier = Modifier.semantics {
                            contentDescription = "字号：第 ${state.settings.fontScale + 1} 档，点按切换"
                        },
                    ) { Text("A") }
                },
            )
        },
        bottomBar = {
            if (!state.isWordsTab && state.lines.isNotEmpty()) {
                PlayerBar(
                    state = state,
                    onPrev = onPrev,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onSeek = onSeek,
                    onCycleLoop = onCycleLoop,
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.error != null -> Text(
                    text = state.error,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
                else -> Column(Modifier.fillMaxSize()) {
                    SectionTabs(state.sections, state.selectedSection, onSectionSelect)
                    if (state.isWordsTab) {
                        WordsContent(state, onPlayWord, onPlayWordExample, onWordClick, onToggleWordPlayAll, onToggleDictation)
                    } else {
                        PartChips(state.parts, state.selectedPartId, onPartSelect)
                        LinesContent(state, onLineClick, onWordClick, requestShadowing)
                    }
                }
            }
        }
    }

    state.wordSheet?.let { sheetWord ->
        WordSheet(
            word = sheetWord,
            onDismiss = onDismissWordSheet,
            onPlayExample = { onPlayWordExample(sheetWord) },
        )
    }

    if (shadowingState.visible) {
        ShadowingSheet(
            state = shadowingState,
            onClose = onCloseShadowing,
            onToggleRecord = onToggleShadowingRecord,
            onPlayOriginal = onPlayShadowingOriginal,
            onPlayMine = onPlayShadowingMine,
            onCompare = onCompareShadowing,
            onScore = onScoreShadowing,
        )
    }
}

@Composable
private fun SectionTabs(sections: List<Section>, selected: String, onSelect: (String) -> Unit) {
    if (sections.isEmpty()) return
    val index = sections.indexOfFirst { it.id == selected }.coerceAtLeast(0)
    TabRow(selectedTabIndex = index) {
        sections.forEach { section ->
            Tab(
                selected = section.id == selected,
                onClick = { onSelect(section.id) },
                text = { Text(section.name) },
            )
        }
    }
}

@Composable
private fun PartChips(parts: List<Part>, selectedId: String?, onSelect: (String) -> Unit) {
    if (parts.isEmpty()) return
    LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = YilinDimens.PagePadding,
            vertical = 8.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(parts, key = { it.id }) { part ->
            FilterChip(
                selected = part.id == selectedId,
                onClick = { onSelect(part.id) },
                label = {
                    Text(
                        text = if (part.key.isNotBlank()) "${part.key} · ${part.title}" else part.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}

@Composable
private fun LinesContent(
    state: StudyUiState,
    onLineClick: (Int) -> Unit,
    onWordClick: (Word) -> Unit,
    onShadowing: (Int) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(state.currentLine, state.selectedPartId) {
        if (state.lines.isNotEmpty()) listState.animateScrollToItem(state.currentLine)
    }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        itemsIndexed(state.lines, key = { index, line -> "${state.selectedPartId}-$index-${line.audio}" }) { index, line ->
            LineRow(
                line = line,
                words = state.words,
                maskMode = state.settings.maskMode,
                showCn = state.settings.showCn,
                fontScale = state.settings.fontScale,
                highlighted = index == state.currentLine,
                onClick = { onLineClick(index) },
                onWordClick = onWordClick,
                onShadowing = { onShadowing(index) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun LineRow(
    line: Line,
    words: List<Word>,
    maskMode: Int,
    showCn: Boolean,
    fontScale: Int,
    highlighted: Boolean,
    onClick: () -> Unit,
    onWordClick: (Word) -> Unit,
    onShadowing: () -> Unit,
) {
    val english = maskEnglish(line.en, maskMode)
    val highlightBarColor = MaterialTheme.colorScheme.primary
    val englishColor = when {
        highlighted -> MaterialTheme.colorScheme.primary
        maskMode == 2 -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (highlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                else androidx.compose.ui.graphics.Color.Transparent,
            )
            // 左侧主色竖条强化当前句（对比原则），不占用布局宽度。
            .drawBehind {
                if (highlighted) {
                    drawRect(
                        color = highlightBarColor,
                        size = Size(width = 4.dp.toPx(), height = size.height),
                    )
                }
            }
            .clickable(onClick = onClick)
            .padding(horizontal = YilinDimens.PagePadding, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (line.role.isNotBlank()) {
            Text(
                text = line.role,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(56.dp).padding(top = 4.dp),
                maxLines = 2,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val linkColor = MaterialTheme.colorScheme.primary
            // 遮英文模式下不加生词高亮，否则绿色单词会把英文泄露出来。
            val highlightWords = if (maskMode == 2) emptyList() else words
            val lineText = remember(english, highlightWords, linkColor) {
                buildLineText(english, highlightWords, linkColor)
            }
            var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
            Text(
                text = lineText.annotated,
                fontSize = englishFontSize(fontScale).sp,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.SemiBold,
                color = englishColor,
                lineHeight = (englishFontSize(fontScale) + 7).sp,
                onTextLayout = { layout = it },
                modifier = Modifier.pointerInput(lineText) {
                    detectTapGestures { position ->
                        val offset = layout?.getOffsetForPosition(position) ?: return@detectTapGestures
                        val span = lineText.spans.firstOrNull { offset in it.start until it.end }
                        if (span != null) onWordClick(span.word) else onClick()
                    }
                },
            )
            if (showCn && maskMode != 1 && line.cn.isNotBlank()) {
                Text(
                    text = line.cn,
                    fontSize = chineseFontSize(fontScale).sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = (chineseFontSize(fontScale) + 7).sp,
                )
            }
        }
        // 次操作：白底 + 主色描边，高亮行上也清晰可见；文字严格居中，48dp 触摸目标。
        Box(
            modifier = Modifier
                .width(56.dp)
                .defaultMinSize(minHeight = 48.dp)
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(8.dp),
                )
                .clickable(onClick = onShadowing, role = Role.Button),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "跟读",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun WordsContent(
    state: StudyUiState,
    onPlayWord: (Int) -> Unit,
    onPlayWordExample: (Word) -> Unit,
    onWordClick: (Word) -> Unit,
    onToggleWordPlayAll: () -> Unit,
    onToggleDictation: () -> Unit,
) {
    val dictation = state.wordLoopMode == WordLoopMode.Dictation
    val listState = rememberLazyListState()
    LaunchedEffect(state.wordPlayIndex) {
        val index = state.wordPlayIndex ?: return@LaunchedEffect
        if (state.words.isNotEmpty()) listState.animateScrollToItem(index)
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(onClick = onToggleWordPlayAll) {
                Text(if (state.wordLoopMode == WordLoopMode.PlayAll) "停止播放" else "全部播放")
            }
            TextButton(onClick = onToggleDictation) {
                Text(if (dictation) "结束默写" else "默写")
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "${state.words.size} 个生词",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider()
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            itemsIndexed(state.words, key = { index, word -> "word-$index-${word.en}" }) { index, word ->
                WordRow(
                    word = word,
                    highlighted = index == state.wordPlayIndex,
                    dictation = dictation,
                    onClick = { onWordClick(word) },
                    onPlay = { onPlayWord(index) },
                    onPlayExample = { onPlayWordExample(word) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
private fun WordRow(
    word: Word,
    highlighted: Boolean,
    dictation: Boolean,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onPlayExample: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (highlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                else androidx.compose.ui.graphics.Color.Transparent,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (!dictation) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = word.en,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (word.phonetic.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = word.phonetic,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Text(
                text = listOf(word.pos, word.cn).filter { it.isNotBlank() }.joinToString(" "),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!dictation && word.example.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = word.example,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (word.exampleAudio.isNotBlank()) {
                        IconButton(
                            onClick = onPlayExample,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = "播放例句",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
        TextButton(
            onClick = onPlay,
            modifier = Modifier.semantics { contentDescription = "播放 ${word.en} 的发音" },
        ) { Text("播放") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WordSheet(word: Word, onDismiss: () -> Unit, onPlayExample: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(word.en, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = listOf(word.phonetic, word.pos).filter { it.isNotBlank() }.joinToString("  "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(word.cn, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
            if (word.example.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "例句",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (word.exampleAudio.isNotBlank()) {
                        IconButton(
                            onClick = onPlayExample,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = "播放例句",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
                Text(word.example, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun PlayerBar(
    state: StudyUiState,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Float) -> Unit,
    onCycleLoop: () -> Unit,
) {
    val lineStartMs = ((state.lines.getOrNull(state.currentLine)?.start ?: 0.0) * 1000).toLong()
    val overallMs = (lineStartMs + state.positionMs).coerceAtLeast(0L)
    val fraction = if (state.partDurationMs > 0) {
        (overallMs.toFloat() / state.partDurationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val loopLabel = when (state.settings.loopMode) {
        1 -> "循环整篇"
        2 -> "循环单句"
        else -> "循环关"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = YilinDimens.PagePadding, vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onPrev,
                modifier = Modifier.semantics { contentDescription = "上一句" },
            ) { DoubleTriangleIcon(forward = false) }
            // 主操作用主色填充按钮，与上下句形成层级（对比原则）。
            FilledIconButton(
                onClick = onPlayPause,
                modifier = Modifier.semantics {
                    contentDescription = if (state.isPlaying || state.sequenceActive) "暂停" else "播放"
                },
            ) {
                if (state.isPlaying || state.sequenceActive) {
                    // 暂停用两根对称圆角条，避免字符字形偏心。
                    Row(
                        modifier = Modifier.size(24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(width = 4.dp, height = 16.dp)
                                .background(
                                    MaterialTheme.colorScheme.onPrimary,
                                    RoundedCornerShape(2.dp),
                                ),
                        )
                        Spacer(Modifier.width(4.dp))
                        Box(
                            Modifier
                                .size(width = 4.dp, height = 16.dp)
                                .background(
                                    MaterialTheme.colorScheme.onPrimary,
                                    RoundedCornerShape(2.dp),
                                ),
                        )
                    }
                } else {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                }
            }
            IconButton(
                onClick = onNext,
                modifier = Modifier.semantics { contentDescription = "下一句" },
            ) { DoubleTriangleIcon(forward = true) }
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = onCycleLoop,
                modifier = Modifier.semantics { contentDescription = "循环模式：$loopLabel，点按切换" },
            ) { Text(loopLabel, style = MaterialTheme.typography.labelMedium) }
        }
        // 时间与进度条同行成组（亲近原则）。
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                formatTime(overallMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = dragValue ?: fraction,
                onValueChange = { dragValue = it },
                onValueChangeFinished = {
                    dragValue?.let(onSeek)
                    dragValue = null
                },
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            Text(
                formatTime(state.partDurationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 原 ◀◀ / ▶▶ 的自绘版本：保留双三角外形，但按光学中心布局，
 * 避免文字字符 advance box 造成的视觉偏移。
 */
@Composable
private fun DoubleTriangleIcon(forward: Boolean) {
    val tint = LocalContentColor.current
    Canvas(modifier = Modifier.size(24.dp)) {
        val triHeight = size.height * 0.6f
        val triWidth = triHeight * 0.8f
        val top = (size.height - triHeight) / 2
        val gap = 2.dp.toPx()
        val totalWidth = triWidth * 2 + gap
        // 三角重心在底边约 1/3 处，整体右移 1dp 做光学居中。
        val startX = (size.width - totalWidth) / 2 + 1.dp.toPx()
        for (i in 0..1) {
            val x = startX + i * (triWidth + gap)
            val path = Path().apply {
                if (forward) {
                    moveTo(x, top)
                    lineTo(x + triWidth, top + triHeight / 2)
                    lineTo(x, top + triHeight)
                } else {
                    moveTo(x + triWidth, top)
                    lineTo(x, top + triHeight / 2)
                    lineTo(x + triWidth, top + triHeight)
                }
                close()
            }
            drawPath(path, color = tint)
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
